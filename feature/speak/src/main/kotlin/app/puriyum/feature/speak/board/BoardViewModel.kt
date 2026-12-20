package app.puriyum.feature.speak.board

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.settings.Settings
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.model.Category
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
import app.puriyum.feature.speak.PendingSafetyHolder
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
import javax.inject.Inject

/** Status banner state at the top of the Quick phrase board. */
@Immutable
public sealed interface BoardStatus {
    /** Ready for a tap. */
    public data object Idle : BoardStatus

    /** Currently speaking [phrase]. */
    public data class Saying(
        val phrase: Phrase,
    ) : BoardStatus

    /** Redirecting critical [phrase] to Medicine check. */
    public data class ConfirmFirst(
        val phrase: Phrase,
    ) : BoardStatus

    /** Audio output failed. */
    public data object Error : BoardStatus
}

/** Immutable UI state for Quick phrase board (screen 11). */
@Immutable
public data class BoardUiState(
    val categories: ImmutableList<Category> = persistentListOf(),
    val selectedCategoryId: String = SpeakConstants.CATEGORY_ALL_ID,
    val phrases: ImmutableList<Phrase> = persistentListOf(),
    val status: BoardStatus = BoardStatus.Idle,
    val dwellEnabled: Boolean = false,
    val dwellMs: Int = Settings.DEFAULT_DWELL_MS,
)

/** User intents from the Quick phrase board. */
public sealed interface BoardUiEvent {
    /** Select a category filter chip (`all` or a category id). */
    public data class SelectCategory(
        val categoryId: String,
    ) : BoardUiEvent

    /** Tap a phrase tile with a UI click [origin] (INV-01, INV-02). */
    public data class TapPhrase(
        val phraseId: PhraseId,
        val origin: SelectionOrigin,
    ) : BoardUiEvent
}

/** One-shot effects emitted by [BoardViewModel]. */
public sealed interface BoardUiEffect {
    /** Route a critical phrase through Medicine check (INV-02). */
    public data class NavigateToMedicineCheck(
        val phraseId: PhraseId,
        val source: Source,
    ) : BoardUiEffect

    /** Confirmation haptic tick when a non-critical phrase begins speaking. */
    public data object HapticConfirm : BoardUiEffect
}

/**
 * ViewModel for Quick phrase board (screen 11).
 *
 * Non-critical taps speak immediately using `UserSelection.from(origin, phraseId)` and `Source.BOARD`.
 * Critical taps stage a `PendingSafetyConfirmation` and route to MedicineCheck (INV-02).
 */
@HiltViewModel
public class BoardViewModel
    @Inject
    constructor(
        private val phraseRepository: PhraseRepository,
        private val settingsRepository: SettingsRepository,
        private val speechOutput: SpeechOutput,
        private val authorizer: SelectionAuthorizer,
        private val pendingSafetyHolder: PendingSafetyHolder,
    ) : ViewModel() {
        private var allActivePhrases: List<Phrase> = emptyList()
        private var speakJob: Job? = null

        private val _uiState = MutableStateFlow(BoardUiState())
        public val uiState: StateFlow<BoardUiState> = _uiState.asStateFlow()

        private val _effects = Channel<BoardUiEffect>(Channel.BUFFERED)
        public val effects: Flow<BoardUiEffect> = _effects.receiveAsFlow()

        init {
            viewModelScope.launch { observeCategories() }
            viewModelScope.launch { observePhrases() }
            viewModelScope.launch { observeSettings() }
        }

        /** Handles a UI event from the Quick phrase board. */
        public fun onEvent(event: BoardUiEvent) {
            when (event) {
                is BoardUiEvent.SelectCategory -> selectCategory(event.categoryId)
                is BoardUiEvent.TapPhrase -> tapPhrase(event.phraseId, event.origin)
            }
        }

        private suspend fun observeCategories() {
            phraseRepository.observeCategories().collect { categories ->
                val sorted = categories.sortedBy { it.sortOrder }.toImmutableList()
                _uiState.update { it.copy(categories = sorted) }
            }
        }

        private suspend fun observePhrases() {
            phraseRepository.observeActivePhrases().collect { phrases ->
                allActivePhrases = phrases
                _uiState.update { state ->
                    state.copy(phrases = filterPhrases(allActivePhrases, state.selectedCategoryId))
                }
            }
        }

        private suspend fun observeSettings() {
            settingsRepository.settings.collect { settings ->
                _uiState.update { it.copy(dwellEnabled = settings.dwellEnabled, dwellMs = settings.dwellMs) }
            }
        }

        private fun selectCategory(categoryId: String) {
            _uiState.update {
                it.copy(
                    selectedCategoryId = categoryId,
                    phrases = filterPhrases(allActivePhrases, categoryId),
                )
            }
        }

        private fun filterPhrases(
            phrases: List<Phrase>,
            categoryId: String,
        ): ImmutableList<Phrase> =
            if (categoryId == SpeakConstants.CATEGORY_ALL_ID) {
                phrases
            } else {
                phrases.filter { it.categoryId == categoryId }
            }.toImmutableList()

        private fun tapPhrase(
            phraseId: PhraseId,
            origin: SelectionOrigin,
        ) {
            val phrase = allActivePhrases.firstOrNull { it.id == phraseId } ?: return
            val selection = UserSelection.from(origin, phrase.id)
            when (val auth = authorizer.authorize(selection, phrase, Source.BOARD)) {
                is AuthorizationResult.NeedsSafetyConfirmation -> {
                    pendingSafetyHolder.stage(auth.pending, utteranceId = null)
                    _uiState.update { it.copy(status = BoardStatus.ConfirmFirst(phrase)) }
                    _effects.trySend(BoardUiEffect.NavigateToMedicineCheck(phrase.id, Source.BOARD))
                }

                is AuthorizationResult.Authorized -> {
                    speakPhrase(auth.authorization)
                }
            }
        }

        private fun speakPhrase(authorization: SpeakAuthorization) {
            val phrase = authorization.phrase
            _effects.trySend(BoardUiEffect.HapticConfirm)
            _uiState.update { it.copy(status = BoardStatus.Saying(phrase)) }
            speakJob?.cancel()
            speakJob =
                viewModelScope.launch {
                    speechOutput.speak(authorization).collect { event ->
                        when (event) {
                            SpeechEvent.Started -> {
                                // UI already displays BoardStatus.Saying.
                            }

                            SpeechEvent.Done -> {
                                phraseRepository.incrementUsage(phrase.id)
                                _uiState.update { it.copy(status = BoardStatus.Idle) }
                            }

                            is SpeechEvent.Error -> {
                                _uiState.update { it.copy(status = BoardStatus.Error) }
                            }
                        }
                    }
                }
        }
    }
