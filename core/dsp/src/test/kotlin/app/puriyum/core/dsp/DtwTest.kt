package app.puriyum.core.dsp

import com.google.common.truth.Truth.assertThat
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertFailsWith

class DtwTest {
    private val dtw = Dtw()

    private fun random(frames: Int, dim: Int, seed: Int): FeatureMatrix {
        val r = Random(seed)
        return FeatureMatrix(frames, dim, FloatArray(frames * dim) { r.nextFloat() })
    }

    private fun ramp(frames: Int): FeatureMatrix = FeatureMatrix(frames, 1, FloatArray(frames) { it.toFloat() })

    private fun euclidean(a: FeatureMatrix, b: FeatureMatrix, i: Int, j: Int): Float {
        var diff = 0f
        for (k in 0 until a.dim) diff += (a[i, k] - b[j, k]).let { it * it }
        return sqrt(diff)
    }

    private fun cheapestPredecessor(d: Array<FloatArray>, i: Int, j: Int): Float {
        if (i == 0 && j == 0) return 0f
        val inf = Float.POSITIVE_INFINITY
        val up = if (i > 0) d[i - 1][j] else inf
        val left = if (j > 0) d[i][j - 1] else inf
        val diagonal = if (i > 0 && j > 0) d[i - 1][j - 1] else inf
        return minOf(up, left, diagonal)
    }

    /** Reference DTW on the full matrix restricted to `|i - j| <= band`, for equal lengths. */
    private fun referenceBanded(a: FeatureMatrix, b: FeatureMatrix, band: Int): Float {
        val d = Array(a.frames) { FloatArray(b.frames) { Float.POSITIVE_INFINITY } }
        for (i in 0 until a.frames) {
            for (j in maxOf(0, i - band)..minOf(b.frames - 1, i + band)) {
                d[i][j] = cheapestPredecessor(d, i, j) + euclidean(a, b, i, j)
            }
        }
        return d[a.frames - 1][b.frames - 1] / (a.frames + b.frames)
    }

    private fun predecessorCost(d: Array<DoubleArray>, i: Int, j: Int): Double {
        if (i == 0 && j == 0) return 0.0
        val inf = Double.POSITIVE_INFINITY
        return minOf(
            if (i > 0) d[i - 1][j] else inf,
            if (j > 0) d[i][j - 1] else inf,
            if (i > 0 && j > 0) d[i - 1][j - 1] else inf,
        )
    }

    private fun localDouble(a: FeatureMatrix, b: FeatureMatrix, i: Int, j: Int): Double =
        sqrt((0 until a.dim).sumOf { k -> (a[i, k] - b[j, k]).toDouble().let { it * it } })

    /** Independent full-matrix DTW (doubles) with the D-012 band: `|j - i (m-1)/(n-1)| <= r`, plus widening. */
    private fun referenceDiagonal(a: FeatureMatrix, b: FeatureMatrix): Double {
        val n = a.frames
        val m = b.frames
        val r = maxOf(8, ceil(0.25 * maxOf(n, m)).toInt())
        val slope = if (n > 1) (m - 1).toDouble() / (n - 1) else 0.0
        val d = Array(n) { DoubleArray(m) { Double.POSITIVE_INFINITY } }
        var previousHigh = -1
        for (i in 0 until n) {
            val low = maxOf(0, ceil(i * slope - r).toInt()).let { if (i > 0) minOf(it, previousHigh + 1) else it }
            val high = minOf(m - 1, floor(i * slope + r).toInt())
            for (j in low..high) d[i][j] = predecessorCost(d, i, j) + localDouble(a, b, i, j)
            previousHigh = high
        }
        return d[n - 1][m - 1] / (n + m)
    }

    @Test
    fun identityDistanceIsZero() {
        val a = random(50, 39, 1)
        assertThat(dtw.distance(a, a)).isEqualTo(0f)
    }

    @Test
    fun distanceIsSymmetric() {
        val a = random(50, 8, 2)
        val b = random(50, 8, 3)
        val c = random(63, 8, 4)

        assertThat(dtw.distance(a, b)).isWithin(1e-5f).of(dtw.distance(b, a))
        assertThat(dtw.distance(a, c)).isWithin(1e-5f).of(dtw.distance(c, a))
    }

    @Test
    fun matchesReferenceInsideTheBand() {
        val a = random(60, 5, 5)
        val b = random(60, 5, 6)

        assertThat(dtw.bandWidth(60, 60)).isEqualTo(15)
        assertThat(dtw.distance(a, b)).isWithin(1e-4f).of(referenceBanded(a, b, 15))
    }

    @Test
    fun bandIsRespected() {
        // A pattern shifted by 30 frames cannot be aligned inside a band of 25 frames.
        val pattern = FloatArray(100) { if (it in 20..30) 5f else 0f }
        val shifted = FloatArray(100) { if (it in 50..60) 5f else 0f }
        val a = FeatureMatrix(100, 1, pattern)
        val b = FeatureMatrix(100, 1, shifted)

        val banded = dtw.distance(a, b)
        val unconstrained = referenceBanded(a, b, band = 100)

        assertThat(banded).isWithin(1e-4f).of(referenceBanded(a, b, 25))
        assertThat(banded).isGreaterThan(unconstrained + 0.1f)
    }

    @Test
    fun unequalLengthsMatchIndependentDiagonalBandReference() {
        for ((n, m) in listOf(60 to 90, 90 to 60, 100 to 50, 50 to 100, 30 to 31, 31 to 30, 40 to 40)) {
            val a = random(n, 4, n)
            val b = random(m, 4, m + 1000)

            val actual = dtw.distance(a, b).toDouble()

            assertThat(actual).isWithin(1e-6).of(referenceDiagonal(a, b))
        }
    }

    @Test
    fun steepSlopeWidensRowsSoTheBandStaysConnected() {
        // 2 frames against 100: the line jumps 99 columns, more than 2r + 1 = 51, so row 1 starts at column 26.
        for ((n, m) in listOf(2 to 100, 100 to 2, 3 to 90)) {
            val a = random(n, 3, n)
            val b = random(m, 3, m + 5)

            val actual = dtw.distance(a, b).toDouble()

            assertThat(actual.isFinite()).isTrue()
            assertThat(actual).isWithin(1e-6).of(referenceDiagonal(a, b))
        }
    }

    @Test
    fun oneFrameAgainstALongSequenceIsInfiniteNotStale() {
        val long = random(100, 3, 1)
        val one = random(1, 3, 2)
        dtw.distance(long, long) // leaves non-zero data in the row buffers

        assertThat(dtw.distance(one, long)).isEqualTo(Float.POSITIVE_INFINITY)
        // The other order is connected: every row of the long sequence maps to the single column.
        assertThat(dtw.distance(long, one).isFinite()).isTrue()
        assertThat(dtw.distance(one, random(9, 3, 3)).isFinite()).isTrue()
    }

    @Test
    fun minimumBandIsEight() {
        assertThat(dtw.bandWidth(10, 10)).isEqualTo(8)
        assertThat(dtw.bandWidth(100, 40)).isEqualTo(25)
        assertThat(dtw.bandWidth(101, 40)).isEqualTo(26)
    }

    @Test
    fun veryDifferentLengthsStillReachTheEndCell() {
        val short = random(3, 4, 7)
        val long = random(100, 4, 8)

        assertThat(dtw.distance(short, long).isFinite()).isTrue()
        assertThat(dtw.distance(long, short).isFinite()).isTrue()
        assertThat(dtw.distance(random(1, 4, 9), random(1, 4, 10)).isFinite()).isTrue()
    }

    @Test
    fun warpedCopyIsCloserThanARandomSequence() {
        val base = ramp(60)
        val stretched = FeatureMatrix(72, 1, FloatArray(72) { it * 59f / 71f })

        val near = dtw.distance(base, stretched)
        val far = dtw.distance(base, FeatureMatrix(60, 1, FloatArray(60) { 100f - it }))

        assertThat(near).isLessThan(far)
    }

    @Test
    fun cosineCostOfIdenticalNormalisedFramesIsZero() {
        val frames = FeatureMatrix(10, 2, FloatArray(20) { if (it % 2 == 0) 0.6f else 0.8f })
        val orthogonal = FeatureMatrix(10, 2, FloatArray(20) { if (it % 2 == 0) 0.8f else -0.6f })

        assertThat(dtw.distance(frames, frames, LocalCost.COSINE)).isWithin(1e-6f).of(0f)
        assertThat(dtw.distance(frames, orthogonal, LocalCost.COSINE)).isWithin(1e-5f).of(0.5f)
    }

    @Test
    fun earlyAbandonDoesNotChangeTheArgMin() {
        val query = random(40, 6, 11)
        val offsets = listOf(3f, 2f, 5f, 1f, 4f, 0.2f, 6f, 0.5f, 8f, 0.1f, 7f)
        val templates =
            offsets.mapIndexed { index, offset ->
                val noise = random(40 + index % 7, 6, 100 + index)
                FeatureMatrix(noise.frames, 6, FloatArray(noise.data.size) { noise.data[it] + offset })
            }
        var plainBest = Float.POSITIVE_INFINITY
        var plainIndex = -1
        var abandonBest = Float.POSITIVE_INFINITY
        var abandonIndex = -1
        var abandoned = 0

        templates.forEachIndexed { index, template ->
            val full = dtw.distance(query, template)
            if (full < plainBest) {
                plainBest = full
                plainIndex = index
            }
            val fast = dtw.distance(query, template, best = abandonBest)
            if (fast == Float.POSITIVE_INFINITY) abandoned++
            if (fast < abandonBest) {
                abandonBest = fast
                abandonIndex = index
            }
        }

        assertThat(abandonIndex).isEqualTo(plainIndex)
        assertThat(abandonBest).isEqualTo(plainBest)
        assertThat(abandoned).isGreaterThan(0)
    }

    @Test
    fun invalidInputIsRejected() {
        assertFailsWith<IllegalArgumentException> { dtw.distance(random(5, 3, 1), random(5, 4, 2)) }
        assertFailsWith<IllegalArgumentException> { dtw.distance(FeatureMatrix(0, 3, FloatArray(0)), random(5, 3, 2)) }
        assertFailsWith<IllegalArgumentException> { FeatureMatrix(2, 3, FloatArray(5)) }
    }

    @Test
    fun buffersAreReusableAcrossCallsOfDifferentSize() {
        val big = random(80, 3, 20)
        val small = random(10, 3, 21)
        val first = dtw.distance(small, small)
        dtw.distance(big, big)
        assertThat(dtw.distance(small, small)).isEqualTo(first)
    }
}
