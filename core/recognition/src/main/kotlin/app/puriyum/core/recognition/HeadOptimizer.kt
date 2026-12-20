package app.puriyum.core.recognition

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/** Flat training set: `size` rows of `dim` floats and one class label per row. */
internal class HeadDataset(
    val dim: Int,
    val rows: FloatArray,
    val labels: IntArray,
) {
    val size: Int get() = labels.size
}

/**
 * Weights, bias and Adam state of the head, updated in place during one training run.
 * Gradients of a minibatch are accumulated by [accumulate] and applied by [step].
 */
internal class HeadOptimizer(
    private val config: RecognitionConfig,
    private val classes: Int,
    private val dim: Int,
    val weights: FloatArray,
    val bias: FloatArray,
) {
    private val gradWeights = FloatArray(weights.size)
    private val gradBias = FloatArray(bias.size)
    private val mW = FloatArray(weights.size)
    private val vW = FloatArray(weights.size)
    private val mB = FloatArray(bias.size)
    private val vB = FloatArray(bias.size)
    private val logits = FloatArray(classes)
    private var steps = 0

    /** Clears the gradients before a minibatch. */
    fun zeroGradients() {
        gradWeights.fill(0f)
        gradBias.fill(0f)
    }

    /** Adds the gradient of one row, scaled by 1 / [batchSize], and returns its smoothed cross-entropy. */
    fun accumulate(data: HeadDataset, row: Int, batchSize: Int): Double {
        val base = row * dim
        computeLogits(data.rows, base)
        val probabilities = softmax(logits)
        val label = data.labels[row]
        val smoothing = config.labelSmoothing
        var loss = 0.0
        for (c in 0 until classes) {
            val target = (if (c == label) 1f - smoothing else 0f) + smoothing / classes
            loss -= target * ln(max(probabilities[c], config.probabilityFloor).toDouble())
            val g = (probabilities[c] - target) / batchSize
            gradBias[c] += g
            val wBase = c * dim
            for (k in 0 until dim) gradWeights[wBase + k] += g * data.rows[base + k]
        }
        return loss
    }

    /** Mean smoothed cross-entropy is computed by the caller; this returns the L2 penalty `headL2 / 2 * sum(W^2)`. */
    fun penalty(): Double {
        var sum = 0.0
        for (w in weights) sum += w.toDouble() * w
        return config.headL2 / 2.0 * sum
    }

    /** One Adam update using the accumulated gradients plus the L2 gradient on the weights. */
    fun step() {
        steps++
        val c1 = 1.0 - Math.pow(config.headBeta1.toDouble(), steps.toDouble())
        val c2 = 1.0 - Math.pow(config.headBeta2.toDouble(), steps.toDouble())
        for (i in weights.indices) {
            adam(weights, mW, vW, i, gradWeights[i] + config.headL2 * weights[i], c1, c2)
        }
        for (i in bias.indices) adam(bias, mB, vB, i, gradBias[i], c1, c2)
    }

    /** Index of the largest logit for the row, used for the training accuracy. */
    fun predict(data: HeadDataset, row: Int): Int {
        computeLogits(data.rows, row * dim)
        var best = 0
        for (c in 1 until classes) if (logits[c] > logits[best]) best = c
        return best
    }

    private fun computeLogits(rows: FloatArray, base: Int) {
        for (c in 0 until classes) {
            var sum = bias[c]
            val wBase = c * dim
            for (k in 0 until dim) sum += weights[wBase + k] * rows[base + k]
            logits[c] = sum
        }
    }

    private fun adam(param: FloatArray, m: FloatArray, v: FloatArray, i: Int, g: Float, c1: Double, c2: Double) {
        m[i] = config.headBeta1 * m[i] + (1f - config.headBeta1) * g
        v[i] = config.headBeta2 * v[i] + (1f - config.headBeta2) * g * g
        val mHat = m[i] / c1
        val vHat = v[i] / c2
        param[i] -= (config.headLearningRate * mHat / (sqrt(vHat) + config.headAdamEpsilon)).toFloat()
    }
}
