package app.puriyum.feature.care.teach

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.puriyum.core.audio.AudioCapture
import app.puriyum.core.audio.CaptureResult
import app.puriyum.core.audio.RecordingError
import app.puriyum.core.data.repo.AddTakeResult
import app.puriyum.core.data.repo.NewTake
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.repo.TakeRepository
import app.puriyum.core.data.usecase.TrainingEvent
import app.puriyum.core.data.usecase.TrainingOutcome
import app.puriyum.core.dsp.DspConfig
import app.puriyum.core.dsp.EnergyTrimmer
import app.puriyum.core.dsp.TakeIssue
import app.puriyum.core.dsp.TakeQuality
import app.puriyum.core.dsp.TrimResult
import app.puriyum.core.dsp.Wav
import app.puriyum.core.model.Category
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.TakeOrigin
import app.puriyum.core.ui.navigation.TeachMode
import app.puriyum.core.ui.navigation.TeachPhrase
import app.puriyum.feature.care.CareConstants
import app.puriyum.feature.care.VoiceModelTrainer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Step inside the TeachPhrase flow. */
public enum class TeachStep {
    /** Entering metadata for a new phrase or family-only word. */
    FORM,

    /** Recording the required takes (2 normal, 3 critical). */
    RECORD,

    /** Training the updated personal voice model. */
    TRAINING,

    /** Model update completed successfully. */
    DONE,
}

/** User-facing errors during recording or saving a take. */
public enum class TeachErrorKind {
    REQUIRED_FIELDS,
    PHRASE_MISSING,
    MIC_UNAVAILABLE,
    MIC_INTERRUPTED,
    LOW_STORAGE,
    CAP_REACHED,
    SAVE_FAILED,
    TOO_SHORT,
    TOO_LONG,
    TOO_QUIET,
    CLIPPED,
    TRAINING_FAILED,
    TRAINING_NOT_ENOUGH,
}

/** Immutable UI state for `TeachPhraseScreen`. */
@Immutable
public data class TeachPhraseUiState(
    val mode: TeachMode = TeachMode.NEW,
    val step: TeachStep = TeachStep.FORM,
    val categories: ImmutableList<Category> = persistentListOf(),
    val primaryInput: String = "",
    val secondaryInput: String = "",
    val englishInput: String = "",
    val selectedCategoryId: String = "",
    val isCritical: Boolean = false,
    val activePhrase: Phrase? = null,
    val takesSaved: Int = 0,
    val requiredTakes: Int = CareConstants.NORMAL_TAKES_REQUIRED,
    val isRecording: Boolean = false,
    val waveformLevels: ImmutableList<Float> = persistentListOf(),
    val trainingPercent: Int = 0,
    val error: TeachErrorKind? = null,
) {
    /** True once enough takes are recorded to trigger model training. */
    val canUpdateModel: Boolean get() = takesSaved >= requiredTakes && !isRecording
}

/**
 * Drives creating a phrase / family-only word / re-record target, capturing takes with push-to-talk
 * (INV-08), checking take quality, and running `TrainVoiceModelUseCase`.
 */
@HiltViewModel
@Suppress("TooManyFunctions")
public class TeachPhraseViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val phraseRepository: PhraseRepository,
        private val takeRepository: TakeRepository,
        private val audioCapture: AudioCapture,
        private val trainer: VoiceModelTrainer,
    ) : ViewModel() {
        private val route: TeachPhrase = savedStateHandle.toRoute()
        private val dspConfig = DspConfig()
        private val trimmer = EnergyTrimmer(dspConfig)
        private val quality = TakeQuality(dspConfig)

        private val _uiState =
            MutableStateFlow(
                TeachPhraseUiState(
                    mode = route.mode,
                    step = if (route.mode == TeachMode.RERECORD) TeachStep.RECORD else TeachStep.FORM,
                    waveformLevels = List(CareConstants.WAVEFORM_BARS) { 0f }.toImmutableList(),
                ),
            )
        public val uiState: StateFlow<TeachPhraseUiState> = _uiState.asStateFlow()

        private var captureJob: Job? = null

        init {
            observeMicLevels()
            loadInitialData()
        }

        private fun observeMicLevels() {
            viewModelScope.launch {
                audioCapture.levels.collect { level ->
                    if (!_uiState.value.isRecording) return@collect
                    _uiState.update { state ->
                        val next = (state.waveformLevels.drop(1) + level).toImmutableList()
                        state.copy(waveformLevels = next)
                    }
                }
            }
        }

        private fun loadInitialData() {
            viewModelScope.launch {
                val categories = phraseRepository.observeCategories().first()
                val firstCategoryId = categories.firstOrNull()?.id.orEmpty()
                if (route.mode == TeachMode.RERECORD) {
                    val phrase = route.phraseId?.let { phraseRepository.get(PhraseId(it)) }
                    if (phrase == null) {
                        _uiState.update {
                            it.copy(categories = categories.toImmutableList(), error = TeachErrorKind.PHRASE_MISSING)
                        }
                    } else {
                        val required = requiredTakesFor(phrase.critical)
                        _uiState.update {
                            it.copy(
                                categories = categories.toImmutableList(),
                                selectedCategoryId = phrase.categoryId,
                                isCritical = phrase.critical,
                                activePhrase = phrase,
                                requiredTakes = required,
                            )
                        }
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            categories = categories.toImmutableList(),
                            selectedCategoryId = firstCategoryId,
                        )
                    }
                }
            }
        }

        /** Updates Tamil phrase text (`NEW`) or family word label (`FAMILY_WORD`). */
        public fun onPrimaryInputChange(value: String) {
            _uiState.update { it.copy(primaryInput = value, error = null) }
        }

        /** Updates Tamil meaning text for `FAMILY_WORD` mode. */
        public fun onSecondaryInputChange(value: String) {
            _uiState.update { it.copy(secondaryInput = value, error = null) }
        }

        /** Updates optional English meaning. */
        public fun onEnglishInputChange(value: String) {
            _uiState.update { it.copy(englishInput = value, error = null) }
        }

        /** Selects a category for the new phrase or family word. */
        public fun onCategorySelect(categoryId: String) {
            _uiState.update { it.copy(selectedCategoryId = categoryId, error = null) }
        }

        /** Toggles whether the new phrase is safety-critical. */
        public fun onCriticalChange(critical: Boolean) {
            _uiState.update {
                it.copy(isCritical = critical, requiredTakes = requiredTakesFor(critical))
            }
        }

        /** Validates form input, saves the phrase/family word, and advances to take recording. */
        public fun onContinueToRecord() {
            val state = _uiState.value
            if (!isFormValid(state)) {
                _uiState.update { it.copy(error = TeachErrorKind.REQUIRED_FIELDS) }
                return
            }
            viewModelScope.launch {
                val phrase = persistFormPhrase(state)
                _uiState.update {
                    it.copy(
                        activePhrase = phrase,
                        requiredTakes = requiredTakesFor(phrase.critical),
                        step = TeachStep.RECORD,
                        error = null,
                    )
                }
            }
        }

        private fun isFormValid(state: TeachPhraseUiState): Boolean =
            if (state.mode == TeachMode.FAMILY_WORD) {
                state.primaryInput.isNotBlank() && state.secondaryInput.isNotBlank()
            } else {
                state.primaryInput.isNotBlank()
            }

        private suspend fun persistFormPhrase(state: TeachPhraseUiState): Phrase {
            val categoryId =
                state.selectedCategoryId.ifBlank {
                    state.categories
                        .firstOrNull()
                        ?.id
                        .orEmpty()
                }
            return if (state.mode == TeachMode.FAMILY_WORD) {
                phraseRepository.addFamilyWord(
                    label = state.primaryInput.trim(),
                    meaningTa = state.secondaryInput.trim(),
                    meaningEn = state.englishInput.trim().ifBlank { state.secondaryInput.trim() },
                    categoryId = categoryId,
                )
            } else {
                phraseRepository.addCustomPhrase(
                    textTa = state.primaryInput.trim(),
                    textEn = state.englishInput.trim().ifBlank { state.primaryInput.trim() },
                    categoryId = categoryId,
                    critical = state.isCritical,
                )
            }
        }

        /** Starts or stops recording one take via push-to-talk (INV-08). */
        public fun onToggleRecording() {
            if (_uiState.value.isRecording) {
                audioCapture.stop()
                return
            }
            val phrase = _uiState.value.activePhrase ?: return
            _uiState.update { it.copy(isRecording = true, error = null) }
            captureJob?.cancel()
            captureJob =
                viewModelScope.launch {
                    val result = audioCapture.record()
                    _uiState.update {
                        it.copy(
                            isRecording = false,
                            waveformLevels = List(CareConstants.WAVEFORM_BARS) { 0f }.toImmutableList(),
                        )
                    }
                    handleCaptureResult(phrase, result)
                }
        }

        /** Stops active recording immediately when the screen enters `ON_STOP` (INV-08). */
        public fun onLifecycleStop() {
            if (_uiState.value.isRecording) {
                audioCapture.stop()
            }
        }

        /** Resets the saved take count in this session so the helper can record fresh takes. */
        public fun onRecordAgain() {
            _uiState.update { it.copy(takesSaved = 0, error = null) }
        }

        /** Runs `TrainVoiceModelUseCase` to fold the new takes into the active voice model. */
        public fun onUpdateModel() {
            _uiState.update { it.copy(step = TeachStep.TRAINING, trainingPercent = 0, error = null) }
            viewModelScope.launch {
                trainer.train().collect { event ->
                    when (event) {
                        is TrainingEvent.Progress -> {
                            val pct = (event.progress.fraction * PERCENT_SCALE).toInt().coerceIn(0, PERCENT_SCALE)
                            _uiState.update { it.copy(trainingPercent = pct) }
                        }

                        is TrainingEvent.Completed -> {
                            handleTrainingOutcome(event.outcome)
                        }
                    }
                }
            }
        }

        private fun handleTrainingOutcome(outcome: TrainingOutcome) {
            when (outcome) {
                is TrainingOutcome.Success -> {
                    _uiState.update { it.copy(step = TeachStep.DONE, trainingPercent = PERCENT_SCALE, error = null) }
                }

                TrainingOutcome.NotEnoughPhrases -> {
                    _uiState.update { it.copy(step = TeachStep.RECORD, error = TeachErrorKind.TRAINING_NOT_ENOUGH) }
                }

                is TrainingOutcome.Failed -> {
                    _uiState.update { it.copy(step = TeachStep.RECORD, error = TeachErrorKind.TRAINING_FAILED) }
                }
            }
        }

        private suspend fun handleCaptureResult(
            phrase: Phrase,
            result: CaptureResult,
        ) {
            when (result) {
                is CaptureResult.Failed -> {
                    _uiState.update { it.copy(error = mapRecordingError(result.error)) }
                }

                is CaptureResult.Captured -> {
                    processAndSaveTake(phrase, result.pcm)
                }
            }
        }

        private suspend fun processAndSaveTake(
            phrase: Phrase,
            pcm: ShortArray,
        ) {
            val samples = Wav.toFloat(pcm)
            val trimmed = trimmer.trim(samples)
            if (trimmed !is TrimResult.Trimmed) {
                _uiState.update { it.copy(error = TeachErrorKind.TOO_SHORT) }
                return
            }
            val speechMs = trimmed.speechFrames * dspConfig.hopMs
            val spanMs =
                (trimmed.speechSpanSamples.toLong() * CareConstants.MILLIS_PER_SECOND / dspConfig.sampleRate).toInt()
            val clip = samples.copyOfRange(trimmed.start, trimmed.end)
            val blocking = quality.assess(clip, speechMs, trimmed.speechRmsDb, spanMs).firstOrNull { it.isBlocking }
            if (blocking != null) {
                _uiState.update { it.copy(error = mapTakeIssue(blocking)) }
                return
            }
            val origin = if (route.mode == TeachMode.RERECORD) TakeOrigin.RERECORD else TakeOrigin.ENROL
            val saved =
                takeRepository.addTake(
                    NewTake(
                        phraseId = phrase.id,
                        origin = origin,
                        wav = Wav.write(clip, dspConfig.sampleRate),
                        durationMs = speechMs,
                        speechRmsDb = trimmed.speechRmsDb,
                    ),
                )
            handleAddTakeResult(saved)
        }

        private fun handleAddTakeResult(result: AddTakeResult) {
            when (result) {
                is AddTakeResult.Added -> {
                    _uiState.update { it.copy(takesSaved = it.takesSaved + 1, error = null) }
                }

                AddTakeResult.LowStorage -> {
                    _uiState.update { it.copy(error = TeachErrorKind.LOW_STORAGE) }
                }

                AddTakeResult.CapReached -> {
                    _uiState.update { it.copy(error = TeachErrorKind.CAP_REACHED) }
                }

                is AddTakeResult.Failed -> {
                    _uiState.update { it.copy(error = TeachErrorKind.SAVE_FAILED) }
                }
            }
        }

        private fun mapRecordingError(error: RecordingError): TeachErrorKind =
            when (error) {
                RecordingError.PermissionDenied, RecordingError.DeviceUnavailable -> TeachErrorKind.MIC_UNAVAILABLE
                RecordingError.TooShort -> TeachErrorKind.TOO_SHORT
                RecordingError.Interrupted -> TeachErrorKind.MIC_INTERRUPTED
            }

        private fun mapTakeIssue(issue: TakeIssue): TeachErrorKind =
            when (issue) {
                TakeIssue.TOO_SHORT -> TeachErrorKind.TOO_SHORT
                TakeIssue.TOO_LONG -> TeachErrorKind.TOO_LONG
                TakeIssue.TOO_QUIET -> TeachErrorKind.TOO_QUIET
                TakeIssue.CLIPPED -> TeachErrorKind.CLIPPED
                TakeIssue.INCONSISTENT -> TeachErrorKind.SAVE_FAILED
            }

        private fun requiredTakesFor(critical: Boolean): Int =
            if (critical) CareConstants.CRITICAL_TAKES_REQUIRED else CareConstants.NORMAL_TAKES_REQUIRED

        private companion object {
            const val PERCENT_SCALE = 100
        }
    }
