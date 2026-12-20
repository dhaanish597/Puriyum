package app.puriyum.core.speech

/** Availability state of the device text-to-speech engine for Puriyum (source of truth section 15). */
public enum class TtsStatus {
    /** The text-to-speech engine has not finished initializing yet. */
    INITIALIZING,

    /** Tamil (`ta-IN`) speech synthesis is available and ready. */
    READY,

    /** Tamil voice data is missing, so speech output falls back to English (`en-IN`). */
    TAMIL_MISSING,

    /** No usable speech synthesis voice is available on this device. */
    UNAVAILABLE,
}
