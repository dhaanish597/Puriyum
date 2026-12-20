package app.puriyum.feature.speak.medicinecheck

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.SelectionOrigin
import app.puriyum.core.model.Source
import app.puriyum.core.recognition.AuthorizationResult
import app.puriyum.core.recognition.SelectionAuthorizer
import app.puriyum.core.recognition.SpeakAuthorization
import app.puriyum.core.recognition.UserSelection
import app.puriyum.core.recognition.UserTap
import app.puriyum.core.speech.SpeechEvent
import app.puriyum.core.speech.SpeechOutput
import app.puriyum.core.ui.navigation.MedicineCheck
import app.puriyum.feature.speak.ConfirmedUtteranceLearner
import app.puriyum.feature.speak.PendingSafetyHolder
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
import javax.inject.Inject

/** Immutable UI state for Medicine check (screen 08). */
@Immutable
public data class MedicineCheckUiState(
    val phrase: Phrase? = null,
    val source: Source = Source.VOICE,
    val isLoading: Boolean = true,
)

/** User intents from the Medicine check screen. */
public sealed interface MedicineCheckUiEvent {
    /** User tapped "Yes, say it"; upgrades the pending check with a UI [origin] (INV-01, INV-02). */
    public data class Confirm(
        val origin: SelectionOrigin,
    ) : MedicineCheckUiEvent

    /** User tapped "No, go back" or system back; discards pending check and never speaks. */
    public data object Decline : MedicineCheckUiEvent
}

/** One-shot effects emitted by [MedicineCheckViewModel]. */
public sealed interface MedicineCheckUiEffect {
    /** Play confirmation haptic feedback when the user approves speaking. */
    public data object HapticConfirm : MedicineCheckUiEffect

    /** Proceed to Conversation after confirming a voice-initiated phrase. */
    public data class NavigateToConversation(
        val phraseId: PhraseId,
    ) : MedicineCheckUiEffect

    /** Return to the previous screen (Board, History, or Speak). */
    public data object NavigateBack : MedicineCheckUiEffect
}

/**
 * ViewModel for Medicine check (screen 08, INV-02).
 *
 * Audio is produced only after [MedicineCheckUiEvent.Confirm] with a UI `ClickEvent`. Declining or
 * backing out clears any staged confirmation and utterance without ever calling [SpeechOutput.speak].
 */
@HiltViewModel
public class MedicineCheckViewModel
    @Inject
    @Suppress("LongParameterList")
    constructor(
        savedStateHandle: SavedStateHandle,
        private val pendingSafetyHolder: PendingSafetyHolder,
        private val phraseRepository: PhraseRepository,
        private val utteranceLookup: UtteranceLookup,
        private val learner: ConfirmedUtteranceLearner,
        private val speechOutput: SpeechOutput,
        private val authorizer: SelectionAuthorizer,
    ) : ViewModel() {
        private val route = savedStateHandle.toRoute<MedicineCheck>()
        private val phraseId = PhraseId(route.phraseId)
        private val source = route.source
        private var resolved = false

        private val _uiState = MutableStateFlow(MedicineCheckUiState(source = source))
        public val uiState: StateFlow<MedicineCheckUiState> = _uiState.asStateFlow()

        private val _effects = Channel<MedicineCheckUiEffect>(Channel.BUFFERED)
        public val effects: Flow<MedicineCheckUiEffect> = _effects.receiveAsFlow()

        init {
            viewModelScope.launch { loadPhrase() }
        }

        /** Handles a UI event from the Medicine check screen. */
        public fun onEvent(event: MedicineCheckUiEvent) {
            when (event) {
                is MedicineCheckUiEvent.Confirm -> confirm(event.origin)
                MedicineCheckUiEvent.Decline -> decline()
            }
        }

        private suspend fun loadPhrase() {
            val staged = pendingSafetyHolder.peek(phraseId, source)
            val phrase = staged?.confirmation?.phrase ?: phraseRepository.get(phraseId)
            _uiState.update { it.copy(phrase = phrase, isLoading = false) }
        }

        private fun confirm(origin: SelectionOrigin) {
            if (resolved) return
            val phrase = _uiState.value.phrase ?: return
            val tap = UserTap.from(origin)
            val staged = pendingSafetyHolder.consume(phraseId, source)
            val authorization = buildAuthorization(staged?.confirmation, phrase, origin, tap)
            resolved = true
            _effects.trySend(MedicineCheckUiEffect.HapticConfirm)
            speakAndRecord(authorization, staged?.utteranceId)
            val navigation =
                if (source == Source.VOICE) {
                    MedicineCheckUiEffect.NavigateToConversation(phrase.id)
                } else {
                    MedicineCheckUiEffect.NavigateBack
                }
            _effects.trySend(navigation)
        }

        private fun buildAuthorization(
            pending: app.puriyum.core.recognition.PendingSafetyConfirmation?,
            phrase: Phrase,
            origin: SelectionOrigin,
            tap: UserTap,
        ): SpeakAuthorization {
            if (pending != null) {
                return pending.confirm(tap)
            }
            val selection = UserSelection.from(origin, phrase.id)
            return when (val result = authorizer.authorize(selection, phrase, source)) {
                is AuthorizationResult.NeedsSafetyConfirmation -> result.pending.confirm(tap)
                is AuthorizationResult.Authorized -> result.authorization
            }
        }

        private fun speakAndRecord(
            authorization: SpeakAuthorization,
            utteranceId: String?,
        ) {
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
        }

        private fun decline() {
            if (resolved) return
            resolved = true
            val staged = pendingSafetyHolder.consume(phraseId, source)
            staged?.utteranceId?.let { utteranceLookup.discard(it) }
            _effects.trySend(MedicineCheckUiEffect.NavigateBack)
        }
    }
