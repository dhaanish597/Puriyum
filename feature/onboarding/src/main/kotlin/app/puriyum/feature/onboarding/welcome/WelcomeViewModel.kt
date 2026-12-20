package app.puriyum.feature.onboarding.welcome

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.puriyum.core.data.settings.OnboardingStep
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.model.UiLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Immutable UI state for the Welcome screen (source of truth 5.2, screen 01). */
@Immutable
public data class WelcomeUiState(
    val selectedLanguage: UiLanguage = UiLanguage.TA,
)

/** Actions from the Welcome screen. */
public sealed interface WelcomeUiEvent {
    /** The user picked a UI language (`தமிழ்` or `English`). */
    public data class SelectLanguage(
        val language: UiLanguage,
    ) : WelcomeUiEvent

    /** The user tapped "Start setup". */
    public data object StartSetup : WelcomeUiEvent

    /** The user tapped "I already have a voice model". */
    public data object OpenImport : WelcomeUiEvent
}

/** One-shot effects emitted by [WelcomeViewModel]. */
public sealed interface WelcomeUiEffect {
    /** Apply the chosen per-app locale via `AppCompatDelegate.setApplicationLocales`. */
    public data class ApplyLocale(
        val languageTag: String,
    ) : WelcomeUiEffect

    /** Proceed to Privacy and Consent. */
    public data object NavigateToConsent : WelcomeUiEffect

    /** Open the model import flow. */
    public data object NavigateToImport : WelcomeUiEffect
}

/** ViewModel for the Welcome screen. */
@HiltViewModel
public class WelcomeViewModel
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(WelcomeUiState())
        public val uiState: StateFlow<WelcomeUiState> = _uiState.asStateFlow()

        private val _effects = Channel<WelcomeUiEffect>(Channel.BUFFERED)
        public val effects: Flow<WelcomeUiEffect> = _effects.receiveAsFlow()

        init {
            viewModelScope.launch {
                settingsRepository.settings
                    .map { it.uiLanguage }
                    .distinctUntilChanged()
                    .collect { language ->
                        _uiState.update { it.copy(selectedLanguage = language) }
                    }
            }
        }

        /** Handles a UI event from the Welcome screen. */
        public fun onEvent(event: WelcomeUiEvent) {
            when (event) {
                is WelcomeUiEvent.SelectLanguage -> selectLanguage(event.language)
                WelcomeUiEvent.StartSetup -> startSetup()
                WelcomeUiEvent.OpenImport -> _effects.trySend(WelcomeUiEffect.NavigateToImport)
            }
        }

        private fun selectLanguage(language: UiLanguage) {
            _uiState.update { it.copy(selectedLanguage = language) }
            viewModelScope.launch {
                settingsRepository.setUiLanguage(language)
                _effects.send(WelcomeUiEffect.ApplyLocale(language.tag))
            }
        }

        private fun startSetup() {
            viewModelScope.launch {
                settingsRepository.setOnboardingStep(OnboardingStep.CONSENT)
                _effects.send(WelcomeUiEffect.NavigateToConsent)
            }
        }
    }
