package app.puriyum.core.data.settings

import app.puriyum.core.model.ExecutionProvider
import app.puriyum.core.model.UiLanguage
import app.puriyum.core.model.VoiceOutput

/** Steps of the first-run flow, in order (source of truth 18.2). */
public enum class OnboardingStep {
    /** Welcome and language. */
    WELCOME,

    /** Consent. */
    CONSENT,

    /** Choosing phrases. */
    CHOOSE,

    /** Recording takes. */
    RECORD,

    /** Learning the voice. */
    LEARNING,

    /** Quick test. */
    QUICK_TEST,

    /** Setup finished. */
    DONE,
}

/**
 * The accelerator decision cached from the last run, so the app need not probe again until something changes.
 *
 * @property provider The provider that worked.
 * @property appVersion App version the choice was made on.
 * @property device Device identifier (model and build) the choice was made on.
 */
public data class AcceleratorChoice(
    val provider: ExecutionProvider,
    val appVersion: String,
    val device: String,
)

/**
 * All settings in one immutable value (source of truth 18.2).
 *
 * @property onboardingStep Where first-run setup stands.
 * @property uiLanguage Interface language.
 * @property voiceOutput Which voice speaks.
 * @property speechRate Text to speech rate multiplier, 0.7 to 1.2.
 * @property dwellEnabled True when dwell-to-select is on.
 * @property dwellMs Dwell time in milliseconds, 600 to 1500.
 * @property historyAutoDelete True when history older than 30 days is deleted daily.
 * @property caregiverPinHash PBKDF2 hash of the caregiver PIN as Base64, or null when no PIN is set.
 * @property caregiverPinSalt Salt of the PIN hash as Base64, or null.
 * @property pinFailCount Consecutive wrong PIN entries.
 * @property pinLockedUntil Time in epoch milliseconds until which PIN entry is locked, 0 when not locked.
 * @property nnapiAllowed True when NNAPI may be tried (only consulted on API 35 and later).
 * @property acceleratorChoice Cached accelerator decision, or null.
 */
public data class Settings(
    val onboardingStep: OnboardingStep = OnboardingStep.WELCOME,
    val uiLanguage: UiLanguage = UiLanguage.TA,
    val voiceOutput: VoiceOutput = VoiceOutput.TAMIL_TTS,
    val speechRate: Float = DEFAULT_SPEECH_RATE,
    val dwellEnabled: Boolean = false,
    val dwellMs: Int = DEFAULT_DWELL_MS,
    val historyAutoDelete: Boolean = true,
    val caregiverPinHash: String? = null,
    val caregiverPinSalt: String? = null,
    val pinFailCount: Int = 0,
    val pinLockedUntil: Long = 0L,
    val nnapiAllowed: Boolean = false,
    val acceleratorChoice: AcceleratorChoice? = null,
) {
    /** True when a caregiver PIN has been set. */
    val hasPin: Boolean get() = caregiverPinHash != null && caregiverPinSalt != null

    public companion object {
        /** Lowest speech rate. */
        public const val MIN_SPEECH_RATE: Float = 0.7f

        /** Highest speech rate. */
        public const val MAX_SPEECH_RATE: Float = 1.2f

        /** Default speech rate, slightly slow for clarity. */
        public const val DEFAULT_SPEECH_RATE: Float = 0.95f

        /** Shortest dwell time in milliseconds. */
        public const val MIN_DWELL_MS: Int = 600

        /** Longest dwell time in milliseconds. */
        public const val MAX_DWELL_MS: Int = 1500

        /** Default dwell time in milliseconds. */
        public const val DEFAULT_DWELL_MS: Int = 900
    }
}
