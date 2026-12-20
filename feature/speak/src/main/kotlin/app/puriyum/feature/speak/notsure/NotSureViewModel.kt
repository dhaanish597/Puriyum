package app.puriyum.feature.speak.notsure

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.puriyum.core.data.repo.HistoryRepository
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.data.usecase.TeachInboxSaveResult
import app.puriyum.core.model.Candidate
import app.puriyum.core.model.GateDecision
import app.puriyum.core.model.HistoryEvent
import app.puriyum.core.model.Outcome
import app.puriyum.core.model.Source
import app.puriyum.core.ui.navigation.NotSure
import app.puriyum.feature.speak.TeachInboxSaver
import app.puriyum.feature.speak.UtteranceLookup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/** Status of saving the rejected utterance to the caregiver "To teach" inbox. */
public enum class TeachSaveStatus {
    IDLE,
    SAVING,
    SAVED,
    UNAVAILABLE,
}

/** Immutable UI state for Not sure, no guessing (screen 10). */
@Immutable
public data class NotSureUiState(
    val teachSaveStatus: TeachSaveStatus = TeachSaveStatus.IDLE,
    val canSaveToTeach: Boolean = true,
)

/** User intents from the Not sure screen. */
public sealed interface NotSureUiEvent {
    /** Return to Speak to try saying the phrase again. */
    public data object SayAgain : NotSureUiEvent

    /** Open the Quick phrase board to tap a phrase instead. */
    public data object OpenBoard : NotSureUiEvent

    /** Save the rejected utterance to the encrypted "To teach" inbox. */
    public data object TeachLater : NotSureUiEvent

    /** Close the screen and return to Speak without saving or speaking. */
    public data object Back : NotSureUiEvent
}

/** One-shot effects emitted by [NotSureViewModel]. */
public sealed interface NotSureUiEffect {
    /** Navigate to Speak home. */
    public data object NavigateToSpeak : NotSureUiEffect

    /** Navigate to the Quick phrase board. */
    public data object NavigateToBoard : NotSureUiEffect
}

/**
 * ViewModel for Not sure, no guessing (screen 10, INV-03).
 *
 * Logs `STAYED_QUIET` exactly once on entry and never produces audio output.
 */
@HiltViewModel
public class NotSureViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val utteranceLookup: UtteranceLookup,
        private val teachInboxSaver: TeachInboxSaver,
        private val historyRepository: HistoryRepository,
        private val timeSource: TimeSource,
    ) : ViewModel() {
        private val utteranceId: String = savedStateHandle.toRoute<NotSure>().utteranceId
        private var loggedStayedQuiet = false

        private val _uiState = MutableStateFlow(NotSureUiState())
        public val uiState: StateFlow<NotSureUiState> = _uiState.asStateFlow()

        private val _effects = Channel<NotSureUiEffect>(Channel.BUFFERED)
        public val effects: Flow<NotSureUiEffect> = _effects.receiveAsFlow()

        init {
            val utterance = utteranceLookup.get(utteranceId)
            _uiState.update { it.copy(canSaveToTeach = utterance != null) }
            logStayedQuietOnce(
                candidates =
                    utterance
                        ?.result
                        ?.decision
                        ?.let(::extractCandidates)
                        .orEmpty(),
                latencyMs =
                    utterance
                        ?.result
                        ?.latency
                        ?.totalMs
                        ?.toInt(),
            )
        }

        /** Handles a UI event from the Not sure screen. */
        public fun onEvent(event: NotSureUiEvent) {
            when (event) {
                NotSureUiEvent.SayAgain, NotSureUiEvent.Back -> {
                    utteranceLookup.discard(utteranceId)
                    _effects.trySend(NotSureUiEffect.NavigateToSpeak)
                }

                NotSureUiEvent.OpenBoard -> {
                    utteranceLookup.discard(utteranceId)
                    _effects.trySend(NotSureUiEffect.NavigateToBoard)
                }

                NotSureUiEvent.TeachLater -> {
                    saveToTeachInbox()
                }
            }
        }

        private fun logStayedQuietOnce(
            candidates: List<Candidate>,
            latencyMs: Int?,
        ) {
            if (loggedStayedQuiet) return
            loggedStayedQuiet = true
            viewModelScope.launch {
                historyRepository.record(
                    HistoryEvent(
                        id = UUID.randomUUID().toString(),
                        at = timeSource.nowMillis(),
                        phraseId = null,
                        outcome = Outcome.STAYED_QUIET,
                        source = Source.VOICE,
                        candidates = candidates,
                        latencyMs = latencyMs,
                    ),
                )
            }
        }

        private fun extractCandidates(decision: GateDecision): List<Candidate> =
            when (decision) {
                is GateDecision.Confident -> decision.ranked
                is GateDecision.Ambiguous -> decision.options
                is GateDecision.Reject -> decision.ranked
            }

        private fun saveToTeachInbox() {
            val status = _uiState.value.teachSaveStatus
            if (status == TeachSaveStatus.SAVING || status == TeachSaveStatus.SAVED) return
            _uiState.update { it.copy(teachSaveStatus = TeachSaveStatus.SAVING) }
            viewModelScope.launch {
                val result = teachInboxSaver.saveToTeachInbox(utteranceId)
                val nextStatus =
                    if (result is TeachInboxSaveResult.Saved) {
                        TeachSaveStatus.SAVED
                    } else {
                        TeachSaveStatus.UNAVAILABLE
                    }
                _uiState.update {
                    it.copy(
                        teachSaveStatus = nextStatus,
                        canSaveToTeach = nextStatus == TeachSaveStatus.SAVED,
                    )
                }
            }
        }
    }
