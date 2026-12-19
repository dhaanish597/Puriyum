package app.puriyum.core.dsp

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/**
 * Whisper log-mel spectrogram, matching `transformers.WhisperFeatureExtractor` for whisper-tiny (section 12.2).
 *
 * Steps: zero pad or truncate to 480,000 samples (30 s), reflect pad 200 samples on both sides, STFT with a
 * periodic Hann window of 400 samples and hop 160, power `|X|^2`, drop the last of 3,001 frames, multiply by the
 * `[80, 201]` mel filters, `log10(max(x, 1e-10))`, clamp to `max - 8`, then `(x + 4) / 4`.
 *
 * The 400-point DFT is not a power of two, so it runs through [BluesteinFft]. In the default optimised mode
 * only the frames that touch real audio plus one second are computed. Every later frame sees only zeros, so its
 * mel power is exactly zero and, after the clamp, it equals one constant that depends on the global maximum. The
 * constant is filled in, which gives the same result as the full computation.
 *
 * An instance owns scratch buffers and must not be shared between threads.
 *
 * @property config Constants for the pipeline.
 */
public class WhisperLogMel(
    private val config: DspConfig = DspConfig(),
) {
    private val fft = BluesteinFft(config.whisperFftSize)
    private val window = Windows.hannPeriodic(config.whisperFftSize)
    private val filters = WhisperMelFilters.load(config.whisperMels, config.whisperBins)
    private val frameBuffer = DoubleArray(config.whisperFftSize)
    private val power = DoubleArray(config.whisperBins)

    /**
     * Computes the log-mel spectrogram of [samples].
     *
     * @param samples Mono audio in [-1, 1] at 16 kHz. Longer than 30 s is truncated.
     * @param optimised When true, only frames covering the audio plus one second are computed and the rest is
     *   filled with the constant that padding produces. When false, all 3,000 frames are computed.
     * @return Row-major `[80, 3000]` values (mel bin major), as the encoder input expects.
     */
    public fun compute(samples: FloatArray, optimised: Boolean = true): FloatArray {
        val length = min(samples.size, config.whisperSamples)
        val frames = if (optimised) computedFrames(length) else config.whisperFrames
        val logs = DoubleArray(config.whisperMels * config.whisperFrames)
        var maxLog = Double.NEGATIVE_INFINITY
        for (t in 0 until frames) {
            maxLog = max(maxLog, frameLogMel(samples, length, t, logs))
        }
        val floor = maxLog - config.whisperClampRange
        val padded = scale(max(log10(config.whisperLogFloor), floor))
        val out = FloatArray(logs.size)
        for (m in 0 until config.whisperMels) {
            val row = m * config.whisperFrames
            for (t in 0 until config.whisperFrames) {
                out[row + t] = if (t < frames) scale(max(logs[row + t], floor)).toFloat() else padded.toFloat()
            }
        }
        return out
    }

    /** Number of frames the optimised path computes for [length] real samples. */
    internal fun computedFrames(length: Int): Int {
        val touching = (length + config.whisperFftSize / 2 - 1) / config.whisperHop + 1
        val tail = config.whisperTailSeconds * config.sampleRate / config.whisperHop
        return min(config.whisperFrames, touching + tail)
    }

    /** Writes the log10 mel values of frame [t] into [logs] and returns their maximum. */
    private fun frameLogMel(samples: FloatArray, length: Int, t: Int, logs: DoubleArray): Double {
        val start = t * config.whisperHop - config.whisperFftSize / 2
        for (n in frameBuffer.indices) {
            frameBuffer[n] = paddedSample(samples, length, start + n) * window[n]
        }
        fft.powerSpectrum(frameBuffer, power)
        var maxLog = Double.NEGATIVE_INFINITY
        for (m in 0 until config.whisperMels) {
            var sum = 0.0
            val row = m * config.whisperBins
            for (k in 0 until config.whisperBins) sum += filters[row + k] * power[k]
            val value = log10(max(sum, config.whisperLogFloor))
            logs[m * config.whisperFrames + t] = value
            maxLog = max(maxLog, value)
        }
        return maxLog
    }

    /** Sample of the zero padded 30 s buffer after reflect padding of its own edges. */
    private fun paddedSample(samples: FloatArray, length: Int, index: Int): Double {
        val last = config.whisperSamples - 1
        val reflected =
            when {
                index < 0 -> -index
                index > last -> 2 * last - index
                else -> index
            }
        return if (reflected < length) samples[reflected].toDouble() else 0.0
    }

    private fun scale(value: Double): Double = (value + config.whisperOffset) / config.whisperScale
}
