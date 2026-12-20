package app.puriyum.feature.speak.didyoumean

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.designsystem.components.ChoiceCard
import app.puriyum.core.designsystem.components.MeterBar
import app.puriyum.core.designsystem.components.PrimaryButton
import app.puriyum.core.designsystem.components.PrimaryButtonVariant
import app.puriyum.core.designsystem.components.SecondaryButton
import app.puriyum.core.designsystem.components.TagKind
import app.puriyum.core.designsystem.components.TagPill
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.model.MatchStrength
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseSource
import app.puriyum.core.model.Source
import app.puriyum.core.ui.input.ClickEvent
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.feature.speak.R
import kotlinx.collections.immutable.persistentListOf

/** Stateful entry point for Did you mean? (screen 07). */
@Composable
public fun DidYouMeanRoute(
    onNavigateToMedicineCheck: (PhraseId, Source) -> Unit,
    onNavigateToConversation: (PhraseId) -> Unit,
    onNavigateToSpeak: () -> Unit,
    viewModel: DidYouMeanViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    BackHandler { viewModel.onEvent(DidYouMeanUiEvent.Back) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is DidYouMeanUiEffect.NavigateToMedicineCheck -> {
                    onNavigateToMedicineCheck(effect.phraseId, effect.source)
                }

                is DidYouMeanUiEffect.NavigateToConversation -> {
                    onNavigateToConversation(effect.phraseId)
                }

                DidYouMeanUiEffect.NavigateToSpeak -> {
                    onNavigateToSpeak()
                }

                DidYouMeanUiEffect.HapticConfirm -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
        }
    }
    DidYouMeanScreen(state = state, onEvent = viewModel::onEvent)
}

/** Stateless UI for Did you mean? (screen 07). */
@Composable
public fun DidYouMeanScreen(
    state: DidYouMeanUiState,
    onEvent: (DidYouMeanUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PuriyumTheme.colors
    Surface(modifier = modifier.fillMaxSize(), color = colors.bg) {
        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.yellow)
            }
        } else {
            DidYouMeanContent(state = state, onEvent = onEvent)
        }
    }
}

@Composable
private fun DidYouMeanContent(
    state: DidYouMeanUiState,
    onEvent: (DidYouMeanUiEvent) -> Unit,
) {
    val colors = PuriyumTheme.colors
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.screenTop),
        verticalArrangement = Arrangement.spacedBy(Spacing.s16),
    ) {
        DidYouMeanHeader(onBack = { onEvent(DidYouMeanUiEvent.Back) })
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.s12),
        ) {
            BilingualText(
                primary = stringResource(R.string.speak_dym_title),
                secondary = enSub(R.string.speak_dym_title_en_sub),
                primaryStyle = PuriyumTheme.typography.title,
            )
            PuriyumText(
                stringResource(R.string.speak_dym_sub),
                style = PuriyumTheme.typography.body,
                color = colors.inkMuted,
            )
            DidYouMeanList(state = state, onEvent = onEvent)
            PuriyumText(
                stringResource(R.string.speak_dym_note),
                style = PuriyumTheme.typography.label,
                color = colors.inkSubtle,
            )
        }
        DidYouMeanActions(state = state, onEvent = onEvent)
    }
}

@Composable
private fun DidYouMeanList(
    state: DidYouMeanUiState,
    onEvent: (DidYouMeanUiEvent) -> Unit,
) {
    if (state.options.isEmpty()) {
        PuriyumText(
            stringResource(R.string.speak_dym_empty),
            style = PuriyumTheme.typography.body,
            color = PuriyumTheme.colors.inkMuted,
        )
    } else {
        state.options.forEach { option ->
            CandidateCard(
                option = option,
                selected = option.phrase.id == state.selectedPhraseId,
                onClick = { onEvent(DidYouMeanUiEvent.SelectCandidate(option.phrase.id)) },
            )
        }
    }
}

@Composable
private fun DidYouMeanHeader(onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.size(TouchTarget.minimum)) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.speak_back_cd),
            )
        }
    }
}

@Composable
private fun CandidateCard(
    option: CandidateOption,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = PuriyumTheme.colors
    val tagKind = if (option.phrase.critical) TagKind.MEDICINE else TagKind.PHRASE
    val tagLabel =
        stringResource(if (option.phrase.critical) R.string.speak_tag_medicine else R.string.speak_tag_phrase)
    ChoiceCard(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        role = Role.RadioButton,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TagPill(kind = tagKind, label = tagLabel)
                PuriyumText(
                    stringResource(strengthLabelRes(option.strength)),
                    style = PuriyumTheme.typography.label,
                    color = colors.ink,
                )
            }
            MeterBar(fraction = option.probability, selected = selected)
            PuriyumText(option.phrase.textTa, style = PuriyumTheme.typography.phraseTa, color = colors.ink)
            PuriyumText(option.phrase.textEn, style = PuriyumTheme.typography.bodyEn, color = colors.ink)
        }
    }
}

@Composable
private fun DidYouMeanActions(
    state: DidYouMeanUiState,
    onEvent: (DidYouMeanUiEvent) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        PrimaryButton(
            text = stringResource(R.string.speak_say_it),
            onClick = { onEvent(DidYouMeanUiEvent.SaySelected(ClickEvent)) },
            modifier = Modifier.fillMaxWidth(),
            variant = PrimaryButtonVariant.YELLOW,
            enabled = state.canSayIt,
            large = true,
        )
        SecondaryButton(
            text = stringResource(R.string.speak_dym_none),
            onClick = { onEvent(DidYouMeanUiEvent.NoneOfThese) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun strengthLabelRes(strength: MatchStrength): Int =
    when (strength) {
        MatchStrength.STRONG -> R.string.speak_dym_strong
        MatchStrength.POSSIBLE -> R.string.speak_dym_possible
        MatchStrength.UNLIKELY -> R.string.speak_dym_unlikely
    }

@Preview(showBackground = true, widthDp = 360, heightDp = 760)
@Composable
internal fun DidYouMeanScreenPreview() {
    PuriyumTheme {
        val sample =
            Phrase(
                id = PhraseId("health.bp_tablet"),
                textTa = "எனக்கு BP மாத்திரை வேணும்",
                textEn = "I need my BP tablet",
                spokenTa = "எனக்கு BP மாத்திரை வேணும்",
                spokenEn = "I need my BP tablet",
                categoryId = "health",
                critical = true,
                source = PhraseSource.SEED,
                familyWordLabel = null,
                active = true,
                hasFamilyVoice = false,
                createdAt = 0L,
                usageCount = 2,
            )
        DidYouMeanScreen(
            state =
                DidYouMeanUiState(
                    options = persistentListOf(CandidateOption(sample, PREVIEW_PROBABILITY, MatchStrength.STRONG)),
                    selectedPhraseId = sample.id,
                    isLoading = false,
                ),
            onEvent = {},
        )
    }
}

private const val PREVIEW_PROBABILITY = 0.78f
