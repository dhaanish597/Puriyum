package app.puriyum.core.speech

/** Availability of on-device live caption recognition (source of truth section 16). */
public enum class CaptionAvailability {
    /** Device capability and language pack status are still being checked. */
    CHECKING,

    /** On-device recognition is available and the requested language model is installed. */
    READY,

    /** On-device recognition is supported, but the language model must be downloaded by the system. */
    MODEL_MISSING,

    /** On-device recognition is not available on this device or Android version. */
    UNAVAILABLE,
}

/** Expected failures emitted by [CaptionEngine.start]. */
public sealed interface CaptionError {
    /** On-device speech recognition is unavailable on this device. */
    public data object Unavailable : CaptionError

    /** The requested language pack is not installed on the device. */
    public data object ModelMissing : CaptionError

    /** Microphone permission was not granted. */
    public data object InsufficientPermissions : CaptionError

    /** The system speech recognizer is currently busy. */
    public data object Busy : CaptionError

    /** Android speech recognizer reported an error [code]. */
    public data class RecognizerError(
        public val code: Int,
    ) : CaptionError
}

/** Live caption stream events emitted while the Conversation screen is listening. */
public sealed interface CaptionUpdate {
    /** Recognizer is actively listening for the other person's speech. */
    public data object Listening : CaptionUpdate

    /** Interim transcript that may change as more audio arrives. */
    public data class Partial(
        public val text: String,
    ) : CaptionUpdate

    /** Completed utterance transcript. */
    public data class Final(
        public val text: String,
    ) : CaptionUpdate

    /** Captions encountered an expected error [reason]. */
    public data class Error(
        public val reason: CaptionError,
    ) : CaptionUpdate
}
