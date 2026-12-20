package app.puriyum.feature.onboarding.consent

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.puriyum.core.data.repo.Profile
import app.puriyum.core.data.repo.ProfileRepository
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.data.settings.OnboardingStep
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.data.usecase.EncoderProvider
import app.puriyum.core.data.usecase.LearningCopy
import app.puriyum.core.data.usecase.LearningLocation
import app.puriyum.core.model.SetupBy
import app.puriyum.feature.onboarding.OnboardingConstants
import dagger.hilt.android.lifecycle.HiltViewModel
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

/** Immutable UI state for screen 02 (Privacy and consent). */
@Immutable
public data class ConsentUiState(
    val setupBy: SetupBy = SetupBy.SELF,
    val displayName: String = "",
    val consentChecked: Boolean = false,
    val learningLocation: LearningLocation = LearningLocation.THIS_PHONE,
    val isSaving: Boolean = false,
)

/** Actions from the Consent screen. */
public sealed interface ConsentUiEvent {
    /** User picked who is setting up the app. */
    public data class SelectSetupBy(
        val setupBy: SetupBy,
    ) : ConsentUiEvent

    /** User edited the optional display name. */
    public data class DisplayNameChanged(
        val name: String,
    ) : ConsentUiEvent

    /** User toggled the consent checkbox. */
    public data class ConsentCheckedChanged(
        val checked: Boolean,
    ) : ConsentUiEvent

    /** User tapped "I agree, continue". */
    public data object Continue : ConsentUiEvent

    /** User tapped back. */
    public data object Back : ConsentUiEvent
}

/** One-shot effects emitted by [ConsentViewModel]. */
public sealed interface ConsentUiEffect {
    /** Proceed to Choose Phrases. */
    public data object NavigateToChoosePhrases : ConsentUiEffect

    /** Return to Welcome. */
    public data object NavigateBack : ConsentUiEffect
}

/** ViewModel for screen 02 (Privacy and consent). */
@HiltViewModel
public class ConsentViewModel
    @Inject
    constructor(
        private val profileRepository: ProfileRepository,
        private val settingsRepository: SettingsRepository,
        private val encoderProvider: EncoderProvider,
        private val timeSource: TimeSource,
    ) : ViewModel() {
        private val _uiState =
            MutableStateFlow(
                ConsentUiState(
                    learningLocation = LearningCopy.locationFor(encoderProvider.currentAccelerator()),
                ),
            )
        public val uiState: StateFlow<ConsentUiState> = _uiState.asStateFlow()

        private val _effects = Channel<ConsentUiEffect>(Channel.BUFFERED)
        public val effects: Flow<ConsentUiEffect> = _effects.receiveAsFlow()

        init {
            viewModelScope.launch {
                val existing = profileRepository.get() ?: return@launch
                _uiState.update {
                    it.copy(
                        setupBy = existing.setupBy,
                        displayName = existing.displayName.orEmpty(),
                    )
                }
            }
        }

        /** Handles a UI event from the Consent screen. */
        public fun onEvent(event: ConsentUiEvent) {
            when (event) {
                is ConsentUiEvent.SelectSetupBy -> _uiState.update { it.copy(setupBy = event.setupBy) }
                is ConsentUiEvent.DisplayNameChanged -> _uiState.update { it.copy(displayName = event.name) }
                is ConsentUiEvent.ConsentCheckedChanged -> _uiState.update { it.copy(consentChecked = event.checked) }
                ConsentUiEvent.Continue -> saveAndContinue()
                ConsentUiEvent.Back -> _effects.trySend(ConsentUiEffect.NavigateBack)
            }
        }

        private fun saveAndContinue() {
            val current = _uiState.value
            if (!current.consentChecked || current.isSaving) return
            _uiState.update { it.copy(isSaving = true) }
            viewModelScope.launch {
                val existing = profileRepository.get()
                val language = settingsRepository.settings.first().uiLanguage
                val now = timeSource.nowMillis()
                val name = current.displayName.trim().ifEmpty { null }
                profileRepository.save(
                    Profile(
                        displayName = name,
                        uiLanguage = language,
                        setupBy = current.setupBy,
                        consentAt = now,
                        consentTextVersion = OnboardingConstants.CONSENT_TEXT_VERSION,
                        createdAt = existing?.createdAt ?: now,
                    ),
                )
                settingsRepository.setOnboardingStep(OnboardingStep.CHOOSE)
                _uiState.update { it.copy(isSaving = false) }
                _effects.send(ConsentUiEffect.NavigateToChoosePhrases)
            }
        }
    }
