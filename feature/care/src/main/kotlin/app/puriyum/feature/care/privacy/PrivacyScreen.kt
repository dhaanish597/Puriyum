@file:Suppress("MatchingDeclarationName")

package app.puriyum.feature.care.privacy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.data.usecase.LearningLocation
import app.puriyum.core.designsystem.components.BottomNavTab
import app.puriyum.core.designsystem.components.ConfirmDialog
import app.puriyum.core.designsystem.components.DangerButton
import app.puriyum.core.designsystem.components.SecondaryButton
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.speech.CaptionAvailability
import app.puriyum.core.speech.TtsStatus
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.feature.care.CareBottomNav
import app.puriyum.feature.care.CareCard
import app.puriyum.feature.care.CareInfoRow
import app.puriyum.feature.care.R

/** Navigation callbacks for screen 14 (`PrivacyScreen`). */
public data class PrivacyNavigator(
    val onOpenSpeak: () -> Unit,
    val onOpenBoard: () -> Unit,
    val onOpenHistory: () -> Unit,
    val onOpenCaregiverPin: () -> Unit,
    val onOpenImportModel: () -> Unit,
    val onOpenOnDeviceAi: () -> Unit,
    val onOpenWelcomeAfterWipe: () -> Unit,
)

/** Stateful route for screen 14 (`Offline and privacy`). */
@Composable
public fun PrivacyRoute(
    navigator: PrivacyNavigator,
    viewModel: PrivacyViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                PrivacyEffect.RestartToWelcome -> navigator.onOpenWelcomeAfterWipe()
            }
        }
    }
    PrivacyScreen(
        state = state,
        navigator = navigator,
        onToggleProof = viewModel::onToggleProof,
        onRequestDeleteAll = viewModel::onRequestDeleteAll,
        onConfirmDeleteAll = viewModel::onConfirmDeleteAll,
        onDismissDeleteDialog = viewModel::onDismissDeleteDialog,
    )
}

/** Stateless screen 14 (`Offline and privacy`). */
@Composable
public fun PrivacyScreen(
    state: PrivacyUiState,
    navigator: PrivacyNavigator,
    onToggleProof: () -> Unit,
    onRequestDeleteAll: () -> Unit,
    onConfirmDeleteAll: () -> Unit,
    onDismissDeleteDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = PuriyumTheme.colors.bg,
        bottomBar = { PrivacyBottomBar(navigator) },
    ) { padding ->
        PrivacyBody(state, navigator, onToggleProof, onRequestDeleteAll, Modifier.padding(padding))
    }
    if (state.showDeleteDialog) {
        ConfirmDialog(
            title = stringResource(R.string.care_privacy_delete_dialog_title),
            message = stringResource(R.string.care_privacy_delete_confirm, state.recordingsCount),
            confirmLabel = stringResource(R.string.care_delete),
            dismissLabel = stringResource(R.string.care_keep),
            onConfirm = onConfirmDeleteAll,
            onDismiss = onDismissDeleteDialog,
            destructive = true,
        )
    }
}

@Composable
private fun PrivacyBottomBar(navigator: PrivacyNavigator) {
    CareBottomNav(
        selected = BottomNavTab.PRIVACY,
        onSelect = { tab ->
            when (tab) {
                BottomNavTab.SPEAK -> navigator.onOpenSpeak()
                BottomNavTab.PHRASES -> navigator.onOpenBoard()
                BottomNavTab.HISTORY -> navigator.onOpenHistory()
                BottomNavTab.PRIVACY -> Unit
            }
        },
    )
}

@Composable
private fun PrivacyBody(
    state: PrivacyUiState,
    navigator: PrivacyNavigator,
    onToggleProof: () -> Unit,
    onRequestDeleteAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.s16),
        verticalArrangement = Arrangement.spacedBy(Spacing.s16),
    ) {
        PrivacyHeader()
        NoInternetProofCard(state.proofExpanded, state.permissions, onToggleProof)
        LiveStatusCard(state)
        MoveModelCard(navigator.onOpenImportModel, navigator.onOpenCaregiverPin)
        LinksSection(navigator.onOpenOnDeviceAi, navigator.onOpenCaregiverPin)
        DeleteSection(state.deleteFailed, state.isDeleting, onRequestDeleteAll)
    }
}

@Composable
private fun PrivacyHeader() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        BilingualText(
            primary = stringResource(R.string.care_privacy_title),
            secondary = enSub(R.string.care_privacy_title_en_sub),
            primaryStyle = PuriyumTheme.typography.title,
        )
        PuriyumText(
            text = stringResource(R.string.care_privacy_hero),
            style = PuriyumTheme.typography.heading,
            color = PuriyumTheme.colors.ink,
        )
    }
}

@Composable
private fun NoInternetProofCard(
    expanded: Boolean,
    permissions: List<String>,
    onToggle: () -> Unit,
) {
    val colors = PuriyumTheme.colors
    CareCard {
        Column(Modifier.padding(Spacing.s16), verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = colors.green)
                PuriyumText(
                    stringResource(R.string.care_privacy_no_internet_title),
                    style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold),
                )
            }
            PuriyumText(
                stringResource(R.string.care_privacy_no_internet_body),
                style = PuriyumTheme.typography.bodyEn,
                color = colors.inkMuted,
            )
            TextButton(onClick = onToggle) {
                PuriyumText(
                    stringResource(if (expanded) R.string.care_privacy_hide_proof else R.string.care_privacy_see_proof),
                    style = PuriyumTheme.typography.label,
                )
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                )
            }
            if (expanded) {
                PermissionProofList(permissions)
            }
        }
    }
}

@Composable
private fun PermissionProofList(permissions: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
        if (permissions.isEmpty()) {
            PuriyumText(
                stringResource(R.string.care_privacy_proof_none),
                style = PuriyumTheme.typography.label,
                color = PuriyumTheme.colors.inkMuted,
            )
        } else {
            permissions.forEach { perm ->
                PuriyumText(
                    text = perm,
                    style = PuriyumTheme.typography.label,
                    color = PuriyumTheme.colors.inkSubtle,
                )
            }
        }
    }
}

@Composable
private fun LiveStatusCard(state: PrivacyUiState) {
    val locationLabel =
        stringResource(
            if (state.learningLocation == LearningLocation.AI_CHIP) {
                R.string.care_privacy_location_ai_chip
            } else {
                R.string.care_privacy_location_this_phone
            },
        )
    val modelValue =
        if (state.activeModelVersion != null) {
            stringResource(R.string.care_privacy_model_value, state.activeModelVersion, locationLabel)
        } else {
            stringResource(R.string.care_privacy_model_none)
        }
    CareCard {
        Column(Modifier.padding(horizontal = Spacing.s16, vertical = Spacing.s8)) {
            CareInfoRow(
                stringResource(R.string.care_privacy_row_recordings),
                stringResource(R.string.care_privacy_recordings_value, state.recordingsCount),
            )
            HorizontalDivider(color = PuriyumTheme.colors.divider)
            CareInfoRow(stringResource(R.string.care_privacy_row_model), modelValue)
            HorizontalDivider(color = PuriyumTheme.colors.divider)
            CareInfoRow(
                stringResource(R.string.care_privacy_row_captions),
                stringResource(captionStatusRes(state.captionAvailability)),
            )
            HorizontalDivider(color = PuriyumTheme.colors.divider)
            CareInfoRow(
                stringResource(R.string.care_privacy_row_tts),
                stringResource(ttsStatusRes(state.ttsStatus)),
            )
        }
    }
}

private fun captionStatusRes(availability: CaptionAvailability): Int =
    when (availability) {
        CaptionAvailability.READY -> R.string.care_privacy_status_on_device
        CaptionAvailability.CHECKING -> R.string.care_privacy_status_checking
        CaptionAvailability.MODEL_MISSING -> R.string.care_privacy_status_install_pack
        CaptionAvailability.UNAVAILABLE -> R.string.care_privacy_status_unavailable
    }

private fun ttsStatusRes(status: TtsStatus): Int =
    when (status) {
        TtsStatus.READY -> R.string.care_privacy_status_on_device
        TtsStatus.INITIALIZING -> R.string.care_privacy_status_checking
        TtsStatus.TAMIL_MISSING -> R.string.care_privacy_status_install_tamil
        TtsStatus.UNAVAILABLE -> R.string.care_privacy_status_unavailable
    }

@Composable
private fun MoveModelCard(
    onOpenImport: () -> Unit,
    onOpenCaregiverPin: () -> Unit,
) {
    CareCard {
        Column(Modifier.padding(Spacing.s16), verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
            PuriyumText(
                stringResource(R.string.care_privacy_move_title),
                style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold),
            )
            PuriyumText(
                stringResource(R.string.care_privacy_move_body),
                style = PuriyumTheme.typography.bodyEn,
                color = PuriyumTheme.colors.inkMuted,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
                SecondaryButton(
                    stringResource(R.string.care_privacy_import_action),
                    onOpenImport,
                    Modifier.weight(1f),
                )
                SecondaryButton(
                    stringResource(R.string.care_privacy_export_action),
                    onOpenCaregiverPin,
                    Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun LinksSection(
    onOpenOnDeviceAi: () -> Unit,
    onOpenCaregiverPin: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        CareCard(onClick = onOpenOnDeviceAi) {
            Column(Modifier.padding(Spacing.s16), verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
                PuriyumText(
                    stringResource(R.string.care_privacy_on_device_ai_title),
                    style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold),
                )
                PuriyumText(
                    stringResource(R.string.care_privacy_on_device_ai_sub),
                    style = PuriyumTheme.typography.bodyEn,
                    color = PuriyumTheme.colors.inkMuted,
                )
            }
        }
        CareCard(onClick = onOpenCaregiverPin) {
            Column(Modifier.padding(Spacing.s16), verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
                PuriyumText(
                    stringResource(R.string.care_privacy_caregiver_title),
                    style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold),
                )
                PuriyumText(
                    stringResource(R.string.care_privacy_caregiver_sub),
                    style = PuriyumTheme.typography.bodyEn,
                    color = PuriyumTheme.colors.inkMuted,
                )
            }
        }
    }
}

@Composable
private fun DeleteSection(
    deleteFailed: Boolean,
    isDeleting: Boolean,
    onRequestDeleteAll: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        if (deleteFailed) {
            PuriyumText(
                stringResource(R.string.care_privacy_delete_failed),
                style = PuriyumTheme.typography.label,
                color = PuriyumTheme.colors.red,
            )
        }
        DangerButton(
            text = stringResource(R.string.care_privacy_delete_all),
            onClick = onRequestDeleteAll,
            enabled = !isDeleting,
            leadingIcon = Icons.Filled.Delete,
            modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.s16),
        )
    }
}
