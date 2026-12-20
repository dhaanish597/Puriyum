package app.puriyum.eval

import app.puriyum.core.dsp.DspConfig
import app.puriyum.core.dsp.Resampler
import app.puriyum.core.dsp.Wav
import app.puriyum.core.dsp.WavReadResult
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path

/** Outcome of loading a WAV file and converting it to mono float audio at 16 kHz. */
sealed interface AudioLoadResult {
    class Success(
        val samples: FloatArray,
        val originalSampleRate: Int,
    ) : AudioLoadResult

    data class Failure(
        val reason: String,
    ) : AudioLoadResult
}

/** Loads PCM16 mono WAV files through `:core:dsp` and resamples to the configured rate when needed. */
class WavAudioLoader(
    private val dspConfig: DspConfig = DspConfig(),
    private val resampler: Resampler = Resampler(),
) {
    fun load(path: Path): AudioLoadResult {
        val bytes = Files.readAllBytes(path)
        val rate =
            readFormatSampleRate(bytes)
                ?: return AudioLoadResult.Failure("Unable to read sample rate from WAV header: $path")
        return when (val result = Wav.read(bytes, expectedSampleRate = rate)) {
            is WavReadResult.Failure -> {
                AudioLoadResult.Failure("Invalid WAV $path: ${result.error}")
            }

            is WavReadResult.Success -> {
                val floatSamples = Wav.toFloat(result.samples)
                val target = dspConfig.sampleRate
                val resampled =
                    if (rate == target) {
                        floatSamples
                    } else {
                        resampler.resample(floatSamples, fromRate = rate, toRate = target)
                    }
                AudioLoadResult.Success(resampled, originalSampleRate = rate)
            }
        }
    }

    private fun readFormatSampleRate(bytes: ByteArray): Int? {
        if (bytes.size < MIN_RIFF_BYTES) return null
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var position = RIFF_HEADER_BYTES
        var sampleRate: Int? = null
        while (sampleRate == null && position + CHUNK_HEADER_BYTES <= bytes.size) {
            val id = String(bytes, position, ID_BYTES, Charsets.US_ASCII)
            val size = buffer.getInt(position + ID_BYTES).toLong() and UINT_MASK
            val body = position + CHUNK_HEADER_BYTES
            if (id == "fmt " && body + MIN_FMT_BYTES <= bytes.size) {
                sampleRate = buffer.getInt(body + RATE_OFFSET).takeIf { it > 0 }
            }
            val next = body + size + (size and 1L)
            if (next <= position || next > bytes.size) break
            position = next.toInt()
        }
        return sampleRate
    }

    private companion object {
        const val RIFF_HEADER_BYTES = 12
        const val CHUNK_HEADER_BYTES = 8
        const val ID_BYTES = 4
        const val MIN_RIFF_BYTES = RIFF_HEADER_BYTES + CHUNK_HEADER_BYTES
        const val MIN_FMT_BYTES = 8
        const val RATE_OFFSET = 4
        const val UINT_MASK = 0xFFFFFFFFL
    }
}
