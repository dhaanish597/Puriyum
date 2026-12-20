package app.puriyum.feature.speak.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.puriyum.core.audio.AudioCapture
import app.puriyum.core.audio.CaptureResult
import app.puriyum.core.audio.RecordingError
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.repo.ProfileRepository
import app.puriyum.core.data.settings.Settings
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.data.usecase.RecogniseOutcome
import app.puriyum.core.dsp.Wav
import app.puriyum.core.model.GateDecision
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.SelectionOrigin
import app.puriyum.core.model.Source
import app.puriyum.core.recognition.AuthorizationResult
import app.puriyum.core.recognition.SelectionAuthorizer
import app.puriyum.core.recognition.SpeakAuthorization
import app.puriyum.core.recognition.UserSelection
import app.puriyum.core.speech.SpeechEvent
import app.puriyum.core.speech.SpeechOutput
import app.puriyum.core.speech.TtsStatus
import app.puriyum.feature.speak.ConfirmedUtteranceLearner
import app.puriyum.feature.speak.PendingSafetyHolder
import app.puriyum.feature.speak.SpeakConstants
import app.puriyum.feature.speak.SpeakUtteranceRecognizer
import app.puriyum.feature.speak.UtteranceLookup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Non-blocking status or error messages shown on Speak home (source of truth 5.3). */
public enum class SpeakMessage {
    TOO_SHORT,
    NO_MODEL,
    PERMISSION_DENIED,
    DEVICE_UNAVAILABLE,
    INTERRUPTED,
}

/** State shown inside the HeardYou confirmation bottom sheet for a `CONFIDENT` gate decision. */
@Immutable
public data class HeardYouState(
    val utteranceId: String,
    val phrase: Phrase,
)

/** Immutable UI state for Speak home (screen 06). */
@Immutable
public data class SpeakUiState(
    val displayName: String? = null,
    val learnedCount: Int = 0,
    val saidOften: ImmutableList<Phrase> = persistentListOf(),
    val ttsMissing: Boolean = false,
    val isRecording: Boolean = false,
    val isChecking: Boolean = false,
    val currentLevel: Float = 0f,
    val liveLevels: ImmutableList<Float> = persistentListOf(),
    val message: SpeakMessage? = null,
    val heardYou: HeardYouState? = null,
    val dwellEnabled: Boolean = false,
    val dwellMs: Int = Settings.DEFAULT_DWELL_MS,
)

/** User intents from the Speak home screen and HeardYou sheet. */
public sealed interface SpeakUiEvent {
    /** Starts listening if idle, or stops if currently listening. */
    public data object ToggleListening : SpeakUiEvent

    /** Stops listening immediately (also invoked on lifecycle ON_STOP, INV-08). */
    public data object StopListening : SpeakUiEvent

    /** Records that microphone permission was denied so the explainer is shown. */
    public data object PermissionDenied : SpeakUiEvent

    /** Confirms the HeardYou phrase from a UI click handler (INV-01). */
    public data class ConfirmHeardYou(
        val origin: SelectionOrigin,
    ) : SpeakUiEvent

    /** Declines the HeardYou match and opens Did you mean?. */
    public data object RejectHeardYou : SpeakUiEvent

    /** Dismisses the HeardYou sheet without speaking and discards the pending utterance. */
    public data object DismissHeardYou : SpeakUiEvent

    /** Taps a shortcut phrase in the Said often row (INV-01, INV-02). */
    public data class SelectSaidOften(
        val phraseId: PhraseId,
        val origin: SelectionOrigin,
    ) : SpeakUiEvent

    /** Opens the full phrase board. */
    public data object OpenBoard : SpeakUiEvent
}

/** One-shot effects emitted by [SpeakViewModel]. */
public sealed interface SpeakUiEffect {
    /** Navigate to Did you mean? for [utteranceId]. */
    public data class NavigateToDidYouMean(
        val utteranceId: String,
    ) : SpeakUiEffect

    /** Navigate silently to Not sure for [utteranceId] (INV-03). */
    public data class NavigateToNotSure(
        val utteranceId: String,
    ) : SpeakUiEffect

    /** Navigate to Medicine check before speaking a critical phrase (INV-02). */
    public data class NavigateToMedicineCheck(
        val phraseId: PhraseId,
        val source: Source,
    ) : SpeakUiEffect

    /** Navigate to Conversation after speaking [phraseId]. */
    public data class NavigateToConversation(
        val phraseId: PhraseId,
    ) : SpeakUiEffect

    /** Navigate to the Quick phrase board. */
    public data object NavigateToBoard : SpeakUiEffect

    /** Play confirmation haptic feedback when speech begins. */
    public data object HapticConfirm : SpeakUiEffect
}

/**
 * ViewModel for Speak home (screen 06) and the HeardYou confirmation sheet.
 *
 * Enforces INV-01 (never speaks from recognition output), INV-02 (routes critical phrases through
 * [PendingSafetyHolder] and MedicineCheck), INV-03 (`REJECT` routes silently to NotSure), and
 * INV-08 (capture starts only from UI intent and stops on `ON_STOP`).
 */
@HiltViewModel
public class SpeakViewModel
    @Inject
    @Suppress("LongParameterList")
    constructor(
        private val profileRepository: ProfileRepository,
        private val phraseRepository: PhraseRepository,
        private val audioCapture: AudioCapture,
        private val recognizer: SpeakUtteranceRecognizer,
        private val learner: ConfirmedUtteranceLearner,
        private val speechOutput: SpeechOutput,
        private val authorizer: SelectionAuthorizer,
        private val pendingSafetyHolder: PendingSafetyHolder,
        private val utteranceLookup: UtteranceLookup,
        private val settingsRepository: SettingsRepository,
    ) : ViewModel() {
        private var captureJob: Job? = null
        private var speakJob: Job? = null
        private var activePhrases: Map<PhraseId, Phrase> = emptyMap()

        private val _uiState = MutableStateFlow(SpeakUiState(liveLevels = flatWaveform()))
        public val uiState: StateFlow<SpeakUiState> = _uiState.asStateFlow()

        private val _effects = Channel<SpeakUiEffect>(Channel.BUFFERED)
        public val effects: Flow<SpeakUiEffect> = _effects.receiveAsFlow()

        init {
            viewModelScope.launch { observeProfile() }
            viewModelScope.launch { observePhrases() }
            viewModelScope.launch { observeTtsStatus() }
            viewModelScope.launch { observeSettings() }
            viewModelScope.launch { observeLevels() }
        }

        /** Handles a UI event from Speak home or the HeardYou sheet. */
        public fun onEvent(event: SpeakUiEvent) {
            when (event) {
                SpeakUiEvent.ToggleListening -> toggleListening()
                SpeakUiEvent.StopListening -> stopListening()
                SpeakUiEvent.PermissionDenied -> showMessage(SpeakMessage.PERMISSION_DENIED)
                is SpeakUiEvent.ConfirmHeardYou -> confirmHeardYou(event.origin)
                SpeakUiEvent.RejectHeardYou -> rejectHeardYou()
                SpeakUiEvent.DismissHeardYou -> dismissHeardYou()
                is SpeakUiEvent.SelectSaidOften -> selectSaidOften(event.phraseId, event.origin)
                SpeakUiEvent.OpenBoard -> _effects.trySend(SpeakUiEffect.NavigateToBoard)
            }
        }

        override fun onCleared() {
            stopListening()
            super.onCleared()
        }

        private suspend fun observeProfile() {
            profileRepository.observe().collect { profile ->
                _uiState.update { it.copy(displayName = profile?.displayName?.takeIf(String::isNotBlank)) }
            }
        }

        private suspend fun observePhrases() {
            phraseRepository.observeActivePhrases().collect { phrases ->
                activePhrases = phrases.associateBy { it.id }
                val top = phrases.sortedByDescending { it.usageCount }.take(SpeakConstants.SAID_OFTEN_COUNT)
                _uiState.update {
                    it.copy(learnedCount = phrases.size, saidOften = top.toImmutableList())
                }
            }
        }

        private suspend fun observeTtsStatus() {
            speechOutput.ttsStatus.collect { status ->
                _uiState.update { it.copy(ttsMissing = status == TtsStatus.TAMIL_MISSING) }
            }
        }

        private suspend fun observeSettings() {
            settingsRepository.settings.collect { settings ->
                _uiState.update { it.copy(dwellEnabled = settings.dwellEnabled, dwellMs = settings.dwellMs) }
            }
        }

        private suspend fun observeLevels() {
            audioCapture.levels.collect { level ->
                if (!_uiState.value.isRecording) return@collect
                _uiState.update { state ->
                    val updated = (state.liveLevels + level).takeLast(SpeakConstants.WAVEFORM_BAR_COUNT)
                    state.copy(currentLevel = level, liveLevels = updated.toImmutableList())
                }
            }
        }

        private fun toggleListening() {
            if (_uiState.value.isRecording) {
                stopListening()
            } else {
                startListening()
            }
        }

        private fun startListening() {
            if (_uiState.value.isChecking) return
            _uiState.update {
                it.copy(isRecording = true, message = null, heardYou = null, liveLevels = flatWaveform())
            }
            captureJob?.cancel()
            captureJob =
                viewModelScope.launch {
                    val result = audioCapture.record()
                    handleCaptureResult(result)
                }
        }

        private fun stopListening() {
            audioCapture.stop()
            _uiState.update { if (it.isRecording) it.copy(isRecording = false, currentLevel = 0f) else it }
        }

        private suspend fun handleCaptureResult(result: CaptureResult) {
            _uiState.update { it.copy(isRecording = false, currentLevel = 0f) }
            when (result) {
                is CaptureResult.Failed -> showMessage(mapError(result.error))
                is CaptureResult.Captured -> recogniseCaptured(result.pcm)
            }
        }

        private suspend fun recogniseCaptured(pcm: ShortArray) {
            _uiState.update { it.copy(isChecking = true) }
            val outcome = recognizer.recognise(Wav.toFloat(pcm))
            _uiState.update { it.copy(isChecking = false, liveLevels = flatWaveform()) }
            when (outcome) {
                RecogniseOutcome.TooShort -> showMessage(SpeakMessage.TOO_SHORT)
                RecogniseOutcome.NoModel -> showMessage(SpeakMessage.NO_MODEL)
                is RecogniseOutcome.Recognized -> routeDecision(outcome.utterance.id, outcome.utterance.result.decision)
            }
        }

        private suspend fun routeDecision(
            utteranceId: String,
            decision: GateDecision,
        ) {
            when (decision) {
                is GateDecision.Confident -> {
                    val phraseId = decision.candidate.phraseId
                    val phrase = activePhrases[phraseId] ?: phraseRepository.get(phraseId)
                    if (phrase != null) {
                        _uiState.update { it.copy(heardYou = HeardYouState(utteranceId, phrase)) }
                    } else {
                        _effects.send(SpeakUiEffect.NavigateToDidYouMean(utteranceId))
                    }
                }

                is GateDecision.Ambiguous -> {
                    _effects.send(SpeakUiEffect.NavigateToDidYouMean(utteranceId))
                }

                is GateDecision.Reject -> {
                    _effects.send(SpeakUiEffect.NavigateToNotSure(utteranceId))
                }
            }
        }

        private fun confirmHeardYou(origin: SelectionOrigin) {
            val heard = _uiState.value.heardYou ?: return
            _uiState.update { it.copy(heardYou = null) }
            val selection = UserSelection.from(origin, heard.phrase.id)
            authorizeAndAct(selection, heard.phrase, Source.VOICE, heard.utteranceId)
        }

        private fun rejectHeardYou() {
            val heard = _uiState.value.heardYou ?: return
            _uiState.update { it.copy(heardYou = null) }
            _effects.trySend(SpeakUiEffect.NavigateToDidYouMean(heard.utteranceId))
        }

        private fun dismissHeardYou() {
            val heard = _uiState.value.heardYou ?: return
            _uiState.update { it.copy(heardYou = null) }
            utteranceLookup.discard(heard.utteranceId)
        }

        private fun selectSaidOften(
            phraseId: PhraseId,
            origin: SelectionOrigin,
        ) {
            val phrase = activePhrases[phraseId] ?: return
            val selection = UserSelection.from(origin, phrase.id)
            authorizeAndAct(selection, phrase, Source.BOARD, utteranceId = null)
        }

        private fun authorizeAndAct(
            selection: UserSelection,
            phrase: Phrase,
            source: Source,
            utteranceId: String?,
        ) {
            when (val auth = authorizer.authorize(selection, phrase, source)) {
                is AuthorizationResult.NeedsSafetyConfirmation -> {
                    pendingSafetyHolder.stage(auth.pending, utteranceId)
                    _effects.trySend(SpeakUiEffect.NavigateToMedicineCheck(phrase.id, source))
                }

                is AuthorizationResult.Authorized -> {
                    speakAndAdvance(auth.authorization, source, utteranceId)
                }
            }
        }

        private fun speakAndAdvance(
            authorization: SpeakAuthorization,
            source: Source,
            utteranceId: String?,
        ) {
            _effects.trySend(SpeakUiEffect.HapticConfirm)
            speakJob?.cancel()
            speakJob =
                viewModelScope.launch {
                    if (utteranceId != null) {
                        learner.confirm(utteranceId, authorization.phrase.id)
                    }
                    speechOutput.speak(authorization).collect { event ->
                        if (event is SpeechEvent.Done) {
                            phraseRepository.incrementUsage(authorization.phrase.id)
                        }
                    }
                }
            if (source == Source.VOICE) {
                _effects.trySend(SpeakUiEffect.NavigateToConversation(authorization.phrase.id))
            }
        }

        private fun showMessage(message: SpeakMessage) {
            _uiState.update { it.copy(message = message, isRecording = false, isChecking = false) }
        }
    }

private fun mapError(error: RecordingError): SpeakMessage =
    when (error) {
        RecordingError.PermissionDenied -> SpeakMessage.PERMISSION_DENIED
        RecordingError.DeviceUnavailable -> SpeakMessage.DEVICE_UNAVAILABLE
        RecordingError.TooShort -> SpeakMessage.TOO_SHORT
        RecordingError.Interrupted -> SpeakMessage.INTERRUPTED
    }

private fun flatWaveform(): ImmutableList<Float> =
    List(SpeakConstants.WAVEFORM_BAR_COUNT) { 0f }.toImmutableList()
