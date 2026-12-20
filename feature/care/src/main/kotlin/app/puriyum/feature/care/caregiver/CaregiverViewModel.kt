package app.puriyum.feature.care.caregiver

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.puriyum.core.data.repo.HistoryRepository
import app.puriyum.core.data.repo.PhraseQualityRepository
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.repo.ProfileRepository
import app.puriyum.core.data.repo.TeachInboxItem
import app.puriyum.core.data.repo.TeachInboxRepository
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.data.settings.Settings
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseQuality
import app.puriyum.core.model.PhraseQualityStatus
import app.puriyum.core.model.VoiceOutput
import app.puriyum.core.model.WeakReason
import app.puriyum.feature.care.BundleExportOutcome
import app.puriyum.feature.care.CareConstants
import app.puriyum.feature.care.DeviceInfoProvider
import app.puriyum.feature.care.ModelBundleExporter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** A phrase flagged as needing practice, with its resolved reason for display. */
@Immutable
public data class WeakPhraseItem(
    val phraseId: PhraseId,
    val textTa: String,
    val textEn: String,
    val reason: WeakReason,
    val confusedWithLabel: String? = null,
)

/** State of the encrypted `.puriyum` bundle export card/dialog. */
@Immutable
public sealed interface ExportUiState {
    /** Idle. */
    public data object Idle : ExportUiState

    /** Export in progress. */
    public data object Exporting : ExportUiState

    /** Export succeeded and is ready to share with [pairingCode]. */
    public data class Ready(
        val filePath: String,
        val fileName: String,
        val pairingCode: String,
    ) : ExportUiState

    /** No phrases exist to export. */
    public data object Empty : ExportUiState

    /** Encryption or file creation failed. */
    public data object Failed : ExportUiState
}

/** Immutable UI state for screen 12 (`CaregiverScreen`). */
@Immutable
public data class CaregiverUiState(
    val displayName: String? = null,
    val learnedCount: Int = 0,
    val goodCount: Int = 0,
    val weakCount: Int = 0,
    val weakPhrases: ImmutableList<WeakPhraseItem> = persistentListOf(),
    val weekCounts: ImmutableList<Int> = persistentListOf(0, 0, 0, 0, 0, 0, 0),
    val weekDayOfWeeks: ImmutableList<DayOfWeek> = persistentListOf(),
    val inboxItems: ImmutableList<TeachInboxItem> = persistentListOf(),
    val settings: Settings = Settings(),
    val showNnapiSetting: Boolean = false,
    val exportState: ExportUiState = ExportUiState.Idle,
) {
    /** Total spoken phrases across the last 7 days. */
    val weekTotal: Int get() = weekCounts.sum()
}

/**
 * Loads real phrase stats, weak phrase reasons, 7-day spoken counts, teach inbox items, settings,
 * and encrypted export orchestration for screen 12 (`CaregiverScreen`).
 */
@HiltViewModel
@Suppress("LongParameterList")
public class CaregiverViewModel
    @Inject
    constructor(
        private val profileRepository: ProfileRepository,
        private val phraseRepository: PhraseRepository,
        private val phraseQualityRepository: PhraseQualityRepository,
        private val historyRepository: HistoryRepository,
        private val teachInboxRepository: TeachInboxRepository,
        private val settingsRepository: SettingsRepository,
        private val bundleExporter: ModelBundleExporter,
        private val deviceInfoProvider: DeviceInfoProvider,
        private val timeSource: TimeSource,
    ) : ViewModel() {
        private val _uiState =
            MutableStateFlow(
                CaregiverUiState(showNnapiSetting = deviceInfoProvider.get().supportsNnapiOptIn),
            )
        public val uiState: StateFlow<CaregiverUiState> = _uiState.asStateFlow()

        init {
            observeCareData()
            loadWeeklyChart()
        }

        private fun observeCareData() {
            viewModelScope.launch {
                combine(
                    profileRepository.observe(),
                    phraseRepository.observeActivePhrases(),
                    phraseQualityRepository.observeAll(),
                    teachInboxRepository.observeAll(),
                    settingsRepository.settings,
                ) { profile, activePhrases, qualities, inbox, settings ->
                    buildState(
                        displayName = profile?.displayName,
                        activePhrases = activePhrases,
                        qualities = qualities,
                        inbox = inbox,
                        settings = settings,
                    )
                }.collect { snapshot ->
                    _uiState.update { current ->
                        snapshot.copy(
                            weekCounts = current.weekCounts,
                            weekDayOfWeeks = current.weekDayOfWeeks,
                            exportState = current.exportState,
                            showNnapiSetting = current.showNnapiSetting,
                        )
                    }
                }
            }
        }

        /** Recomputes the 7-day spoken counts from `HistoryRepository`. */
        public fun refreshWeeklyChart() {
            loadWeeklyChart()
        }

        private fun loadWeeklyChart() {
            viewModelScope.launch {
                val zone = ZoneId.systemDefault()
                val today = Instant.ofEpochMilli(timeSource.nowMillis()).atZone(zone).toLocalDate()
                val firstDay = today.minusDays((CareConstants.WEEK_DAYS - 1).toLong())
                val fromMillis = firstDay.atStartOfDay(zone).toInstant().toEpochMilli()
                val toMillis =
                    today
                        .plusDays(1L)
                        .atStartOfDay(zone)
                        .toInstant()
                        .toEpochMilli()
                val timestamps = historyRepository.spokenTimesBetween(fromMillis, toMillis)
                val (counts, days) = bucketByDay(timestamps, firstDay, zone)
                _uiState.update {
                    it.copy(
                        weekCounts = counts.toImmutableList(),
                        weekDayOfWeeks = days.toImmutableList(),
                    )
                }
            }
        }

        /** Updates the TTS speech rate (clamped by repository to 0.7..1.2). */
        public fun onSpeechRateChange(rate: Float) {
            viewModelScope.launch { settingsRepository.setSpeechRate(rate) }
        }

        /** Updates the preferred voice output (`TAMIL_TTS` or `FAMILY_VOICE`). */
        public fun onVoiceOutputChange(output: VoiceOutput) {
            viewModelScope.launch { settingsRepository.setVoiceOutput(output) }
        }

        /** Toggles dwell-to-select accessibility mode. */
        public fun onDwellEnabledChange(enabled: Boolean) {
            viewModelScope.launch { settingsRepository.setDwellEnabled(enabled) }
        }

        /** Updates dwell delay in milliseconds (clamped by repository to 600..1500). */
        public fun onDwellMsChange(millis: Int) {
            viewModelScope.launch { settingsRepository.setDwellMs(millis) }
        }

        /** Toggles automatic 30-day history deletion. */
        public fun onHistoryAutoDeleteChange(enabled: Boolean) {
            viewModelScope.launch { settingsRepository.setHistoryAutoDelete(enabled) }
        }

        /** Toggles optional NNAPI usage on Android 15+ (API 35+). */
        public fun onNnapiAllowedChange(allowed: Boolean) {
            if (!deviceInfoProvider.get().supportsNnapiOptIn) return
            viewModelScope.launch { settingsRepository.setNnapiAllowed(allowed) }
        }

        /** Deletes one recording from the teach inbox. */
        public fun onDeleteInboxItem(id: String) {
            viewModelScope.launch { teachInboxRepository.delete(id) }
        }

        /** Exports the encrypted `.puriyum` bundle into `cacheDir/exports/` and reveals a pairing code. */
        public fun onExportModel() {
            if (_uiState.value.exportState is ExportUiState.Exporting) return
            _uiState.update { it.copy(exportState = ExportUiState.Exporting) }
            viewModelScope.launch {
                val next =
                    when (val result = bundleExporter.export()) {
                        is BundleExportOutcome.Exported -> {
                            ExportUiState.Ready(result.filePath, result.fileName, result.pairingCode)
                        }

                        BundleExportOutcome.Empty -> {
                            ExportUiState.Empty
                        }

                        BundleExportOutcome.Failed -> {
                            ExportUiState.Failed
                        }
                    }
                _uiState.update { it.copy(exportState = next) }
            }
        }

        /** Dismisses the export status/code dialog. */
        public fun onDismissExport() {
            _uiState.update { it.copy(exportState = ExportUiState.Idle) }
        }

        private fun buildState(
            displayName: String?,
            activePhrases: List<Phrase>,
            qualities: List<PhraseQuality>,
            inbox: List<TeachInboxItem>,
            settings: Settings,
        ): CaregiverUiState {
            val phraseById = activePhrases.associateBy { it.id }
            val activeQualities = qualities.filter { phraseById.containsKey(it.phraseId) }
            val goodCount = activeQualities.count { it.status == PhraseQualityStatus.GOOD }
            val weakItems =
                activeQualities
                    .filter { it.status == PhraseQualityStatus.WEAK }
                    .mapNotNull { quality -> toWeakItem(quality, phraseById) }
            return CaregiverUiState(
                displayName = displayName?.takeIf { it.isNotBlank() },
                learnedCount = activePhrases.size,
                goodCount = goodCount,
                weakCount = weakItems.size,
                weakPhrases = weakItems.toImmutableList(),
                inboxItems = inbox.toImmutableList(),
                settings = settings,
            )
        }

        private fun toWeakItem(
            quality: PhraseQuality,
            phraseById: Map<PhraseId, Phrase>,
        ): WeakPhraseItem? {
            val phrase = phraseById[quality.phraseId] ?: return null
            val reason = quality.reason ?: WeakReason.LowMargin
            val confusedLabel =
                if (reason is WeakReason.ConfusedWith) {
                    phraseById[reason.other]?.textEn?.ifBlank { phraseById[reason.other]?.textTa }
                        ?: reason.other.value
                } else {
                    null
                }
            return WeakPhraseItem(
                phraseId = phrase.id,
                textTa = phrase.textTa,
                textEn = phrase.textEn,
                reason = reason,
                confusedWithLabel = confusedLabel,
            )
        }

        internal fun bucketByDay(
            timestamps: List<Long>,
            firstDay: LocalDate,
            zone: ZoneId,
        ): Pair<List<Int>, List<DayOfWeek>> {
            val counts = IntArray(CareConstants.WEEK_DAYS)
            val days = List(CareConstants.WEEK_DAYS) { index -> firstDay.plusDays(index.toLong()).dayOfWeek }
            for (epochMs in timestamps) {
                val date = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
                val offset = date.toEpochDay() - firstDay.toEpochDay()
                if (offset in 0 until CareConstants.WEEK_DAYS) {
                    counts[offset.toInt()] += 1
                }
            }
            return counts.toList() to days
        }
    }
