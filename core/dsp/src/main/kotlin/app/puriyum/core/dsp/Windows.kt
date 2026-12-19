package app.puriyum.core.dsp

import kotlin.math.PI
import kotlin.math.cos

/** Analysis window functions. All windows are returned as new arrays and never modified afterwards. */
public object Windows {
    private const val HAMMING_A = 0.54
    private const val HAMMING_B = 0.46
    private const val HALF = 0.5
    private const val TWO_PI = 2.0 * PI

    /**
     * Symmetric Hamming window `0.54 - 0.46 cos(2 pi n / (length - 1))`, identical to `numpy.hamming`.
     *
     * The symmetric form is what `python_speech_features` uses, so [Mfcc] must use it to match the golden data.
     *
     * @param length Number of samples, at least 1.
     */
    public fun hamming(length: Int): DoubleArray {
        require(length >= 1) { "Window length must be positive" }
        if (length == 1) return doubleArrayOf(1.0)
        return DoubleArray(length) { HAMMING_A - HAMMING_B * cos(TWO_PI * it / (length - 1)) }
    }

    /**
     * Periodic Hann window `0.5 - 0.5 cos(2 pi n / length)`, identical to `torch.hann_window(length)` with
     * `periodic=True`. Whisper uses this window with length 400.
     *
     * @param length Number of samples, at least 1.
     */
    public fun hannPeriodic(length: Int): DoubleArray {
        require(length >= 1) { "Window length must be positive" }
        return DoubleArray(length) { HALF - HALF * cos(TWO_PI * it / length) }
    }
}
