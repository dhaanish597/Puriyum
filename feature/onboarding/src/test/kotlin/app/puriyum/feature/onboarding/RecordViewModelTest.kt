package app.puriyum.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import app.puriyum.core.audio.CaptureResult
import app.puriyum.core.audio.RecordingError
import app.puriyum.core.audio.StopReason
import app.puriyum.core.data.storage.StorageCheck
import app.puriyum.feature.onboarding.record.RecordMessage
import app.puriyum.feature.onboarding.record.RecordUiEffect
import app.puriyum.feature.onboarding.record.RecordUiEvent
import app.puriyum.feature.onboarding.record.RecordViewModel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecordViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun permissionDeniedBlocksRecordingAndRequestsPermission() =
        runTest {
            val capture = FakeAudioCapture()
            val vm = createViewModel(capture = capture)
            vm.onEvent(RecordUiEvent.PermissionChanged(false))

            vm.effects.test {
                vm.onEvent(RecordUiEvent.ToggleRecording)
                assertThat(awaitItem()).isEqualTo(RecordUiEffect.RequestPermission)
                cancelAndIgnoreRemainingEvents()
            }
            assertThat(vm.uiState.value.message).isEqualTo(RecordMessage.PERMISSION_DENIED)
            assertThat(vm.uiState.value.isRecording).isFalse()
        }

    @Test
    fun lowStorageBlocksRecordingWithMessage() =
        runTest {
            val lowStorage = StorageCheck(freeBytes = { 10L * 1024 * 1024 })
            val vm = createViewModel(storageCheck = lowStorage)

            vm.uiState.test {
                val state = awaitItem()
                assertThat(state.isLowStorage).isTrue()
                assertThat(state.message).isEqualTo(RecordMessage.LOW_STORAGE)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun tooShortAndQuietAndClippedTakesProduceFriendlyMessages() =
        runTest {
            val capture = FakeAudioCapture()
            val vm = createViewModel(capture = capture)

            capture.nextResult = CaptureResult.Failed(RecordingError.TooShort)
            vm.onEvent(RecordUiEvent.ToggleRecording)
            assertThat(vm.uiState.value.message).isEqualTo(RecordMessage.TOO_SHORT)

            capture.nextResult =
                CaptureResult.Captured(syntheticSpeechPcm(durationMs = 800, amplitude = 0.006), 800, StopReason.USER)
            vm.onEvent(RecordUiEvent.ToggleRecording)
            assertThat(vm.uiState.value.message).isEqualTo(RecordMessage.TOO_QUIET)

            capture.nextResult =
                CaptureResult.Captured(syntheticSpeechPcm(durationMs = 800, amplitude = 1.0), 800, StopReason.USER)
            vm.onEvent(RecordUiEvent.ToggleRecording)
            assertThat(vm.uiState.value.message).isEqualTo(RecordMessage.CLIPPED)
        }

    @Test
    fun criticalPhraseRequiresThreeTakesBeforeAdvancing() =
        runTest {
            val capture = FakeAudioCapture()
            val criticalPhrase = testPhrase("health.bp", critical = true)
            val vm = createViewModel(phrases = listOf(criticalPhrase), capture = capture)

            assertThat(vm.uiState.value.requiredTakes).isEqualTo(3)
            assertThat(vm.uiState.value.takeSlots).hasSize(3)
            assertThat(vm.uiState.value.canAdvance).isFalse()

            repeat(2) {
                vm.onEvent(RecordUiEvent.ToggleRecording)
            }
            assertThat(vm.uiState.value.acceptedTakesCount).isEqualTo(2)
            assertThat(vm.uiState.value.canAdvance).isFalse()

            vm.onEvent(RecordUiEvent.ToggleRecording)
            assertThat(vm.uiState.value.acceptedTakesCount).isEqualTo(3)
            assertThat(vm.uiState.value.canAdvance).isTrue()
        }

    @Test
    fun stopRecordingCallsCaptureStopForLifecycleOnStop() =
        runTest {
            val capture = FakeAudioCapture()
            val vm = createViewModel(capture = capture)

            vm.onEvent(RecordUiEvent.StopRecording)

            assertThat(capture.stopCount).isEqualTo(1)
        }

    private fun createViewModel(
        phrases: List<app.puriyum.core.model.Phrase> = listOf(testPhrase("needs.water")),
        capture: FakeAudioCapture = FakeAudioCapture(),
        storageCheck: StorageCheck = StorageCheck(freeBytes = { 500L * 1024 * 1024 }),
    ): RecordViewModel =
        RecordViewModel(
            phraseRepository = FakePhraseRepository(initialPhrases = phrases),
            takeRepository = FakeTakeRepository(),
            settingsRepository = FakeSettingsRepository(),
            audioCapture = capture,
            storageCheck = storageCheck,
            savedStateHandle = SavedStateHandle(),
        )
}
