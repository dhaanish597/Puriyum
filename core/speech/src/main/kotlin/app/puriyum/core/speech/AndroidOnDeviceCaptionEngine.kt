package app.puriyum.core.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android on-device [CaptionEngine] backed by `SpeechRecognizer.createOnDeviceSpeechRecognizer`
 * (API 31+, with API 33+ support check and system-managed model download; source of truth section 16).
 *
 * Never logs recognized text.
 */
@Singleton
public class AndroidOnDeviceCaptionEngine
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : CaptionEngine {
        private class CaptionSession(
            val id: Any = Any(),
            @Volatile var active: Boolean = true,
            @Volatile var locale: Locale,
            @Volatile var onFallback: Boolean,
            val policy: CaptionBackoffPolicy = CaptionBackoffPolicy(),
        )

        private val mainHandler = Handler(Looper.getMainLooper())
        private val availabilityState =
            MutableStateFlow(
                if (isOnDeviceSupported()) CaptionAvailability.CHECKING else CaptionAvailability.UNAVAILABLE,
            )
        private val activeSession = AtomicReference<CaptionSession?>(null)

        @Volatile private var recognizer: SpeechRecognizer? = null

        @Volatile private var recognizerSessionId: Any? = null

        @Volatile private var downloadRecognizer: SpeechRecognizer? = null

        override val availability: StateFlow<CaptionAvailability> = availabilityState.asStateFlow()

        override fun start(language: Locale): Flow<CaptionUpdate> =
            callbackFlow {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !isOnDeviceSupported()) {
                    availabilityState.value = CaptionAvailability.UNAVAILABLE
                    trySend(CaptionUpdate.Error(CaptionError.Unavailable))
                    close()
                    return@callbackFlow
                }

                val session = beginSession(language)
                var restartJob: Job? = null
                val scheduleRestart: (Long) -> Unit = { delayMs ->
                    runOnMain {
                        if (isCurrentSession(session)) {
                            restartJob?.cancel()
                            restartJob = launchRestart(this@callbackFlow, session, delayMs)
                        }
                    }
                }

                startSession(session, this@callbackFlow, scheduleRestart)

                awaitClose {
                    endSession(session) {
                        restartJob?.cancel()
                        restartJob = null
                    }
                }
            }

        private fun launchRestart(
            scope: ProducerScope<CaptionUpdate>,
            session: CaptionSession,
            delayMs: Long,
        ): Job =
            scope.launch(Dispatchers.Main.immediate) {
                delay(delayMs)
                if (isCurrentSession(session)) {
                    startListeningOnMain(session)
                }
            }

        @RequiresApi(Build.VERSION_CODES.S)
        private suspend fun startSession(
            session: CaptionSession,
            scope: ProducerScope<CaptionUpdate>,
            scheduleRestart: (Long) -> Unit,
        ) {
            checkSupportIfApi33(session.locale)
            withContext(Dispatchers.Main.immediate) {
                if (isCurrentSession(session)) {
                    attachRecognizerOnMain(session, scope, scheduleRestart)
                    startListeningOnMain(session)
                } else {
                    scope.close()
                }
            }
        }

        private fun endSession(
            session: CaptionSession,
            cancelRestart: () -> Unit,
        ) {
            session.active = false
            activeSession.compareAndSet(session, null)
            runOnMain {
                cancelRestart()
                releaseRecognizerOnMain(expectedSessionId = session.id)
            }
        }

        override fun stop() {
            val stopped = activeSession.getAndSet(null)
            stopped?.active = false
            runOnMain {
                releaseRecognizerOnMain(expectedSessionId = stopped?.id)
                releaseDownloadRecognizerOnMain()
            }
        }

        override suspend fun triggerModelDownload(): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
            if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) return false
            return withContext(Dispatchers.Main.immediate) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    dispatchModelDownloadApi34()
                } else {
                    dispatchModelDownloadApi33()
                }
            }
        }

        private fun beginSession(language: Locale): CaptionSession {
            val isFallback = isFallbackLocale(language)
            val session = CaptionSession(locale = language, onFallback = isFallback)
            val previous = activeSession.getAndSet(session)
            previous?.active = false
            return session
        }

        private fun isCurrentSession(session: CaptionSession): Boolean =
            session.active && activeSession.get() === session

        private fun isOnDeviceSupported(): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

        private suspend fun checkSupportIfApi33(language: Locale) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                availabilityState.value = CaptionAvailability.READY
                return
            }
            withContext(Dispatchers.Main.immediate) {
                runCheckSupportApi33(language)
            }
        }

        @RequiresApi(Build.VERSION_CODES.TIRAMISU)
        private fun runCheckSupportApi33(language: Locale) {
            val instance = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            instance.checkRecognitionSupport(
                buildCaptionIntent(language),
                context.mainExecutor,
                object : RecognitionSupportCallback {
                    override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                        availabilityState.value =
                            CaptionAvailabilityResolver.resolve(
                                sdkInt = Build.VERSION.SDK_INT,
                                isOnDeviceAvailable = true,
                                installedLanguages = recognitionSupport.installedOnDeviceLanguages,
                                supportedLanguages = recognitionSupport.supportedOnDeviceLanguages,
                                targetLanguageTag = language.toLanguageTag(),
                            )
                        instance.destroy()
                    }

                    override fun onError(error: Int) {
                        availabilityState.value = CaptionAvailability.UNAVAILABLE
                        instance.destroy()
                    }
                },
            )
        }

        @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        private fun dispatchModelDownloadApi34(): Boolean {
            releaseDownloadRecognizerOnMain()
            val instance = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            downloadRecognizer = instance
            return try {
                instance.triggerModelDownload(
                    buildCaptionIntent(Locale.forLanguageTag(LOCALE_TA_IN)),
                    context.mainExecutor,
                    terminalDownloadListener { releaseIfSameDownloadRecognizer(instance) },
                )
                true
            } catch (_: IllegalStateException) {
                releaseIfSameDownloadRecognizer(instance)
                false
            }
        }

        @RequiresApi(Build.VERSION_CODES.TIRAMISU)
        private fun dispatchModelDownloadApi33(): Boolean {
            // API 33 has no ModelDownloadListener; keep the recognizer alive until teardown or next request.
            releaseDownloadRecognizerOnMain()
            val instance = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            downloadRecognizer = instance
            return try {
                instance.triggerModelDownload(buildCaptionIntent(Locale.forLanguageTag(LOCALE_TA_IN)))
                true
            } catch (_: IllegalStateException) {
                releaseIfSameDownloadRecognizer(instance)
                false
            }
        }

        private fun releaseIfSameDownloadRecognizer(instance: SpeechRecognizer) {
            runOnMain {
                if (downloadRecognizer === instance) {
                    downloadRecognizer = null
                    instance.destroy()
                }
            }
        }

        private fun releaseDownloadRecognizerOnMain() {
            val existing = downloadRecognizer ?: return
            downloadRecognizer = null
            existing.destroy()
        }

        @RequiresApi(Build.VERSION_CODES.S)
        private fun attachRecognizerOnMain(
            session: CaptionSession,
            scope: ProducerScope<CaptionUpdate>,
            scheduleRestart: (Long) -> Unit,
        ) {
            if (!isCurrentSession(session)) return
            if (recognizer != null && recognizerSessionId !== session.id) {
                releaseRecognizerOnMain()
            }
            val instance =
                recognizer ?: SpeechRecognizer.createOnDeviceSpeechRecognizer(context).also {
                    recognizer = it
                }
            recognizerSessionId = session.id
            instance.setRecognitionListener(createListener(session, scope, scheduleRestart))
        }

        private fun startListeningOnMain(session: CaptionSession) {
            if (!isCurrentSession(session) || recognizerSessionId !== session.id) return
            recognizer?.startListening(buildCaptionIntent(session.locale))
        }

        private fun releaseRecognizerOnMain(expectedSessionId: Any? = null) {
            if (expectedSessionId != null && recognizerSessionId !== expectedSessionId) return
            val current = recognizer
            recognizer = null
            recognizerSessionId = null
            current?.cancel()
            current?.destroy()
        }

        private fun runOnMain(block: () -> Unit) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                block()
            } else {
                mainHandler.post(block)
            }
        }

        private fun createListener(
            session: CaptionSession,
            scope: ProducerScope<CaptionUpdate>,
            scheduleRestart: (Long) -> Unit,
        ): RecognitionListener =
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (isCurrentSession(session)) scope.trySend(CaptionUpdate.Listening)
                }

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) = Unit

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    // Wait for onResults or onError before restarting: restarting on end-of-speech
                    // can drop the pending final transcript or trigger ERROR_RECOGNIZER_BUSY.
                }

                override fun onError(error: Int) {
                    if (!isCurrentSession(session)) return
                    val decision = session.policy.onError(error, session.locale, session.onFallback)
                    handleDecision(session, scope, scheduleRestart, decision)
                }

                override fun onResults(results: Bundle?) {
                    if (!isCurrentSession(session)) return
                    val text = firstRecognitionMatch(results)
                    if (text != null) {
                        scope.trySend(CaptionUpdate.Final(text))
                    }
                    handleDecision(session, scope, scheduleRestart, session.policy.onResultCompleted())
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (!isCurrentSession(session)) return
                    val text = firstRecognitionMatch(partialResults)
                    if (text != null) {
                        scope.trySend(CaptionUpdate.Partial(text))
                    }
                }

                override fun onEvent(
                    eventType: Int,
                    params: Bundle?,
                ) = Unit
            }

        private fun handleDecision(
            session: CaptionSession,
            scope: ProducerScope<CaptionUpdate>,
            scheduleRestart: (Long) -> Unit,
            decision: CaptionRestartDecision,
        ) {
            if (!isCurrentSession(session)) return
            when (decision) {
                is CaptionRestartDecision.Restart -> {
                    scheduleRestart(decision.delayMs)
                }

                is CaptionRestartDecision.SwitchToFallback -> {
                    session.locale = decision.fallbackLocale
                    session.onFallback = true
                    scheduleRestart(decision.delayMs)
                }

                is CaptionRestartDecision.Stop -> {
                    session.active = false
                    activeSession.compareAndSet(session, null)
                    scope.trySend(CaptionUpdate.Error(decision.error))
                    scope.close()
                }
            }
        }
    }

private fun isFallbackLocale(language: Locale): Boolean =
    language.language.equals(CaptionBackoffPolicy.FALLBACK_LOCALE.language, ignoreCase = true)

private fun buildCaptionIntent(language: Locale): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.toLanguageTag())
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
    }

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun terminalDownloadListener(onTerminal: () -> Unit): ModelDownloadListener =
    object : ModelDownloadListener {
        override fun onProgress(completedPercent: Int) = Unit

        override fun onSuccess() = onTerminal()

        override fun onScheduled() = onTerminal()

        override fun onError(error: Int) = onTerminal()
    }

private fun firstRecognitionMatch(bundle: Bundle?): String? =
    bundle
        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        ?.firstOrNull()
        ?.takeIf { it.isNotBlank() }
