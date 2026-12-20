package app.puriyum.core.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.TouchTarget

/** State of a [MicButton]. */
public enum class MicState {
    /** Waiting for a tap; shows the resting shadow. */
    IDLE,

    /** Capturing; the rings follow the input level. */
    LISTENING,

    /** Not usable now, for example without the microphone permission. */
    DISABLED,
}

/** Outer and inner ring scales (relative to the button radius) for an input [level] between 0 and 1. */
@Immutable
public data class MicRingScales(
    val outer: Float,
    val inner: Float,
)

private const val RING_BASE = 1.12f
private const val RING_INNER_GAIN = 0.22f
private const val RING_GAP = 0.18f

/**
 * Ring scales for [level]. Both rings sit just outside the button when silent and grow with the level, so the
 * rings are driven by the microphone and not by an endless animation (section 24).
 */
public fun micRingScales(level: Float): MicRingScales {
    val clamped = clampFraction(level)
    val inner = RING_BASE + RING_INNER_GAIN * clamped
    return MicRingScales(outer = inner + RING_GAP, inner = inner)
}

/**
 * Push-to-talk microphone button. [size] is raised to at least 120 dp (section 6.5); the Speak screen uses 168 dp.
 * Pulsing rings are drawn only while [MicState.LISTENING] and follow [level] (0..1) through a spring.
 * [contentDescription] is already translated ("Start listening" or "I'm done").
 */
@Composable
public fun MicButton(
    size: Dp,
    state: MicState,
    level: Float,
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val colors = PuriyumTheme.colors
    val animatedLevel by animateFloatAsState(
        targetValue = if (state == MicState.LISTENING) clampFraction(level) else 0f,
        animationSpec = spring(),
        label = "micLevel",
    )
    val scales = micRingScales(animatedLevel)
    val buttonSize = size.coerceAtLeast(TouchTarget.mic)
    val fill = if (state == MicState.DISABLED) colors.chip else colors.yellow
    Box(
        modifier =
            modifier
                .size(buttonSize)
                .ringsBehind(state == MicState.LISTENING, scales, colors.yellowSoft, colors.yellowSofter)
                .then(if (state == MicState.IDLE) Modifier.shadow(RESTING_SHADOW, CircleShape) else Modifier)
                .clip(CircleShape)
                .background(fill)
                .semantics { micSemantics(contentDescription, state == MicState.DISABLED) }
                .clickable(enabled = state != MicState.DISABLED, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Mic,
            contentDescription = null,
            modifier = Modifier.size(buttonSize * MIC_ICON_FRACTION),
            tint = if (state == MicState.DISABLED) colors.inkMuted else colors.ink,
        )
    }
}

private fun SemanticsPropertyReceiver.micSemantics(description: String, isDisabled: Boolean) {
    contentDescription = description
    if (isDisabled) disabled()
}

private val RESTING_SHADOW = 12.dp
private const val MIC_ICON_FRACTION = 0.38f

private fun Modifier.ringsBehind(show: Boolean, scales: MicRingScales, outer: Color, inner: Color): Modifier =
    if (!show) {
        this
    } else {
        drawBehind {
            val radius = this.size.minDimension / 2f
            drawCircle(outer, radius * scales.outer)
            drawCircle(inner, radius * scales.inner)
        }
    }

@Preview(showBackground = true)
@Composable
internal fun MicButtonPreview() {
    PuriyumTheme {
        Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
            MicButton(TouchTarget.micHome, MicState.LISTENING, level = 0.6f, {}, "I'm done")
        }
    }
}

@Preview(showBackground = true)
@Composable
internal fun MicButtonIdlePreview() {
    PuriyumTheme {
        Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
            MicButton(TouchTarget.micHome, MicState.IDLE, 0f, {}, "பேசத் தொடங்கு")
        }
    }
}
