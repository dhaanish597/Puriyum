package app.puriyum.core.dsp

import kotlin.math.max
import kotlin.math.min

/**
 * A level-normalised copy of a take.
 *
 * @property samples Scaled and hard-limited audio in [-1, 1].
 * @property gainDb Gain that was applied in dB, already limited to the configured range.
 */
public class NormalisedAudio(
    public val samples: FloatArray,
    public val gainDb: Float,
)

/**
 * Scales audio to a target RMS level so takes from different sessions are comparable (source of truth 11.3).
 *
 * The gain that reaches the target RMS (-20 dBFS by default) is limited to [-6 dB, +24 dB], so a very quiet take is
 * not blown up into noise, and the result is hard limited to [-1, 1].
 *
 * @property config Constants for the target level and gain limits.
 */
public class Normaliser(
    private val config: DspConfig = DspConfig(),
) {
    /**
     * Returns a normalised copy of [samples]. The input is not changed.
     *
     * @param samples Trimmed mono audio in [-1, 1].
     */
    public fun normalise(samples: FloatArray): NormalisedAudio {
        val gainDb = min(config.maxGainDb, max(config.minGainDb, config.targetRmsDbfs - rmsDbfs(samples)))
        val gain = Decibels.dbToAmplitude(gainDb)
        val scaled = FloatArray(samples.size) { min(1f, max(-1f, samples[it] * gain)) }
        return NormalisedAudio(scaled, gainDb)
    }

    /** RMS level of [samples] in dBFS, with a floor so digital silence gives a finite value. */
    public fun rmsDbfs(samples: FloatArray): Float {
        if (samples.isEmpty()) return Decibels.powerToDb(0.0, config.energyFloor)
        var sum = 0.0
        for (s in samples) sum += s.toDouble() * s
        return Decibels.powerToDb(sum / samples.size, config.energyFloor)
    }
}
