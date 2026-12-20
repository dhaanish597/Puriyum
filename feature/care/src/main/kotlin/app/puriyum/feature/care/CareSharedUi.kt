package app.puriyum.feature.care

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.components.BottomNav
import app.puriyum.core.designsystem.components.BottomNavLabels
import app.puriyum.core.designsystem.components.BottomNavTab
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing

/** Bottom navigation bar using Care's localized labels. */
@Composable
internal fun CareBottomNav(
    selected: BottomNavTab,
    onSelect: (BottomNavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    BottomNav(
        selected = selected,
        labels =
            BottomNavLabels(
                speak = stringResource(R.string.care_nav_speak),
                phrases = stringResource(R.string.care_nav_phrases),
                history = stringResource(R.string.care_nav_history),
                privacy = stringResource(R.string.care_nav_privacy),
            ),
        onSelect = onSelect,
        modifier = modifier,
    )
}

/** Flat bordered surface card used across Care screens. */
@Composable
internal fun CareCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = PuriyumTheme.colors
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = PuriyumTheme.shapes.card,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.line),
            content = content,
        )
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = PuriyumTheme.shapes.card,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.line),
            content = content,
        )
    }
}

/** Simple label/value row used in Privacy and OnDeviceAi panels. */
@Composable
internal fun CareInfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = Spacing.s8),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PuriyumText(
            text = label,
            style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.SemiBold),
            color = PuriyumTheme.colors.ink,
            modifier = Modifier.weight(1f).padding(end = Spacing.s12),
        )
        PuriyumText(
            text = value,
            style = PuriyumTheme.typography.label,
            color = PuriyumTheme.colors.inkSubtle,
        )
    }
}

/** Section header title with optional subtitle. */
@Composable
internal fun CareSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
        PuriyumText(title, style = PuriyumTheme.typography.heading, color = PuriyumTheme.colors.ink)
        if (subtitle != null) {
            PuriyumText(subtitle, style = PuriyumTheme.typography.bodyEn, color = PuriyumTheme.colors.inkMuted)
        }
    }
}
