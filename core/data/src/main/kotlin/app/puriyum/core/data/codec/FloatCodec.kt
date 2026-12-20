package app.puriyum.core.data.codec

import app.puriyum.core.dsp.float32BytesToFloats
import app.puriyum.core.dsp.halfBytesToFloats
import app.puriyum.core.dsp.toFloat32Bytes
import app.puriyum.core.dsp.toHalfBytes
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Codecs for the BLOB and JSON columns of the database (source of truth 18.1).
 *
 * Frame sequences (MFCC, embeddings) are stored as little-endian float16, pooled vectors and head weights as
 * little-endian float32. The byte conversion itself lives in `:core:dsp`.
 */
public object FloatCodec {
    private val json = Json { ignoreUnknownKeys = true }
    private val stringList = ListSerializer(String.serializer())

    /** Packs [values] as little-endian float16. Precision is about three decimal digits. */
    public fun encodeHalf(values: FloatArray): ByteArray = values.toHalfBytes()

    /** Unpacks little-endian float16 [bytes]. */
    public fun decodeHalf(bytes: ByteArray): FloatArray = bytes.halfBytesToFloats()

    /** Packs [values] as little-endian float32. */
    public fun encodeFloat32(values: FloatArray): ByteArray = values.toFloat32Bytes()

    /** Unpacks little-endian float32 [bytes]. */
    public fun decodeFloat32(bytes: ByteArray): FloatArray = bytes.float32BytesToFloats()

    /** Encodes the ordered phrase ids of a voice model as a JSON list. */
    public fun encodePhraseOrder(ids: List<String>): String = json.encodeToString(stringList, ids)

    /** Decodes a JSON list written by [encodePhraseOrder]. */
    public fun decodePhraseOrder(text: String): List<String> = json.decodeFromString(stringList, text)
}
