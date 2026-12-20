package app.puriyum.core.audio

import kotlinx.coroutines.flow.StateFlow

/** Plays family-voice clips. Playback starts only when the UI layer calls [play] for an authorised speak action. */
public interface AudioPlayer {
    /** True while a clip plays. */
    public val isPlaying: StateFlow<Boolean>

    /**
     * Plays mono PCM16 16 kHz [pcm] and suspends until it ends or [stop] is called. Starting a new clip stops the
     * current one. Cancelling the caller stops playback and releases the track.
     */
    public suspend fun play(pcm: ShortArray)

    /** Stops playback now. Safe to call at any time. */
    public fun stop()
}
