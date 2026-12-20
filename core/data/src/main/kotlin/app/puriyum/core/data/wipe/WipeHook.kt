package app.puriyum.core.data.wipe

/**
 * Platform actions invoked during a full data wipe (INV-06, source of truth 18.4).
 *
 * `:core:data` does not depend on `:core:audio` or `:core:speech`, so the app module provides the implementation
 * that stops audio capture and speech output and cancels WorkManager jobs.
 */
public interface WipeHook {
    /** Stops any active microphone capture and speech playback before files are removed. */
    public suspend fun stopAudioAndSpeech() {}

    /** Cancels all scheduled background jobs so none write while or after data is wiped. */
    public suspend fun cancelBackgroundWork() {}
}

/** Closes the active database connection before its files are removed during a wipe. */
public fun interface DatabaseCloser {
    /** Closes the database. Safe to call when already closed. */
    public fun close()
}
