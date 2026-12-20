package app.puriyum.core.designsystem.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Spacing scale from section 6.3: 4, 8, 12, 16, 20, 24, 28, 32 dp. */
public object Spacing {
    public val s4: Dp = 4.dp
    public val s8: Dp = 8.dp
    public val s12: Dp = 12.dp
    public val s16: Dp = 16.dp
    public val s20: Dp = 20.dp
    public val s24: Dp = 24.dp
    public val s28: Dp = 28.dp
    public val s32: Dp = 32.dp

    /** Horizontal padding of every screen. */
    public val screenHorizontal: Dp = 24.dp

    /** Top padding of every screen. */
    public val screenTop: Dp = 28.dp
}

/** Touch target and component sizes from section 6.5. */
public object TouchTarget {
    /** Minimum size of any interactive element. */
    public val minimum: Dp = 48.dp

    /** Minimum height of primary actions. */
    public val primary: Dp = 56.dp

    /** Height of the large confirm buttons on the medicine check. */
    public val large: Dp = 64.dp

    /** Minimum height of phrase board tiles. */
    public val boardTile: Dp = 96.dp

    /** Minimum size of the microphone button. */
    public val mic: Dp = 120.dp

    /** Size of the microphone button on the Speak screen. */
    public val micHome: Dp = 168.dp

    /** Height of the bottom navigation bar. */
    public val bottomNav: Dp = 64.dp
}
