package app.puriyum.feature.speak.notsure

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.feature.speak.R

/** Stateful entry point for Not sure, no guessing (screen 10, INV-03). */
@Composable
public fun NotSureRoute(
    onNavigateToSpeak: () -> Unit,
    onNavigateToBoard: () -> Unit,
    viewModel: NotSureViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler { viewModel.onEvent(NotSureUiEvent.Back) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                NotSureUiEffect.NavigateToSpeak -> onNavigateToSpeak()
                NotSureUiEffect.NavigateToBoard -> onNavigateToBoard()
            }
        }
    }
    NotSureScreen(state = state, onEvent = viewModel::onEvent)
}

/** Stateless UI for Not sure, no guessing (screen 10). */
@Composable
public fun NotSureScreen(
    state: NotSureUiState,
    onEvent: (NotSureUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = PuriyumTheme.colors.bg) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.screenTop),
            verticalArrangement = Arrangement.spacedBy(Spacing.s16),
        ) {
            NotSureCloseRow(onClose = { onEvent(NotSureUiEvent.Back) })
            NothingSaidBanner()
            BilingualText(
                primary = stringResource(R.string.speak_ns_title),
                secondary = enSub(R.string.speak_ns_title_en_sub),
                primaryStyle = PuriyumTheme.typography.title,
            )
            PuriyumText(
                stringResource(R.string.speak_ns_body),
                style = PuriyumTheme.typography.body,
                color = PuriyumTheme.colors.inkMuted,
            )
            NotSureOptions(state = state, onEvent = onEvent)
        }
    }
}

@Composable
private fun NotSureCloseRow(onClose: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        IconButton(onClick = onClose, modifier = Modifier.size(TouchTarget.minimum)) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.speak_close_cd))
        }
    }
}

@Composable
private fun NotSureOptions(
    state: NotSureUiState,
    onEvent: (NotSureUiEvent) -> Unit,
) {
    val colors = PuriyumTheme.colors
    NotSureActionRow(
        icon = Icons.Filled.Mic,
        iconContainer = colors.yellowSoft,
        iconTint = colors.yellowInk,
        title = stringResource(R.string.speak_ns_again_title),
        subtitle = stringResource(R.string.speak_ns_again_sub),
        onClick = { onEvent(NotSureUiEvent.SayAgain) },
    )
    NotSureActionRow(
        icon = Icons.Filled.GridView,
        iconContainer = colors.chip,
        iconTint = colors.ink,
        title = stringResource(R.string.speak_ns_board_title),
        subtitle = stringResource(R.string.speak_ns_board_sub),
        onClick = { onEvent(NotSureUiEvent.OpenBoard) },
    )
    TeachLaterRow(state = state, onClick = { onEvent(NotSureUiEvent.TeachLater) })
}

@Composable
private fun NothingSaidBanner() {
    val colors = PuriyumTheme.colors
    Row(
        modifier =
            Modifier
                .background(colors.chip, PuriyumTheme.shapes.pill)
                .padding(horizontal = Spacing.s16, vertical = Spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.VolumeOff,
            contentDescription = null,
            tint = colors.inkSubtle,
            modifier = Modifier.size(18.dp),
        )
        PuriyumText(
            stringResource(R.string.speak_ns_banner),
            style = PuriyumTheme.typography.label,
            color = colors.inkSubtle,
        )
    }
}

@Composable
private fun TeachLaterRow(
    state: NotSureUiState,
    onClick: () -> Unit,
) {
    val colors = PuriyumTheme.colors
    val subtitle =
        when (state.teachSaveStatus) {
            TeachSaveStatus.SAVED -> stringResource(R.string.speak_ns_teach_saved)
            TeachSaveStatus.UNAVAILABLE -> stringResource(R.string.speak_ns_teach_unavailable)
            else -> stringResource(R.string.speak_ns_teach_sub)
        }
    val enabled =
        state.canSaveToTeach &&
            state.teachSaveStatus != TeachSaveStatus.SAVING &&
            state.teachSaveStatus != TeachSaveStatus.SAVED
    NotSureActionRow(
        icon = Icons.Filled.Add,
        iconContainer = if (state.teachSaveStatus == TeachSaveStatus.SAVED) colors.greenSoft else colors.chip,
        iconTint = if (state.teachSaveStatus == TeachSaveStatus.SAVED) colors.greenInk else colors.ink,
        title = stringResource(R.string.speak_ns_teach_title),
        subtitle = subtitle,
        enabled = enabled,
        onClick = onClick,
    )
}

@Composable
private fun NotSureActionRow(
    icon: ImageVector,
    iconContainer: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val colors = PuriyumTheme.colors
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.large),
        shape = PuriyumTheme.shapes.card,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.line),
    ) {
        Row(
            modifier = Modifier.padding(Spacing.s16),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s16),
        ) {
            Box(
                modifier = Modifier.size(TouchTarget.minimum).background(iconContainer, PuriyumTheme.shapes.button),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = iconTint)
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
                PuriyumText(
                    title,
                    style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold),
                    color = colors.ink,
                )
                PuriyumText(
                    subtitle,
                    style = PuriyumTheme.typography.bodyEn,
                    color = colors.inkMuted,
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 760)
@Composable
internal fun NotSureScreenPreview() {
    PuriyumTheme {
        NotSureScreen(state = NotSureUiState(), onEvent = {})
    }
}
