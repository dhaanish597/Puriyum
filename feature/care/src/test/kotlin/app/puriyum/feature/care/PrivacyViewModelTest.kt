package app.puriyum.feature.care

import app.cash.turbine.test
import app.puriyum.core.data.wipe.WipeResult
import app.puriyum.feature.care.privacy.PrivacyEffect
import app.puriyum.feature.care.privacy.PrivacyViewModel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PrivacyViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    @Test
    fun confirmDeleteInvokesWiperAndEmitsRestartToWelcome() =
        runTest {
            var wipeCalls = 0
            val vm =
                PrivacyViewModel(
                    takeRepository = FakeTakeRepository(initialCount = 12),
                    voiceModelRepository = FakeVoiceModelRepository(),
                    encoderProvider = FakeEncoderProvider(),
                    captionEngine = FakeCaptionEngine(),
                    speechOutput = FakeSpeechOutput(),
                    permissionInspector = { listOf("android.permission.RECORD_AUDIO") },
                    dataWiper = {
                        wipeCalls += 1
                        WipeResult.Completed
                    },
                )
            advanceUntilIdle()

            assertThat(vm.uiState.value.recordingsCount).isEqualTo(12)
            assertThat(vm.uiState.value.permissions).containsExactly("android.permission.RECORD_AUDIO")

            vm.effects.test {
                vm.onRequestDeleteAll()
                assertThat(vm.uiState.value.showDeleteDialog).isTrue()
                vm.onConfirmDeleteAll()
                advanceUntilIdle()

                assertThat(wipeCalls).isEqualTo(1)
                assertThat(awaitItem()).isEqualTo(PrivacyEffect.RestartToWelcome)
            }
        }
}
