package app.puriyum.feature.onboarding.choose

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.seed.SeedPackResult
import app.puriyum.core.data.settings.OnboardingStep
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.model.Category
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.feature.onboarding.OnboardingConstants
import app.puriyum.feature.onboarding.SeedPackSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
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

/** Expected error states on the Choose Phrases screen. */
public enum class ChooseError {
    /** Bundled seed pack failed to load. */
    SEED_PACK_FAILED,

    /** User tried to pick more than 60 phrases. */
    MAX_PHRASES_REACHED,

    /** Required dialog field was blank. */
    BLANK_REQUIRED_FIELD,
}

/** Immutable UI state for screen 03 (Choose phrases). */
@Immutable
public data class ChoosePhrasesUiState(
    val categories: ImmutableList<Category> = persistentListOf(),
    val phrases: ImmutableList<Phrase> = persistentListOf(),
    val selectedIds: ImmutableSet<PhraseId> = persistentSetOf(),
    val activeCategoryId: String = OnboardingConstants.ALL_CATEGORY_ID,
    val isLoading: Boolean = true,
    val error: ChooseError? = null,
    val showCustomDialog: Boolean = false,
    val showFamilyDialog: Boolean = false,
) {
    /** Number of currently picked phrases. */
    public val selectedCount: Int get() = selectedIds.size

    /** True when the user picked between 8 and 60 phrases (Appendix B). */
    public val canStartRecording: Boolean
        get() = selectedCount in OnboardingConstants.MIN_PHRASES_TO_START..OnboardingConstants.MAX_PHRASES

    /** Phrases matching the active category filter. */
    public val visiblePhrases: List<Phrase>
        get() =
            if (activeCategoryId == OnboardingConstants.ALL_CATEGORY_ID) {
                phrases
            } else {
                phrases.filter { it.categoryId == activeCategoryId }
            }
}

/** Actions from the Choose Phrases screen. */
public sealed interface ChoosePhrasesUiEvent {
    /** User tapped a category chip. */
    public data class SelectCategory(
        val categoryId: String,
    ) : ChoosePhrasesUiEvent

    /** User toggled a phrase row checkbox. */
    public data class TogglePhrase(
        val phraseId: PhraseId,
    ) : ChoosePhrasesUiEvent

    /** Open the custom phrase dialog. */
    public data object OpenCustomDialog : ChoosePhrasesUiEvent

    /** Close the custom phrase dialog. */
    public data object DismissCustomDialog : ChoosePhrasesUiEvent

    /** Save a new custom phrase. */
    public data class AddCustomPhrase(
        val textTa: String,
        val textEn: String,
        val categoryId: String,
        val critical: Boolean,
    ) : ChoosePhrasesUiEvent

    /** Open the family-only word dialog. */
    public data object OpenFamilyDialog : ChoosePhrasesUiEvent

    /** Close the family-only word dialog. */
    public data object DismissFamilyDialog : ChoosePhrasesUiEvent

    /** Save a new family-only word. */
    public data class AddFamilyWord(
        val label: String,
        val meaningTa: String,
        val meaningEn: String,
        val categoryId: String,
    ) : ChoosePhrasesUiEvent

    /** Clear any visible error banner. */
    public data object DismissError : ChoosePhrasesUiEvent

    /** Persist active selection and proceed to recording. */
    public data object StartRecording : ChoosePhrasesUiEvent

    /** Return to Consent. */
    public data object Back : ChoosePhrasesUiEvent
}

/** One-shot effects emitted by [ChoosePhrasesViewModel]. */
public sealed interface ChoosePhrasesUiEffect {
    /** Start recording at [phraseIndex]. */
    public data class NavigateToRecord(
        val phraseIndex: Int,
    ) : ChoosePhrasesUiEffect

    /** Return to Consent. */
    public data object NavigateBack : ChoosePhrasesUiEffect
}

/** ViewModel for screen 03 (Choose phrases). */
@HiltViewModel
public class ChoosePhrasesViewModel
    @Inject
    constructor(
        private val phraseRepository: PhraseRepository,
        private val settingsRepository: SettingsRepository,
        private val seedPackSource: SeedPackSource,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(ChoosePhrasesUiState())
        public val uiState: StateFlow<ChoosePhrasesUiState> = _uiState.asStateFlow()

        private val _effects = Channel<ChoosePhrasesUiEffect>(Channel.BUFFERED)
        public val effects: Flow<ChoosePhrasesUiEffect> = _effects.receiveAsFlow()

        private var selectionInitialized = false

        init {
            viewModelScope.launch {
                ensureSeedInstalled()
                launch { observeCategories() }
                launch { observePhrases() }
            }
        }

        /** Handles a UI event from the Choose Phrases screen. */
        public fun onEvent(event: ChoosePhrasesUiEvent) {
            when (event) {
                is ChoosePhrasesUiEvent.SelectCategory -> selectCategory(event.categoryId)
                is ChoosePhrasesUiEvent.TogglePhrase -> togglePhrase(event.phraseId)
                ChoosePhrasesUiEvent.StartRecording -> startRecording()
                ChoosePhrasesUiEvent.Back -> _effects.trySend(ChoosePhrasesUiEffect.NavigateBack)
                else -> handleDialogEvent(event)
            }
        }

        private fun handleDialogEvent(event: ChoosePhrasesUiEvent) {
            when (event) {
                ChoosePhrasesUiEvent.OpenCustomDialog -> {
                    _uiState.update { it.copy(showCustomDialog = true, error = null) }
                }

                ChoosePhrasesUiEvent.DismissCustomDialog -> {
                    _uiState.update { it.copy(showCustomDialog = false, error = null) }
                }

                is ChoosePhrasesUiEvent.AddCustomPhrase -> {
                    addCustomPhrase(event)
                }

                ChoosePhrasesUiEvent.OpenFamilyDialog -> {
                    _uiState.update { it.copy(showFamilyDialog = true, error = null) }
                }

                ChoosePhrasesUiEvent.DismissFamilyDialog -> {
                    _uiState.update { it.copy(showFamilyDialog = false, error = null) }
                }

                is ChoosePhrasesUiEvent.AddFamilyWord -> {
                    addFamilyWord(event)
                }

                ChoosePhrasesUiEvent.DismissError -> {
                    _uiState.update { it.copy(error = null) }
                }

                else -> {
                    // Handled by onEvent.
                }
            }
        }

        private suspend fun ensureSeedInstalled() {
            val existing = phraseRepository.observePhrases().first()
            if (existing.isNotEmpty()) return
            when (val loaded = seedPackSource.load()) {
                is SeedPackResult.Loaded -> {
                    phraseRepository.installSeedPack(loaded.pack)
                }

                is SeedPackResult.Invalid -> {
                    _uiState.update { it.copy(isLoading = false, error = ChooseError.SEED_PACK_FAILED) }
                }
            }
        }

        private suspend fun observeCategories() {
            phraseRepository.observeCategories().collect { categories ->
                _uiState.update { it.copy(categories = categories.toImmutableList()) }
            }
        }

        private suspend fun observePhrases() {
            phraseRepository.observePhrases().collect { phrases ->
                _uiState.update { state ->
                    val nextSelected =
                        if (!selectionInitialized && phrases.isNotEmpty()) {
                            selectionInitialized = true
                            phrases.filter { it.active }.map { it.id }.toImmutableSet()
                        } else {
                            state.selectedIds
                        }
                    state.copy(
                        phrases = phrases.toImmutableList(),
                        selectedIds = nextSelected,
                        isLoading = false,
                    )
                }
            }
        }

        private fun selectCategory(categoryId: String) {
            _uiState.update { it.copy(activeCategoryId = categoryId) }
        }

        private fun togglePhrase(phraseId: PhraseId) {
            _uiState.update { state ->
                val current = state.selectedIds
                when {
                    phraseId in current -> {
                        state.copy(selectedIds = (current - phraseId).toImmutableSet(), error = null)
                    }

                    current.size >= OnboardingConstants.MAX_PHRASES -> {
                        state.copy(error = ChooseError.MAX_PHRASES_REACHED)
                    }

                    else -> {
                        state.copy(selectedIds = (current + phraseId).toImmutableSet(), error = null)
                    }
                }
            }
        }

        private fun addCustomPhrase(event: ChoosePhrasesUiEvent.AddCustomPhrase) {
            val ta = event.textTa.trim()
            if (ta.isEmpty()) {
                _uiState.update { it.copy(error = ChooseError.BLANK_REQUIRED_FIELD) }
                return
            }
            val en = event.textEn.trim()
            val categoryId = resolveCategoryId(event.categoryId)
            viewModelScope.launch {
                val created = phraseRepository.addCustomPhrase(ta, en, categoryId, event.critical)
                selectCreatedPhrase(created.id)
                _uiState.update { it.copy(showCustomDialog = false) }
            }
        }

        private fun addFamilyWord(event: ChoosePhrasesUiEvent.AddFamilyWord) {
            val label = event.label.trim()
            val meaningTa = event.meaningTa.trim()
            if (label.isEmpty() || meaningTa.isEmpty()) {
                _uiState.update { it.copy(error = ChooseError.BLANK_REQUIRED_FIELD) }
                return
            }
            val meaningEn = event.meaningEn.trim()
            val categoryId = resolveCategoryId(event.categoryId)
            viewModelScope.launch {
                val created = phraseRepository.addFamilyWord(label, meaningTa, meaningEn, categoryId)
                selectCreatedPhrase(created.id)
                _uiState.update { it.copy(showFamilyDialog = false) }
            }
        }

        private fun selectCreatedPhrase(phraseId: PhraseId) {
            _uiState.update { state ->
                if (state.selectedIds.size >= OnboardingConstants.MAX_PHRASES) {
                    state.copy(error = ChooseError.MAX_PHRASES_REACHED)
                } else {
                    state.copy(selectedIds = (state.selectedIds + phraseId).toImmutableSet(), error = null)
                }
            }
        }

        private fun resolveCategoryId(requested: String): String =
            requested.ifBlank {
                _uiState.value.categories
                    .firstOrNull()
                    ?.id
                    .orEmpty()
            }

        private fun startRecording() {
            val state = _uiState.value
            if (!state.canStartRecording) return
            viewModelScope.launch {
                phraseRepository.selectActive(state.selectedIds)
                settingsRepository.setOnboardingStep(OnboardingStep.RECORD)
                _effects.send(ChoosePhrasesUiEffect.NavigateToRecord(phraseIndex = 0))
            }
        }
    }
