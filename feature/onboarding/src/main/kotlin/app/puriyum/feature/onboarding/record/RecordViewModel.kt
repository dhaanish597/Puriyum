package app.puriyum.feature.onboarding.record

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.puriyum.core.audio.AudioCapture
import app.puriyum.core.audio.CaptureResult
import app.puriyum.core.audio.RecordingError
import app.puriyum.core.data.repo.AddTakeResult
import app.puriyum.core.data.repo.NewTake
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.repo.TakeRepository
import app.puriyum.core.data.settings.OnboardingStep
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.data.storage.StorageCheck
import app.puriyum.core.dsp.DspConfig
import app.puriyum.core.dsp.EnergyTrimmer
import app.puriyum.core.dsp.TakeIssue
import app.puriyum.core.dsp.TakeQuality
import app.puriyum.core.dsp.TrimResult
import app.puriyum.core.dsp.Wav
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.Take
import app.puriyum.core.model.TakeId
import app.puriyum.core.model.TakeOrigin
import app.puriyum.feature.onboarding.OnboardingConstants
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
import kotlin.math.ceil

/** Status of one take box on the Record screen. */
public enum class TakeSlotStatus {
    /** Waiting for a recording. */
    EMPTY,

    /** Currently capturing this take. */
    RECORDING,

    /** Saved and accepted. */
    ACCEPTED,
}

/** UI state of one take box. */
@Immutable
public data class TakeSlot(
    val index: Int,
    val status: TakeSlotStatus = TakeSlotStatus.EMPTY,
    val waveform: ImmutableList<Float> = persistentListOf(),
    val takeId: TakeId? = null,
)

/** Friendly user-facing messages on the Record screen (mapped to string resources in Compose). */
public enum class RecordMessage {
    PERMISSION_DENIED,
    LOW_STORAGE,
    DEVICE_UNAVAILABLE,
    INTERRUPTED,
    TOO_SHORT,
    TOO_LONG,
    TOO_QUIET,
    CLIPPED,
    INCONSISTENT,
    SAVE_FAILED,
}

/** Immutable UI state for screen 04 (Record a phrase). */
@Immutable
public data class RecordUiState(
    val phrases: ImmutableList<Phrase> = persistentListOf(),
    val currentIndex: Int = 0,
    val takeSlots: ImmutableList<TakeSlot> = persistentListOf(),
    val isRecording: Boolean = false,
    val activeTakeIndex: Int = 0,
    val liveLevels: ImmutableList<Float> = persistentListOf(),
    val currentLevel: Float = 0f,
    val message: RecordMessage? = null,
    val isPermissionGranted: Boolean = true,
    val isLowStorage: Boolean = false,
    val isLoading: Boolean = true,
    val remainingTakesEstimate: Int = 0,
) {
    /** The phrase currently on screen, or null while loading. */
    public val currentPhrase: Phrase? get() = phrases.getOrNull(currentIndex)

    /** Required takes for the current phrase (3 for critical phrases, 2 otherwise). */
    public val requiredTakes: Int
        get() =
            if (currentPhrase?.critical == true) {
                OnboardingConstants.CRITICAL_TAKES_REQUIRED
            } else {
                OnboardingConstants.NORMAL_TAKES_REQUIRED
            }

    /** Accepted takes recorded for the current phrase. */
    public val acceptedTakesCount: Int get() = takeSlots.count { it.status == TakeSlotStatus.ACCEPTED }

    /** True once the current phrase has enough accepted takes to move on. */
    public val canAdvance: Boolean get() = acceptedTakesCount >= requiredTakes

    /** True when the current phrase is the last in the enrolled list. */
    public val isLastPhrase: Boolean get() = phrases.isNotEmpty() && currentIndex >= phrases.lastIndex

    /** Estimated minutes left based on 15 seconds per remaining take. */
    public val estimatedMinutesLeft: Int
        get() =
            ceil(
                remainingTakesEstimate * OnboardingConstants.SECONDS_PER_TAKE_ESTIMATE.toDouble() /
                    OnboardingConstants.SECONDS_PER_MINUTE,
            ).toInt()
}

/** Actions from the Record screen. */
public sealed interface RecordUiEvent {
    /** Permission state updated by the runtime launcher or resume check. */
    public data class PermissionChanged(
        val granted: Boolean,
    ) : RecordUiEvent

    /** Start recording if idle, or stop if recording. */
    public data object ToggleRecording : RecordUiEvent

    /** Stop recording immediately (also called on lifecycle ON_STOP, INV-08). */
    public data object StopRecording : RecordUiEvent

    /** Delete the current phrase's enrolment takes and start its slots over. */
    public data object RecordAgain : RecordUiEvent

    /** Move to the next phrase, or to Learning after the last phrase. */
    public data object NextPhrase : RecordUiEvent

    /** Navigate back to Choose Phrases. */
    public data object Back : RecordUiEvent
}

/** One-shot effects emitted by [RecordViewModel]. */
public sealed interface RecordUiEffect {
    /** Launch the system RECORD_AUDIO permission request. */
    public data object RequestPermission : RecordUiEffect

    /** Proceed to screen 05 (Learning). */
    public data object NavigateToLearning : RecordUiEffect

    /** Navigate back to Choose Phrases. */
    public data object NavigateBack : RecordUiEffect
}

/** ViewModel for screen 04 (Record a phrase). */
@Suppress("TooManyFunctions")
@HiltViewModel
public class RecordViewModel
    @Inject
    constructor(
        private val phraseRepository: PhraseRepository,
        private val takeRepository: TakeRepository,
        private val settingsRepository: SettingsRepository,
        private val audioCapture: AudioCapture,
        private val storageCheck: StorageCheck,
        savedStateHandle: SavedStateHandle,
    ) : ViewModel() {
        private val dspConfig = DspConfig()
        private val trimmer = EnergyTrimmer(dspConfig)
        private val qualityChecker = TakeQuality(dspConfig)
        private val requestedIndex: Int = savedStateHandle.get<Int>(KEY_PHRASE_INDEX) ?: 0
        private val takesCountMap = mutableMapOf<PhraseId, Int>()
        private var captureJob: Job? = null

        private val _uiState = MutableStateFlow(RecordUiState())
        public val uiState: StateFlow<RecordUiState> = _uiState.asStateFlow()

        private val _effects = Channel<RecordUiEffect>(Channel.BUFFERED)
        public val effects: Flow<RecordUiEffect> = _effects.receiveAsFlow()

        init {
            viewModelScope.launch { observeLevels() }
            viewModelScope.launch { loadInitialState() }
        }

        /** Handles a UI event from the Record screen. */
        public fun onEvent(event: RecordUiEvent) {
            when (event) {
                is RecordUiEvent.PermissionChanged -> onPermissionChanged(event.granted)
                RecordUiEvent.ToggleRecording -> toggleRecording()
                RecordUiEvent.StopRecording -> stopRecording()
                RecordUiEvent.RecordAgain -> recordAgain()
                RecordUiEvent.NextPhrase -> nextPhrase()
                RecordUiEvent.Back -> onBack()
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
                    val updatedSlots =
                        state.takeSlots.map { slot ->
                            if (slot.index == state.activeTakeIndex && slot.status == TakeSlotStatus.RECORDING) {
                                val tail = appended.takeLast(OnboardingConstants.TAKE_WAVEFORM_BARS).toImmutableList()
                                slot.copy(waveform = tail)
                            } else {
                                slot
                            }
                        }
                    state.copy(
                        currentLevel = level,
                        liveLevels = appended.toImmutableList(),
                        takeSlots = updatedSlots.toImmutableList(),
                    )
                }
            }
        }

        private suspend fun loadInitialState() {
            val activePhrases = phraseRepository.observeActivePhrases().first()
            val lowStorage = storageCheck.isLow()
            if (activePhrases.isEmpty()) {
                _uiState.update {
                    it.copy(isLoading = false, isLowStorage = lowStorage)
                }
                return
            }
            for (phrase in activePhrases) {
                takesCountMap[phrase.id] = takeRepository.count(phrase.id)
            }
            val startIndex = resolveStartIndex(activePhrases, requestedIndex)
            val currentTakes = takeRepository.listByPhrase(activePhrases[startIndex].id)
            _uiState.update {
                it.copy(
                    phrases = activePhrases.toImmutableList(),
                    currentIndex = startIndex,
                    takeSlots = buildSlotsForPhrase(activePhrases[startIndex], currentTakes),
                    activeTakeIndex = firstEmptySlotIndex(activePhrases[startIndex], currentTakes),
                    liveLevels = flatWaveform(),
                    isLowStorage = lowStorage,
                    message = if (lowStorage) RecordMessage.LOW_STORAGE else null,
                    isLoading = false,
                    remainingTakesEstimate = computeRemainingTakes(activePhrases),
                )
            }
        }

        private fun resolveStartIndex(
            phrases: List<Phrase>,
            requested: Int,
        ): Int {
            if (requested in phrases.indices && requested > 0) return requested
            val firstIncomplete =
                phrases.indexOfFirst { phrase ->
                    (takesCountMap[phrase.id] ?: 0) < requiredTakesFor(phrase)
                }
            return if (firstIncomplete >= 0) firstIncomplete else phrases.lastIndex
        }

        private fun onPermissionChanged(granted: Boolean) {
            _uiState.update { state ->
                val clearMessage = granted && state.message == RecordMessage.PERMISSION_DENIED
                state.copy(isPermissionGranted = granted, message = if (clearMessage) null else state.message)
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
            val state = _uiState.value
            val phrase = state.currentPhrase ?: return
            when {
                !state.isPermissionGranted -> {
                    _uiState.update { it.copy(message = RecordMessage.PERMISSION_DENIED) }
                    _effects.trySend(RecordUiEffect.RequestPermission)
                }

                storageCheck.isLow() -> {
                    _uiState.update { it.copy(isLowStorage = true, message = RecordMessage.LOW_STORAGE) }
                }

                else -> {
                    launchCapture(phrase, state.activeTakeIndex)
                }
            }
        }

        private fun launchCapture(
            phrase: Phrase,
            slotIndex: Int,
        ) {
            val safeSlot = slotIndex.coerceIn(0, requiredTakesFor(phrase) - 1)
            _uiState.update { state ->
                state.copy(
                    isRecording = true,
                    isLowStorage = false,
                    activeTakeIndex = safeSlot,
                    liveLevels = flatWaveform(),
                    message = null,
                    takeSlots =
                        state.takeSlots
                            .map { slot ->
                                if (slot.index == safeSlot) slot.copy(status = TakeSlotStatus.RECORDING) else slot
                            }.toImmutableList(),
                )
            }
            captureJob?.cancel()
            captureJob =
                viewModelScope.launch {
                    val result = audioCapture.record()
                    handleCaptureResult(phrase, safeSlot, result)
                }
        }

        private fun stopRecording() {
            audioCapture.stop()
            _uiState.update { state ->
                if (!state.isRecording) return@update state
                state.copy(
                    isRecording = false,
                    currentLevel = 0f,
                )
            }
        }

        private suspend fun handleCaptureResult(
            phrase: Phrase,
            slotIndex: Int,
            result: CaptureResult,
        ) {
            _uiState.update { it.copy(isRecording = false, currentLevel = 0f) }
            when (result) {
                is CaptureResult.Failed -> {
                    resetSlot(slotIndex, mapRecordingError(result.error))
                }

                is CaptureResult.Captured -> {
                    processCapturedAudio(phrase, slotIndex, result.pcm)
                }
            }
        }

        private suspend fun processCapturedAudio(
            phrase: Phrase,
            slotIndex: Int,
            pcm: ShortArray,
        ) {
            val floats = Wav.toFloat(pcm)
            val trimmed = trimmer.trim(floats)
            if (trimmed !is TrimResult.Trimmed) {
                resetSlot(slotIndex, RecordMessage.TOO_SHORT)
                return
            }
            val speechMs = trimmed.speechFrames * dspConfig.hopMs
            val speechSpanMs = trimmed.speechSpanSamples * OnboardingConstants.MS_PER_SECOND / dspConfig.sampleRate
            val slice = floats.copyOfRange(trimmed.start, trimmed.end)
            val issues = qualityChecker.assess(slice, speechMs, trimmed.speechRmsDb, speechSpanMs)
            val blocking = issues.firstOrNull { it.isBlocking }
            if (blocking != null) {
                resetSlot(slotIndex, mapTakeIssue(blocking))
                return
            }
            val wav = Wav.write(slice, dspConfig.sampleRate)
            saveTake(phrase, slotIndex, NewTake(phrase.id, TakeOrigin.ENROL, wav, speechMs, trimmed.speechRmsDb))
        }

        private suspend fun saveTake(
            phrase: Phrase,
            slotIndex: Int,
            newTake: NewTake,
        ) {
            when (val saved = takeRepository.addTake(newTake)) {
                is AddTakeResult.Added -> {
                    onTakeSaved(phrase, slotIndex, saved.take)
                }

                AddTakeResult.LowStorage -> {
                    _uiState.update { it.copy(isLowStorage = true) }
                    resetSlot(slotIndex, RecordMessage.LOW_STORAGE)
                }

                AddTakeResult.CapReached, is AddTakeResult.Failed -> {
                    resetSlot(slotIndex, RecordMessage.SAVE_FAILED)
                }
            }
        }

        private fun onTakeSaved(
            phrase: Phrase,
            slotIndex: Int,
            take: Take,
        ) {
            takesCountMap[phrase.id] = (takesCountMap[phrase.id] ?: 0) + 1
            _uiState.update { state ->
                val updatedSlots =
                    state.takeSlots.map { slot ->
                        if (slot.index == slotIndex) {
                            slot.copy(status = TakeSlotStatus.ACCEPTED, takeId = take.id)
                        } else {
                            slot
                        }
                    }
                val nextEmpty = updatedSlots.firstOrNull { it.status == TakeSlotStatus.EMPTY }?.index ?: slotIndex
                state.copy(
                    takeSlots = updatedSlots.toImmutableList(),
                    activeTakeIndex = nextEmpty,
                    message = null,
                    remainingTakesEstimate = computeRemainingTakes(state.phrases),
                )
            }
        }

        private fun resetSlot(
            slotIndex: Int,
            message: RecordMessage,
        ) {
            _uiState.update { state ->
                val updatedSlots =
                    state.takeSlots.map { slot ->
                        if (slot.index == slotIndex && slot.status == TakeSlotStatus.RECORDING) {
                            slot.copy(status = TakeSlotStatus.EMPTY, waveform = persistentListOf())
                        } else {
                            slot
                        }
                    }
                state.copy(takeSlots = updatedSlots.toImmutableList(), message = message)
            }
        }

        private fun recordAgain() {
            val phrase = _uiState.value.currentPhrase ?: return
            stopRecording()
            val takeIdsToDelete = _uiState.value.takeSlots.mapNotNull { it.takeId }
            viewModelScope.launch {
                takeIdsToDelete.forEach { takeRepository.delete(it) }
                takesCountMap[phrase.id] = takeRepository.count(phrase.id)
                _uiState.update { state ->
                    state.copy(
                        takeSlots = buildSlotsForPhrase(phrase, emptyList()),
                        activeTakeIndex = 0,
                        liveLevels = flatWaveform(),
                        message = null,
                        remainingTakesEstimate = computeRemainingTakes(state.phrases),
                    )
                }
            }
        }

        private fun nextPhrase() {
            val state = _uiState.value
            if (!state.canAdvance) return
            stopRecording()
            if (state.isLastPhrase) {
                viewModelScope.launch {
                    settingsRepository.setOnboardingStep(OnboardingStep.LEARNING)
                    _effects.send(RecordUiEffect.NavigateToLearning)
                }
            } else {
                val targetIndex = state.currentIndex + 1
                val targetPhrase = state.phrases[targetIndex]
                viewModelScope.launch {
                    val takes = takeRepository.listByPhrase(targetPhrase.id)
                    takesCountMap[targetPhrase.id] = takes.size
                    _uiState.update { current ->
                        current.copy(
                            currentIndex = targetIndex,
                            takeSlots = buildSlotsForPhrase(targetPhrase, takes),
                            activeTakeIndex = firstEmptySlotIndex(targetPhrase, takes),
                            liveLevels = flatWaveform(),
                            message = null,
                            remainingTakesEstimate = computeRemainingTakes(current.phrases),
                        )
                    }
                }
            }
        }

        private fun onBack() {
            stopRecording()
            _effects.trySend(RecordUiEffect.NavigateBack)
        }

        private fun buildSlotsForPhrase(
            phrase: Phrase,
            existingTakes: List<Take>,
        ): ImmutableList<TakeSlot> {
            val count = requiredTakesFor(phrase)
            val accepted = existingTakes.take(count)
            return List(count) { index ->
                val take = accepted.getOrNull(index)
                TakeSlot(
                    index = index,
                    status = if (take != null) TakeSlotStatus.ACCEPTED else TakeSlotStatus.EMPTY,
                    takeId = take?.id,
                )
            }.toImmutableList()
        }

        private fun firstEmptySlotIndex(
            phrase: Phrase,
            existingTakes: List<Take>,
        ): Int = existingTakes.size.coerceIn(0, requiredTakesFor(phrase) - 1)

        private fun requiredTakesFor(phrase: Phrase): Int =
            if (phrase.critical) {
                OnboardingConstants.CRITICAL_TAKES_REQUIRED
            } else {
                OnboardingConstants.NORMAL_TAKES_REQUIRED
            }

        private fun computeRemainingTakes(phrases: List<Phrase>): Int =
            phrases.sumOf { phrase ->
                (requiredTakesFor(phrase) - (takesCountMap[phrase.id] ?: 0)).coerceAtLeast(0)
            }

        private fun mapRecordingError(error: RecordingError): RecordMessage =
            when (error) {
                RecordingError.PermissionDenied -> RecordMessage.PERMISSION_DENIED
                RecordingError.DeviceUnavailable -> RecordMessage.DEVICE_UNAVAILABLE
                RecordingError.TooShort -> RecordMessage.TOO_SHORT
                RecordingError.Interrupted -> RecordMessage.INTERRUPTED
            }

        private fun mapTakeIssue(issue: TakeIssue): RecordMessage =
            when (issue) {
                TakeIssue.TOO_SHORT -> RecordMessage.TOO_SHORT
                TakeIssue.TOO_LONG -> RecordMessage.TOO_LONG
                TakeIssue.TOO_QUIET -> RecordMessage.TOO_QUIET
                TakeIssue.CLIPPED -> RecordMessage.CLIPPED
                TakeIssue.INCONSISTENT -> RecordMessage.INCONSISTENT
            }

        private fun flatWaveform(): ImmutableList<Float> =
            List(OnboardingConstants.WAVEFORM_BAR_COUNT) { 0f }.toImmutableList()

        private companion object {
            const val KEY_PHRASE_INDEX = "phraseIndex"
        }
    }
