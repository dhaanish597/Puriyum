package app.puriyum.core.designsystem.theme

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

/**
 * The text primitive of the design system. It picks Noto Sans Tamil for Tamil strings and Inter otherwise
 * (see [fontFamilyFor]), and never fixes its height, so it wraps and scales with the system font size.
 */
@Composable
public fun PuriyumText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = PuriyumTheme.typography.body,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    val inkDefault = PuriyumTheme.colors.ink
    BasicText(
        text = text,
        modifier = modifier,
        style =
            style.copy(
                color = color.takeOrElse { style.color.takeOrElse { inkDefault } },
                fontFamily = fontFamilyFor(text),
                textAlign = textAlign ?: TextAlign.Unspecified,
            ),
        maxLines = maxLines,
        overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
    )
}
