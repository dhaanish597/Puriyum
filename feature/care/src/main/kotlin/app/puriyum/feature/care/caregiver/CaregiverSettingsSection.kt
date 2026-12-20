@file:Suppress("MatchingDeclarationName")

package app.puriyum.feature.care.caregiver

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import app.puriyum.core.data.settings.Settings
import app.puriyum.core.designsystem.components.ChoiceCard
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.model.VoiceOutput
import app.puriyum.feature.care.CareCard
import app.puriyum.feature.care.CareConstants
import app.puriyum.feature.care.CareSectionHeader
import app.puriyum.feature.care.R
import java.util.Locale
import kotlin.math.roundToInt

/** Settings callbacks passed from [CaregiverScreen]. */
public data class CaregiverSettingsActions(
    val onSpeechRateChange: (Float) -> Unit,
    val onVoiceOutputChange: (VoiceOutput) -> Unit,
    val onDwellEnabledChange: (Boolean) -> Unit,
    val onDwellMsChange: (Int) -> Unit,
    val onHistoryAutoDeleteChange: (Boolean) -> Unit,
    val onNnapiAllowedChange: (Boolean) -> Unit,
)

@Composable
internal fun CaregiverSettingsSection(
    settings: Settings,
    showNnapiSetting: Boolean,
    actions: CaregiverSettingsActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
        CareSectionHeader(title = stringResource(R.string.care_settings_heading))
        SpeechRateCard(settings.speechRate, actions.onSpeechRateChange)
        VoiceOutputCard(settings.voiceOutput, actions.onVoiceOutputChange)
        DwellCard(settings.dwellEnabled, settings.dwellMs, actions.onDwellEnabledChange, actions.onDwellMsChange)
        ToggleCard(
            title = stringResource(R.string.care_setting_auto_delete),
            subtitle = null,
            checked = settings.historyAutoDelete,
            onCheckedChange = actions.onHistoryAutoDeleteChange,
        )
        if (showNnapiSetting) {
            ToggleCard(
                title = stringResource(R.string.care_setting_nnapi),
                subtitle = stringResource(R.string.care_setting_nnapi_sub),
                checked = settings.nnapiAllowed,
                onCheckedChange = actions.onNnapiAllowedChange,
            )
        }
    }
}

@Composable
private fun SpeechRateCard(
    rate: Float,
    onRateChange: (Float) -> Unit,
) {
    val formatted =
        String.format(
            Locale.ROOT,
            "%.2f",
            (rate * CareConstants.SPEECH_RATE_DECIMALS).roundToInt() / CareConstants.SPEECH_RATE_DECIMALS,
        )
    CareCard {
        Column(Modifier.padding(Spacing.s16), verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
            PuriyumText(
                text = stringResource(R.string.care_setting_speech_rate, formatted),
                style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.SemiBold),
            )
            Slider(
                value = rate.coerceIn(Settings.MIN_SPEECH_RATE, Settings.MAX_SPEECH_RATE),
                onValueChange = onRateChange,
                valueRange = Settings.MIN_SPEECH_RATE..Settings.MAX_SPEECH_RATE,
            )
        }
    }
}

@Composable
private fun VoiceOutputCard(
    output: VoiceOutput,
    onChange: (VoiceOutput) -> Unit,
) {
    CareCard {
        Column(Modifier.padding(Spacing.s16), verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
            PuriyumText(
                text = stringResource(R.string.care_setting_voice_output),
                style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.SemiBold),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
                ChoiceCard(
                    text = stringResource(R.string.care_voice_tamil_tts),
                    selected = output == VoiceOutput.TAMIL_TTS,
                    onClick = { onChange(VoiceOutput.TAMIL_TTS) },
                    modifier = Modifier.weight(1f),
                )
                ChoiceCard(
                    text = stringResource(R.string.care_voice_family),
                    selected = output == VoiceOutput.FAMILY_VOICE,
                    onClick = { onChange(VoiceOutput.FAMILY_VOICE) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun DwellCard(
    enabled: Boolean,
    dwellMs: Int,
    onEnabledChange: (Boolean) -> Unit,
    onDelayChange: (Int) -> Unit,
) {
    CareCard {
        Column(Modifier.padding(Spacing.s16), verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
            ToggleRow(
                title = stringResource(R.string.care_setting_dwell),
                subtitle = stringResource(R.string.care_setting_dwell_sub),
                checked = enabled,
                onCheckedChange = onEnabledChange,
            )
            if (enabled) {
                PuriyumText(
                    text = stringResource(R.string.care_setting_dwell_delay, dwellMs),
                    style = PuriyumTheme.typography.label,
                    color = PuriyumTheme.colors.inkSubtle,
                )
                Slider(
                    value =
                        dwellMs
                            .toFloat()
                            .coerceIn(Settings.MIN_DWELL_MS.toFloat(), Settings.MAX_DWELL_MS.toFloat()),
                    onValueChange = { raw ->
                        val stepped =
                            (raw / CareConstants.DWELL_STEP_MS).roundToInt() * CareConstants.DWELL_STEP_MS
                        onDelayChange(stepped)
                    },
                    valueRange = Settings.MIN_DWELL_MS.toFloat()..Settings.MAX_DWELL_MS.toFloat(),
                )
            }
        }
    }
}

@Composable
private fun ToggleCard(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    CareCard {
        ToggleRow(
            title = title,
            subtitle = subtitle,
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.padding(Spacing.s16),
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PuriyumTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = Spacing.s12), verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
            PuriyumText(title, style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.SemiBold))
            if (subtitle != null) {
                PuriyumText(subtitle, style = PuriyumTheme.typography.bodyEn, color = colors.inkMuted)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = colors.surface,
                    checkedTrackColor = colors.green,
                ),
        )
    }
}
