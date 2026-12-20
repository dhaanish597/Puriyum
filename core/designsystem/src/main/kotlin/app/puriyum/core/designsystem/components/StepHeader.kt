package app.puriyum.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget

/**
 * Top of the five onboarding steps: a 48 dp back button, the step caption ([stepLabel], e.g. "Step 2 of 5",
 * already translated) and [total] progress segments of which the first [step] are filled.
 */
@Composable
public fun StepHeader(
    step: Int,
    total: Int,
    onBack: () -> Unit,
    backContentDescription: String,
    stepLabel: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(TouchTarget.minimum)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = backContentDescription)
            }
            PuriyumText(stepLabel, style = PuriyumTheme.typography.label, color = PuriyumTheme.colors.inkSubtle)
        }
        StepSegments(step = step, total = total)
    }
}

@Composable
private fun StepSegments(step: Int, total: Int) {
    val colors = PuriyumTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
        horizontalArrangement = Arrangement.spacedBy(Spacing.s4),
    ) {
        repeat(total.coerceAtLeast(0)) { index ->
            Box(
                Modifier
                    .weight(1f)
                    .height(4.dp)
                    .background(if (index < step) colors.yellow else colors.line, PuriyumTheme.shapes.pill),
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
internal fun StepHeaderPreview() {
    PuriyumTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            StepHeader(step = 2, total = 5, {}, "Back", "Step 2 of 5")
            StepHeader(step = 3, total = 5, {}, "பின்செல்", "படி 3 / 5")
        }
    }
}
