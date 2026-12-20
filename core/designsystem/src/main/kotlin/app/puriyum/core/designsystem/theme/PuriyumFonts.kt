package app.puriyum.core.designsystem.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import app.puriyum.core.designsystem.R

private val bundledWeights: List<FontWeight> =
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)

private fun variableFamily(resId: Int): FontFamily =
    FontFamily(
        bundledWeights.map { weight ->
            Font(
                resId = resId,
                weight = weight,
                variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
            )
        },
    )

/**
 * Bundled fonts (source of truth 6.2, both SIL OFL 1.1). Both are variable fonts, so weights 400 to 800 come from
 * one file each through `FontVariation.weight`, which works on API 26 and later.
 *
 * Compose picks one font file per text style and cannot fall back per glyph across two bundled families, so a
 * string uses [Inter] unless it contains Tamil, in which case [NotoSansTamil] is used. See [fontFamilyFor].
 */
public object PuriyumFonts {
    /** Inter for Latin text. */
    public val Inter: FontFamily by lazy(LazyThreadSafetyMode.NONE) { variableFamily(R.font.inter_variable) }

    /** Noto Sans Tamil for Tamil text; it also carries Latin digits and punctuation for mixed strings. */
    public val NotoSansTamil: FontFamily by lazy(LazyThreadSafetyMode.NONE) {
        variableFamily(R.font.noto_sans_tamil_variable)
    }
}

private const val TAMIL_BLOCK_START = 0x0B80
private const val TAMIL_BLOCK_END = 0x0BFF

/** True when [text] contains at least one character of the Tamil Unicode block. */
public fun containsTamil(text: String): Boolean = text.any { it.code in TAMIL_BLOCK_START..TAMIL_BLOCK_END }

/** Picks the bundled family that can render [text]: Noto Sans Tamil if it has Tamil, otherwise Inter. */
public fun fontFamilyFor(text: String): FontFamily =
    if (containsTamil(text)) PuriyumFonts.NotoSansTamil else PuriyumFonts.Inter
