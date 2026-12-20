package app.puriyum.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

private val DefaultInkMuted = PuriyumColors().inkMuted

/** Type scale from section 6.2. Sizes are in sp so all text scales with the system font size. */
@Immutable
public class PuriyumTypography(
    fontFamily: FontFamily = PuriyumFonts.Inter,
    inkMuted: Color = DefaultInkMuted,
) {
    /** 34/40, weight 800. */
    public val display: TextStyle = style(fontFamily, 34, 40, FontWeight.ExtraBold)

    /** 26/32, weight 800. */
    public val title: TextStyle = style(fontFamily, 26, 32, FontWeight.ExtraBold)

    /** Phrase cards: 24/32, weight 700. */
    public val phraseTa: TextStyle = style(fontFamily, 24, 32, FontWeight.Bold)

    /** 20/26, weight 700. */
    public val heading: TextStyle = style(fontFamily, 20, 26, FontWeight.Bold)

    /** 16/22, weight 500. */
    public val body: TextStyle = style(fontFamily, 16, 22, FontWeight.Medium)

    /** Second (English) line: 14/20, weight 500, muted ink. */
    public val bodyEn: TextStyle = style(fontFamily, 14, 20, FontWeight.Medium).copy(color = inkMuted)

    /** 13/18, weight 700. */
    public val label: TextStyle = style(fontFamily, 13, 18, FontWeight.Bold)

    /** Tag pills: 11/14, weight 800, letter spacing 0.04em. */
    public val tag: TextStyle = style(fontFamily, 11, 14, FontWeight.ExtraBold).copy(letterSpacing = 0.04.em)
}

private fun style(family: FontFamily, size: Int, line: Int, weight: FontWeight): TextStyle =
    TextStyle(fontFamily = family, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

/** Provides [PuriyumTypography] to the tree; read it through `PuriyumTheme.typography`. */
public val LocalPuriyumTypography: androidx.compose.runtime.ProvidableCompositionLocal<PuriyumTypography> =
    staticCompositionLocalOf { PuriyumTypography() }

/** Maps the Puriyum scale onto Material 3 text styles so stock M3 widgets match. */
public fun PuriyumTypography.toMaterialTypography(): Typography =
    Typography(
        displayLarge = display,
        displayMedium = title,
        headlineLarge = title,
        headlineMedium = heading,
        headlineSmall = heading,
        titleLarge = heading,
        titleMedium = body.copy(fontWeight = FontWeight.Bold),
        titleSmall = label,
        bodyLarge = body,
        bodyMedium = body,
        bodySmall = bodyEn,
        labelLarge = label,
        labelMedium = label,
        labelSmall = tag,
    )
