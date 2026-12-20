package app.puriyum.core.recognition

import com.google.common.truth.Truth.assertThat
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertFailsWith

class EmbeddingPoolingTest {
    private val pooling = EmbeddingPooling()

    @Test
    fun `keeps ceil of speech seconds times 50 plus 2 frames`() {
        assertThat(pooling.framesToKeep(1.0f, available = 1_500)).isEqualTo(52)
        assertThat(pooling.framesToKeep(0.51f, available = 1_500)).isEqualTo(28)
        assertThat(pooling.framesToKeep(0f, available = 1_500)).isEqualTo(2)
    }

    @Test
    fun `caps at 1500 frames and at the frames available`() {
        assertThat(pooling.framesToKeep(60f, available = 1_500)).isEqualTo(1_500)
        assertThat(pooling.framesToKeep(2f, available = 40)).isEqualTo(40)
    }

    @Test
    fun `rejects negative speech seconds`() {
        assertFailsWith<IllegalArgumentException> { pooling.framesToKeep(-1f, 10) }
    }

    @Test
    fun `averages pairs and keeps a lone last frame`() {
        val raw = arrayOf(floatArrayOf(1f, 0f), floatArrayOf(3f, 2f), floatArrayOf(5f, 5f))
        val pooled = pooling.averagePairs(raw)
        assertThat(pooled).hasLength(2)
        assertThat(pooled[0]).usingTolerance(1e-6).containsExactly(floatArrayOf(2f, 1f)).inOrder()
        assertThat(pooled[1]).usingTolerance(1e-6).containsExactly(floatArrayOf(5f, 5f)).inOrder()
        assertThat(raw[0][0]).isEqualTo(1f)
    }

    @Test
    fun `averaging only the first count rows`() {
        val raw = Array(6) { floatArrayOf(it.toFloat()) }
        assertThat(pooling.averagePairs(raw, count = 4)).hasLength(2)
        assertFailsWith<IllegalArgumentException> { pooling.averagePairs(raw, count = 0) }
    }

    @Test
    fun `normalise gives unit length and leaves zero vectors alone`() {
        val v = floatArrayOf(3f, 4f)
        pooling.normalise(v)
        assertThat(v[0]).isWithin(1e-6f).of(0.6f)
        assertThat(v[1]).isWithin(1e-6f).of(0.8f)
        val zero = FloatArray(3)
        pooling.normalise(zero)
        assertThat(zero.toList()).containsExactly(0f, 0f, 0f)
    }

    @Test
    fun `pooled vector is normalised mean then population std`() {
        val frames = arrayOf(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f))
        val pooled = pooling.pool(frames)
        // mean = (0.5, 0.5), std = (0.5, 0.5), normalised to 0.5 each.
        assertThat(pooled).hasLength(4)
        for (v in pooled) assertThat(v).isWithin(1e-6f).of(0.5f)
    }

    @Test
    fun `pooling a subset uses only those rows`() {
        val frames = arrayOf(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f), floatArrayOf(1f, 0f))
        val pooled = pooling.pool(frames, intArrayOf(0, 2))
        // mean (1, 0), std (0, 0).
        assertThat(pooled[0]).isWithin(1e-6f).of(1f)
        assertThat(pooled[1]).isWithin(1e-6f).of(0f)
        assertThat(pooled[2]).isWithin(1e-6f).of(0f)
        assertFailsWith<IllegalArgumentException> { pooling.pool(frames, IntArray(0)) }
    }

    @Test
    fun `encode applies the full rule from 12-3`() {
        val raw = Array(200) { r -> FloatArray(8) { k -> (r + k + 1).toFloat() } }
        val utterance = pooling.encode(raw, speechSeconds = 1f)
        assertThat(utterance.frames).hasLength(26)
        for (frame in utterance.frames) assertThat(norm(frame)).isWithin(1e-5f).of(1f)
        assertThat(utterance.pooled).hasLength(16)
        assertThat(norm(utterance.pooled)).isWithin(1e-5f).of(1f)
    }

    @Test
    fun `encode rejects empty output`() {
        assertFailsWith<IllegalArgumentException> { pooling.encode(emptyArray(), 1f) }
    }

    private fun norm(v: FloatArray): Float = sqrt(v.sumOf { it.toDouble() * it }).toFloat()
}
