package app.puriyum.core.audio

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** [AudioPlayer] over any [PcmTrackFactory]. Polls the play position and releases the track in `finally`. */
public class PcmAudioPlayer(
    private val factory: PcmTrackFactory,
    private val dispatcher: CoroutineDispatcher,
    private val pollMs: Long = DEFAULT_POLL_MS,
    private val config: AudioConfig = AudioConfig(),
) : AudioPlayer {
    init {
        require(pollMs > 0L) { "pollMs must be positive" }
    }

    private val playingState = MutableStateFlow(false)
    private val current = AtomicReference<PcmTrack?>(null)
    private val generation = AtomicInteger(0)

    override val isPlaying: StateFlow<Boolean> = playingState.asStateFlow()

    override fun stop() {
        generation.incrementAndGet()
        current.getAndSet(null)?.release()
        playingState.value = false
    }

    override suspend fun play(pcm: ShortArray) {
        if (pcm.isEmpty()) return
        val mine = generation.incrementAndGet()
        current.getAndSet(null)?.release()
        playingState.value = false
        withContext(dispatcher) {
            if (generation.get() != mine) return@withContext
            val track = factory.start(pcm)
            if (!install(track, mine)) return@withContext
            try {
                pollUntilDone(track, pcm.size, mine)
            } finally {
                if (current.compareAndSet(track, null)) track.release()
                if (current.get() == null) playingState.value = false
            }
        }
    }

    private fun install(track: PcmTrack, mine: Int): Boolean {
        if (generation.get() != mine || !current.compareAndSet(null, track)) {
            track.release()
            return false
        }
        if (generation.get() != mine) {
            if (current.compareAndSet(track, null)) track.release()
            return false
        }
        playingState.value = true
        return true
    }

    private suspend fun pollUntilDone(track: PcmTrack, totalFrames: Int, mine: Int) {
        val timeoutMs = config.msFor(totalFrames).toLong() + TIMEOUT_MARGIN_MS
        var waitedMs = 0L
        while (isActiveTrack(track, mine) && track.playedFrames() < totalFrames && waitedMs < timeoutMs) {
            delay(pollMs)
            waitedMs += pollMs
        }
    }

    private fun isActiveTrack(track: PcmTrack, mine: Int): Boolean =
        generation.get() == mine && current.get() === track && playingState.value

    private companion object {
        const val DEFAULT_POLL_MS = 20L
        const val TIMEOUT_MARGIN_MS = 2_000L
    }
}
