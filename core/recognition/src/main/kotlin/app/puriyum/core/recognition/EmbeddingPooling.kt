package app.puriyum.core.recognition

import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure helpers that turn raw encoder output into the frames and pooled vector the recogniser stores (12.3).
 * `:core:ml` calls [encode] on the ONNX output, tests call the pieces directly.
 *
 * @property config Constants for frame rate, limits and pooling.
 */
public class EmbeddingPooling(
    private val config: RecognitionConfig = RecognitionConfig(),
) {
    /**
     * Number of raw encoder frames to keep: `min(1500, ceil(speechSeconds * 50) + 2)`, never more than [available].
     *
     * @param speechSeconds Speech duration in seconds, not negative.
     * @param available Number of frames the encoder produced.
     */
    public fun framesToKeep(speechSeconds: Float, available: Int): Int {
        require(speechSeconds >= 0f) { "speechSeconds must not be negative" }
        val wanted = ceil(speechSeconds.toDouble() * config.encoderFramesPerSecond).toInt() + config.encoderExtraFrames
        return min(min(config.encoderMaxFrames, wanted), available)
    }

    /**
     * Full rule of 12.3: select frames, average pairs, L2-normalise each frame and pool.
     *
     * @param raw Encoder output, one 20 ms frame per row, at least one row.
     * @param speechSeconds Speech duration in seconds.
     */
    public fun encode(raw: Array<FloatArray>, speechSeconds: Float): EncodedUtterance {
        val keep = framesToKeep(speechSeconds, raw.size)
        require(keep >= 1) { "No encoder frames to keep" }
        val frames = averagePairs(raw, keep)
        for (frame in frames) normalise(frame)
        return EncodedUtterance(frames, pool(frames))
    }

    /**
     * Averages consecutive groups of [RecognitionConfig.encoderPoolSize] frames out of the first [count] rows.
     * A last incomplete group is averaged over the frames it has. The input is not modified.
     */
    public fun averagePairs(raw: Array<FloatArray>, count: Int = raw.size): Array<FloatArray> {
        require(count in 1..raw.size) { "count must be in 1..${raw.size}" }
        val size = config.encoderPoolSize
        val groups = (count + size - 1) / size
        return Array(groups) { group ->
            val from = group * size
            val to = min(from + size, count)
            val out = FloatArray(raw[from].size)
            for (row in from until to) for (k in out.indices) out[k] += raw[row][k]
            val inverse = 1f / (to - from)
            for (k in out.indices) out[k] *= inverse
            out
        }
    }

    /** Scales [vector] in place to unit length. A vector shorter than the epsilon is left as it is. */
    public fun normalise(vector: FloatArray) {
        var sum = 0.0
        for (v in vector) sum += v.toDouble() * v
        val norm = sqrt(sum).toFloat()
        if (norm <= config.unitNormEpsilon) return
        val inverse = 1f / norm
        for (k in vector.indices) vector[k] *= inverse
    }

    /**
     * `l2norm(concat(mean, std))` over the chosen frames, with the population standard deviation.
     *
     * @param frames Embedding frames, all of the same size `D`.
     * @param indices Rows to use in any order without repeats, or null for all rows. Used for augmentation.
     * @return A new vector of size `2D`.
     */
    public fun pool(frames: Array<FloatArray>, indices: IntArray? = null): FloatArray {
        val rows = indices?.size ?: frames.size
        require(rows >= 1) { "At least one frame is needed" }
        val dim = frames[0].size
        val out = FloatArray(2 * dim)
        val mean = DoubleArray(dim)
        val square = DoubleArray(dim)
        for (r in 0 until rows) {
            val frame = frames[indices?.get(r) ?: r]
            for (k in 0 until dim) {
                mean[k] += frame[k].toDouble()
                square[k] += frame[k].toDouble() * frame[k]
            }
        }
        for (k in 0 until dim) {
            val m = mean[k] / rows
            out[k] = m.toFloat()
            out[dim + k] = sqrt(maxOf(0.0, square[k] / rows - m * m)).toFloat()
        }
        normalise(out)
        return out
    }
}
