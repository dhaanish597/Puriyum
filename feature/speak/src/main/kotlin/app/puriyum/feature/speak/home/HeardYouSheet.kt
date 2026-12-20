package app.puriyum.feature.speak.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.puriyum.core.designsystem.components.PhraseCard
import app.puriyum.core.designsystem.components.PrimaryButton
import app.puriyum.core.designsystem.components.PrimaryButtonVariant
import app.puriyum.core.designsystem.components.SecondaryButton
import app.puriyum.core.designsystem.components.TagData
import app.puriyum.core.designsystem.components.TagKind
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.ui.input.ClickEvent
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.feature.speak.R

/** Bottom sheet shown over Speak when the gate is `CONFIDENT`; never speaks automatically (INV-01). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HeardYouSheet(
    heardYou: HeardYouState,
    onSayIt: (ClickEvent) -> Unit,
    onNotThisOne: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PuriyumTheme.colors.bg,
    ) {
        HeardYouSheetContent(heardYou = heardYou, onSayIt = onSayIt, onNotThisOne = onNotThisOne)
    }
}

@Composable
private fun HeardYouSheetContent(
    heardYou: HeardYouState,
    onSayIt: (ClickEvent) -> Unit,
    onNotThisOne: () -> Unit,
) {
    val tag =
        if (heardYou.phrase.critical) {
            TagData(TagKind.MEDICINE, stringResource(R.string.speak_tag_medicine))
        } else {
            null
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.screenHorizontal)
                .padding(bottom = Spacing.s28),
        verticalArrangement = Arrangement.spacedBy(Spacing.s16),
    ) {
        BilingualText(
            primary = stringResource(R.string.speak_heard_you_title),
            secondary = enSub(R.string.speak_heard_you_title_en_sub),
            primaryStyle = PuriyumTheme.typography.title,
        )
        PhraseCard(ta = heardYou.phrase.textTa, en = heardYou.phrase.textEn, tag = tag)
        PrimaryButton(
            text = stringResource(R.string.speak_say_it),
            onClick = { onSayIt(ClickEvent) },
            modifier = Modifier.fillMaxWidth(),
            variant = PrimaryButtonVariant.YELLOW,
            large = true,
        )
        SecondaryButton(
            text = stringResource(R.string.speak_not_this_one),
            onClick = onNotThisOne,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
