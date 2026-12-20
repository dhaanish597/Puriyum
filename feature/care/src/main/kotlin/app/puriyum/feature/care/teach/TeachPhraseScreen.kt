@file:Suppress("MatchingDeclarationName")

package app.puriyum.feature.care.teach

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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.designsystem.components.CategoryChip
import app.puriyum.core.designsystem.components.CategoryChips
import app.puriyum.core.designsystem.components.MicButton
import app.puriyum.core.designsystem.components.MicState
import app.puriyum.core.designsystem.components.PhraseCard
import app.puriyum.core.designsystem.components.PrimaryButton
import app.puriyum.core.designsystem.components.PrimaryButtonVariant
import app.puriyum.core.designsystem.components.ProgressRing
import app.puriyum.core.designsystem.components.SecondaryButton
import app.puriyum.core.designsystem.components.TagData
import app.puriyum.core.designsystem.components.TagKind
import app.puriyum.core.designsystem.components.Waveform
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.ui.navigation.TeachMode
import app.puriyum.core.ui.permission.openAppSettings
import app.puriyum.core.ui.permission.rememberRecordAudioPermissionState
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.core.ui.text.isTamilUi
import app.puriyum.feature.care.CareCard
import app.puriyum.feature.care.R
import kotlinx.collections.immutable.toImmutableList

/** Actions passed from [TeachPhraseScreen] to [TeachPhraseViewModel]. */
public data class TeachPhraseActions(
    val onBack: () -> Unit,
    val onDone: () -> Unit,
    val onPrimaryInputChange: (String) -> Unit,
    val onSecondaryInputChange: (String) -> Unit,
    val onEnglishInputChange: (String) -> Unit,
    val onCategorySelect: (String) -> Unit,
    val onCriticalChange: (Boolean) -> Unit,
    val onContinueToRecord: () -> Unit,
    val onToggleRecording: () -> Unit,
    val onRecordAgain: () -> Unit,
    val onUpdateModel: () -> Unit,
)

/** Stateful route for `TeachPhrase` (`NEW`, `FAMILY_WORD`, `RERECORD`). */
@Composable
public fun TeachPhraseRoute(
    onBack: () -> Unit,
    onDone: () -> Unit,
    viewModel: TeachPhraseViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val permission = rememberRecordAudioPermissionState()
    val context = LocalContext.current

    LifecycleStartEffect(viewModel) {
        onStopOrDispose { viewModel.onLifecycleStop() }
    }

    val actions =
        TeachPhraseActions(
            onBack = onBack,
            onDone = onDone,
            onPrimaryInputChange = viewModel::onPrimaryInputChange,
            onSecondaryInputChange = viewModel::onSecondaryInputChange,
            onEnglishInputChange = viewModel::onEnglishInputChange,
            onCategorySelect = viewModel::onCategorySelect,
            onCriticalChange = viewModel::onCriticalChange,
            onContinueToRecord = viewModel::onContinueToRecord,
            onToggleRecording = {
                if (permission.isGranted) viewModel.onToggleRecording() else permission.request()
            },
            onRecordAgain = viewModel::onRecordAgain,
            onUpdateModel = viewModel::onUpdateModel,
        )

    TeachPhraseScreen(
        state = state,
        actions = actions,
        hasMicPermission = permission.isGranted,
        needsSettings = permission.needsSettings,
        onRequestMic = { if (permission.needsSettings) context.openAppSettings() else permission.request() },
    )
}

/** Stateless screen for adding or re-recording a phrase and updating the personal voice model. */
@Composable
public fun TeachPhraseScreen(
    state: TeachPhraseUiState,
    actions: TeachPhraseActions,
    hasMicPermission: Boolean,
    needsSettings: Boolean,
    onRequestMic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier.fillMaxSize(), containerColor = PuriyumTheme.colors.bg) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.s16),
            verticalArrangement = Arrangement.spacedBy(Spacing.s16),
        ) {
            TeachHeader(mode = state.mode, onBack = actions.onBack)
            if (state.error != null) {
                TeachErrorBanner(state.error)
            }
            when (state.step) {
                TeachStep.FORM -> {
                    TeachFormBody(state, actions)
                }

                TeachStep.RECORD -> {
                    TeachRecordBody(state, actions, hasMicPermission, needsSettings, onRequestMic)
                }

                TeachStep.TRAINING -> {
                    TeachTrainingBody(state.trainingPercent)
                }

                TeachStep.DONE -> {
                    TeachDoneBody(actions.onDone)
                }
            }
        }
    }
}

@Composable
private fun TeachHeader(
    mode: TeachMode,
    onBack: () -> Unit,
) {
    val titlePair =
        when (mode) {
            TeachMode.NEW -> R.string.care_teach_title_new to R.string.care_teach_title_new_en_sub
            TeachMode.FAMILY_WORD -> R.string.care_teach_title_family to R.string.care_teach_title_family_en_sub
            TeachMode.RERECORD -> R.string.care_teach_title_rerecord to R.string.care_teach_title_rerecord_en_sub
        }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        IconButton(onClick = onBack, modifier = Modifier.size(TouchTarget.minimum)) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.care_back_cd),
                tint = PuriyumTheme.colors.ink,
            )
        }
        BilingualText(
            primary = stringResource(titlePair.first),
            secondary = enSub(titlePair.second),
            primaryStyle = PuriyumTheme.typography.title,
        )
    }
}

@Composable
private fun TeachFormBody(
    state: TeachPhraseUiState,
    actions: TeachPhraseActions,
) {
    val isFamily = state.mode == TeachMode.FAMILY_WORD
    TeachTextFields(state, actions, isFamily)
    TeachCategoryAndCritical(state, actions, isFamily)
    PrimaryButton(
        text = stringResource(R.string.care_teach_continue),
        onClick = actions.onContinueToRecord,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun TeachTextFields(
    state: TeachPhraseUiState,
    actions: TeachPhraseActions,
    isFamily: Boolean,
) {
    val primaryLabel = if (isFamily) R.string.care_teach_family_word_label else R.string.care_teach_ta_label
    val englishLabel = if (isFamily) R.string.care_teach_family_meaning_en else R.string.care_teach_en_label
    OutlinedTextField(
        value = state.primaryInput,
        onValueChange = actions.onPrimaryInputChange,
        label = { PuriyumText(stringResource(primaryLabel), style = PuriyumTheme.typography.label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
    if (isFamily) {
        OutlinedTextField(
            value = state.secondaryInput,
            onValueChange = actions.onSecondaryInputChange,
            label = {
                PuriyumText(
                    stringResource(R.string.care_teach_family_meaning_ta),
                    style = PuriyumTheme.typography.label,
                )
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
    }
    OutlinedTextField(
        value = state.englishInput,
        onValueChange = actions.onEnglishInputChange,
        label = { PuriyumText(stringResource(englishLabel), style = PuriyumTheme.typography.label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
}

@Composable
private fun TeachCategoryAndCritical(
    state: TeachPhraseUiState,
    actions: TeachPhraseActions,
    isFamily: Boolean,
) {
    val tamilUi = isTamilUi()
    if (state.categories.isNotEmpty()) {
        val items =
            state.categories
                .map { CategoryChip(it.id, if (tamilUi) it.nameTa else it.nameEn) }
                .toImmutableList()
        PuriyumText(stringResource(R.string.care_teach_category_label), style = PuriyumTheme.typography.label)
        CategoryChips(items, state.selectedCategoryId, actions.onCategorySelect)
    }
    if (!isFamily) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PuriyumText(
                stringResource(R.string.care_teach_critical_label),
                style = PuriyumTheme.typography.body,
                modifier = Modifier.weight(1f).padding(end = Spacing.s8),
            )
            Switch(checked = state.isCritical, onCheckedChange = actions.onCriticalChange)
        }
    }
}

@Composable
private fun TeachRecordBody(
    state: TeachPhraseUiState,
    actions: TeachPhraseActions,
    hasMicPermission: Boolean,
    needsSettings: Boolean,
    onRequestMic: () -> Unit,
) {
    if (!hasMicPermission) {
        MicPermissionCard(needsSettings, onRequestMic)
        return
    }
    val phrase = state.activePhrase ?: return
    val tag = if (phrase.critical) TagData(TagKind.MEDICINE, stringResource(R.string.care_tag_medicine)) else null
    PhraseCard(ta = phrase.textTa, en = phrase.textEn, tag = tag)
    PuriyumText(
        stringResource(R.string.care_teach_say_count, state.requiredTakes),
        style = PuriyumTheme.typography.heading,
    )
    PuriyumText(
        stringResource(R.string.care_teach_reassure),
        style = PuriyumTheme.typography.bodyEn,
        color = PuriyumTheme.colors.inkMuted,
    )
    TakeBoxesRow(state.takesSaved, state.requiredTakes)
    RecordMicArea(state, actions.onToggleRecording)
    if (state.takesSaved > 0) {
        SecondaryButton(
            stringResource(R.string.care_teach_record_again),
            actions.onRecordAgain,
            Modifier.fillMaxWidth(),
        )
    }
    PrimaryButton(
        text = stringResource(R.string.care_teach_update_model),
        onClick = actions.onUpdateModel,
        enabled = state.canUpdateModel,
        variant = PrimaryButtonVariant.YELLOW,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun TakeBoxesRow(
    takesSaved: Int,
    requiredTakes: Int,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        repeat(requiredTakes) { index ->
            val saved = index < takesSaved
            CareCard(modifier = Modifier.weight(1f)) {
                Column(
                    Modifier.padding(Spacing.s12),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.s4),
                ) {
                    PuriyumText(
                        stringResource(R.string.care_teach_take_label, index + 1),
                        style = PuriyumTheme.typography.label,
                    )
                    PuriyumText(
                        if (saved) stringResource(R.string.care_teach_take_saved) else "-",
                        style = PuriyumTheme.typography.bodyEn,
                        color = if (saved) PuriyumTheme.colors.greenInk else PuriyumTheme.colors.inkMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordMicArea(
    state: TeachPhraseUiState,
    onToggle: () -> Unit,
) {
    val colors = PuriyumTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        Waveform(
            levels = state.waveformLevels,
            color = if (state.isRecording) colors.green else colors.wave,
            modifier = Modifier.fillMaxWidth(),
            contentDescription = stringResource(R.string.care_waveform_cd),
        )
        MicButton(
            size = TouchTarget.mic,
            state = if (state.isRecording) MicState.LISTENING else MicState.IDLE,
            level = state.waveformLevels.lastOrNull() ?: 0f,
            onClick = onToggle,
            contentDescription =
                stringResource(
                    if (state.isRecording) R.string.care_teach_mic_stop_cd else R.string.care_teach_mic_start_cd,
                ),
        )
        if (state.isRecording) {
            PuriyumText(stringResource(R.string.care_teach_listening), style = PuriyumTheme.typography.label)
        }
    }
}

@Composable
private fun MicPermissionCard(
    needsSettings: Boolean,
    onRequestMic: () -> Unit,
) {
    CareCard {
        Column(Modifier.padding(Spacing.s16), verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
            PuriyumText(stringResource(R.string.care_teach_perm_title), style = PuriyumTheme.typography.heading)
            PuriyumText(
                stringResource(R.string.care_teach_perm_body),
                style = PuriyumTheme.typography.bodyEn,
                color = PuriyumTheme.colors.inkMuted,
            )
            PrimaryButton(
                text =
                    stringResource(
                        if (needsSettings) R.string.care_teach_open_settings else R.string.care_teach_allow_mic,
                    ),
                onClick = onRequestMic,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun TeachTrainingBody(percent: Int) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.s24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s16),
    ) {
        ProgressRing(
            percent = percent,
            contentDescription = stringResource(R.string.care_teach_training_progress, percent),
        )
        PuriyumText(stringResource(R.string.care_teach_training_title), style = PuriyumTheme.typography.heading)
        PuriyumText(
            stringResource(R.string.care_teach_training_progress, percent),
            style = PuriyumTheme.typography.bodyEn,
            color = PuriyumTheme.colors.inkMuted,
        )
    }
}

@Composable
private fun TeachDoneBody(onDone: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.s24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s16),
    ) {
        PuriyumText(
            stringResource(R.string.care_teach_training_done),
            style = PuriyumTheme.typography.heading,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Spacing.s8))
        PrimaryButton(stringResource(R.string.care_done), onDone, Modifier.fillMaxWidth())
    }
}

@Composable
private fun TeachErrorBanner(error: TeachErrorKind) {
    val resId = TEACH_ERROR_RES.getValue(error)
    CareCard {
        PuriyumText(
            text = stringResource(resId),
            style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.SemiBold),
            color = PuriyumTheme.colors.red,
            modifier = Modifier.padding(Spacing.s12),
        )
    }
}

private val TEACH_ERROR_RES: Map<TeachErrorKind, Int> =
    mapOf(
        TeachErrorKind.REQUIRED_FIELDS to R.string.care_teach_required_error,
        TeachErrorKind.PHRASE_MISSING to R.string.care_teach_phrase_missing,
        TeachErrorKind.MIC_UNAVAILABLE to R.string.care_teach_mic_unavailable,
        TeachErrorKind.MIC_INTERRUPTED to R.string.care_teach_mic_interrupted,
        TeachErrorKind.LOW_STORAGE to R.string.care_teach_low_storage,
        TeachErrorKind.CAP_REACHED to R.string.care_teach_cap_reached,
        TeachErrorKind.SAVE_FAILED to R.string.care_teach_save_failed,
        TeachErrorKind.TOO_SHORT to R.string.care_take_too_short,
        TeachErrorKind.TOO_LONG to R.string.care_take_too_long,
        TeachErrorKind.TOO_QUIET to R.string.care_take_too_quiet,
        TeachErrorKind.CLIPPED to R.string.care_take_clipped,
        TeachErrorKind.TRAINING_FAILED to R.string.care_teach_training_failed,
        TeachErrorKind.TRAINING_NOT_ENOUGH to R.string.care_teach_training_not_enough,
    )
