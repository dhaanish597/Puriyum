package app.puriyum.core.data.usecase

import app.puriyum.core.data.di.IoDispatcher
import app.puriyum.core.data.files.FileStoreResult
import app.puriyum.core.data.repo.NewVoiceModel
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.repo.TakeFeatures
import app.puriyum.core.data.repo.TakeRepository
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.data.repo.VoiceModelRepository
import app.puriyum.core.dsp.Dtw
import app.puriyum.core.dsp.FeatureMatrix
import app.puriyum.core.dsp.LocalCost
import app.puriyum.core.dsp.Mfcc
import app.puriyum.core.dsp.Normaliser
import app.puriyum.core.dsp.Wav
import app.puriyum.core.dsp.WavReadResult
import app.puriyum.core.dsp.WhisperLogMel
import app.puriyum.core.model.AcceleratorInfo
import app.puriyum.core.model.ExecutionProvider
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseQuality
import app.puriyum.core.model.PhraseQualityStatus
import app.puriyum.core.model.Take
import app.puriyum.core.recognition.CalibrationInput
import app.puriyum.core.recognition.CalibrationOutcome
import app.puriyum.core.recognition.Calibrator
import app.puriyum.core.recognition.HeadTrainer
import app.puriyum.core.recognition.LooQuery
import app.puriyum.core.recognition.NeuralEncoder
import app.puriyum.core.recognition.PersonalHead
import app.puriyum.core.recognition.PhraseQualityAnalyzer
import app.puriyum.core.recognition.PhraseTakeInfo
import app.puriyum.core.recognition.RecognitionConfig
import app.puriyum.core.recognition.TrainingTake
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject

/**
 * Orchestrates the on-device voice model training pipeline (source of truth 14.1, D-004).
 *
 * Stages: LOAD (0-10%), ENCODE (10-60%), TRAIN (60-85%), VALIDATE (85-100%).
 * Never logs audio or phrase text, checks coroutine cancellation throughout, and only persists
 * the new model and quality rows after validation succeeds so failures leave the previous model active.
 */
@Suppress("TooManyFunctions")
public class TrainVoiceModelUseCase internal constructor(
    private val phraseRepository: PhraseRepository,
    private val takeRepository: TakeRepository,
    private val voiceModelRepository: VoiceModelRepository,
    private val encoderProvider: EncoderProvider,
    private val timeSource: TimeSource,
    private val ioDispatcher: CoroutineDispatcher,
    private val config: RecognitionConfig,
    private val featureVersion: Int,
) {
    /** Creates the use case with default [RecognitionConfig] and [CURRENT_FEATURE_VERSION]. */
    @Inject
    public constructor(
        phraseRepository: PhraseRepository,
        takeRepository: TakeRepository,
        voiceModelRepository: VoiceModelRepository,
        encoderProvider: EncoderProvider,
        timeSource: TimeSource,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        phraseRepository = phraseRepository,
        takeRepository = takeRepository,
        voiceModelRepository = voiceModelRepository,
        encoderProvider = encoderProvider,
        timeSource = timeSource,
        ioDispatcher = ioDispatcher,
        config = RecognitionConfig(),
        featureVersion = CURRENT_FEATURE_VERSION,
    )

    private val normaliser = Normaliser(config.dsp)
    private val headTrainer = HeadTrainer(config)
    private val calibrator = Calibrator(config)
    private val qualityAnalyzer = PhraseQualityAnalyzer(config)

    /** Runs the full training pipeline on the IO dispatcher and emits progress and completion events. */
    public fun execute(): Flow<TrainingEvent> =
        channelFlow {
            val outcome = runPipeline()
            send(TrainingEvent.Completed(outcome))
        }.flowOn(ioDispatcher)

    @Suppress("TooGenericExceptionCaught")
    private suspend fun ProducerScope<TrainingEvent>.runPipeline(): TrainingOutcome =
        try {
            executeStages()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            TrainingOutcome.Failed(TrainingError.Unexpected(e.javaClass.simpleName))
        }

    private suspend fun ProducerScope<TrainingEvent>.executeStages(): TrainingOutcome {
        val encoder = encoderProvider.getEncoder()
        val targetEncoderId = encoder?.info?.id ?: MFCC_ONLY_ENCODER_ID
        val accelerator = encoder?.info?.accelerator ?: AcceleratorInfo.of(ExecutionProvider.NONE)
        val loaded = loadStage(targetEncoderId)
        val eligibility = checkEligibility(loaded)
        if (eligibility != null) return eligibility

        val encodeStart = timeSource.nowMillis()
        val prepared = encodeStage(loaded.items, encoder, targetEncoderId)
        if (prepared is EncodeResult.Failed) return TrainingOutcome.Failed(prepared.error)
        val encodeDurationMs = (timeSource.nowMillis() - encodeStart).coerceAtLeast(0L)

        val entries = (prepared as EncodeResult.Ok).entries
        val phraseIds = loaded.eligiblePhrases.map { it.id }
        val useNeural = canTrainHead(encoder, phraseIds, entries)
        val seed = nextModelVersionSeed()
        val trainStart = timeSource.nowMillis()
        val head = trainStage(phraseIds, entries, useNeural, seed)
        val trainDurationMs = (timeSource.nowMillis() - trainStart).coerceAtLeast(0L)

        return validateAndPersist(
            context = ValidationContext(loaded.activePhrases, phraseIds, entries, head, targetEncoderId, accelerator),
            encodeDurationMs = encodeDurationMs,
            trainDurationMs = trainDurationMs,
        )
    }

    private suspend fun ProducerScope<TrainingEvent>.loadStage(targetEncoderId: String): LoadedData {
        emitProgress(TrainingStage.LOAD, LOAD_START, 0, 0)
        val activePhrases = phraseRepository.observeActivePhrases().first().sortedBy { it.id.value }
        val byPhrase = mutableMapOf<PhraseId, List<Take>>()
        for (phrase in activePhrases) {
            currentCoroutineContext().ensureActive()
            byPhrase[phrase.id] = takeRepository.listByPhrase(phrase.id)
        }
        val eligible = activePhrases.filter { byPhrase[it.id].orEmpty().isNotEmpty() }
        val allTakes = eligible.flatMap { byPhrase[it.id].orEmpty() }
        val items = ArrayList<LoadedTake>(allTakes.size)
        allTakes.forEachIndexed { index, take ->
            currentCoroutineContext().ensureActive()
            val cached = takeRepository.getFeatures(take.id)
            val needsEmbedding = targetEncoderId != MFCC_ONLY_ENCODER_ID
            val usableCache = cached?.takeIf { isCacheValid(it, targetEncoderId, needsEmbedding) }
            items += LoadedTake(take, usableCache)
            emitProgress(
                stage = TrainingStage.LOAD,
                fraction = lerp(LOAD_START, LOAD_END, index + 1, allTakes.size),
                completed = index + 1,
                total = allTakes.size,
            )
        }
        return LoadedData(activePhrases, eligible, items)
    }

    private fun checkEligibility(loaded: LoadedData): TrainingOutcome? {
        if (loaded.items.isEmpty()) return TrainingOutcome.Failed(TrainingError.NoUsableTakes)
        val countsByPhrase = loaded.items.groupingBy { it.take.phraseId }.eachCount()
        val hasLooPhrase = countsByPhrase.values.any { it >= MIN_TAKES_FOR_LOO }
        return if (loaded.eligiblePhrases.size < MIN_PHRASES || !hasLooPhrase) {
            TrainingOutcome.NotEnoughPhrases
        } else {
            null
        }
    }

    private suspend fun ProducerScope<TrainingEvent>.encodeStage(
        items: List<LoadedTake>,
        encoder: NeuralEncoder?,
        targetEncoderId: String,
    ): EncodeResult {
        val mfcc = Mfcc(config.dsp)
        val logMel by lazy { WhisperLogMel(config.dsp) }
        val entries = ArrayList<PreparedTake>(items.size)
        items.forEachIndexed { index, item ->
            currentCoroutineContext().ensureActive()
            val resolved =
                item.cached?.let { PrepareOneResult.Ok(toPreparedTake(item.take, it)) }
                    ?: computeAndPersist(item.take, mfcc, { logMel }, encoder, targetEncoderId)
            if (resolved is PrepareOneResult.Failed) return EncodeResult.Failed(resolved.error)
            entries += (resolved as PrepareOneResult.Ok).prepared
            emitProgress(
                TrainingStage.ENCODE,
                lerp(ENCODE_START, ENCODE_END, index + 1, items.size),
                index + 1,
                items.size,
            )
        }
        return EncodeResult.Ok(entries)
    }

    private suspend fun computeAndPersist(
        take: Take,
        mfcc: Mfcc,
        logMelProvider: () -> WhisperLogMel,
        encoder: NeuralEncoder?,
        targetEncoderId: String,
    ): PrepareOneResult {
        val pcm = readAndDecodePcm(take)
        if (pcm is PcmResult.Failed) return PrepareOneResult.Failed(pcm.error)
        val samples = (pcm as PcmResult.Ok).samples
        val normalised = normaliser.normalise(samples).samples
        val mfccMatrix = mfcc.extract(normalised)
        if (mfccMatrix.frames <= 0 || mfccMatrix.data.isEmpty() || mfccMatrix.data.size % mfccMatrix.frames != 0) {
            return PrepareOneResult.Failed(TrainingError.AudioReadFailed(take.id.value, "EmptyMfcc"))
        }
        val features =
            if (encoder != null) {
                buildNeuralFeatures(encoder, logMelProvider(), samples, normalised, mfccMatrix, targetEncoderId)
            } else {
                buildMfccOnlyFeatures(mfccMatrix)
            }
        takeRepository.putFeatures(take.id, features)
        return PrepareOneResult.Ok(toPreparedTake(take, features))
    }

    @Suppress("LongParameterList")
    private suspend fun buildNeuralFeatures(
        encoder: NeuralEncoder,
        logMelComputer: WhisperLogMel,
        samples: FloatArray,
        normalised: FloatArray,
        mfccMatrix: FeatureMatrix,
        targetEncoderId: String,
    ): TakeFeatures {
        val logMel = logMelComputer.compute(normalised)
        val speechSeconds = samples.size.toFloat() / config.dsp.sampleRate
        val encoded = encoder.encode(logMel, speechSeconds)
        return TakeFeatures(
            featureVersion = featureVersion,
            encoderId = targetEncoderId,
            mfcc = mfccMatrix.data,
            mfccFrames = mfccMatrix.frames,
            emb = flattenFrames(encoded.frames),
            embFrames = encoded.frames.size,
            embDim = encoded.frames.firstOrNull()?.size ?: 0,
            pooled = encoded.pooled,
        )
    }

    private fun buildMfccOnlyFeatures(mfccMatrix: FeatureMatrix): TakeFeatures =
        TakeFeatures(
            featureVersion = featureVersion,
            encoderId = MFCC_ONLY_ENCODER_ID,
            mfcc = mfccMatrix.data,
            mfccFrames = mfccMatrix.frames,
            emb = FloatArray(0),
            embFrames = 0,
            embDim = 0,
            pooled = FloatArray(0),
        )

    private suspend fun readAndDecodePcm(take: Take): PcmResult {
        val audioResult = takeRepository.readAudio(take.id)
        if (audioResult is FileStoreResult.Failed) {
            return PcmResult.Failed(TrainingError.AudioReadFailed(take.id.value, audioResult.error.name))
        }
        val bytes = (audioResult as FileStoreResult.Ok).value
        return when (val wav = Wav.read(bytes, config.dsp.sampleRate)) {
            is WavReadResult.Success -> {
                PcmResult.Ok(Wav.toFloat(wav.samples))
            }

            is WavReadResult.Failure -> {
                PcmResult.Failed(TrainingError.AudioReadFailed(take.id.value, wav.error.javaClass.simpleName))
            }
        }
    }

    private suspend fun ProducerScope<TrainingEvent>.trainStage(
        phraseIds: List<PhraseId>,
        entries: List<PreparedTake>,
        useNeural: Boolean,
        seed: Long,
    ): PersonalHead? {
        if (!useNeural) {
            emitProgress(TrainingStage.TRAIN, TRAIN_END, 0, 0)
            return null
        }
        val trainingTakes =
            entries.mapNotNull { entry ->
                val emb = entry.embFramesArray
                val pooled = entry.pooled
                if (emb != null && pooled != null) TrainingTake(entry.phraseId, emb, pooled) else null
            }
        emitProgress(TrainingStage.TRAIN, TRAIN_START, 0, config.headMaxEpochs)
        val result =
            headTrainer.train(phraseIds, trainingTakes, seed) { progress ->
                trySend(
                    TrainingEvent.Progress(
                        TrainingProgress(
                            stage = TrainingStage.TRAIN,
                            fraction = lerp(TRAIN_START, TRAIN_END, progress.epoch, progress.maxEpochs),
                            completedItems = progress.epoch,
                            totalItems = progress.maxEpochs,
                        ),
                    ),
                )
            }
        emitProgress(TrainingStage.TRAIN, TRAIN_END, config.headMaxEpochs, config.headMaxEpochs)
        return result.head
    }

    private suspend fun ProducerScope<TrainingEvent>.validateAndPersist(
        context: ValidationContext,
        encodeDurationMs: Long,
        trainDurationMs: Long,
    ): TrainingOutcome {
        val queries = buildLooQueries(context.phraseIds, context.entries, context.head)
        if (queries.isEmpty()) return TrainingOutcome.NotEnoughPhrases
        val calibrationOutcome =
            try {
                calibrator.calibrate(CalibrationInput(context.phraseIds, queries))
            } catch (e: IllegalArgumentException) {
                return TrainingOutcome.Failed(TrainingError.CalibrationFailed(e.message ?: "invalid calibration"))
            }
        val countsByPhrase = context.entries.groupingBy { it.phraseId }.eachCount()
        val takeInfos =
            context.activePhrases.map { PhraseTakeInfo(it.id, it.critical, countsByPhrase[it.id] ?: 0) }
        val qualities = qualityAnalyzer.analyze(0, takeInfos, calibrationOutcome.takes)
        val goodCount = qualities.count { it.status == PhraseQualityStatus.GOOD }
        val weakCount = qualities.size - goodCount
        val metrics = buildMetrics(context, encodeDurationMs, trainDurationMs, goodCount, weakCount)
        val modelVersion = persistModelAndQuality(context, calibrationOutcome, qualities, metrics)
        emitProgress(TrainingStage.VALIDATE, VALIDATE_END, queries.size, queries.size)
        return TrainingOutcome.Success(modelVersion, metrics, goodCount, weakCount)
    }

    private fun buildMetrics(
        context: ValidationContext,
        encodeDurationMs: Long,
        trainDurationMs: Long,
        goodCount: Int,
        weakCount: Int,
    ): TrainingMetrics {
        val useNeural = context.head != null
        val effectiveAccelerator =
            if (useNeural) context.accelerator else AcceleratorInfo.of(ExecutionProvider.NONE)
        return TrainingMetrics(
            encoderId = if (useNeural) context.targetEncoderId else MFCC_ONLY_ENCODER_ID,
            trainDurationMs = trainDurationMs,
            encodeDurationMs = encodeDurationMs,
            totalTakes = context.entries.size,
            phraseCount = context.phraseIds.size,
            goodCount = goodCount,
            weakCount = weakCount,
            acceleratorProvider = effectiveAccelerator.providerId,
            isAccelerated = effectiveAccelerator.isAccelerated,
        )
    }

    private suspend fun persistModelAndQuality(
        context: ValidationContext,
        calibrationOutcome: CalibrationOutcome,
        qualities: List<PhraseQuality>,
        metrics: TrainingMetrics,
    ): Int =
        voiceModelRepository.insertNewVersionWithQuality(
            model =
                NewVoiceModel(
                    encoderId = metrics.encoderId,
                    phraseOrder = context.phraseIds.map { it.value },
                    headWeights = context.head?.weights() ?: FloatArray(0),
                    headBias = context.head?.bias() ?: FloatArray(0),
                    calibration = ModelJsonCodec.encodeCalibration(calibrationOutcome.calibration),
                    metrics = ModelJsonCodec.encodeMetrics(metrics),
                ),
            quality = qualities,
        )

    private suspend fun ProducerScope<TrainingEvent>.buildLooQueries(
        phraseIds: List<PhraseId>,
        entries: List<PreparedTake>,
        head: PersonalHead?,
    ): List<LooQuery> {
        val byPhrase = phraseIds.map { id -> entries.filter { it.phraseId == id } }
        val totalQueries = byPhrase.sumOf { if (it.size >= MIN_TAKES_FOR_LOO) it.size else 0 }
        val dtw = Dtw(config.dsp)
        val queries = ArrayList<LooQuery>(totalQueries)
        for (phraseIndex in phraseIds.indices) {
            val own = byPhrase[phraseIndex]
            if (own.size < MIN_TAKES_FOR_LOO) continue
            for (heldOut in own) {
                currentCoroutineContext().ensureActive()
                queries += scoreHeldOutTake(phraseIndex, heldOut, byPhrase, head, dtw)
                emitProgress(
                    TrainingStage.VALIDATE,
                    lerp(VALIDATE_START, VALIDATE_END, queries.size, totalQueries),
                    queries.size,
                    totalQueries,
                )
            }
        }
        return queries
    }

    private fun scoreHeldOutTake(
        phraseIndex: Int,
        heldOut: PreparedTake,
        byPhrase: List<List<PreparedTake>>,
        head: PersonalHead?,
        dtw: Dtw,
    ): LooQuery {
        val dMfcc =
            FloatArray(byPhrase.size) { targetIndex ->
                val targetTakes = byPhrase[targetIndex]
                val pool = if (targetIndex == phraseIndex) targetTakes.filter { it !== heldOut } else targetTakes
                minDtwDistance(heldOut.mfcc, pool.map { it.mfcc }, LocalCost.EUCLIDEAN, dtw)
            }
        val dEmb =
            if (head != null && heldOut.embedding != null) {
                FloatArray(byPhrase.size) { targetIndex ->
                    val targetTakes = byPhrase[targetIndex]
                    val raw = if (targetIndex == phraseIndex) targetTakes.filter { it !== heldOut } else targetTakes
                    minDtwDistance(heldOut.embedding, raw.mapNotNull { it.embedding }, LocalCost.COSINE, dtw)
                }
            } else {
                null
            }
        val headLogProb = if (head != null && heldOut.pooled != null) head.logProbabilities(heldOut.pooled) else null
        return LooQuery(phraseIndex, dMfcc, dEmb, headLogProb)
    }

    private fun minDtwDistance(
        query: FeatureMatrix,
        templates: List<FeatureMatrix>,
        cost: LocalCost,
        dtw: Dtw,
    ): Float {
        var best = Float.POSITIVE_INFINITY
        for (template in templates) {
            val distance = dtw.distance(query, template, cost = cost, best = Float.POSITIVE_INFINITY)
            if (distance < best) best = distance
        }
        return best
    }

    private suspend fun nextModelVersionSeed(): Long =
        (voiceModelRepository.versions().maxOrNull() ?: 0).toLong() + 1L

    private fun canTrainHead(
        encoder: NeuralEncoder?,
        phraseIds: List<PhraseId>,
        entries: List<PreparedTake>,
    ): Boolean {
        if (encoder == null || phraseIds.size < MIN_PHRASES) return false
        return entries.all { it.embedding != null && it.embFramesArray != null && it.pooled != null }
    }

    private fun isCacheValid(
        features: TakeFeatures,
        targetEncoderId: String,
        requireEmbedding: Boolean,
    ): Boolean {
        val baseValid =
            features.featureVersion == featureVersion &&
                features.encoderId == targetEncoderId &&
                features.mfccFrames > 0 &&
                features.mfcc.isNotEmpty() &&
                features.mfcc.size % features.mfccFrames == 0
        if (!baseValid) return false
        return if (requireEmbedding) {
            features.embFrames > 0 &&
                features.embDim > 0 &&
                features.emb.size == features.embFrames * features.embDim &&
                features.pooled.size == 2 * features.embDim
        } else {
            true
        }
    }

    private fun toPreparedTake(take: Take, features: TakeFeatures): PreparedTake {
        val mfccDim = features.mfcc.size / features.mfccFrames
        val mfccMatrix = FeatureMatrix(features.mfccFrames, mfccDim, features.mfcc)
        val hasEmb =
            features.embFrames > 0 &&
                features.embDim > 0 &&
                features.emb.size == features.embFrames * features.embDim &&
                features.pooled.size == 2 * features.embDim
        val embMatrix = if (hasEmb) FeatureMatrix(features.embFrames, features.embDim, features.emb) else null
        val embFrames = if (hasEmb) unflattenFrames(features.emb, features.embFrames, features.embDim) else null
        val pooled = if (hasEmb) features.pooled else null
        return PreparedTake(take.phraseId, mfccMatrix, embMatrix, embFrames, pooled)
    }

    private fun flattenFrames(frames: Array<FloatArray>): FloatArray {
        val count = frames.size
        val dim = frames.firstOrNull()?.size ?: 0
        val out = FloatArray(count * dim)
        for (i in 0 until count) frames[i].copyInto(out, destinationOffset = i * dim)
        return out
    }

    private fun unflattenFrames(flat: FloatArray, count: Int, dim: Int): Array<FloatArray> =
        Array(count) { i -> flat.copyOfRange(i * dim, (i + 1) * dim) }

    private suspend fun ProducerScope<TrainingEvent>.emitProgress(
        stage: TrainingStage,
        fraction: Float,
        completed: Int,
        total: Int,
    ) {
        send(TrainingEvent.Progress(TrainingProgress(stage, fraction.coerceIn(0f, 1f), completed, total)))
    }

    private fun lerp(start: Float, end: Float, completed: Int, total: Int): Float =
        if (total <= 0) end else start + (end - start) * (completed.toFloat() / total)

    private class LoadedTake(
        val take: Take,
        val cached: TakeFeatures?,
    )

    private class LoadedData(
        val activePhrases: List<Phrase>,
        val eligiblePhrases: List<Phrase>,
        val items: List<LoadedTake>,
    )

    private class PreparedTake(
        val phraseId: PhraseId,
        val mfcc: FeatureMatrix,
        val embedding: FeatureMatrix?,
        val embFramesArray: Array<FloatArray>?,
        val pooled: FloatArray?,
    )

    private class ValidationContext(
        val activePhrases: List<Phrase>,
        val phraseIds: List<PhraseId>,
        val entries: List<PreparedTake>,
        val head: PersonalHead?,
        val targetEncoderId: String,
        val accelerator: AcceleratorInfo,
    )

    private sealed interface EncodeResult {
        class Ok(
            val entries: List<PreparedTake>,
        ) : EncodeResult

        class Failed(
            val error: TrainingError,
        ) : EncodeResult
    }

    private sealed interface PrepareOneResult {
        class Ok(
            val prepared: PreparedTake,
        ) : PrepareOneResult

        class Failed(
            val error: TrainingError,
        ) : PrepareOneResult
    }

    private sealed interface PcmResult {
        class Ok(
            val samples: FloatArray,
        ) : PcmResult

        class Failed(
            val error: TrainingError,
        ) : PcmResult
    }

    private companion object {
        const val MIN_PHRASES = 2
        const val MIN_TAKES_FOR_LOO = 2
        const val LOAD_START = 0.0f
        const val LOAD_END = 0.10f
        const val ENCODE_START = 0.10f
        const val ENCODE_END = 0.60f
        const val TRAIN_START = 0.60f
        const val TRAIN_END = 0.85f
        const val VALIDATE_START = 0.85f
        const val VALIDATE_END = 1.0f
    }
}
