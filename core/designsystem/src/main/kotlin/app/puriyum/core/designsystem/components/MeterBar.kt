package app.puriyum.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumTheme

/** Clamps [fraction] to 0..1 and treats NaN as 0. */
public fun clampFraction(fraction: Float): Float = if (fraction.isNaN()) 0f else fraction.coerceIn(0f, 1f)

/**
 * Thin horizontal bar for the calibrated probability of a candidate. The meter is decorative: the caller exposes
 * the strength label ("Strong match") as text next to it, so it is hidden from accessibility services.
 */
@Composable
public fun MeterBar(fraction: Float, selected: Boolean, modifier: Modifier = Modifier) {
    val colors = PuriyumTheme.colors
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(colors.chip, PuriyumTheme.shapes.pill)
                .clearAndSetSemantics { },
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(clampFraction(fraction))
                .background(if (selected) colors.ink else colors.meterIdle, PuriyumTheme.shapes.pill),
        )
    }
}

@Preview(showBackground = true, widthDp = 300)
@Composable
internal fun MeterBarPreview() {
    PuriyumTheme {
        Box(Modifier.padding(16.dp)) {
            MeterBar(fraction = 0.72f, selected = true)
        }
    }
}
