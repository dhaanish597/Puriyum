package app.puriyum.core.dsp

import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Cheap audio augmentations for building extra training views of a take. Every method returns a new array.
 * Randomness comes only from the explicit [seed], so the same seed and input always give the same output.
 *
 * @param seed Seed of the random generator used by [addNoise].
 */
public class Augmentations(
    seed: Long,
    private val resampler: Resampler = Resampler(),
) {
    private val random = Random(seed)

    /** Multiplies [samples] by [gainDb] dB and hard limits the result to [-1, 1]. */
    public fun changeGain(samples: FloatArray, gainDb: Float): FloatArray {
        val gain = Decibels.dbToAmplitude(gainDb)
        return FloatArray(samples.size) { (samples[it] * gain).coerceIn(-1f, 1f) }
    }

    /**
     * Adds white Gaussian noise so that the speech to noise power ratio is [snrDb], then limits to [-1, 1].
     * Silent input has no reference level and is returned unchanged.
     */
    public fun addNoise(samples: FloatArray, snrDb: Float): FloatArray {
        if (samples.isEmpty()) return samples.copyOf()
        val signalPower = samples.sumOf { it.toDouble() * it } / samples.size
        if (signalPower == 0.0) return samples.copyOf()
        val noiseStd = sqrt(signalPower / Decibels.dbToPowerRatio(snrDb))
        return FloatArray(samples.size) { (samples[it] + random.nextGaussian() * noiseStd).toFloat().coerceIn(-1f, 1f) }
    }

    /**
     * Stretches the duration by [factor] by resampling, which also moves the pitch the same way a tape speed
     * change does. A factor above 1 makes the audio longer.
     */
    public fun stretch(samples: FloatArray, factor: Float): FloatArray {
        require(factor > 0f) { "Stretch factor must be positive" }
        val scaledRate = (Wav.SAMPLE_RATE / factor.toDouble()).roundToInt().coerceAtLeast(1)
        return resampler.resample(samples, scaledRate, Wav.SAMPLE_RATE)
    }

    private fun Random.nextGaussian(): Double {
        val u1 = 1.0 - nextDouble()
        val u2 = nextDouble()
        return sqrt(LOG_FACTOR * ln(u1)) * cos(TWO_PI * u2)
    }

    private companion object {
        const val TWO_PI = 2.0 * Math.PI
        const val LOG_FACTOR = -2.0
    }
}
