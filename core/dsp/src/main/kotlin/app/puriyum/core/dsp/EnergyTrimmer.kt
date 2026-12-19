package app.puriyum.core.dsp

import kotlin.math.max

/** Outcome of [EnergyTrimmer.trim]. */
public sealed interface TrimResult {
    /**
     * Speech was found.
     *
     * @property start First sample of the trimmed region, inclusive, after padding.
     * @property end Sample after the last sample of the trimmed region, exclusive, after padding.
     * @property speechFrames Number of 25 ms frames above the speech threshold (pauses are not counted). The
     *   "too short" check uses this.
     * @property speechRmsDb RMS level of the speech frames in dBFS, before normalisation.
     * @property speechSpanSamples Samples from the start of the first speech frame to the end of the last one,
     *   without padding. It includes pauses between words and is what the "too long" check uses.
     */
    public data class Trimmed(
        val start: Int,
        val end: Int,
        val speechFrames: Int,
        val speechRmsDb: Float,
        val speechSpanSamples: Int = end - start,
    ) : TrimResult

    /** Fewer speech frames than the configured minimum (300 ms by default), so the take is unusable. */
    public data object TooShort : TrimResult
}

/**
 * Energy based voice activity detection that trims a take to its speech (source of truth 11.2).
 *
 * Frames are 25 ms with a 10 ms hop. The energy of a frame is `10 log10(mean(x^2) + 1e-10)` dB. The noise floor is
 * the 10th percentile of all frame energies (nearest-rank), the speech threshold is
 * `max(noiseFloor + 9 dB, -50 dB)`, and the speech region runs from the first to the last frame above the
 * threshold, padded by 150 ms on each side and clipped to the signal.
 *
 * @property config Constants for the detector.
 */
public class EnergyTrimmer(
    private val config: DspConfig = DspConfig(),
) {
    /**
     * Finds the speech in [samples].
     *
     * @param samples Mono audio in [-1, 1] at the configured sample rate.
     * @return [TrimResult.Trimmed] with sample indexes into [samples], or [TrimResult.TooShort].
     */
    public fun trim(samples: FloatArray): TrimResult {
        val energies = frameEnergiesDb(samples)
        if (energies.isEmpty()) return TrimResult.TooShort
        val threshold = max(noiseFloor(energies) + config.vadMarginDb, config.vadFloorDb)
        var first = -1
        var last = -1
        var speechFrames = 0
        var powerSum = 0.0
        for (i in energies.indices) {
            if (energies[i] > threshold) {
                if (first < 0) first = i
                last = i
                speechFrames++
                powerSum += dbToPower(energies[i])
            }
        }
        if (speechFrames < config.minSpeechFrames) return TrimResult.TooShort
        val pad = config.padMs * config.sampleRate / MS_PER_SECOND
        val start = max(0, first * config.hopSamples - pad)
        val end = minOf(samples.size, last * config.hopSamples + config.frameSamples + pad)
        val span = (last - first) * config.hopSamples + config.frameSamples
        return TrimResult.Trimmed(start, end, speechFrames, powerToDb(powerSum / speechFrames), span)
    }

    /** Energy in dB of every full frame of [samples]. Empty when the signal is shorter than one frame. */
    internal fun frameEnergiesDb(samples: FloatArray): FloatArray {
        val frame = config.frameSamples
        if (samples.size < frame) return FloatArray(0)
        val count = (samples.size - frame) / config.hopSamples + 1
        return FloatArray(count) { index ->
            var sum = 0.0
            val start = index * config.hopSamples
            for (n in start until start + frame) sum += samples[n].toDouble() * samples[n]
            powerToDb(sum / frame)
        }
    }

    private fun noiseFloor(energies: FloatArray): Float {
        val sorted = energies.sortedArray()
        val rank = (config.vadNoisePercentile * (sorted.size - 1)).toInt()
        return sorted[rank]
    }

    private fun powerToDb(meanSquare: Double): Float = Decibels.powerToDb(meanSquare, config.energyFloor)

    private fun dbToPower(db: Float): Double = Decibels.dbToPower(db, config.energyFloor)

    private companion object {
        const val MS_PER_SECOND = 1_000
    }
}
