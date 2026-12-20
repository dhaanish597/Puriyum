package app.puriyum.core.data

import app.puriyum.core.data.codec.FloatCodec
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FloatCodecTest {
    @Test
    fun float32RoundTripPreservesExactValues() {
        val values = floatArrayOf(0f, -0f, 1f, -3.1415927f, 1e-6f, 1e6f, Float.MAX_VALUE, -Float.MAX_VALUE)
        val encoded = FloatCodec.encodeFloat32(values)
        assertThat(encoded.size).isEqualTo(values.size * Float.SIZE_BYTES)
        assertThat(FloatCodec.decodeFloat32(encoded)).isEqualTo(values)
    }

    @Test
    fun float32RoundTripHandlesEmptyAndSpecialValues() {
        assertThat(FloatCodec.decodeFloat32(FloatCodec.encodeFloat32(floatArrayOf()))).isEmpty()
        val specials = floatArrayOf(Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NaN)
        val decoded = FloatCodec.decodeFloat32(FloatCodec.encodeFloat32(specials))
        assertThat(decoded[0]).isEqualTo(Float.POSITIVE_INFINITY)
        assertThat(decoded[1]).isEqualTo(Float.NEGATIVE_INFINITY)
        assertThat(decoded[2].isNaN()).isTrue()
    }

    @Test
    fun float16RoundTripWithinHalfPrecisionTolerance() {
        val values = floatArrayOf(0f, -0f, 1f, -1f, 0.5f, 3.14f, -12.25f, 100.5f)
        val encoded = FloatCodec.encodeHalf(values)
        assertThat(encoded.size).isEqualTo(values.size * 2)
        val decoded = FloatCodec.decodeHalf(encoded)
        assertThat(decoded.size).isEqualTo(values.size)
        values.zip(decoded).forEach { (expected, actual) ->
            assertThat(actual).isWithin(0.01f).of(expected)
        }
    }

    @Test
    fun float16RoundTripHandlesEmptyAndEdgeValues() {
        assertThat(FloatCodec.decodeHalf(FloatCodec.encodeHalf(floatArrayOf()))).isEmpty()
        val edges = floatArrayOf(Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NaN, 1e-7f)
        val decoded = FloatCodec.decodeHalf(FloatCodec.encodeHalf(edges))
        assertThat(decoded[0]).isEqualTo(Float.POSITIVE_INFINITY)
        assertThat(decoded[1]).isEqualTo(Float.NEGATIVE_INFINITY)
        assertThat(decoded[2].isNaN()).isTrue()
        assertThat(decoded[3]).isWithin(1e-5f).of(0f)
    }

    @Test
    fun phraseOrderJsonRoundTripPreservesOrder() {
        val ids = listOf("health.bp_tablet", "needs.water", "emergency.help")
        val json = FloatCodec.encodePhraseOrder(ids)
        assertThat(FloatCodec.decodePhraseOrder(json)).isEqualTo(ids)
        assertThat(FloatCodec.decodePhraseOrder(FloatCodec.encodePhraseOrder(emptyList()))).isEmpty()
    }
}
