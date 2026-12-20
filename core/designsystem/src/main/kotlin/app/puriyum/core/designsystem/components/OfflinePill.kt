package app.puriyum.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme

/** Green "Offline ready" / "Works offline" pill with a status dot. [label] is already translated. */
@Composable
public fun OfflinePill(label: String, modifier: Modifier = Modifier) {
    val colors = PuriyumTheme.colors
    Row(
        modifier =
            modifier
                .background(colors.greenSoft, PuriyumTheme.shapes.pill)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.size(8.dp).background(colors.green, PuriyumTheme.shapes.round))
        Spacer(Modifier.width(6.dp))
        PuriyumText(label, style = PuriyumTheme.typography.label, color = colors.greenInk)
    }
}

@Preview(showBackground = true)
@Composable
internal fun OfflinePillPreview() {
    PuriyumTheme {
        Row(Modifier.padding(16.dp)) {
            OfflinePill("Offline ready")
            Spacer(Modifier.width(8.dp))
            OfflinePill("ஆஃப்லைனில் தயார்")
        }
    }
}
