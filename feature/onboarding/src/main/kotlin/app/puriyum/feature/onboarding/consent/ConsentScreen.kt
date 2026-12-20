package app.puriyum.feature.onboarding.consent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.data.usecase.LearningLocation
import app.puriyum.core.designsystem.components.ChoiceCard
import app.puriyum.core.designsystem.components.PrimaryButton
import app.puriyum.core.designsystem.components.StepHeader
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.model.SetupBy
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.feature.onboarding.OnboardingConstants
import app.puriyum.feature.onboarding.R

private val REASSURE_ICON_BOX = 44.dp
private val CHECKBOX_VISUAL_SIZE = 28.dp

/** Stateful entry point for screen 02 (Privacy and consent). */
@Composable
public fun ConsentRoute(
    onNavigateToChoosePhrases: () -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: ConsentViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                ConsentUiEffect.NavigateToChoosePhrases -> onNavigateToChoosePhrases()
                ConsentUiEffect.NavigateBack -> onNavigateBack()
            }
        }
    }
    ConsentScreen(state = state, onEvent = viewModel::onEvent)
}

/** Stateless UI for screen 02 (Privacy and consent). */
@Composable
public fun ConsentScreen(
    state: ConsentUiState,
    onEvent: (ConsentUiEvent) -> Unit,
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
            ConsentHeader(onBack = { onEvent(ConsentUiEvent.Back) })
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.s16),
            ) {
                ConsentIntroSection()
                ReassuranceList(learningLocation = state.learningLocation)
                SetupBySection(
                    selected = state.setupBy,
                    onSelect = { onEvent(ConsentUiEvent.SelectSetupBy(it)) },
                )
                DisplayNameField(
                    value = state.displayName,
                    onValueChange = { onEvent(ConsentUiEvent.DisplayNameChanged(it)) },
                )
                ConsentCheckboxRow(
                    checked = state.consentChecked,
                    onCheckedChange = { onEvent(ConsentUiEvent.ConsentCheckedChanged(it)) },
                )
            }
            PrimaryButton(
                text = stringResource(R.string.onboarding_consent_continue),
                onClick = { onEvent(ConsentUiEvent.Continue) },
                enabled = state.consentChecked && !state.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ConsentHeader(onBack: () -> Unit) {
    StepHeader(
        step = OnboardingConstants.STEP_CONSENT,
        total = OnboardingConstants.TOTAL_STEPS,
        onBack = onBack,
        backContentDescription = stringResource(R.string.onboarding_back_cd),
        stepLabel =
            stringResource(
                R.string.onboarding_step_label,
                OnboardingConstants.STEP_CONSENT,
                OnboardingConstants.TOTAL_STEPS,
            ),
    )
}

@Composable
private fun ConsentIntroSection() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        BilingualText(
            primary = stringResource(R.string.onboarding_consent_title),
            secondary = enSub(R.string.onboarding_consent_title_en_sub),
            primaryStyle = PuriyumTheme.typography.title,
        )
        PuriyumText(
            stringResource(R.string.onboarding_consent_sub),
            style = PuriyumTheme.typography.body,
            color = PuriyumTheme.colors.inkSubtle,
        )
    }
}

@Composable
private fun ReassuranceList(learningLocation: LearningLocation) {
    val learnTitleRes =
        if (learningLocation == LearningLocation.AI_CHIP) {
            R.string.onboarding_learned_ai_chip
        } else {
            R.string.onboarding_learned_this_phone
        }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
        ReassuranceRow(
            icon = Icons.Filled.Mic,
            title = stringResource(R.string.onboarding_reassure_record_title),
            body = stringResource(R.string.onboarding_reassure_record_body),
        )
        ReassuranceRow(
            icon = Icons.Filled.Memory,
            title = stringResource(learnTitleRes),
            body = stringResource(R.string.onboarding_reassure_learn_body),
        )
        ReassuranceRow(
            icon = Icons.Filled.DeleteOutline,
            title = stringResource(R.string.onboarding_reassure_delete_title),
            body = stringResource(R.string.onboarding_reassure_delete_body),
        )
    }
}

@Composable
private fun ReassuranceRow(
    icon: ImageVector,
    title: String,
    body: String,
) {
    val colors = PuriyumTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = PuriyumTheme.shapes.card,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.line),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.s16, vertical = Spacing.s12),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(REASSURE_ICON_BOX).background(colors.yellowSoft, PuriyumTheme.shapes.button),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = colors.ink)
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
                PuriyumText(title, style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold))
                PuriyumText(body, style = PuriyumTheme.typography.bodyEn, color = colors.inkMuted)
            }
        }
    }
}

@Composable
private fun SetupBySection(
    selected: SetupBy,
    onSelect: (SetupBy) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        BilingualText(
            primary = stringResource(R.string.onboarding_who_setup),
            secondary = enSub(R.string.onboarding_who_setup_en_sub),
            primaryStyle = PuriyumTheme.typography.label,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
        ) {
            SetupByCard(
                primary = stringResource(R.string.onboarding_who_self),
                secondary = enSub(R.string.onboarding_who_self_en_sub),
                selected = selected == SetupBy.SELF,
                onClick = { onSelect(SetupBy.SELF) },
                modifier = Modifier.weight(1f),
            )
            SetupByCard(
                primary = stringResource(R.string.onboarding_who_therapist),
                secondary = enSub(R.string.onboarding_who_therapist_en_sub),
                selected = selected == SetupBy.THERAPIST,
                onClick = { onSelect(SetupBy.THERAPIST) },
                modifier = Modifier.weight(1f),
            )
            SetupByCard(
                primary = stringResource(R.string.onboarding_who_family),
                secondary = enSub(R.string.onboarding_who_family_en_sub),
                selected = selected == SetupBy.FAMILY,
                onClick = { onSelect(SetupBy.FAMILY) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SetupByCard(
    primary: String,
    secondary: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ChoiceCard(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        minHeight = TouchTarget.large,
    ) {
        BilingualText(
            primary = primary,
            secondary = secondary,
            primaryStyle = PuriyumTheme.typography.label,
            secondaryStyle = PuriyumTheme.typography.tag,
        )
    }
}

@Composable
private fun DisplayNameField(
    value: String,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = PuriyumTheme.shapes.button,
        label = { PuriyumText(stringResource(R.string.onboarding_name_label)) },
        placeholder = {
            PuriyumText(
                stringResource(R.string.onboarding_name_hint),
                color = PuriyumTheme.colors.inkMuted,
            )
        },
    )
}

@Composable
private fun ConsentCheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = PuriyumTheme.colors
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = TouchTarget.minimum)
                .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange),
        shape = PuriyumTheme.shapes.card,
        color = colors.surface,
        border = BorderStroke(if (checked) 2.dp else 1.dp, if (checked) colors.ink else colors.line),
    ) {
        Row(
            modifier = Modifier.padding(Spacing.s16),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ConsentCheckboxMark(checked = checked)
            BilingualText(
                primary = stringResource(R.string.onboarding_consent_check),
                secondary = enSub(R.string.onboarding_consent_check_en_sub),
                primaryStyle = PuriyumTheme.typography.body,
            )
        }
    }
}

@Composable
private fun ConsentCheckboxMark(checked: Boolean) {
    val colors = PuriyumTheme.colors
    Box(
        modifier =
            Modifier
                .size(CHECKBOX_VISUAL_SIZE)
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

@Preview(showBackground = true, widthDp = 360, heightDp = 780)
@Composable
internal fun ConsentScreenPreview() {
    PuriyumTheme {
        ConsentScreen(
            state = ConsentUiState(learningLocation = LearningLocation.THIS_PHONE, consentChecked = false),
            onEvent = {},
        )
    }
}
