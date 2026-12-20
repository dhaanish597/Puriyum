package app.puriyum.feature.care.retention

import app.puriyum.core.data.repo.HistoryRepository
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.feature.care.CareConstants
import kotlinx.coroutines.flow.first

/** Result of running [HistoryRetentionPolicy.pruneIfEnabled]. */
public sealed interface RetentionResult {
    /** Auto-delete is turned off, so nothing was removed. */
    public data object SkippedDisabled : RetentionResult

    /** Auto-delete ran and removed [deletedCount] events strictly older than [cutoffMillis]. */
    public data class Pruned(
        val deletedCount: Int,
        val cutoffMillis: Long,
    ) : RetentionResult
}

/**
 * Pure retention helper that removes history events older than 30 days when auto-delete is enabled
 * (source of truth section 21). Testable directly on JVM without WorkManager.
 */
public class HistoryRetentionPolicy(
    private val settingsRepository: SettingsRepository,
    private val historyRepository: HistoryRepository,
    private val timeSource: TimeSource,
    private val retentionDays: Long = CareConstants.HISTORY_RETENTION_DAYS,
) {
    /** Computes the retention cutoff epoch timestamp for [nowMillis]. */
    public fun cutoffMillis(nowMillis: Long): Long =
        nowMillis - retentionDays * CareConstants.MILLIS_PER_DAY

    /** Deletes expired history events when `historyAutoDelete` is enabled; skips otherwise. */
    public suspend fun pruneIfEnabled(): RetentionResult {
        val enabled = settingsRepository.settings.first().historyAutoDelete
        if (!enabled) return RetentionResult.SkippedDisabled
        val cutoff = cutoffMillis(timeSource.nowMillis())
        val deleted = historyRepository.deleteOlderThan(cutoff)
        return RetentionResult.Pruned(deletedCount = deleted, cutoffMillis = cutoff)
    }
}
