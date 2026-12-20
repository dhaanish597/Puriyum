package app.puriyum.core.audio

/** A started source of mono PCM16 audio at 16 kHz. Implementations wrap `AudioRecord` or script audio in tests. */
public interface PcmSource {
    /** Blocks until up to [count] samples are in [buffer]. Returns the number read, or a negative value on error. */
    public fun read(buffer: ShortArray, count: Int): Int

    /**
     * Signals a blocked [read] to stop promptly without releasing underlying resources.
     * Safe to call from another thread and safe to call more than once.
     */
    public fun requestStop() {}

    /** Stops and releases every resource. Safe to call more than once. */
    public fun release()
}

/** Opens a [PcmSource]. */
public fun interface PcmSourceFactory {
    /**
     * Opens and starts a source.
     *
     * @throws SecurityException when the microphone permission is missing.
     * @throws PcmSourceUnavailableException when the device cannot record.
     */
    public fun open(): PcmSource
}

/** The recorder could not be opened or started. */
public class PcmSourceUnavailableException(
    message: String,
) : Exception(message)
