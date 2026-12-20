package app.puriyum.core.speech

import app.puriyum.core.audio.AudioPlayer
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.VoiceOutput
import app.puriyum.core.recognition.SpeakAuthorization
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.concurrent.atomic.AtomicLong

/** BCP 47 tag for Tamil (India). */
public const val LOCALE_TA_IN: String = "ta-IN"

/** BCP 47 tag for English (India). */
public const val LOCALE_EN_IN: String = "en-IN"

/**
 * Selected text and BCP 47 locale tag for text-to-speech playback.
 *
 * Always populated from `Phrase.spokenTa` or `Phrase.spokenEn`, never from `Phrase.familyWordLabel`.
 */
public data class TtsUtterance(
    val text: String,
    val localeTag: String,
)

/**
 * Picks the text and locale to send to TTS for [phrase] given the current [ttsStatus].
 *
 * Falls back to English when Tamil voice data is missing or when [Phrase.spokenTa] is blank.
 * Uses only `spokenTa` and `spokenEn` so family-only words always speak their meaning text.
 */
public fun selectTtsUtterance(
    phrase: Phrase,
    ttsStatus: TtsStatus,
): TtsUtterance =
    if (ttsStatus == TtsStatus.TAMIL_MISSING || phrase.spokenTa.isBlank()) {
        TtsUtterance(text = phrase.spokenEn, localeTag = LOCALE_EN_IN)
    } else {
        TtsUtterance(text = phrase.spokenTa, localeTag = LOCALE_TA_IN)
    }

/**
 * Internal implementation of [SpeechOutput] coordinating family voice playback, TTS fallback,
 * audio focus tokens, utterance generation tracking, critical-phrase rate scaling, and history
 * recording (INV-01, source of truth section 15).
 *
 * Phrase text is never logged.
 */
internal class DefaultSpeechOutput(
    private val ttsEngine: TtsEngine,
    private val audioPlayer: AudioPlayer,
    private val familyVoiceResolver: FamilyVoiceResolver,
    private val settingsProvider: SpeechSettingsProvider,
    private val historyRecorder: SpeechHistoryRecorder,
    private val audioFocusController: AudioFocusController,
) : SpeechOutput {
    private val controlLock = Any()
    private val utteranceGeneration = AtomicLong(0L)

    override val ttsStatus: StateFlow<TtsStatus> = ttsEngine.status

    override fun warmUp() {
        ttsEngine.warmUp()
    }

    override fun stop() {
        synchronized(controlLock) {
            utteranceGeneration.incrementAndGet()
            stopActiveOutput()
            audioFocusController.releaseActive()
        }
    }

    override fun speak(authorization: SpeakAuthorization): Flow<SpeechEvent> =
        flow {
            val generation = startNewUtterance()
            val settings = settingsProvider.current()
            val phrase = authorization.phrase
            val familyPcm = resolveFamilyVoice(settings, phrase)
            if (!isCurrentUtterance(generation)) return@flow

            val focusToken = acquireFocusIfCurrent(generation)
            if (focusToken == null) {
                if (isCurrentUtterance(generation)) {
                    emit(SpeechEvent.Error(SpeechError.FocusDenied))
                }
                return@flow
            }

            try {
                emit(SpeechEvent.Started)
                val usedFamilyVoice = familyPcm != null
                val event =
                    if (familyPcm != null) {
                        playFamilyVoice(familyPcm, generation)
                    } else {
                        speakWithTts(phrase, settings, generation)
                    }
                if (event != null && isCurrentUtterance(generation)) {
                    if (event is SpeechEvent.Done) {
                        historyRecorder.recordSpoken(authorization, usedFamilyVoice = usedFamilyVoice)
                    }
                    emit(event)
                }
            } catch (cancelled: CancellationException) {
                stopIfCurrent(generation)
                throw cancelled
            } finally {
                audioFocusController.release(focusToken)
            }
        }

    private fun startNewUtterance(): Long =
        synchronized(controlLock) {
            val next = utteranceGeneration.incrementAndGet()
            stopActiveOutput()
            audioFocusController.releaseActive()
            next
        }

    private fun acquireFocusIfCurrent(generation: Long): FocusToken? =
        synchronized(controlLock) {
            if (!isCurrentUtterance(generation)) return null
            audioFocusController.acquire()
        }

    private fun stopIfCurrent(generation: Long) {
        if (!isCurrentUtterance(generation)) return
        synchronized(controlLock) {
            if (isCurrentUtterance(generation)) {
                stopActiveOutput()
            }
        }
    }

    private fun isCurrentUtterance(generation: Long): Boolean = utteranceGeneration.get() == generation

    private suspend fun resolveFamilyVoice(
        settings: SpeechSettings,
        phrase: Phrase,
    ): ShortArray? {
        if (settings.voiceOutput != VoiceOutput.FAMILY_VOICE || !phrase.hasFamilyVoice) {
            return null
        }
        val pcm =
            try {
                familyVoiceResolver.loadPcm(phrase.id)
            } catch (_: IOException) {
                null
            } catch (_: GeneralSecurityException) {
                null
            }
        return pcm?.takeIf { it.isNotEmpty() }
    }

    private suspend fun playFamilyVoice(
        pcm: ShortArray,
        generation: Long,
    ): SpeechEvent? =
        try {
            audioPlayer.play(pcm)
            if (isCurrentUtterance(generation)) SpeechEvent.Done else null
        } catch (_: IllegalStateException) {
            if (isCurrentUtterance(generation)) {
                SpeechEvent.Error(SpeechError.PlaybackFailed)
            } else {
                null
            }
        }

    private suspend fun speakWithTts(
        phrase: Phrase,
        settings: SpeechSettings,
        generation: Long,
    ): SpeechEvent? {
        val resolvedStatus = ttsEngine.awaitStatus()
        if (!isCurrentUtterance(generation)) return null
        if (resolvedStatus == TtsStatus.UNAVAILABLE) {
            return SpeechEvent.Error(SpeechError.EngineUnavailable)
        }
        val utterance = selectTtsUtterance(phrase = phrase, ttsStatus = resolvedStatus)
        val rate = effectiveSpeechRate(baseRate = settings.speechRate, critical = phrase.critical)
        return when (val outcome = ttsEngine.speak(utterance.text, utterance.localeTag, rate)) {
            is TtsOutcome.Done -> {
                if (isCurrentUtterance(generation)) SpeechEvent.Done else null
            }

            is TtsOutcome.Cancelled -> {
                null
            }

            is TtsOutcome.Error -> {
                if (isCurrentUtterance(generation)) SpeechEvent.Error(outcome.reason) else null
            }
        }
    }

    private fun stopActiveOutput() {
        audioPlayer.stop()
        ttsEngine.stop()
    }
}
