package app.puriyum.core.dsp

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Why a WAV file was rejected by [Wav.read]. */
public sealed interface WavError {
    /** The data is shorter than a RIFF header or the first four bytes are not `RIFF`. */
    public data object NotRiff : WavError

    /** The RIFF form type is not `WAVE`. */
    public data object NotWave : WavError

    /** No `fmt ` chunk was found before the end of the file. */
    public data object MissingFormat : WavError

    /** No `data` chunk was found. */
    public data object MissingData : WavError

    /** A chunk claims more bytes than the file holds. */
    public data object Truncated : WavError

    /**
     * The format is not PCM16 mono at the expected sample rate.
     *
     * @property reason Short English description for logs, never shown to the user.
     */
    public data class UnsupportedFormat(
        val reason: String,
    ) : WavError
}

/** Result of [Wav.read]. */
public sealed interface WavReadResult {
    /**
     * A valid file.
     *
     * @property samples PCM16 samples, mono.
     * @property sampleRate Sample rate in hertz, always the expected one.
     */
    public class Success(
        public val samples: ShortArray,
        public val sampleRate: Int,
    ) : WavReadResult

    /** The file was rejected for [error]. */
    public data class Failure(
        val error: WavError,
    ) : WavReadResult
}

/**
 * Reader and writer for PCM16 mono 16 kHz RIFF/WAVE, the storage format of takes (source of truth 11.5).
 *
 * Reading is strict: other channel counts, bit depths, encodings and sample rates are rejected with a
 * [WavError] rather than converted. Unknown chunks such as `LIST` are skipped.
 */
public object Wav {
    private const val HEADER_BYTES = 44
    private const val RIFF_HEADER_BYTES = 12
    private const val ID_BYTES = 4
    private const val CHUNK_HEADER_BYTES = 8
    private const val WAVE_OFFSET = 8
    private const val FORMAT_CHUNK_BYTES = 16
    private const val FORMAT_CODE_OFFSET = 0
    private const val CHANNELS_OFFSET = 2
    private const val RATE_OFFSET = 4
    private const val BITS_OFFSET = 14
    private const val PCM_FORMAT = 1
    private const val CHANNELS = 1
    private const val BITS = 16
    private const val BYTES_PER_SAMPLE = 2
    private const val RIFF_SIZE_OVERHEAD = 36
    private const val UINT_MASK = 0xFFFFFFFFL
    private const val USHORT_MASK = 0xFFFF

    /** Sample rate of every take in hertz. */
    public const val SAMPLE_RATE: Int = DEFAULT_SAMPLE_RATE

    /** Serialises [samples] as a 44-byte-header WAV file. */
    public fun write(samples: ShortArray, sampleRate: Int = SAMPLE_RATE): ByteArray {
        val dataBytes = samples.size * BYTES_PER_SAMPLE
        val buffer = ByteBuffer.allocate(HEADER_BYTES + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII)).putInt(RIFF_SIZE_OVERHEAD + dataBytes)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII)).putInt(FORMAT_CHUNK_BYTES)
        buffer.putShort(PCM_FORMAT.toShort()).putShort(CHANNELS.toShort()).putInt(sampleRate)
        buffer.putInt(sampleRate * CHANNELS * BYTES_PER_SAMPLE)
        buffer.putShort((CHANNELS * BYTES_PER_SAMPLE).toShort()).putShort(BITS.toShort())
        buffer.put("data".toByteArray(Charsets.US_ASCII)).putInt(dataBytes)
        for (s in samples) buffer.putShort(s)
        return buffer.array()
    }

    /** Serialises float audio in [-1, 1] as PCM16 WAV. Values outside the range are clipped. */
    public fun write(samples: FloatArray, sampleRate: Int = SAMPLE_RATE): ByteArray =
        write(floatToPcm16(samples), sampleRate)

    /** Parses [bytes], accepting only PCM16 mono at [expectedSampleRate]. */
    public fun read(bytes: ByteArray, expectedSampleRate: Int = SAMPLE_RATE): WavReadResult {
        val problem = checkRiff(bytes)
        if (problem != null) return WavReadResult.Failure(problem)
        return when (val layout = locateChunks(bytes)) {
            is Layout.Invalid -> WavReadResult.Failure(layout.error)
            is Layout.Valid -> decode(bytes, layout, expectedSampleRate)
        }
    }

    /** Converts PCM16 to float with `value / 32768`, the scaling used by all reference data. */
    public fun toFloat(samples: ShortArray): FloatArray = FloatArray(samples.size) { samples[it] / PCM16_SCALE }

    /** Converts float audio to PCM16 with rounding and clipping to the PCM16 range. */
    public fun floatToPcm16(samples: FloatArray): ShortArray =
        ShortArray(samples.size) {
            Math.round(samples[it] * PCM16_SCALE).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }

    private sealed interface Layout {
        class Valid(
            val formatBody: Int,
            val formatSize: Int,
            val dataBody: Int,
            val dataSize: Int,
        ) : Layout

        class Invalid(
            val error: WavError,
        ) : Layout
    }

    private fun checkRiff(bytes: ByteArray): WavError? {
        val isRiff = bytes.size >= RIFF_HEADER_BYTES && ascii(bytes, 0) == "RIFF"
        if (!isRiff) return WavError.NotRiff
        return if (ascii(bytes, WAVE_OFFSET) == "WAVE") null else WavError.NotWave
    }

    private fun ascii(bytes: ByteArray, offset: Int): String = String(bytes, offset, ID_BYTES, Charsets.US_ASCII)

    /** Walks the chunk list and finds the `fmt ` chunk and the `data` chunk that follows it. */
    private fun locateChunks(bytes: ByteArray): Layout {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var position = RIFF_HEADER_BYTES
        var formatBody = -1
        var formatSize = 0
        while (position + CHUNK_HEADER_BYTES <= bytes.size) {
            val id = ascii(bytes, position)
            val size = buffer.getInt(position + ID_BYTES).toLong() and UINT_MASK
            val body = position + CHUNK_HEADER_BYTES
            if (body + size > bytes.size) return Layout.Invalid(WavError.Truncated)
            if (id == "fmt ") {
                formatBody = body
                formatSize = size.toInt()
            }
            if (id == "data") {
                return if (formatBody < 0) {
                    Layout.Invalid(WavError.MissingFormat)
                } else {
                    Layout.Valid(formatBody, formatSize, body, size.toInt())
                }
            }
            position = body + size.toInt() + (size.toInt() and 1)
        }
        return Layout.Invalid(if (formatBody < 0) WavError.MissingFormat else WavError.MissingData)
    }

    private fun decode(bytes: ByteArray, layout: Layout.Valid, expectedRate: Int): WavReadResult {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val formatError = checkFormat(buffer, layout, expectedRate)
        if (formatError != null) return WavReadResult.Failure(formatError)
        if (layout.dataSize % BYTES_PER_SAMPLE != 0) return WavReadResult.Failure(WavError.Truncated)
        val samples =
            ShortArray(layout.dataSize / BYTES_PER_SAMPLE) {
                buffer.getShort(layout.dataBody + it * BYTES_PER_SAMPLE)
            }
        return WavReadResult.Success(samples, expectedRate)
    }

    private fun checkFormat(buffer: ByteBuffer, layout: Layout.Valid, expectedRate: Int): WavError? {
        if (layout.formatSize < FORMAT_CHUNK_BYTES) return WavError.UnsupportedFormat("fmt chunk too small")
        val base = layout.formatBody
        val format = buffer.getShort(base + FORMAT_CODE_OFFSET).toInt() and USHORT_MASK
        val channels = buffer.getShort(base + CHANNELS_OFFSET).toInt() and USHORT_MASK
        val rate = buffer.getInt(base + RATE_OFFSET)
        val bits = buffer.getShort(base + BITS_OFFSET).toInt() and USHORT_MASK
        return when {
            format != PCM_FORMAT -> WavError.UnsupportedFormat("encoding $format is not PCM")
            channels != CHANNELS -> WavError.UnsupportedFormat("$channels channels, expected mono")
            bits != BITS -> WavError.UnsupportedFormat("$bits bits, expected 16")
            rate != expectedRate -> WavError.UnsupportedFormat("sample rate $rate, expected $expectedRate")
            else -> null
        }
    }
}
