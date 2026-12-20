package app.puriyum.feature.care.privacy

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.puriyum.core.data.repo.TakeRepository
import app.puriyum.core.data.repo.VoiceModelRepository
import app.puriyum.core.data.usecase.EncoderProvider
import app.puriyum.core.data.usecase.LearningCopy
import app.puriyum.core.data.usecase.LearningLocation
import app.puriyum.core.data.wipe.WipeResult
import app.puriyum.core.speech.CaptionAvailability
import app.puriyum.core.speech.CaptionEngine
import app.puriyum.core.speech.SpeechOutput
import app.puriyum.core.speech.TtsStatus
import app.puriyum.feature.care.DataWiper
import app.puriyum.feature.care.PermissionInspector
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Immutable UI state for screen 14 (`PrivacyScreen`). */
@Immutable
public data class PrivacyUiState(
    val recordingsCount: Int = 0,
    val activeModelVersion: Int? = null,
    val learningLocation: LearningLocation = LearningLocation.THIS_PHONE,
    val captionAvailability: CaptionAvailability = CaptionAvailability.CHECKING,
    val ttsStatus: TtsStatus = TtsStatus.INITIALIZING,
    val proofExpanded: Boolean = false,
    val permissions: ImmutableList<String> = persistentListOf(),
    val showDeleteDialog: Boolean = false,
    val isDeleting: Boolean = false,
    val deleteFailed: Boolean = false,
)

/** One-shot events emitted by [PrivacyViewModel]. */
public sealed interface PrivacyEffect {
    /** Wipe finished; clear back stack and return to Welcome (INV-06). */
    public data object RestartToWelcome : PrivacyEffect
}

/**
 * Surfaces live privacy proof (runtime requested permissions), offline status rows, navigation links,
 * and the destructive delete-everything flow (INV-06, INV-09).
 */
@HiltViewModel
public class PrivacyViewModel
    @Inject
    constructor(
        private val takeRepository: TakeRepository,
        private val voiceModelRepository: VoiceModelRepository,
        private val encoderProvider: EncoderProvider,
        private val captionEngine: CaptionEngine,
        private val speechOutput: SpeechOutput,
        private val permissionInspector: PermissionInspector,
        private val dataWiper: DataWiper,
    ) : ViewModel() {
        private val _uiState =
            MutableStateFlow(
                PrivacyUiState(
                    learningLocation = LearningCopy.locationFor(encoderProvider.currentAccelerator()),
                    permissions = permissionInspector.requestedPermissions().toImmutableList(),
                ),
            )
        public val uiState: StateFlow<PrivacyUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<PrivacyEffect>(extraBufferCapacity = 1)
        public val effects: SharedFlow<PrivacyEffect> = _effects.asSharedFlow()

        init {
            observeLiveStatus()
        }

        private fun observeLiveStatus() {
            viewModelScope.launch {
                combine(
                    takeRepository.observeTotalCount(),
                    voiceModelRepository.observeActive(),
                    captionEngine.availability,
                    speechOutput.ttsStatus,
                ) { recordings, activeModel, captions, tts ->
                    LivePrivacySnapshot(recordings, activeModel?.version, captions, tts)
                }.collect { snapshot ->
                    _uiState.update {
                        it.copy(
                            recordingsCount = snapshot.recordings,
                            activeModelVersion = snapshot.modelVersion,
                            learningLocation = LearningCopy.locationFor(encoderProvider.currentAccelerator()),
                            captionAvailability = snapshot.captions,
                            ttsStatus = snapshot.tts,
                        )
                    }
                }
            }
        }

        /** Expands or collapses the runtime permission proof list. */
        public fun onToggleProof() {
            _uiState.update { state ->
                val expanding = !state.proofExpanded
                state.copy(
                    proofExpanded = expanding,
                    permissions =
                        if (expanding) {
                            permissionInspector.requestedPermissions().toImmutableList()
                        } else {
                            state.permissions
                        },
                )
            }
        }

        /** Opens the destructive confirmation dialog. */
        public fun onRequestDeleteAll() {
            _uiState.update { it.copy(showDeleteDialog = true, deleteFailed = false) }
        }

        /** Dismisses the confirmation dialog without deleting anything. */
        public fun onDismissDeleteDialog() {
            _uiState.update { it.copy(showDeleteDialog = false) }
        }

        /** Permanently wipes all user data and emits [PrivacyEffect.RestartToWelcome] on success (INV-06). */
        public fun onConfirmDeleteAll() {
            if (_uiState.value.isDeleting) return
            _uiState.update { it.copy(showDeleteDialog = false, isDeleting = true, deleteFailed = false) }
            viewModelScope.launch {
                when (dataWiper.wipe()) {
                    WipeResult.Completed -> {
                        _uiState.update { it.copy(isDeleting = false) }
                        _effects.emit(PrivacyEffect.RestartToWelcome)
                    }

                    is WipeResult.Incomplete -> {
                        _uiState.update { it.copy(isDeleting = false, deleteFailed = true) }
                    }
                }
            }
        }

        private data class LivePrivacySnapshot(
            val recordings: Int,
            val modelVersion: Int?,
            val captions: CaptionAvailability,
            val tts: TtsStatus,
        )
    }
