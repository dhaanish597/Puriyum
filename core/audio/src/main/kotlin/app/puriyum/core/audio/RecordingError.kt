package app.puriyum.core.audio

/** Expected capture failures (source of truth 26.6). Exceptions are kept for programmer errors. */
public sealed interface RecordingError {
    /** The microphone permission is missing. */
    public data object PermissionDenied : RecordingError

    /** The microphone could not be opened, or another capture is already running. */
    public data object DeviceUnavailable : RecordingError

    /** Less than the minimum capture length was recorded. */
    public data object TooShort : RecordingError

    /** The recorder stopped delivering audio, for example because another app took the microphone. */
    public data object Interrupted : RecordingError
}

/** Why a capture ended. */
public enum class StopReason {
    /** The user tapped "I'm done" or the lifecycle stopped the capture. */
    USER,

    /** Silence after speech lasted long enough. */
    SILENCE,

    /** The hard maximum length was reached. */
    MAX_DURATION,
}

/** Outcome of one push-to-talk session. */
public sealed interface CaptureResult {
    /**
     * A usable capture.
     *
     * @property pcm Mono PCM16 samples at 16 kHz. Callers must not mutate it.
     * @property durationMs Length of [pcm] in milliseconds.
     * @property reason Why the capture ended.
     */
    public class Captured(
        public val pcm: ShortArray,
        public val durationMs: Int,
        public val reason: StopReason,
    ) : CaptureResult

    /** No usable capture. */
    public data class Failed(
        val error: RecordingError,
    ) : CaptureResult
}
