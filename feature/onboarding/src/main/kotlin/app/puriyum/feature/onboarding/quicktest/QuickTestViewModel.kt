package app.puriyum.feature.onboarding.quicktest

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.puriyum.core.audio.AudioCapture
import app.puriyum.core.audio.CaptureResult
import app.puriyum.core.audio.RecordingError
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.settings.OnboardingStep
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.data.usecase.RecogniseOutcome
import app.puriyum.core.dsp.Wav
import app.puriyum.core.model.GateDecision
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.feature.onboarding.ConfirmedSampleLearner
import app.puriyum.feature.onboarding.OnboardingConstants
import app.puriyum.feature.onboarding.UtteranceRecognizer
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Status of one prompt in the QuickTest step. */
public enum class QuickTestItemStatus {
    /** Waiting for the user to speak. */
    PENDING,

    /** Currently listening. */
    LISTENING,

    /** Running recognition. */
    CHECKING,

    /** Matched the target phrase on the first try. */
    MATCHED,

    /** Did not match the target phrase. */
    MISSED,
}

/** One phrase tested during QuickTest. */
@Immutable
public data class QuickTestItem(
    val phrase: Phrase,
    val status: QuickTestItemStatus = QuickTestItemStatus.PENDING,
    val heardPhrase: Phrase? = null,
)

/** Error messages displayed on QuickTest. */
public enum class QuickTestMessage {
    TOO_SHORT,
    NO_MODEL,
    PERMISSION_DENIED,
    DEVICE_UNAVAILABLE,
    INTERRUPTED,
}

/** Immutable UI state for QuickTest (step 5 of 5). */
@Immutable
public data class QuickTestUiState(
    val items: ImmutableList<QuickTestItem> = persistentListOf(),
    val currentIndex: Int = 0,
    val isRecording: Boolean = false,
    val liveLevels: ImmutableList<Float> = persistentListOf(),
    val currentLevel: Float = 0f,
    val message: QuickTestMessage? = null,
    val isFinished: Boolean = false,
    val isLoading: Boolean = true,
) {
    /** Number of phrases tested so far. */
    public val totalCount: Int get() = items.size

    /** Number of phrases matched on the first try. */
    public val understoodFirstTimeCount: Int get() = items.count { it.status == QuickTestItemStatus.MATCHED }

    /** Phrase currently being tested, or null when loading or finished. */
    public val currentItem: QuickTestItem? get() = items.getOrNull(currentIndex)
}

/** Actions from the QuickTest screen. */
public sealed interface QuickTestUiEvent {
    /** Start recording if idle, or stop if recording. */
    public data object ToggleRecording : QuickTestUiEvent

    /** Stop recording immediately (also called on ON_STOP, INV-08). */
    public data object StopRecording : QuickTestUiEvent

    /** Move to the next test phrase or the summary. */
    public data object Next : QuickTestUiEvent

    /** Mark onboarding done and enter Home (Speak). */
    public data object Finish : QuickTestUiEvent

    /** Return to Learning. */
    public data object Back : QuickTestUiEvent
}

/** One-shot effects emitted by [QuickTestViewModel]. */
public sealed interface QuickTestUiEffect {
    /** Enter the main Speak screen. */
    public data object NavigateToSpeak : QuickTestUiEffect

    /** Return to Learning. */
    public data object NavigateBack : QuickTestUiEffect
}

/** ViewModel for QuickTest (source of truth 5.2, step 5 of 5). */
@HiltViewModel
public class QuickTestViewModel
    @Inject
    constructor(
        private val phraseRepository: PhraseRepository,
        private val audioCapture: AudioCapture,
        private val recognizer: UtteranceRecognizer,
        private val sampleLearner: ConfirmedSampleLearner,
        private val settingsRepository: SettingsRepository,
    ) : ViewModel() {
        private var captureJob: Job? = null
        private var phraseMap: Map<PhraseId, Phrase> = emptyMap()

        private val _uiState = MutableStateFlow(QuickTestUiState())
        public val uiState: StateFlow<QuickTestUiState> = _uiState.asStateFlow()

        private val _effects = Channel<QuickTestUiEffect>(Channel.BUFFERED)
        public val effects: Flow<QuickTestUiEffect> = _effects.receiveAsFlow()

        init {
            viewModelScope.launch { observeLevels() }
            viewModelScope.launch { loadPhrases() }
        }

        /** Handles a UI event from the QuickTest screen. */
        public fun onEvent(event: QuickTestUiEvent) {
            when (event) {
                QuickTestUiEvent.ToggleRecording -> toggleRecording()
                QuickTestUiEvent.StopRecording -> stopRecording()
                QuickTestUiEvent.Next -> advance()
                QuickTestUiEvent.Finish -> finish()
                QuickTestUiEvent.Back -> onBack()
            }
        }

        override fun onCleared() {
            stopRecording()
            super.onCleared()
        }

        private suspend fun observeLevels() {
            audioCapture.levels.collect { level ->
                if (!_uiState.value.isRecording) return@collect
                _uiState.update { state ->
                    val appended = (state.liveLevels + level).takeLast(OnboardingConstants.WAVEFORM_BAR_COUNT)
                    state.copy(currentLevel = level, liveLevels = appended.toImmutableList())
                }
            }
        }

        private suspend fun loadPhrases() {
            val active = phraseRepository.observeActivePhrases().first()
            phraseMap = active.associateBy { it.id }
            val picked = active.shuffled().take(OnboardingConstants.QUICK_TEST_PHRASE_COUNT)
            _uiState.update {
                it.copy(
                    items = picked.map { phrase -> QuickTestItem(phrase = phrase) }.toImmutableList(),
                    liveLevels = flatWaveform(),
                    isFinished = picked.isEmpty(),
                    isLoading = false,
                )
            }
        }

        private fun toggleRecording() {
            if (_uiState.value.isRecording) {
                stopRecording()
            } else {
                startRecording()
            }
        }

        private fun startRecording() {
            val current = _uiState.value.currentItem ?: return
            if (current.status == QuickTestItemStatus.CHECKING) return
            updateItemStatus(_uiState.value.currentIndex, QuickTestItemStatus.LISTENING, null)
            _uiState.update { it.copy(isRecording = true, liveLevels = flatWaveform(), message = null) }
            captureJob?.cancel()
            captureJob =
                viewModelScope.launch {
                    val result = audioCapture.record()
                    handleCaptureResult(result)
                }
        }

        private fun stopRecording() {
            audioCapture.stop()
            _uiState.update { if (it.isRecording) it.copy(isRecording = false, currentLevel = 0f) else it }
        }

        private suspend fun handleCaptureResult(result: CaptureResult) {
            val index = _uiState.value.currentIndex
            _uiState.update { it.copy(isRecording = false, currentLevel = 0f) }
            when (result) {
                is CaptureResult.Failed -> {
                    updateItemStatus(index, QuickTestItemStatus.PENDING, null)
                    _uiState.update { it.copy(message = mapError(result.error)) }
                }

                is CaptureResult.Captured -> {
                    evaluateCapture(index, result.pcm)
                }
            }
        }

        private suspend fun evaluateCapture(
            index: Int,
            pcm: ShortArray,
        ) {
            val target =
                _uiState.value.items
                    .getOrNull(index)
                    ?.phrase ?: return
            updateItemStatus(index, QuickTestItemStatus.CHECKING, null)
            val outcome = recognizer.recognise(Wav.toFloat(pcm))
            when (outcome) {
                RecogniseOutcome.TooShort -> {
                    updateItemStatus(index, QuickTestItemStatus.PENDING, null)
                    _uiState.update { it.copy(message = QuickTestMessage.TOO_SHORT) }
                }

                RecogniseOutcome.NoModel -> {
                    updateItemStatus(index, QuickTestItemStatus.PENDING, null)
                    _uiState.update { it.copy(message = QuickTestMessage.NO_MODEL) }
                }

                is RecogniseOutcome.Recognized -> {
                    val topId = topCandidateId(outcome.utterance.result.decision)
                    val matched = topId == target.id
                    sampleLearner.confirm(outcome.utterance.id, target.id)
                    updateItemStatus(
                        index = index,
                        status = if (matched) QuickTestItemStatus.MATCHED else QuickTestItemStatus.MISSED,
                        heardPhrase = topId?.let { phraseMap[it] },
                    )
                }
            }
        }

        private fun topCandidateId(decision: GateDecision): PhraseId? =
            when (decision) {
                is GateDecision.Confident -> decision.candidate.phraseId
                is GateDecision.Ambiguous -> decision.options.firstOrNull()?.phraseId
                is GateDecision.Reject -> null
            }

        private fun updateItemStatus(
            index: Int,
            status: QuickTestItemStatus,
            heardPhrase: Phrase?,
        ) {
            _uiState.update { state ->
                val updated =
                    state.items.mapIndexed { i, item ->
                        if (i == index) item.copy(status = status, heardPhrase = heardPhrase) else item
                    }
                state.copy(items = updated.toImmutableList())
            }
        }

        private fun advance() {
            stopRecording()
            _uiState.update { state ->
                val nextIndex = state.currentIndex + 1
                if (nextIndex >= state.items.size) {
                    state.copy(isFinished = true, message = null, liveLevels = flatWaveform())
                } else {
                    state.copy(currentIndex = nextIndex, message = null, liveLevels = flatWaveform())
                }
            }
        }

        private fun finish() {
            stopRecording()
            viewModelScope.launch {
                settingsRepository.setOnboardingStep(OnboardingStep.DONE)
                _effects.send(QuickTestUiEffect.NavigateToSpeak)
            }
        }

        private fun onBack() {
            stopRecording()
            _effects.trySend(QuickTestUiEffect.NavigateBack)
        }

        private fun mapError(error: RecordingError): QuickTestMessage =
            when (error) {
                RecordingError.PermissionDenied -> QuickTestMessage.PERMISSION_DENIED
                RecordingError.DeviceUnavailable -> QuickTestMessage.DEVICE_UNAVAILABLE
                RecordingError.TooShort -> QuickTestMessage.TOO_SHORT
                RecordingError.Interrupted -> QuickTestMessage.INTERRUPTED
            }

        private fun flatWaveform(): ImmutableList<Float> =
            List(OnboardingConstants.WAVEFORM_BAR_COUNT) { 0f }.toImmutableList()
    }
