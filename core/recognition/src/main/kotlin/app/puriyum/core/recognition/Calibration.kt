package app.puriyum.core.recognition

import app.puriyum.core.model.PhraseId
import kotlinx.serialization.Serializable

/**
 * Leave-one-take-out result of one phrase, stored inside [LooMetrics].
 *
 * @property phraseId Value of the phrase id.
 * @property takes Number of held-out takes of the phrase.
 * @property top1Correct How many of them were recognised as this phrase.
 * @property meanMargin Mean of `P1 - P2` over the held-out takes, 0..1.
 * @property confusedWith Phrase most often chosen instead of this one, or null when none was.
 */
@Serializable
public data class PhraseLooResult(
    val phraseId: String,
    val takes: Int,
    val top1Correct: Int,
    val meanMargin: Float,
    val confusedWith: String?,
)

/**
 * Leave-one-take-out quality of a trained model (13.4 step 5).
 *
 * @property top1 Fraction of held-out takes whose best phrase was correct, 0..1.
 * @property top3 Fraction whose correct phrase was among the best three, 0..1.
 * @property meanMargin Mean of `P1 - P2` over all held-out takes, 0..1.
 * @property perPhrase Results per phrase.
 */
@Serializable
public data class LooMetrics(
    val top1: Float,
    val top3: Float,
    val meanMargin: Float,
    val perPhrase: List<PhraseLooResult>,
)

/**
 * Everything the gate needs, fitted at the end of training and stored as JSON in `VoiceModel.calibration`.
 *
 * @property weights Fusion weights, `(1, 0, 0)` when [mfccOnly].
 * @property temperature Softmax temperature `T`.
 * @property tauConfident Best probability needed for a confident answer.
 * @property delta Margin `P1 - P2` needed for a confident answer.
 * @property tauMin Best probability below which the gate rejects.
 * @property dOov Distance above which the utterance is out of vocabulary. Compared with the embedding distance, or
 * the MFCC distance when [mfccOnly].
 * @property mfccOnly True when the model was calibrated without a neural encoder.
 * @property loo Leave-one-take-out metrics.
 * @property dOovMfcc MFCC-scale out-of-vocabulary distance used when a neural model falls back to MFCC-only at
 * runtime. Null only in older serialized calibrations.
 */
@Serializable
public data class Calibration(
    val weights: FusionWeights,
    val temperature: Float,
    val tauConfident: Float,
    val delta: Float,
    val tauMin: Float,
    val dOov: Float,
    val mfccOnly: Boolean,
    val loo: LooMetrics,
    val dOovMfcc: Float? = null,
)

/**
 * One held-out take with its distances to every phrase, computed with the take removed from the DTW templates.
 * Distances must be finite, so DTW must be called without an early abandon bound.
 *
 * @property phraseIndex Index into [CalibrationInput.phraseIds] of the take's true phrase.
 * @property dMfcc MFCC distance to each phrase.
 * @property dEmb Embedding distance to each phrase, or null in the MFCC only fallback.
 * @property headLogProb Head log probability per phrase, or null in the MFCC only fallback.
 */
public class LooQuery(
    public val phraseIndex: Int,
    public val dMfcc: FloatArray,
    public val dEmb: FloatArray?,
    public val headLogProb: FloatArray?,
)

/**
 * Precomputed tables the [Calibrator] works on.
 *
 * @property phraseIds Active phrases, in the order used by the score arrays. At least two.
 * @property queries One entry per held-out take, either all with embeddings or all without.
 */
public class CalibrationInput(
    public val phraseIds: List<PhraseId>,
    public val queries: List<LooQuery>,
)

/**
 * Result of one held-out take under the fitted calibration.
 *
 * @property phraseId True phrase.
 * @property predicted Phrase with the highest probability.
 * @property margin `P1 - P2`, 0..1.
 * @property probability `P1`, the best probability.
 */
public data class LooTakeResult(
    val phraseId: PhraseId,
    val predicted: PhraseId,
    val margin: Float,
    val probability: Float,
) {
    /** True when the best phrase is the true phrase. */
    val isTop1: Boolean get() = phraseId == predicted
}

/**
 * Output of the [Calibrator].
 *
 * @property calibration Values to store with the model.
 * @property takes One result per held-out take, input for [PhraseQualityAnalyzer].
 */
public class CalibrationOutcome(
    public val calibration: Calibration,
    public val takes: List<LooTakeResult>,
)
