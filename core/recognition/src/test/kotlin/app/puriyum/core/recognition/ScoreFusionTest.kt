package app.puriyum.core.recognition

import com.google.common.truth.Truth.assertThat
import kotlin.math.exp
import kotlin.math.ln
import kotlin.test.Test
import kotlin.test.assertFailsWith

class ScoreFusionTest {
    private val fusion = ScoreFusion()
    private val ids = SyntheticEmbeddings.ids(3)

    private fun z(values: FloatArray): DoubleArray {
        val mean = values.average()
        val std = kotlin.math.sqrt(values.map { (it - mean) * (it - mean) }.average())
        return DoubleArray(values.size) { (values[it] - mean) / std }
    }

    @Test
    fun `fused probabilities follow the weighted z scores`() {
        val dM = floatArrayOf(1f, 2f, 4f)
        val dE = floatArrayOf(0.2f, 0.9f, 0.5f)
        val head = floatArrayOf(ln(0.7f), ln(0.1f), ln(0.2f))
        val w = FusionWeights(0.3f, 0.45f, 0.25f)
        val zm = z(FloatArray(3) { -dM[it] })
        val ze = z(FloatArray(3) { -dE[it] })
        val zh = z(head)
        val f = DoubleArray(3) { 0.3 * zm[it] + 0.45 * ze[it] + 0.25 * zh[it] }
        val temperature = 1.5f
        val denominator = f.sumOf { exp(it / temperature) }
        val actual = fusion.probabilities(dM, dE, head, w, temperature)
        for (i in 0..2) assertThat(actual[i]).isWithin(1e-5f).of((exp(f[i] / temperature) / denominator).toFloat())
        assertThat(actual.sum()).isWithin(1e-5f).of(1f)
    }

    @Test
    fun `smallest distance wins and higher temperature flattens`() {
        val dM = floatArrayOf(3f, 1f, 3f)
        val dE = floatArrayOf(0.9f, 0.1f, 0.8f)
        val head = floatArrayOf(-3f, -0.1f, -3f)
        val sharp = fusion.probabilities(dM, dE, head, temperature = 0.5f)
        val flat = fusion.probabilities(dM, dE, head, temperature = 3f)
        assertThat(sharp[1]).isGreaterThan(flat[1])
        assertThat(sharp.indices.maxByOrNull { sharp[it] }).isEqualTo(1)
    }

    @Test
    fun `without embeddings the fallback is the standardised mfcc score`() {
        val dM = floatArrayOf(1f, 2f, 4f)
        val fallback = fusion.probabilities(dM, null, null)
        val mfccOnly =
            fusion.probabilities(
                dM,
                floatArrayOf(1f, 1f, 1f),
                floatArrayOf(0f, 0f, 0f),
                FusionWeights(1f, 0f, 0f),
            )
        for (i in 0..2) assertThat(fallback[i]).isWithin(1e-6f).of(mfccOnly[i])
    }

    @Test
    fun `identical scores give uniform probabilities thanks to the std floor`() {
        val p = fusion.probabilities(floatArrayOf(2f, 2f, 2f), floatArrayOf(1f, 1f, 1f), floatArrayOf(-1f, -1f, -1f))
        for (v in p) assertThat(v).isWithin(1e-6f).of(1f / 3f)
    }

    @Test
    fun `missing head renormalises the remaining weights`() {
        val dM = floatArrayOf(1f, 2f, 4f)
        val dE = floatArrayOf(0.2f, 0.9f, 0.5f)
        val noHead = fusion.probabilities(dM, dE, null, FusionWeights(0.25f, 0.25f, 0.5f))
        val explicit = fusion.probabilities(dM, dE, null, FusionWeights(0.5f, 0.5f, 0f))
        assertThat(noHead.sum()).isWithin(1e-5f).of(1f)
        for (i in noHead.indices) assertThat(noHead[i]).isWithin(1e-5f).of(explicit[i])
    }

    @Test
    fun `rank sorts candidates and keeps their distances`() {
        val ranked =
            fusion.rank(
                ids,
                floatArrayOf(3f, 1f, 2f),
                floatArrayOf(0.9f, 0.1f, 0.5f),
                floatArrayOf(-3f, -0.2f, -1f),
            )
        assertThat(ranked.map { it.phraseId }).containsExactly(ids[1], ids[2], ids[0]).inOrder()
        assertThat(ranked[0].embeddingDistance).isEqualTo(0.1f)
        assertThat(ranked[0].mfccDistance).isEqualTo(1f)
        val noEmb = fusion.rank(ids, floatArrayOf(3f, 1f, 2f), null, null)
        assertThat(noEmb[0].embeddingDistance).isNull()
    }

    @Test
    fun `rejects bad shapes and non finite scores`() {
        assertFailsWith<IllegalArgumentException> { fusion.probabilities(FloatArray(0), null, null) }
        assertFailsWith<IllegalArgumentException> { fusion.probabilities(FloatArray(3), FloatArray(2), null) }
        assertFailsWith<IllegalArgumentException> { fusion.probabilities(FloatArray(3), FloatArray(3), FloatArray(2)) }
        assertFailsWith<IllegalArgumentException> {
            fusion.probabilities(floatArrayOf(1f, Float.POSITIVE_INFINITY, 2f), null, null)
        }
        assertFailsWith<IllegalArgumentException> { fusion.rank(ids, FloatArray(2), null, null) }
        assertFailsWith<IllegalArgumentException> { fusion.probabilities(FloatArray(3), null, null, temperature = 0f) }
    }
}
