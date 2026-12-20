package app.puriyum.feature.care.pin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.designsystem.components.PinDots
import app.puriyum.core.designsystem.components.PinPad
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.feature.care.R

/** Stateful route for the caregiver PIN gate. */
@Composable
public fun CaregiverPinRoute(
    onUnlocked: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onBack: () -> Unit,
    viewModel: CaregiverPinViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                CaregiverPinEffect.Unlocked -> onUnlocked()
            }
        }
    }
    CaregiverPinScreen(
        state = state,
        onDigit = viewModel::onDigit,
        onBackspace = viewModel::onBackspace,
        onOpenPrivacy = onOpenPrivacy,
        onBack = onBack,
    )
}

/** Stateless screen for creating, confirming, or unlocking the 4-digit caregiver PIN. */
@Composable
public fun CaregiverPinScreen(
    state: CaregiverPinUiState,
    onDigit: (Int) -> Unit,
    onBackspace: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PuriyumTheme.colors
    Scaffold(modifier = modifier.fillMaxSize(), containerColor = colors.bg) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.s16),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.s16),
        ) {
            PinTopBar(onBack = onBack)
            PinHeading(mode = state.mode)
            PinDots(
                entered = state.entry.digits.length,
                contentDescription = stringResource(R.string.care_pin_dots_cd, state.entry.digits.length),
            )
            PinFeedbackText(message = state.message)
            Spacer(Modifier.height(Spacing.s8))
            PinPad(
                onDigit = { digit -> if (!state.isInputDisabled) onDigit(digit) },
                onBackspace = { if (!state.isInputDisabled) onBackspace() },
                backspaceContentDescription = stringResource(R.string.care_pin_backspace_cd),
            )
            if (state.mode == PinMode.UNLOCK) {
                PinForgotFooter(onOpenPrivacy = onOpenPrivacy)
            }
        }
    }
}

@Composable
private fun PinTopBar(onBack: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.size(TouchTarget.minimum)) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.care_back_cd),
                tint = PuriyumTheme.colors.ink,
            )
        }
    }
}

@Composable
private fun PinHeading(mode: PinMode) {
    val titlePair =
        when (mode) {
            PinMode.CREATE -> R.string.care_pin_title_create to R.string.care_pin_title_create_en_sub
            PinMode.CONFIRM -> R.string.care_pin_title_confirm to R.string.care_pin_title_confirm_en_sub
            PinMode.UNLOCK, PinMode.LOADING -> R.string.care_pin_title_unlock to R.string.care_pin_title_unlock_en_sub
        }
    val subId =
        when (mode) {
            PinMode.CREATE -> R.string.care_pin_sub_create
            PinMode.CONFIRM -> R.string.care_pin_sub_confirm
            PinMode.UNLOCK, PinMode.LOADING -> R.string.care_pin_sub_unlock
        }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        BilingualText(
            primary = stringResource(titlePair.first),
            secondary = enSub(titlePair.second),
            primaryStyle = PuriyumTheme.typography.title,
            textAlign = TextAlign.Center,
        )
        PuriyumText(
            text = stringResource(subId),
            style = PuriyumTheme.typography.bodyEn,
            color = PuriyumTheme.colors.inkMuted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PinFeedbackText(message: PinMessage?) {
    val text =
        when (message) {
            is PinMessage.Wrong -> stringResource(R.string.care_pin_wrong_count, message.failCount, message.maxAttempts)
            PinMessage.Mismatch -> stringResource(R.string.care_pin_mismatch)
            is PinMessage.Locked -> stringResource(R.string.care_pin_locked, message.remainingSeconds)
            null -> ""
        }
    PuriyumText(
        text = text,
        style = PuriyumTheme.typography.body,
        color = PuriyumTheme.colors.red,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun PinForgotFooter(onOpenPrivacy: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.s8),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s4),
    ) {
        PuriyumText(
            text = stringResource(R.string.care_pin_forgot),
            style = PuriyumTheme.typography.bodyEn,
            color = PuriyumTheme.colors.inkMuted,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onOpenPrivacy) {
            PuriyumText(
                text = stringResource(R.string.care_pin_go_privacy),
                style = PuriyumTheme.typography.label,
                color = PuriyumTheme.colors.ink,
            )
        }
    }
}
