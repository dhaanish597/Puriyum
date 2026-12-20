package app.puriyum.core.speech

import android.os.Build
import android.speech.SpeechRecognizer
import java.util.Locale

/** Decision produced by [CaptionBackoffPolicy] after an utterance ends or errors. */
public sealed interface CaptionRestartDecision {
    /** Wait [delayMs] milliseconds and restart listening in the current language. */
    public data class Restart(
        public val delayMs: Long,
    ) : CaptionRestartDecision

    /** Switch to [fallbackLocale] and restart listening after [delayMs] milliseconds. */
    public data class SwitchToFallback(
        public val fallbackLocale: Locale,
        public val delayMs: Long,
    ) : CaptionRestartDecision

    /** Stop listening and report [error] to the UI. */
    public data class Stop(
        public val error: CaptionError,
    ) : CaptionRestartDecision
}

/**
 * Pure policy controlling caption restart timing, bounded exponential backoff for hard errors,
 * and `ta-IN` to `en-IN` fallback (source of truth section 16).
 */
public class CaptionBackoffPolicy(
    public val backoffMs: Long = DEFAULT_RESTART_BACKOFF_MS,
    public val maxHardErrorRetries: Int = DEFAULT_MAX_HARD_ERROR_RETRIES,
    public val maxHardErrorBackoffMs: Long = DEFAULT_MAX_HARD_ERROR_BACKOFF_MS,
) {
    private var consecutiveHardErrors: Int = 0

    /**
     * Decides the next action after [errorCode] occurred while listening in [currentLocale].
     */
    public fun onError(
        errorCode: Int,
        currentLocale: Locale,
        alreadyOnFallback: Boolean,
    ): CaptionRestartDecision =
        when (errorCode) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            -> {
                consecutiveHardErrors = 0
                CaptionRestartDecision.Restart(backoffMs)
            }

            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_AUDIO,
            SpeechRecognizer.ERROR_CLIENT,
            -> {
                hardErrorDecision(errorCode)
            }

            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
            -> {
                consecutiveHardErrors = 0
                languageFallbackDecision(errorCode, currentLocale, alreadyOnFallback)
            }

            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                consecutiveHardErrors = 0
                CaptionRestartDecision.Stop(CaptionError.InsufficientPermissions)
            }

            else -> {
                consecutiveHardErrors = 0
                CaptionRestartDecision.Stop(CaptionError.RecognizerError(errorCode))
            }
        }

    /** Returns the restart decision after a completed utterance (`onResults`). */
    public fun onResultCompleted(): CaptionRestartDecision {
        consecutiveHardErrors = 0
        return CaptionRestartDecision.Restart(backoffMs)
    }

    private fun hardErrorDecision(errorCode: Int): CaptionRestartDecision {
        consecutiveHardErrors += 1
        if (consecutiveHardErrors > maxHardErrorRetries) {
            val error =
                if (errorCode == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                    CaptionError.Busy
                } else {
                    CaptionError.RecognizerError(errorCode)
                }
            return CaptionRestartDecision.Stop(error)
        }
        val shift = (consecutiveHardErrors - 1).coerceAtMost(MAX_BACKOFF_SHIFT)
        val delayMs = (backoffMs * (1L shl shift)).coerceAtMost(maxHardErrorBackoffMs)
        return CaptionRestartDecision.Restart(delayMs)
    }

    private fun languageFallbackDecision(
        errorCode: Int,
        currentLocale: Locale,
        alreadyOnFallback: Boolean,
    ): CaptionRestartDecision =
        if (!alreadyOnFallback && !currentLocale.language.equals(FALLBACK_LOCALE.language, ignoreCase = true)) {
            CaptionRestartDecision.SwitchToFallback(fallbackLocale = FALLBACK_LOCALE, delayMs = backoffMs)
        } else {
            val error =
                if (errorCode == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) {
                    CaptionError.ModelMissing
                } else {
                    CaptionError.Unavailable
                }
            CaptionRestartDecision.Stop(error)
        }

    public companion object {
        /** Backoff delay between caption listen sessions in milliseconds (source of truth section 16). */
        public const val DEFAULT_RESTART_BACKOFF_MS: Long = 300L

        /** Maximum consecutive retries for busy, audio, or client errors before stopping. */
        public const val DEFAULT_MAX_HARD_ERROR_RETRIES: Int = 4

        /** Upper bound on exponential backoff for hard errors in milliseconds. */
        public const val DEFAULT_MAX_HARD_ERROR_BACKOFF_MS: Long = 4_800L

        private const val MAX_BACKOFF_SHIFT: Int = 10

        /** Fallback locale when Tamil on-device captions are unavailable. */
        public val FALLBACK_LOCALE: Locale = Locale.forLanguageTag(LOCALE_EN_IN)
    }
}

/**
 * Pure helper mapping device API level and on-device language lists into [CaptionAvailability].
 */
public object CaptionAvailabilityResolver {
    /**
     * Resolves [CaptionAvailability] from platform capability flags.
     *
     * @param sdkInt Device `Build.VERSION.SDK_INT`.
     * @param isOnDeviceAvailable Result of `SpeechRecognizer.isOnDeviceRecognitionAvailable`.
     * @param installedLanguages Tags from `RecognitionSupport.installedOnDeviceLanguages` (API 33+).
     * @param supportedLanguages Tags from `RecognitionSupport.supportedOnDeviceLanguages` (API 33+).
     * @param targetLanguageTag Preferred BCP 47 tag, normally `ta-IN`.
     */
    public fun resolve(
        sdkInt: Int,
        isOnDeviceAvailable: Boolean,
        installedLanguages: List<String> = emptyList(),
        supportedLanguages: List<String> = emptyList(),
        targetLanguageTag: String = LOCALE_TA_IN,
    ): CaptionAvailability =
        when {
            sdkInt < Build.VERSION_CODES.S || !isOnDeviceAvailable -> CaptionAvailability.UNAVAILABLE
            sdkInt < Build.VERSION_CODES.TIRAMISU -> CaptionAvailability.READY
            hasLanguage(installedLanguages, targetLanguageTag) -> CaptionAvailability.READY
            hasLanguage(supportedLanguages, targetLanguageTag) -> CaptionAvailability.MODEL_MISSING
            hasLanguage(installedLanguages, LOCALE_EN_IN) -> CaptionAvailability.READY
            else -> CaptionAvailability.UNAVAILABLE
        }

    /** Returns true if [languages] contains an entry matching [targetTag] or its primary language subtag. */
    public fun hasLanguage(
        languages: List<String>,
        targetTag: String,
    ): Boolean {
        val normalizedTarget = targetTag.replace('_', '-').lowercase(Locale.ROOT)
        val primarySubtag = normalizedTarget.substringBefore('-')
        return languages.any { entry ->
            val normalized = entry.replace('_', '-').lowercase(Locale.ROOT)
            normalized == normalizedTarget || normalized.substringBefore('-') == primarySubtag
        }
    }
}
