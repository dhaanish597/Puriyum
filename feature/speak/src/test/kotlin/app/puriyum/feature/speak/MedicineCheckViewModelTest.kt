package app.puriyum.feature.speak

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import app.puriyum.core.model.Source
import app.puriyum.core.recognition.AuthorizationResult
import app.puriyum.core.recognition.SelectionAuthorizer
import app.puriyum.core.recognition.UserSelection
import app.puriyum.feature.speak.medicinecheck.MedicineCheckUiEffect
import app.puriyum.feature.speak.medicinecheck.MedicineCheckUiEvent
import app.puriyum.feature.speak.medicinecheck.MedicineCheckViewModel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class MedicineCheckViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val bpTablet =
        samplePhrase(
            id = "health.bp_tablet",
            textTa = "எனக்கு BP மாத்திரை வேணும்",
            textEn = "I need my BP tablet",
            critical = true,
        )

    @Test
    fun confirmVoiceEntrySpeaksOnceWithConfirmedSafety() =
        runTest {
            val speech = FakeSpeechOutput()
            val learner = FakeConfirmedLearner()
            val holder = stageCritical(Source.VOICE, utteranceId = "utt-med")
            val vm = createViewModel(source = Source.VOICE, speech = speech, holder = holder, learner = learner)

            vm.effects.test {
                vm.onEvent(MedicineCheckUiEvent.Confirm(TestOrigin))
                assertThat(awaitItem()).isEqualTo(MedicineCheckUiEffect.HapticConfirm)
                assertThat(awaitItem()).isEqualTo(MedicineCheckUiEffect.NavigateToConversation(bpTablet.id))
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(speech.spoken).hasSize(1)
            assertThat(speech.spoken.first().confirmedSafety).isTrue()
            assertThat(speech.spoken.first().source).isEqualTo(Source.VOICE)
            assertThat(learner.confirmed).containsExactly("utt-med" to bpTablet.id)
        }

    @Test
    fun confirmBoardEntrySpeaksOnceAndNavigatesBack() =
        runTest {
            val speech = FakeSpeechOutput()
            val holder = stageCritical(Source.BOARD, utteranceId = null)
            val vm = createViewModel(source = Source.BOARD, speech = speech, holder = holder)

            vm.effects.test {
                vm.onEvent(MedicineCheckUiEvent.Confirm(TestOrigin))
                assertThat(awaitItem()).isEqualTo(MedicineCheckUiEffect.HapticConfirm)
                assertThat(awaitItem()).isEqualTo(MedicineCheckUiEffect.NavigateBack)
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(speech.spoken).hasSize(1)
            assertThat(speech.spoken.first().confirmedSafety).isTrue()
            assertThat(speech.spoken.first().source).isEqualTo(Source.BOARD)
        }

    @Test
    fun declineNeverSpeaksAndClearsStagedConfirmation() =
        runTest {
            val speech = FakeSpeechOutput()
            val holder = stageCritical(Source.VOICE, utteranceId = "utt-med")
            val vm = createViewModel(source = Source.VOICE, speech = speech, holder = holder)

            vm.effects.test {
                vm.onEvent(MedicineCheckUiEvent.Decline)
                assertThat(awaitItem()).isEqualTo(MedicineCheckUiEffect.NavigateBack)
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(speech.spoken).isEmpty()
            assertThat(holder.peek(bpTablet.id, Source.VOICE)).isNull()
        }

    @Test
    fun directHistoryEntryWithoutStagedHolderStillRequiresConfirmAndSetsSafetyFlag() =
        runTest {
            val speech = FakeSpeechOutput()
            val vm = createViewModel(source = Source.HISTORY, speech = speech, holder = PendingSafetyHolder())

            assertThat(speech.spoken).isEmpty()
            vm.effects.test {
                vm.onEvent(MedicineCheckUiEvent.Confirm(TestOrigin))
                assertThat(awaitItem()).isEqualTo(MedicineCheckUiEffect.HapticConfirm)
                assertThat(awaitItem()).isEqualTo(MedicineCheckUiEffect.NavigateBack)
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(speech.spoken).hasSize(1)
            assertThat(speech.spoken.first().confirmedSafety).isTrue()
            assertThat(speech.spoken.first().source).isEqualTo(Source.HISTORY)
        }

    private fun stageCritical(
        source: Source,
        utteranceId: String?,
    ): PendingSafetyHolder {
        val authorizer = SelectionAuthorizer()
        val auth = authorizer.authorize(UserSelection.from(TestOrigin, bpTablet.id), bpTablet, source)
        val pending = (auth as AuthorizationResult.NeedsSafetyConfirmation).pending
        return PendingSafetyHolder().apply { stage(pending, utteranceId) }
    }

    private fun createViewModel(
        source: Source,
        speech: FakeSpeechOutput = FakeSpeechOutput(),
        holder: PendingSafetyHolder = PendingSafetyHolder(),
        learner: FakeConfirmedLearner = FakeConfirmedLearner(),
    ): MedicineCheckViewModel =
        MedicineCheckViewModel(
            savedStateHandle = SavedStateHandle(mapOf("phraseId" to bpTablet.id.value, "source" to source)),
            pendingSafetyHolder = holder,
            phraseRepository = FakePhraseRepository(listOf(bpTablet)),
            utteranceLookup = FakeUtteranceLookup(),
            learner = learner,
            speechOutput = speech,
            authorizer = SelectionAuthorizer(),
        )
}
