package app.puriyum.core.audio

import kotlinx.coroutines.flow.StateFlow

/**
 * Push-to-talk microphone capture (INV-08). Nothing records unless the UI layer calls [record] after an
 * explicit user action, and the UI layer must call [stop] on lifecycle ON_STOP. There is no background
 * listening, no service and no wake lock.
 */
public interface AudioCapture {
    /** Smoothed live level in 0..1, updated at most 30 times a second, 0 when idle. */
    public val levels: StateFlow<Float>

    /** True while a capture session runs. */
    public val isRecording: StateFlow<Boolean>

    /**
     * Runs one session. Returns when [stop] is called, after auto-stop, or at the 8 s maximum.
     * Cancelling the caller releases the microphone and rethrows the cancellation.
     */
    public suspend fun record(): CaptureResult

    /** Ends the running session promptly. Safe to call at any time, including when idle. */
    public fun stop()
}
