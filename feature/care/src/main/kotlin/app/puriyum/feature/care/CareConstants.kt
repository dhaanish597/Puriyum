package app.puriyum.feature.care

/** Shared constants for the Care feature (source of truth sections 12, 17, 19, 20, 21). */
internal object CareConstants {
    /** Number of days retained when history auto-delete is enabled. */
    const val HISTORY_RETENTION_DAYS: Long = 30L

    /** Milliseconds in one day (24 hours). */
    const val MILLIS_PER_DAY: Long = 86_400_000L

    /** Number of days shown in the caregiver weekly bar chart. */
    const val WEEK_DAYS: Int = 7

    /** Milliseconds in one second. */
    const val MILLIS_PER_SECOND: Long = 1_000L

    /** Normal number of takes required for a non-critical phrase. */
    const val NORMAL_TAKES_REQUIRED: Int = 2

    /** Number of takes required for a safety-critical phrase. */
    const val CRITICAL_TAKES_REQUIRED: Int = 3

    /** Minimum Android API level where NNAPI opt-in toggle is shown (section 17). */
    const val NNAPI_OPT_IN_API: Int = 35

    /** Directory name under `cacheDir` holding exported `.puriyum` files. */
    const val EXPORTS_CACHE_DIR: String = "exports"

    /** File extension for encrypted transfer bundles. */
    const val EXPORT_EXTENSION: String = ".puriyum"

    /** MIME type for sharing encrypted transfer bundles. */
    const val EXPORT_MIME_TYPE: String = "application/octet-stream"

    /** FileProvider authority suffix expected in `:app`. */
    const val FILE_PROVIDER_SUFFIX: String = ".fileprovider"

    /** Number of bars rendered in the mini recording waveform. */
    const val WAVEFORM_BARS: Int = 24

    /** Number of digits in a transfer pairing code. */
    const val PAIRING_CODE_LENGTH: Int = 6

    /** App version written into exported bundle manifests. */
    const val DEFAULT_APP_VERSION: String = "0.1.0-prototype"

    /** Default encoder id when no active model exists yet. */
    const val DEFAULT_ENCODER_ID: String = "mfcc-only"

    /** Default feature version written into exported bundle manifests. */
    const val DEFAULT_FEATURE_VERSION: Int = 1

    /** Maximum number of attempts before temporary PIN lockout begins. */
    const val PIN_MAX_ATTEMPTS: Int = 5

    /** Minimum slider increment for dwell delay in milliseconds. */
    const val DWELL_STEP_MS: Int = 100

    /** Speech rate step display rounding multiplier. */
    const val SPEECH_RATE_DECIMALS: Float = 100f

    /** Suffix used for encrypted WAV audio files under `takes/` and `family/`. */
    const val ENCRYPTED_WAV_SUFFIX: String = ".wav.enc"
}
