package app.puriyum.core.ui.input

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DwellClickableTest {
    @get:Rule
    val rule = createComposeRule()

    private fun setUp(enabled: Boolean, onClick: () -> Unit) {
        rule.setContent {
            Box(Modifier.size(80.dp).testTag("target").dwellClickable(enabled, 500L, onClick))
        }
    }

    @Test
    fun `with dwell disabled a tap clicks once`() {
        var clicks = 0
        setUp(enabled = false) { clicks++ }
        rule.onNodeWithTag("target").performClick()
        assertThat(clicks).isEqualTo(1)
    }

    @Test
    fun `holding for the dwell time clicks once and lifting does not click again`() {
        var clicks = 0
        setUp(enabled = true) { clicks++ }
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("target").performTouchInput { down(center) }
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeBy(300L)
        assertThat(clicks).isEqualTo(0)
        rule.mainClock.advanceTimeBy(400L)
        assertThat(clicks).isEqualTo(1)
        rule.onNodeWithTag("target").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(1_000L)
        assertThat(clicks).isEqualTo(1)
    }

    @Test
    fun `fill progress is exposed while holding and resets after release`() {
        setUp(enabled = true) {}
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("target").performTouchInput { down(center) }
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeBy(200L)
        val mid = rule.onNodeWithTag("target").fetchSemanticsNode().config[DwellFillKey]
        assertThat(mid).isGreaterThan(0f)
        assertThat(mid).isLessThan(1f)
        rule.onNodeWithTag("target").performTouchInput { up() }
        rule.mainClock.advanceTimeByFrame()
        assertThat(rule.onNodeWithTag("target").fetchSemanticsNode().config[DwellFillKey]).isEqualTo(0f)
    }

    @Test
    fun `a quick tap with dwell enabled still clicks once`() {
        var clicks = 0
        setUp(enabled = true) { clicks++ }
        rule.onNodeWithTag("target").performClick()
        rule.mainClock.advanceTimeBy(1_000L)
        assertThat(clicks).isEqualTo(1)
    }
}
