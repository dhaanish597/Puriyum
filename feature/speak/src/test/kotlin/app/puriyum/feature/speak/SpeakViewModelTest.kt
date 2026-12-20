package app.puriyum.feature.speak

import app.cash.turbine.test
import app.puriyum.core.audio.CaptureResult
import app.puriyum.core.audio.StopReason
import app.puriyum.core.data.usecase.RecogniseOutcome
import app.puriyum.core.model.Candidate
import app.puriyum.core.model.GateDecision
import app.puriyum.core.model.RejectReason
import app.puriyum.core.model.Source
import app.puriyum.core.recognition.SelectionAuthorizer
import app.puriyum.feature.speak.home.SpeakMessage
import app.puriyum.feature.speak.home.SpeakUiEffect
import app.puriyum.feature.speak.home.SpeakUiEvent
import app.puriyum.feature.speak.home.SpeakViewModel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpeakViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val water = samplePhrase(id = "needs.water", critical = false)
    private val bpTablet =
        samplePhrase(id = "health.bp_tablet", textTa = "BP மாத்திரை", textEn = "BP tablet", critical = true)

    @Test
    fun confidentResultOpensHeardYouWithoutSpeaking() =
        runTest {
            val speech = FakeSpeechOutput()
            val candidate = Candidate(water.id, 0.91f, null, 0.1f)
            val utterance = samplePendingUtterance("utt-conf", GateDecision.Confident(candidate, listOf(candidate)))
            val vm =
                createViewModel(
                    speechOutput = speech,
                    outcome = RecogniseOutcome.Recognized(utterance),
                )

            vm.onEvent(SpeakUiEvent.ToggleListening)

            assertThat(
                vm.uiState.value.heardYou
                    ?.phrase,
            ).isEqualTo(water)
            assertThat(
                vm.uiState.value.heardYou
                    ?.utteranceId,
            ).isEqualTo("utt-conf")
            assertThat(speech.spoken).isEmpty()
        }

    @Test
    fun confirmingNonCriticalHeardYouSpeaksOnce() =
        runTest {
            val speech = FakeSpeechOutput()
            val learner = FakeConfirmedLearner()
            val candidate = Candidate(water.id, 0.91f, null, 0.1f)
            val utterance = samplePendingUtterance("utt-conf", GateDecision.Confident(candidate, listOf(candidate)))
            val vm =
                createViewModel(
                    speechOutput = speech,
                    learner = learner,
                    outcome = RecogniseOutcome.Recognized(utterance),
                )

            vm.onEvent(SpeakUiEvent.ToggleListening)
            vm.effects.test {
                vm.onEvent(SpeakUiEvent.ConfirmHeardYou(TestOrigin))
                assertThat(awaitItem()).isEqualTo(SpeakUiEffect.HapticConfirm)
                assertThat(awaitItem()).isEqualTo(SpeakUiEffect.NavigateToConversation(water.id))
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(speech.spoken).hasSize(1)
            assertThat(speech.spoken.first().phrase).isEqualTo(water)
            assertThat(speech.spoken.first().confirmedSafety).isFalse()
            assertThat(learner.confirmed).containsExactly("utt-conf" to water.id)
        }

    @Test
    fun confirmingCriticalHeardYouRoutesToMedicineCheckWithoutSpeaking() =
        runTest {
            val speech = FakeSpeechOutput()
            val holder = PendingSafetyHolder()
            val candidate = Candidate(bpTablet.id, 0.91f, null, 0.1f)
            val utterance = samplePendingUtterance("utt-med", GateDecision.Confident(candidate, listOf(candidate)))
            val vm =
                createViewModel(
                    speechOutput = speech,
                    pendingSafetyHolder = holder,
                    outcome = RecogniseOutcome.Recognized(utterance),
                )

            vm.onEvent(SpeakUiEvent.ToggleListening)
            vm.effects.test {
                vm.onEvent(SpeakUiEvent.ConfirmHeardYou(TestOrigin))
                assertThat(awaitItem()).isEqualTo(SpeakUiEffect.NavigateToMedicineCheck(bpTablet.id, Source.VOICE))
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(speech.spoken).isEmpty()
            assertThat(holder.peek(bpTablet.id, Source.VOICE)?.utteranceId).isEqualTo("utt-med")
        }

    @Test
    fun ambiguousResultNavigatesToDidYouMeanWithoutSpeaking() =
        runTest {
            val speech = FakeSpeechOutput()
            val options = listOf(Candidate(water.id, 0.55f, null, 0.2f), Candidate(bpTablet.id, 0.40f, null, 0.3f))
            val utterance = samplePendingUtterance("utt-amb", GateDecision.Ambiguous(options))
            val vm =
                createViewModel(
                    speechOutput = speech,
                    outcome = RecogniseOutcome.Recognized(utterance),
                )

            vm.effects.test {
                vm.onEvent(SpeakUiEvent.ToggleListening)
                assertThat(awaitItem()).isEqualTo(SpeakUiEffect.NavigateToDidYouMean("utt-amb"))
                cancelAndIgnoreRemainingEvents()
            }
            assertThat(speech.spoken).isEmpty()
        }

    @Test
    fun rejectResultNavigatesToNotSureSilently() =
        runTest {
            val speech = FakeSpeechOutput()
            val utterance =
                samplePendingUtterance("utt-rej", GateDecision.Reject(RejectReason.LOW_CONFIDENCE, emptyList()))
            val vm =
                createViewModel(
                    speechOutput = speech,
                    outcome = RecogniseOutcome.Recognized(utterance),
                )

            vm.effects.test {
                vm.onEvent(SpeakUiEvent.ToggleListening)
                assertThat(awaitItem()).isEqualTo(SpeakUiEffect.NavigateToNotSure("utt-rej"))
                cancelAndIgnoreRemainingEvents()
            }
            assertThat(speech.spoken).isEmpty()
        }

    @Test
    fun stopListeningStopsAudioCapture() =
        runTest {
            val capture = FakeAudioCapture().apply { recordDeferred = CompletableDeferred() }
            val vm = createViewModel(audioCapture = capture)

            vm.onEvent(SpeakUiEvent.ToggleListening)
            assertThat(vm.uiState.value.isRecording).isTrue()

            vm.onEvent(SpeakUiEvent.StopListening)
            assertThat(capture.stopCount).isAtLeast(1)
            assertThat(vm.uiState.value.isRecording).isFalse()
        }

    @Test
    fun tooShortShowsMessageWithoutNavigatingOrLogging() =
        runTest {
            val history = FakeHistoryRepository()
            val speech = FakeSpeechOutput()
            val vm =
                createViewModel(
                    speechOutput = speech,
                    outcome = RecogniseOutcome.TooShort,
                )

            vm.onEvent(SpeakUiEvent.ToggleListening)

            assertThat(vm.uiState.value.message).isEqualTo(SpeakMessage.TOO_SHORT)
            assertThat(history.recorded).isEmpty()
            assertThat(speech.spoken).isEmpty()
        }

    private fun createViewModel(
        audioCapture: FakeAudioCapture =
            FakeAudioCapture().apply {
                nextResult = CaptureResult.Captured(ShortArray(400) { 500 }, 25, StopReason.USER)
            },
        speechOutput: FakeSpeechOutput = FakeSpeechOutput(),
        learner: FakeConfirmedLearner = FakeConfirmedLearner(),
        pendingSafetyHolder: PendingSafetyHolder = PendingSafetyHolder(),
        outcome: RecogniseOutcome = RecogniseOutcome.TooShort,
    ): SpeakViewModel =
        SpeakViewModel(
            profileRepository = FakeProfileRepository(),
            phraseRepository = FakePhraseRepository(listOf(water, bpTablet)),
            audioCapture = audioCapture,
            recognizer = SpeakUtteranceRecognizer { outcome },
            learner = learner,
            speechOutput = speechOutput,
            authorizer = SelectionAuthorizer(),
            pendingSafetyHolder = pendingSafetyHolder,
            utteranceLookup = FakeUtteranceLookup(),
            settingsRepository = FakeSettingsRepository(),
        )
}
