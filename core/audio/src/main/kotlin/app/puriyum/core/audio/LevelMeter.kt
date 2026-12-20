package app.puriyum.core.audio

import kotlin.math.log10

/**
 * Turns PCM chunks into a smoothed 0..1 level for waveforms (11.1). Smoothing uses attack and release
 * factors, and updates are throttled by audio time so tests are deterministic. Not thread safe.
 */
public class LevelMeter(
    private val config: AudioConfig = AudioConfig(),
) {
    private var smoothed = 0f
    private var elapsedSamples = 0L
    private var lastEmitSamples = Long.MIN_VALUE
    private val minGapSamples = config.sampleRate.toLong() / config.levelMaxHz

    /**
     * Feeds one chunk. Returns the smoothed level when it should be published, or null while throttled.
     */
    public fun onChunk(chunk: ShortArray, count: Int): Float? {
        val raw = instantLevel(chunk, count)
        val factor = if (raw > smoothed) config.levelAttack else config.levelRelease
        smoothed += (raw - smoothed) * factor
        elapsedSamples += count
        val due = lastEmitSamples == Long.MIN_VALUE || elapsedSamples - lastEmitSamples >= minGapSamples
        if (!due) return null
        lastEmitSamples = elapsedSamples
        return smoothed
    }

    private fun instantLevel(chunk: ShortArray, count: Int): Float {
        val db = rmsDb(chunk, count)
        return ((db - config.levelFloorDb) / -config.levelFloorDb).coerceIn(0f, 1f)
    }

    internal companion object {
        private const val SHORT_FULL_SCALE = 32_768.0
        private const val ENERGY_FLOOR = 1e-10
        private const val DB_PER_DECADE = 10.0

        /** Mean-square energy of the first [count] samples in dBFS. */
        fun rmsDb(chunk: ShortArray, count: Int): Float {
            if (count <= 0) return Float.NEGATIVE_INFINITY
            var sum = 0.0
            for (i in 0 until count) {
                val x = chunk[i] / SHORT_FULL_SCALE
                sum += x * x
            }
            return (DB_PER_DECADE * log10(sum / count + ENERGY_FLOOR)).toFloat()
        }
    }
}
