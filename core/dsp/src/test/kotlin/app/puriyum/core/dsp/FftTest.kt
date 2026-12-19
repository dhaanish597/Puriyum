package app.puriyum.core.dsp

import com.google.common.truth.Truth.assertThat
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertFailsWith

class FftTest {
    private val maxError = 1e-4

    private fun naiveDft(real: DoubleArray, imag: DoubleArray): Pair<DoubleArray, DoubleArray> {
        val n = real.size
        val outRe = DoubleArray(n)
        val outIm = DoubleArray(n)
        for (k in 0 until n) {
            for (t in 0 until n) {
                val angle = -2.0 * PI * k * t / n
                outRe[k] += real[t] * cos(angle) - imag[t] * sin(angle)
                outIm[k] += real[t] * sin(angle) + imag[t] * cos(angle)
            }
        }
        return outRe to outIm
    }

    @Test
    fun matchesNaiveDftForSizes8To1024() {
        val random = Random(1)
        var size = 8
        while (size <= 1024) {
            // Arrange
            val real = DoubleArray(size) { random.nextDouble(-1.0, 1.0) }
            val imag = DoubleArray(size) { random.nextDouble(-1.0, 1.0) }
            val (expectedRe, expectedIm) = naiveDft(real, imag)
            // Act
            Fft(size).transform(real, imag)
            // Assert
            assertThat(GoldenData.maxAbsDiff(expectedRe, real)).isLessThan(maxError)
            assertThat(GoldenData.maxAbsDiff(expectedIm, imag)).isLessThan(maxError)
            size *= 2
        }
    }

    @Test
    fun inverseRecoversInput() {
        val random = Random(2)
        val real = DoubleArray(256) { random.nextDouble() }
        val imag = DoubleArray(256) { random.nextDouble() }
        val originalRe = real.copyOf()
        val originalIm = imag.copyOf()
        val fft = Fft(256)

        fft.transform(real, imag)
        fft.inverse(real, imag)

        assertThat(GoldenData.maxAbsDiff(originalRe, real)).isLessThan(1e-12)
        assertThat(GoldenData.maxAbsDiff(originalIm, imag)).isLessThan(1e-12)
    }

    @Test
    fun powerSpectrumOfRealFrameMatchesNaiveAndZeroPads() {
        val random = Random(3)
        val frame = DoubleArray(100) { random.nextDouble(-1.0, 1.0) }
        val padded = frame.copyOf(128)
        val (re, im) = naiveDft(padded, DoubleArray(128))
        val expected = DoubleArray(65) { re[it] * re[it] + im[it] * im[it] }
        val actual = DoubleArray(65)

        Fft(128).powerSpectrum(frame, actual)

        assertThat(GoldenData.maxAbsDiff(expected, actual)).isLessThan(maxError)
    }

    @Test
    fun rejectsNonPowerOfTwoAndWrongLengths() {
        assertFailsWith<IllegalArgumentException> { Fft(12) }
        assertFailsWith<IllegalArgumentException> { Fft(8).transform(DoubleArray(4), DoubleArray(4)) }
        val untouched = DoubleArray(4) { 1.0 }
        assertFailsWith<IllegalArgumentException> { Fft(8).inverse(DoubleArray(8), untouched) }
        assertThat(untouched.toList()).containsExactly(1.0, 1.0, 1.0, 1.0)
        assertFailsWith<IllegalArgumentException> { Fft(8).powerSpectrum(DoubleArray(9), DoubleArray(5)) }
        assertFailsWith<IllegalArgumentException> { Fft(8).powerSpectrum(DoubleArray(8), DoubleArray(4)) }
    }

    @Test
    fun bluesteinMatchesNaiveDftForSize400() {
        val random = Random(4)
        val frame = DoubleArray(400) { random.nextDouble(-1.0, 1.0) }
        val (re, im) = naiveDft(frame, DoubleArray(400))
        val expected = DoubleArray(201) { re[it] * re[it] + im[it] * im[it] }
        val actual = DoubleArray(201)

        BluesteinFft(400).powerSpectrum(frame, actual)

        val relative = (0..200).maxOf { abs(expected[it] - actual[it]) / (expected[it] + 1.0) }
        assertThat(relative).isLessThan(1e-9)
    }

    @Test
    fun hammingAndHannMatchKnownValues() {
        val hamming = Windows.hamming(400)
        val hann = Windows.hannPeriodic(400)

        assertThat(hamming[0]).isWithin(1e-12).of(0.08)
        assertThat(hamming[399]).isWithin(1e-12).of(0.08)
        assertThat(hamming[1]).isWithin(1e-12).of(hamming[398])
        assertThat(hann[0]).isEqualTo(0.0)
        assertThat(hann[200]).isWithin(1e-12).of(1.0)
        assertThat(hann[1]).isWithin(1e-12).of(hann[399])
        assertThat(Windows.hamming(1).toList()).containsExactly(1.0)
        assertFailsWith<IllegalArgumentException> { Windows.hamming(0) }
        assertFailsWith<IllegalArgumentException> { Windows.hannPeriodic(0) }
    }
}
