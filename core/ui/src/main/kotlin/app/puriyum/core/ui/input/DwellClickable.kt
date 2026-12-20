package app.puriyum.core.ui.input

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import app.puriyum.core.designsystem.theme.PuriyumTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Dwell fill progress (0..1) exposed to the semantics tree so tests can see what the drawing layer draws. */
internal val DwellFillKey: SemanticsPropertyKey<Float> = SemanticsPropertyKey("DwellFill")
private var SemanticsPropertyReceiver.dwellFill: Float by DwellFillKey

private const val DWELL_FILL_ALPHA = 0.2f

/**
 * Click that can also fire by holding a finger down (section 6.5, dwell-to-select).
 *
 * With [enabled] false this is an ordinary accessible click. With [enabled] true, holding the finger on the element
 * for [dwellMs] calls [onClick] once, a fill grows from the left while holding, and a haptic tick marks the
 * activation. A quick tap that lifts before the dwell time still clicks once. TalkBack and Switch Access keep the
 * standard click action.
 */
public fun Modifier.dwellClickable(enabled: Boolean, dwellMs: Long, onClick: () -> Unit): Modifier =
    composed {
        if (!enabled) {
            Modifier.clickable(role = Role.Button, onClick = onClick)
        } else {
            val currentOnClick = rememberUpdatedState(onClick)
            val fraction = remember { mutableFloatStateOf(0f) }
            val haptic = LocalHapticFeedback.current
            val dwellFillColor = PuriyumTheme.colors.yellow.copy(alpha = DWELL_FILL_ALPHA)
            Modifier
                .drawWithContent {
                    drawContent()
                    drawRect(dwellFillColor, size = Size(size.width * fraction.floatValue, size.height))
                }.semantics {
                    role = Role.Button
                    dwellFill = fraction.floatValue
                    onClick {
                        currentOnClick.value()
                        true
                    }
                }.pointerInput(dwellMs) {
                    coroutineScope {
                        awaitEachGesture {
                            awaitFirstDown()
                            var fired = false
                            val dwell =
                                launch {
                                    fired = runDwell(dwellMs, fraction, haptic) { currentOnClick.value() }
                                }
                            val up = waitForUpOrCancellation()
                            dwell.cancel()
                            fraction.floatValue = 0f
                            if (up != null && !fired) currentOnClick.value()
                        }
                    }
                }
        }
    }

/** Drives [DwellMachine] with frame times until it fires. Returns true when [onClick] was called. */
private suspend fun runDwell(
    dwellMs: Long,
    fraction: MutableFloatState,
    haptic: HapticFeedback,
    onClick: () -> Unit,
): Boolean {
    var machine = DwellMachine(dwellMs).press(withFrameMillis { it })
    while (machine.phase == DwellPhase.DWELLING) {
        machine = machine.tick(withFrameMillis { it })
        fraction.floatValue = machine.fraction
    }
    if (machine.fireNow) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onClick()
    }
    return machine.fireNow
}
