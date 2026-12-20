package app.puriyum.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing

/** Number of days the chart shows. */
public const val WEEK_DAYS: Int = 7

/**
 * Bar heights as fractions (0..1) of the tallest day. Negative counts count as 0; when every day is 0 all
 * fractions are 0. Pure so it can be unit tested.
 */
public fun weekBarFractions(values: List<Int>): List<Float> {
    val safe = values.map { it.coerceAtLeast(0) }
    val max = safe.maxOrNull() ?: 0
    return if (max == 0) safe.map { 0f } else safe.map { it.toFloat() / max }
}

/**
 * Seven bars for "Phrases spoken this week". [values] and [dayLabels] hold [WEEK_DAYS] entries (extra entries are
 * ignored, missing ones are not drawn); [todayIndex] is highlighted in brand yellow, the rest use the idle wave
 * colour. [contentDescription] is the translated summary read by TalkBack, since the bars alone carry no text.
 */
@Composable
public fun WeekBarChart(
    values: List<Int>,
    dayLabels: List<String>,
    todayIndex: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 96.dp,
) {
    val colors = PuriyumTheme.colors
    val fractions = weekBarFractions(values.take(WEEK_DAYS))
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { this.contentDescription = contentDescription },
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        fractions.forEachIndexed { index, fraction ->
            Column(
                modifier = Modifier.weight(1f).clearAndSetSemantics { },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.s4),
            ) {
                Box(Modifier.height(chartHeight).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(fraction.coerceAtLeast(MIN_BAR_FRACTION))
                            .background(
                                if (index == todayIndex) colors.yellow else colors.wave,
                                PuriyumTheme.shapes.checkbox,
                            ),
                    )
                }
                PuriyumText(
                    dayLabels.getOrElse(index) { "" },
                    style = PuriyumTheme.typography.label,
                    color = if (index == todayIndex) colors.ink else colors.inkSubtle,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = Spacing.s4),
                )
            }
        }
    }
}

private const val MIN_BAR_FRACTION = 0.04f

@Preview(showBackground = true, widthDp = 340)
@Composable
internal fun WeekBarChartPreview() {
    PuriyumTheme {
        Box(Modifier.padding(16.dp)) {
            WeekBarChart(
                values = PREVIEW_VALUES,
                dayLabels = listOf("M", "T", "W", "T", "F", "S", "S"),
                todayIndex = 6,
                contentDescription = "Phrases spoken this week",
            )
        }
    }
}

private val PREVIEW_VALUES = listOf(4, 7, 3, 9, 5, 0, 6)
