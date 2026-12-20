package app.puriyum.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget

/**
 * A card the person selects, such as the language choice or "Who is setting up today?". Selected state is a
 * soft-yellow fill with a 2 dp ink border and is exposed to accessibility services through `selectable`.
 * The ink text on soft yellow keeps contrast above 4.5:1 (never put muted ink on yellow).
 */
@Composable
public fun ChoiceCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Dp = TouchTarget.primary,
    role: Role = Role.RadioButton,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = PuriyumTheme.colors
    Surface(
        modifier =
            modifier
                .heightIn(min = minHeight)
                .selectable(selected = selected, role = role, onClick = onClick),
        shape = PuriyumTheme.shapes.card,
        color = if (selected) colors.yellowSoft else colors.surface,
        border = if (selected) BorderStroke(2.dp, colors.ink) else BorderStroke(1.dp, colors.line),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Spacing.s16, vertical = Spacing.s12),
            verticalArrangement = Arrangement.Center,
            content = content,
        )
    }
}

/** A [ChoiceCard] holding one line of text, as used by the language and "who is setting up" choices. */
@Composable
public fun ChoiceCard(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Dp = TouchTarget.primary,
) {
    ChoiceCard(selected = selected, onClick = onClick, modifier = modifier, minHeight = minHeight) {
        PuriyumText(text, style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold))
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
internal fun ChoiceCardPreview() {
    PuriyumTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceCard("தமிழ்", selected = true, onClick = {}, modifier = Modifier.fillMaxWidth())
            ChoiceCard("English", selected = false, onClick = {}, modifier = Modifier.fillMaxWidth())
        }
    }
}
