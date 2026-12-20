package app.puriyum.core.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumTheme

/** Idle bar height used by the flat waveform in the prototype (4 dp). */
public val WaveformMinBar: Dp = 4.dp

/**
 * Heights in pixels for each of [levels] (each clamped to 0..1), between [minHeight] and [maxHeight].
 * Pure so the scaling is unit tested.
 */
public fun waveformBarHeights(levels: List<Float>, minHeight: Float, maxHeight: Float): List<Float> =
    levels.map { minHeight + (maxHeight - minHeight) * clampFraction(it) }

/**
 * Bars that follow the microphone level. Pass a flat list (all 0) for the idle waveform, which draws 4 dp bars in
 * [color]. The waveform is decorative unless [contentDescription] is given.
 */
@Composable
public fun Waveform(
    levels: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    barWidth: Dp = 5.dp,
    barGap: Dp = 4.dp,
    contentDescription: String? = null,
) {
    val currentLevels by rememberUpdatedState(levels)
    val semanticsModifier =
        if (contentDescription != null) {
            Modifier.semantics { this.contentDescription = contentDescription }
        } else {
            Modifier
        }
    Canvas(modifier.then(semanticsModifier).height(height)) {
        val heights = waveformBarHeights(currentLevels, WaveformMinBar.toPx(), size.height)
        val barPx = barWidth.toPx()
        val total = heights.size * barPx + (heights.size - 1).coerceAtLeast(0) * barGap.toPx()
        var x = (size.width - total) / 2f
        heights.forEach { h ->
            drawRoundRect(
                color = color,
                topLeft = Offset(x, (size.height - h) / 2f),
                size = Size(barPx, h),
                cornerRadius = CornerRadius(barPx / 2f),
            )
            x += barPx + barGap.toPx()
        }
    }
}

@Preview(showBackground = true, widthDp = 320)
@Composable
internal fun WaveformPreview() {
    PuriyumTheme {
        Column(Modifier.padding(16.dp)) {
            Waveform(List(PREVIEW_BARS) { 0f }, PuriyumTheme.colors.wave, Modifier.fillMaxWidth())
            Waveform(List(PREVIEW_BARS) { previewLevel(it) }, PuriyumTheme.colors.green, Modifier.fillMaxWidth())
        }
    }
}

private const val PREVIEW_BARS = 24

private fun previewLevel(index: Int): Float = (index % PREVIEW_PERIOD) / (PREVIEW_PERIOD - 1).toFloat()

private const val PREVIEW_PERIOD = 5
