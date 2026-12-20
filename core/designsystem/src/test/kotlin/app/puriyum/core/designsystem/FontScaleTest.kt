package app.puriyum.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.components.BottomNav
import app.puriyum.core.designsystem.components.BottomNavLabels
import app.puriyum.core.designsystem.components.BottomNavTab
import app.puriyum.core.designsystem.components.ConfirmDialogContent
import app.puriyum.core.designsystem.components.ProgressRing
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.TouchTarget
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private fun DpRect.widthDp(): Float = right.value - left.value

private fun DpRect.heightDp(): Float = bottom.value - top.value

@RunWith(RobolectricTestRunner::class)
class FontScaleTest {
    @get:Rule
    val rule = createComposeRule()

    @Composable
    private fun AtTwiceFontScale(content: @Composable () -> Unit) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
            PuriyumTheme(content)
        }
    }

    @Test
    fun `progress ring label scales to 200 percent and fits inside the ring`() {
        rule.setContent { AtTwiceFontScale { ProgressRing(100, "Learning, 100 percent") } }
        val ring = rule.onNodeWithContentDescription("Learning, 100 percent").getUnclippedBoundsInRoot()
        val labelNode = rule.onNodeWithText("100%", useUnmergedTree = true)
        val label = labelNode.getUnclippedBoundsInRoot()
        val results = mutableListOf<TextLayoutResult>()
        labelNode
            .fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult]
            .action
            ?.invoke(results)
        assertThat(results).hasSize(1)
        assertThat(
            results
                .single()
                .layoutInput.density.fontScale,
        ).isEqualTo(2f)
        assertThat(ring.widthDp()).isEqualTo(320f)
        assertThat(ring.heightDp()).isEqualTo(320f)
        assertThat(label.widthDp()).isLessThan(ring.widthDp() * 0.8f)
        assertThat(label.heightDp()).isLessThan(ring.heightDp() * 0.5f)
    }

    @Test
    fun `bottom nav grows instead of clipping at 200 percent font scale`() {
        rule.setContent {
            AtTwiceFontScale {
                BottomNav(BottomNavTab.SPEAK, BottomNavLabels("Speak", "Phrases", "History", "Privacy"), {})
            }
        }
        rule.onNodeWithText("Privacy").assertIsDisplayed().assertHeightIsAtLeast(TouchTarget.bottomNav)
    }

    @Test
    fun `bottom nav displays Tamil labels without clipping at 200 percent font scale`() {
        rule.setContent {
            AtTwiceFontScale {
                BottomNav(BottomNavTab.PHRASES, BottomNavLabels("பேசு", "சொற்றொடர்", "வரலாறு", "தனியுரிமை"), {})
            }
        }
        rule.onNodeWithText("சொற்றொடர்").assertIsDisplayed().assertHeightIsAtLeast(TouchTarget.bottomNav)
        rule.onNodeWithText("தனியுரிமை").assertIsDisplayed().assertHeightIsAtLeast(TouchTarget.bottomNav)
    }

    @Test
    fun `confirm dialog buttons stay reachable by scrolling in a short window at 200 percent font scale`() {
        rule.setContent {
            AtTwiceFontScale {
                Box(Modifier.height(260.dp)) {
                    ConfirmDialogContent(
                        "Delete everything?",
                        "Delete all 48 recordings? This can't be undone.",
                        "Delete",
                        "Keep",
                        {},
                        {},
                        destructive = true,
                    )
                }
            }
        }
        rule.onNodeWithText("Delete", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }
}
