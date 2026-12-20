package app.puriyum.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing

/**
 * Two-button confirmation, for example "Delete all 48 recordings and the voice model? This can't be undone."
 * with Keep and Delete. The dismiss button is first in reading order so the safe choice is never the hardest to
 * reach; when [destructive] the confirm button is a [DangerButton]. Dialogs are the only place with a shadow.
 */
@Composable
public fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
) {
    Dialog(onDismissRequest = onDismiss) {
        ConfirmDialogContent(title, message, confirmLabel, dismissLabel, onConfirm, onDismiss, modifier, destructive)
    }
}

@Composable
internal fun ConfirmDialogContent(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = PuriyumTheme.shapes.card,
        color = PuriyumTheme.colors.surface,
        shadowElevation = 16.dp,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(Spacing.s24),
            verticalArrangement = Arrangement.spacedBy(Spacing.s12),
        ) {
            PuriyumText(title, modifier = Modifier.semantics { heading() }, style = PuriyumTheme.typography.heading)
            PuriyumText(message, style = PuriyumTheme.typography.body, color = PuriyumTheme.colors.inkSubtle)
            SecondaryButton(dismissLabel, onDismiss, Modifier.fillMaxWidth())
            if (destructive) {
                DangerButton(confirmLabel, onConfirm, Modifier.fillMaxWidth())
            } else {
                PrimaryButton(confirmLabel, onConfirm, Modifier.fillMaxWidth())
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 340)
@Composable
internal fun ConfirmDialogPreview() {
    PuriyumTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ConfirmDialogContent(
                "Delete everything?",
                "Delete all 48 recordings and the voice model? This can't be undone.",
                "Delete",
                "Keep",
                {},
                {},
                destructive = true,
            )
            ConfirmDialogContent(
                "எல்லாவற்றையும் நீக்கவா?",
                "48 பதிவுகளையும் குரல் மாதிரியையும் நீக்கவா? இதைத் திரும்பப் பெற முடியாது.",
                "நீக்கு",
                "வைத்திரு",
                {},
                {},
                destructive = true,
            )
        }
    }
}
