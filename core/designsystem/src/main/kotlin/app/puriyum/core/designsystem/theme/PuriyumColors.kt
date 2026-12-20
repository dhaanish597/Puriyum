package app.puriyum.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val DefaultBg = Color(0xFFFAFAF7)
private val DefaultSurface = Color(0xFFFFFFFF)
private val DefaultInk = Color(0xFF141414)
private val DefaultInkMuted = Color(0xFF5B5A55)
private val DefaultInkSubtle = Color(0xFF4A4945)
private val DefaultYellow = Color(0xFFF5C400)
private val DefaultYellowSoft = Color(0xFFFFF3C4)
private val DefaultYellowSofter = Color(0xFFFFF8DE)
private val DefaultYellowInk = Color(0xFF3A3200)
private val DefaultLine = Color(0xFFE6E4DC)
private val DefaultLineStrong = Color(0xFFDAD8CF)
private val DefaultChip = Color(0xFFF1EFE8)
private val DefaultWave = Color(0xFFD6D3C9)
private val DefaultMeterIdle = Color(0xFFB9B6AC)
private val DefaultGreen = Color(0xFF1E8E5A)
private val DefaultGreenSoft = Color(0xFFE3F4EA)
private val DefaultGreenInk = Color(0xFF145C3B)
private val DefaultRed = Color(0xFF9B1C14)
private val DefaultRedSoft = Color(0xFFFDE3E1)
private val DefaultDivider = Color(0xFFEFEDE6)

/** Colour tokens from source of truth section 6.1. Light theme only. */
@Immutable
public class PuriyumColors(
    public val bg: Color = DefaultBg,
    public val surface: Color = DefaultSurface,
    public val ink: Color = DefaultInk,
    public val inkMuted: Color = DefaultInkMuted,
    public val inkSubtle: Color = DefaultInkSubtle,
    public val yellow: Color = DefaultYellow,
    public val yellowSoft: Color = DefaultYellowSoft,
    public val yellowSofter: Color = DefaultYellowSofter,
    public val yellowInk: Color = DefaultYellowInk,
    public val line: Color = DefaultLine,
    public val lineStrong: Color = DefaultLineStrong,
    public val chip: Color = DefaultChip,
    public val wave: Color = DefaultWave,
    public val meterIdle: Color = DefaultMeterIdle,
    public val green: Color = DefaultGreen,
    public val greenSoft: Color = DefaultGreenSoft,
    public val greenInk: Color = DefaultGreenInk,
    public val red: Color = DefaultRed,
    public val redSoft: Color = DefaultRedSoft,
    public val divider: Color = DefaultDivider,
)

/** Provides [PuriyumColors] to the tree; read it through `PuriyumTheme.colors`. */
public val LocalPuriyumColors: androidx.compose.runtime.ProvidableCompositionLocal<PuriyumColors> =
    staticCompositionLocalOf { PuriyumColors() }

/** Maps the Puriyum tokens onto a Material 3 light colour scheme so stock M3 widgets match. */
public fun PuriyumColors.toMaterialColorScheme(): ColorScheme =
    lightColorScheme(
        primary = ink,
        onPrimary = surface,
        primaryContainer = yellow,
        onPrimaryContainer = ink,
        secondary = yellow,
        onSecondary = ink,
        secondaryContainer = yellowSoft,
        onSecondaryContainer = ink,
        tertiary = green,
        onTertiary = surface,
        tertiaryContainer = greenSoft,
        onTertiaryContainer = greenInk,
        background = bg,
        onBackground = ink,
        surface = surface,
        onSurface = ink,
        surfaceVariant = chip,
        onSurfaceVariant = inkMuted,
        surfaceTint = Color.Transparent,
        outline = lineStrong,
        outlineVariant = line,
        error = red,
        onError = surface,
        errorContainer = redSoft,
        onErrorContainer = red,
    )
