package app.puriyum.feature.onboarding

import app.cash.turbine.test
import app.puriyum.core.data.repo.AddTakeResult
import app.puriyum.core.data.settings.OnboardingStep
import app.puriyum.core.data.usecase.LearnConfirmedResult
import app.puriyum.core.data.usecase.PendingUtterance
import app.puriyum.core.data.usecase.RecogniseOutcome
import app.puriyum.core.dsp.FeatureMatrix
import app.puriyum.core.model.Candidate
import app.puriyum.core.model.GateDecision
import app.puriyum.core.model.PhraseId
import app.puriyum.core.recognition.RecognitionLatency
import app.puriyum.core.recognition.RecognitionOutcome
import app.puriyum.feature.onboarding.quicktest.QuickTestItemStatus
import app.puriyum.feature.onboarding.quicktest.QuickTestUiEffect
import app.puriyum.feature.onboarding.quicktest.QuickTestUiEvent
import app.puriyum.feature.onboarding.quicktest.QuickTestViewModel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuickTestViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun summaryCountsUnderstoodPhrasesAndFinishMarksOnboardingDone() =
        runTest {
            val p1 = testPhrase("p.1", ta = "ஒன்று", en = "One")
            val p2 = testPhrase("p.2", ta = "இரண்டு", en = "Two")
            val settingsRepo = FakeSettingsRepository()
            val confirmedIds = mutableListOf<PhraseId>()
            val vm = createQuickTestVm(p1, p2, settingsRepo, confirmedIds)

            val firstId =
                vm.uiState.value.items[0]
                    .phrase.id
            val secondId =
                vm.uiState.value.items[1]
                    .phrase.id
            val firstMatched = firstId == p1.id

            vm.onEvent(QuickTestUiEvent.ToggleRecording)
            val expectedFirst = if (firstMatched) QuickTestItemStatus.MATCHED else QuickTestItemStatus.MISSED
            assertThat(
                vm.uiState.value.items[0]
                    .status,
            ).isEqualTo(expectedFirst)

            vm.onEvent(QuickTestUiEvent.Next)
            vm.onEvent(QuickTestUiEvent.ToggleRecording)
            assertThat(
                vm.uiState.value.items[1]
                    .status,
            ).isEqualTo(QuickTestItemStatus.MISSED)

            vm.onEvent(QuickTestUiEvent.Next)
            assertThat(vm.uiState.value.isFinished).isTrue()
            assertThat(vm.uiState.value.totalCount).isEqualTo(2)
            assertThat(vm.uiState.value.understoodFirstTimeCount).isEqualTo(if (firstMatched) 1 else 0)
            assertThat(confirmedIds).containsExactly(firstId, secondId)

            vm.effects.test {
                vm.onEvent(QuickTestUiEvent.Finish)
                assertThat(awaitItem()).isEqualTo(QuickTestUiEffect.NavigateToSpeak)
                cancelAndIgnoreRemainingEvents()
            }
            assertThat(settingsRepo.current.onboardingStep).isEqualTo(OnboardingStep.DONE)
        }

    private fun createQuickTestVm(
        p1: app.puriyum.core.model.Phrase,
        p2: app.puriyum.core.model.Phrase,
        settingsRepo: FakeSettingsRepository,
        confirmedIds: MutableList<PhraseId>,
    ): QuickTestViewModel {
        var callIndex = 0
        return QuickTestViewModel(
            phraseRepository = FakePhraseRepository(listOf(p1, p2)),
            audioCapture = FakeAudioCapture(),
            recognizer = {
                val predicted = if (callIndex == 0) p1.id else PhraseId("other")
                val other = if (callIndex == 0) p2.id else p1.id
                callIndex++
                RecogniseOutcome.Recognized(pendingUtterance("u-$callIndex", predicted, other))
            },
            sampleLearner = { _, targetId ->
                confirmedIds += targetId
                LearnConfirmedResult.NotSaved(AddTakeResult.CapReached)
            },
            settingsRepository = settingsRepo,
        )
    }

    private fun pendingUtterance(
        id: String,
        predicted: PhraseId,
        other: PhraseId,
    ): PendingUtterance {
        val top = Candidate(predicted, 0.9f, 0.1f, 0.2f)
        val alt = Candidate(other, 0.1f, 0.8f, 0.8f)
        val decision = GateDecision.Confident(top, listOf(top, alt))
        return PendingUtterance(
            id = id,
            wav = ByteArray(0),
            durationMs = 500,
            speechRmsDb = -20f,
            result =
                RecognitionOutcome.Decided(
                    decision = decision,
                    latency = RecognitionLatency(0L, 0L, 0L, 0L),
                    trimmedSamples = FloatArray(0),
                    mfcc = FeatureMatrix(1, 1, FloatArray(1)),
                    encoded = null,
                ),
            createdAtMs = 0L,
            modelVersion = 1,
            encoderId = "mfcc-only",
        )
    }
}
