package app.puriyum.core.recognition

import app.puriyum.core.model.PhraseId

/**
 * Multinomial logistic regression over pooled utterance vectors (source of truth 13.2).
 *
 * Row `c` of the weight matrix belongs to `phraseIds[c]`. The constructor copies its arrays, and the accessors return
 * copies, so an instance never changes after construction.
 *
 * @property phraseIds The phrases the head can tell apart, in class order. Not empty.
 * @property dim Input size, the length of a pooled vector.
 */
public class PersonalHead(
    public val phraseIds: List<PhraseId>,
    public val dim: Int,
    weights: FloatArray,
    bias: FloatArray,
) {
    private val weightData: FloatArray = weights.copyOf()
    private val biasData: FloatArray = bias.copyOf()

    init {
        require(phraseIds.isNotEmpty()) { "A head needs at least one class" }
        require(weightData.size == phraseIds.size * dim) { "weights must hold classes x dim values" }
        require(biasData.size == phraseIds.size) { "bias must hold one value per class" }
    }

    /** Number of classes. */
    public val classCount: Int get() = phraseIds.size

    /** Row-major `classes x dim` weights, as a copy. */
    public fun weights(): FloatArray = weightData.copyOf()

    /** One bias per class, as a copy. */
    public fun bias(): FloatArray = biasData.copyOf()

    /** Raw scores `W x + b`, one per class. [pooled] must have [dim] values. */
    public fun logits(pooled: FloatArray): FloatArray {
        require(pooled.size == dim) { "Expected $dim values but got ${pooled.size}" }
        return FloatArray(classCount) { c ->
            var sum = biasData[c]
            val base = c * dim
            for (k in 0 until dim) sum += weightData[base + k] * pooled[k]
            sum
        }
    }

    /** Class probabilities for [pooled], summing to 1. */
    public fun probabilities(pooled: FloatArray): FloatArray = softmax(logits(pooled))

    /** Natural log of the class probabilities, the `s_head` score of 13.3. */
    public fun logProbabilities(pooled: FloatArray): FloatArray = logSoftmax(logits(pooled))

    /** Index of the most probable class for [pooled]. */
    public fun predict(pooled: FloatArray): Int {
        val scores = logits(pooled)
        var best = 0
        for (c in 1 until scores.size) if (scores[c] > scores[best]) best = c
        return best
    }
}
