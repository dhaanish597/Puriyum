package app.puriyum.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget

/** The four home tabs from section 5.1. */
public enum class BottomNavTab(
    internal val icon: ImageVector,
) {
    /** Speak home. */
    SPEAK(Icons.Filled.Mic),

    /** Phrase board. */
    PHRASES(Icons.Filled.GridView),

    /** History. */
    HISTORY(Icons.Filled.History),

    /** Privacy. */
    PRIVACY(Icons.Filled.Lock),
}

/** Translated labels of the four tabs. */
@Immutable
public data class BottomNavLabels(
    val speak: String,
    val phrases: String,
    val history: String,
    val privacy: String,
) {
    internal fun labelFor(tab: BottomNavTab): String =
        when (tab) {
            BottomNavTab.SPEAK -> speak
            BottomNavTab.PHRASES -> phrases
            BottomNavTab.HISTORY -> history
            BottomNavTab.PRIVACY -> privacy
        }
}

/**
 * Bottom navigation: Speak, Phrases, History, Privacy, each an icon plus a label, at least 64 dp tall.
 * It grows and labels wrap to two lines at large font scales. Every tab is a
 * 48 dp or larger selectable target with the tab role so TalkBack reads "selected".
 */
@Composable
public fun BottomNav(
    selected: BottomNavTab,
    labels: BottomNavLabels,
    onSelect: (BottomNavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PuriyumTheme.colors
    Column(modifier.fillMaxWidth().background(colors.surface)) {
        HorizontalDivider(color = colors.line)
        Row(Modifier.fillMaxWidth().heightIn(min = TouchTarget.bottomNav).height(IntrinsicSize.Min)) {
            BottomNavTab.entries.forEach { tab ->
                NavItem(tab, labels.labelFor(tab), tab == selected) { onSelect(tab) }
            }
        }
    }
}

@Composable
private fun RowScope.NavItem(tab: BottomNavTab, label: String, isSelected: Boolean, onClick: () -> Unit) {
    val colors = PuriyumTheme.colors
    val tint = if (isSelected) colors.ink else colors.inkSubtle
    Column(
        modifier =
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .heightIn(min = TouchTarget.bottomNav)
                .selectable(selected = isSelected, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(width = 52.dp, height = 28.dp)
                .background(if (isSelected) colors.yellow else colors.surface, PuriyumTheme.shapes.pill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(tab.icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = tint)
        }
        PuriyumText(
            label,
            style =
                PuriyumTheme.typography.tag.copy(
                    fontSize = PuriyumTheme.typography.label.fontSize,
                    lineHeight = PuriyumTheme.typography.label.lineHeight,
                ),
            color = tint,
            maxLines = 2,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.s4, bottom = Spacing.s4),
        )
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
internal fun BottomNavPreview() {
    PuriyumTheme {
        Column {
            BottomNav(BottomNavTab.SPEAK, BottomNavLabels("Speak", "Phrases", "History", "Privacy"), {})
            BottomNav(BottomNavTab.PHRASES, BottomNavLabels("பேசு", "சொற்றொடர்", "வரலாறு", "தனியுரிமை"), {})
        }
    }
}
