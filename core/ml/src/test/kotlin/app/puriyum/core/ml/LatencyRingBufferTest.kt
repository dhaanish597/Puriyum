package app.puriyum.core.ml

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class LatencyRingBufferTest {
    @Test
    fun `default capacity is 20 and wrap around preserves newest samples in order`() {
        val buffer = LatencyRingBuffer()
        assertThat(buffer.capacity).isEqualTo(20)

        for (i in 1..25) {
            buffer.record(LatencyStage.ENCODE, i * 1_000_000L)
        }

        assertThat(buffer.size(LatencyStage.ENCODE)).isEqualTo(20)
        val samples = buffer.snapshot(LatencyStage.ENCODE)
        assertThat(samples).hasSize(20)
        assertThat(samples.map { it.durationMs.toInt() }).isEqualTo((6..25).toList())
    }

    @Test
    fun `stages are isolated from each other`() {
        val buffer = LatencyRingBuffer(capacity = 5)
        repeat(10) { buffer.record(LatencyStage.PREPROCESS, 2_000_000L) }
        buffer.record(LatencyStage.ENCODE, 50_000_000L)

        assertThat(buffer.size(LatencyStage.PREPROCESS)).isEqualTo(5)
        assertThat(buffer.size(LatencyStage.ENCODE)).isEqualTo(1)
        assertThat(buffer.snapshot(LatencyStage.ENCODE).single().durationMs).isWithin(1e-6).of(50.0)
    }

    @Test
    fun `computes min max mean p50 p95 stats accurately`() {
        val buffer = LatencyRingBuffer(capacity = 20)
        assertThat(buffer.stats(LatencyStage.MATCH)).isNull()

        for (ms in 1..20) {
            buffer.record(LatencyStage.MATCH, ms * 1_000_000L)
        }

        val stats = requireNotNull(buffer.stats(LatencyStage.MATCH))
        assertThat(stats.count).isEqualTo(20)
        assertThat(stats.minMs).isWithin(1e-6).of(1.0)
        assertThat(stats.maxMs).isWithin(1e-6).of(20.0)
        assertThat(stats.meanMs).isWithin(1e-6).of(10.5)
        assertThat(stats.p50Ms).isWithin(1e-6).of(10.0)
        assertThat(stats.p95Ms).isWithin(1e-6).of(19.0)
    }

    @Test
    fun `clamps negative durations and clear empties all stages`() {
        val buffer = LatencyRingBuffer()
        buffer.record(LatencyStage.TOTAL, -500L)
        assertThat(buffer.snapshot(LatencyStage.TOTAL).single().durationNanos).isEqualTo(0L)

        buffer.clear()
        assertThat(buffer.size(LatencyStage.TOTAL)).isEqualTo(0)
        assertThat(buffer.snapshotAll().values.flatten()).isEmpty()
    }

    @Test
    fun `supports concurrent writes safely`() {
        val buffer = LatencyRingBuffer(capacity = 20)
        val threads = 4
        val writesPerThread = 200
        val pool = Executors.newFixedThreadPool(threads)
        val done = CountDownLatch(threads)
        repeat(threads) {
            pool.execute {
                try {
                    repeat(writesPerThread) { i ->
                        buffer.record(LatencyStage.ENCODE, (i + 1) * 1_000_000L)
                    }
                } finally {
                    done.countDown()
                }
            }
        }
        assertThat(done.await(5, TimeUnit.SECONDS)).isTrue()
        pool.shutdownNow()

        assertThat(buffer.size(LatencyStage.ENCODE)).isEqualTo(20)
        val stats = requireNotNull(buffer.stats(LatencyStage.ENCODE))
        assertThat(stats.count).isEqualTo(20)
        assertThat(stats.minMs).isAtLeast(1.0)
    }
}
