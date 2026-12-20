package app.puriyum.core.speech

import app.puriyum.core.model.UiLanguage
import app.puriyum.core.model.VoiceOutput

/**
 * Speech output preferences read before speaking a phrase (source of truth section 15).
 *
 * @property voiceOutput Preferred output voice ([VoiceOutput.TAMIL_TTS] or [VoiceOutput.FAMILY_VOICE]).
 * @property speechRate Base TTS rate multiplier, clamped between [MIN_SPEECH_RATE] and [MAX_SPEECH_RATE].
 * @property uiLanguage Current UI language preference.
 */
public data class SpeechSettings(
    val voiceOutput: VoiceOutput = VoiceOutput.TAMIL_TTS,
    val speechRate: Float = DEFAULT_SPEECH_RATE,
    val uiLanguage: UiLanguage = UiLanguage.TA,
) {
    public companion object {
        /** Lowest allowed base speech rate multiplier. */
        public const val MIN_SPEECH_RATE: Float = 0.7f

        /** Highest allowed base speech rate multiplier. */
        public const val MAX_SPEECH_RATE: Float = 1.2f

        /** Default speech rate multiplier, slightly slower for clarity. */
        public const val DEFAULT_SPEECH_RATE: Float = 0.95f

        /** Additional multiplier applied to safety-critical phrases (source of truth section 15). */
        public const val CRITICAL_RATE_MULTIPLIER: Float = 0.9f
    }
}

/**
 * Computes the effective TTS rate for a phrase.
 *
 * Clamps [baseRate] into `[MIN_SPEECH_RATE, MAX_SPEECH_RATE]` and slows safety-critical phrases
 * by [SpeechSettings.CRITICAL_RATE_MULTIPLIER] so listeners can follow them clearly.
 */
public fun effectiveSpeechRate(
    baseRate: Float,
    critical: Boolean,
): Float {
    val clamped = baseRate.coerceIn(SpeechSettings.MIN_SPEECH_RATE, SpeechSettings.MAX_SPEECH_RATE)
    return if (critical) clamped * SpeechSettings.CRITICAL_RATE_MULTIPLIER else clamped
}

/**
 * Supplies current [SpeechSettings] to `:core:speech` without coupling it to `:core:data`.
 */
public fun interface SpeechSettingsProvider {
    /** Returns the active speech output settings. */
    public suspend fun current(): SpeechSettings
}
