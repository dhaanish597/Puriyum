package app.puriyum.feature.speak.didyoumean

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.puriyum.core.data.repo.HistoryRepository
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.model.Candidate
import app.puriyum.core.model.GateDecision
import app.puriyum.core.model.HistoryEvent
import app.puriyum.core.model.MatchStrength
import app.puriyum.core.model.Outcome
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
import app.puriyum.core.ui.navigation.DidYouMean
import app.puriyum.feature.speak.ConfirmedUtteranceLearner
import app.puriyum.feature.speak.PendingSafetyHolder
import app.puriyum.feature.speak.SpeakConstants
import app.puriyum.feature.speak.UtteranceLookup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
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

/** One selectable candidate card shown on Did you mean? (screen 07). */
@Immutable
public data class CandidateOption(
    val phrase: Phrase,
    val probability: Float,
    val strength: MatchStrength,
)

/** Immutable UI state for Did you mean? (screen 07). */
@Immutable
public data class DidYouMeanUiState(
    val options: ImmutableList<CandidateOption> = persistentListOf(),
    val selectedPhraseId: PhraseId? = null,
    val isLoading: Boolean = true,
) {
    /** True only after the user explicitly selects one candidate card. */
    public val canSayIt: Boolean get() = selectedPhraseId != null
}

/** User intents from the Did you mean? screen. */
public sealed interface DidYouMeanUiEvent {
    /** Selects a candidate card so "Say it" becomes enabled. */
    public data class SelectCandidate(
        val phraseId: PhraseId,
    ) : DidYouMeanUiEvent

    /** Confirms the selected candidate from a UI click handler (INV-01, INV-02). */
    public data class SaySelected(
        val origin: SelectionOrigin,
    ) : DidYouMeanUiEvent

    /** Declines all candidates, logs `STAYED_QUIET`, and returns to Speak. */
    public data object NoneOfThese : DidYouMeanUiEvent

    /** Discards the pending utterance and navigates back without speaking. */
    public data object Back : DidYouMeanUiEvent
}

/** One-shot effects emitted by [DidYouMeanViewModel]. */
public sealed interface DidYouMeanUiEffect {
    /** Route a critical phrase through Medicine check (INV-02). */
    public data class NavigateToMedicineCheck(
        val phraseId: PhraseId,
        val source: Source,
    ) : DidYouMeanUiEffect

    /** Open Conversation after speaking a non-critical phrase. */
    public data class NavigateToConversation(
        val phraseId: PhraseId,
    ) : DidYouMeanUiEffect

    /** Return to Speak home (nothing spoken). */
    public data object NavigateToSpeak : DidYouMeanUiEffect

    /** Play confirmation haptic feedback when speech begins. */
    public data object HapticConfirm : DidYouMeanUiEffect
}

/**
 * ViewModel for Did you mean? (screen 07).
 *
 * Requires an explicit candidate selection before enabling "Say it", routes critical phrases
 * through MedicineCheck (INV-02), and stays silent on "None of these" or system back (INV-01, INV-03).
 */
@HiltViewModel
public class DidYouMeanViewModel
    @Inject
    @Suppress("LongParameterList")
    constructor(
        savedStateHandle: SavedStateHandle,
        private val utteranceLookup: UtteranceLookup,
        private val phraseRepository: PhraseRepository,
        private val historyRepository: HistoryRepository,
        private val learner: ConfirmedUtteranceLearner,
        private val speechOutput: SpeechOutput,
        private val authorizer: SelectionAuthorizer,
        private val pendingSafetyHolder: PendingSafetyHolder,
        private val timeSource: TimeSource,
    ) : ViewModel() {
        private val utteranceId: String = savedStateHandle.toRoute<DidYouMean>().utteranceId
        private var rawCandidates: List<Candidate> = emptyList()
        private var latencyMs: Int? = null
        private var handled = false

        private val _uiState = MutableStateFlow(DidYouMeanUiState())
        public val uiState: StateFlow<DidYouMeanUiState> = _uiState.asStateFlow()

        private val _effects = Channel<DidYouMeanUiEffect>(Channel.BUFFERED)
        public val effects: Flow<DidYouMeanUiEffect> = _effects.receiveAsFlow()

        init {
            viewModelScope.launch { loadCandidates() }
        }

        /** Handles a UI event from the Did you mean? screen. */
        public fun onEvent(event: DidYouMeanUiEvent) {
            when (event) {
                is DidYouMeanUiEvent.SelectCandidate -> {
                    _uiState.update { it.copy(selectedPhraseId = event.phraseId) }
                }

                is DidYouMeanUiEvent.SaySelected -> {
                    saySelected(event.origin)
                }

                DidYouMeanUiEvent.NoneOfThese -> {
                    onNoneOfThese()
                }

                DidYouMeanUiEvent.Back -> {
                    onBack()
                }
            }
        }

        private suspend fun loadCandidates() {
            val utterance = utteranceLookup.get(utteranceId)
            val candidates =
                utterance
                    ?.result
                    ?.let { decided ->
                        latencyMs = decided.latency.totalMs.toInt()
                        extractCandidates(decided.decision)
                    }.orEmpty()
            rawCandidates = candidates
            val options =
                candidates.mapNotNull { candidate ->
                    phraseRepository.get(candidate.phraseId)?.let { phrase ->
                        CandidateOption(
                            phrase = phrase,
                            probability = candidate.probability,
                            strength = MatchStrength.of(candidate.probability),
                        )
                    }
                }
            _uiState.update { it.copy(options = options.toImmutableList(), isLoading = false) }
        }

        private fun extractCandidates(decision: GateDecision): List<Candidate> =
            when (decision) {
                is GateDecision.Confident -> decision.ranked.take(SpeakConstants.MAX_CANDIDATES)
                is GateDecision.Ambiguous -> decision.options.take(SpeakConstants.MAX_CANDIDATES)
                is GateDecision.Reject -> decision.ranked.take(SpeakConstants.MAX_CANDIDATES)
            }

        private fun saySelected(origin: SelectionOrigin) {
            if (handled) return
            val selectedId = _uiState.value.selectedPhraseId ?: return
            val phrase =
                _uiState.value.options
                    .firstOrNull { it.phrase.id == selectedId }
                    ?.phrase ?: return
            handled = true
            val selection = UserSelection.from(origin, phrase.id)
            when (val result = authorizer.authorize(selection, phrase, Source.VOICE)) {
                is AuthorizationResult.NeedsSafetyConfirmation -> {
                    pendingSafetyHolder.stage(result.pending, utteranceId)
                    _effects.trySend(DidYouMeanUiEffect.NavigateToMedicineCheck(phrase.id, Source.VOICE))
                }

                is AuthorizationResult.Authorized -> {
                    speakConfirmed(result.authorization)
                }
            }
        }

        private fun speakConfirmed(authorization: SpeakAuthorization) {
            _effects.trySend(DidYouMeanUiEffect.HapticConfirm)
            viewModelScope.launch {
                learner.confirm(utteranceId, authorization.phrase.id)
                speechOutput.speak(authorization).collect { event ->
                    if (event is SpeechEvent.Done) {
                        phraseRepository.incrementUsage(authorization.phrase.id)
                    }
                }
            }
            _effects.trySend(DidYouMeanUiEffect.NavigateToConversation(authorization.phrase.id))
        }

        private fun onNoneOfThese() {
            if (handled) return
            handled = true
            utteranceLookup.discard(utteranceId)
            viewModelScope.launch {
                historyRepository.record(
                    HistoryEvent(
                        id = UUID.randomUUID().toString(),
                        at = timeSource.nowMillis(),
                        phraseId = null,
                        outcome = Outcome.STAYED_QUIET,
                        source = Source.VOICE,
                        candidates = rawCandidates,
                        latencyMs = latencyMs,
                    ),
                )
                _effects.send(DidYouMeanUiEffect.NavigateToSpeak)
            }
        }

        private fun onBack() {
            if (handled) return
            handled = true
            utteranceLookup.discard(utteranceId)
            _effects.trySend(DidYouMeanUiEffect.NavigateToSpeak)
        }
    }
