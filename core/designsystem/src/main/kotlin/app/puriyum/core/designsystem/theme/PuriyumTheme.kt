package app.puriyum.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember

/** Accessors for the current Puriyum tokens. */
public object PuriyumTheme {
    /** Colour tokens. */
    public val colors: PuriyumColors
        @Composable @ReadOnlyComposable
        get() = LocalPuriyumColors.current

    /** Type scale. */
    public val typography: PuriyumTypography
        @Composable @ReadOnlyComposable
        get() = LocalPuriyumTypography.current

    /** Corner shapes. */
    public val shapes: PuriyumShapes
        @Composable @ReadOnlyComposable
        get() = LocalPuriyumShapes.current
}

/** Applies the Puriyum tokens and a matching Material 3 light theme to [content]. Light theme only (section 6). */
@Composable
public fun PuriyumTheme(content: @Composable () -> Unit) {
    val colors = remember { PuriyumColors() }
    val typography = remember { PuriyumTypography() }
    val shapes = remember { PuriyumShapes() }
    CompositionLocalProvider(
        LocalPuriyumColors provides colors,
        LocalPuriyumTypography provides typography,
        LocalPuriyumShapes provides shapes,
    ) {
        MaterialTheme(
            colorScheme = colors.toMaterialColorScheme(),
            typography = typography.toMaterialTypography(),
            shapes = toMaterialShapes(),
            content = content,
        )
    }
}
