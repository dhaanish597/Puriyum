package app.puriyum.core.ui.text

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import app.puriyum.core.designsystem.theme.PuriyumTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BilingualTextTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `merged semantics combines primary and secondary lines into one node`() {
        rule.setContent {
            PuriyumTheme {
                BilingualText(
                    primary = "தண்ணீர் வேணும்",
                    secondary = "I need water",
                    modifier = Modifier.testTag("bilingual"),
                )
            }
        }
        val texts =
            rule
                .onNodeWithTag("bilingual", useUnmergedTree = false)
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .map { it.text }
        assertThat(texts).containsExactly("தண்ணீர் வேணும்", "I need water").inOrder()
    }
}
