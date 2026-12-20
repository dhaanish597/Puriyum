package app.puriyum.core.data.usecase

import app.puriyum.core.data.di.IoDispatcher
import app.puriyum.core.data.repo.TakeFeatures
import app.puriyum.core.data.repo.TakeRepository
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.data.repo.VoiceModelRecord
import app.puriyum.core.data.repo.VoiceModelRepository
import app.puriyum.core.dsp.EnergyTrimmer
import app.puriyum.core.dsp.FeatureMatrix
import app.puriyum.core.dsp.Normaliser
import app.puriyum.core.dsp.TrimResult
import app.puriyum.core.dsp.Wav
import app.puriyum.core.model.PhraseId
import app.puriyum.core.recognition.ActiveVoiceModel
import app.puriyum.core.recognition.NeuralEncoder
import app.puriyum.core.recognition.PersonalHead
import app.puriyum.core.recognition.RecognitionConfig
import app.puriyum.core.recognition.RecognitionOutcome
import app.puriyum.core.recognition.Recognizer
import app.puriyum.core.recognition.TakeTemplate
import app.puriyum.core.recognition.TemplateStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Result of running [RecogniseUtteranceUseCase]. Never carries a `SpeakAuthorization` (INV-01).
 */
public sealed interface RecogniseOutcome {
    /** No active voice model is trained or its cached templates are incomplete. */
    public data object NoModel : RecogniseOutcome

    /** Speech was too short or silent; no gate ran and nothing should be written to history (section 5.3). */
    public data object TooShort : RecogniseOutcome

    /**
     * Recognition completed and the utterance was stored in [PendingUtteranceStore] in RAM.
     *
     * @property utterance Pending utterance awaiting explicit user confirmation or "Teach later".
     */
    public data class Recognized(
        val utterance: PendingUtterance,
    ) : RecogniseOutcome
}

/**
 * Runs on-device recognition against the cached active voice model (source of truth 13, INV-01, D-004).
 *
 * Reads only cached [TakeFeatures] to build [ActiveVoiceModel], keeping repeated queries fast.
 * Automatically invalidates the cached model whenever [VoiceModelRecord.version] changes.
 */
@Singleton
public class RecogniseUtteranceUseCase internal constructor(
    private val voiceModelRepository: VoiceModelRepository,
    private val takeRepository: TakeRepository,
    private val encoderProvider: EncoderProvider,
    private val pendingUtteranceStore: PendingUtteranceStore,
    private val timeSource: TimeSource,
    private val ioDispatcher: CoroutineDispatcher,
    private val config: RecognitionConfig,
    private val featureVersion: Int,
) {
    /** Creates the use case with default [RecognitionConfig] and [CURRENT_FEATURE_VERSION]. */
    @Inject
    public constructor(
        voiceModelRepository: VoiceModelRepository,
        takeRepository: TakeRepository,
        encoderProvider: EncoderProvider,
        pendingUtteranceStore: PendingUtteranceStore,
        timeSource: TimeSource,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        voiceModelRepository = voiceModelRepository,
        takeRepository = takeRepository,
        encoderProvider = encoderProvider,
        pendingUtteranceStore = pendingUtteranceStore,
        timeSource = timeSource,
        ioDispatcher = ioDispatcher,
        config = RecognitionConfig(),
        featureVersion = CURRENT_FEATURE_VERSION,
    )

    private val trimmer = EnergyTrimmer(config.dsp)
    private val normaliser = Normaliser(config.dsp)
    private val cacheLock = Any()

    @Volatile
    private var cachedModel: ActiveVoiceModel? = null

    @Volatile
    private var cachedEncoder: NeuralEncoder? = null

    @Volatile
    private var cachedRecognizer: Recognizer? = null

    /** Drops the in-memory active model and recognizer cache (call on wipe or explicit refresh). */
    public fun clearCache() {
        synchronized(cacheLock) {
            cachedModel = null
            cachedEncoder = null
            cachedRecognizer = null
        }
    }

    /**
     * Recognises one mono 16 kHz utterance in `[-1, 1]`.
     *
     * Stores non-short results in [PendingUtteranceStore] in RAM without writing to disk.
     */
    public suspend operator fun invoke(samples: FloatArray): RecogniseOutcome =
        withContext(ioDispatcher) {
            val record = voiceModelRepository.getActive() ?: return@withContext RecogniseOutcome.NoModel
            val activeModel = getOrLoadModel(record) ?: return@withContext RecogniseOutcome.NoModel
            if (trimmer.trim(samples) !is TrimResult.Trimmed) return@withContext RecogniseOutcome.TooShort
            val recognizer = getOrCreateRecognizer(encoderProvider.getEncoder())
            when (val outcome = recognizer.recognize(samples, activeModel)) {
                RecognitionOutcome.TooShort -> RecogniseOutcome.TooShort
                is RecognitionOutcome.Decided -> storeAndWrap(outcome, activeModel)
            }
        }

    private fun storeAndWrap(
        outcome: RecognitionOutcome.Decided,
        activeModel: ActiveVoiceModel,
    ): RecogniseOutcome.Recognized {
        val durationMs = (outcome.trimmedSamples.size.toLong() * MS_PER_SECOND / config.dsp.sampleRate).toInt()
        val speechRmsDb = normaliser.rmsDbfs(outcome.trimmedSamples)
        val wav = Wav.write(outcome.trimmedSamples, config.dsp.sampleRate)
        val utterance =
            PendingUtterance(
                id = UUID.randomUUID().toString(),
                wav = wav,
                durationMs = durationMs,
                speechRmsDb = speechRmsDb,
                result = outcome,
                createdAtMs = timeSource.nowMillis(),
                modelVersion = activeModel.version,
                encoderId = activeModel.encoderId,
            )
        pendingUtteranceStore.put(utterance)
        return RecogniseOutcome.Recognized(utterance)
    }

    private fun getOrCreateRecognizer(encoder: NeuralEncoder?): Recognizer =
        synchronized(cacheLock) {
            val existing = cachedRecognizer
            if (existing != null && cachedEncoder === encoder) {
                existing
            } else {
                Recognizer(encoder = encoder, config = config).also {
                    cachedEncoder = encoder
                    cachedRecognizer = it
                }
            }
        }

    private suspend fun getOrLoadModel(record: VoiceModelRecord): ActiveVoiceModel? {
        val current = cachedModel
        if (current != null && current.version == record.version) return current
        val loaded = loadActiveModel(record) ?: return null
        synchronized(cacheLock) {
            val existing = cachedModel
            if (existing == null || loaded.version >= existing.version) {
                cachedModel = loaded
            }
        }
        return loaded
    }

    private suspend fun loadActiveModel(record: VoiceModelRecord): ActiveVoiceModel? {
        val calibration = ModelJsonCodec.decodeCalibration(record.calibration)
        val phraseIds = record.phraseOrder.map(::PhraseId)
        val templates =
            if (calibration != null && phraseIds.isNotEmpty()) {
                loadTemplates(phraseIds, record.encoderId, calibration.mfccOnly)
            } else {
                null
            }
        if (calibration == null || templates == null) return null
        return ActiveVoiceModel(
            version = record.version,
            encoderId = record.encoderId,
            templates = TemplateStore(phraseIds, templates, config),
            head = buildHead(phraseIds, record, calibration.mfccOnly),
            calibration = calibration,
        )
    }

    private suspend fun loadTemplates(
        phraseIds: List<PhraseId>,
        encoderId: String,
        mfccOnly: Boolean,
    ): List<TakeTemplate>? {
        val templates = mutableListOf<TakeTemplate>()
        for (phraseId in phraseIds) {
            val takes = takeRepository.listByPhrase(phraseId)
            val phraseTemplates =
                takes.mapNotNull { take ->
                    takeRepository.getFeatures(take.id)?.let { toTemplate(phraseId, it, encoderId, mfccOnly) }
                }
            if (phraseTemplates.isEmpty()) return null
            templates += phraseTemplates
        }
        return templates
    }

    private fun toTemplate(
        phraseId: PhraseId,
        features: TakeFeatures,
        modelEncoderId: String,
        mfccOnly: Boolean,
    ): TakeTemplate? {
        val validMfcc =
            features.featureVersion == featureVersion &&
                features.mfccFrames > 0 &&
                features.mfcc.isNotEmpty() &&
                features.mfcc.size % features.mfccFrames == 0
        if (!validMfcc) return null
        val mfccDim = features.mfcc.size / features.mfccFrames
        val mfcc = FeatureMatrix(features.mfccFrames, mfccDim, features.mfcc)
        val embedding =
            if (!mfccOnly && features.encoderId == modelEncoderId && hasValidEmbedding(features)) {
                FeatureMatrix(features.embFrames, features.embDim, features.emb)
            } else {
                null
            }
        return TakeTemplate(phraseId, mfcc, embedding)
    }

    private fun hasValidEmbedding(features: TakeFeatures): Boolean =
        features.embFrames > 0 &&
            features.embDim > 0 &&
            features.emb.size == features.embFrames * features.embDim

    private fun buildHead(
        phraseIds: List<PhraseId>,
        record: VoiceModelRecord,
        mfccOnly: Boolean,
    ): PersonalHead? {
        if (mfccOnly || record.headWeights.isEmpty() || record.headBias.size != phraseIds.size) return null
        val dim = record.headWeights.size / phraseIds.size
        if (dim <= 0 || dim * phraseIds.size != record.headWeights.size) return null
        return PersonalHead(phraseIds, dim, record.headWeights, record.headBias)
    }

    private companion object {
        const val MS_PER_SECOND = 1_000L
    }
}
