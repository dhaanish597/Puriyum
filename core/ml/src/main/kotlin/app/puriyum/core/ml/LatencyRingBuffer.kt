package app.puriyum.core.ml

import kotlin.math.ceil

/** Pipeline stage tracked by [LatencyRingBuffer] for the OnDeviceAi diagnostics panel. */
public enum class LatencyStage {
    /** Audio trimming, MFCC and Whisper log-mel extraction. */
    PREPROCESS,

    /** Neural encoder forward pass and pair pooling. */
    ENCODE,

    /** DTW template search, personal head and score fusion. */
    MATCH,

    /** End-to-end recognition latency from end of speech to candidates. */
    TOTAL,
}

/**
 * One recorded stage duration.
 *
 * @property stage Pipeline stage measured.
 * @property durationNanos Elapsed duration in nanoseconds.
 */
public data class LatencySample(
    val stage: LatencyStage,
    val durationNanos: Long,
) {
    /** Elapsed duration converted to milliseconds. */
    public val durationMs: Double get() = durationNanos / NANOS_PER_MS

    /** Conversion constants. */
    public companion object {
        /** Number of nanoseconds in one millisecond. */
        public const val NANOS_PER_MS: Double = 1_000_000.0
    }
}

/**
 * Summary statistics over the retained samples for one [LatencyStage], in milliseconds.
 *
 * @property count Number of samples included.
 * @property minMs Smallest duration in ms.
 * @property maxMs Largest duration in ms.
 * @property meanMs Arithmetic mean duration in ms.
 * @property p50Ms Median (50th percentile) duration in ms.
 * @property p95Ms 95th percentile duration in ms.
 */
public data class LatencyStats(
    val count: Int,
    val minMs: Double,
    val maxMs: Double,
    val meanMs: Double,
    val p50Ms: Double,
    val p95Ms: Double,
)

/**
 * Thread-safe fixed-capacity in-memory ring buffer of stage latencies (source of truth 17).
 *
 * Keeps the most recent [capacity] durations per [LatencyStage] using pre-allocated `LongArray`
 * storage so recording does not allocate. Nothing is persisted to disk.
 *
 * @property capacity Maximum number of samples retained per stage (default 20).
 */
public class LatencyRingBuffer(
    public val capacity: Int = MlConfig.DEFAULT_LATENCY_BUFFER_CAPACITY,
) {
    init {
        require(capacity >= 1) { "capacity must be at least 1" }
    }

    private val lock = Any()
    private val buffers = Array(LatencyStage.entries.size) { StageBuffer(capacity) }

    /** Records a non-negative duration in nanoseconds for [stage]. */
    public fun record(stage: LatencyStage, durationNanos: Long) {
        val clamped = durationNanos.coerceAtLeast(0L)
        synchronized(lock) {
            buffers[stage.ordinal].add(clamped)
        }
    }

    /** Returns the number of retained samples for [stage]. */
    public fun size(stage: LatencyStage): Int =
        synchronized(lock) {
            buffers[stage.ordinal].count
        }

    /** Returns the retained samples for [stage] in chronological order (oldest first). */
    public fun snapshot(stage: LatencyStage): List<LatencySample> =
        synchronized(lock) {
            buffers[stage.ordinal].toSamples(stage)
        }

    /** Returns retained samples across all stages, grouped in [LatencyStage] declaration order. */
    public fun snapshotAll(): Map<LatencyStage, List<LatencySample>> =
        synchronized(lock) {
            LatencyStage.entries.associateWith { stage -> buffers[stage.ordinal].toSamples(stage) }
        }

    /** Computes summary statistics in milliseconds for [stage], or null when no samples exist. */
    public fun stats(stage: LatencyStage): LatencyStats? {
        val nanos =
            synchronized(lock) {
                buffers[stage.ordinal].toLongArray()
            }
        if (nanos.isEmpty()) return null
        nanos.sort()
        val count = nanos.size
        var sum = 0.0
        for (value in nanos) sum += value.toDouble()
        return LatencyStats(
            count = count,
            minMs = nanos[0] / LatencySample.NANOS_PER_MS,
            maxMs = nanos[count - 1] / LatencySample.NANOS_PER_MS,
            meanMs = (sum / count) / LatencySample.NANOS_PER_MS,
            p50Ms = percentile(nanos, MEDIAN_PERCENTILE) / LatencySample.NANOS_PER_MS,
            p95Ms = percentile(nanos, P95_PERCENTILE) / LatencySample.NANOS_PER_MS,
        )
    }

    /** Clears every retained sample for all stages. */
    public fun clear() {
        synchronized(lock) {
            for (buffer in buffers) buffer.clear()
        }
    }

    private fun percentile(sorted: LongArray, fraction: Double): Double {
        val index = (ceil(fraction * sorted.size).toInt() - 1).coerceIn(0, sorted.lastIndex)
        return sorted[index].toDouble()
    }

    private class StageBuffer(
        private val capacity: Int,
    ) {
        private val data = LongArray(capacity)
        private var writeIndex = 0
        var count: Int = 0
            private set

        fun add(value: Long) {
            data[writeIndex] = value
            writeIndex = (writeIndex + 1) % capacity
            if (count < capacity) count++
        }

        fun toLongArray(): LongArray {
            val out = LongArray(count)
            val start = if (count < capacity) 0 else writeIndex
            for (i in 0 until count) {
                out[i] = data[(start + i) % capacity]
            }
            return out
        }

        fun toSamples(stage: LatencyStage): List<LatencySample> {
            val values = toLongArray()
            return List(values.size) { i -> LatencySample(stage, values[i]) }
        }

        fun clear() {
            writeIndex = 0
            count = 0
        }
    }

    private companion object {
        const val MEDIAN_PERCENTILE = 0.50
        const val P95_PERCENTILE = 0.95
    }
}
