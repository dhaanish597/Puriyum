package app.puriyum.core.model

/** Who set the app up. */
public enum class SetupBy {
    /** The person themselves. */
    SELF,

    /** A therapist. */
    THERAPIST,

    /** A family member. */
    FAMILY,
}

/**
 * Language of the interface.
 *
 * @property tag BCP 47 language tag.
 */
public enum class UiLanguage(
    public val tag: String,
) {
    /** Tamil. */
    TA("ta"),

    /** English. */
    EN("en"),
}

/** Which voice speaks a phrase. */
public enum class VoiceOutput {
    /** Tamil text to speech. */
    TAMIL_TTS,

    /** A recorded family voice. */
    FAMILY_VOICE,
}
