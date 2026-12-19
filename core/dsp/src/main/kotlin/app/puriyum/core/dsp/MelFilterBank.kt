package app.puriyum.core.dsp

import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * Triangular mel filter bank exactly as built by `python_speech_features.get_filterbanks`.
 *
 * It uses the HTK mel scale `2595 log10(1 + f / 700)`, places `filters + 2` points evenly in mel between the low
 * and high edge, and snaps each point to an FFT bin with `floor((fftSize + 1) * hz / sampleRate)`. Filters are
 * not area normalised. Rows are filters, columns are the `fftSize / 2 + 1` bins.
 */
internal class MelFilterBank(
    config: DspConfig,
) {
    /** Number of filters. */
    val filters: Int = config.melFilters

    /** Number of spectrum bins each filter spans. */
    val bins: Int = config.spectrumBins

    /** Row-major weights, `filters * bins` long. */
    val weights: DoubleArray = build(config)

    /** Applies the bank to one power spectrum, writing [filters] energies to [output]. */
    fun apply(power: DoubleArray, output: DoubleArray) {
        for (j in 0 until filters) {
            var sum = 0.0
            val row = j * bins
            for (i in 0 until bins) sum += power[i] * weights[row + i]
            output[j] = sum
        }
    }

    private fun build(config: DspConfig): DoubleArray {
        val low = hzToMel(config.melLowHz)
        val high = hzToMel(config.melHighHz)
        val points = filters + 2
        val edges =
            IntArray(points) {
                val mel = low + (high - low) * it / (points - 1)
                floor((config.fftSize + 1) * melToHz(mel) / config.sampleRate).toInt()
            }
        val matrix = DoubleArray(filters * bins)
        for (j in 0 until filters) {
            for (i in edges[j] until edges[j + 1]) {
                matrix[j * bins + i] = (i - edges[j]).toDouble() / (edges[j + 1] - edges[j])
            }
            for (i in edges[j + 1] until edges[j + 2]) {
                matrix[j * bins + i] = (edges[j + 2] - i).toDouble() / (edges[j + 2] - edges[j + 1])
            }
        }
        return matrix
    }

    private companion object {
        const val MEL_SCALE = 2_595.0
        const val MEL_CORNER_HZ = 700.0

        fun hzToMel(hz: Double): Double = MEL_SCALE * log10(1.0 + hz / MEL_CORNER_HZ)

        fun melToHz(mel: Double): Double = MEL_CORNER_HZ * (10.0.pow(mel / MEL_SCALE) - 1.0)
    }
}
