package app.puriyum.core.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Sample rate conversion with a Hann-windowed sinc kernel.
 *
 * Used to bring imported or recorded audio to the 16 kHz that all features assume, and to build time-stretched
 * augmentations. When lowering the rate the kernel cutoff is lowered too, which prevents aliasing.
 *
 * @property zeroCrossings Number of sinc lobes on each side of the kernel. More is sharper and slower.
 */
public class Resampler(
    private val zeroCrossings: Int = DEFAULT_ZERO_CROSSINGS,
) {
    init {
        require(zeroCrossings >= 1) { "zeroCrossings must be positive" }
    }

    /**
     * Converts [input] from [fromRate] to [toRate] hertz.
     *
     * @return A new array of about `input.size * toRate / fromRate` samples. Empty input gives empty output.
     */
    public fun resample(input: FloatArray, fromRate: Int, toRate: Int = Wav.SAMPLE_RATE): FloatArray {
        require(fromRate > 0 && toRate > 0) { "Sample rates must be positive" }
        if (input.isEmpty() || fromRate == toRate) return input.copyOf()
        val ratio = toRate.toDouble() / fromRate
        val outputLength = (input.size * ratio).roundToInt()
        return FloatArray(outputLength) { sampleAt(input, it / ratio, min(1.0, ratio)) }
    }

    /**
     * Interpolates [input] at the fractional index [position] with the kernel of cutoff [cutoff] (1 is Nyquist).
     */
    private fun sampleAt(input: FloatArray, position: Double, cutoff: Double): Float {
        val reach = zeroCrossings / cutoff
        val first = floor(position - reach).toInt() + 1
        val last = floor(position + reach).toInt()
        var sum = 0.0
        for (n in maxOf(first, 0)..min(last, input.size - 1)) {
            val offset = n - position
            sum += input[n] * cutoff * sinc(cutoff * offset) * hann(offset / reach)
        }
        return sum.toFloat()
    }

    private fun sinc(x: Double): Double = if (x == 0.0) 1.0 else sin(PI * x) / (PI * x)

    private fun hann(x: Double): Double = if (x <= -1.0 || x >= 1.0) 0.0 else HALF + HALF * cos(PI * x)

    private companion object {
        const val DEFAULT_ZERO_CROSSINGS = 16
        const val HALF = 0.5
    }
}
