package app.puriyum.core.dsp

import com.google.common.truth.Truth.assertThat
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertFailsWith

class ResamplerAugmentationsTest {
    private fun sine(hz: Double, rate: Int, seconds: Double): FloatArray =
        FloatArray((rate * seconds).toInt()) { sin(2.0 * PI * hz * it / rate).toFloat() * 0.5f }

    private fun peakFrequency(samples: FloatArray, rate: Int): Double {
        val size = 4096
        val frame = DoubleArray(size) { samples[it + 2000].toDouble() }
        val power = DoubleArray(size / 2 + 1)
        Fft(size).powerSpectrum(frame, power)
        return power.indices.maxBy { power[it] }.toDouble() * rate / size
    }

    @Test
    fun downsamplingKeepsFrequencyAndLength() {
        val input = sine(440.0, 48_000, 1.0)

        val output = Resampler().resample(input, 48_000, 16_000)

        assertThat(output.size).isEqualTo(16_000)
        assertThat(peakFrequency(output, 16_000)).isWithin(8.0).of(440.0)
    }

    @Test
    fun upsamplingKeepsFrequency() {
        val output = Resampler().resample(sine(300.0, 8_000, 1.0), 8_000, 16_000)

        assertThat(output.size).isEqualTo(16_000)
        assertThat(peakFrequency(output, 16_000)).isWithin(8.0).of(300.0)
    }

    @Test
    fun aliasingComponentsAreRemovedWhenDownsampling() {
        // 12 kHz is above the 8 kHz Nyquist of the 16 kHz target and would alias to 4 kHz without a filter.
        val output = Resampler().resample(sine(12_000.0, 48_000, 1.0), 48_000, 16_000)

        val rms = kotlin.math.sqrt(output.drop(1000).dropLast(1000).sumOf { it.toDouble() * it } / (output.size - 2000))
        assertThat(rms).isLessThan(0.01)
    }

    @Test
    fun sameRateAndEmptyInputAreHandled() {
        val input = sine(100.0, 16_000, 0.1)
        assertThat(Resampler().resample(input, 16_000)).isEqualTo(input)
        assertThat(Resampler().resample(FloatArray(0), 8_000)).isEmpty()
        assertFailsWith<IllegalArgumentException> { Resampler().resample(input, 0) }
        assertFailsWith<IllegalArgumentException> { Resampler(0) }
    }

    @Test
    fun gainChangeScalesAndLimits() {
        val augment = Augmentations(seed = 1)
        val out = augment.changeGain(floatArrayOf(0.1f, 0.9f, -0.9f), 6f)

        assertThat(out[0]).isWithin(1e-3f).of(0.1995f)
        assertThat(out[1]).isEqualTo(1f)
        assertThat(out[2]).isEqualTo(-1f)
    }

    @Test
    fun noiseHitsTheRequestedSnr() {
        val clean = sine(200.0, 16_000, 2.0)
        val noisy = Augmentations(seed = 3).addNoise(clean, snrDb = 10f)

        val signal = clean.sumOf { it.toDouble() * it }
        val noise = clean.indices.sumOf { (noisy[it] - clean[it]).toDouble().let { d -> d * d } }
        assertThat(10 * log10(signal / noise)).isWithin(0.5).of(10.0)
    }

    @Test
    fun sameSeedGivesSameNoiseAndDifferentSeedDiffers() {
        val clean = sine(200.0, 16_000, 0.5)

        val a = Augmentations(seed = 9).addNoise(clean, 20f)
        val b = Augmentations(seed = 9).addNoise(clean, 20f)
        val c = Augmentations(seed = 10).addNoise(clean, 20f)

        assertThat(a).isEqualTo(b)
        assertThat(a).isNotEqualTo(c)
        assertThat(Augmentations(1).addNoise(FloatArray(10), 10f)).isEqualTo(FloatArray(10))
        assertThat(Augmentations(1).addNoise(FloatArray(0), 10f)).isEmpty()
    }

    @Test
    fun stretchChangesDurationByTheFactor() {
        val input = sine(200.0, 16_000, 1.0)

        assertThat(abs(Augmentations(1).stretch(input, 1.25f).size - 20_000)).isAtMost(1)
        assertThat(abs(Augmentations(1).stretch(input, 0.8f).size - 12_800)).isAtMost(1)
        assertFailsWith<IllegalArgumentException> { Augmentations(1).stretch(input, 0f) }
    }
}
