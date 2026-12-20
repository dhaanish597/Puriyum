package app.puriyum.feature.onboarding.learning

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.data.usecase.LearningLocation
import app.puriyum.core.data.usecase.TrainingStage
import app.puriyum.core.designsystem.components.OfflinePill
import app.puriyum.core.designsystem.components.PrimaryButton
import app.puriyum.core.designsystem.components.ProgressRing
import app.puriyum.core.designsystem.components.SecondaryButton
import app.puriyum.core.designsystem.components.StageRow
import app.puriyum.core.designsystem.components.StageState
import app.puriyum.core.designsystem.components.StepHeader
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.feature.onboarding.OnboardingConstants
import app.puriyum.feature.onboarding.R

/** Stateful entry point for screen 05 (Learning on the phone). */
@Composable
public fun LearningRoute(
    onNavigateToQuickTest: () -> Unit,
    onNavigateToRecord: () -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: LearningViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                LearningUiEffect.NavigateToQuickTest -> onNavigateToQuickTest()
                LearningUiEffect.NavigateToRecord -> onNavigateToRecord()
                LearningUiEffect.NavigateBack -> onNavigateBack()
            }
        }
    }
    LearningScreen(state = state, onEvent = viewModel::onEvent)
}

/** Stateless UI for screen 05 (Learning on the phone). */
@Composable
public fun LearningScreen(
    state: LearningUiState,
    onEvent: (LearningUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = PuriyumTheme.colors.bg) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.screenTop),
            verticalArrangement = Arrangement.spacedBy(Spacing.s16),
        ) {
            LearningHeader(onBack = { onEvent(LearningUiEvent.Back) })
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.s16),
            ) {
                LearningIntro(learningLocation = state.learningLocation)
                ProgressRingSection(state = state)
                AirplaneNote(isAirplaneModeOn = state.isAirplaneModeOn)
                LearningStagesCard(state = state)
                LearningFeedbackCards(state = state, onEvent = onEvent)
            }
            if (state.isDone) {
                PrimaryButton(
                    text = stringResource(R.string.onboarding_learning_try),
                    onClick = { onEvent(LearningUiEvent.TryTestPhrases) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun LearningHeader(onBack: () -> Unit) {
    StepHeader(
        step = OnboardingConstants.STEP_LEARNING,
        total = OnboardingConstants.TOTAL_STEPS,
        onBack = onBack,
        backContentDescription = stringResource(R.string.onboarding_back_cd),
        stepLabel =
            stringResource(
                R.string.onboarding_step_label,
                OnboardingConstants.STEP_LEARNING,
                OnboardingConstants.TOTAL_STEPS,
            ),
    )
}

@Composable
private fun LearningIntro(learningLocation: LearningLocation) {
    val subtitleRes =
        if (learningLocation == LearningLocation.AI_CHIP) {
            R.string.onboarding_learning_sub_ai_chip
        } else {
            R.string.onboarding_learning_sub_this_phone
        }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.s4),
    ) {
        BilingualText(
            primary = stringResource(R.string.onboarding_learning_title),
            secondary = enSub(R.string.onboarding_learning_title_en_sub),
            primaryStyle = PuriyumTheme.typography.title,
        )
        PuriyumText(
            stringResource(subtitleRes),
            style = PuriyumTheme.typography.body,
            color = PuriyumTheme.colors.inkMuted,
        )
    }
}

@Composable
private fun ProgressRingSection(state: LearningUiState) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        ProgressRing(
            percent = state.percent,
            contentDescription = stringResource(R.string.onboarding_learning_progress_cd, state.percent),
        )
        val stageNum = state.activeStage?.let { it.ordinal + 1 }
        if (stageNum != null) {
            PuriyumText(
                stringResource(R.string.onboarding_stage_step, stageNum, OnboardingConstants.TOTAL_TRAINING_STAGES),
                style = PuriyumTheme.typography.label,
                color = PuriyumTheme.colors.inkSubtle,
            )
        }
    }
}

@Composable
private fun AirplaneNote(isAirplaneModeOn: Boolean) {
    val textRes =
        if (isAirplaneModeOn) {
            R.string.onboarding_airplane_on
        } else {
            R.string.onboarding_airplane_off
        }
    OfflinePill(stringResource(textRes))
}

@Composable
private fun LearningStagesCard(state: LearningUiState) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = PuriyumTheme.shapes.card,
        color = PuriyumTheme.colors.surface,
        border = BorderStroke(1.dp, PuriyumTheme.colors.line),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.s16),
            verticalArrangement = Arrangement.spacedBy(Spacing.s12),
        ) {
            state.stageRows.forEach { row ->
                StageRow(
                    state = row.state,
                    title = stageTitle(row.stage, state.totalTakes),
                    subtitle = stageSubtitle(row.stage, state.totalPhrases, state.learningLocation),
                    stateDescription = stageStateDescription(row.state),
                )
            }
        }
    }
}

@Composable
private fun LearningFeedbackCards(
    state: LearningUiState,
    onEvent: (LearningUiEvent) -> Unit,
) {
    when {
        state.error != null -> {
            ErrorRetryCard(onRetry = { onEvent(LearningUiEvent.Retry) })
        }

        state.notEnoughPhrases -> {
            NotEnoughPhrasesCard(onGoRecord = { onEvent(LearningUiEvent.FixWeakPhrases) })
        }

        state.isDone && state.weakCount > 0 -> {
            WeakPhrasesCard(
                weakCount = state.weakCount,
                onFixNow = { onEvent(LearningUiEvent.FixWeakPhrases) },
            )
        }
    }
}

@Composable
private fun WeakPhrasesCard(
    weakCount: Int,
    onFixNow: () -> Unit,
) {
    val colors = PuriyumTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = PuriyumTheme.shapes.card,
        color = colors.yellowSoft,
        border = BorderStroke(1.dp, colors.ink),
    ) {
        Row(
            modifier = Modifier.padding(Spacing.s16),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PuriyumText(
                stringResource(R.string.onboarding_weak_summary, weakCount),
                modifier = Modifier.weight(1f),
                style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold),
                color = colors.ink,
            )
            TextButton(onClick = onFixNow) {
                PuriyumText(
                    stringResource(R.string.onboarding_fix_now),
                    style = PuriyumTheme.typography.label,
                    color = colors.ink,
                )
            }
        }
    }
}

@Composable
private fun ErrorRetryCard(onRetry: () -> Unit) {
    val colors = PuriyumTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = PuriyumTheme.shapes.card,
        color = colors.redSoft,
        border = BorderStroke(1.dp, colors.red),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.s16),
            verticalArrangement = Arrangement.spacedBy(Spacing.s8),
        ) {
            PuriyumText(
                stringResource(R.string.onboarding_learning_error_title),
                style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold),
                color = colors.red,
            )
            PuriyumText(
                stringResource(R.string.onboarding_learning_error_body),
                style = PuriyumTheme.typography.bodyEn,
                color = colors.ink,
            )
            PrimaryButton(
                text = stringResource(R.string.onboarding_try_again),
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun NotEnoughPhrasesCard(onGoRecord: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = PuriyumTheme.shapes.card,
        color = PuriyumTheme.colors.surface,
        border = BorderStroke(1.dp, PuriyumTheme.colors.line),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.s16),
            verticalArrangement = Arrangement.spacedBy(Spacing.s12),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PuriyumText(
                stringResource(R.string.onboarding_learning_not_enough),
                style = PuriyumTheme.typography.body,
                textAlign = TextAlign.Center,
            )
            SecondaryButton(
                text = stringResource(R.string.onboarding_back_to_record),
                onClick = onGoRecord,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun stageTitle(
    stage: TrainingStage,
    totalTakes: Int,
): String =
    when (stage) {
        TrainingStage.LOAD -> stringResource(R.string.onboarding_stage_load_title, totalTakes)
        TrainingStage.ENCODE -> stringResource(R.string.onboarding_stage_encode_title)
        TrainingStage.TRAIN -> stringResource(R.string.onboarding_stage_train_title)
        TrainingStage.VALIDATE -> stringResource(R.string.onboarding_stage_validate_title)
    }

@Composable
private fun stageSubtitle(
    stage: TrainingStage,
    totalPhrases: Int,
    location: LearningLocation,
): String =
    when (stage) {
        TrainingStage.LOAD -> {
            stringResource(R.string.onboarding_stage_load_sub, totalPhrases)
        }

        TrainingStage.ENCODE -> {
            stringResource(
                if (location == LearningLocation.AI_CHIP) {
                    R.string.onboarding_stage_encode_sub_ai_chip
                } else {
                    R.string.onboarding_stage_encode_sub_this_phone
                },
            )
        }

        TrainingStage.TRAIN -> {
            stringResource(R.string.onboarding_stage_train_sub)
        }

        TrainingStage.VALIDATE -> {
            stringResource(R.string.onboarding_stage_validate_sub)
        }
    }

@Composable
private fun stageStateDescription(state: StageState): String =
    when (state) {
        StageState.DONE -> stringResource(R.string.onboarding_stage_done)
        StageState.NOW -> stringResource(R.string.onboarding_stage_now)
        StageState.PENDING -> stringResource(R.string.onboarding_stage_pending)
    }

@Preview(showBackground = true, widthDp = 360, heightDp = 780)
@Composable
internal fun LearningScreenPreview() {
    PuriyumTheme {
        LearningScreen(
            state = LearningUiState(percent = 62, totalTakes = 48, totalPhrases = 24, isRunning = true),
            onEvent = {},
        )
    }
}
