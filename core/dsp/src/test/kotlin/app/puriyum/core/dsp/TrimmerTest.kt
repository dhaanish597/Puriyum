package app.puriyum.core.dsp

import com.google.common.truth.Truth.assertThat
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test

class TrimmerTest {
    private val rate = 16_000
    private val trimmer = EnergyTrimmer()
    private val toleranceSamples = 50 * rate / 1000

    private fun noise(length: Int, std: Float, seed: Int): FloatArray {
        val random = Random(seed)
        return FloatArray(length) { (random.nextFloat() * 2f - 1f) * std }
    }

    /** Noise with sine bursts at the given `[startSec, endSec)` ranges. */
    private fun signal(seconds: Float, noiseStd: Float, bursts: List<ClosedFloatingPointRange<Float>>): FloatArray {
        val out = noise((seconds * rate).toInt(), noiseStd, seed = 7)
        for (burst in bursts) {
            for (n in (burst.start * rate).toInt() until (burst.endInclusive * rate).toInt()) {
                out[n] += SPEECH_AMPLITUDE * sin(2.0 * PI * TONE_HZ * n / rate).toFloat()
            }
        }
        return out
    }

    @Test
    fun silenceOnlyIsTooShort() {
        assertThat(trimmer.trim(FloatArray(3 * rate))).isEqualTo(TrimResult.TooShort)
    }

    @Test
    fun noiseOnlyIsTooShort() {
        assertThat(trimmer.trim(noise(3 * rate, 0.003f, seed = 1))).isEqualTo(TrimResult.TooShort)
    }

    @Test
    fun signalShorterThanOneFrameIsTooShort() {
        assertThat(trimmer.trim(FloatArray(100) { 0.5f })).isEqualTo(TrimResult.TooShort)
        assertThat(trimmer.trim(FloatArray(0))).isEqualTo(TrimResult.TooShort)
    }

    @Test
    fun burstShorterThan300msIsTooShort() {
        val samples = signal(2f, 0.001f, listOf(0.8f..1.0f))
        assertThat(trimmer.trim(samples)).isEqualTo(TrimResult.TooShort)
    }

    @Test
    fun speechInNoiseIsTrimmedWithin50msOfTruthPlusPadding() {
        val samples = signal(3f, 0.002f, listOf(0.9f..1.6f, 1.8f..2.2f))

        val result = trimmer.trim(samples)

        assertThat(result).isInstanceOf(TrimResult.Trimmed::class.java)
        result as TrimResult.Trimmed
        val pad = 150 * rate / 1000
        assertThat(abs(result.start - (0.9f * rate).toInt() + pad)).isLessThan(toleranceSamples)
        assertThat(abs(result.end - (2.2f * rate).toInt() - pad)).isLessThan(toleranceSamples)
        assertThat(result.speechFrames).isAtLeast(30)
    }

    @Test
    fun spanCoversPausesWithoutPaddingWhileSpeechFramesDoNot() {
        val samples = signal(4f, 0.001f, listOf(0.5f..1.0f, 2.5f..3.0f))

        val result = trimmer.trim(samples) as TrimResult.Trimmed

        val spanMs = result.speechSpanSamples * 1000 / rate
        assertThat(abs(spanMs - 2_500)).isLessThan(50)
        assertThat(result.speechFrames * 10).isLessThan(1_300)
    }

    @Test
    fun speechRmsMatchesTheBurstLevel() {
        val samples = signal(2f, 0.001f, listOf(0.5f..1.5f))

        val result = trimmer.trim(samples) as TrimResult.Trimmed

        val expectedDb = 20.0 * kotlin.math.log10(SPEECH_AMPLITUDE / kotlin.math.sqrt(2.0))
        assertThat(result.speechRmsDb.toDouble()).isWithin(0.5).of(expectedDb)
    }

    @Test
    fun paddingIsClippedToTheSignalAtBothEnds() {
        val atStart = signal(1.5f, 0.001f, listOf(0.0f..0.6f))
        val atEnd = signal(1.5f, 0.001f, listOf(0.9f..1.5f))

        val first = trimmer.trim(atStart) as TrimResult.Trimmed
        val last = trimmer.trim(atEnd) as TrimResult.Trimmed

        assertThat(first.start).isEqualTo(0)
        assertThat(last.end).isEqualTo(atEnd.size)
    }

    private companion object {
        const val SPEECH_AMPLITUDE = 0.2f
        const val TONE_HZ = 300.0
    }
}
