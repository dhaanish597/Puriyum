package app.puriyum.feature.care.history

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.puriyum.core.data.repo.HistoryRepository
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.model.HistoryEvent
import app.puriyum.core.model.Outcome
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.SelectionOrigin
import app.puriyum.core.model.Source
import app.puriyum.core.recognition.AuthorizationResult
import app.puriyum.core.recognition.SelectionAuthorizer
import app.puriyum.core.recognition.UserSelection
import app.puriyum.core.speech.SpeechEvent
import app.puriyum.core.speech.SpeechOutput
import app.puriyum.feature.care.CareConstants
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** One row in the day-grouped history list. */
@Immutable
public data class HistoryRowItem(
    val id: String,
    val atMillis: Long,
    val phraseId: PhraseId?,
    val textTa: String?,
    val textEn: String?,
    val outcome: Outcome,
) {
    /** True when the row represents a phrase that can be replayed. */
    val canReplay: Boolean get() = phraseId != null
}

/** A group of history rows belonging to a single local calendar day. */
@Immutable
public data class HistoryDayGroup(
    val day: LocalDate,
    val rows: ImmutableList<HistoryRowItem>,
)

/** Immutable UI state for screen 13 (`HistoryScreen`). */
@Immutable
public data class HistoryUiState(
    val autoDeleteEnabled: Boolean = true,
    val groups: ImmutableList<HistoryDayGroup> = persistentListOf(),
    val today: LocalDate = LocalDate.now(),
    val selectedRow: HistoryRowItem? = null,
    val speakingText: String? = null,
    val speakError: Boolean = false,
)

/** One-shot navigation effects emitted by [HistoryViewModel]. */
public sealed interface HistoryEffect {
    /** Critical phrase must pass Medicine check before speaking (INV-02). */
    public data class OpenMedicineCheck(
        val phraseId: PhraseId,
        val source: Source,
    ) : HistoryEffect
}

/**
 * Loads day-grouped history events, manages the 30-day auto-delete toggle, and routes history replay
 * strictly through [SelectionAuthorizer] (INV-01, INV-02).
 */
@HiltViewModel
public class HistoryViewModel
    @Inject
    constructor(
        private val historyRepository: HistoryRepository,
        private val phraseRepository: PhraseRepository,
        private val settingsRepository: SettingsRepository,
        private val selectionAuthorizer: SelectionAuthorizer,
        private val speechOutput: SpeechOutput,
        private val timeSource: TimeSource,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(HistoryUiState(today = currentLocalDate()))
        public val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<HistoryEffect>(extraBufferCapacity = 1)
        public val effects: SharedFlow<HistoryEffect> = _effects.asSharedFlow()

        private var phrasesById: Map<PhraseId, Phrase> = emptyMap()
        private var speakJob: Job? = null

        init {
            observeHistory()
        }

        private fun observeHistory() {
            val now = timeSource.nowMillis()
            val fromMillis = now - CareConstants.HISTORY_RETENTION_DAYS * CareConstants.MILLIS_PER_DAY
            val toMillis = now + CareConstants.MILLIS_PER_DAY
            viewModelScope.launch {
                combine(
                    historyRepository.observeBetween(fromMillis, toMillis),
                    phraseRepository.observePhrases(),
                    settingsRepository.settings,
                ) { events, phrases, settings ->
                    phrasesById = phrases.associateBy { it.id }
                    Triple(groupEvents(events, phrasesById), settings.historyAutoDelete, currentLocalDate())
                }.collect { (groups, autoDelete, today) ->
                    _uiState.update {
                        it.copy(groups = groups, autoDeleteEnabled = autoDelete, today = today)
                    }
                }
            }
        }

        /** Updates the 30-day auto-delete history toggle. */
        public fun onAutoDeleteChange(enabled: Boolean) {
            viewModelScope.launch { settingsRepository.setHistoryAutoDelete(enabled) }
        }

        /** Selects a history row to show the replay prompt, if it references a phrase. */
        public fun onRowClicked(row: HistoryRowItem) {
            if (!row.canReplay) return
            _uiState.update { it.copy(selectedRow = row, speakError = false) }
        }

        /** Dismisses the replay sheet/dialog. */
        public fun onDismissReplay() {
            _uiState.update { it.copy(selectedRow = null) }
        }

        /**
         * Handles "Say it again" using an explicit UI click proof [origin] (INV-01, INV-02).
         * Critical phrases route to `MedicineCheck(phraseId, Source.HISTORY)`.
         */
        public fun onReplaySelected(
            row: HistoryRowItem,
            origin: SelectionOrigin,
        ) {
            val phraseId = row.phraseId ?: return
            _uiState.update { it.copy(selectedRow = null, speakError = false) }
            viewModelScope.launch {
                val phrase = phrasesById[phraseId] ?: phraseRepository.get(phraseId) ?: return@launch
                val selection = UserSelection.from(origin, phrase.id)
                when (val auth = selectionAuthorizer.authorize(selection, phrase, Source.HISTORY)) {
                    is AuthorizationResult.NeedsSafetyConfirmation -> {
                        _effects.emit(HistoryEffect.OpenMedicineCheck(phrase.id, Source.HISTORY))
                    }

                    is AuthorizationResult.Authorized -> {
                        speakAuthorized(auth, phrase)
                    }
                }
            }
        }

        private fun speakAuthorized(
            auth: AuthorizationResult.Authorized,
            phrase: Phrase,
        ) {
            speakJob?.cancel()
            speakJob =
                viewModelScope.launch {
                    speechOutput.speak(auth.authorization).collect { event ->
                        when (event) {
                            SpeechEvent.Started -> {
                                _uiState.update { it.copy(speakingText = phrase.textTa, speakError = false) }
                            }

                            SpeechEvent.Done -> {
                                _uiState.update { it.copy(speakingText = null) }
                            }

                            is SpeechEvent.Error -> {
                                _uiState.update { it.copy(speakingText = null, speakError = true) }
                            }
                        }
                    }
                }
        }

        private fun groupEvents(
            events: List<HistoryEvent>,
            phrases: Map<PhraseId, Phrase>,
        ): ImmutableList<HistoryDayGroup> {
            val zone = ZoneId.systemDefault()
            return events
                .sortedByDescending { it.at }
                .groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }
                .entries
                .sortedByDescending { it.key }
                .map { (day, dayEvents) ->
                    val rows =
                        dayEvents.map { event ->
                            val phrase = event.phraseId?.let { phrases[it] }
                            HistoryRowItem(
                                id = event.id,
                                atMillis = event.at,
                                phraseId = event.phraseId,
                                textTa = phrase?.textTa,
                                textEn = phrase?.textEn,
                                outcome = event.outcome,
                            )
                        }
                    HistoryDayGroup(day = day, rows = rows.toImmutableList())
                }.toImmutableList()
        }

        private fun currentLocalDate(): LocalDate =
            Instant.ofEpochMilli(timeSource.nowMillis()).atZone(ZoneId.systemDefault()).toLocalDate()
    }
