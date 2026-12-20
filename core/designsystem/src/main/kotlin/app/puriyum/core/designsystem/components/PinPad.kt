package app.puriyum.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget

/** Number of digits of the caregiver PIN (section 5.2, screen 12). */
public const val PIN_LENGTH: Int = 4

/** Digits entered so far. Immutable: every change returns a new value. */
@Immutable
public data class PinEntry(
    val digits: String = "",
) {
    /** True once [PIN_LENGTH] digits have been entered. */
    public val isComplete: Boolean get() = digits.length == PIN_LENGTH

    /** Adds [digit] (0..9). Ignored when the PIN is already complete or [digit] is not a single digit. */
    public fun append(digit: Int): PinEntry =
        if (isComplete || digit !in DIGIT_RANGE) this else PinEntry(digits + digit)

    /** Removes the last digit; no change when empty. */
    public fun dropLast(): PinEntry = PinEntry(digits.dropLast(1))
}

/**
 * Dot indicator for a PIN being typed. [contentDescription] is the translated summary ("2 of 4 digits entered");
 * the digits themselves are never exposed to accessibility services.
 */
@Composable
public fun PinDots(entered: Int, contentDescription: String, modifier: Modifier = Modifier) {
    val colors = PuriyumTheme.colors
    Row(
        modifier = modifier.semantics { this.contentDescription = contentDescription },
        horizontalArrangement = Arrangement.spacedBy(Spacing.s16),
    ) {
        repeat(PIN_LENGTH) { index ->
            Box(
                Modifier
                    .size(16.dp)
                    .background(if (index < entered) colors.ink else colors.line, PuriyumTheme.shapes.round),
            )
        }
    }
}

/**
 * Numeric keypad with keys of 64 dp (above the 48 dp minimum). The caller owns the [PinEntry] state and the
 * verification; this composable only reports taps. [backspaceContentDescription] names the icon-only delete key.
 */
@Composable
public fun PinPad(
    onDigit: (Int) -> Unit,
    onBackspace: () -> Unit,
    backspaceContentDescription: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.widthIn(max = PAD_MAX_WIDTH), verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
        KEY_ROWS.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s12)) {
                row.forEach { digit -> DigitKey(digit, onDigit) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s12)) {
            EmptyKeySlot()
            DigitKey(0, onDigit)
            BackspaceKey(onBackspace, backspaceContentDescription)
        }
    }
}

@Composable
private fun RowScope.EmptyKeySlot() {
    Box(Modifier.weight(1f).heightIn(min = TouchTarget.large).clearAndSetSemantics { })
}

private val PAD_MAX_WIDTH = 288.dp

@Composable
private fun RowScope.DigitKey(digit: Int, onDigit: (Int) -> Unit) {
    Surface(
        onClick = { onDigit(digit) },
        modifier = Modifier.weight(1f).heightIn(min = TouchTarget.large),
        shape = PuriyumTheme.shapes.button,
        color = PuriyumTheme.colors.surface,
        border = BorderStroke(1.dp, PuriyumTheme.colors.lineStrong),
    ) {
        Box(contentAlignment = Alignment.Center) {
            PuriyumText(digit.toString(), style = PuriyumTheme.typography.title, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun RowScope.BackspaceKey(onBackspace: () -> Unit, description: String) {
    Surface(
        onClick = onBackspace,
        modifier = Modifier.weight(1f).heightIn(min = TouchTarget.large),
        shape = PuriyumTheme.shapes.button,
        color = PuriyumTheme.colors.chip,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = description)
        }
    }
}

@Preview(showBackground = true, widthDp = 340)
@Composable
internal fun PinPadPreview() {
    PuriyumTheme {
        Column(
            Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PinDots(2, "2 of 4 digits entered")
            PinPad({}, {}, "Delete last digit")
        }
    }
}

private val DIGIT_RANGE = 0..9
private val KEY_ROWS = listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9))
