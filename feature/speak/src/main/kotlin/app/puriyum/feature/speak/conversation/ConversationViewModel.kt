package app.puriyum.feature.speak.conversation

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
import app.puriyum.core.speech.CaptionAvailability
import app.puriyum.core.speech.CaptionEngine
import app.puriyum.core.speech.CaptionUpdate
import app.puriyum.core.speech.SpeechEvent
import app.puriyum.core.speech.SpeechOutput
import app.puriyum.core.ui.navigation.Conversation
import app.puriyum.feature.speak.SpeakConstants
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
import java.util.UUID
import javax.inject.Inject

/** One message bubble in the Conversation transcript. */
@Immutable
public data class ConversationMessage(
    val id: String,
    val isFromUser: Boolean,
    val textTa: String,
    val textEn: String? = null,
)

/** Immutable UI state for Conversation (screen 09). */
@Immutable
public data class ConversationUiState(
    val primaryPhrase: Phrase? = null,
    val messages: ImmutableList<ConversationMessage> = persistentListOf(),
    val quickReplies: ImmutableList<Phrase> = SpeakConstants.QUICK_REPLIES.toImmutableList(),
    val captionAvailability: CaptionAvailability = CaptionAvailability.CHECKING,
    val isListeningCaptions: Boolean = false,
    val partialCaption: String = "",
    val isSpeaking: Boolean = false,
    val showThemMode: Boolean = false,
    val isRotated: Boolean = false,
    val showCaptionHelp: Boolean = false,
)

/** User intents from the Conversation screen. */
public sealed interface ConversationUiEvent {
    /** Toggle full-screen "Show them" display for the listener across the counter. */
    public data class SetShowThem(
        val visible: Boolean,
    ) : ConversationUiEvent

    /** Rotate the "Show them" text by 180 degrees. */
    public data object ToggleRotate : ConversationUiEvent

    /** Toggle the caption setup help text. */
    public data object ToggleCaptionHelp : ConversationUiEvent

    /** Tap a built-in non-critical quick reply chip (INV-01). */
    public data class TapQuickReply(
        val phraseId: PhraseId,
        val origin: SelectionOrigin,
    ) : ConversationUiEvent

    /** Resume listening for the other person's captions (on lifecycle ON_START). */
    public data object ResumeCaptions : ConversationUiEvent

    /** Pause captions (on lifecycle ON_STOP or leaving the screen). */
    public data object PauseCaptions : ConversationUiEvent

    /** Return to Speak home. */
    public data object SpeakAgain : ConversationUiEvent
}

/** One-shot effects emitted by [ConversationViewModel]. */
public sealed interface ConversationUiEffect {
    /** Return to Speak home. */
    public data object NavigateToSpeak : ConversationUiEffect

    /** Confirmation haptic tick when a quick reply is tapped. */
    public data object HapticConfirm : ConversationUiEffect
}

/**
 * ViewModel for Conversation (screen 09, source of truth 16).
 *
 * Arbitrates the microphone so live captions always stop while Puriyum speaks a quick reply or
 * when the screen leaves the foreground.
 */
@HiltViewModel
public class ConversationViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val phraseRepository: PhraseRepository,
        private val captionEngine: CaptionEngine,
        private val speechOutput: SpeechOutput,
        private val authorizer: SelectionAuthorizer,
    ) : ViewModel() {
        private val phraseId = PhraseId(savedStateHandle.toRoute<Conversation>().phraseId)
        private var captionJob: Job? = null
        private var speakJob: Job? = null
        private var isForeground = false

        private val _uiState = MutableStateFlow(ConversationUiState())
        public val uiState: StateFlow<ConversationUiState> = _uiState.asStateFlow()

        private val _effects = Channel<ConversationUiEffect>(Channel.BUFFERED)
        public val effects: Flow<ConversationUiEffect> = _effects.receiveAsFlow()

        init {
            viewModelScope.launch { loadPrimaryPhrase() }
            viewModelScope.launch { observeCaptionAvailability() }
        }

        /** Handles a UI event from the Conversation screen. */
        public fun onEvent(event: ConversationUiEvent) {
            when (event) {
                is ConversationUiEvent.SetShowThem -> {
                    _uiState.update { it.copy(showThemMode = event.visible, isRotated = false) }
                }

                ConversationUiEvent.ToggleRotate -> {
                    _uiState.update { it.copy(isRotated = !it.isRotated) }
                }

                ConversationUiEvent.ToggleCaptionHelp -> {
                    handleToggleCaptionHelp()
                }

                is ConversationUiEvent.TapQuickReply -> {
                    speakQuickReply(event.phraseId, event.origin)
                }

                ConversationUiEvent.ResumeCaptions -> {
                    isForeground = true
                    startCaptionsIfAllowed()
                }

                ConversationUiEvent.PauseCaptions -> {
                    isForeground = false
                    stopCaptions()
                }

                ConversationUiEvent.SpeakAgain -> {
                    isForeground = false
                    stopCaptions()
                    _effects.trySend(ConversationUiEffect.NavigateToSpeak)
                }
            }
        }

        override fun onCleared() {
            stopCaptions()
            super.onCleared()
        }

        private suspend fun loadPrimaryPhrase() {
            val phrase = phraseRepository.get(phraseId) ?: return
            val firstBubble =
                ConversationMessage(
                    id = UUID.randomUUID().toString(),
                    isFromUser = true,
                    textTa = phrase.textTa,
                    textEn = phrase.textEn,
                )
            _uiState.update { it.copy(primaryPhrase = phrase, messages = persistentListOf(firstBubble)) }
        }

        private suspend fun observeCaptionAvailability() {
            captionEngine.availability.collect { availability ->
                _uiState.update { it.copy(captionAvailability = availability) }
                if (availability == CaptionAvailability.READY && isForeground && !_uiState.value.isSpeaking) {
                    startCaptionsIfAllowed()
                } else if (availability != CaptionAvailability.READY) {
                    stopCaptions()
                }
            }
        }

        private fun handleToggleCaptionHelp() {
            val show = !_uiState.value.showCaptionHelp
            _uiState.update { it.copy(showCaptionHelp = show) }
            if (show && _uiState.value.captionAvailability == CaptionAvailability.MODEL_MISSING) {
                viewModelScope.launch { captionEngine.triggerModelDownload() }
            }
        }

        private fun startCaptionsIfAllowed() {
            val state = _uiState.value
            if (!isForeground || state.isSpeaking || state.captionAvailability != CaptionAvailability.READY) {
                return
            }
            if (captionJob?.isActive == true) return
            captionJob =
                viewModelScope.launch {
                    captionEngine.start(SpeakConstants.TAMIL_LOCALE).collect { update ->
                        handleCaptionUpdate(update)
                    }
                }
        }

        private fun stopCaptions() {
            captionJob?.cancel()
            captionJob = null
            captionEngine.stop()
            _uiState.update { it.copy(isListeningCaptions = false, partialCaption = "") }
        }

        private fun handleCaptionUpdate(update: CaptionUpdate) {
            when (update) {
                CaptionUpdate.Listening -> {
                    _uiState.update { it.copy(isListeningCaptions = true) }
                }

                is CaptionUpdate.Partial -> {
                    _uiState.update { it.copy(isListeningCaptions = true, partialCaption = update.text) }
                }

                is CaptionUpdate.Final -> {
                    if (update.text.isNotBlank()) {
                        appendMessage(
                            ConversationMessage(
                                id = UUID.randomUUID().toString(),
                                isFromUser = false,
                                textTa = update.text.trim(),
                            ),
                        )
                    }
                    _uiState.update { it.copy(partialCaption = "") }
                }

                is CaptionUpdate.Error -> {
                    _uiState.update { it.copy(isListeningCaptions = false, partialCaption = "") }
                }
            }
        }

        private fun speakQuickReply(
            replyId: PhraseId,
            origin: SelectionOrigin,
        ) {
            val phrase = SpeakConstants.QUICK_REPLIES.firstOrNull { it.id == replyId } ?: return
            val selection = UserSelection.from(origin, phrase.id)
            val result = authorizer.authorize(selection, phrase, Source.QUICK_REPLY)
            if (result !is AuthorizationResult.Authorized) return
            speakQuickReplyAuthorized(result.authorization)
        }

        private fun speakQuickReplyAuthorized(authorization: SpeakAuthorization) {
            val phrase = authorization.phrase
            _effects.trySend(ConversationUiEffect.HapticConfirm)
            stopCaptions()
            appendMessage(
                ConversationMessage(
                    id = UUID.randomUUID().toString(),
                    isFromUser = true,
                    textTa = phrase.textTa,
                    textEn = phrase.textEn,
                ),
            )
            _uiState.update { it.copy(isSpeaking = true) }
            speakJob?.cancel()
            speakJob =
                viewModelScope.launch {
                    speechOutput.speak(authorization).collect { event ->
                        if (event is SpeechEvent.Done || event is SpeechEvent.Error) {
                            _uiState.update { it.copy(isSpeaking = false) }
                            startCaptionsIfAllowed()
                        }
                    }
                }
        }

        private fun appendMessage(message: ConversationMessage) {
            _uiState.update { it.copy(messages = (it.messages + message).toImmutableList()) }
        }
    }
