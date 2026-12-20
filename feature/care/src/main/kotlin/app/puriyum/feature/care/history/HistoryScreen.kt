@file:Suppress("MatchingDeclarationName")

package app.puriyum.feature.care.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.designsystem.components.BottomNavTab
import app.puriyum.core.designsystem.components.PrimaryButton
import app.puriyum.core.designsystem.components.SecondaryButton
import app.puriyum.core.designsystem.components.TagKind
import app.puriyum.core.designsystem.components.TagPill
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.model.Outcome
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.SelectionOrigin
import app.puriyum.core.model.Source
import app.puriyum.core.ui.input.ClickEvent
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.feature.care.CareBottomNav
import app.puriyum.feature.care.CareCard
import app.puriyum.feature.care.R
import java.text.DateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date

/** Navigation callbacks for screen 13 (`HistoryScreen`). */
public data class HistoryNavigator(
    val onOpenSpeak: () -> Unit,
    val onOpenBoard: () -> Unit,
    val onOpenPrivacy: () -> Unit,
    val onOpenMedicineCheck: (PhraseId, Source) -> Unit,
)

/** Stateful route for screen 13 (`History`). */
@Composable
public fun HistoryRoute(
    navigator: HistoryNavigator,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is HistoryEffect.OpenMedicineCheck -> {
                    navigator.onOpenMedicineCheck(effect.phraseId, effect.source)
                }
            }
        }
    }
    HistoryScreen(
        state = state,
        navigator = navigator,
        onAutoDeleteChange = viewModel::onAutoDeleteChange,
        onRowClick = viewModel::onRowClicked,
        onReplayConfirmed = viewModel::onReplaySelected,
        onDismissReplay = viewModel::onDismissReplay,
    )
}

/** Stateless screen 13 (`History`). */
@Composable
public fun HistoryScreen(
    state: HistoryUiState,
    navigator: HistoryNavigator,
    onAutoDeleteChange: (Boolean) -> Unit,
    onRowClick: (HistoryRowItem) -> Unit,
    onReplayConfirmed: (HistoryRowItem, SelectionOrigin) -> Unit,
    onDismissReplay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = PuriyumTheme.colors.bg,
        bottomBar = {
            CareBottomNav(
                selected = BottomNavTab.HISTORY,
                onSelect = { tab ->
                    when (tab) {
                        BottomNavTab.SPEAK -> navigator.onOpenSpeak()
                        BottomNavTab.PHRASES -> navigator.onOpenBoard()
                        BottomNavTab.HISTORY -> Unit
                        BottomNavTab.PRIVACY -> navigator.onOpenPrivacy()
                    }
                },
            )
        },
    ) { padding ->
        HistoryContent(state, onAutoDeleteChange, onRowClick, Modifier.padding(padding))
    }
    val selected = state.selectedRow
    if (selected != null) {
        ReplayDialog(
            row = selected,
            onSayAgain = { onReplayConfirmed(selected, ClickEvent) },
            onDismiss = onDismissReplay,
        )
    }
}

@Composable
private fun HistoryContent(
    state: HistoryUiState,
    onAutoDeleteChange: (Boolean) -> Unit,
    onRowClick: (HistoryRowItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val timeFormatter = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = Spacing.screenHorizontal),
        verticalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        item {
            Column(Modifier.padding(top = Spacing.screenTop), verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
                BilingualText(
                    primary = stringResource(R.string.care_history_title),
                    secondary = enSub(R.string.care_history_title_en_sub),
                    primaryStyle = PuriyumTheme.typography.title,
                )
                AutoDeleteCard(state.autoDeleteEnabled, onAutoDeleteChange)
                StatusBannerIfNeeded(state.speakingText, state.speakError)
            }
        }
        if (state.groups.isEmpty()) {
            item {
                PuriyumText(
                    text = stringResource(R.string.care_history_empty),
                    style = PuriyumTheme.typography.bodyEn,
                    color = PuriyumTheme.colors.inkMuted,
                    modifier = Modifier.padding(vertical = Spacing.s24),
                )
            }
        } else {
            state.groups.forEach { group ->
                item(key = "header_${group.day}") {
                    DayHeader(group.day, state.today, dateFormatter)
                }
                items(group.rows, key = { it.id }) { row ->
                    HistoryRowCard(row, timeFormatter, onRowClick)
                }
            }
        }
    }
}

@Composable
private fun AutoDeleteCard(
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val colors = PuriyumTheme.colors
    val switchCd = stringResource(R.string.care_history_auto_delete_cd)
    CareCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.s12),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PuriyumText(
                text = stringResource(R.string.care_history_keep),
                style = PuriyumTheme.typography.bodyEn,
                color = colors.inkSubtle,
                modifier = Modifier.weight(1f).padding(end = Spacing.s8),
            )
            Switch(
                checked = enabled,
                onCheckedChange = onChange,
                modifier = Modifier.semantics { contentDescription = switchCd },
                colors = SwitchDefaults.colors(checkedThumbColor = colors.surface, checkedTrackColor = colors.green),
            )
        }
    }
}

@Composable
private fun StatusBannerIfNeeded(
    speakingText: String?,
    speakError: Boolean,
) {
    if (speakingText != null) {
        CareCard {
            PuriyumText(
                stringResource(R.string.care_history_speaking, speakingText),
                style = PuriyumTheme.typography.label,
                color = PuriyumTheme.colors.greenInk,
                modifier = Modifier.padding(Spacing.s12),
            )
        }
    } else if (speakError) {
        CareCard {
            PuriyumText(
                stringResource(R.string.care_history_speak_error),
                style = PuriyumTheme.typography.label,
                color = PuriyumTheme.colors.red,
                modifier = Modifier.padding(Spacing.s12),
            )
        }
    }
}

@Composable
private fun DayHeader(
    day: LocalDate,
    today: LocalDate,
    formatter: DateTimeFormatter,
) {
    val text =
        when (day) {
            today -> stringResource(R.string.care_history_today)
            today.minusDays(1L) -> stringResource(R.string.care_history_yesterday)
            else -> day.format(formatter)
        }
    PuriyumText(
        text = text,
        style = PuriyumTheme.typography.label,
        color = PuriyumTheme.colors.inkSubtle,
        modifier = Modifier.padding(top = Spacing.s8),
    )
}

@Composable
private fun HistoryRowCard(
    row: HistoryRowItem,
    timeFormatter: DateFormat,
    onClick: (HistoryRowItem) -> Unit,
) {
    val (tagKind, tagLabelRes) = outcomeTag(row.outcome)
    CareCard(onClick = if (row.canReplay) ({ onClick(row) }) else null) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.s12),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PuriyumText(
                text = timeFormatter.format(Date(row.atMillis)),
                style = PuriyumTheme.typography.label,
                color = PuriyumTheme.colors.inkSubtle,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
                PuriyumText(
                    text = row.textTa ?: stringResource(R.string.care_history_not_clear),
                    style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold),
                )
                if (row.textEn != null) {
                    PuriyumText(
                        text = row.textEn,
                        style = PuriyumTheme.typography.bodyEn,
                        color = PuriyumTheme.colors.inkMuted,
                    )
                }
            }
            TagPill(kind = tagKind, label = stringResource(tagLabelRes))
        }
    }
}

private fun outcomeTag(outcome: Outcome): Pair<TagKind, Int> =
    when (outcome) {
        Outcome.SPOKEN -> TagKind.SPOKEN to R.string.care_tag_spoken
        Outcome.CONFIRMED -> TagKind.CONFIRMED to R.string.care_tag_confirmed
        Outcome.STAYED_QUIET -> TagKind.STAYED_QUIET to R.string.care_tag_stayed_quiet
        Outcome.BOARD -> TagKind.BOARD to R.string.care_tag_board
        Outcome.QUICK_REPLY -> TagKind.QUICK_REPLY to R.string.care_tag_quick_reply
    }

@Composable
private fun ReplayDialog(
    row: HistoryRowItem,
    onSayAgain: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = PuriyumTheme.shapes.card, color = PuriyumTheme.colors.surface, shadowElevation = 16.dp) {
            Column(Modifier.padding(Spacing.s24), verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
                PuriyumText(
                    text = row.textTa.orEmpty(),
                    style = PuriyumTheme.typography.phraseTa,
                )
                if (!row.textEn.isNullOrBlank()) {
                    PuriyumText(
                        text = row.textEn,
                        style = PuriyumTheme.typography.bodyEn,
                        color = PuriyumTheme.colors.inkMuted,
                    )
                }
                PrimaryButton(
                    text = stringResource(R.string.care_history_say_again),
                    onClick = onSayAgain,
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(
                    text = stringResource(R.string.care_cancel),
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
