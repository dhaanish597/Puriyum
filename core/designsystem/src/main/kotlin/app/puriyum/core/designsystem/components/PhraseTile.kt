package app.puriyum.core.designsystem.components

import android.icu.text.BreakIterator
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.designsystem.theme.containsTamil

/**
 * The glyph for the badge of a phrase tile: the first [maxClusters] (1 or 2) grapheme clusters of [text],
 * so a Tamil consonant with its vowel sign or pulli ("மா", "க்") is never split. If [text] has no Tamil, the first
 * character in upper case is used. Returns an empty string for blank text.
 */
public fun phraseGlyph(text: String, maxClusters: Int = 1): String {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return ""
    val start = trimmed.indexOfFirst { it.isLetter() && (!containsTamil(trimmed) || it.code in TAMIL_RANGE) }
    if (start < 0) return ""
    val body = trimmed.substring(start)
    val clusters = graphemeClusters(body, maxClusters.coerceIn(1, 2))
    return if (containsTamil(body)) clusters else clusters.uppercase()
}

private val TAMIL_RANGE = 0x0B80..0x0BFF

private fun graphemeClusters(text: String, count: Int): String {
    val iterator = BreakIterator.getCharacterInstance()
    iterator.setText(text)
    var end = 0
    repeat(count) {
        val next = iterator.next()
        if (next != BreakIterator.DONE) end = next
    }
    return text.substring(0, end)
}

/**
 * Tile of the quick phrase board: at least 96 dp tall, a glyph badge, an optional CONFIRM tag on critical
 * phrases, the Tamil line and the English line. Tapping is the speak authorization, so the tile is one button.
 * [confirmLabel] is the translated "CONFIRM" text.
 */
@Composable
public fun PhraseTile(
    ta: String,
    en: String,
    critical: Boolean,
    confirmLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PuriyumTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = TouchTarget.boardTile),
        shape = PuriyumTheme.shapes.card,
        color = colors.surface,
        border = BorderStroke(if (critical) 2.dp else 1.dp, if (critical) colors.red else colors.line),
    ) {
        Column(Modifier.padding(Spacing.s12), verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphBadge(phraseGlyph(ta), critical)
                Box(Modifier.weight(1f))
                if (critical) TagPill(TagKind.MEDICINE, confirmLabel)
            }
            PuriyumText(ta, style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold))
            PuriyumText(en, style = PuriyumTheme.typography.bodyEn, color = colors.inkMuted)
        }
    }
}

@Composable
private fun GlyphBadge(glyph: String, critical: Boolean) {
    val colors = PuriyumTheme.colors
    Box(
        modifier =
            Modifier
                .defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)
                .clearAndSetSemantics { }
                .background(if (critical) colors.redSoft else colors.yellowSoft, PuriyumTheme.shapes.round),
        contentAlignment = Alignment.Center,
    ) {
        PuriyumText(
            glyph,
            style = PuriyumTheme.typography.label,
            color = if (critical) colors.red else colors.yellowInk,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
internal fun PhraseTilePreview() {
    PuriyumTheme {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PhraseTile("தண்ணீர் வேணும்", "I need water", false, "CONFIRM", {}, Modifier.weight(1f))
            PhraseTile("BP மாத்திரை வேணும்", "My BP tablet", true, "CONFIRM", {}, Modifier.weight(1f))
        }
    }
}
