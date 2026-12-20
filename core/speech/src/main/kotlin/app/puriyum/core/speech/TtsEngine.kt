package app.puriyum.core.speech

import kotlinx.coroutines.flow.StateFlow

/** Outcome of a single text-to-speech synthesis request. */
internal sealed interface TtsOutcome {
    /** Utterance completed normally. */
    data object Done : TtsOutcome

    /** Utterance was interrupted by [TtsEngine.stop] or a newer utterance. */
    data object Cancelled : TtsOutcome

    /** Utterance failed with an expected [reason]. */
    data class Error(
        val reason: SpeechError,
    ) : TtsOutcome
}

/**
 * Internal abstraction over Android `TextToSpeech` so [DefaultSpeechOutput] is unit-testable on
 * the JVM without exposing raw-text synthesis outside `:core:speech` (INV-01).
 */
internal interface TtsEngine {
    /** Current language and engine availability state. */
    val status: StateFlow<TtsStatus>

    /** Starts initializing the underlying engine if it has not been initialized yet. */
    fun warmUp()

    /**
     * Initializes the underlying engine if needed and suspends until [TtsStatus] is resolved
     * past [TtsStatus.INITIALIZING].
     */
    suspend fun awaitStatus(): TtsStatus

    /**
     * Speaks [text] using [localeTag] (BCP 47, such as `ta-IN` or `en-IN`) at [speechRate].
     * Suspends until playback completes, fails, or [stop] is called.
     */
    suspend fun speak(
        text: String,
        localeTag: String,
        speechRate: Float,
    ): TtsOutcome

    /** Stops the active utterance immediately. Safe to call when idle. */
    fun stop()
}
