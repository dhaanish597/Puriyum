package app.puriyum.core.audio

/** A started playback of one clip. Implementations wrap `AudioTrack` or script progress in tests. */
public interface PcmTrack {
    /** Frames played so far. */
    public fun playedFrames(): Int

    /** Stops and releases the track. Safe to call more than once. */
    public fun release()
}

/** Creates and starts a [PcmTrack] for a clip. */
public fun interface PcmTrackFactory {
    /** Starts playing [pcm] and returns the running track. */
    public fun start(pcm: ShortArray): PcmTrack
}
