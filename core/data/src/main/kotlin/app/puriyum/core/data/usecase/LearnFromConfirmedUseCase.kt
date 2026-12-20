package app.puriyum.core.data.usecase

import app.puriyum.core.data.repo.AddInboxResult
import app.puriyum.core.data.repo.AddTakeResult
import app.puriyum.core.data.repo.NewTake
import app.puriyum.core.data.repo.TakeFeatures
import app.puriyum.core.data.repo.TakeRepository
import app.puriyum.core.data.repo.TeachInboxItem
import app.puriyum.core.data.repo.TeachInboxRepository
import app.puriyum.core.data.repo.VoiceModelRecord
import app.puriyum.core.data.repo.VoiceModelRepository
import app.puriyum.core.model.Candidate
import app.puriyum.core.model.GateDecision
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.Take
import app.puriyum.core.model.TakeOrigin
import app.puriyum.core.recognition.EncodedUtterance
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/** Outcome of trying to learn from a user-confirmed utterance (source of truth 14.4). */
public sealed interface LearnConfirmedResult {
    /**
     * The utterance was stored as a [TakeOrigin.CONFIRMED_USE] take.
     *
     * @property take The newly stored take.
     * @property shouldRetrain True once at least [LearnFromConfirmedUseCase.RETRAIN_THRESHOLD] takes accumulated.
     * @property pendingRetrainCount Number of confirmed-use takes added since the last retrain counter reset.
     */
    public data class Saved(
        val take: Take,
        val shouldRetrain: Boolean,
        val pendingRetrainCount: Int,
    ) : LearnConfirmedResult

    /** The utterance id was not present in [PendingUtteranceStore]. */
    public data object UtteranceNotFound : LearnConfirmedResult

    /** Rejected because embedding distance exceeded `1.5 * dOov` or was non-finite (section 14.4). */
    public data class DistanceTooHigh(
        val distance: Float,
        val threshold: Float,
    ) : LearnConfirmedResult

    /** Skipped because the active model version changed after recognition (section 14.4). */
    public data object ModelChanged : LearnConfirmedResult

    /**
     * Skipped because the `1.5 * dOov` bound could not be verified (either the active model's calibration could
     * not be decoded, or no embedding distance was retained for the chosen phrase on an ambiguous decision).
     */
    public data object DistanceUnavailable : LearnConfirmedResult

    /** Storage refused or failed to save the take (for example cap reached or low storage). */
    public data class NotSaved(
        val reason: AddTakeResult,
    ) : LearnConfirmedResult
}

/** Outcome of saving an unrecognised pending utterance to the teach inbox ("Teach later"). */
public sealed interface TeachInboxSaveResult {
    /** The encrypted audio was stored in the teach inbox. */
    public data class Saved(
        val item: TeachInboxItem,
    ) : TeachInboxSaveResult

    /** The utterance id was not present in [PendingUtteranceStore]. */
    public data object UtteranceNotFound : TeachInboxSaveResult

    /** Storage refused or failed to save the inbox recording. */
    public data class NotSaved(
        val reason: AddInboxResult,
    ) : TeachInboxSaveResult
}

/**
 * Handles continuous learning from confirmed recognitions and "Teach later" inbox saves (source of truth 14.4).
 *
 * Keeps an in-memory counter of saved `CONFIRMED_USE` takes so callers can schedule an incremental retrain
 * once [RETRAIN_THRESHOLD] takes accumulate. Call [resetRetrainCounter] after scheduling/completing retrain
 * or during a wipe (INV-06).
 */
@Singleton
public class LearnFromConfirmedUseCase internal constructor(
    private val pendingUtteranceStore: PendingUtteranceStore,
    private val takeRepository: TakeRepository,
    private val teachInboxRepository: TeachInboxRepository,
    private val voiceModelRepository: VoiceModelRepository,
    private val featureVersion: Int,
) {
    /** Creates the use case with [CURRENT_FEATURE_VERSION]. */
    @Inject
    public constructor(
        pendingUtteranceStore: PendingUtteranceStore,
        takeRepository: TakeRepository,
        teachInboxRepository: TeachInboxRepository,
        voiceModelRepository: VoiceModelRepository,
    ) : this(
        pendingUtteranceStore = pendingUtteranceStore,
        takeRepository = takeRepository,
        teachInboxRepository = teachInboxRepository,
        voiceModelRepository = voiceModelRepository,
        featureVersion = CURRENT_FEATURE_VERSION,
    )

    private val confirmedCount = AtomicInteger(0)

    /**
     * Saves the pending utterance identified by [utteranceId] as a [TakeOrigin.CONFIRMED_USE] take for [phraseId],
     * provided its neural embedding distance (when available) is at most `1.5 * dOov`.
     */
    public suspend fun confirm(
        utteranceId: String,
        phraseId: PhraseId,
    ): LearnConfirmedResult {
        val utterance = pendingUtteranceStore.get(utteranceId) ?: return LearnConfirmedResult.UtteranceNotFound
        val activeModel = voiceModelRepository.getActive()
        val distanceFailure = checkDistanceBound(utterance, phraseId, activeModel)
        if (distanceFailure != null) {
            pendingUtteranceStore.remove(utteranceId)
            return distanceFailure
        }
        val features = buildFeaturesIfMatching(utterance, activeModel)
        val result =
            takeRepository.addTake(
                NewTake(
                    phraseId = phraseId,
                    origin = TakeOrigin.CONFIRMED_USE,
                    wav = utterance.wav,
                    durationMs = utterance.durationMs,
                    speechRmsDb = utterance.speechRmsDb,
                    features = features,
                ),
            )
        return handleAddResult(utteranceId, result)
    }

    /** Moves the pending utterance identified by [utteranceId] into the encrypted teach inbox. */
    public suspend fun saveToTeachInbox(utteranceId: String): TeachInboxSaveResult {
        val utterance = pendingUtteranceStore.get(utteranceId) ?: return TeachInboxSaveResult.UtteranceNotFound
        return when (val result = teachInboxRepository.add(utterance.wav)) {
            is AddInboxResult.Added -> {
                pendingUtteranceStore.remove(utteranceId)
                TeachInboxSaveResult.Saved(result.item)
            }

            else -> {
                TeachInboxSaveResult.NotSaved(result)
            }
        }
    }

    /** Resets the accumulated confirmed-use take counter to zero. */
    public fun resetRetrainCounter() {
        confirmedCount.set(0)
    }

    /** Number of confirmed-use takes saved since the last reset. */
    public fun pendingRetrainCount(): Int = confirmedCount.get()

    private fun checkDistanceBound(
        utterance: PendingUtterance,
        phraseId: PhraseId,
        activeModel: VoiceModelRecord?,
    ): LearnConfirmedResult? {
        val calibration =
            activeModel
                ?.takeIf { utterance.modelVersion == it.version }
                ?.let { ModelJsonCodec.decodeCalibration(it.calibration) }
        return when {
            activeModel == null -> null
            utterance.modelVersion != activeModel.version -> LearnConfirmedResult.ModelChanged
            calibration == null -> LearnConfirmedResult.DistanceUnavailable
            calibration.mfccOnly -> null
            else -> evaluateCandidateDistance(utterance.result.decision, phraseId, calibration.dOov)
        }
    }

    private fun evaluateCandidateDistance(
        decision: GateDecision,
        phraseId: PhraseId,
        dOov: Float,
    ): LearnConfirmedResult? {
        val candidate = candidateFor(decision, phraseId)
        val distance = candidate?.embeddingDistance
        val threshold = MAX_DISTANCE_OOV_FACTOR * dOov
        return when {
            candidate == null && decision is GateDecision.Ambiguous -> LearnConfirmedResult.DistanceUnavailable
            distance != null && !(distance <= threshold) -> LearnConfirmedResult.DistanceTooHigh(distance, threshold)
            else -> null
        }
    }

    private fun handleAddResult(
        utteranceId: String,
        result: AddTakeResult,
    ): LearnConfirmedResult =
        when (result) {
            is AddTakeResult.Added -> {
                pendingUtteranceStore.remove(utteranceId)
                val count = confirmedCount.incrementAndGet()
                LearnConfirmedResult.Saved(
                    take = result.take,
                    shouldRetrain = count >= RETRAIN_THRESHOLD,
                    pendingRetrainCount = count,
                )
            }

            AddTakeResult.CapReached -> {
                pendingUtteranceStore.remove(utteranceId)
                LearnConfirmedResult.NotSaved(result)
            }

            else -> {
                LearnConfirmedResult.NotSaved(result)
            }
        }

    /**
     * Looks up the scored candidate for [phraseId] in [decision].
     *
     * For [GateDecision.Ambiguous], only the top options (at most 3) are retained, so a phrase chosen outside
     * [GateDecision.Ambiguous.options] returns `null`.
     */
    private fun candidateFor(
        decision: GateDecision,
        phraseId: PhraseId,
    ): Candidate? {
        val candidates =
            when (decision) {
                is GateDecision.Confident -> decision.ranked
                is GateDecision.Ambiguous -> decision.options
                is GateDecision.Reject -> decision.ranked
            }
        return candidates.firstOrNull { it.phraseId == phraseId }
    }

    private fun buildFeaturesIfMatching(
        utterance: PendingUtterance,
        activeModel: VoiceModelRecord?,
    ): TakeFeatures? {
        if (activeModel == null || utterance.encoderId != activeModel.encoderId) return null
        val encoded = utterance.result.encoded
        val mfcc = utterance.result.mfcc
        return if (encoded != null && activeModel.encoderId != MFCC_ONLY_ENCODER_ID) {
            toNeuralFeatures(activeModel.encoderId, mfcc.data, mfcc.frames, encoded)
        } else if (encoded == null && activeModel.encoderId == MFCC_ONLY_ENCODER_ID) {
            TakeFeatures(
                featureVersion = featureVersion,
                encoderId = MFCC_ONLY_ENCODER_ID,
                mfcc = mfcc.data,
                mfccFrames = mfcc.frames,
                emb = FloatArray(0),
                embFrames = 0,
                embDim = 0,
                pooled = FloatArray(0),
            )
        } else {
            null
        }
    }

    private fun toNeuralFeatures(
        encoderId: String,
        mfccData: FloatArray,
        mfccFrames: Int,
        encoded: EncodedUtterance,
    ): TakeFeatures {
        val count = encoded.frames.size
        val dim = encoded.frames.firstOrNull()?.size ?: 0
        val embFlat = FloatArray(count * dim)
        for (i in 0 until count) encoded.frames[i].copyInto(embFlat, destinationOffset = i * dim)
        return TakeFeatures(
            featureVersion = featureVersion,
            encoderId = encoderId,
            mfcc = mfccData,
            mfccFrames = mfccFrames,
            emb = embFlat,
            embFrames = count,
            embDim = dim,
            pooled = encoded.pooled,
        )
    }

    public companion object {
        /** Confirmed-use distance cap relative to calibrated `dOov` (source of truth 14.4). */
        public const val MAX_DISTANCE_OOV_FACTOR: Float = 1.5f

        /** Number of confirmed-use takes after which an incremental retrain should be scheduled (section 14.4). */
        public const val RETRAIN_THRESHOLD: Int = 5
    }
}
