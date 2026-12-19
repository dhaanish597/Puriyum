package app.puriyum.core.dsp

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Loads the Whisper mel filter bank (librosa Slaney scale, Slaney area normalisation) from the classpath resource
 * `whisper_mel_80.bin`: float32 little-endian, row-major `[80, 201]`, so exactly 64,320 bytes.
 */
internal object WhisperMelFilters {
    /** Name of the classpath resource that holds the filters. */
    const val RESOURCE_NAME: String = "whisper_mel_80.bin"

    /**
     * Reads the filters.
     *
     * @param mels Expected number of mel rows.
     * @param bins Expected number of spectrum columns.
     * @return Row-major weights, `mels * bins` long.
     * @throws IllegalStateException when the resource is missing or has the wrong size, which is a packaging bug.
     */
    fun load(mels: Int, bins: Int): FloatArray {
        val stream =
            WhisperMelFilters::class.java.classLoader.getResourceAsStream(RESOURCE_NAME)
                ?: error("Classpath resource $RESOURCE_NAME is missing")
        val bytes = stream.use { it.readBytes() }
        val expected = mels * bins * Float.SIZE_BYTES
        check(bytes.size == expected) { "$RESOURCE_NAME has ${bytes.size} bytes, expected $expected" }
        val values = FloatArray(mels * bins)
        ByteBuffer
            .wrap(bytes)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asFloatBuffer()
            .get(values)
        return values
    }
}
