package app.puriyum.core.speech

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Resolves [TtsStatus] from Android `TextToSpeech.isLanguageAvailable` results for Tamil and English.
 */
internal fun resolveTtsStatus(
    tamilAvailability: Int,
    englishAvailability: Int,
): TtsStatus =
    when {
        tamilAvailability >= TextToSpeech.LANG_AVAILABLE -> TtsStatus.READY
        englishAvailability >= TextToSpeech.LANG_AVAILABLE -> TtsStatus.TAMIL_MISSING
        else -> TtsStatus.UNAVAILABLE
    }

/**
 * Android [TtsEngine] wrapping [TextToSpeech] with accessibility audio attributes and Tamil-first
 * locale selection (source of truth section 15).
 *
 * Initialized lazily on [warmUp], [awaitStatus], or first [speak]. Utterance text is never logged.
 */
internal class AndroidTtsEngine(
    private val context: Context,
) : TtsEngine {
    private val statusState = MutableStateFlow(TtsStatus.INITIALIZING)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<TtsOutcome>>()
    private val initLock = Any()
    private val speakLock = Any()
    private val speakGeneration = AtomicLong(0L)

    @Volatile private var engine: TextToSpeech? = null

    @Volatile private var initDeferred: CompletableDeferred<TtsStatus>? = null

    override val status: StateFlow<TtsStatus> = statusState.asStateFlow()

    override fun warmUp() {
        ensureInitialized()
    }

    override suspend fun awaitStatus(): TtsStatus = ensureInitialized().await()

    override suspend fun speak(
        text: String,
        localeTag: String,
        speechRate: Float,
    ): TtsOutcome {
        val callGeneration = speakGeneration.get()
        val currentStatus = ensureInitialized().await()
        if (speakGeneration.get() != callGeneration) {
            return TtsOutcome.Cancelled
        }
        val tts = engine
        if (currentStatus == TtsStatus.UNAVAILABLE || tts == null) {
            return TtsOutcome.Error(SpeechError.EngineUnavailable)
        }
        return enqueueUtterance(tts, text, localeTag, speechRate, callGeneration)
    }

    override fun stop() {
        synchronized(speakLock) {
            speakGeneration.incrementAndGet()
            engine?.stop()
            completeAllPending(TtsOutcome.Cancelled)
        }
    }

    private fun ensureInitialized(): CompletableDeferred<TtsStatus> =
        synchronized(initLock) {
            val existing = initDeferred
            if (existing != null) return existing
            val deferred = CompletableDeferred<TtsStatus>()
            initDeferred = deferred
            try {
                engine = TextToSpeech(context) { code -> handleInit(code, deferred) }
            } catch (_: RuntimeException) {
                resetFailedInitLocked(deferred, tts = null)
                statusState.value = TtsStatus.UNAVAILABLE
                deferred.complete(TtsStatus.UNAVAILABLE)
            }
            deferred
        }

    private fun handleInit(
        initCode: Int,
        deferred: CompletableDeferred<TtsStatus>,
    ) {
        val tts = synchronized(initLock) { engine }
        if (initCode != TextToSpeech.SUCCESS || tts == null) {
            synchronized(initLock) { resetFailedInitLocked(deferred, tts) }
            statusState.value = TtsStatus.UNAVAILABLE
            deferred.complete(TtsStatus.UNAVAILABLE)
            return
        }
        configureEngine(tts)
        val resolved =
            resolveTtsStatus(
                tamilAvailability = tts.isLanguageAvailable(TA_IN_LOCALE),
                englishAvailability = tts.isLanguageAvailable(EN_IN_LOCALE),
            )
        if (resolved == TtsStatus.UNAVAILABLE) {
            synchronized(initLock) { resetFailedInitLocked(deferred, tts) }
        } else {
            applyDefaultLocale(tts, resolved)
        }
        statusState.value = resolved
        deferred.complete(resolved)
    }

    private fun resetFailedInitLocked(
        deferred: CompletableDeferred<TtsStatus>,
        tts: TextToSpeech?,
    ) {
        runCatching { tts?.shutdown() }
        if (initDeferred === deferred) {
            initDeferred = null
            engine = null
        }
    }

    private fun configureEngine(tts: TextToSpeech) {
        val attributes =
            AudioAttributes
                .Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        tts.setAudioAttributes(attributes)
        tts.setOnUtteranceProgressListener(progressListener)
    }

    private fun applyDefaultLocale(
        tts: TextToSpeech,
        resolved: TtsStatus,
    ) {
        when (resolved) {
            TtsStatus.READY -> tts.setLanguage(TA_IN_LOCALE)
            TtsStatus.TAMIL_MISSING -> tts.setLanguage(EN_IN_LOCALE)
            TtsStatus.INITIALIZING, TtsStatus.UNAVAILABLE -> Unit
        }
    }

    private suspend fun enqueueUtterance(
        tts: TextToSpeech,
        text: String,
        localeTag: String,
        speechRate: Float,
        callGeneration: Long,
    ): TtsOutcome {
        val utteranceId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<TtsOutcome>()
        val queued = queueOnEngine(tts, text, localeTag, speechRate, utteranceId, deferred, callGeneration)
        if (queued != null) return queued
        return try {
            deferred.await()
        } finally {
            pending.remove(utteranceId)
        }
    }

    private fun queueOnEngine(
        tts: TextToSpeech,
        text: String,
        localeTag: String,
        speechRate: Float,
        utteranceId: String,
        deferred: CompletableDeferred<TtsOutcome>,
        callGeneration: Long,
    ): TtsOutcome? =
        synchronized(speakLock) {
            if (speakGeneration.get() != callGeneration) {
                return TtsOutcome.Cancelled
            }
            completeAllPending(TtsOutcome.Cancelled)
            val langResult = tts.setLanguage(Locale.forLanguageTag(localeTag))
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                return TtsOutcome.Error(SpeechError.SynthesisFailed)
            }
            pending[utteranceId] = deferred
            tts.setSpeechRate(speechRate)
            val result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            if (result != TextToSpeech.SUCCESS) {
                pending.remove(utteranceId)
                TtsOutcome.Error(SpeechError.SynthesisFailed)
            } else {
                null
            }
        }

    private fun completeAllPending(outcome: TtsOutcome) {
        pending.keys.forEach { key ->
            pending.remove(key)?.complete(outcome)
        }
    }

    private val progressListener =
        object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                // Start is already emitted by DefaultSpeechOutput before queueing.
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId != null) {
                    pending.remove(utteranceId)?.complete(TtsOutcome.Done)
                }
            }

            override fun onStop(
                utteranceId: String?,
                interrupted: Boolean,
            ) {
                if (utteranceId != null) {
                    pending.remove(utteranceId)?.complete(TtsOutcome.Cancelled)
                }
            }

            @Deprecated("Deprecated in Java", ReplaceWith("onError(utteranceId, ERROR_UNKNOWN)"))
            override fun onError(utteranceId: String?) {
                if (utteranceId != null) {
                    pending.remove(utteranceId)?.complete(TtsOutcome.Error(SpeechError.SynthesisFailed))
                }
            }

            override fun onError(
                utteranceId: String?,
                errorCode: Int,
            ) {
                if (utteranceId != null) {
                    pending.remove(utteranceId)?.complete(TtsOutcome.Error(SpeechError.SynthesisFailed))
                }
            }
        }

    private companion object {
        val TA_IN_LOCALE: Locale = Locale.forLanguageTag(LOCALE_TA_IN)
        val EN_IN_LOCALE: Locale = Locale.forLanguageTag(LOCALE_EN_IN)
    }
}
