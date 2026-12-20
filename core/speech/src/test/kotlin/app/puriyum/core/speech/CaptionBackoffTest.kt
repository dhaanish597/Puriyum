package app.puriyum.core.speech

import android.os.Build
import android.speech.SpeechRecognizer
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.util.Locale

class CaptionBackoffTest {
    private val policy = CaptionBackoffPolicy()
    private val tamilLocale = Locale.forLanguageTag(LOCALE_TA_IN)
    private val englishLocale = Locale.forLanguageTag(LOCALE_EN_IN)

    @Test
    fun resultCompletedRestartsAfter300Ms() {
        assertThat(policy.onResultCompleted()).isEqualTo(CaptionRestartDecision.Restart(300L))
    }

    @Test
    fun silenceErrorsAlwaysRestartAfter300Ms() {
        repeat(6) {
            assertThat(policy.onError(SpeechRecognizer.ERROR_NO_MATCH, tamilLocale, alreadyOnFallback = false))
                .isEqualTo(CaptionRestartDecision.Restart(300L))
            assertThat(policy.onError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT, tamilLocale, alreadyOnFallback = false))
                .isEqualTo(CaptionRestartDecision.Restart(300L))
        }
    }

    @Test
    fun busyErrorBacksOffExponentiallyThenStopsAsBusy() {
        val decisions =
            (1..5).map {
                policy.onError(SpeechRecognizer.ERROR_RECOGNIZER_BUSY, tamilLocale, alreadyOnFallback = false)
            }
        assertThat(decisions)
            .containsExactly(
                CaptionRestartDecision.Restart(300L),
                CaptionRestartDecision.Restart(600L),
                CaptionRestartDecision.Restart(1_200L),
                CaptionRestartDecision.Restart(2_400L),
                CaptionRestartDecision.Stop(CaptionError.Busy),
            ).inOrder()
    }

    @Test
    fun audioAndClientErrorsStopWithRecognizerCodeAfterRetryLimit() {
        val audioPolicy = CaptionBackoffPolicy(backoffMs = 300L, maxHardErrorRetries = 2, maxHardErrorBackoffMs = 400L)
        assertThat(audioPolicy.onError(SpeechRecognizer.ERROR_AUDIO, tamilLocale, alreadyOnFallback = false))
            .isEqualTo(CaptionRestartDecision.Restart(300L))
        assertThat(audioPolicy.onError(SpeechRecognizer.ERROR_CLIENT, tamilLocale, alreadyOnFallback = false))
            .isEqualTo(CaptionRestartDecision.Restart(400L))
        assertThat(audioPolicy.onError(SpeechRecognizer.ERROR_AUDIO, tamilLocale, alreadyOnFallback = false))
            .isEqualTo(CaptionRestartDecision.Stop(CaptionError.RecognizerError(SpeechRecognizer.ERROR_AUDIO)))
    }

    @Test
    fun successfulResultAndSilenceResetHardErrorRetryCounter() {
        val retryPolicy = CaptionBackoffPolicy(backoffMs = 300L, maxHardErrorRetries = 2)
        assertThat(retryPolicy.onError(SpeechRecognizer.ERROR_CLIENT, tamilLocale, alreadyOnFallback = false))
            .isEqualTo(CaptionRestartDecision.Restart(300L))
        assertThat(retryPolicy.onResultCompleted()).isEqualTo(CaptionRestartDecision.Restart(300L))

        assertThat(retryPolicy.onError(SpeechRecognizer.ERROR_CLIENT, tamilLocale, alreadyOnFallback = false))
            .isEqualTo(CaptionRestartDecision.Restart(300L))
        assertThat(retryPolicy.onError(SpeechRecognizer.ERROR_NO_MATCH, tamilLocale, alreadyOnFallback = false))
            .isEqualTo(CaptionRestartDecision.Restart(300L))

        assertThat(retryPolicy.onError(SpeechRecognizer.ERROR_CLIENT, tamilLocale, alreadyOnFallback = false))
            .isEqualTo(CaptionRestartDecision.Restart(300L))
    }

    @Test
    fun tamilLanguageErrorSwitchesToEnglishFallback() {
        val decision =
            policy.onError(
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                tamilLocale,
                alreadyOnFallback = false,
            )
        assertThat(decision).isEqualTo(CaptionRestartDecision.SwitchToFallback(englishLocale, 300L))
    }

    @Test
    fun languageErrorOnFallbackStopsWithAppropriateReason() {
        val missing =
            policy.onError(
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                englishLocale,
                alreadyOnFallback = true,
            )
        val unsupported =
            policy.onError(
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                englishLocale,
                alreadyOnFallback = true,
            )
        assertThat(missing).isEqualTo(CaptionRestartDecision.Stop(CaptionError.ModelMissing))
        assertThat(unsupported).isEqualTo(CaptionRestartDecision.Stop(CaptionError.Unavailable))
    }

    @Test
    fun permissionErrorStopsListening() {
        val decision =
            policy.onError(
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
                tamilLocale,
                alreadyOnFallback = false,
            )
        assertThat(decision).isEqualTo(CaptionRestartDecision.Stop(CaptionError.InsufficientPermissions))
    }

    @Test
    fun unknownErrorStopsWithRecognizerCode() {
        val decision = policy.onError(errorCode = 99, tamilLocale, alreadyOnFallback = false)
        assertThat(decision).isEqualTo(CaptionRestartDecision.Stop(CaptionError.RecognizerError(99)))
    }

    @Test
    fun availabilityResolverHandlesApiBelow33() {
        assertThat(
            CaptionAvailabilityResolver.resolve(sdkInt = Build.VERSION_CODES.R, isOnDeviceAvailable = true),
        ).isEqualTo(CaptionAvailability.UNAVAILABLE)
        assertThat(
            CaptionAvailabilityResolver.resolve(sdkInt = Build.VERSION_CODES.S, isOnDeviceAvailable = false),
        ).isEqualTo(CaptionAvailability.UNAVAILABLE)
        assertThat(
            CaptionAvailabilityResolver.resolve(sdkInt = Build.VERSION_CODES.S, isOnDeviceAvailable = true),
        ).isEqualTo(CaptionAvailability.READY)
    }

    @Test
    fun availabilityResolverHandlesApi33Languages() {
        assertThat(
            CaptionAvailabilityResolver.resolve(
                sdkInt = Build.VERSION_CODES.TIRAMISU,
                isOnDeviceAvailable = true,
                installedLanguages = listOf("ta_IN"),
            ),
        ).isEqualTo(CaptionAvailability.READY)
        assertThat(
            CaptionAvailabilityResolver.resolve(
                sdkInt = Build.VERSION_CODES.TIRAMISU,
                isOnDeviceAvailable = true,
                installedLanguages = listOf("hi-IN"),
                supportedLanguages = listOf("ta-IN"),
            ),
        ).isEqualTo(CaptionAvailability.MODEL_MISSING)
        assertThat(
            CaptionAvailabilityResolver.resolve(
                sdkInt = Build.VERSION_CODES.TIRAMISU,
                isOnDeviceAvailable = true,
                installedLanguages = listOf("en-IN"),
                supportedLanguages = emptyList(),
            ),
        ).isEqualTo(CaptionAvailability.READY)
        assertThat(
            CaptionAvailabilityResolver.resolve(
                sdkInt = Build.VERSION_CODES.TIRAMISU,
                isOnDeviceAvailable = true,
                installedLanguages = emptyList(),
                supportedLanguages = emptyList(),
            ),
        ).isEqualTo(CaptionAvailability.UNAVAILABLE)
    }
}
