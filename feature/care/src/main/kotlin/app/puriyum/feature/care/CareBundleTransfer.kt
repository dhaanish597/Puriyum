package app.puriyum.feature.care

import android.content.Context
import android.util.Base64
import app.puriyum.core.data.codec.FloatCodec
import app.puriyum.core.data.di.IoDispatcher
import app.puriyum.core.data.export.ExportBundle
import app.puriyum.core.data.export.ExportCodec
import app.puriyum.core.data.export.ExportCounts
import app.puriyum.core.data.export.ExportManifest
import app.puriyum.core.data.export.ExportModel
import app.puriyum.core.data.export.ExportPhrase
import app.puriyum.core.data.export.ExportResult
import app.puriyum.core.data.export.ImportResult
import app.puriyum.core.data.files.EncryptedFileStore
import app.puriyum.core.data.files.FileStoreResult
import app.puriyum.core.data.files.StoreDirectory
import app.puriyum.core.data.repo.NewTake
import app.puriyum.core.data.repo.NewVoiceModel
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.repo.TakeRepository
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.data.repo.VoiceModelRecord
import app.puriyum.core.data.repo.VoiceModelRepository
import app.puriyum.core.data.usecase.EncoderProvider
import app.puriyum.core.dsp.Wav
import app.puriyum.core.dsp.WavReadResult
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseSource
import app.puriyum.core.model.TakeOrigin
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

/**
 * Coordinates building encrypted `.puriyum` export bundles and importing them into local repositories
 * (source of truth section 19.1). Never logs audio or phrase text.
 */
@Suppress("LongParameterList")
internal class CareBundleTransfer
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val phraseRepository: PhraseRepository,
        private val takeRepository: TakeRepository,
        private val voiceModelRepository: VoiceModelRepository,
        private val encryptedFileStore: EncryptedFileStore,
        private val encoderProvider: EncoderProvider,
        private val exportCodec: ExportCodec,
        private val timeSource: TimeSource,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ModelBundleExporter,
        ModelBundleImporter {
        override suspend fun export(): BundleExportOutcome =
            withContext(ioDispatcher) {
                val phrases = phraseRepository.observePhrases().first()
                if (phrases.isEmpty()) return@withContext BundleExportOutcome.Empty
                val activeModel = voiceModelRepository.getActive()
                val takesMap = collectTakesWav(phrases)
                val familyMap = collectFamilyVoicesWav()
                val exportPhrases = phrases.map { it.toExportPhrase(familyMap) }
                val exportModel = activeModel?.toExportModel()
                val encoderId = activeModel?.encoderId ?: CareConstants.DEFAULT_ENCODER_ID
                val manifest =
                    ExportManifest(
                        appVersion = CareConstants.DEFAULT_APP_VERSION,
                        encoderId = encoderId,
                        featureVersion = CareConstants.DEFAULT_FEATURE_VERSION,
                        createdAt = timeSource.nowMillis(),
                        counts = ExportCounts(exportPhrases.size, takesMap.size, familyMap.size, exportModel != null),
                    )
                val code = exportCodec.generatePairingCode()
                val bundle = ExportBundle(manifest, exportPhrases, takesMap, familyMap, exportModel)
                writeEncryptedExport(bundle, code)
            }

        private fun writeEncryptedExport(
            bundle: ExportBundle,
            code: String,
        ): BundleExportOutcome {
            val encoded = exportCodec.encode(bundle, code)
            if (encoded !is ExportResult.Ok) return BundleExportOutcome.Failed
            val exportDir = File(context.cacheDir, CareConstants.EXPORTS_CACHE_DIR)
            if (!exportDir.exists() && !exportDir.mkdirs()) return BundleExportOutcome.Failed
            val fileName = "puriyum-model-${timeSource.nowMillis()}${CareConstants.EXPORT_EXTENSION}"
            val outFile = File(exportDir, fileName)
            return try {
                outFile.writeBytes(encoded.bytes)
                BundleExportOutcome.Exported(outFile.absolutePath, fileName, code)
            } catch (_: IOException) {
                BundleExportOutcome.Failed
            }
        }

        private suspend fun collectTakesWav(phrases: List<Phrase>): Map<String, ByteArray> {
            val out = LinkedHashMap<String, ByteArray>()
            for (phrase in phrases) {
                for (take in takeRepository.listByPhrase(phrase.id)) {
                    val read = takeRepository.readAudio(take.id)
                    if (read is FileStoreResult.Ok) {
                        out["${phrase.id.value}__${take.id.value}.wav"] = read.value
                    }
                }
            }
            return out
        }

        private fun collectFamilyVoicesWav(): Map<String, ByteArray> {
            val out = LinkedHashMap<String, ByteArray>()
            for (fileName in encryptedFileStore.list(StoreDirectory.FAMILY)) {
                val read = encryptedFileStore.read(StoreDirectory.FAMILY, fileName)
                if (read is FileStoreResult.Ok) {
                    val plainName = fileName.removeSuffix(".enc")
                    out[plainName] = read.value
                }
            }
            return out
        }

        override suspend fun import(
            encryptedBytes: ByteArray,
            pairingCode: String,
        ): BundleImportOutcome =
            withContext(ioDispatcher) {
                val decoded = exportCodec.decode(encryptedBytes, pairingCode)
                if (decoded !is ImportResult.Ok) {
                    val failure = decoded as ImportResult.Failed
                    return@withContext BundleImportOutcome.Failed(failure.error)
                }
                val bundle = decoded.bundle
                val phraseIds = importPhrases(bundle.phrases)
                importFamilyVoices(bundle.familyVoices, bundle.phrases, phraseIds)
                importTakes(bundle.takes, phraseIds)
                val needsRetrain = importModelOrFlagRetrain(bundle.model, bundle.manifest.encoderId)
                BundleImportOutcome.Imported(needsRetrain = needsRetrain, phraseCount = bundle.phrases.size)
            }

        private suspend fun importPhrases(phrases: List<ExportPhrase>): Map<String, PhraseId> {
            val mappedIds = LinkedHashMap<String, PhraseId>()
            val activeIds = mutableSetOf<PhraseId>()
            val existing = phraseRepository.observePhrases().first().associateBy { it.id.value }
            for (item in phrases) {
                val current = existing[item.id]
                val id =
                    if (current != null) {
                        current.id
                    } else {
                        insertImportedPhrase(item)
                    }
                mappedIds[item.id] = id
                if (item.active) activeIds += id
            }
            if (activeIds.isNotEmpty()) phraseRepository.selectActive(activeIds)
            return mappedIds
        }

        private suspend fun insertImportedPhrase(item: ExportPhrase): PhraseId =
            when (PhraseSource.entries.firstOrNull { it.name == item.source }) {
                PhraseSource.FAMILY_WORD -> {
                    phraseRepository
                        .addFamilyWord(
                            label = item.familyWordLabel ?: item.textTa,
                            meaningTa = item.spokenTa,
                            meaningEn = item.spokenEn,
                            categoryId = item.categoryId,
                        ).id
                }

                else -> {
                    phraseRepository
                        .addCustomPhrase(
                            textTa = item.textTa,
                            textEn = item.textEn,
                            categoryId = item.categoryId,
                            critical = item.critical,
                        ).id
                }
            }

        private suspend fun importFamilyVoices(
            voices: Map<String, ByteArray>,
            phrases: List<ExportPhrase>,
            mappedIds: Map<String, PhraseId>,
        ) {
            for ((name, wav) in voices) {
                val encName = "$name.enc"
                encryptedFileStore.write(StoreDirectory.FAMILY, encName, wav)
            }
            for (item in phrases) {
                val voiceFile = item.familyVoiceFile
                val targetId = mappedIds[item.id]
                if (voiceFile != null && targetId != null && voices.containsKey(voiceFile)) {
                    phraseRepository.setFamilyVoiceFile(targetId, "$voiceFile.enc")
                }
            }
        }

        private suspend fun importTakes(
            takes: Map<String, ByteArray>,
            mappedIds: Map<String, PhraseId>,
        ) {
            val fallbackId = mappedIds.values.firstOrNull() ?: return
            for ((fileName, wav) in takes) {
                val originalPhraseKey = fileName.substringBefore("__", missingDelimiterValue = "")
                val phraseId = mappedIds[originalPhraseKey] ?: fallbackId
                val durationMs = computeDurationMs(wav)
                takeRepository.addTake(
                    NewTake(
                        phraseId = phraseId,
                        origin = TakeOrigin.ENROL,
                        wav = wav,
                        durationMs = durationMs,
                        speechRmsDb = DEFAULT_IMPORTED_RMS_DB,
                    ),
                )
            }
        }

        private suspend fun importModelOrFlagRetrain(
            model: ExportModel?,
            manifestEncoderId: String,
        ): Boolean {
            if (model == null) return true
            val currentEncoderId = encoderProvider.getEncoder()?.info?.id ?: CareConstants.DEFAULT_ENCODER_ID
            val encoderMatches = currentEncoderId == model.encoderId && currentEncoderId == manifestEncoderId
            if (!encoderMatches) return true
            val weights = FloatCodec.decodeFloat32(Base64.decode(model.headWeightsBase64, Base64.DEFAULT))
            val bias = FloatCodec.decodeFloat32(Base64.decode(model.headBiasBase64, Base64.DEFAULT))
            voiceModelRepository.insertNewVersion(
                NewVoiceModel(
                    encoderId = model.encoderId,
                    phraseOrder = model.phraseOrder,
                    headWeights = weights,
                    headBias = bias,
                    calibration = model.calibrationJson,
                    metrics = model.metricsJson,
                ),
            )
            return false
        }

        private fun computeDurationMs(wav: ByteArray): Int {
            val parsed = Wav.read(wav)
            return if (parsed is WavReadResult.Success && parsed.sampleRate > 0) {
                (parsed.samples.size.toLong() * CareConstants.MILLIS_PER_SECOND / parsed.sampleRate).toInt()
            } else {
                DEFAULT_IMPORTED_DURATION_MS
            }
        }

        private fun Phrase.toExportPhrase(familyMap: Map<String, ByteArray>): ExportPhrase {
            val matchingVoice = familyMap.keys.firstOrNull { it.startsWith(id.value) }
            return ExportPhrase(
                id = id.value,
                textTa = textTa,
                textEn = textEn,
                spokenTa = spokenTa,
                spokenEn = spokenEn,
                categoryId = categoryId,
                critical = critical,
                source = source.name,
                familyWordLabel = familyWordLabel,
                active = active,
                familyVoiceFile = matchingVoice,
                createdAt = createdAt,
                usageCount = usageCount,
            )
        }

        private fun VoiceModelRecord.toExportModel(): ExportModel =
            ExportModel(
                version = version,
                createdAt = createdAt,
                encoderId = encoderId,
                phraseOrder = phraseOrder,
                headWeightsBase64 = Base64.encodeToString(FloatCodec.encodeFloat32(headWeights), Base64.NO_WRAP),
                headBiasBase64 = Base64.encodeToString(FloatCodec.encodeFloat32(headBias), Base64.NO_WRAP),
                calibrationJson = calibration,
                metricsJson = metrics,
            )

        private companion object {
            const val DEFAULT_IMPORTED_DURATION_MS = 1_000
            const val DEFAULT_IMPORTED_RMS_DB = -20f
        }
    }
