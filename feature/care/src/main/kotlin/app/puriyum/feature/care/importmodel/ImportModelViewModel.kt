package app.puriyum.feature.care.importmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.puriyum.core.data.export.ImportError
import app.puriyum.core.data.usecase.TrainingEvent
import app.puriyum.core.data.usecase.TrainingOutcome
import app.puriyum.feature.care.BundleImportOutcome
import app.puriyum.feature.care.CareConstants
import app.puriyum.feature.care.ModelBundleImporter
import app.puriyum.feature.care.VoiceModelTrainer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Status message for `ImportModelScreen`. */
public sealed interface ImportStatus {
    /** Ready for user input. */
    public data object Idle : ImportStatus

    /** Decrypting and writing imported records. */
    public data object Importing : ImportStatus

    /** Retraining the personal head because encoderId differed. */
    public data object Retraining : ImportStatus

    /** No file selected yet. */
    public data object MissingFile : ImportStatus

    /** Pairing code is not 6 ASCII digits. */
    public data object InvalidCode : ImportStatus

    /** Could not read file bytes from SAF URI. */
    public data object ReadFailed : ImportStatus

    /** Typed error returned by `ExportCodec.decode`. */
    public data class CodecError(
        val error: ImportError,
    ) : ImportStatus
}

/** Immutable UI state for `ImportModelScreen`. */
@Immutable
public data class ImportModelUiState(
    val selectedFileName: String? = null,
    val pairingCode: String = "",
    val status: ImportStatus = ImportStatus.Idle,
) {
    /** True while decrypting or retraining. */
    val isBusy: Boolean get() = status == ImportStatus.Importing || status == ImportStatus.Retraining
}

/** One-shot events emitted by [ImportModelViewModel]. */
public sealed interface ImportModelEffect {
    /** Import succeeded; navigate to Speak home. */
    public data object OpenHome : ImportModelEffect
}

/**
 * Handles picking a `.puriyum` transfer bundle, validating the 6-digit pairing code, decrypting
 * via `ExportCodec`, and triggering retrain when the encoderId differs (source of truth section 19.1).
 */
@HiltViewModel
public class ImportModelViewModel
    @Inject
    constructor(
        private val importer: ModelBundleImporter,
        private val trainer: VoiceModelTrainer,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(ImportModelUiState())
        public val uiState: StateFlow<ImportModelUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<ImportModelEffect>(extraBufferCapacity = 1)
        public val effects: SharedFlow<ImportModelEffect> = _effects.asSharedFlow()

        private var selectedBytes: ByteArray? = null

        /** Stores the bytes read from the SAF document picker. */
        public fun onFileSelected(
            fileName: String,
            bytes: ByteArray?,
        ) {
            selectedBytes = bytes
            _uiState.update {
                it.copy(
                    selectedFileName = if (bytes != null) fileName else null,
                    status = if (bytes != null) ImportStatus.Idle else ImportStatus.ReadFailed,
                )
            }
        }

        /** Updates the 6-digit pairing code input (digits only, capped at 6). */
        public fun onPairingCodeChange(value: String) {
            val filtered = value.filter { it in '0'..'9' }.take(CareConstants.PAIRING_CODE_LENGTH)
            _uiState.update { it.copy(pairingCode = filtered, status = ImportStatus.Idle) }
        }

        /** Decrypts, validates, persists the bundle, and retrains if encoderId differs. */
        public fun onImport() {
            val state = _uiState.value
            if (state.isBusy) return
            val bytes = selectedBytes
            if (bytes == null) {
                _uiState.update { it.copy(status = ImportStatus.MissingFile) }
                return
            }
            if (state.pairingCode.length != CareConstants.PAIRING_CODE_LENGTH) {
                _uiState.update { it.copy(status = ImportStatus.InvalidCode) }
                return
            }
            _uiState.update { it.copy(status = ImportStatus.Importing) }
            viewModelScope.launch {
                when (val result = importer.import(bytes, state.pairingCode)) {
                    is BundleImportOutcome.Imported -> {
                        if (result.needsRetrain) {
                            retrainAndFinish()
                        } else {
                            _uiState.update { it.copy(status = ImportStatus.Idle) }
                            _effects.emit(ImportModelEffect.OpenHome)
                        }
                    }

                    is BundleImportOutcome.Failed -> {
                        _uiState.update { it.copy(status = ImportStatus.CodecError(result.error)) }
                    }

                    BundleImportOutcome.ReadFailed -> {
                        _uiState.update { it.copy(status = ImportStatus.ReadFailed) }
                    }
                }
            }
        }

        private suspend fun retrainAndFinish() {
            _uiState.update { it.copy(status = ImportStatus.Retraining) }
            trainer.train().collect { event ->
                if (event is TrainingEvent.Completed) {
                    val outcome = event.outcome
                    if (outcome is TrainingOutcome.Success || outcome is TrainingOutcome.NotEnoughPhrases) {
                        _uiState.update { it.copy(status = ImportStatus.Idle) }
                        _effects.emit(ImportModelEffect.OpenHome)
                    } else {
                        _uiState.update { it.copy(status = ImportStatus.Idle) }
                        _effects.emit(ImportModelEffect.OpenHome)
                    }
                }
            }
        }
    }
