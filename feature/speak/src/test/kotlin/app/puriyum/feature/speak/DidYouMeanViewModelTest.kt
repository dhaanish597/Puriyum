package app.puriyum.feature.speak

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import app.puriyum.core.model.Candidate
import app.puriyum.core.model.GateDecision
import app.puriyum.core.model.Outcome
import app.puriyum.core.model.Source
import app.puriyum.core.recognition.SelectionAuthorizer
import app.puriyum.feature.speak.didyoumean.DidYouMeanUiEffect
import app.puriyum.feature.speak.didyoumean.DidYouMeanUiEvent
import app.puriyum.feature.speak.didyoumean.DidYouMeanViewModel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DidYouMeanViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val water = samplePhrase(id = "needs.water", critical = false)
    private val bpTablet =
        samplePhrase(id = "health.bp_tablet", textTa = "BP மாத்திரை", textEn = "BP tablet", critical = true)

    @Test
    fun selectionIsRequiredBeforeSayIt() =
        runTest {
            val speech = FakeSpeechOutput()
            val vm = createViewModel(speech = speech)

            assertThat(vm.uiState.value.canSayIt).isFalse()
            vm.onEvent(DidYouMeanUiEvent.SaySelected(TestOrigin))
            assertThat(speech.spoken).isEmpty()

            vm.onEvent(DidYouMeanUiEvent.SelectCandidate(water.id))
            assertThat(vm.uiState.value.canSayIt).isTrue()
        }

    @Test
    fun criticalSelectionRoutesToMedicineCheckWithoutSpeaking() =
        runTest {
            val speech = FakeSpeechOutput()
            val holder = PendingSafetyHolder()
            val vm = createViewModel(speech = speech, holder = holder)

            vm.onEvent(DidYouMeanUiEvent.SelectCandidate(bpTablet.id))
            vm.effects.test {
                vm.onEvent(DidYouMeanUiEvent.SaySelected(TestOrigin))
                assertThat(awaitItem()).isEqualTo(DidYouMeanUiEffect.NavigateToMedicineCheck(bpTablet.id, Source.VOICE))
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(speech.spoken).isEmpty()
            assertThat(holder.peek(bpTablet.id, Source.VOICE)?.utteranceId).isEqualTo("utt-1")
        }

    @Test
    fun nonCriticalSelectionSpeaksOnceAndNavigatesToConversation() =
        runTest {
            val speech = FakeSpeechOutput()
            val learner = FakeConfirmedLearner()
            val vm = createViewModel(speech = speech, learner = learner)

            vm.onEvent(DidYouMeanUiEvent.SelectCandidate(water.id))
            vm.effects.test {
                vm.onEvent(DidYouMeanUiEvent.SaySelected(TestOrigin))
                assertThat(awaitItem()).isEqualTo(DidYouMeanUiEffect.HapticConfirm)
                assertThat(awaitItem()).isEqualTo(DidYouMeanUiEffect.NavigateToConversation(water.id))
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(speech.spoken).hasSize(1)
            assertThat(speech.spoken.first().phrase).isEqualTo(water)
            assertThat(learner.confirmed).containsExactly("utt-1" to water.id)
        }

    @Test
    fun noneOfTheseLogsStayedQuietAndDoesNotSpeak() =
        runTest {
            val speech = FakeSpeechOutput()
            val history = FakeHistoryRepository()
            val lookup = FakeUtteranceLookup(listOf(sampleUtterance()))
            val vm = createViewModel(speech = speech, history = history, lookup = lookup)

            vm.effects.test {
                vm.onEvent(DidYouMeanUiEvent.NoneOfThese)
                assertThat(awaitItem()).isEqualTo(DidYouMeanUiEffect.NavigateToSpeak)
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(speech.spoken).isEmpty()
            assertThat(lookup.discarded).containsExactly("utt-1")
            assertThat(history.recorded).hasSize(1)
            assertThat(history.recorded.first().outcome).isEqualTo(Outcome.STAYED_QUIET)
        }

    private fun sampleUtterance() =
        samplePendingUtterance(
            id = "utt-1",
            decision =
                GateDecision.Ambiguous(
                    listOf(
                        Candidate(bpTablet.id, 0.55f, null, 0.2f),
                        Candidate(water.id, 0.42f, null, 0.3f),
                    ),
                ),
        )

    private fun createViewModel(
        speech: FakeSpeechOutput = FakeSpeechOutput(),
        history: FakeHistoryRepository = FakeHistoryRepository(),
        lookup: FakeUtteranceLookup = FakeUtteranceLookup(listOf(sampleUtterance())),
        learner: FakeConfirmedLearner = FakeConfirmedLearner(),
        holder: PendingSafetyHolder = PendingSafetyHolder(),
    ): DidYouMeanViewModel =
        DidYouMeanViewModel(
            savedStateHandle = SavedStateHandle(mapOf("utteranceId" to "utt-1")),
            utteranceLookup = lookup,
            phraseRepository = FakePhraseRepository(listOf(water, bpTablet)),
            historyRepository = history,
            learner = learner,
            speechOutput = speech,
            authorizer = SelectionAuthorizer(),
            pendingSafetyHolder = holder,
            timeSource = FakeTimeSource(),
        )
}
