package app.puriyum.core.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

private class AudioTrackPcm(
    private val track: AudioTrack,
) : PcmTrack {
    private val released = AtomicBoolean(false)

    override fun playedFrames(): Int = track.playbackHeadPosition

    override fun release() {
        if (!released.compareAndSet(false, true)) return
        runCatching { track.stop() }
        runCatching { track.release() }
    }
}

private class AudioTrackFactory(
    private val config: AudioConfig,
) : PcmTrackFactory {
    override fun start(pcm: ShortArray): PcmTrack {
        val attributes =
            AudioAttributes
                .Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        val format =
            AudioFormat
                .Builder()
                .setSampleRate(config.sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .build()
        val track =
            AudioTrack
                .Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * Short.SIZE_BYTES)
                .build()
        var started = false
        try {
            check(track.state == AudioTrack.STATE_INITIALIZED) {
                "AudioTrack failed to initialise (state=${track.state})"
            }
            val written = track.write(pcm, 0, pcm.size)
            check(written == pcm.size) {
                "AudioTrack wrote $written of ${pcm.size} samples"
            }
            track.play()
            started = true
        } finally {
            if (!started) runCatching { track.release() }
        }
        return AudioTrackPcm(track)
    }
}

/** Production [AudioPlayer]: static `AudioTrack` with accessibility-assistance usage and speech content type. */
@Singleton
public class AndroidAudioPlayer private constructor(
    private val delegate: PcmAudioPlayer,
) : AudioPlayer by delegate {
    @Inject
    public constructor() : this(PcmAudioPlayer(AudioTrackFactory(AudioConfig()), Dispatchers.IO))
}
