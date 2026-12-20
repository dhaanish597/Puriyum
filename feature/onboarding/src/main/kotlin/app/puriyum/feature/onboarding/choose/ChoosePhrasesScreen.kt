package app.puriyum.feature.onboarding.choose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.designsystem.components.CategoryChip
import app.puriyum.core.designsystem.components.CategoryChips
import app.puriyum.core.designsystem.components.PrimaryButton
import app.puriyum.core.designsystem.components.SecondaryButton
import app.puriyum.core.designsystem.components.StepHeader
import app.puriyum.core.designsystem.components.TagKind
import app.puriyum.core.designsystem.components.TagPill
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseSource
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.core.ui.text.isTamilUi
import app.puriyum.feature.onboarding.OnboardingConstants
import app.puriyum.feature.onboarding.R

private val PHRASE_CHECKBOX_SIZE = 30.dp

/** Stateful entry point for screen 03 (Choose phrases). */
@Composable
public fun ChoosePhrasesRoute(
    onNavigateToRecord: (Int) -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: ChoosePhrasesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ChoosePhrasesUiEffect.NavigateToRecord -> onNavigateToRecord(effect.phraseIndex)
                ChoosePhrasesUiEffect.NavigateBack -> onNavigateBack()
            }
        }
    }
    ChoosePhrasesScreen(state = state, onEvent = viewModel::onEvent)
}

/** Stateless UI for screen 03 (Choose phrases). */
@Composable
public fun ChoosePhrasesScreen(
    state: ChoosePhrasesUiState,
    onEvent: (ChoosePhrasesUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = PuriyumTheme.colors.bg) {
        Column(modifier = Modifier.fillMaxSize().padding(top = Spacing.screenTop)) {
            ChooseHeaderSection(state = state, onEvent = onEvent)
            ChoosePhraseList(state = state, onEvent = onEvent, modifier = Modifier.weight(1f))
            ChooseFooter(state = state, onEvent = onEvent)
        }
    }
    ChooseDialogsHost(state = state, onEvent = onEvent)
}

@Composable
private fun ChooseHeaderSection(
    state: ChoosePhrasesUiState,
    onEvent: (ChoosePhrasesUiEvent) -> Unit,
) {
    val chips = buildCategoryChips(state.categories)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
        ChooseHeaderCopy(onBack = { onEvent(ChoosePhrasesUiEvent.Back) })
        CategoryChips(
            chips = chips,
            selectedId = state.activeCategoryId,
            onSelect = { onEvent(ChoosePhrasesUiEvent.SelectCategory(it)) },
        )
    }
}

@Composable
private fun buildCategoryChips(categories: List<app.puriyum.core.model.Category>): List<CategoryChip> {
    val tamil = isTamilUi()
    val allLabel = stringResource(R.string.onboarding_category_all)
    return buildList {
        add(CategoryChip(OnboardingConstants.ALL_CATEGORY_ID, allLabel))
        categories.forEach { category ->
            add(CategoryChip(category.id, if (tamil) category.nameTa else category.nameEn))
        }
    }
}

@Composable
private fun ChooseHeaderCopy(onBack: () -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = Spacing.screenHorizontal),
        verticalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        StepHeader(
            step = OnboardingConstants.STEP_CHOOSE,
            total = OnboardingConstants.TOTAL_STEPS,
            onBack = onBack,
            backContentDescription = stringResource(R.string.onboarding_back_cd),
            stepLabel =
                stringResource(
                    R.string.onboarding_step_label,
                    OnboardingConstants.STEP_CHOOSE,
                    OnboardingConstants.TOTAL_STEPS,
                ),
        )
        BilingualText(
            primary = stringResource(R.string.onboarding_choose_title),
            secondary = enSub(R.string.onboarding_choose_title_en_sub),
            primaryStyle = PuriyumTheme.typography.title,
        )
        PuriyumText(
            stringResource(R.string.onboarding_choose_sub),
            style = PuriyumTheme.typography.bodyEn,
            color = PuriyumTheme.colors.inkMuted,
        )
    }
}

@Composable
private fun ChoosePhraseList(
    state: ChoosePhrasesUiState,
    onEvent: (ChoosePhrasesUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.isLoading) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = PuriyumTheme.colors.yellow)
        }
        return
    }
    val visible = state.visiblePhrases
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = Spacing.screenHorizontal, vertical = Spacing.s12),
        verticalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        items(visible, key = { it.id.value }) { phrase ->
            PhraseChecklistRow(
                phrase = phrase,
                checked = phrase.id in state.selectedIds,
                onToggle = { onEvent(ChoosePhrasesUiEvent.TogglePhrase(phrase.id)) },
            )
        }
        item(key = "add_buttons") {
            AddPhraseButtonsRow(onEvent = onEvent)
        }
    }
}

@Composable
private fun PhraseChecklistRow(
    phrase: Phrase,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val colors = PuriyumTheme.colors
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = TouchTarget.primary)
                .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() }),
        shape = PuriyumTheme.shapes.button,
        color = colors.surface,
        border = BorderStroke(if (checked) 2.dp else 1.dp, if (checked) colors.ink else colors.line),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.s12, vertical = Spacing.s12),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PhraseCheckboxBox(checked = checked)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
                PuriyumText(phrase.textTa, style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold))
                if (phrase.textEn.isNotBlank()) {
                    PuriyumText(phrase.textEn, style = PuriyumTheme.typography.bodyEn, color = colors.inkMuted)
                }
            }
            PhraseSourceTag(phrase)
        }
    }
}

@Composable
private fun PhraseCheckboxBox(checked: Boolean) {
    val colors = PuriyumTheme.colors
    Box(
        modifier =
            Modifier
                .size(PHRASE_CHECKBOX_SIZE)
                .background(if (checked) colors.yellow else colors.chip, PuriyumTheme.shapes.checkbox)
                .border(
                    BorderStroke(1.dp, if (checked) colors.ink else colors.lineStrong),
                    PuriyumTheme.shapes.checkbox,
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.ink)
        }
    }
}

@Composable
private fun PhraseSourceTag(phrase: Phrase) {
    when {
        phrase.critical -> {
            TagPill(TagKind.MEDICINE, stringResource(R.string.onboarding_medicine_tag))
        }

        phrase.source == PhraseSource.FAMILY_WORD -> {
            TagPill(TagKind.PHRASE, stringResource(R.string.onboarding_family_word_tag))
        }
    }
}

@Composable
private fun AddPhraseButtonsRow(onEvent: (ChoosePhrasesUiEvent) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.s8),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        SecondaryButton(
            text = stringResource(R.string.onboarding_add_own),
            onClick = { onEvent(ChoosePhrasesUiEvent.OpenCustomDialog) },
            modifier = Modifier.weight(1f),
        )
        SecondaryButton(
            text = stringResource(R.string.onboarding_add_family_word),
            onClick = { onEvent(ChoosePhrasesUiEvent.OpenFamilyDialog) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ChooseFooter(
    state: ChoosePhrasesUiState,
    onEvent: (ChoosePhrasesUiEvent) -> Unit,
) {
    val colors = PuriyumTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.line),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.s16),
            verticalArrangement = Arrangement.spacedBy(Spacing.s8),
        ) {
            ChooseCounterText(state = state)
            PrimaryButton(
                text = stringResource(R.string.onboarding_start_recording),
                onClick = { onEvent(ChoosePhrasesUiEvent.StartRecording) },
                enabled = state.canStartRecording,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ChooseCounterText(state: ChoosePhrasesUiState) {
    val helperText =
        when {
            state.error == ChooseError.SEED_PACK_FAILED -> {
                stringResource(R.string.onboarding_seed_error)
            }

            state.error == ChooseError.MAX_PHRASES_REACHED -> {
                stringResource(R.string.onboarding_pick_max_reached, OnboardingConstants.MAX_PHRASES)
            }

            state.selectedCount < OnboardingConstants.MIN_PHRASES_TO_START -> {
                stringResource(R.string.onboarding_pick_minimum, OnboardingConstants.MIN_PHRASES_TO_START)
            }

            else -> {
                null
            }
        }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
        PuriyumText(
            stringResource(
                R.string.onboarding_picked_counter,
                state.selectedCount,
                OnboardingConstants.RECOMMENDED_PHRASES,
            ),
            style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold),
        )
        if (helperText != null) {
            PuriyumText(
                helperText,
                style = PuriyumTheme.typography.label,
                color = PuriyumTheme.colors.red,
            )
        }
    }
}

@Composable
private fun ChooseDialogsHost(
    state: ChoosePhrasesUiState,
    onEvent: (ChoosePhrasesUiEvent) -> Unit,
) {
    if (state.showCustomDialog) {
        CustomPhraseDialog(
            categories = state.categories,
            error = state.error,
            onDismiss = { onEvent(ChoosePhrasesUiEvent.DismissCustomDialog) },
            onSave = { ta, en, cat, critical ->
                onEvent(ChoosePhrasesUiEvent.AddCustomPhrase(ta, en, cat, critical))
            },
        )
    }
    if (state.showFamilyDialog) {
        FamilyWordDialog(
            categories = state.categories,
            error = state.error,
            onDismiss = { onEvent(ChoosePhrasesUiEvent.DismissFamilyDialog) },
            onSave = { label, ta, en, cat ->
                onEvent(ChoosePhrasesUiEvent.AddFamilyWord(label, ta, en, cat))
            },
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 760)
@Composable
internal fun ChoosePhrasesScreenPreview() {
    PuriyumTheme {
        val sample =
            Phrase(
                id = PhraseId("needs.water"),
                textTa = "தண்ணீர் வேணும்",
                textEn = "I need water",
                spokenTa = "தண்ணீர் வேணும்",
                spokenEn = "I need water",
                categoryId = "needs",
                critical = false,
                source = PhraseSource.SEED,
                familyWordLabel = null,
                active = true,
                hasFamilyVoice = false,
                createdAt = 0L,
                usageCount = 0,
            )
        ChoosePhrasesScreen(
            state =
                ChoosePhrasesUiState(
                    phrases = kotlinx.collections.immutable.persistentListOf(sample),
                    selectedIds = kotlinx.collections.immutable.persistentSetOf(sample.id),
                    isLoading = false,
                ),
            onEvent = {},
        )
    }
}
