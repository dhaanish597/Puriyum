package app.puriyum.feature.care

import app.cash.turbine.test
import app.puriyum.feature.care.pin.CaregiverPinEffect
import app.puriyum.feature.care.pin.CaregiverPinViewModel
import app.puriyum.feature.care.pin.PinMessage
import app.puriyum.feature.care.pin.PinMode
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CaregiverPinViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    @Test
    fun createAndConfirmPinUnlocks() =
        runTest {
            val time = FakeTimeSource()
            val settings = FakeSettingsRepository()
            val verifier = FakePinVerifier(settings, time)
            val vm = CaregiverPinViewModel(settings, verifier, time)
            advanceUntilIdle()

            assertThat(vm.uiState.value.mode).isEqualTo(PinMode.CREATE)
            vm.effects.test {
                listOf(1, 2, 3, 4).forEach(vm::onDigit)
                advanceUntilIdle()
                assertThat(vm.uiState.value.mode).isEqualTo(PinMode.CONFIRM)

                listOf(1, 2, 3, 4).forEach(vm::onDigit)
                advanceUntilIdle()
                assertThat(awaitItem()).isEqualTo(CaregiverPinEffect.Unlocked)
                assertThat(verifier.storedPin).isEqualTo("1234")
            }
        }

    @Test
    fun verifyLocksOutAfterFiveWrongTries() =
        runTest {
            val time = FakeTimeSource(1_000_000L)
            val settings = FakeSettingsRepository()
            val verifier = FakePinVerifier(settings, time)
            verifier.setPin("2468")
            val vm = CaregiverPinViewModel(settings, verifier, time)
            advanceUntilIdle()

            assertThat(vm.uiState.value.mode).isEqualTo(PinMode.UNLOCK)
            repeat(5) {
                listOf(9, 9, 9, 9).forEach(vm::onDigit)
                runCurrent()
            }

            val lockedState = vm.uiState.value
            assertThat(lockedState.lockedRemainingSeconds).isEqualTo(30L)
            assertThat(lockedState.message).isEqualTo(PinMessage.Locked(30L))
            assertThat(lockedState.isInputDisabled).isTrue()
        }

    @Test
    fun verifyCorrectPinUnlocks() =
        runTest {
            val time = FakeTimeSource()
            val settings = FakeSettingsRepository()
            val verifier = FakePinVerifier(settings, time)
            verifier.setPin("1357")
            val vm = CaregiverPinViewModel(settings, verifier, time)
            advanceUntilIdle()

            vm.effects.test {
                listOf(1, 3, 5, 7).forEach(vm::onDigit)
                advanceUntilIdle()
                assertThat(awaitItem()).isEqualTo(CaregiverPinEffect.Unlocked)
            }
        }
}
