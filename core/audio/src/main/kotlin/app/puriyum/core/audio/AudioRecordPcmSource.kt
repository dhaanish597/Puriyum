package app.puriyum.core.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.NoiseSuppressor
import java.util.concurrent.atomic.AtomicBoolean

/** [PcmSource] over `AudioRecord` with an optional `NoiseSuppressor`. Never enables automatic gain control. */
internal class AudioRecordPcmSource(
    private val record: AudioRecord,
    private val suppressor: NoiseSuppressor?,
) : PcmSource {
    private val released = AtomicBoolean(false)

    override fun read(buffer: ShortArray, count: Int): Int = record.read(buffer, 0, count)

    override fun requestStop() {
        if (!released.get()) runCatching { record.stop() }
    }

    override fun release() {
        if (!released.compareAndSet(false, true)) return
        runCatching { record.stop() }
        runCatching { suppressor?.release() }
        runCatching { record.release() }
    }
}

/** Opens `AudioRecord` with VOICE_RECOGNITION, falling back to MIC (11.1). */
internal class AudioRecordPcmSourceFactory(
    private val context: Context,
    private val config: AudioConfig = AudioConfig(),
) : PcmSourceFactory {
    override fun open(): PcmSource {
        val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
        if (granted != PackageManager.PERMISSION_GRANTED) throw SecurityException("RECORD_AUDIO not granted")
        val record =
            create(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                ?: create(MediaRecorder.AudioSource.MIC)
                ?: throw PcmSourceUnavailableException("AudioRecord failed to initialise")
        val suppressor = attachNoiseSuppressor(record.audioSessionId)
        startOrThrow(record, suppressor)
        return AudioRecordPcmSource(record, suppressor)
    }

    private fun attachNoiseSuppressor(audioSessionId: Int): NoiseSuppressor? {
        val available = runCatching { NoiseSuppressor.isAvailable() }.getOrDefault(false)
        val suppressor = if (available) runCatching { NoiseSuppressor.create(audioSessionId) }.getOrNull() else null
        if (suppressor == null) return null
        val enabled = runCatching { suppressor.enabled = true }.isSuccess
        if (!enabled) {
            runCatching { suppressor.release() }
            return null
        }
        return suppressor
    }

    private fun startOrThrow(record: AudioRecord, suppressor: NoiseSuppressor?) {
        val startError = runCatching { record.startRecording() }.exceptionOrNull()
        if (startError != null || record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            runCatching { suppressor?.release() }
            runCatching { record.release() }
            if (startError is SecurityException || startError is Error) throw startError
            throw PcmSourceUnavailableException(startError?.message ?: "AudioRecord did not start")
        }
    }

    @SuppressLint("MissingPermission") // Checked in open().
    private fun create(source: Int): AudioRecord? {
        val min =
            AudioRecord.getMinBufferSize(
                config.sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
        if (min <= 0) return null
        val bytes = maxOf(min * 2, config.minBufferBytes)
        val record =
            runCatching {
                AudioRecord(
                    source,
                    config.sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bytes,
                )
            }.getOrElse { error ->
                if (error is SecurityException || error is Error) throw error
                null
            }
        if (record != null && record.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { record.release() }
            return null
        }
        return record
    }
}
