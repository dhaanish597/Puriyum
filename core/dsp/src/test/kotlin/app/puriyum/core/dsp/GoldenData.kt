package app.puriyum.core.dsp

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** Reads the committed golden fixtures under `golden/` on the test classpath. */
internal object GoldenData {
    fun bytes(name: String): ByteArray {
        val stream =
            checkNotNull(GoldenData::class.java.classLoader.getResourceAsStream("golden/$name")) {
                "Missing golden resource $name"
            }
        return stream.use { it.readBytes() }
    }

    fun json(name: String): JsonObject = Json.parseToJsonElement(String(bytes(name), Charsets.UTF_8)).jsonObject

    /** Samples of a golden WAV as floats (`int16 / 32768`). */
    fun wavSamples(name: String): FloatArray {
        val result = Wav.read(bytes(name))
        check(result is WavReadResult.Success) { "Golden WAV $name rejected: $result" }
        return Wav.toFloat(result.samples)
    }

    fun floats(name: String): FloatArray {
        val buffer = ByteBuffer.wrap(bytes(name)).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray(buffer.remaining() / Float.SIZE_BYTES) { buffer.getFloat() }
    }

    fun doubles(element: JsonElement): DoubleArray = element.jsonArray.map { it.jsonPrimitive.double }.toDoubleArray()

    fun matrix(element: JsonElement): List<DoubleArray> = element.jsonArray.map { doubles(it) }

    fun int(element: JsonElement): Int = element.jsonPrimitive.int

    fun maxAbsDiff(expected: DoubleArray, actual: DoubleArray): Double {
        check(expected.size == actual.size) { "Length ${actual.size}, expected ${expected.size}" }
        return expected.indices.maxOfOrNull { abs(expected[it] - actual[it]) } ?: 0.0
    }
}
