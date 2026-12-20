package app.puriyum

import android.app.Application
import app.puriyum.core.speech.SpeechOutput
import app.puriyum.feature.care.retention.HistoryRetentionWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/** Application class: Hilt entry point, TTS warm-up, and daily retention scheduling. */
@HiltAndroidApp
class PuriyumApp : Application() {
    @Inject
    internal lateinit var speechOutput: SpeechOutput

    override fun onCreate() {
        super.onCreate()
        if (::speechOutput.isInitialized) {
            runCatching { speechOutput.warmUp() }
        }
        runCatching { HistoryRetentionWorker.scheduleDaily(this) }
    }
}
