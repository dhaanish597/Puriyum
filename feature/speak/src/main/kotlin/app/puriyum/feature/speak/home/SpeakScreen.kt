package app.puriyum.feature.speak.home

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.designsystem.components.BottomNav
import app.puriyum.core.designsystem.components.BottomNavTab
import app.puriyum.core.designsystem.components.MicButton
import app.puriyum.core.designsystem.components.MicState
import app.puriyum.core.designsystem.components.OfflinePill
import app.puriyum.core.designsystem.components.SecondaryButton
import app.puriyum.core.designsystem.components.Waveform
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseSource
import app.puriyum.core.model.Source
import app.puriyum.core.ui.input.ClickEvent
import app.puriyum.core.ui.input.dwellClickable
import app.puriyum.core.ui.permission.openAppSettings
import app.puriyum.core.ui.permission.rememberRecordAudioPermissionState
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.feature.speak.R
import app.puriyum.feature.speak.SpeakConstants
import app.puriyum.feature.speak.speakBottomNavLabels
import kotlinx.collections.immutable.persistentListOf

/** Stateful entry point for Speak home (screen 06). Stops capture on ON_STOP (INV-08). */
@Composable
public fun SpeakRoute(
    navigator: SpeakNavigator,
    viewModel: SpeakViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val permissionState =
        rememberRecordAudioPermissionState { granted ->
            viewModel.onEvent(if (granted) SpeakUiEvent.ToggleListening else SpeakUiEvent.PermissionDenied)
        }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onEvent(SpeakUiEvent.StopListening) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            handleSpeakEffect(effect, { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }, navigator)
        }
    }
    SpeakScreen(
        state = state,
        onMicTap = { onSpeakMicTap(state, permissionState, viewModel::onEvent) },
        onOpenSettings = { context.openAppSettings() },
        onRequestPermission = { permissionState.request() },
        needsSettings = permissionState.needsSettings,
        onInstallTts = { launchInstallTtsData(context) },
        onEvent = viewModel::onEvent,
        onBottomNav = { tab -> handleSpeakBottomNav(tab, navigator) },
        onOpenCaregiverPin = navigator.onNavigateToCaregiverPin,
    )
}

private fun onSpeakMicTap(
    state: SpeakUiState,
    permissionState: app.puriyum.core.ui.permission.RecordAudioPermissionState,
    onEvent: (SpeakUiEvent) -> Unit,
) {
    when {
        permissionState.isGranted || state.isRecording -> onEvent(SpeakUiEvent.ToggleListening)
        permissionState.needsSettings -> onEvent(SpeakUiEvent.PermissionDenied)
        else -> permissionState.request()
    }
}

private fun handleSpeakBottomNav(
    tab: BottomNavTab,
    navigator: SpeakNavigator,
) {
    when (tab) {
        BottomNavTab.SPEAK -> Unit
        BottomNavTab.PHRASES -> navigator.onNavigateToBoard()
        BottomNavTab.HISTORY -> navigator.onNavigateToHistory()
        BottomNavTab.PRIVACY -> navigator.onNavigateToPrivacy()
    }
}

private fun handleSpeakEffect(
    effect: SpeakUiEffect,
    onHaptic: () -> Unit,
    navigator: SpeakNavigator,
) {
    when (effect) {
        SpeakUiEffect.HapticConfirm -> onHaptic()
        is SpeakUiEffect.NavigateToDidYouMean -> navigator.onNavigateToDidYouMean(effect.utteranceId)
        is SpeakUiEffect.NavigateToNotSure -> navigator.onNavigateToNotSure(effect.utteranceId)
        is SpeakUiEffect.NavigateToMedicineCheck -> navigator.onNavigateToMedicineCheck(effect.phraseId, effect.source)
        is SpeakUiEffect.NavigateToConversation -> navigator.onNavigateToConversation(effect.phraseId)
        SpeakUiEffect.NavigateToBoard -> navigator.onNavigateToBoard()
    }
}

private fun launchInstallTtsData(context: android.content.Context) {
    try {
        val intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Device has no TTS installer activity; banner remains visible without crashing.
    }
}

/** Stateless UI for Speak home (screen 06) and its optional HeardYou confirmation sheet. */
@Composable
@Suppress("LongParameterList")
public fun SpeakScreen(
    state: SpeakUiState,
    onMicTap: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestPermission: () -> Unit,
    needsSettings: Boolean,
    onInstallTts: () -> Unit,
    onEvent: (SpeakUiEvent) -> Unit,
    onBottomNav: (BottomNavTab) -> Unit,
    onOpenCaregiverPin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = PuriyumTheme.colors.bg) {
        Column(modifier = Modifier.fillMaxSize()) {
            SpeakScrollBody(
                state,
                onMicTap,
                onOpenSettings,
                onRequestPermission,
                needsSettings,
                onInstallTts,
                onEvent,
                onOpenCaregiverPin,
            )
            BottomNav(BottomNavTab.SPEAK, speakBottomNavLabels(), onBottomNav)
        }
    }
    state.heardYou?.let { heard ->
        HeardYouSheet(
            heardYou = heard,
            onSayIt = { origin -> onEvent(SpeakUiEvent.ConfirmHeardYou(origin)) },
            onNotThisOne = { onEvent(SpeakUiEvent.RejectHeardYou) },
            onDismiss = { onEvent(SpeakUiEvent.DismissHeardYou) },
        )
    }
}

@Composable
@Suppress("LongParameterList")
private fun ColumnScope.SpeakScrollBody(
    state: SpeakUiState,
    onMicTap: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestPermission: () -> Unit,
    needsSettings: Boolean,
    onInstallTts: () -> Unit,
    onEvent: (SpeakUiEvent) -> Unit,
    onOpenCaregiverPin: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.screenTop),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s16),
    ) {
        SpeakHeader(state = state, onOpenCaregiverPin = onOpenCaregiverPin)
        if (state.ttsMissing) TtsMissingBanner(onInstallTts = onInstallTts)
        if (state.message == SpeakMessage.PERMISSION_DENIED) {
            PermissionDeniedCard(needsSettings, onOpenSettings, onRequestPermission)
        }
        SpeakCenterMicSection(state = state, onMicTap = onMicTap)
        Spacer(Modifier.weight(1f, fill = true))
        SaidOftenSection(state = state, onEvent = onEvent)
    }
}

@Composable
private fun SpeakHeader(
    state: SpeakUiState,
    onOpenCaregiverPin: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        SpeakGreeting(state = state, modifier = Modifier.weight(1f))
        IconButton(onClick = onOpenCaregiverPin, modifier = Modifier.size(TouchTarget.minimum)) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = stringResource(R.string.speak_caregiver_cd),
                tint = PuriyumTheme.colors.inkSubtle,
            )
        }
    }
}

@Composable
private fun SpeakGreeting(
    state: SpeakUiState,
    modifier: Modifier = Modifier,
) {
    val greeting =
        if (state.displayName.isNullOrBlank()) {
            stringResource(R.string.speak_hello)
        } else {
            stringResource(R.string.speak_hello_name, state.displayName)
        }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        PuriyumText(greeting, style = PuriyumTheme.typography.title)
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OfflinePill(stringResource(R.string.speak_offline_ready))
            PuriyumText(
                stringResource(R.string.speak_phrases_learned, state.learnedCount),
                style = PuriyumTheme.typography.label,
                color = PuriyumTheme.colors.inkMuted,
            )
        }
    }
}

@Composable
private fun TtsMissingBanner(onInstallTts: () -> Unit) {
    val colors = PuriyumTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = PuriyumTheme.shapes.button,
        color = colors.yellowSoft,
        border = BorderStroke(1.dp, colors.ink),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.s12),
            verticalArrangement = Arrangement.spacedBy(Spacing.s8),
        ) {
            PuriyumText(
                stringResource(R.string.speak_tts_missing_banner),
                style = PuriyumTheme.typography.label,
                color = colors.ink,
            )
            SecondaryButton(
                text = stringResource(R.string.speak_tts_install),
                onClick = onInstallTts,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PermissionDeniedCard(
    needsSettings: Boolean,
    onOpenSettings: () -> Unit,
    onRequestPermission: () -> Unit,
) {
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
                stringResource(R.string.speak_perm_title),
                style = PuriyumTheme.typography.heading,
                color = colors.red,
            )
            PuriyumText(
                stringResource(R.string.speak_perm_body),
                style = PuriyumTheme.typography.body,
                color = colors.ink,
            )
            SecondaryButton(
                text =
                    stringResource(
                        if (needsSettings) R.string.speak_open_settings else R.string.speak_grant_permission,
                    ),
                onClick = if (needsSettings) onOpenSettings else onRequestPermission,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SpeakCenterMicSection(
    state: SpeakUiState,
    onMicTap: () -> Unit,
) {
    val colors = PuriyumTheme.colors
    Spacer(Modifier.height(Spacing.s8))
    SpeakMicAndWave(state = state, onMicTap = onMicTap)
    SpeakPromptLabel(state = state)
    if (state.isRecording) {
        SecondaryButton(stringResource(R.string.speak_im_done), onMicTap, Modifier.fillMaxWidth())
    }
    state.message?.takeIf { it != SpeakMessage.PERMISSION_DENIED }?.let { message ->
        PuriyumText(
            stringResource(speakMessageRes(message)),
            style = PuriyumTheme.typography.label,
            color = colors.red,
            textAlign = TextAlign.Center,
        )
    }
    PuriyumText(
        stringResource(R.string.speak_helper),
        style = PuriyumTheme.typography.bodyEn,
        color = colors.inkMuted,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun SpeakMicAndWave(
    state: SpeakUiState,
    onMicTap: () -> Unit,
) {
    val micState =
        when {
            state.isChecking -> MicState.DISABLED
            state.isRecording -> MicState.LISTENING
            else -> MicState.IDLE
        }
    val cd = stringResource(if (state.isRecording) R.string.speak_mic_stop_cd else R.string.speak_mic_start_cd)
    MicButton(TouchTarget.micHome, micState, state.currentLevel, onMicTap, cd)
    Waveform(
        levels = state.liveLevels.ifEmpty { List(SpeakConstants.WAVEFORM_BAR_COUNT) { 0f } },
        color = if (state.isRecording) PuriyumTheme.colors.ink else PuriyumTheme.colors.wave,
        modifier = Modifier.fillMaxWidth(),
        contentDescription = stringResource(R.string.speak_waveform_cd),
    )
}

@Composable
private fun SpeakPromptLabel(state: SpeakUiState) {
    when {
        state.isChecking -> {
            PuriyumText(stringResource(R.string.speak_checking), style = PuriyumTheme.typography.heading)
        }

        state.isRecording -> {
            BilingualText(
                primary = stringResource(R.string.speak_listening),
                secondary = enSub(R.string.speak_listening_en_sub),
                primaryStyle = PuriyumTheme.typography.heading,
                textAlign = TextAlign.Center,
            )
        }

        else -> {
            BilingualText(
                primary = stringResource(R.string.speak_tap_to_speak),
                secondary = enSub(R.string.speak_tap_to_speak_en_sub),
                primaryStyle = PuriyumTheme.typography.heading,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SaidOftenSection(
    state: SpeakUiState,
    onEvent: (SpeakUiEvent) -> Unit,
) {
    val colors = PuriyumTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        PuriyumText(
            stringResource(R.string.speak_said_often),
            style = PuriyumTheme.typography.label,
            color = colors.inkSubtle,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
        ) {
            state.saidOften.forEach { phrase ->
                SaidOftenTile(
                    phrase = phrase,
                    dwellEnabled = state.dwellEnabled,
                    dwellMs = state.dwellMs.toLong(),
                    onClick = { onEvent(SpeakUiEvent.SelectSaidOften(phrase.id, ClickEvent)) },
                    modifier = Modifier.weight(1f),
                )
            }
            AllPhrasesTile(
                onClick = { onEvent(SpeakUiEvent.OpenBoard) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SaidOftenTile(
    phrase: Phrase,
    dwellEnabled: Boolean,
    dwellMs: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PuriyumTheme.colors
    Surface(
        modifier =
            modifier
                .heightIn(min = TouchTarget.primary)
                .dwellClickable(enabled = dwellEnabled, dwellMs = dwellMs, onClick = onClick),
        shape = PuriyumTheme.shapes.button,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.line),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.s12),
            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
        ) {
            PuriyumText(
                phrase.textTa,
                style = PuriyumTheme.typography.label,
                color = colors.ink,
                maxLines = 2,
            )
            PuriyumText(
                phrase.textEn,
                style = PuriyumTheme.typography.bodyEn,
                color = colors.inkMuted,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun AllPhrasesTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PuriyumTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = TouchTarget.primary),
        shape = PuriyumTheme.shapes.button,
        color = colors.yellowSoft,
        border = BorderStroke(1.dp, colors.lineStrong),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.s12),
            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
        ) {
            PuriyumText(
                stringResource(R.string.speak_all_phrases),
                style = PuriyumTheme.typography.label.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.yellowInk,
                maxLines = 2,
            )
            enSub(R.string.speak_all_phrases_en_sub)?.let { sub ->
                PuriyumText(sub, style = PuriyumTheme.typography.bodyEn, color = colors.ink)
            }
        }
    }
}

private fun speakMessageRes(message: SpeakMessage): Int =
    when (message) {
        SpeakMessage.TOO_SHORT -> R.string.speak_too_short
        SpeakMessage.NO_MODEL -> R.string.speak_no_model
        SpeakMessage.PERMISSION_DENIED -> R.string.speak_perm_title
        SpeakMessage.DEVICE_UNAVAILABLE -> R.string.speak_mic_unavailable
        SpeakMessage.INTERRUPTED -> R.string.speak_mic_interrupted
    }

@Preview(showBackground = true, widthDp = 360, heightDp = 760)
@Composable
internal fun SpeakScreenPreview() {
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
                usageCount = 4,
            )
        SpeakScreen(
            state =
                SpeakUiState(
                    displayName = "Murugan",
                    learnedCount = 24,
                    saidOften = persistentListOf(sample),
                    liveLevels = persistentListOf(),
                ),
            onMicTap = {},
            onOpenSettings = {},
            onRequestPermission = {},
            needsSettings = false,
            onInstallTts = {},
            onEvent = {},
            onBottomNav = {},
            onOpenCaregiverPin = {},
        )
    }
}
