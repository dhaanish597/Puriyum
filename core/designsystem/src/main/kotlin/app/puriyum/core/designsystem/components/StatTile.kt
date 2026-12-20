@file:Suppress("MatchingDeclarationName")

package app.puriyum.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing

/** Emphasis of a [StatTile] value. */
public enum class StatAccent {
    /** Plain ink value. */
    NEUTRAL,

    /** Green value, for "understood well". */
    GOOD,

    /** Red value, for "need practice". */
    ATTENTION,
}

/** Small card with a big number and a caption, e.g. "24 phrases learned". Both strings come from the caller. */
@Composable
public fun StatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    accent: StatAccent = StatAccent.NEUTRAL,
) {
    val colors = PuriyumTheme.colors
    val valueColor: Color =
        when (accent) {
            StatAccent.NEUTRAL -> colors.ink
            StatAccent.GOOD -> colors.greenInk
            StatAccent.ATTENTION -> colors.red
        }
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        shape = PuriyumTheme.shapes.card,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.line),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.s12).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
        ) {
            PuriyumText(
                value,
                style = PuriyumTheme.typography.title.copy(fontWeight = FontWeight.ExtraBold),
                color = valueColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            PuriyumText(
                label,
                style = PuriyumTheme.typography.label,
                color = colors.inkSubtle,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
internal fun StatTilePreview() {
    PuriyumTheme {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("24", "phrases learned", Modifier.weight(1f))
            StatTile("21", "understood well", Modifier.weight(1f), StatAccent.GOOD)
            StatTile("3", "பயிற்சி தேவை", Modifier.weight(1f), StatAccent.ATTENTION)
        }
    }
}
