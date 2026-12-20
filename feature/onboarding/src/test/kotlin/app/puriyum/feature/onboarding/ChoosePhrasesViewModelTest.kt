package app.puriyum.feature.onboarding

import app.cash.turbine.test
import app.puriyum.core.data.seed.SeedCategory
import app.puriyum.core.data.seed.SeedPack
import app.puriyum.core.data.seed.SeedPackResult
import app.puriyum.core.data.seed.SeedPhrase
import app.puriyum.core.data.settings.OnboardingStep
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseSource
import app.puriyum.feature.onboarding.choose.ChooseError
import app.puriyum.feature.onboarding.choose.ChoosePhrasesUiEffect
import app.puriyum.feature.onboarding.choose.ChoosePhrasesUiEvent
import app.puriyum.feature.onboarding.choose.ChoosePhrasesViewModel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChoosePhrasesViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun startRecordingRequiresAtLeastEightPhrases() =
        runTest {
            val pack =
                SeedPack(
                    version = 1,
                    language = "ta",
                    categories = listOf(SeedCategory("needs", "தேவை", "Needs", 1)),
                    phrases =
                        (1..10).map { i ->
                            SeedPhrase("p.$i", "needs", "சொல் $i", "Phrase $i", critical = false, isDefault = i <= 7)
                        },
                )
            val phraseRepo = FakePhraseRepository()
            val settingsRepo = FakeSettingsRepository()
            val vm = ChoosePhrasesViewModel(phraseRepo, settingsRepo) { SeedPackResult.Loaded(pack) }

            assertThat(vm.uiState.value.selectedCount).isEqualTo(7)
            assertThat(vm.uiState.value.canStartRecording).isFalse()

            vm.onEvent(ChoosePhrasesUiEvent.TogglePhrase(PhraseId("p.8")))
            assertThat(vm.uiState.value.selectedCount).isEqualTo(8)
            assertThat(vm.uiState.value.canStartRecording).isTrue()

            vm.effects.test {
                vm.onEvent(ChoosePhrasesUiEvent.StartRecording)
                assertThat(awaitItem()).isEqualTo(ChoosePhrasesUiEffect.NavigateToRecord(0))
                cancelAndIgnoreRemainingEvents()
            }
            assertThat(settingsRepo.current.onboardingStep).isEqualTo(OnboardingStep.RECORD)
            assertThat(phraseRepo.lastSelectedActive).hasSize(8)
        }

    @Test
    fun addCustomPhraseAndFamilyWordAddsAndSelectsThem() =
        runTest {
            val pack =
                SeedPack(
                    version = 1,
                    language = "ta",
                    categories = listOf(SeedCategory("health", "மருந்து", "Health", 1)),
                    phrases = emptyList(),
                )
            val phraseRepo = FakePhraseRepository()
            val vm = ChoosePhrasesViewModel(phraseRepo, FakeSettingsRepository()) { SeedPackResult.Loaded(pack) }

            vm.onEvent(ChoosePhrasesUiEvent.AddCustomPhrase("மாத்திரை நேரம்", "Tablet time", "health", critical = true))
            vm.onEvent(ChoosePhrasesUiEvent.AddFamilyWord("ba", "தண்ணீர் வேணும்", "I need water", "health"))

            val phrases = vm.uiState.value.phrases
            assertThat(phrases).hasSize(2)
            assertThat(phrases[0].critical).isTrue()
            assertThat(phrases[0].source).isEqualTo(PhraseSource.CUSTOM)
            assertThat(phrases[1].source).isEqualTo(PhraseSource.FAMILY_WORD)
            assertThat(phrases[1].spokenTa).isEqualTo("தண்ணீர் வேணும்")
            assertThat(vm.uiState.value.selectedCount).isEqualTo(2)
        }

    @Test
    fun cannotSelectMoreThanSixtyPhrases() =
        runTest {
            val pack =
                SeedPack(
                    version = 1,
                    language = "ta",
                    categories = listOf(SeedCategory("needs", "தேவை", "Needs", 1)),
                    phrases =
                        (1..61).map { i ->
                            SeedPhrase("p.$i", "needs", "சொல் $i", "Phrase $i", critical = false, isDefault = i <= 60)
                        },
                )
            val vm =
                ChoosePhrasesViewModel(FakePhraseRepository(), FakeSettingsRepository()) {
                    SeedPackResult.Loaded(pack)
                }

            assertThat(vm.uiState.value.selectedCount).isEqualTo(60)
            vm.onEvent(ChoosePhrasesUiEvent.TogglePhrase(PhraseId("p.61")))
            assertThat(vm.uiState.value.selectedCount).isEqualTo(60)
            assertThat(vm.uiState.value.error).isEqualTo(ChooseError.MAX_PHRASES_REACHED)
        }
}
