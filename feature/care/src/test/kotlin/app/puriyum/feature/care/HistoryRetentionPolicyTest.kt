package app.puriyum.feature.care

import app.puriyum.core.data.settings.Settings
import app.puriyum.core.model.HistoryEvent
import app.puriyum.core.model.Outcome
import app.puriyum.core.model.Source
import app.puriyum.feature.care.retention.HistoryRetentionPolicy
import app.puriyum.feature.care.retention.RetentionResult
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test

class HistoryRetentionPolicyTest {
    @Test
    fun cutoffIsExactlyThirtyDaysEarlierAndPrunesOldRows() =
        runTest {
            val now = 40L * CareConstants.MILLIS_PER_DAY
            val oldTime = 5L * CareConstants.MILLIS_PER_DAY
            val freshTime = 20L * CareConstants.MILLIS_PER_DAY
            val history =
                FakeHistoryRepository(
                    listOf(
                        HistoryEvent("old", oldTime, null, Outcome.STAYED_QUIET, Source.VOICE, emptyList(), null),
                        HistoryEvent("fresh", freshTime, null, Outcome.SPOKEN, Source.VOICE, emptyList(), null),
                    ),
                )
            val policy =
                HistoryRetentionPolicy(
                    settingsRepository = FakeSettingsRepository(Settings(historyAutoDelete = true)),
                    historyRepository = history,
                    timeSource = FakeTimeSource(now),
                )

            val expectedCutoff = 10L * CareConstants.MILLIS_PER_DAY
            assertThat(policy.cutoffMillis(now)).isEqualTo(expectedCutoff)

            val result = policy.pruneIfEnabled()
            assertThat(result).isEqualTo(RetentionResult.Pruned(deletedCount = 1, cutoffMillis = expectedCutoff))
            assertThat(history.events.value.map { it.id }).containsExactly("fresh")
        }

    @Test
    fun skipsWhenAutoDeleteIsDisabled() =
        runTest {
            val now = 40L * CareConstants.MILLIS_PER_DAY
            val history =
                FakeHistoryRepository(
                    listOf(
                        HistoryEvent("old", 1L, null, Outcome.STAYED_QUIET, Source.VOICE, emptyList(), null),
                    ),
                )
            val policy =
                HistoryRetentionPolicy(
                    settingsRepository = FakeSettingsRepository(Settings(historyAutoDelete = false)),
                    historyRepository = history,
                    timeSource = FakeTimeSource(now),
                )

            val result = policy.pruneIfEnabled()
            assertThat(result).isEqualTo(RetentionResult.SkippedDisabled)
            assertThat(history.events.value).hasSize(1)
        }
}
