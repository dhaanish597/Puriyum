package app.puriyum.core.dsp

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Local frame-to-frame cost used by [Dtw]. */
public enum class LocalCost {
    /** Euclidean distance, used for MFCC frames. */
    EUCLIDEAN,

    /** `1 - dot(a, b)`, used for L2-normalised embedding frames. */
    COSINE,
}

/**
 * Dynamic time warping distance between two feature sequences (source of truth 13.1).
 *
 * Steps are (1,0), (0,1) and (1,1), all with weight 1. The search is limited to a Sakoe-Chiba band of half width
 * `r = max(8, ceil(0.25 * max(n, m)))` frames around the line from the first to the last cell. For sequences of
 * different length the band follows that line (decision D-012): cell `(i, j)` is allowed when
 * `|j - i * (m - 1) / (n - 1)| <= r`, which is exactly `|i - j| <= r` for equal lengths.
 *
 * One extension keeps the band connected: when the line climbs more than `2r + 1` columns per row (only for a very
 * short sequence against a long one, such as 2 frames against 100), the first column of a row is lowered to one
 * column after the last column of the previous row, so the rows still touch. If the end cell is still outside the
 * band (one frame against a long sequence) the distance is [Float.POSITIVE_INFINITY].
 * The distance is the accumulated cost divided by `n + m`.
 *
 * Early abandon: when the smallest accumulated value of a row, divided by `n + m`, exceeds `best * 1.5`, the final
 * distance cannot beat `best` either (costs never decrease along a path), so the search stops and returns
 * [Float.POSITIVE_INFINITY]. This never changes which template is closest.
 *
 * Two row buffers are reused between calls, so an instance is not safe to share between threads.
 *
 * @property config Constants for the band and the abandon factor.
 */
public class Dtw(
    private val config: DspConfig = DspConfig(),
) {
    private var previous = FloatArray(0)
    private var current = FloatArray(0)

    /**
     * Normalised DTW distance between [a] and [b].
     *
     * @param a First sequence, at least one frame.
     * @param b Second sequence with the same [FeatureMatrix.dim] as [a], at least one frame.
     * @param cost Local frame cost.
     * @param best Best distance found so far, or infinity. Used only for early abandon.
     * @return The distance, or [Float.POSITIVE_INFINITY] when the search was abandoned.
     */
    public fun distance(
        a: FeatureMatrix,
        b: FeatureMatrix,
        cost: LocalCost = LocalCost.EUCLIDEAN,
        best: Float = Float.POSITIVE_INFINITY,
    ): Float {
        require(a.frames >= 1 && b.frames >= 1) { "Sequences must have at least one frame" }
        require(a.dim == b.dim) { "Dimensions differ: ${a.dim} and ${b.dim}" }
        ensureBuffers(b.frames)
        val limit = best * config.dtwAbandonFactor * (a.frames + b.frames)
        var window = IntRange.EMPTY
        for (i in 0 until a.frames) {
            val next = bandFor(i, a.frames, b.frames, window.last)
            val rowMin = fillRow(a, b, cost, i, next, window)
            if (rowMin > limit) return Float.POSITIVE_INFINITY
            window = next
            swapRows()
        }
        // The end cell can lie outside the last row's band only in degenerate cases such as one frame against a
        // long sequence. Then no path reaches it, and the buffer holds stale data, so report no match.
        if (b.frames - 1 !in window) return Float.POSITIVE_INFINITY
        return previous[b.frames - 1] / (a.frames + b.frames)
    }

    /** Half width `r` of the band for sequences of [n] and [m] frames. */
    public fun bandWidth(n: Int, m: Int): Int =
        max(config.dtwMinBand, ceil(config.dtwBandFraction * max(n, m)).toInt())

    /** Inclusive column range of row [i] inside the band. [previousHigh] is the last column of row `i - 1`. */
    internal fun bandFor(i: Int, n: Int, m: Int, previousHigh: Int): IntRange {
        val r = bandWidth(n, m)
        val centre = if (n > 1) i.toDouble() * (m - 1) / (n - 1) else 0.0
        var low = max(0, ceil(centre - r).toInt())
        val high = min(m - 1, floor(centre + r).toInt())
        if (i > 0) low = min(low, previousHigh + 1)
        return low..high
    }

    private fun ensureBuffers(columns: Int) {
        if (previous.size < columns) {
            previous = FloatArray(columns)
            current = FloatArray(columns)
        }
    }

    private fun swapRows() {
        val tmp = previous
        previous = current
        current = tmp
    }

    /**
     * Fills [current] for row [i] over [window] and returns the smallest value in the row. Cells of [previous]
     * outside [above] hold stale values and are treated as unreachable.
     */
    private fun fillRow(
        a: FeatureMatrix,
        b: FeatureMatrix,
        cost: LocalCost,
        i: Int,
        window: IntRange,
        above: IntRange,
    ): Float {
        var rowMin = Float.POSITIVE_INFINITY
        var left = Float.POSITIVE_INFINITY
        for (j in window) {
            val local = localCost(a, b, i, j, cost)
            val up = if (j in above) previous[j] else Float.POSITIVE_INFINITY
            val diagonal = if (j - 1 in above) previous[j - 1] else Float.POSITIVE_INFINITY
            val origin = if (i == 0 && j == 0) 0f else min(left, min(up, diagonal))
            val value = origin + local
            current[j] = value
            left = value
            rowMin = min(rowMin, value)
        }
        return rowMin
    }

    private fun localCost(a: FeatureMatrix, b: FeatureMatrix, i: Int, j: Int, cost: LocalCost): Float {
        val oa = a.offset(i)
        val ob = b.offset(j)
        var sum = 0f
        return when (cost) {
            LocalCost.EUCLIDEAN -> {
                for (d in 0 until a.dim) {
                    val diff = a.data[oa + d] - b.data[ob + d]
                    sum += diff * diff
                }
                sqrt(sum)
            }

            LocalCost.COSINE -> {
                for (d in 0 until a.dim) sum += a.data[oa + d] * b.data[ob + d]
                1f - sum
            }
        }
    }
}
