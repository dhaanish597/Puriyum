package app.puriyum.core.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.components.BottomNav
import app.puriyum.core.designsystem.components.BottomNavLabels
import app.puriyum.core.designsystem.components.BottomNavTab
import app.puriyum.core.designsystem.components.CategoryChip
import app.puriyum.core.designsystem.components.CategoryChips
import app.puriyum.core.designsystem.components.ChoiceCard
import app.puriyum.core.designsystem.components.MicButton
import app.puriyum.core.designsystem.components.MicState
import app.puriyum.core.designsystem.components.PhraseTile
import app.puriyum.core.designsystem.components.PinPad
import app.puriyum.core.designsystem.components.PrimaryButton
import app.puriyum.core.designsystem.components.PrimaryButtonVariant
import app.puriyum.core.designsystem.components.SecondaryButton
import app.puriyum.core.designsystem.theme.PuriyumTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ComponentSemanticsTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `primary and secondary buttons are at least 56 dp tall and respect enabled`() {
        var clicks = 0
        rule.setContent {
            PuriyumTheme {
                Column {
                    PrimaryButton("Say it", { clicks++ }, variant = PrimaryButtonVariant.YELLOW)
                    SecondaryButton("Go back", {})
                    PrimaryButton("Disabled", {}, enabled = false)
                }
            }
        }
        rule
            .onNodeWithText("Say it")
            .assertHeightIsAtLeast(56.dp)
            .assertIsEnabled()
            .performClick()
        rule.onNodeWithText("Go back").assertHeightIsAtLeast(56.dp)
        rule.onNodeWithText("Disabled").assertIsNotEnabled()
        assertThat(clicks).isEqualTo(1)
    }

    @Test
    fun `choice card exposes selected state to accessibility`() {
        rule.setContent {
            PuriyumTheme {
                Column {
                    ChoiceCard("தமிழ்", selected = true, onClick = {})
                    ChoiceCard("English", selected = false, onClick = {})
                }
            }
        }
        rule.onNodeWithText("தமிழ்").assertIsSelected()
        rule.onNodeWithText("English").assertIsNotSelected()
    }

    @Test
    fun `mic button is never smaller than 120 dp and disabled does not click`() {
        var clicks = 0
        rule.setContent {
            PuriyumTheme {
                Column {
                    MicButton(60.dp, MicState.IDLE, 0f, { clicks++ }, "Start listening")
                    MicButton(168.dp, MicState.DISABLED, 0f, { clicks += 10 }, "Mic off")
                }
            }
        }
        rule
            .onNodeWithContentDescription("Start listening")
            .assertWidthIsAtLeast(120.dp)
            .assertHeightIsAtLeast(120.dp)
            .performClick()
        rule.onNodeWithContentDescription("Mic off").assertIsNotEnabled()
        assertThat(clicks).isEqualTo(1)
    }

    @Test
    fun `phrase tile is at least 96 dp tall and shows the confirm tag only when critical`() {
        rule.setContent {
            PuriyumTheme {
                Column {
                    PhraseTile("தண்ணீர் வேணும்", "I need water", false, "CONFIRM", {})
                    PhraseTile("எனக்கு வலிக்குது", "I am in pain", true, "CONFIRM", {})
                }
            }
        }
        rule.onNodeWithText("I need water").assertHeightIsAtLeast(96.dp)
        rule.onAllNodesWithText("CONFIRM").assertCountEquals(1)
    }

    @Test
    fun `bottom nav marks the selected tab and reports taps`() {
        var tapped: BottomNavTab? = null
        rule.setContent {
            PuriyumTheme {
                BottomNav(
                    BottomNavTab.SPEAK,
                    BottomNavLabels("Speak", "Phrases", "History", "Privacy"),
                    { tapped = it },
                )
            }
        }
        rule.onNodeWithText("Speak").assertIsSelected()
        rule.onNodeWithText("History").assertIsNotSelected().performClick()
        assertThat(tapped).isEqualTo(BottomNavTab.HISTORY)
    }

    @Test
    fun `category chips mark the selected chip and report its id`() {
        var picked: String? = null
        rule.setContent {
            PuriyumTheme {
                CategoryChips(
                    listOf(CategoryChip("all", "All"), CategoryChip("health", "Health")),
                    "all",
                    { picked = it },
                )
            }
        }
        rule.onNodeWithText("All").assertIsSelected()
        rule.onNodeWithText("Health").performClick()
        assertThat(picked).isEqualTo("health")
    }

    @Test
    fun `pin pad reports digits and backspace with a described delete key`() {
        val digits = mutableListOf<Int>()
        var backspaces = 0
        rule.setContent {
            PuriyumTheme { PinPad({ digits += it }, { backspaces++ }, "Delete last digit", Modifier) }
        }
        rule.onNodeWithText("7").assertHeightIsAtLeast(48.dp).performClick()
        rule.onNodeWithText("0").performClick()
        rule.onNodeWithContentDescription("Delete last digit").performClick()
        assertThat(digits).containsExactly(7, 0).inOrder()
        assertThat(backspaces).isEqualTo(1)
    }
}
