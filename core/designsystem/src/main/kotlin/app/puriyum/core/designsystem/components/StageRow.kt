@file:Suppress("MatchingDeclarationName")

package app.puriyum.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing

/** Progress of one learning stage. */
public enum class StageState {
    /** Not started yet. */
    PENDING,

    /** Running now. */
    NOW,

    /** Finished. */
    DONE,
}

/**
 * One of the four learning stages. [stateDescription] is the translated state ("Done", "Now", "Waiting") read
 * out by TalkBack because the icon alone does not carry it. [subtitle] is optional.
 */
@Composable
public fun StageRow(
    state: StageState,
    title: String,
    stateDescription: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val colors = PuriyumTheme.colors
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { this.stateDescription = stateDescription },
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StageMarker(state)
        Column(Modifier.padding(vertical = Spacing.s4)) {
            PuriyumText(
                title,
                style = PuriyumTheme.typography.body,
                color = if (state == StageState.PENDING) colors.inkMuted else colors.ink,
            )
            if (subtitle != null) PuriyumText(subtitle, style = PuriyumTheme.typography.bodyEn)
        }
    }
}

@Composable
private fun StageMarker(state: StageState) {
    val colors = PuriyumTheme.colors
    val base = Modifier.size(28.dp)
    when (state) {
        StageState.DONE -> {
            Box(base.background(colors.green, PuriyumTheme.shapes.round), Alignment.Center) {
                Icon(Icons.Filled.Check, null, Modifier.size(18.dp), tint = colors.surface)
            }
        }

        StageState.NOW -> {
            val ring = base.border(BorderStroke(3.dp, colors.yellow), PuriyumTheme.shapes.round)
            Box(ring, Alignment.Center) {
                Box(Modifier.size(10.dp).background(colors.yellow, PuriyumTheme.shapes.round))
            }
        }

        StageState.PENDING -> {
            Box(base.border(BorderStroke(2.dp, colors.lineStrong), PuriyumTheme.shapes.round))
        }
    }
}

@Preview(showBackground = true, widthDp = 340)
@Composable
internal fun StageRowPreview() {
    PuriyumTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StageRow(StageState.DONE, "Reading your 48 recordings", "Done")
            StageRow(StageState.NOW, "Turning sound into patterns", "Now", subtitle = "Speech encoder on this phone")
            StageRow(StageState.PENDING, "உங்கள் மாதிரியை உருவாக்குகிறது", "Waiting")
        }
    }
}
