package app.puriyum.feature.speak

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.model.Category
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.Source
import app.puriyum.core.recognition.SelectionAuthorizer
import app.puriyum.feature.speak.board.BoardRoute
import app.puriyum.feature.speak.board.BoardViewModel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class BoardUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val water =
        samplePhrase(id = "needs.water", textTa = "தண்ணீர் வேணும்", textEn = "I need water", critical = false)
    private val bpTablet =
        samplePhrase(
            id = "health.bp_tablet",
            textTa = "BP மாத்திரை வேணும்",
            textEn = "My BP tablet",
            categoryId = "health",
            critical = true,
        )

    @Test
    fun tappingNonCriticalTileCallsSpeechOutputOnce() {
        val speech = FakeSpeechOutput()
        val holder = PendingSafetyHolder()
        val vm = createBoardViewModel(speech, holder)
        var navigatedToMedCheck: Pair<PhraseId, Source>? = null

        composeRule.setContent {
            PuriyumTheme {
                BoardRoute(
                    onNavigateToSpeak = {},
                    onNavigateToMedicineCheck = { id, source -> navigatedToMedCheck = id to source },
                    onNavigateToHistory = {},
                    onNavigateToPrivacy = {},
                    onNavigateToCaregiverPin = {},
                    viewModel = vm,
                )
            }
        }

        composeRule.onNodeWithText("I need water").performClick()

        assertThat(speech.spoken).hasSize(1)
        assertThat(speech.spoken.first().phrase).isEqualTo(water)
        assertThat(speech.spoken.first().source).isEqualTo(Source.BOARD)
        assertThat(speech.spoken.first().confirmedSafety).isFalse()
        assertThat(navigatedToMedCheck).isNull()
    }

    @Test
    fun tappingCriticalTileNavigatesToMedicineCheckWithoutSpeaking() {
        val speech = FakeSpeechOutput()
        val holder = PendingSafetyHolder()
        val vm = createBoardViewModel(speech, holder)
        var navigatedToMedCheck: Pair<PhraseId, Source>? = null

        composeRule.setContent {
            PuriyumTheme {
                BoardRoute(
                    onNavigateToSpeak = {},
                    onNavigateToMedicineCheck = { id, source -> navigatedToMedCheck = id to source },
                    onNavigateToHistory = {},
                    onNavigateToPrivacy = {},
                    onNavigateToCaregiverPin = {},
                    viewModel = vm,
                )
            }
        }

        composeRule.onNodeWithText("My BP tablet").performClick()

        assertThat(speech.spoken).isEmpty()
        assertThat(navigatedToMedCheck).isEqualTo(bpTablet.id to Source.BOARD)
        assertThat(holder.peek(bpTablet.id, Source.BOARD)).isNotNull()
    }

    private fun createBoardViewModel(
        speech: FakeSpeechOutput,
        holder: PendingSafetyHolder,
    ): BoardViewModel =
        BoardViewModel(
            phraseRepository =
                FakePhraseRepository(
                    initialPhrases = listOf(water, bpTablet),
                    initialCategories =
                        listOf(
                            Category("needs", "தேவை", "Needs", 1),
                            Category("health", "மருந்து", "Health", 2),
                        ),
                ),
            settingsRepository = FakeSettingsRepository(),
            speechOutput = speech,
            authorizer = SelectionAuthorizer(),
            pendingSafetyHolder = holder,
        )
}
