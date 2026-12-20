package app.puriyum.feature.speak.medicinecheck

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.designsystem.components.PrimaryButton
import app.puriyum.core.designsystem.components.PrimaryButtonVariant
import app.puriyum.core.designsystem.components.SecondaryButton
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseSource
import app.puriyum.core.model.Source
import app.puriyum.core.ui.input.ClickEvent
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.feature.speak.R

/** Stateful entry point for Medicine check (screen 08, INV-02). */
@Composable
public fun MedicineCheckRoute(
    onNavigateToConversation: (PhraseId) -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: MedicineCheckViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    BackHandler { viewModel.onEvent(MedicineCheckUiEvent.Decline) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                MedicineCheckUiEffect.HapticConfirm -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }

                is MedicineCheckUiEffect.NavigateToConversation -> {
                    onNavigateToConversation(effect.phraseId)
                }

                MedicineCheckUiEffect.NavigateBack -> {
                    onNavigateBack()
                }
            }
        }
    }
    MedicineCheckScreen(state = state, onEvent = viewModel::onEvent)
}

/** Stateless UI for Medicine check (screen 08). */
@Composable
public fun MedicineCheckScreen(
    state: MedicineCheckUiState,
    onEvent: (MedicineCheckUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PuriyumTheme.colors
    Surface(modifier = modifier.fillMaxSize(), color = colors.bg) {
        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.red)
            }
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.screenTop),
                verticalArrangement = Arrangement.spacedBy(Spacing.s16),
            ) {
                MedicineCheckHeader(onBack = { onEvent(MedicineCheckUiEvent.Decline) })
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s16),
                ) {
                    BilingualText(
                        primary = stringResource(R.string.speak_med_title),
                        secondary = enSub(R.string.speak_med_title_en_sub),
                        primaryStyle = PuriyumTheme.typography.title,
                    )
                    state.phrase?.let { phrase -> MedicinePhraseCard(phrase = phrase) }
                    MedicineWarningBox()
                }
                MedicineCheckActions(
                    enabled = state.phrase != null,
                    onConfirm = { onEvent(MedicineCheckUiEvent.Confirm(ClickEvent)) },
                    onDecline = { onEvent(MedicineCheckUiEvent.Decline) },
                )
            }
        }
    }
}

@Composable
private fun MedicineCheckHeader(onBack: () -> Unit) {
    val colors = PuriyumTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(TouchTarget.minimum)) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.speak_back_cd),
            )
        }
        Row(
            modifier =
                Modifier
                    .background(colors.redSoft, PuriyumTheme.shapes.pill)
                    .padding(horizontal = Spacing.s12, vertical = Spacing.s8),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = colors.red,
                modifier = Modifier.size(18.dp),
            )
            PuriyumText(
                stringResource(R.string.speak_med_header),
                style = PuriyumTheme.typography.tag,
                color = colors.red,
            )
        }
    }
}

@Composable
private fun MedicinePhraseCard(phrase: Phrase) {
    val colors = PuriyumTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = PuriyumTheme.shapes.card,
        color = colors.surface,
        border = BorderStroke(2.dp, colors.red),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.s20),
            verticalArrangement = Arrangement.spacedBy(Spacing.s8),
        ) {
            PuriyumText(
                stringResource(R.string.speak_med_will_say),
                style = PuriyumTheme.typography.label,
                color = colors.red,
            )
            PuriyumText(
                phrase.textTa,
                style = PuriyumTheme.typography.display,
                color = colors.ink,
            )
            PuriyumText(
                phrase.textEn,
                style = PuriyumTheme.typography.heading.copy(fontWeight = FontWeight.Medium),
                color = colors.inkMuted,
            )
            PuriyumText(
                stringResource(R.string.speak_med_calm_note),
                style = PuriyumTheme.typography.label,
                color = colors.inkSubtle,
            )
        }
    }
}

@Composable
private fun MedicineWarningBox() {
    val colors = PuriyumTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = PuriyumTheme.shapes.button,
        color = colors.redSoft,
    ) {
        PuriyumText(
            stringResource(R.string.speak_med_warning),
            modifier = Modifier.padding(Spacing.s16),
            style = PuriyumTheme.typography.body,
            color = colors.red,
        )
    }
}

@Composable
private fun MedicineCheckActions(
    enabled: Boolean,
    onConfirm: () -> Unit,
    onDecline: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        PrimaryButton(
            text = stringResource(R.string.speak_med_yes),
            onClick = onConfirm,
            modifier = Modifier.fillMaxWidth(),
            variant = PrimaryButtonVariant.GREEN,
            enabled = enabled,
            large = true,
            leadingIcon = Icons.Filled.Check,
        )
        SecondaryButton(
            text = stringResource(R.string.speak_med_no),
            onClick = onDecline,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 760)
@Composable
internal fun MedicineCheckScreenPreview() {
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
                usageCount = 0,
            )
        MedicineCheckScreen(
            state = MedicineCheckUiState(phrase = sample, source = Source.VOICE, isLoading = false),
            onEvent = {},
        )
    }
}
