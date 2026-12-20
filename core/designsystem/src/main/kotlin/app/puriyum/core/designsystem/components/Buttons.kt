@file:Suppress("MatchingDeclarationName")

package app.puriyum.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget

/** Colour variants of [PrimaryButton]. */
public enum class PrimaryButtonVariant {
    /** Dark ink fill, white text. */
    INK,

    /** Brand yellow fill, ink text. */
    YELLOW,

    /** Green fill, white text; used for "Yes, say it" on the medicine check. */
    GREEN,
}

private class ButtonLook(
    val container: Color,
    val content: Color,
    val border: BorderStroke?,
)

@Composable
private fun ButtonBase(
    text: String,
    onClick: () -> Unit,
    look: ButtonLook,
    modifier: Modifier,
    enabled: Boolean,
    minHeight: Dp,
    leadingIcon: ImageVector?,
) {
    val colors = PuriyumTheme.colors
    val container = if (enabled) look.container else colors.chip
    val content = if (enabled) look.content else colors.inkMuted
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = minHeight),
        enabled = enabled,
        shape = PuriyumTheme.shapes.button,
        color = container,
        contentColor = content,
        border = if (enabled) look.border else BorderStroke(1.dp, colors.line),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.s20, vertical = Spacing.s12),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(Spacing.s8))
            }
            PuriyumText(
                text = text,
                style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold),
                color = content,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Main action of a screen: at least 56 dp tall (64 dp when [large]). [text] is already translated. */
@Composable
public fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: PrimaryButtonVariant = PrimaryButtonVariant.INK,
    enabled: Boolean = true,
    large: Boolean = false,
    leadingIcon: ImageVector? = null,
) {
    val colors = PuriyumTheme.colors
    val look =
        when (variant) {
            PrimaryButtonVariant.INK -> ButtonLook(colors.ink, colors.surface, null)
            PrimaryButtonVariant.YELLOW -> ButtonLook(colors.yellow, colors.ink, null)
            PrimaryButtonVariant.GREEN -> ButtonLook(colors.green, colors.surface, null)
        }
    ButtonBase(
        text,
        onClick,
        look,
        modifier,
        enabled,
        minHeight = if (large) TouchTarget.large else TouchTarget.primary,
        leadingIcon = leadingIcon,
    )
}

/** Quieter action next to a [PrimaryButton], such as "No, go back". Same 56 dp minimum height. */
@Composable
public fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    large: Boolean = false,
    leadingIcon: ImageVector? = null,
) {
    val colors = PuriyumTheme.colors
    val look = ButtonLook(colors.surface, colors.ink, BorderStroke(2.dp, colors.lineStrong))
    ButtonBase(
        text,
        onClick,
        look,
        modifier,
        enabled,
        minHeight = if (large) TouchTarget.large else TouchTarget.primary,
        leadingIcon = leadingIcon,
    )
}

/** Destructive action such as "Delete everything": red text on the soft red fill with a red border. */
@Composable
public fun DangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    val colors = PuriyumTheme.colors
    val look = ButtonLook(colors.redSoft, colors.red, BorderStroke(2.dp, colors.red))
    ButtonBase(text, onClick, look, modifier, enabled, TouchTarget.primary, leadingIcon)
}

@Preview(showBackground = true, widthDp = 360)
@Composable
internal fun ButtonsPreviewEnglish() {
    PuriyumTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryButton("Start setup", {}, Modifier.fillMaxWidth())
            PrimaryButton(
                "Yes, say it",
                {},
                Modifier.fillMaxWidth(),
                PrimaryButtonVariant.GREEN,
                large = true,
                leadingIcon = Icons.Filled.Check,
            )
            PrimaryButton("Say it", {}, Modifier.fillMaxWidth(), PrimaryButtonVariant.YELLOW, enabled = false)
            SecondaryButton("No, go back", {}, Modifier.fillMaxWidth())
            DangerButton("Delete everything", {}, Modifier.fillMaxWidth())
        }
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
internal fun ButtonsPreviewTamil() {
    PuriyumTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryButton("அமைப்பைத் தொடங்கு", {}, Modifier.fillMaxWidth(), PrimaryButtonVariant.YELLOW)
            SecondaryButton("இல்லை, திரும்பு", {}, Modifier.fillMaxWidth())
            DangerButton("எல்லாவற்றையும் நீக்கு", {}, Modifier.fillMaxWidth())
        }
    }
}
