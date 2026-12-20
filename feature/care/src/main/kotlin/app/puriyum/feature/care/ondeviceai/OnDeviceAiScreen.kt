package app.puriyum.feature.care.ondeviceai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.data.usecase.LearningLocation
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.ml.LatencyStage
import app.puriyum.core.model.ExecutionProvider
import app.puriyum.core.speech.CaptionAvailability
import app.puriyum.core.speech.TtsStatus
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.feature.care.CareCard
import app.puriyum.feature.care.CareInfoRow
import app.puriyum.feature.care.CareSectionHeader
import app.puriyum.feature.care.R
import java.util.Locale

/** Stateful route for the read-only P1 `OnDeviceAi` diagnostics panel. */
@Composable
public fun OnDeviceAiRoute(
    onBack: () -> Unit,
    viewModel: OnDeviceAiViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    OnDeviceAiScreen(state = state, onBack = onBack)
}

/** Stateless read-only diagnostics screen for hardware, execution provider, and latencies. */
@Composable
public fun OnDeviceAiScreen(
    state: OnDeviceAiUiState,
    onBack: () -> Unit,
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
            AiPanelHeader(onBack = onBack)
            PuriyumText(
                stringResource(R.string.care_ai_sub),
                style = PuriyumTheme.typography.bodyEn,
                color = PuriyumTheme.colors.inkMuted,
            )
            HardwareAndModelCard(state)
            LatencyBreakdownCard(state.latencies)
        }
    }
}

@Composable
private fun AiPanelHeader(onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        IconButton(onClick = onBack, modifier = Modifier.size(TouchTarget.minimum)) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.care_back_cd),
                tint = PuriyumTheme.colors.ink,
            )
        }
        BilingualText(
            primary = stringResource(R.string.care_ai_title),
            secondary = enSub(R.string.care_ai_title_en_sub),
            primaryStyle = PuriyumTheme.typography.title,
        )
    }
}

@Composable
private fun HardwareAndModelCard(state: OnDeviceAiUiState) {
    val notMeasured = stringResource(R.string.care_ai_not_measured)
    CareCard {
        Column(Modifier.padding(horizontal = Spacing.s16, vertical = Spacing.s8)) {
            HardwareRows(state, notMeasured)
            HorizontalDivider(color = PuriyumTheme.colors.divider)
            ModelRows(state, notMeasured)
        }
    }
}

@Composable
private fun HardwareRows(
    state: OnDeviceAiUiState,
    notMeasured: String,
) {
    val locationLabel =
        stringResource(
            if (state.learningLocation == LearningLocation.AI_CHIP) {
                R.string.care_privacy_location_ai_chip
            } else {
                R.string.care_privacy_location_this_phone
            },
        )
    CareInfoRow(stringResource(R.string.care_ai_label_device), state.deviceLabel.ifBlank { notMeasured })
    HorizontalDivider(color = PuriyumTheme.colors.divider)
    CareInfoRow(stringResource(R.string.care_ai_label_soc), state.socInfo.ifBlank { notMeasured })
    HorizontalDivider(color = PuriyumTheme.colors.divider)
    CareInfoRow(
        stringResource(R.string.care_ai_label_encoder),
        state.encoderId ?: stringResource(R.string.care_ai_encoder_size_hint),
    )
    HorizontalDivider(color = PuriyumTheme.colors.divider)
    CareInfoRow(stringResource(R.string.care_ai_label_provider), stringResource(providerRes(state.provider)))
    HorizontalDivider(color = PuriyumTheme.colors.divider)
    CareInfoRow(stringResource(R.string.care_ai_label_honest_location), locationLabel)
}

@Composable
private fun ModelRows(
    state: OnDeviceAiUiState,
    notMeasured: String,
) {
    CareInfoRow(stringResource(R.string.care_ai_label_model_version), state.modelVersion?.toString() ?: notMeasured)
    HorizontalDivider(color = PuriyumTheme.colors.divider)
    CareInfoRow(stringResource(R.string.care_ai_label_phrases), state.phraseCount?.toString() ?: notMeasured)
    HorizontalDivider(color = PuriyumTheme.colors.divider)
    CareInfoRow(
        stringResource(R.string.care_ai_label_last_train),
        state.lastTrainDurationMs?.let { stringResource(R.string.care_ai_duration_ms, it) } ?: notMeasured,
    )
    HorizontalDivider(color = PuriyumTheme.colors.divider)
    CareInfoRow(
        stringResource(R.string.care_ai_label_last_encode),
        state.lastEncodeDurationMs?.let { stringResource(R.string.care_ai_duration_ms, it) } ?: notMeasured,
    )
    HorizontalDivider(color = PuriyumTheme.colors.divider)
    CareInfoRow(stringResource(R.string.care_ai_label_captions), stringResource(captionRes(state.captionAvailability)))
    HorizontalDivider(color = PuriyumTheme.colors.divider)
    CareInfoRow(stringResource(R.string.care_ai_label_tts), stringResource(ttsRes(state.ttsStatus)))
}

@Composable
private fun LatencyBreakdownCard(latencies: List<LatencyStageRow>) {
    val notMeasured = stringResource(R.string.care_ai_not_measured)
    CareCard {
        Column(Modifier.padding(Spacing.s16), verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
            CareSectionHeader(title = stringResource(R.string.care_ai_latency_heading))
            latencies.forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider(color = PuriyumTheme.colors.divider)
                val value =
                    row.stats?.let { stats ->
                        stringResource(
                            R.string.care_ai_latency_row,
                            formatMs(stats.meanMs),
                            formatMs(stats.p50Ms),
                            formatMs(stats.p95Ms),
                            stats.count,
                        )
                    } ?: notMeasured
                CareInfoRow(label = stringResource(stageRes(row.stage)), value = value)
            }
        }
    }
}

private fun formatMs(value: Double): String = String.format(Locale.ROOT, "%.1f", value)

private fun providerRes(provider: ExecutionProvider): Int =
    when (provider) {
        ExecutionProvider.QNN_HTP -> R.string.care_ai_provider_qnn
        ExecutionProvider.NNAPI -> R.string.care_ai_provider_nnapi
        ExecutionProvider.XNNPACK -> R.string.care_ai_provider_xnnpack
        ExecutionProvider.CPU -> R.string.care_ai_provider_cpu
        ExecutionProvider.NONE -> R.string.care_ai_provider_none
    }

private fun stageRes(stage: LatencyStage): Int =
    when (stage) {
        LatencyStage.PREPROCESS -> R.string.care_ai_stage_preprocess
        LatencyStage.ENCODE -> R.string.care_ai_stage_encode
        LatencyStage.MATCH -> R.string.care_ai_stage_match
        LatencyStage.TOTAL -> R.string.care_ai_stage_total
    }

private fun captionRes(availability: CaptionAvailability): Int =
    when (availability) {
        CaptionAvailability.READY -> R.string.care_privacy_status_on_device
        CaptionAvailability.CHECKING -> R.string.care_privacy_status_checking
        CaptionAvailability.MODEL_MISSING -> R.string.care_privacy_status_install_pack
        CaptionAvailability.UNAVAILABLE -> R.string.care_privacy_status_unavailable
    }

private fun ttsRes(status: TtsStatus): Int =
    when (status) {
        TtsStatus.READY -> R.string.care_privacy_status_on_device
        TtsStatus.INITIALIZING -> R.string.care_privacy_status_checking
        TtsStatus.TAMIL_MISSING -> R.string.care_privacy_status_install_tamil
        TtsStatus.UNAVAILABLE -> R.string.care_privacy_status_unavailable
    }
