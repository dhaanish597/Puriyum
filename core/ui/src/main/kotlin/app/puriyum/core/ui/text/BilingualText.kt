package app.puriyum.core.ui.text

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import java.util.Locale

private const val TAMIL_LANGUAGE = "ta"

/** Suffix of the English second line key (section 7): `consent_title` becomes `consent_title_en_sub`. */
public const val EN_SUB_SUFFIX: String = "_en_sub"

/** The resource name that holds the English second line for [key], following the section 7 convention. */
public fun enSubKeyFor(key: String): String = key + EN_SUB_SUFFIX

/** True when [languageTag] ("ta", "ta-IN", "TA") is Tamil. */
public fun isTamilLanguage(languageTag: String?): Boolean =
    languageTag != null && Locale.forLanguageTag(languageTag).language == TAMIL_LANGUAGE

/** True when the app is currently shown in Tamil (the per-app language, section 7). */
@Composable
@ReadOnlyComposable
public fun isTamilUi(): Boolean {
    val locales = LocalConfiguration.current.locales
    return !locales.isEmpty && locales[0].language == TAMIL_LANGUAGE
}

/**
 * Text for a string that has a Tamil primary line and an English second line (section 7, section 5.2).
 * Tamil UI: [primary] is Tamil and [secondary] is the smaller muted English line. English UI: pass `null` as
 * [secondary] and only [primary] shows. Both lines read as one TalkBack item.
 */
@Composable
public fun BilingualText(
    primary: String,
    secondary: String?,
    modifier: Modifier = Modifier,
    primaryStyle: TextStyle = PuriyumTheme.typography.body,
    secondaryStyle: TextStyle = PuriyumTheme.typography.bodyEn,
    primaryColor: Color = PuriyumTheme.colors.ink,
    textAlign: TextAlign? = null,
) {
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalAlignment = alignmentFor(textAlign),
    ) {
        PuriyumText(primary, style = primaryStyle, color = primaryColor, textAlign = textAlign)
        if (secondary != null) {
            PuriyumText(
                secondary,
                style = secondaryStyle,
                color = PuriyumTheme.colors.inkMuted,
                textAlign = textAlign,
            )
        }
    }
}

private fun alignmentFor(textAlign: TextAlign?): Alignment.Horizontal =
    if (textAlign == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start

/**
 * The English second line for a string that has an `_en_sub` twin: the twin's text in Tamil UI, `null` in English
 * UI (where the primary string is already English). Use it as
 * `BilingualText(stringResource(R.string.x), enSub(R.string.x_en_sub))`.
 */
@Composable
public fun enSub(
    @StringRes enSubId: Int,
): String? = if (isTamilUi()) stringResource(enSubId) else null

@Preview(showBackground = true)
@Composable
internal fun BilingualTextPreview() {
    PuriyumTheme {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BilingualText("தண்ணீர் வேணும்", "I need water")
            BilingualText("I need water", null)
        }
    }
}
