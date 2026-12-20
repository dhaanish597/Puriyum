package app.puriyum.core.audio

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * [AudioCapture] over any [PcmSourceFactory]. The read loop runs on [dispatcher] (IO in production) and
 * releases the source in `finally`, also on cancellation.
 */
public class PcmAudioCapture(
    private val factory: PcmSourceFactory,
    private val dispatcher: CoroutineDispatcher,
    private val config: AudioConfig = AudioConfig(),
) : AudioCapture {
    private val levelState = MutableStateFlow(0f)
    private val recordingState = MutableStateFlow(false)
    private val running = AtomicBoolean(false)
    private val stopRequested = AtomicBoolean(false)
    private val active = AtomicReference<PcmSource?>(null)

    override val levels: StateFlow<Float> = levelState.asStateFlow()
    override val isRecording: StateFlow<Boolean> = recordingState.asStateFlow()

    override fun stop() {
        stopRequested.set(true)
        active.get()?.requestStop()
    }

    override suspend fun record(): CaptureResult {
        if (!running.compareAndSet(false, true)) return CaptureResult.Failed(RecordingError.DeviceUnavailable)
        stopRequested.set(false)
        return try {
            withContext(dispatcher) { openAndRun() }
        } finally {
            active.set(null)
            levelState.value = 0f
            recordingState.value = false
            running.set(false)
        }
    }

    private suspend fun openAndRun(): CaptureResult {
        currentCoroutineContext().ensureActive()
        if (stopRequested.get()) return CaptureResult.Failed(RecordingError.TooShort)
        val opened = runCatching { factory.open() }
        return when (val error = opened.exceptionOrNull()) {
            null -> runWithSource(opened.getOrThrow())
            is SecurityException -> CaptureResult.Failed(RecordingError.PermissionDenied)
            is PcmSourceUnavailableException -> CaptureResult.Failed(RecordingError.DeviceUnavailable)
            else -> throw error
        }
    }

    private suspend fun runWithSource(source: PcmSource): CaptureResult {
        active.set(source)
        return try {
            currentCoroutineContext().ensureActive()
            if (stopRequested.get()) {
                CaptureResult.Failed(RecordingError.TooShort)
            } else {
                recordingState.value = true
                readLoop(source)
            }
        } finally {
            active.compareAndSet(source, null)
            source.release()
        }
    }

    private suspend fun readLoop(source: PcmSource): CaptureResult {
        val meter = LevelMeter(config)
        val policy = AutoStopPolicy(config)
        val pcm = ShortArray(config.maxSamples)
        val chunk = ShortArray(config.chunkSamples)
        var total = 0
        var reason = StopReason.USER
        var done = false
        var zeroReads = 0
        while (!stopRequested.get() && !done) {
            currentCoroutineContext().ensureActive()
            val read = source.read(chunk, minOf(chunk.size, pcm.size - total))
            if (read < 0) return CaptureResult.Failed(RecordingError.Interrupted)
            if (read == 0) {
                if (++zeroReads >= MAX_CONSECUTIVE_ZERO_READS) {
                    return CaptureResult.Failed(RecordingError.Interrupted)
                }
                delay(ZERO_READ_BACKOFF_MS)
            } else {
                zeroReads = 0
                chunk.copyInto(pcm, total, 0, read)
                total += read
                meter.onChunk(chunk, read)?.let { levelState.value = it }
                val decision = policy.onChunk(chunk, read)
                if (decision is StopDecision.Stop) {
                    reason = decision.reason
                    done = true
                }
            }
        }
        return finish(pcm, total, reason)
    }

    private fun finish(pcm: ShortArray, total: Int, reason: StopReason): CaptureResult {
        if (config.msFor(total) < config.minCaptureMs) return CaptureResult.Failed(RecordingError.TooShort)
        return CaptureResult.Captured(pcm.copyOf(total), config.msFor(total), reason)
    }

    private companion object {
        const val ZERO_READ_BACKOFF_MS = 10L
        const val MAX_CONSECUTIVE_ZERO_READS = 50
    }
}
