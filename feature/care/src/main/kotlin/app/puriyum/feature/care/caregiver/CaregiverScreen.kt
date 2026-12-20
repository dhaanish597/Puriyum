@file:Suppress("MatchingDeclarationName")

package app.puriyum.feature.care.caregiver

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.data.repo.TeachInboxItem
import app.puriyum.core.designsystem.components.PrimaryButton
import app.puriyum.core.designsystem.components.SecondaryButton
import app.puriyum.core.designsystem.components.StatAccent
import app.puriyum.core.designsystem.components.StatTile
import app.puriyum.core.designsystem.components.WeekBarChart
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.WeakReason
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.feature.care.CareCard
import app.puriyum.feature.care.CareConstants
import app.puriyum.feature.care.CareSectionHeader
import app.puriyum.feature.care.R
import java.io.File
import java.text.DateFormat
import java.time.DayOfWeek
import java.util.Date

/** Navigation callbacks for screen 12 (`CaregiverScreen`). */
public data class CaregiverNavigator(
    val onBack: () -> Unit,
    val onTeachNewPhrase: () -> Unit,
    val onAddFamilyWord: () -> Unit,
    val onRerecordPhrase: (PhraseId) -> Unit,
)

/** Stateful route for screen 12 (`Therapist and family`). */
@Composable
public fun CaregiverRoute(
    navigator: CaregiverNavigator,
    viewModel: CaregiverViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var shareFallbackPath by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(viewModel) { viewModel.refreshWeeklyChart() }

    val settingsActions =
        CaregiverSettingsActions(
            onSpeechRateChange = viewModel::onSpeechRateChange,
            onVoiceOutputChange = viewModel::onVoiceOutputChange,
            onDwellEnabledChange = viewModel::onDwellEnabledChange,
            onDwellMsChange = viewModel::onDwellMsChange,
            onHistoryAutoDeleteChange = viewModel::onHistoryAutoDeleteChange,
            onNnapiAllowedChange = viewModel::onNnapiAllowedChange,
        )

    CaregiverScreen(
        state = state,
        navigator = navigator,
        settingsActions = settingsActions,
        onDeleteInboxItem = viewModel::onDeleteInboxItem,
        onExportModel = viewModel::onExportModel,
        onDismissExport = {
            shareFallbackPath = null
            viewModel.onDismissExport()
        },
        onShareExport = { export ->
            if (!tryShareBundle(context, export.filePath)) {
                shareFallbackPath = export.fileName
            }
        },
        shareFallbackFileName = shareFallbackPath,
    )
}

/** Stateless screen 12 (`Therapist and family`). */
@Composable
@Suppress("LongParameterList")
public fun CaregiverScreen(
    state: CaregiverUiState,
    navigator: CaregiverNavigator,
    settingsActions: CaregiverSettingsActions,
    onDeleteInboxItem: (String) -> Unit,
    onExportModel: () -> Unit,
    onDismissExport: () -> Unit,
    onShareExport: (ExportUiState.Ready) -> Unit,
    modifier: Modifier = Modifier,
    shareFallbackFileName: String? = null,
) {
    Scaffold(modifier = modifier.fillMaxSize(), containerColor = PuriyumTheme.colors.bg) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.s16),
            verticalArrangement = Arrangement.spacedBy(Spacing.s20),
        ) {
            CaregiverHeader(displayName = state.displayName, onBack = navigator.onBack)
            CaregiverStatsRow(state.learnedCount, state.goodCount, state.weakCount)
            WeakPhrasesSection(state.weakPhrases, navigator.onRerecordPhrase)
            AddActionsSection(navigator.onTeachNewPhrase, navigator.onAddFamilyWord)
            WeeklyChartSection(state.weekCounts, state.weekDayOfWeeks, state.weekTotal)
            TeachInboxSection(state.inboxItems, navigator.onTeachNewPhrase, onDeleteInboxItem)
            CaregiverSettingsSection(state.settings, state.showNnapiSetting, settingsActions)
            ExportButtonSection(state.exportState, onExportModel)
        }
    }
    ExportDialogIfVisible(state.exportState, shareFallbackFileName, onShareExport, onDismissExport)
}

@Composable
private fun CaregiverHeader(
    displayName: String?,
    onBack: () -> Unit,
) {
    val lockedSub =
        if (displayName != null) {
            stringResource(R.string.care_header_locked, displayName)
        } else {
            stringResource(R.string.care_header_locked_default)
        }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        IconButton(onClick = onBack, modifier = Modifier.size(TouchTarget.minimum)) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.care_back_cd),
                tint = PuriyumTheme.colors.ink,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
            BilingualText(
                primary = stringResource(R.string.care_title),
                secondary = enSub(R.string.care_title_en_sub),
                primaryStyle = PuriyumTheme.typography.title,
            )
            PuriyumText(lockedSub, style = PuriyumTheme.typography.label, color = PuriyumTheme.colors.inkSubtle)
        }
    }
}

@Composable
private fun CaregiverStatsRow(
    learnedCount: Int,
    goodCount: Int,
    weakCount: Int,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        StatTile(learnedCount.toString(), stringResource(R.string.care_stat_learned), Modifier.weight(1f))
        StatTile(goodCount.toString(), stringResource(R.string.care_stat_good), Modifier.weight(1f), StatAccent.GOOD)
        StatTile(
            weakCount.toString(),
            stringResource(R.string.care_stat_weak),
            Modifier.weight(1f),
            StatAccent.ATTENTION,
        )
    }
}

@Composable
private fun WeakPhrasesSection(
    weakPhrases: List<WeakPhraseItem>,
    onRerecord: (PhraseId) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        CareSectionHeader(title = stringResource(R.string.care_weak_heading))
        if (weakPhrases.isEmpty()) {
            CareCard {
                PuriyumText(
                    text = stringResource(R.string.care_weak_empty),
                    style = PuriyumTheme.typography.bodyEn,
                    color = PuriyumTheme.colors.inkMuted,
                    modifier = Modifier.padding(Spacing.s16),
                )
            }
        } else {
            weakPhrases.forEach { item -> WeakPhraseRow(item, onRerecord) }
        }
    }
}

@Composable
private fun WeakPhraseRow(
    item: WeakPhraseItem,
    onRerecord: (PhraseId) -> Unit,
) {
    val reasonText =
        when (item.reason) {
            is WeakReason.ConfusedWith -> {
                stringResource(R.string.care_weak_confused, item.confusedWithLabel.orEmpty())
            }

            WeakReason.TooFewTakes -> {
                stringResource(R.string.care_weak_few_takes)
            }

            WeakReason.LowMargin -> {
                stringResource(R.string.care_weak_low_margin)
            }

            WeakReason.OftenRepeated -> {
                stringResource(R.string.care_weak_often_repeated)
            }
        }
    CareCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.s12),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.weight(1f).padding(end = Spacing.s8),
                verticalArrangement = Arrangement.spacedBy(Spacing.s4),
            ) {
                PuriyumText(item.textTa, style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold))
                PuriyumText(
                    text = "${item.textEn} · $reasonText",
                    style = PuriyumTheme.typography.bodyEn,
                    color = PuriyumTheme.colors.inkMuted,
                )
            }
            TextButton(onClick = { onRerecord(item.phraseId) }) {
                PuriyumText(stringResource(R.string.care_rerecord), style = PuriyumTheme.typography.label)
            }
        }
    }
}

@Composable
private fun AddActionsSection(
    onTeachNewPhrase: () -> Unit,
    onAddFamilyWord: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        CareSectionHeader(title = stringResource(R.string.care_add_heading))
        PrimaryButton(
            text = stringResource(R.string.care_teach_new_title),
            onClick = onTeachNewPhrase,
            leadingIcon = Icons.Filled.Add,
            modifier = Modifier.fillMaxWidth(),
        )
        PuriyumText(
            stringResource(R.string.care_teach_new_sub),
            style = PuriyumTheme.typography.bodyEn,
            color = PuriyumTheme.colors.inkMuted,
        )
        SecondaryButton(
            text = stringResource(R.string.care_family_word_title),
            onClick = onAddFamilyWord,
            leadingIcon = Icons.Filled.Add,
            modifier = Modifier.fillMaxWidth(),
        )
        PuriyumText(
            stringResource(R.string.care_family_word_sub),
            style = PuriyumTheme.typography.bodyEn,
            color = PuriyumTheme.colors.inkMuted,
        )
    }
}

@Composable
private fun WeeklyChartSection(
    values: List<Int>,
    days: List<DayOfWeek>,
    total: Int,
) {
    val labels =
        days.map { dayOfWeek ->
            stringResource(dayLabelRes(dayOfWeek))
        }
    CareCard {
        Column(Modifier.padding(Spacing.s16), verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
            CareSectionHeader(title = stringResource(R.string.care_week_chart_title))
            WeekBarChart(
                values = values,
                dayLabels = labels,
                todayIndex = (values.size - 1).coerceAtLeast(0),
                contentDescription = stringResource(R.string.care_week_chart_cd, total),
            )
        }
    }
}

private fun dayLabelRes(day: DayOfWeek): Int =
    when (day) {
        DayOfWeek.MONDAY -> R.string.care_day_mon
        DayOfWeek.TUESDAY -> R.string.care_day_tue
        DayOfWeek.WEDNESDAY -> R.string.care_day_wed
        DayOfWeek.THURSDAY -> R.string.care_day_thu
        DayOfWeek.FRIDAY -> R.string.care_day_fri
        DayOfWeek.SATURDAY -> R.string.care_day_sat
        DayOfWeek.SUNDAY -> R.string.care_day_sun
    }

@Composable
private fun TeachInboxSection(
    items: List<TeachInboxItem>,
    onTeach: () -> Unit,
    onDelete: (String) -> Unit,
) {
    val formatter = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        CareSectionHeader(title = stringResource(R.string.care_inbox_heading))
        if (items.isEmpty()) {
            CareCard {
                PuriyumText(
                    stringResource(R.string.care_inbox_empty),
                    style = PuriyumTheme.typography.bodyEn,
                    color = PuriyumTheme.colors.inkMuted,
                    modifier = Modifier.padding(Spacing.s16),
                )
            }
        } else {
            items.forEach { item -> TeachInboxRow(item, formatter, onTeach, onDelete) }
        }
    }
}

@Composable
private fun TeachInboxRow(
    item: TeachInboxItem,
    formatter: DateFormat,
    onTeach: () -> Unit,
    onDelete: (String) -> Unit,
) {
    CareCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.s12),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
                PuriyumText(
                    stringResource(R.string.care_inbox_item_title),
                    style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.SemiBold),
                )
                PuriyumText(
                    formatter.format(Date(item.createdAt)),
                    style = PuriyumTheme.typography.bodyEn,
                    color = PuriyumTheme.colors.inkMuted,
                )
            }
            TextButton(onClick = onTeach) {
                PuriyumText(
                    stringResource(R.string.care_inbox_teach),
                    style = PuriyumTheme.typography.label,
                )
            }
            IconButton(onClick = { onDelete(item.id) }, modifier = Modifier.size(TouchTarget.minimum)) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.care_inbox_delete_cd),
                    tint = PuriyumTheme.colors.red,
                )
            }
        }
    }
}

@Composable
private fun ExportButtonSection(
    exportState: ExportUiState,
    onExport: () -> Unit,
) {
    val label =
        if (exportState is ExportUiState.Exporting) {
            stringResource(R.string.care_export_working)
        } else {
            stringResource(R.string.care_export_button)
        }
    PrimaryButton(
        text = label,
        onClick = onExport,
        enabled = exportState !is ExportUiState.Exporting,
        leadingIcon = Icons.Filled.Share,
        modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.s16),
    )
}

@Composable
private fun ExportDialogIfVisible(
    exportState: ExportUiState,
    shareFallbackFileName: String?,
    onShare: (ExportUiState.Ready) -> Unit,
    onDismiss: () -> Unit,
) {
    when (exportState) {
        is ExportUiState.Ready -> {
            ExportReadyDialog(exportState, shareFallbackFileName, onShare, onDismiss)
        }

        ExportUiState.Empty -> {
            SimpleNoticeDialog(stringResource(R.string.care_export_error_empty), onDismiss)
        }

        ExportUiState.Failed -> {
            SimpleNoticeDialog(stringResource(R.string.care_export_error_failed), onDismiss)
        }

        ExportUiState.Idle, ExportUiState.Exporting -> {
            // No dialog shown while idle or exporting.
        }
    }
}

@Composable
private fun ExportReadyDialog(
    state: ExportUiState.Ready,
    shareFallbackFileName: String?,
    onShare: (ExportUiState.Ready) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = PuriyumTheme.shapes.card, color = PuriyumTheme.colors.surface, shadowElevation = 16.dp) {
            Column(Modifier.padding(Spacing.s24), verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
                PuriyumText(stringResource(R.string.care_export_code_title), style = PuriyumTheme.typography.heading)
                PuriyumText(
                    text = state.pairingCode,
                    style = PuriyumTheme.typography.display,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                PuriyumText(
                    stringResource(R.string.care_export_code_body),
                    style = PuriyumTheme.typography.bodyEn,
                    color = PuriyumTheme.colors.inkMuted,
                )
                if (shareFallbackFileName != null) {
                    PuriyumText(
                        stringResource(R.string.care_export_no_provider, shareFallbackFileName),
                        style = PuriyumTheme.typography.label,
                        color = PuriyumTheme.colors.red,
                    )
                }
                PrimaryButton(
                    text = stringResource(R.string.care_export_share),
                    onClick = { onShare(state) },
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(stringResource(R.string.care_done), onDismiss, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SimpleNoticeDialog(
    message: String,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = PuriyumTheme.shapes.card, color = PuriyumTheme.colors.surface, shadowElevation = 16.dp) {
            Column(Modifier.padding(Spacing.s24), verticalArrangement = Arrangement.spacedBy(Spacing.s16)) {
                PuriyumText(message, style = PuriyumTheme.typography.body)
                PrimaryButton(stringResource(R.string.care_done), onDismiss, Modifier.fillMaxWidth())
            }
        }
    }
}

private fun tryShareBundle(
    context: Context,
    filePath: String,
): Boolean =
    try {
        val file = File(filePath)
        val authority = context.packageName + CareConstants.FILE_PROVIDER_SUFFIX
        val uri = FileProvider.getUriForFile(context, authority, file)
        val intent =
            Intent(Intent.ACTION_SEND).apply {
                type = CareConstants.EXPORT_MIME_TYPE
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        context.startActivity(Intent.createChooser(intent, null))
        true
    } catch (_: IllegalArgumentException) {
        false
    } catch (_: ActivityNotFoundException) {
        false
    }
