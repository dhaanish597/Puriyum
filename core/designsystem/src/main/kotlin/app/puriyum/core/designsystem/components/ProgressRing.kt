package app.puriyum.core.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme

private const val PERCENT_MAX = 100

/** The ring grows with the font scale up to this factor so a 200% label fits without clipping. */
private const val MAX_RING_FONT_SCALE = 2.0f
private const val FULL_CIRCLE_DEGREES = 360f
private const val START_ANGLE = -90f

/** Sweep angle in degrees for [percent], clamped to 0..100. */
public fun ringSweepDegrees(percent: Int): Float =
    percent.coerceIn(0, PERCENT_MAX) / PERCENT_MAX.toFloat() * FULL_CIRCLE_DEGREES

/**
 * Circular progress for the learning screen. [percent] is a real percentage (0..100). [contentDescription] is the
 * translated description, for example "Learning, 62 percent"; the number inside the ring is the Western digit
 * percentage in both languages (section 7).
 */
@Composable
public fun ProgressRing(
    percent: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 160.dp,
    strokeWidth: Dp = 14.dp,
) {
    val colors = PuriyumTheme.colors
    val clamped = percent.coerceIn(0, PERCENT_MAX)
    val density = LocalDensity.current
    val ringScale = density.fontScale.coerceIn(1f, MAX_RING_FONT_SCALE)
    val ringSize = size * ringScale
    Box(
        modifier =
            modifier
                .size(ringSize)
                .semantics(mergeDescendants = true) {
                    this.contentDescription = contentDescription
                    progressBarRangeInfo = ProgressBarRangeInfo(clamped.toFloat(), 0f..PERCENT_MAX.toFloat())
                },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(ringSize)) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val topLeft = Offset(inset, inset)
            drawArc(colors.chip, 0f, FULL_CIRCLE_DEGREES, false, topLeft, arcSize, style = Stroke(stroke))
            drawArc(
                colors.yellow,
                START_ANGLE,
                ringSweepDegrees(clamped),
                false,
                topLeft,
                arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        PuriyumText("$clamped%", style = PuriyumTheme.typography.display)
    }
}

@Preview(showBackground = true)
@Composable
internal fun ProgressRingPreview() {
    PuriyumTheme {
        ProgressRing(percent = 62, contentDescription = "Learning, 62 percent", modifier = Modifier)
    }
}
