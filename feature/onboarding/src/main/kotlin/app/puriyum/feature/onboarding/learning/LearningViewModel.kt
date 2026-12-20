package app.puriyum.feature.onboarding.learning

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.repo.TakeRepository
import app.puriyum.core.data.settings.OnboardingStep
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.data.usecase.EncoderProvider
import app.puriyum.core.data.usecase.LearningCopy
import app.puriyum.core.data.usecase.LearningLocation
import app.puriyum.core.data.usecase.TrainingError
import app.puriyum.core.data.usecase.TrainingEvent
import app.puriyum.core.data.usecase.TrainingOutcome
import app.puriyum.core.data.usecase.TrainingProgress
import app.puriyum.core.data.usecase.TrainingStage
import app.puriyum.core.designsystem.components.StageState
import app.puriyum.feature.onboarding.AirplaneModeStatus
import app.puriyum.feature.onboarding.OnboardingConstants
import app.puriyum.feature.onboarding.VoiceModelTrainer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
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
import kotlin.math.roundToInt

/** Display state for one of the four training stages. */
@Immutable
public data class StageRowState(
    val stage: TrainingStage,
    val state: StageState,
    val completedItems: Int = 0,
    val totalItems: Int = 0,
)

/** Immutable UI state for screen 05 (Learning on the phone). */
@Immutable
public data class LearningUiState(
    val percent: Int = 0,
    val activeStage: TrainingStage? = null,
    val stageRows: ImmutableList<StageRowState> = defaultStageRows(),
    val learningLocation: LearningLocation = LearningLocation.THIS_PHONE,
    val isAirplaneModeOn: Boolean = false,
    val totalTakes: Int = 0,
    val totalPhrases: Int = 0,
    val goodCount: Int = 0,
    val weakCount: Int = 0,
    val isRunning: Boolean = false,
    val isDone: Boolean = false,
    val error: TrainingError? = null,
    val notEnoughPhrases: Boolean = false,
)

/** Actions from the Learning screen. */
public sealed interface LearningUiEvent {
    /** Re-run training after an error. */
    public data object Retry : LearningUiEvent

    /** Continue to QuickTest after training finishes. */
    public data object TryTestPhrases : LearningUiEvent

    /** Return to Record to fix weak phrases. */
    public data object FixWeakPhrases : LearningUiEvent

    /** Navigate back. */
    public data object Back : LearningUiEvent
}

/** One-shot effects emitted by [LearningViewModel]. */
public sealed interface LearningUiEffect {
    /** Proceed to QuickTest. */
    public data object NavigateToQuickTest : LearningUiEffect

    /** Return to Record to re-record weak or missing phrases. */
    public data object NavigateToRecord : LearningUiEffect

    /** Return to the previous screen. */
    public data object NavigateBack : LearningUiEffect
}

/** ViewModel for screen 05 (Learning on the phone). */
@HiltViewModel
public class LearningViewModel
    @Inject
    constructor(
        private val trainer: VoiceModelTrainer,
        private val encoderProvider: EncoderProvider,
        private val airplaneModeStatus: AirplaneModeStatus,
        private val phraseRepository: PhraseRepository,
        private val takeRepository: TakeRepository,
        private val settingsRepository: SettingsRepository,
    ) : ViewModel() {
        private var trainingJob: Job? = null

        private val _uiState =
            MutableStateFlow(
                LearningUiState(
                    learningLocation = LearningCopy.locationFor(encoderProvider.currentAccelerator()),
                    isAirplaneModeOn = airplaneModeStatus.isAirplaneModeOn(),
                ),
            )
        public val uiState: StateFlow<LearningUiState> = _uiState.asStateFlow()

        private val _effects = Channel<LearningUiEffect>(Channel.BUFFERED)
        public val effects: Flow<LearningUiEffect> = _effects.receiveAsFlow()

        init {
            startTraining()
        }

        /** Handles a UI event from the Learning screen. */
        public fun onEvent(event: LearningUiEvent) {
            when (event) {
                LearningUiEvent.Retry -> startTraining()
                LearningUiEvent.TryTestPhrases -> _effects.trySend(LearningUiEffect.NavigateToQuickTest)
                LearningUiEvent.FixWeakPhrases -> _effects.trySend(LearningUiEffect.NavigateToRecord)
                LearningUiEvent.Back -> onBack()
            }
        }

        private fun startTraining() {
            trainingJob?.cancel()
            _uiState.update {
                it.copy(
                    percent = 0,
                    activeStage = TrainingStage.LOAD,
                    stageRows = buildStageRows(TrainingStage.LOAD, 0, 0),
                    learningLocation = LearningCopy.locationFor(encoderProvider.currentAccelerator()),
                    isAirplaneModeOn = airplaneModeStatus.isAirplaneModeOn(),
                    isRunning = true,
                    isDone = false,
                    error = null,
                    notEnoughPhrases = false,
                )
            }
            trainingJob =
                viewModelScope.launch {
                    loadCounts()
                    trainer.execute().collect { event ->
                        when (event) {
                            is TrainingEvent.Progress -> applyProgress(event.progress)
                            is TrainingEvent.Completed -> applyOutcome(event.outcome)
                        }
                    }
                }
        }

        private suspend fun loadCounts() {
            val activePhrases = phraseRepository.observeActivePhrases().first()
            val totalTakes = takeRepository.observeTotalCount().first()
            _uiState.update {
                it.copy(totalPhrases = activePhrases.size, totalTakes = totalTakes)
            }
        }

        private fun applyProgress(progress: TrainingProgress) {
            val pct =
                (progress.fraction * OnboardingConstants.PERCENT_MAX)
                    .roundToInt()
                    .coerceIn(0, OnboardingConstants.PERCENT_MAX)
            _uiState.update {
                it.copy(
                    percent = pct,
                    activeStage = progress.stage,
                    stageRows = buildStageRows(progress.stage, progress.completedItems, progress.totalItems),
                )
            }
        }

        private suspend fun applyOutcome(outcome: TrainingOutcome) {
            when (outcome) {
                is TrainingOutcome.Success -> {
                    settingsRepository.setOnboardingStep(OnboardingStep.QUICK_TEST)
                    _uiState.update {
                        it.copy(
                            percent = OnboardingConstants.PERCENT_MAX,
                            activeStage = null,
                            stageRows = completedStageRows(),
                            goodCount = outcome.goodCount,
                            weakCount = outcome.weakCount,
                            totalTakes = outcome.metrics.totalTakes,
                            totalPhrases = outcome.metrics.phraseCount,
                            isRunning = false,
                            isDone = true,
                            error = null,
                        )
                    }
                }

                TrainingOutcome.NotEnoughPhrases -> {
                    _uiState.update {
                        it.copy(isRunning = false, isDone = false, notEnoughPhrases = true)
                    }
                }

                is TrainingOutcome.Failed -> {
                    _uiState.update {
                        it.copy(isRunning = false, isDone = false, error = outcome.reason)
                    }
                }
            }
        }

        private fun onBack() {
            trainingJob?.cancel()
            _effects.trySend(LearningUiEffect.NavigateBack)
        }
    }

private fun defaultStageRows(): ImmutableList<StageRowState> =
    TrainingStage.entries.map { StageRowState(stage = it, state = StageState.PENDING) }.toImmutableList()

private fun completedStageRows(): ImmutableList<StageRowState> =
    TrainingStage.entries.map { StageRowState(stage = it, state = StageState.DONE) }.toImmutableList()

private fun buildStageRows(
    active: TrainingStage,
    completed: Int,
    total: Int,
): ImmutableList<StageRowState> =
    TrainingStage.entries
        .map { stage ->
            val state =
                when {
                    stage.ordinal < active.ordinal -> StageState.DONE
                    stage == active -> StageState.NOW
                    else -> StageState.PENDING
                }
            StageRowState(
                stage = stage,
                state = state,
                completedItems = if (stage == active) completed else 0,
                totalItems = if (stage == active) total else 0,
            )
        }.toImmutableList()
