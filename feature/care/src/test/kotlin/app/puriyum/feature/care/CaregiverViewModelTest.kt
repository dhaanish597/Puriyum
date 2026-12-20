package app.puriyum.feature.care

import app.cash.turbine.test
import app.puriyum.core.data.repo.Profile
import app.puriyum.core.data.repo.TeachInboxItem
import app.puriyum.core.model.HistoryEvent
import app.puriyum.core.model.Outcome
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseQuality
import app.puriyum.core.model.PhraseQualityStatus
import app.puriyum.core.model.SetupBy
import app.puriyum.core.model.Source
import app.puriyum.core.model.UiLanguage
import app.puriyum.core.model.VoiceOutput
import app.puriyum.core.model.WeakReason
import app.puriyum.feature.care.caregiver.CaregiverViewModel
import app.puriyum.feature.care.caregiver.ExportUiState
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
class CaregiverViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    @Test
    fun loadsRealStatsWeakReasonsAndWeeklyChart() =
        runTest {
            val fixture = buildFixture()
            fixture.vm.uiState.test {
                skipItems(1)
                awaitItem()
                advanceUntilIdle()
                val loaded = expectMostRecentItem()
                assertThat(loaded.displayName).isEqualTo("Murugan")
                assertThat(loaded.learnedCount).isEqualTo(4)
                assertThat(loaded.goodCount).isEqualTo(2)
                assertThat(loaded.weakCount).isEqualTo(2)
                assertThat(loaded.showNnapiSetting).isTrue()
                assertThat(loaded.weakPhrases.first { it.phraseId == PhraseId("p3") }.confusedWithLabel)
                    .isEqualTo("Pain")
                assertThat(loaded.weekCounts).containsExactly(0, 0, 0, 0, 1, 0, 2).inOrder()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun updatesSettingsDeletesInboxAndExportsBundle() =
        runTest {
            val fixture = buildFixture()
            advanceUntilIdle()
            fixture.vm.onSpeechRateChange(1.1f)
            fixture.vm.onVoiceOutputChange(VoiceOutput.FAMILY_VOICE)
            fixture.vm.onDwellEnabledChange(true)
            fixture.vm.onDwellMsChange(1200)
            fixture.vm.onHistoryAutoDeleteChange(false)
            fixture.vm.onNnapiAllowedChange(true)
            fixture.vm.onDeleteInboxItem("in1")
            fixture.vm.onExportModel()
            advanceUntilIdle()

            val updated = fixture.settings.settings.first()
            assertThat(updated.speechRate).isWithin(0.01f).of(1.1f)
            assertThat(updated.voiceOutput).isEqualTo(VoiceOutput.FAMILY_VOICE)
            assertThat(updated.dwellEnabled).isTrue()
            assertThat(updated.dwellMs).isEqualTo(1200)
            assertThat(updated.historyAutoDelete).isFalse()
            assertThat(updated.nnapiAllowed).isTrue()
            assertThat(fixture.inbox.items.value).isEmpty()
            assertThat(fixture.vm.uiState.value.exportState).isEqualTo(
                ExportUiState.Ready("/tmp/a.puriyum", "a.puriyum", "123456"),
            )
        }

    private data class Fixture(
        val vm: CaregiverViewModel,
        val settings: FakeSettingsRepository,
        val inbox: FakeTeachInboxRepository,
    )

    private fun buildFixture(): Fixture {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.of(2026, 12, 20)
        val now =
            today
                .atTime(12, 0)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        val twoDaysAgo =
            today
                .minusDays(2)
                .atTime(10, 0)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        val inbox = FakeTeachInboxRepository(listOf(TeachInboxItem("in1", now)))
        val settings = FakeSettingsRepository()
        val vm =
            CaregiverViewModel(
                profileRepository = FakeProfileRepository(Profile("Murugan", UiLanguage.TA, SetupBy.FAMILY, 1L, 1, 1L)),
                phraseRepository = FakePhraseRepository(testPhrases()),
                phraseQualityRepository = FakePhraseQualityRepository(testQualities()),
                historyRepository = FakeHistoryRepository(testHistory(now, twoDaysAgo)),
                teachInboxRepository = inbox,
                settingsRepository = settings,
                bundleExporter = { BundleExportOutcome.Exported("/tmp/a.puriyum", "a.puriyum", "123456") },
                deviceInfoProvider = { DeviceInfo(35, "Test", "M1", "SoC") },
                timeSource = FakeTimeSource(now),
            )
        return Fixture(vm, settings, inbox)
    }

    private fun testPhrases() =
        listOf(
            samplePhrase("p1", "தண்ணீர் வேணும்", "Water"),
            samplePhrase("p2", "வலி", "Pain"),
            samplePhrase("p3", "சுகர் டெஸ்ட்", "Sugar test"),
            samplePhrase("p4", "கழிவறை", "Toilet"),
        )

    private fun testQualities() =
        listOf(
            PhraseQuality(PhraseId("p1"), 1, PhraseQualityStatus.GOOD, null),
            PhraseQuality(PhraseId("p2"), 1, PhraseQualityStatus.GOOD, null),
            PhraseQuality(PhraseId("p3"), 1, PhraseQualityStatus.WEAK, WeakReason.ConfusedWith(PhraseId("p2"))),
            PhraseQuality(PhraseId("p4"), 1, PhraseQualityStatus.WEAK, WeakReason.TooFewTakes),
        )

    private fun testHistory(
        now: Long,
        twoDaysAgo: Long,
    ) = listOf(
        HistoryEvent("e1", now - 1000L, PhraseId("p1"), Outcome.SPOKEN, Source.VOICE, emptyList(), 100),
        HistoryEvent("e2", now - 2000L, PhraseId("p2"), Outcome.BOARD, Source.BOARD, emptyList(), null),
        HistoryEvent("e3", now - 3000L, null, Outcome.STAYED_QUIET, Source.VOICE, emptyList(), 120),
        HistoryEvent("e4", twoDaysAgo, PhraseId("p1"), Outcome.SPOKEN, Source.VOICE, emptyList(), 90),
    )
}
