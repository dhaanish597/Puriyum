package app.puriyum.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumColors
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme

/** The kinds of tag pill from section 6.4 and the history screen (5.2, screen 13). */
public enum class TagKind {
    /** Safety critical phrase (red). */
    MEDICINE,

    /** Ordinary phrase (grey). */
    PHRASE,

    /** Spoken aloud (green). */
    SPOKEN,

    /** Safety critical phrase that the person confirmed (red). */
    CONFIRMED,

    /** Puriyum stayed quiet (grey). */
    STAYED_QUIET,

    /** Spoken from the phrase board (yellow). */
    BOARD,

    /** Spoken as a quick reply (grey). */
    QUICK_REPLY,
}

/** A tag kind together with its already translated label. */
@Immutable
public data class TagData(
    val kind: TagKind,
    val label: String,
)

/** Fill and text colours of a [TagKind], taken from section 6.1. */
@Immutable
public data class TagColors(
    val container: Color,
    val content: Color,
)

/** Maps a [TagKind] to its colours. */
public fun TagKind.colors(palette: PuriyumColors): TagColors =
    when (this) {
        TagKind.MEDICINE, TagKind.CONFIRMED -> TagColors(palette.redSoft, palette.red)
        TagKind.SPOKEN -> TagColors(palette.greenSoft, palette.greenInk)
        TagKind.BOARD -> TagColors(palette.yellowSoft, palette.yellowInk)
        TagKind.PHRASE, TagKind.STAYED_QUIET, TagKind.QUICK_REPLY -> TagColors(palette.chip, palette.inkSubtle)
    }

/** Small fully rounded label such as MEDICINE or Spoken. [label] is already translated by the caller. */
@Composable
public fun TagPill(kind: TagKind, label: String, modifier: Modifier = Modifier) {
    val colors = kind.colors(PuriyumTheme.colors)
    PuriyumText(
        text = label,
        modifier =
            modifier
                .background(colors.container, PuriyumTheme.shapes.pill)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        style = PuriyumTheme.typography.tag,
        color = colors.content,
        maxLines = 2,
    )
}

@Preview(showBackground = true)
@Composable
internal fun TagPillPreview() {
    PuriyumTheme {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TagPill(TagKind.MEDICINE, "MEDICINE")
            TagPill(TagKind.SPOKEN, "பேசியது")
            TagPill(TagKind.BOARD, "Board")
            TagPill(TagKind.STAYED_QUIET, "அமைதி")
        }
    }
}
