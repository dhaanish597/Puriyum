package app.puriyum.feature.onboarding.record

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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import app.puriyum.core.designsystem.components.TagData
import app.puriyum.core.designsystem.components.TagKind
import app.puriyum.core.designsystem.components.Waveform
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseSource
import app.puriyum.core.ui.permission.openAppSettings
import app.puriyum.core.ui.permission.rememberRecordAudioPermissionState
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.feature.onboarding.OnboardingConstants
import app.puriyum.feature.onboarding.R
import kotlinx.collections.immutable.persistentListOf

private val PERM_ICON_SIZE = 56.dp

/** Stateful entry point for screen 04 (Record a phrase). Stops capture on ON_STOP (INV-08). */
@Composable
public fun RecordRoute(
    onNavigateToLearning: () -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: RecordViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permissionState =
        rememberRecordAudioPermissionState { granted ->
            viewModel.onEvent(RecordUiEvent.PermissionChanged(granted))
        }
    LaunchedEffect(permissionState.isGranted) {
        viewModel.onEvent(RecordUiEvent.PermissionChanged(permissionState.isGranted))
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onEvent(RecordUiEvent.StopRecording)
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                RecordUiEffect.RequestPermission -> permissionState.request()
                RecordUiEffect.NavigateToLearning -> onNavigateToLearning()
                RecordUiEffect.NavigateBack -> onNavigateBack()
            }
        }
    }
    if (!permissionState.isGranted && state.message == RecordMessage.PERMISSION_DENIED) {
        PermissionDeniedScreen(
            needsSettings = permissionState.needsSettings,
            onRequestPermission = { permissionState.request() },
            onOpenSettings = { context.openAppSettings() },
            onBack = { viewModel.onEvent(RecordUiEvent.Back) },
        )
    } else {
        RecordScreen(state = state, onEvent = viewModel::onEvent)
    }
}

/** Stateless UI for screen 04 (Record a phrase). */
@Composable
public fun RecordScreen(
    state: RecordUiState,
    onEvent: (RecordUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = PuriyumTheme.colors.bg) {
        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = PuriyumTheme.colors.yellow)
            }
        } else {
            RecordContent(state = state, onEvent = onEvent)
        }
    }
}

@Composable
private fun RecordContent(
    state: RecordUiState,
    onEvent: (RecordUiEvent) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.screenTop),
        verticalArrangement = Arrangement.spacedBy(Spacing.s16),
    ) {
        RecordHeaderSection(state = state, onBack = { onEvent(RecordUiEvent.Back) })
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.s16),
        ) {
            state.currentPhrase?.let { phrase ->
                RecordPhraseSection(phrase = phrase)
            }
            TakeSlotsRow(slots = state.takeSlots)
            RecordStatusAndWaveform(state = state)
            RecordMicSection(state = state, onToggle = { onEvent(RecordUiEvent.ToggleRecording) })
            PuriyumText(
                stringResource(R.string.onboarding_record_reassure),
                style = PuriyumTheme.typography.bodyEn,
                color = PuriyumTheme.colors.inkMuted,
                textAlign = TextAlign.Center,
            )
        }
        RecordBottomButtons(state = state, onEvent = onEvent)
    }
}

@Composable
private fun RecordHeaderSection(
    state: RecordUiState,
    onBack: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        StepHeader(
            step = OnboardingConstants.STEP_RECORD,
            total = OnboardingConstants.TOTAL_STEPS,
            onBack = onBack,
            backContentDescription = stringResource(R.string.onboarding_back_cd),
            stepLabel =
                stringResource(
                    R.string.onboarding_step_label,
                    OnboardingConstants.STEP_RECORD,
                    OnboardingConstants.TOTAL_STEPS,
                ),
        )
        if (state.phrases.isNotEmpty()) {
            PuriyumText(
                stringResource(
                    R.string.onboarding_record_progress,
                    state.currentIndex + 1,
                    state.phrases.size,
                    state.estimatedMinutesLeft,
                ),
                style = PuriyumTheme.typography.label,
                color = PuriyumTheme.colors.inkSubtle,
            )
        }
    }
}

@Composable
private fun RecordPhraseSection(phrase: Phrase) {
    val medicineLabel = stringResource(R.string.onboarding_medicine_tag)
    val tag = if (phrase.critical) TagData(TagKind.MEDICINE, medicineLabel) else null
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        if (phrase.critical) {
            PuriyumText(
                stringResource(R.string.onboarding_record_critical_note),
                style = PuriyumTheme.typography.label,
                color = PuriyumTheme.colors.red,
            )
        }
        PhraseCard(ta = phrase.textTa, en = phrase.textEn, tag = tag)
        val promptRes =
            if (phrase.critical) {
                R.string.onboarding_record_say_three
            } else {
                R.string.onboarding_record_say_twice
            }
        val promptSubRes =
            if (phrase.critical) {
                R.string.onboarding_record_say_three_en_sub
            } else {
                R.string.onboarding_record_say_twice_en_sub
            }
        BilingualText(
            primary = stringResource(promptRes),
            secondary = enSub(promptSubRes),
            primaryStyle = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun TakeSlotsRow(slots: List<TakeSlot>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        slots.forEach { slot ->
            TakeSlotCard(slot = slot, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun TakeSlotCard(
    slot: TakeSlot,
    modifier: Modifier = Modifier,
) {
    val colors = PuriyumTheme.colors
    val container = takeSlotContainer(slot.status)
    val waveColor = takeSlotWaveColor(slot.status)
    val bars =
        slot.waveform.ifEmpty {
            List(OnboardingConstants.TAKE_WAVEFORM_BARS) {
                if (slot.status == TakeSlotStatus.ACCEPTED) ACCEPTED_BAR_LEVEL else 0f
            }
        }
    Surface(
        modifier = modifier,
        shape = PuriyumTheme.shapes.button,
        color = container,
        border = BorderStroke(1.dp, if (slot.status == TakeSlotStatus.RECORDING) colors.ink else colors.line),
    ) {
        TakeSlotBody(slot = slot, bars = bars, waveColor = waveColor)
    }
}

@Composable
private fun takeSlotContainer(status: TakeSlotStatus) =
    when (status) {
        TakeSlotStatus.ACCEPTED -> PuriyumTheme.colors.greenSoft
        TakeSlotStatus.RECORDING -> PuriyumTheme.colors.yellowSoft
        TakeSlotStatus.EMPTY -> PuriyumTheme.colors.surface
    }

@Composable
private fun takeSlotWaveColor(status: TakeSlotStatus) =
    when (status) {
        TakeSlotStatus.ACCEPTED -> PuriyumTheme.colors.green
        TakeSlotStatus.RECORDING -> PuriyumTheme.colors.ink
        TakeSlotStatus.EMPTY -> PuriyumTheme.colors.wave
    }

@Composable
private fun TakeSlotBody(
    slot: TakeSlot,
    bars: List<Float>,
    waveColor: androidx.compose.ui.graphics.Color,
) {
    Column(
        modifier = Modifier.padding(Spacing.s12),
        verticalArrangement = Arrangement.spacedBy(Spacing.s8),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.s4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PuriyumText(
                stringResource(R.string.onboarding_take_label, slot.index + 1),
                style = PuriyumTheme.typography.label,
            )
            if (slot.status == TakeSlotStatus.ACCEPTED) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = PuriyumTheme.colors.green,
                )
            }
        }
        Waveform(levels = bars, color = waveColor, height = 24.dp, barWidth = 4.dp, barGap = 3.dp)
    }
}

@Composable
private fun RecordStatusAndWaveform(state: RecordUiState) {
    val colors = PuriyumTheme.colors
    val messageText = state.message?.let { stringResource(recordMessageRes(it)) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        Waveform(
            levels = state.liveLevels.ifEmpty { List(OnboardingConstants.WAVEFORM_BAR_COUNT) { 0f } },
            color = if (state.isRecording) colors.ink else colors.wave,
            modifier = Modifier.fillMaxWidth(),
            contentDescription = stringResource(R.string.onboarding_waveform_cd),
        )
        if (state.isRecording) {
            BilingualText(
                primary = stringResource(R.string.onboarding_listening),
                secondary = enSub(R.string.onboarding_listening_en_sub),
                primaryStyle = PuriyumTheme.typography.label,
                textAlign = TextAlign.Center,
            )
        } else if (messageText != null) {
            Surface(
                shape = PuriyumTheme.shapes.button,
                color = colors.redSoft,
                border = BorderStroke(1.dp, colors.red),
            ) {
                PuriyumText(
                    messageText,
                    modifier = Modifier.padding(horizontal = Spacing.s16, vertical = Spacing.s8),
                    style = PuriyumTheme.typography.label,
                    color = colors.red,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun RecordMicSection(
    state: RecordUiState,
    onToggle: () -> Unit,
) {
    val micState =
        when {
            state.isLowStorage -> MicState.DISABLED
            state.isRecording -> MicState.LISTENING
            else -> MicState.IDLE
        }
    val description =
        stringResource(
            if (state.isRecording) R.string.onboarding_mic_stop_cd else R.string.onboarding_mic_start_cd,
        )
    Box(modifier = Modifier.padding(vertical = Spacing.s12), contentAlignment = Alignment.Center) {
        MicButton(
            size = TouchTarget.mic,
            state = micState,
            level = state.currentLevel,
            onClick = onToggle,
            contentDescription = description,
        )
    }
}

@Composable
private fun RecordBottomButtons(
    state: RecordUiState,
    onEvent: (RecordUiEvent) -> Unit,
) {
    val nextLabel =
        stringResource(
            if (state.isLastPhrase) R.string.onboarding_finish_recording else R.string.onboarding_next_phrase,
        )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        SecondaryButton(
            text = stringResource(R.string.onboarding_record_again),
            onClick = { onEvent(RecordUiEvent.RecordAgain) },
            enabled = state.acceptedTakesCount > 0 || state.isRecording,
            modifier = Modifier.weight(1f),
        )
        PrimaryButton(
            text = nextLabel,
            onClick = { onEvent(RecordUiEvent.NextPhrase) },
            enabled = state.canAdvance && !state.isRecording,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun PermissionDeniedScreen(
    needsSettings: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = PuriyumTheme.colors.bg) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.screenTop),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            StepHeader(
                step = OnboardingConstants.STEP_RECORD,
                total = OnboardingConstants.TOTAL_STEPS,
                onBack = onBack,
                backContentDescription = stringResource(R.string.onboarding_back_cd),
                stepLabel =
                    stringResource(
                        R.string.onboarding_step_label,
                        OnboardingConstants.STEP_RECORD,
                        OnboardingConstants.TOTAL_STEPS,
                    ),
            )
            PermissionDeniedBody()
            val labelRes = if (needsSettings) R.string.onboarding_open_settings else R.string.onboarding_allow_mic
            PrimaryButton(
                text = stringResource(labelRes),
                onClick = if (needsSettings) onOpenSettings else onRequestPermission,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PermissionDeniedBody() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s16),
    ) {
        Icon(
            Icons.Filled.MicOff,
            contentDescription = null,
            modifier = Modifier.size(PERM_ICON_SIZE),
            tint = PuriyumTheme.colors.ink,
        )
        PuriyumText(
            stringResource(R.string.onboarding_perm_title),
            style = PuriyumTheme.typography.title,
            textAlign = TextAlign.Center,
        )
        PuriyumText(
            stringResource(R.string.onboarding_perm_body),
            style = PuriyumTheme.typography.body,
            color = PuriyumTheme.colors.inkSubtle,
            textAlign = TextAlign.Center,
        )
    }
}

private fun recordMessageRes(message: RecordMessage): Int =
    when (message) {
        RecordMessage.PERMISSION_DENIED -> R.string.onboarding_perm_title
        RecordMessage.LOW_STORAGE -> R.string.onboarding_low_storage
        RecordMessage.DEVICE_UNAVAILABLE -> R.string.onboarding_mic_unavailable
        RecordMessage.INTERRUPTED -> R.string.onboarding_mic_interrupted
        RecordMessage.TOO_SHORT -> R.string.take_too_short
        RecordMessage.TOO_LONG -> R.string.take_too_long
        RecordMessage.TOO_QUIET -> R.string.take_too_quiet
        RecordMessage.CLIPPED -> R.string.take_clipped
        RecordMessage.INCONSISTENT -> R.string.take_inconsistent
        RecordMessage.SAVE_FAILED -> R.string.onboarding_save_failed
    }

private const val ACCEPTED_BAR_LEVEL = 0.45f

@Preview(showBackground = true, widthDp = 360, heightDp = 780)
@Composable
internal fun RecordScreenPreview() {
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
        RecordScreen(
            state =
                RecordUiState(
                    phrases = persistentListOf(sample),
                    takeSlots =
                        persistentListOf(
                            TakeSlot(0, TakeSlotStatus.ACCEPTED),
                            TakeSlot(1, TakeSlotStatus.EMPTY),
                            TakeSlot(2, TakeSlotStatus.EMPTY),
                        ),
                    isLoading = false,
                ),
            onEvent = {},
        )
    }
}
