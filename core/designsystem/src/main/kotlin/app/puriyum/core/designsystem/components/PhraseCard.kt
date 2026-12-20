package app.puriyum.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing

/**
 * Shows one phrase: Tamil line large, English gloss below, and an optional [tag]. Phrase text always shows both
 * languages regardless of the UI language (section 5.2). The card merges into one accessibility node.
 */
@Composable
public fun PhraseCard(
    ta: String,
    en: String,
    modifier: Modifier = Modifier,
    tag: TagData? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        shape = PuriyumTheme.shapes.card,
        color = PuriyumTheme.colors.surface,
        border = BorderStroke(1.dp, PuriyumTheme.colors.line),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.s20),
            verticalArrangement = Arrangement.spacedBy(Spacing.s8),
        ) {
            if (tag != null) TagPill(tag.kind, tag.label)
            PuriyumText(ta, style = PuriyumTheme.typography.phraseTa)
            PuriyumText(en, style = PuriyumTheme.typography.bodyEn, color = PuriyumTheme.colors.inkMuted)
        }
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
internal fun PhraseCardPreview() {
    PuriyumTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PhraseCard("தண்ணீர் வேணும்", "I need water")
            PhraseCard("BP மாத்திரை வேணும்", "My BP tablet", tag = TagData(TagKind.MEDICINE, "MEDICINE"))
        }
    }
}
