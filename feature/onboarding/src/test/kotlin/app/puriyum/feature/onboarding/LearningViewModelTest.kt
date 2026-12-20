package app.puriyum.feature.onboarding

import app.cash.turbine.test
import app.puriyum.core.data.settings.OnboardingStep
import app.puriyum.core.data.usecase.LearningLocation
import app.puriyum.core.data.usecase.TrainingError
import app.puriyum.core.data.usecase.TrainingEvent
import app.puriyum.core.data.usecase.TrainingMetrics
import app.puriyum.core.data.usecase.TrainingOutcome
import app.puriyum.core.data.usecase.TrainingProgress
import app.puriyum.core.data.usecase.TrainingStage
import app.puriyum.core.designsystem.components.StageState
import app.puriyum.core.model.ExecutionProvider
import app.puriyum.feature.onboarding.learning.LearningUiEvent
import app.puriyum.feature.onboarding.learning.LearningViewModel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LearningViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun progressSequenceAdvancesThroughAllFourStagesAndSetsWeakCount() =
        runTest {
            val events = MutableSharedFlow<TrainingEvent>(extraBufferCapacity = 16)
            val settingsRepo = FakeSettingsRepository()
            val vm =
                LearningViewModel(
                    trainer = { events },
                    encoderProvider = FakeEncoderProvider(ExecutionProvider.CPU),
                    airplaneModeStatus = { true },
                    phraseRepository = FakePhraseRepository(listOf(testPhrase("p1"), testPhrase("p2"))),
                    takeRepository = FakeTakeRepository(),
                    settingsRepository = settingsRepo,
                )

            vm.uiState.test {
                val initial = awaitItem()
                assertThat(initial.learningLocation).isEqualTo(LearningLocation.THIS_PHONE)
                assertThat(initial.isAirplaneModeOn).isTrue()

                events.emit(TrainingEvent.Progress(TrainingProgress(TrainingStage.LOAD, 0.1f, 2, 4)))
                val load = awaitItem()
                assertThat(load.activeStage).isEqualTo(TrainingStage.LOAD)

                events.emit(TrainingEvent.Progress(TrainingProgress(TrainingStage.ENCODE, 0.5f, 3, 4)))
                val encode = awaitItem()
                assertThat(encode.activeStage).isEqualTo(TrainingStage.ENCODE)
                assertThat(encode.stageRows[0].state).isEqualTo(StageState.DONE)
                assertThat(encode.stageRows[1].state).isEqualTo(StageState.NOW)

                events.emit(TrainingEvent.Progress(TrainingProgress(TrainingStage.TRAIN, 0.8f, 40, 80)))
                assertThat(awaitItem().activeStage).isEqualTo(TrainingStage.TRAIN)

                events.emit(TrainingEvent.Progress(TrainingProgress(TrainingStage.VALIDATE, 0.95f, 4, 4)))
                assertThat(awaitItem().activeStage).isEqualTo(TrainingStage.VALIDATE)

                val metrics = TrainingMetrics("mfcc-only", 100L, 200L, 4, 2, 1, 1, "cpu", false)
                events.emit(TrainingEvent.Completed(TrainingOutcome.Success(1, metrics, goodCount = 1, weakCount = 1)))
                val done = awaitItem()
                assertThat(done.isDone).isTrue()
                assertThat(done.percent).isEqualTo(100)
                assertThat(done.weakCount).isEqualTo(1)
                assertThat(done.goodCount).isEqualTo(1)
                assertThat(settingsRepo.current.onboardingStep).isEqualTo(OnboardingStep.QUICK_TEST)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun errorCanBeRetriedAndAiChipCopyOnlyWhenAccelerated() =
        runTest {
            var attempts = 0
            val events = MutableSharedFlow<TrainingEvent>(extraBufferCapacity = 8)
            val vm =
                LearningViewModel(
                    trainer = {
                        attempts++
                        events
                    },
                    encoderProvider = FakeEncoderProvider(ExecutionProvider.QNN_HTP),
                    airplaneModeStatus = { false },
                    phraseRepository = FakePhraseRepository(),
                    takeRepository = FakeTakeRepository(),
                    settingsRepository = FakeSettingsRepository(),
                )

            assertThat(vm.uiState.value.learningLocation).isEqualTo(LearningLocation.AI_CHIP)
            assertThat(vm.uiState.value.isAirplaneModeOn).isFalse()

            events.emit(TrainingEvent.Completed(TrainingOutcome.Failed(TrainingError.Unexpected("boom"))))
            assertThat(vm.uiState.value.error).isNotNull()

            vm.onEvent(LearningUiEvent.Retry)
            assertThat(attempts).isEqualTo(2)
            assertThat(vm.uiState.value.isRunning).isTrue()
            assertThat(vm.uiState.value.error).isNull()
        }
}
