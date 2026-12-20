package app.puriyum.feature.care.retention

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.puriyum.core.data.repo.HistoryRepository
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.data.settings.SettingsRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/** EntryPoint exposing repositories needed by [HistoryRetentionWorker]. */
@EntryPoint
@InstallIn(SingletonComponent::class)
public interface HistoryRetentionEntryPoint {
    /** Settings repository holding the `historyAutoDelete` toggle. */
    public fun settingsRepository(): SettingsRepository

    /** History repository holding timestamped events. */
    public fun historyRepository(): HistoryRepository

    /** Clock supplying epoch milliseconds. */
    public fun timeSource(): TimeSource
}

/**
 * Periodic daily worker enforcing the 30-day history auto-delete policy (source of truth section 21).
 */
public class HistoryRetentionWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val deps =
            EntryPointAccessors.fromApplication(
                applicationContext,
                HistoryRetentionEntryPoint::class.java,
            )
        val policy =
            HistoryRetentionPolicy(
                settingsRepository = deps.settingsRepository(),
                historyRepository = deps.historyRepository(),
                timeSource = deps.timeSource(),
            )
        policy.pruneIfEnabled()
        return Result.success()
    }

    public companion object {
        /** Unique periodic work name. */
        public const val WORK_NAME: String = "puriyum_history_retention"

        /** Enqueues the daily retention job if not already scheduled. */
        public fun scheduleDaily(context: Context) {
            val constraints = Constraints.Builder().setRequiresBatteryNotLow(true).build()
            val request =
                PeriodicWorkRequestBuilder<HistoryRetentionWorker>(1L, TimeUnit.DAYS)
                    .setConstraints(constraints)
                    .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
