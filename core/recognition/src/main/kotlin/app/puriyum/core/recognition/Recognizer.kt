package app.puriyum.core.recognition

import app.puriyum.core.dsp.Dtw
import app.puriyum.core.dsp.EnergyTrimmer
import app.puriyum.core.dsp.FeatureMatrix
import app.puriyum.core.dsp.Mfcc
import app.puriyum.core.dsp.Normaliser
import app.puriyum.core.dsp.TrimResult
import app.puriyum.core.dsp.WhisperLogMel
import app.puriyum.core.model.GateDecision

/**
 * Wall-clock latency breakdown of one recognition run in milliseconds, displayed on the On-device AI panel (17).
 *
 * @property trimAndFeaturesMs Energy trimming, normalisation, MFCC extraction and (when used) Whisper log-mel.
 * @property encoderMs Neural encoder inference time, 0 in MFCC-only mode.
 * @property matchingMs DTW template matching and personal head scoring.
 * @property gateMs Score fusion and confidence gate decision.
 */
public data class RecognitionLatency(
    val trimAndFeaturesMs: Long,
    val encoderMs: Long,
    val matchingMs: Long,
    val gateMs: Long,
) {
    /** Total end-to-end recognition latency in milliseconds. */
    public val totalMs: Long
        get() = trimAndFeaturesMs + encoderMs + matchingMs + gateMs
}

/**
 * Snapshot of the currently active personal voice model passed into [Recognizer.recognize].
 *
 * @property version Monotonic model version.
 * @property encoderId Identifier of the encoder used to compute the stored embeddings, or `"mfcc-only"`.
 * @property templates Enrolled take templates for every active phrase.
 * @property head Trained personal softmax head, or null in MFCC-only fallback.
 * @property calibration Fitted fusion weights, temperature and gate thresholds.
 */
public class ActiveVoiceModel(
    public val version: Int,
    public val encoderId: String,
    public val templates: TemplateStore,
    public val head: PersonalHead?,
    public val calibration: Calibration,
) {
    init {
        require(head == null || head.phraseIds == templates.phraseIds) {
            "Head phrase order must match TemplateStore"
        }
    }
}

/**
 * Result of [Recognizer.recognize]. Never carries a [SpeakAuthorization] (INV-01).
 */
public sealed interface RecognitionOutcome {
    /** Speech was shorter than the minimum duration (300 ms); no gate ran and no history row should be written. */
    public data object TooShort : RecognitionOutcome

    /**
     * Gate produced a decision for the utterance.
     *
     * @property decision Confident, Ambiguous, or Reject verdict.
     * @property latency Stage-by-stage timing in milliseconds.
     * @property trimmedSamples Trimmed, pre-normalisation audio in [-1, 1], kept so confirmed utterances can be
     *   stored as `CONFIRMED_USE` takes (14.4).
     * @property mfcc 39-dimensional MFCC sequence of the utterance.
     * @property encoded Neural embeddings of the utterance, or null when MFCC-only fallback ran.
     */
    public class Decided(
        public val decision: GateDecision,
        public val latency: RecognitionLatency,
        public val trimmedSamples: FloatArray,
        public val mfcc: FeatureMatrix,
        public val encoded: EncodedUtterance?,
    ) : RecognitionOutcome
}

/**
 * Orchestrates the full on-device recognition pipeline (source of truth sections 11 to 13).
 *
 * Pipeline: energy VAD trim -> RMS normalisation -> MFCC -> optional Whisper log-mel + [NeuralEncoder] ->
 * DTW + [PersonalHead] -> [ScoreFusion] -> [ConfidenceGate]. Produces a [RecognitionOutcome] and never speaks or
 * constructs a [SpeakAuthorization] (INV-01).
 *
 * @property encoder Optional neural encoder; when null or incompatible with the model, falls back to MFCC-only.
 * @property config Recognition and DSP constants.
 * @property nanoTime Monotonic clock in nanoseconds for latency measurements.
 */
public class Recognizer(
    private val encoder: NeuralEncoder? = null,
    private val config: RecognitionConfig = RecognitionConfig(),
    private val nanoTime: () -> Long = System::nanoTime,
) {
    private val trimmer = EnergyTrimmer(config.dsp)
    private val normaliser = Normaliser(config.dsp)
    private val fusion = ScoreFusion(config)
    private val gate = ConfidenceGate(config)
    private val whisperLogMelLock = Any()
    private val whisperLogMel by lazy { WhisperLogMel(config.dsp) }

    /**
     * Recognises one mono 16 kHz utterance against [model].
     *
     * @param samples Raw captured audio in [-1, 1] at 16 kHz.
     * @param model Active personal voice model.
     * @return [RecognitionOutcome.TooShort] if insufficient speech was detected, otherwise
     *   [RecognitionOutcome.Decided].
     */
    public suspend fun recognize(samples: FloatArray, model: ActiveVoiceModel): RecognitionOutcome {
        val t0 = nanoTime()
        val trimmed = trimmer.trim(samples)
        if (trimmed !is TrimResult.Trimmed) return RecognitionOutcome.TooShort

        val slice = samples.copyOfRange(trimmed.start, trimmed.end)
        val normalised = normaliser.normalise(slice).samples
        val mfcc = Mfcc(config.dsp).extract(normalised)
        val useNeural = canUseNeural(model)
        val logMel = if (useNeural) computeLogMel(normalised) else null
        val tFeatures = nanoTime()

        val encoded = encodeIfEnabled(useNeural, logMel, slice.size)
        val tEncoded = nanoTime()

        val scores = scoreTemplates(model, mfcc, encoded)
        val tMatched = nanoTime()

        val decision = decideGate(model, scores)
        val tGate = nanoTime()

        val latency =
            RecognitionLatency(
                trimAndFeaturesMs = elapsedMs(t0, tFeatures),
                encoderMs = elapsedMs(tFeatures, tEncoded),
                matchingMs = elapsedMs(tEncoded, tMatched),
                gateMs = elapsedMs(tMatched, tGate),
            )
        return RecognitionOutcome.Decided(decision, latency, slice, mfcc, encoded)
    }

    private suspend fun encodeIfEnabled(
        useNeural: Boolean,
        logMel: FloatArray?,
        sampleCount: Int,
    ): EncodedUtterance? {
        if (!useNeural || logMel == null) return null
        val speechSeconds = sampleCount.toFloat() / config.dsp.sampleRate
        return encoder?.encode(logMel, speechSeconds)
    }

    private fun scoreTemplates(
        model: ActiveVoiceModel,
        mfcc: FeatureMatrix,
        encoded: EncodedUtterance?,
    ): RawScores {
        val dtw = Dtw(config.dsp)
        val dMfcc = model.templates.mfccDistances(mfcc, dtw)
        val embMatrix = encoded?.let { toFeatureMatrix(it.frames) }
        val dEmb = embMatrix?.let { model.templates.embeddingDistances(it, dtw) }
        val headLogProb = if (encoded != null && dEmb != null) model.head?.logProbabilities(encoded.pooled) else null
        return RawScores(dMfcc, dEmb, headLogProb)
    }

    private fun decideGate(model: ActiveVoiceModel, scores: RawScores): GateDecision {
        val candidates =
            fusion.rank(
                phraseIds = model.templates.phraseIds,
                dMfcc = scores.dMfcc,
                dEmb = scores.dEmb,
                headLogProb = scores.headLogProb,
                weights = model.calibration.weights,
                temperature = model.calibration.temperature,
            )
        val calibration =
            if (scores.dEmb == null && !model.calibration.mfccOnly) {
                model.calibration.copy(
                    mfccOnly = true,
                    dOov = model.calibration.dOovMfcc ?: model.calibration.dOov,
                )
            } else {
                model.calibration
            }
        return gate.decide(candidates, calibration)
    }

    private fun computeLogMel(normalised: FloatArray): FloatArray =
        synchronized(whisperLogMelLock) { whisperLogMel.compute(normalised) }

    private fun canUseNeural(model: ActiveVoiceModel): Boolean {
        val currentEncoder = encoder ?: return false
        return !model.calibration.mfccOnly &&
            model.templates.hasEmbeddings &&
            currentEncoder.info.id == model.encoderId
    }

    private fun toFeatureMatrix(frames: Array<FloatArray>): FeatureMatrix {
        val count = frames.size
        val dim = frames[0].size
        val flat = FloatArray(count * dim)
        for (i in 0 until count) frames[i].copyInto(flat, destinationOffset = i * dim)
        return FeatureMatrix(frames = count, dim = dim, data = flat)
    }

    private fun elapsedMs(startNanos: Long, endNanos: Long): Long =
        (endNanos - startNanos).coerceAtLeast(0L) / NANOS_PER_MS

    private class RawScores(
        val dMfcc: FloatArray,
        val dEmb: FloatArray?,
        val headLogProb: FloatArray?,
    )

    private companion object {
        const val NANOS_PER_MS = 1_000_000L
    }
}
