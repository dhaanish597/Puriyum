package app.puriyum.core.dsp

import com.google.common.truth.Truth.assertThat
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertFailsWith

class HalfFloatTest {
    private fun bits(value: Float): Int = value.toHalfBits().toInt() and 0xFFFF

    @Test
    fun knownEncodings() {
        assertThat(bits(0f)).isEqualTo(0x0000)
        assertThat(bits(-0f)).isEqualTo(0x8000)
        assertThat(bits(1f)).isEqualTo(0x3C00)
        assertThat(bits(-2f)).isEqualTo(0xC000)
        assertThat(bits(0.5f)).isEqualTo(0x3800)
        assertThat(bits(65504f)).isEqualTo(0x7BFF)
        assertThat(bits(Float.POSITIVE_INFINITY)).isEqualTo(0x7C00)
        assertThat(bits(Float.NEGATIVE_INFINITY)).isEqualTo(0xFC00)
        assertThat(bits(6.1035156e-5f)).isEqualTo(0x0400)
    }

    @Test
    fun subnormals() {
        val smallest = 5.9604645e-8f
        assertThat(bits(smallest)).isEqualTo(0x0001)
        assertThat(bits(-smallest)).isEqualTo(0x8001)
        assertThat(bits(smallest * 1023)).isEqualTo(0x03FF)
        assertThat(bits(smallest * 0.5f)).isEqualTo(0x0000)
        assertThat(bits(smallest * 0.51f)).isEqualTo(0x0001)
        assertThat(bits(smallest * 1.5f)).isEqualTo(0x0002)
        assertThat(bits(Float.MIN_VALUE)).isEqualTo(0x0000)
        assertThat(0x0001.toShort().halfBitsToFloat()).isEqualTo(smallest)
    }

    @Test
    fun overflowAndRounding() {
        assertThat(bits(65520f)).isEqualTo(0x7C00)
        assertThat(bits(65519f)).isEqualTo(0x7BFF)
        assertThat(bits(1e10f)).isEqualTo(0x7C00)
        // 1 + 2^-11 is a tie between 1.0 and 1 + 2^-10, and ties go to the even mantissa (1.0).
        assertThat(bits(1f + 1f / 2048f)).isEqualTo(0x3C00)
        assertThat(bits(1f + 3f / 2048f)).isEqualTo(0x3C02)
    }

    @Test
    fun nanStaysNan() {
        assertThat(
            Float.NaN
                .toHalfBits()
                .halfBitsToFloat()
                .isNaN(),
        ).isTrue()
        assertThat(0x7E00.toShort().halfBitsToFloat().isNaN()).isTrue()
        assertThat(0x7C01.toShort().halfBitsToFloat().isNaN()).isTrue()
        assertThat(0x7C00.toShort().halfBitsToFloat()).isEqualTo(Float.POSITIVE_INFINITY)
        assertThat(0xFC00.toShort().halfBitsToFloat()).isEqualTo(Float.NEGATIVE_INFINITY)
    }

    @Test
    fun everyHalfValueRoundTripsExactly() {
        for (pattern in 0..0xFFFF) {
            val half = pattern.toShort()
            val value = half.halfBitsToFloat()
            if (value.isNaN()) continue
            assertThat(value.toHalfBits()).isEqualTo(half)
        }
    }

    @Test
    fun negativeZeroKeepsItsSign() {
        assertThat(1f / 0x8000.toShort().halfBitsToFloat()).isEqualTo(Float.NEGATIVE_INFINITY)
    }

    @Test
    fun relativeErrorOfRandomValuesIsBelowHalfPrecision() {
        val random = Random(5)
        repeat(5_000) {
            val value = (random.nextFloat() - 0.5f) * 200f
            val back = value.toHalfBits().halfBitsToFloat()
            assertThat(kotlin.math.abs(back - value)).isAtMost(kotlin.math.abs(value) / 1024f + 1e-7f)
        }
    }

    @Test
    fun halfArrayPackingIsLittleEndianAndRoundTrips() {
        val values = floatArrayOf(1f, -2f, 0.5f, 65504f)

        val bytes = values.toHalfBytes()

        assertThat(bytes.size).isEqualTo(8)
        assertThat(bytes.take(2)).containsExactly(0x00.toByte(), 0x3C.toByte()).inOrder()
        assertThat(bytes.halfBytesToFloats()).isEqualTo(values)
        assertFailsWith<IllegalArgumentException> { ByteArray(3).halfBytesToFloats() }
    }

    @Test
    fun float32PackingIsLittleEndianAndRoundTrips() {
        val values = floatArrayOf(1f, -2.5f, 3.14159f, Float.MIN_VALUE)

        val bytes = values.toFloat32Bytes()

        assertThat(bytes.size).isEqualTo(16)
        assertThat(bytes.take(4)).containsExactly(0x00.toByte(), 0x00.toByte(), 0x80.toByte(), 0x3F.toByte()).inOrder()
        assertThat(bytes.float32BytesToFloats()).isEqualTo(values)
        assertFailsWith<IllegalArgumentException> { ByteArray(6).float32BytesToFloats() }
    }
}
