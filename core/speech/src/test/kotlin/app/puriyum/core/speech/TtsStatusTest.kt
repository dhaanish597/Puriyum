package app.puriyum.core.speech

import android.speech.tts.TextToSpeech
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TtsStatusTest {
    @Test
    fun resolveTtsStatusCoversReadyMissingAndUnavailable() {
        assertThat(
            resolveTtsStatus(
                tamilAvailability = TextToSpeech.LANG_AVAILABLE,
                englishAvailability = TextToSpeech.LANG_MISSING_DATA,
            ),
        ).isEqualTo(TtsStatus.READY)

        assertThat(
            resolveTtsStatus(
                tamilAvailability = TextToSpeech.LANG_MISSING_DATA,
                englishAvailability = TextToSpeech.LANG_COUNTRY_AVAILABLE,
            ),
        ).isEqualTo(TtsStatus.TAMIL_MISSING)

        assertThat(
            resolveTtsStatus(
                tamilAvailability = TextToSpeech.LANG_NOT_SUPPORTED,
                englishAvailability = TextToSpeech.LANG_MISSING_DATA,
            ),
        ).isEqualTo(TtsStatus.UNAVAILABLE)
    }
}
