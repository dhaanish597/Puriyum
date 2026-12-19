package app.puriyum.core.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * In-place radix-2 complex FFT for one fixed power-of-two [size].
 *
 * Twiddle factors and the bit-reversal table are computed once in the constructor, so an instance is cheap to
 * reuse for every frame. Arithmetic is done in double precision because the Whisper log-mel needs the small
 * spectrum bins to be accurate relative to the large ones. An instance owns scratch buffers and is therefore not
 * safe to use from several threads at the same time.
 *
 * @property size Number of complex points. Must be a power of two and at least 2.
 */
public class Fft(
    public val size: Int,
) {
    private val cosTable: DoubleArray
    private val sinTable: DoubleArray
    private val bitReversed: IntArray
    private val scratchReal: DoubleArray
    private val scratchImag: DoubleArray

    init {
        require(size >= 2 && size and (size - 1) == 0) { "FFT size must be a power of two, got $size" }
        val half = size / 2
        cosTable = DoubleArray(half) { cos(TWO_PI * it / size) }
        sinTable = DoubleArray(half) { -sin(TWO_PI * it / size) }
        val bits = Integer.numberOfTrailingZeros(size)
        bitReversed = IntArray(size) { Integer.reverse(it) ushr (Int.SIZE_BITS - bits) }
        scratchReal = DoubleArray(size)
        scratchImag = DoubleArray(size)
    }

    /**
     * Forward transform `X[k] = sum x[n] * exp(-2 pi i n k / size)` computed in place.
     *
     * @param real Real parts, length [size]. Overwritten with the real parts of the result.
     * @param imag Imaginary parts, length [size]. Overwritten with the imaginary parts of the result.
     */
    public fun transform(real: DoubleArray, imag: DoubleArray) {
        require(real.size == size && imag.size == size) { "Arrays must have length $size" }
        permute(real, imag)
        var length = 2
        while (length <= size) {
            butterflies(real, imag, length)
            length = length shl 1
        }
    }

    /**
     * Inverse transform with `1 / size` scaling, computed in place by conjugating around [transform].
     *
     * @param real Real parts, length [size]. Overwritten with the result.
     * @param imag Imaginary parts, length [size]. Overwritten with the result.
     */
    public fun inverse(real: DoubleArray, imag: DoubleArray) {
        require(real.size == size && imag.size == size) { "Arrays must have length $size" }
        for (i in 0 until size) imag[i] = -imag[i]
        transform(real, imag)
        val scale = 1.0 / size
        for (i in 0 until size) {
            real[i] *= scale
            imag[i] = -imag[i] * scale
        }
    }

    /**
     * Power spectrum `|X[k]|^2` of a real frame, zero padded to [size].
     *
     * @param frame Real input samples, at most [size] long. Shorter input is zero padded.
     * @param output Receives `size / 2 + 1` power values, one per non-negative frequency bin.
     */
    public fun powerSpectrum(frame: DoubleArray, output: DoubleArray) {
        require(frame.size <= size) { "Frame of ${frame.size} samples does not fit FFT size $size" }
        require(output.size >= size / 2 + 1) { "Output needs ${size / 2 + 1} entries" }
        frame.copyInto(scratchReal)
        scratchReal.fill(0.0, frame.size, size)
        scratchImag.fill(0.0)
        transform(scratchReal, scratchImag)
        for (k in 0..size / 2) {
            output[k] = scratchReal[k] * scratchReal[k] + scratchImag[k] * scratchImag[k]
        }
    }

    private fun permute(real: DoubleArray, imag: DoubleArray) {
        for (i in 0 until size) {
            val j = bitReversed[i]
            if (j > i) {
                val tr = real[i]
                real[i] = real[j]
                real[j] = tr
                val ti = imag[i]
                imag[i] = imag[j]
                imag[j] = ti
            }
        }
    }

    private fun butterflies(real: DoubleArray, imag: DoubleArray, length: Int) {
        val half = length / 2
        val step = size / length
        var start = 0
        while (start < size) {
            for (k in 0 until half) {
                val wr = cosTable[k * step]
                val wi = sinTable[k * step]
                val a = start + k
                val b = a + half
                val tr = real[b] * wr - imag[b] * wi
                val ti = real[b] * wi + imag[b] * wr
                real[b] = real[a] - tr
                imag[b] = imag[a] - ti
                real[a] += tr
                imag[a] += ti
            }
            start += length
        }
    }

    private companion object {
        const val TWO_PI = 2.0 * PI
    }
}
