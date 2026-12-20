package app.puriyum.core.designsystem.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** Corner radii from section 6.3. */
@Immutable
public class PuriyumShapes(
    public val card: Shape = RoundedCornerShape(20.dp),
    public val button: Shape = RoundedCornerShape(16.dp),
    public val pill: Shape = RoundedCornerShape(percent = 50),
    public val logoTile: Shape = RoundedCornerShape(26.dp),
    public val checkbox: Shape = RoundedCornerShape(10.dp),
    public val round: Shape = CircleShape,
)

/** Provides [PuriyumShapes] to the tree; read it through `PuriyumTheme.shapes`. */
public val LocalPuriyumShapes: androidx.compose.runtime.ProvidableCompositionLocal<PuriyumShapes> =
    staticCompositionLocalOf { PuriyumShapes() }

/** Maps the Puriyum radii onto Material 3 shapes. */
public fun toMaterialShapes(): Shapes =
    Shapes(
        extraSmall = RoundedCornerShape(10.dp),
        small = RoundedCornerShape(16.dp),
        medium = RoundedCornerShape(20.dp),
        large = RoundedCornerShape(20.dp),
        extraLarge = RoundedCornerShape(26.dp),
    )
