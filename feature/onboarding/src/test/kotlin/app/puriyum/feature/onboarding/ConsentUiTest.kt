package app.puriyum.feature.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.puriyum.core.data.usecase.LearningLocation
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.feature.onboarding.consent.ConsentScreen
import app.puriyum.feature.onboarding.consent.ConsentUiEvent
import app.puriyum.feature.onboarding.consent.ConsentUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ConsentUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun continueButtonDisabledUntilConsentCheckboxIsTicked() {
        composeRule.setContent {
            PuriyumTheme {
                var state by remember { mutableStateOf(ConsentUiState(consentChecked = false)) }
                ConsentScreen(
                    state = state,
                    onEvent = { event ->
                        if (event is ConsentUiEvent.ConsentCheckedChanged) {
                            state = state.copy(consentChecked = event.checked)
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithText("I agree, continue").assertIsNotEnabled()

        composeRule
            .onNodeWithText("I agree to record my voice for my own use. I can stop or delete it at any time.")
            .performScrollTo()
            .performClick()

        composeRule.onNodeWithText("I agree, continue").assertIsEnabled()
    }

    @Test
    fun reassuranceRowShowsHonestThisPhoneCopyWhenNotAccelerated() {
        composeRule.setContent {
            PuriyumTheme {
                ConsentScreen(
                    state = ConsentUiState(learningLocation = LearningLocation.THIS_PHONE),
                    onEvent = {},
                )
            }
        }

        composeRule.onNodeWithText("Learned on this phone").assertExists()
        composeRule.onNodeWithText("Learned on the AI chip").assertDoesNotExist()
    }
}
