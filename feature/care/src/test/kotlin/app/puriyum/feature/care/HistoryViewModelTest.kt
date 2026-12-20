package app.puriyum.feature.care

import app.cash.turbine.test
import app.puriyum.core.model.HistoryEvent
import app.puriyum.core.model.Outcome
import app.puriyum.core.model.Source
import app.puriyum.core.recognition.SelectionAuthorizer
import app.puriyum.feature.care.history.HistoryEffect
import app.puriyum.feature.care.history.HistoryViewModel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    @Test
    fun groupsByDayAndTogglesAutoDelete() =
        runTest {
            val fixture = buildFixture()
            advanceUntilIdle()

            val groups = fixture.vm.uiState.value.groups
            assertThat(groups).hasSize(2)
            assertThat(groups[0].day).isEqualTo(fixture.today)
            assertThat(groups[1].day).isEqualTo(fixture.today.minusDays(1))

            fixture.vm.onAutoDeleteChange(false)
            advanceUntilIdle()
            assertThat(
                fixture.settings.settings
                    .first()
                    .historyAutoDelete,
            ).isFalse()
        }

    @Test
    fun replayRoutesCriticalToMedicineCheckAndSpeaksNonCritical() =
        runTest {
            val fixture = buildFixture()
            advanceUntilIdle()

            val groups = fixture.vm.uiState.value.groups
            val medRow = groups[0].rows.first()
            fixture.vm.effects.test {
                fixture.vm.onReplaySelected(medRow, FakeClick)
                advanceUntilIdle()
                assertThat(awaitItem()).isEqualTo(HistoryEffect.OpenMedicineCheck(fixture.medId, Source.HISTORY))
                assertThat(fixture.speech.spoken).isEmpty()
            }

            val waterRow = groups[1].rows.first()
            fixture.vm.onReplaySelected(waterRow, FakeClick)
            advanceUntilIdle()
            assertThat(fixture.speech.spoken).hasSize(1)
            assertThat(
                fixture.speech.spoken
                    .first()
                    .phrase.id,
            ).isEqualTo(fixture.waterId)
        }

    private data class Fixture(
        val vm: HistoryViewModel,
        val settings: FakeSettingsRepository,
        val speech: FakeSpeechOutput,
        val today: LocalDate,
        val medId: app.puriyum.core.model.PhraseId,
        val waterId: app.puriyum.core.model.PhraseId,
    )

    private fun buildFixture(): Fixture {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.of(2026, 12, 20)
        val now =
            today
                .atTime(15, 0)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        val yesterday =
            today
                .minusDays(1)
                .atTime(9, 0)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        val medPhrase = samplePhrase("med1", "எனக்கு BP மாத்திரை வேணும்", "BP tablet", critical = true)
        val waterPhrase = samplePhrase("w1", "தண்ணீர் வேணும்", "Water", critical = false)
        val events =
            listOf(
                HistoryEvent("h1", now - 1000L, medPhrase.id, Outcome.CONFIRMED, Source.VOICE, emptyList(), 100),
                HistoryEvent("h2", yesterday, waterPhrase.id, Outcome.SPOKEN, Source.BOARD, emptyList(), null),
            )
        val settings = FakeSettingsRepository()
        val speech = FakeSpeechOutput()
        val vm =
            HistoryViewModel(
                historyRepository = FakeHistoryRepository(events),
                phraseRepository = FakePhraseRepository(listOf(medPhrase, waterPhrase)),
                settingsRepository = settings,
                selectionAuthorizer = SelectionAuthorizer(),
                speechOutput = speech,
                timeSource = FakeTimeSource(now),
            )
        return Fixture(vm, settings, speech, today, medPhrase.id, waterPhrase.id)
    }
}
