package app.puriyum.core.recognition

import app.puriyum.core.model.Candidate
import app.puriyum.core.model.PhraseId
import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Weights of the three scores in the fused score (source of truth 13.3).
 *
 * @property mfcc Weight of the standardised MFCC DTW score.
 * @property embedding Weight of the standardised embedding DTW score.
 * @property head Weight of the standardised personal head log probability.
 */
@Serializable
public data class FusionWeights(
    val mfcc: Float,
    val embedding: Float,
    val head: Float,
)

/**
 * One query's scores z-standardised across phrases. Built once and combined with many weight sets during
 * calibration.
 *
 * @property mfcc Standardised `-d_mfcc`, one value per phrase.
 * @property embedding Standardised `-d_emb`, or null when no encoder was available.
 * @property head Standardised `log p_head`, or null when no encoder was available.
 */
internal class StandardisedScores(
    val mfcc: FloatArray,
    val embedding: FloatArray?,
    val head: FloatArray?,
)

/**
 * Fuses MFCC, embedding and head scores into calibrated phrase probabilities (13.3).
 *
 * For each score `s` (`-d_mfcc`, `-d_emb`, `log p_head`) the values across phrases are standardised,
 * `z = (s - mean) / max(std, 1e-6)`, then combined as `f = w_m z_mfcc + w_e z_emb + w_h z_head` and turned into
 * probabilities with `softmax(f / T)`. When embeddings are missing the fallback is `f = z_mfcc`.
 *
 * @property config Constants for the standard deviation floor and the default temperature.
 */
public class ScoreFusion(
    private val config: RecognitionConfig = RecognitionConfig(),
) {
    /**
     * Probabilities per phrase for one query.
     *
     * @param dMfcc MFCC distances per phrase, finite.
     * @param dEmb Embedding distances per phrase, or null for the MFCC only fallback.
     * @param headLogProb Natural log of head probabilities per phrase, or null when no head is available.
     * @param weights Fusion weights; only used when [dEmb] is present.
     * @param temperature Softmax temperature, positive.
     */
    public fun probabilities(
        dMfcc: FloatArray,
        dEmb: FloatArray?,
        headLogProb: FloatArray?,
        weights: FusionWeights = config.fusionWeights,
        temperature: Float = config.temperature,
    ): FloatArray = softmax(fused(standardise(dMfcc, dEmb, headLogProb), weights), temperature)

    /**
     * Ranks phrases for one query by probability, highest first, as gate candidates.
     *
     * @param phraseIds Phrase for each position of the score arrays.
     * @see probabilities
     */
    public fun rank(
        phraseIds: List<PhraseId>,
        dMfcc: FloatArray,
        dEmb: FloatArray?,
        headLogProb: FloatArray?,
        weights: FusionWeights = config.fusionWeights,
        temperature: Float = config.temperature,
    ): List<Candidate> {
        require(phraseIds.size == dMfcc.size) { "One distance per phrase is required" }
        val p = probabilities(dMfcc, dEmb, headLogProb, weights, temperature)
        return phraseIds.indices
            .map { Candidate(phraseIds[it], p[it], dEmb?.get(it), dMfcc[it]) }
            .sortedByDescending { it.probability }
    }

    internal fun standardise(dMfcc: FloatArray, dEmb: FloatArray?, headLogProb: FloatArray?): StandardisedScores {
        require(dMfcc.isNotEmpty()) { "At least one phrase is required" }
        require(dEmb == null || dEmb.size == dMfcc.size) { "Embedding distances must match phrase count" }
        require(headLogProb == null || headLogProb.size == dMfcc.size) { "Head scores must match phrase count" }
        val useEmbedding = dEmb != null
        return StandardisedScores(
            mfcc = zScore(dMfcc, negate = true),
            embedding = dEmb?.let { zScore(it, negate = true) },
            head = if (useEmbedding) headLogProb?.let { zScore(it, negate = false) } else null,
        )
    }

    internal fun fused(scores: StandardisedScores, weights: FusionWeights): FloatArray {
        val embedding = scores.embedding ?: return scores.mfcc.copyOf()
        val head = scores.head
        val total =
            if (head == null) {
                weights.mfcc + weights.embedding
            } else {
                weights.mfcc + weights.embedding + weights.head
            }
        val out = FloatArray(embedding.size)
        for (i in out.indices) {
            var f = weights.mfcc * scores.mfcc[i] + weights.embedding * embedding[i]
            if (head != null) f += weights.head * head[i]
            out[i] = if (head == null && total > 0f) f / total else f
        }
        return out
    }

    private fun zScore(values: FloatArray, negate: Boolean): FloatArray {
        for (v in values) require(v.isFinite()) { "Scores must be finite" }
        val sign = if (negate) -1.0 else 1.0
        var mean = 0.0
        for (v in values) mean += sign * v
        mean /= values.size
        var variance = 0.0
        for (v in values) variance += (sign * v - mean) * (sign * v - mean)
        val std = max(sqrt(variance / values.size), config.standardiseStdFloor.toDouble())
        return FloatArray(values.size) { ((sign * values[it] - mean) / std).toFloat() }
    }
}
