package app.puriyum.feature.speak

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.model.Source
import app.puriyum.core.recognition.AuthorizationResult
import app.puriyum.core.recognition.SelectionAuthorizer
import app.puriyum.core.recognition.UserSelection
import app.puriyum.feature.speak.medicinecheck.MedicineCheckRoute
import app.puriyum.feature.speak.medicinecheck.MedicineCheckViewModel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class MedicineCheckUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun tappingNoNeverCallsSpeechOutput() {
        val bpTablet =
            samplePhrase(
                id = "health.bp_tablet",
                textTa = "எனக்கு BP மாத்திரை வேணும்",
                textEn = "I need my BP tablet",
                critical = true,
            )
        val speech = FakeSpeechOutput()
        val authorizer = SelectionAuthorizer()
        val auth = authorizer.authorize(UserSelection.from(TestOrigin, bpTablet.id), bpTablet, Source.VOICE)
        val pending = (auth as AuthorizationResult.NeedsSafetyConfirmation).pending
        val holder = PendingSafetyHolder().apply { stage(pending, utteranceId = "utt-1") }
        val vm =
            MedicineCheckViewModel(
                savedStateHandle =
                    SavedStateHandle(mapOf("phraseId" to bpTablet.id.value, "source" to Source.VOICE)),
                pendingSafetyHolder = holder,
                phraseRepository = FakePhraseRepository(listOf(bpTablet)),
                utteranceLookup = FakeUtteranceLookup(),
                learner = FakeConfirmedLearner(),
                speechOutput = speech,
                authorizer = authorizer,
            )
        var navigatedBack = false

        composeRule.setContent {
            PuriyumTheme {
                MedicineCheckRoute(
                    onNavigateToConversation = {},
                    onNavigateBack = { navigatedBack = true },
                    viewModel = vm,
                )
            }
        }

        composeRule.onNodeWithText("No, go back").performClick()

        assertThat(speech.spoken).isEmpty()
        assertThat(navigatedBack).isTrue()
        assertThat(holder.peek(bpTablet.id, Source.VOICE)).isNull()
    }
}
