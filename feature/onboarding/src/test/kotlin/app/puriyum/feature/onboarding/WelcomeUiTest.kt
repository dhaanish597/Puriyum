package app.puriyum.feature.onboarding

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.cash.turbine.test
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.model.UiLanguage
import app.puriyum.feature.onboarding.welcome.WelcomeScreen
import app.puriyum.feature.onboarding.welcome.WelcomeUiEffect
import app.puriyum.feature.onboarding.welcome.WelcomeUiEvent
import app.puriyum.feature.onboarding.welcome.WelcomeUiState
import app.puriyum.feature.onboarding.welcome.WelcomeViewModel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WelcomeUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun languageSwitchUpdatesSelectedLanguageAndEmitsApplyLocale() =
        runTest {
            val settingsRepo = FakeSettingsRepository()
            val viewModel = WelcomeViewModel(settingsRepo)

            viewModel.effects.test {
                viewModel.onEvent(WelcomeUiEvent.SelectLanguage(UiLanguage.EN))
                val effect = awaitItem()
                assertThat(effect).isEqualTo(WelcomeUiEffect.ApplyLocale("en"))
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(settingsRepo.current.uiLanguage).isEqualTo(UiLanguage.EN)
            assertThat(viewModel.uiState.value.selectedLanguage).isEqualTo(UiLanguage.EN)
        }

    @Test
    fun clickingEnglishChoiceFiresSelectLanguageEventAndShowsSelection() {
        var lastEvent: WelcomeUiEvent? = null
        composeRule.setContent {
            PuriyumTheme {
                WelcomeScreen(
                    state = WelcomeUiState(selectedLanguage = UiLanguage.TA),
                    onEvent = { lastEvent = it },
                )
            }
        }

        composeRule.onNodeWithText("தமிழ்").assertIsSelected()
        composeRule.onNodeWithText("English").performClick()

        assertThat(lastEvent).isEqualTo(WelcomeUiEvent.SelectLanguage(UiLanguage.EN))
    }
}
