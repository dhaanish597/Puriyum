package app.puriyum.core.speech

/** Expected failure reasons when attempting to speak a phrase. */
public sealed interface SpeechError {
    /** The text-to-speech engine is not available on this device. */
    public data object EngineUnavailable : SpeechError

    /** Android text-to-speech failed to queue or synthesize the utterance. */
    public data object SynthesisFailed : SpeechError

    /** Playing a family voice audio clip failed. */
    public data object PlaybackFailed : SpeechError

    /** Transient audio focus could not be obtained. */
    public data object FocusDenied : SpeechError
}

/** Lifecycle events emitted by [SpeechOutput.speak] so the UI can show speaking feedback. */
public sealed interface SpeechEvent {
    /** Audio output has started. */
    public data object Started : SpeechEvent

    /** Audio output completed normally. */
    public data object Done : SpeechEvent

    /** Audio output stopped with an expected failure [reason]. */
    public data class Error(
        public val reason: SpeechError,
    ) : SpeechEvent
}
