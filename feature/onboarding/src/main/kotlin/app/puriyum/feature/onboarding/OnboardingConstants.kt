package app.puriyum.feature.onboarding

/** Shared constants for the onboarding flow (source of truth 5.2 and Appendix B). */
internal object OnboardingConstants {
    const val TOTAL_STEPS: Int = 5
    const val STEP_CONSENT: Int = 1
    const val STEP_CHOOSE: Int = 2
    const val STEP_RECORD: Int = 3
    const val STEP_LEARNING: Int = 4
    const val STEP_QUICK_TEST: Int = 5

    const val CONSENT_TEXT_VERSION: Int = 1

    const val ALL_CATEGORY_ID: String = "all"
    const val MIN_PHRASES_TO_START: Int = 8
    const val RECOMMENDED_PHRASES: Int = 30
    const val MAX_PHRASES: Int = 60

    const val NORMAL_TAKES_REQUIRED: Int = 2
    const val CRITICAL_TAKES_REQUIRED: Int = 3
    const val SECONDS_PER_TAKE_ESTIMATE: Int = 15
    const val SECONDS_PER_MINUTE: Int = 60

    const val QUICK_TEST_PHRASE_COUNT: Int = 5
    const val WAVEFORM_BAR_COUNT: Int = 24
    const val TAKE_WAVEFORM_BARS: Int = 12
    const val PERCENT_MAX: Int = 100
    const val MS_PER_SECOND: Int = 1_000

    const val STAGE_LOAD_NUMBER: Int = 1
    const val STAGE_ENCODE_NUMBER: Int = 2
    const val STAGE_TRAIN_NUMBER: Int = 3
    const val STAGE_VALIDATE_NUMBER: Int = 4
    const val TOTAL_TRAINING_STAGES: Int = 4
}
