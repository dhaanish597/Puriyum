package app.puriyum.feature.onboarding.quicktest

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.designsystem.components.MicButton
import app.puriyum.core.designsystem.components.MicState
import app.puriyum.core.designsystem.components.PhraseCard
import app.puriyum.core.designsystem.components.PrimaryButton
import app.puriyum.core.designsystem.components.SecondaryButton
import app.puriyum.core.designsystem.components.StepHeader
import app.puriyum.core.designsystem.components.Waveform
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseSource
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.feature.onboarding.OnboardingConstants
import app.puriyum.feature.onboarding.R
import kotlinx.collections.immutable.persistentListOf

/** Stateful entry point for QuickTest (step 5 of 5). Stops capture on ON_STOP (INV-08). */
@Composable
public fun QuickTestRoute(
    onNavigateToSpeak: () -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: QuickTestViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onEvent(QuickTestUiEvent.StopRecording)
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                QuickTestUiEffect.NavigateToSpeak -> onNavigateToSpeak()
                QuickTestUiEffect.NavigateBack -> onNavigateBack()
            }
        }
    }
    QuickTestScreen(state = state, onEvent = viewModel::onEvent)
}

/** Stateless UI for QuickTest. */
@Composable
public fun QuickTestScreen(
    state: QuickTestUiState,
    onEvent: (QuickTestUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = PuriyumTheme.colors.bg) {
        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = PuriyumTheme.colors.yellow)
            }
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.screenTop),
                verticalArrangement = Arrangement.spacedBy(Spacing.s16),
            ) {
                QuickTestHeader(onBack = { onEvent(QuickTestUiEvent.Back) })
                if (state.isFinished) {
                    QuickTestSummary(state = state, onFinish = { onEvent(QuickTestUiEvent.Finish) })
                } else {
                    QuickTestPromptContent(state = state, onEvent = onEvent)
                }
            }
        }
    }
}

@Composable
private fun QuickTestHeader(onBack: () -> Unit) {
    StepHeader(
        step = OnboardingConstants.STEP_QUICK_TEST,
        total = OnboardingConstants.TOTAL_STEPS,
        onBack = onBack,
        backContentDescription = stringResource(R.string.onboarding_back_cd),
        stepLabel =
            stringResource(
                R.string.onboarding_step_label,
                OnboardingConstants.STEP_QUICK_TEST,
                OnboardingConstants.TOTAL_STEPS,
            ),
    )
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.QuickTestPromptContent(
    state: QuickTestUiState,
    onEvent: (QuickTestUiEvent) -> Unit,
) {
    val item = state.currentItem
    Column(
        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s16),
    ) {
        BilingualText(
            primary = stringResource(R.string.onboarding_qt_title),
            secondary = enSub(R.string.onboarding_qt_title_en_sub),
            primaryStyle = PuriyumTheme.typography.title,
            modifier = Modifier.fillMaxWidth(),
        )
        PuriyumText(
            stringResource(R.string.onboarding_qt_progress, state.currentIndex + 1, state.totalCount),
            style = PuriyumTheme.typography.label,
            color = PuriyumTheme.colors.inkSubtle,
            modifier = Modifier.fillMaxWidth(),
        )
        if (item != null) {
            PuriyumText(
                stringResource(R.string.onboarding_qt_prompt),
                style = PuriyumTheme.typography.body,
                modifier = Modifier.fillMaxWidth(),
            )
            PhraseCard(ta = item.phrase.textTa, en = item.phrase.textEn)
            QuickTestResultBanner(item = item)
        }
        QuickTestWaveformAndMessage(state = state)
        QuickTestMic(state = state, onToggle = { onEvent(QuickTestUiEvent.ToggleRecording) })
    }
    QuickTestBottomButtons(item = item, onNext = { onEvent(QuickTestUiEvent.Next) })
}

@Composable
private fun QuickTestResultBanner(item: QuickTestItem) {
    val colors = PuriyumTheme.colors
    when (item.status) {
        QuickTestItemStatus.MATCHED -> {
            ResultPill(
                text = stringResource(R.string.onboarding_qt_matched),
                container = colors.greenSoft,
                content = colors.greenInk,
                isSuccess = true,
            )
        }

        QuickTestItemStatus.MISSED -> {
            val heard = item.heardPhrase?.let { stringResource(R.string.onboarding_qt_heard, it.textEn) }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.s4),
            ) {
                ResultPill(
                    text = stringResource(R.string.onboarding_qt_missed),
                    container = colors.redSoft,
                    content = colors.red,
                    isSuccess = false,
                )
                if (heard != null) {
                    PuriyumText(heard, style = PuriyumTheme.typography.bodyEn, color = colors.inkMuted)
                }
            }
        }

        QuickTestItemStatus.CHECKING -> {
            PuriyumText(stringResource(R.string.onboarding_qt_checking), style = PuriyumTheme.typography.label)
        }

        else -> {
            // No status banner when idle or listening.
        }
    }
}

@Composable
private fun ResultPill(
    text: String,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
    isSuccess: Boolean,
) {
    Surface(
        shape = PuriyumTheme.shapes.pill,
        color = container,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.s16, vertical = Spacing.s8),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isSuccess) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = content,
            )
            PuriyumText(text, style = PuriyumTheme.typography.label, color = content)
        }
    }
}

@Composable
private fun QuickTestWaveformAndMessage(state: QuickTestUiState) {
    val colors = PuriyumTheme.colors
    Waveform(
        levels = state.liveLevels.ifEmpty { List(OnboardingConstants.WAVEFORM_BAR_COUNT) { 0f } },
        color = if (state.isRecording) colors.ink else colors.wave,
        modifier = Modifier.fillMaxWidth(),
        contentDescription = stringResource(R.string.onboarding_waveform_cd),
    )
    state.message?.let { message ->
        PuriyumText(
            stringResource(quickTestMessageRes(message)),
            style = PuriyumTheme.typography.label,
            color = colors.red,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun QuickTestMic(
    state: QuickTestUiState,
    onToggle: () -> Unit,
) {
    val micState =
        when {
            state.currentItem?.status == QuickTestItemStatus.CHECKING -> MicState.DISABLED
            state.isRecording -> MicState.LISTENING
            else -> MicState.IDLE
        }
    val cd =
        stringResource(
            if (state.isRecording) R.string.onboarding_mic_stop_cd else R.string.onboarding_mic_start_cd,
        )
    MicButton(
        size = TouchTarget.mic,
        state = micState,
        level = state.currentLevel,
        onClick = onToggle,
        contentDescription = cd,
    )
}

@Composable
private fun QuickTestBottomButtons(
    item: QuickTestItem?,
    onNext: () -> Unit,
) {
    val tested = item?.status == QuickTestItemStatus.MATCHED || item?.status == QuickTestItemStatus.MISSED
    if (tested) {
        PrimaryButton(
            text = stringResource(R.string.onboarding_next),
            onClick = onNext,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        SecondaryButton(
            text = stringResource(R.string.onboarding_skip),
            onClick = onNext,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.QuickTestSummary(
    state: QuickTestUiState,
    onFinish: () -> Unit,
) {
    Column(
        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.s16),
    ) {
        BilingualText(
            primary = stringResource(R.string.onboarding_qt_ready_title),
            secondary = enSub(R.string.onboarding_qt_ready_title_en_sub),
            primaryStyle = PuriyumTheme.typography.display,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = PuriyumTheme.shapes.card,
            color = PuriyumTheme.colors.yellowSoft,
            border = BorderStroke(1.dp, PuriyumTheme.colors.ink),
        ) {
            PuriyumText(
                stringResource(
                    R.string.onboarding_qt_summary,
                    state.understoodFirstTimeCount,
                    state.totalCount,
                ),
                modifier = Modifier.padding(Spacing.s20),
                style = PuriyumTheme.typography.heading,
                color = PuriyumTheme.colors.ink,
            )
        }
        state.items.forEach { item ->
            QuickTestSummaryRow(item = item)
        }
    }
    PrimaryButton(
        text = stringResource(R.string.onboarding_qt_finish),
        onClick = onFinish,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun QuickTestSummaryRow(item: QuickTestItem) {
    val colors = PuriyumTheme.colors
    val matched = item.status == QuickTestItemStatus.MATCHED
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = PuriyumTheme.shapes.button,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.line),
    ) {
        Row(
            modifier = Modifier.padding(Spacing.s12),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (matched) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
                contentDescription = null,
                tint = if (matched) colors.green else colors.inkMuted,
            )
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
                PuriyumText(item.phrase.textTa, style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold))
                PuriyumText(item.phrase.textEn, style = PuriyumTheme.typography.bodyEn, color = colors.inkMuted)
            }
        }
    }
}

private fun quickTestMessageRes(message: QuickTestMessage): Int =
    when (message) {
        QuickTestMessage.TOO_SHORT -> R.string.take_too_short
        QuickTestMessage.NO_MODEL -> R.string.onboarding_qt_no_model
        QuickTestMessage.PERMISSION_DENIED -> R.string.onboarding_perm_title
        QuickTestMessage.DEVICE_UNAVAILABLE -> R.string.onboarding_mic_unavailable
        QuickTestMessage.INTERRUPTED -> R.string.onboarding_mic_interrupted
    }

@Preview(showBackground = true, widthDp = 360, heightDp = 760)
@Composable
internal fun QuickTestScreenPreview() {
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
        QuickTestScreen(
            state = QuickTestUiState(items = persistentListOf(QuickTestItem(sample)), isLoading = false),
            onEvent = {},
        )
    }
}
