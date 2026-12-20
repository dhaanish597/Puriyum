package app.puriyum.core.ui.input

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DwellMachineTest {
    private val dwell = 1_000L

    @Test
    fun `idle machine does nothing on tick`() {
        val machine = DwellMachine(dwell).tick(5_000L)
        assertThat(machine.phase).isEqualTo(DwellPhase.IDLE)
        assertThat(machine.fireNow).isFalse()
        assertThat(machine.fraction).isEqualTo(0f)
    }

    @Test
    fun `fill grows linearly and does not fire before the dwell time`() {
        val pressed = DwellMachine(dwell).press(10_000L)
        val half = pressed.tick(10_500L)
        assertThat(half.fraction).isEqualTo(0.5f)
        assertThat(half.fireNow).isFalse()
        val almost = pressed.tick(10_999L)
        assertThat(almost.fireNow).isFalse()
        assertThat(almost.phase).isEqualTo(DwellPhase.DWELLING)
    }

    @Test
    fun `fires exactly once when the dwell time is reached`() {
        val pressed = DwellMachine(dwell).press(0L)
        val fired = pressed.tick(1_000L)
        assertThat(fired.fireNow).isTrue()
        assertThat(fired.phase).isEqualTo(DwellPhase.FIRED)
        assertThat(fired.fraction).isEqualTo(1f)
        val later = fired.tick(2_000L)
        assertThat(later.fireNow).isFalse()
        assertThat(later.phase).isEqualTo(DwellPhase.FIRED)
    }

    @Test
    fun `releasing early resets the fill and never fires`() {
        val released = DwellMachine(dwell).press(0L).tick(600L).release()
        assertThat(released.phase).isEqualTo(DwellPhase.IDLE)
        assertThat(released.fraction).isEqualTo(0f)
        assertThat(released.tick(5_000L).fireNow).isFalse()
    }

    @Test
    fun `a new press after a fire starts a fresh dwell`() {
        val first = DwellMachine(dwell).press(0L).tick(1_000L).release()
        val second = first.press(5_000L).tick(5_400L)
        assertThat(second.fireNow).isFalse()
        assertThat(second.fraction).isEqualTo(0.4f)
        assertThat(second.tick(6_000L).fireNow).isTrue()
    }

    @Test
    fun `a zero or negative dwell time is raised to the minimum so touch-down cannot fire`() {
        val machine = DwellMachine(0L).press(0L)
        assertThat(machine.tick(0L).fireNow).isFalse()
        assertThat(machine.tick(DwellMachine.MIN_DWELL_MS).fireNow).isTrue()
        assertThat(DwellMachine(-50L).press(0L).tick(10L).fireNow).isFalse()
    }

    @Test
    fun `a clock that moves backwards counts as no time elapsed`() {
        val machine = DwellMachine(dwell).press(5_000L).tick(4_000L)
        assertThat(machine.fraction).isEqualTo(0f)
        assertThat(machine.fireNow).isFalse()
    }
}
