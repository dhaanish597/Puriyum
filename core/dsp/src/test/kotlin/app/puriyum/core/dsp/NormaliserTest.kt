package app.puriyum.core.dsp

import com.google.common.truth.Truth.assertThat
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test

class NormaliserTest {
    private val normaliser = Normaliser()

    private fun sine(amplitude: Float): FloatArray =
        FloatArray(16_000) { amplitude * sin(2.0 * PI * 200 * it / 16_000).toFloat() }

    @Test
    fun scalesToMinusTwentyDbfs() {
        val result = normaliser.normalise(sine(0.05f))

        assertThat(normaliser.rmsDbfs(result.samples)).isWithin(0.05f).of(-20f)
        assertThat(result.gainDb).isGreaterThan(0f)
    }

    @Test
    fun loudInputIsReducedByAtMostSixDb() {
        val loud = sine(0.9f)
        val result = normaliser.normalise(loud)

        assertThat(result.gainDb).isWithin(1e-4f).of(-6f)
    }

    @Test
    fun quietInputGainIsCappedAtTwentyFourDb() {
        val result = normaliser.normalise(sine(0.0001f))

        assertThat(result.gainDb).isWithin(1e-4f).of(24f)
    }

    @Test
    fun outputIsHardLimited() {
        val spiky = FloatArray(1000) { if (it == 500) 0.9f else 0.001f }

        val result = normaliser.normalise(spiky)

        assertThat(result.samples.max()).isAtMost(1f)
        assertThat(result.samples.min()).isAtLeast(-1f)
        assertThat(result.samples[500]).isEqualTo(1f)
    }

    @Test
    fun inputIsNotMutatedAndSilenceStaysSilent() {
        val input = FloatArray(100)

        val result = normaliser.normalise(input)

        assertThat(result.samples.all { it == 0f }).isTrue()
        assertThat(result.samples).isNotSameInstanceAs(input)
        assertThat(normaliser.rmsDbfs(FloatArray(0))).isWithin(1e-3f).of(-100f)
    }
}
