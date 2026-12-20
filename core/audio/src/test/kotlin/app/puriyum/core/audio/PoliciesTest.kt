package app.puriyum.core.audio

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.pow
import kotlin.math.roundToInt

class PoliciesTest {
    private val chunk = ShortArray(320)

    private fun feed(policy: AutoStopPolicy, segments: List<Pair<Int, Int>>): StopDecision {
        val pcm = FakePcmSource.tone(segments)
        var last: StopDecision = StopDecision.Continue
        for (start in pcm.indices step 320) {
            pcm.copyInto(chunk, 0, start, minOf(start + 320, pcm.size))
            last = policy.onChunk(chunk, 320)
            if (last is StopDecision.Stop) break
        }
        return last
    }

    private fun feedSteadyDb(dbFs: Double, durationMs: Int): Pair<StopDecision, Int> {
        val amplitude = (32_768.0 * 10.0.pow(dbFs / 20.0)).roundToInt().toShort()
        val steady = ShortArray(320) { amplitude }
        val policy = AutoStopPolicy()
        var last: StopDecision = StopDecision.Continue
        var chunks = 0
        repeat(durationMs / 20) {
            chunks++
            last = policy.onChunk(steady, steady.size)
            if (last is StopDecision.Stop) return last to chunks * 20
        }
        return last to chunks * 20
    }

    @Test fun stopsAfterSilenceFollowingSpeech() {
        val d = feed(AutoStopPolicy(), listOf(100 to 0, 800 to 8000, 2000 to 0))
        assertThat(d).isEqualTo(StopDecision.Stop(StopReason.SILENCE))
    }

    @Test fun doesNotStopOnSilenceBeforeSpeech() {
        val d = feed(AutoStopPolicy(), listOf(3000 to 0))
        assertThat(d).isEqualTo(StopDecision.Continue)
    }

    @Test fun shortPauseDoesNotStop() {
        val d = feed(AutoStopPolicy(), listOf(500 to 8000, 1000 to 0, 300 to 8000))
        assertThat(d).isEqualTo(StopDecision.Continue)
    }

    @Test fun hardMaximumAtEightSeconds() {
        val d = feed(AutoStopPolicy(), listOf(9000 to 8000))
        assertThat(d).isEqualTo(StopDecision.Stop(StopReason.MAX_DURATION))
    }

    @Test fun steadyBackgroundNoiseAdaptsAccordingToFloorRise() {
        val (decision45, ms45) = feedSteadyDb(-45.0, 9_000)
        assertThat(decision45).isEqualTo(StopDecision.Stop(StopReason.SILENCE))
        assertThat(ms45).isIn(3_400..3_600)

        val (decision40, ms40) = feedSteadyDb(-40.0, 9_000)
        assertThat(decision40).isEqualTo(StopDecision.Stop(StopReason.SILENCE))
        assertThat(ms40).isIn(5_400..5_600)

        val (decision30, ms30) = feedSteadyDb(-30.0, 9_000)
        assertThat(decision30).isEqualTo(StopDecision.Stop(StopReason.MAX_DURATION))
        assertThat(ms30).isEqualTo(8_000)
    }

    @Test fun zeroCountChunkContinues() {
        val policy = AutoStopPolicy()
        assertThat(policy.onChunk(ShortArray(320), 0)).isEqualTo(StopDecision.Continue)
        assertThat(policy.speechDetected).isFalse()
    }

    @Test fun levelsAreBoundedAndThrottled() {
        val meter = LevelMeter()
        val loud = ShortArray(320) { Short.MAX_VALUE }
        val emitted = (0 until 100).mapNotNull { meter.onChunk(loud, 320) }
        assertThat(emitted).isNotEmpty()
        assertThat(emitted.all { it in 0f..1f }).isTrue()
        // 100 chunks = 2 s of audio; at most 30 updates a second.
        assertThat(emitted.size).isAtMost(60)
    }

    @Test fun attackIsFasterThanRelease() {
        val config = AudioConfig(levelMaxHz = 50)
        val meter = LevelMeter(config)
        val fullScale = ShortArray(320) { Short.MAX_VALUE }
        val silence = ShortArray(320)

        val afterAttack = requireNotNull(meter.onChunk(fullScale, 320))
        val attackDelta = afterAttack - 0f

        // Settle near 1.0, then measure a single release step back toward 0.0.
        repeat(40) { meter.onChunk(fullScale, 320) }
        val beforeRelease = requireNotNull(meter.onChunk(fullScale, 320))
        val afterRelease = requireNotNull(meter.onChunk(silence, 320))
        val releaseDelta = beforeRelease - afterRelease

        assertThat(attackDelta).isGreaterThan(releaseDelta)
    }

    @Test fun silenceGivesZeroLevel() {
        assertThat(LevelMeter().onChunk(ShortArray(320), 320)).isEqualTo(0f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun configRejectsNonPositiveSampleRate() {
        AudioConfig(sampleRate = 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun configRejectsMinGreaterThanMax() {
        AudioConfig(minCaptureMs = 5_000, maxCaptureMs = 4_000)
    }

    @Test(expected = IllegalArgumentException::class)
    fun configRejectsNonNegativeLevelFloor() {
        AudioConfig(levelFloorDb = 0f)
    }
}
