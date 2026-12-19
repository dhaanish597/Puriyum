package app.puriyum.core.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Power spectrum of a real signal whose length [size] is not a power of two, using Bluestein's chirp-z algorithm
 * on top of the radix-2 [Fft]. Whisper needs this for its 400-sample frames.
 *
 * The transform `X[k] = sum x[n] w^(nk)` is rewritten as a convolution with a chirp, which is evaluated with
 * three radix-2 FFTs of length [paddedSize]. The chirp and its transform are computed once. The class owns scratch
 * buffers and is not safe to share between threads.
 *
 * @property size Number of input samples, at least 2.
 */
internal class BluesteinFft(
    val size: Int,
) {
    /** Radix-2 length used for the convolution: the smallest power of two that is at least `2 * size - 1`. */
    val paddedSize: Int = Integer.highestOneBit(2 * size - 1).let { if (it < 2 * size - 1) it shl 1 else it }

    private val fft = Fft(paddedSize)
    private val chirpReal = DoubleArray(size)
    private val chirpImag = DoubleArray(size)
    private val kernelReal = DoubleArray(paddedSize)
    private val kernelImag = DoubleArray(paddedSize)
    private val workReal = DoubleArray(paddedSize)
    private val workImag = DoubleArray(paddedSize)

    init {
        require(size >= 2) { "Size must be at least 2" }
        for (n in 0 until size) {
            // n * n modulo 2 * size keeps the angle small, which keeps the chirp accurate for any size.
            val angle = PI * ((n.toLong() * n) % (2L * size)) / size
            chirpReal[n] = cos(angle)
            chirpImag[n] = -sin(angle)
        }
        kernelReal[0] = chirpReal[0]
        kernelImag[0] = -chirpImag[0]
        for (n in 1 until size) {
            kernelReal[n] = chirpReal[n]
            kernelImag[n] = -chirpImag[n]
            kernelReal[paddedSize - n] = chirpReal[n]
            kernelImag[paddedSize - n] = -chirpImag[n]
        }
        fft.transform(kernelReal, kernelImag)
    }

    /**
     * Computes `|X[k]|^2` for `k = 0..size/2`.
     *
     * @param frame Real input of exactly [size] samples.
     * @param output Receives at least `size / 2 + 1` power values.
     */
    fun powerSpectrum(frame: DoubleArray, output: DoubleArray) {
        require(frame.size == size) { "Frame must have $size samples" }
        workReal.fill(0.0)
        workImag.fill(0.0)
        for (n in 0 until size) {
            workReal[n] = frame[n] * chirpReal[n]
            workImag[n] = frame[n] * chirpImag[n]
        }
        fft.transform(workReal, workImag)
        for (i in 0 until paddedSize) {
            val re = workReal[i] * kernelReal[i] - workImag[i] * kernelImag[i]
            val im = workReal[i] * kernelImag[i] + workImag[i] * kernelReal[i]
            workReal[i] = re
            workImag[i] = im
        }
        fft.inverse(workReal, workImag)
        for (k in 0..size / 2) {
            val re = workReal[k] * chirpReal[k] - workImag[k] * chirpImag[k]
            val im = workReal[k] * chirpImag[k] + workImag[k] * chirpReal[k]
            output[k] = re * re + im * im
        }
    }
}
