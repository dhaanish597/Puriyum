package app.puriyum.core.recognition

import kotlin.math.exp
import kotlin.math.ln

/** Softmax of `values / temperature`, accumulated in double precision and returned as floats. */
internal fun softmax(values: FloatArray, temperature: Float = 1f): FloatArray {
    require(temperature > 0f) { "temperature must be positive" }
    var max = Float.NEGATIVE_INFINITY
    for (v in values) if (v > max) max = v
    val out = DoubleArray(values.size)
    var sum = 0.0
    for (i in values.indices) {
        out[i] = exp((values[i] - max).toDouble() / temperature)
        sum += out[i]
    }
    return FloatArray(values.size) { (out[it] / sum).toFloat() }
}

/** Natural log of the softmax of [values], stable for large logits. */
internal fun logSoftmax(values: FloatArray): FloatArray {
    var max = Float.NEGATIVE_INFINITY
    for (v in values) if (v > max) max = v
    var sum = 0.0
    for (v in values) sum += exp((v - max).toDouble())
    val logSum = max + ln(sum)
    return FloatArray(values.size) { (values[it] - logSum).toFloat() }
}
