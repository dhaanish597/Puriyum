package app.puriyum.core.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 39-dimensional MFCC features with deltas and per-utterance CMVN (source of truth 12.1, decision D-010).
 *
 * The pipeline follows `python_speech_features.mfcc` exactly, because the committed golden data comes from it:
 * 1. Pre-emphasis `y[n] = x[n] - 0.97 x[n-1]` (the first sample is kept).
 * 2. Frames of 400 samples with hop 160. The signal is zero padded at the end only, no centre padding. A signal of
 *    at most 400 samples gives one frame, otherwise `1 + ceil((length - 400) / 160)` frames.
 * 3. Symmetric Hamming window (`numpy.hamming`), FFT zero padded to 512, power spectrum scaled by `1 / 512`.
 * 4. Frame energy is the sum of the 257 power bins. Zero is replaced by machine epsilon.
 * 5. 26 triangular HTK mel filters between 20 Hz and 7,600 Hz, zero energies replaced by machine epsilon, then the
 *    natural logarithm (this differs from the `1e-10` floor of section 12.1 only for digital silence).
 * 6. Orthonormal DCT-II keeping 13 coefficients, sinusoidal lifter with L = 22, then c0 is replaced by the natural
 *    logarithm of the frame energy.
 * 7. Deltas and delta-deltas with regression window N = 2 and edge replication, giving 39 values per frame.
 * 8. CMVN per utterance and per dimension: `(x - mean) / (std + 1e-5)` with the population standard deviation.
 *
 * Arithmetic is done in double precision. An instance owns scratch buffers and must not be shared between threads.
 *
 * @property config Constants for the pipeline.
 */
public class Mfcc(
    private val config: DspConfig = DspConfig(),
) {
    private val fft = Fft(config.fftSize)
    private val window = Windows.hamming(config.frameSamples)
    private val bank = MelFilterBank(config)
    private val dct = dctMatrix(config.ceps, config.melFilters)
    private val lifterWeights = DoubleArray(config.ceps) { lifterWeight(it, config.lifter) }
    private val frameBuffer = DoubleArray(config.frameSamples)
    private val power = DoubleArray(config.spectrumBins)
    private val energies = DoubleArray(config.melFilters)

    /**
     * Computes the CMVN-normalised 39-dimensional feature sequence of [samples].
     *
     * @param samples Mono audio in [-1, 1] at the configured sample rate.
     * @return A [FeatureMatrix] of shape `[frames, 39]`. A signal of at most one frame length gives one frame.
     */
    public fun extract(samples: FloatArray): FeatureMatrix {
        val raw = rawFeatures(samples)
        return FeatureMatrix(raw.frames, config.mfccDim, cmvn(raw.values, raw.frames, config.mfccDim).toFloatArray())
    }

    /** Features after deltas but before CMVN, as doubles, for stage-by-stage tests. */
    internal fun rawFeatures(samples: FloatArray): RawFeatures {
        val cepstra = cepstra(samples)
        val delta = delta(cepstra.coefficients, cepstra.frames, config.ceps)
        val deltaDelta = delta(delta, cepstra.frames, config.ceps)
        val dim = config.mfccDim
        val values = DoubleArray(cepstra.frames * dim)
        for (t in 0 until cepstra.frames) {
            cepstra.coefficients.copyInto(values, t * dim, t * config.ceps, (t + 1) * config.ceps)
            delta.copyInto(values, t * dim + config.ceps, t * config.ceps, (t + 1) * config.ceps)
            deltaDelta.copyInto(values, t * dim + 2 * config.ceps, t * config.ceps, (t + 1) * config.ceps)
        }
        return RawFeatures(cepstra.frames, values)
    }

    /** Cepstra with c0 replaced by the log frame energy, plus the log energy per frame. */
    internal fun cepstra(samples: FloatArray): Cepstra {
        val emphasised = preEmphasise(samples)
        val frames = frameCount(samples.size)
        val coefficients = DoubleArray(frames * config.ceps)
        val logEnergy = DoubleArray(frames)
        for (t in 0 until frames) {
            logEnergy[t] = analyseFrame(emphasised, t)
            transformEnergies(coefficients, t)
            coefficients[t * config.ceps] = logEnergy[t]
        }
        return Cepstra(frames, coefficients, logEnergy)
    }

    /** Scaled power spectrum (257 bins) of frame [index] of [samples]. */
    internal fun powerSpectrum(samples: FloatArray, index: Int): DoubleArray {
        analyseFrame(preEmphasise(samples), index)
        return power.copyOf()
    }

    /** Mel filter bank energies (26 values, zero replaced by epsilon) of frame [index] of [samples]. */
    internal fun filterbankEnergies(samples: FloatArray, index: Int): DoubleArray {
        analyseFrame(preEmphasise(samples), index)
        return energies.copyOf()
    }

    /** Fills [power] and [energies] for one frame and returns the natural log of the frame energy. */
    private fun analyseFrame(emphasised: DoubleArray, index: Int): Double {
        val start = index * config.hopSamples
        for (n in frameBuffer.indices) {
            val source = start + n
            frameBuffer[n] = if (source < emphasised.size) emphasised[source] * window[n] else 0.0
        }
        fft.powerSpectrum(frameBuffer, power)
        var energy = 0.0
        for (k in power.indices) {
            power[k] /= config.fftSize
            energy += power[k]
        }
        bank.apply(power, energies)
        for (j in energies.indices) if (energies[j] == 0.0) energies[j] = EPSILON
        return ln(if (energy == 0.0) EPSILON else energy)
    }

    private fun transformEnergies(coefficients: DoubleArray, frame: Int) {
        for (j in energies.indices) energies[j] = ln(energies[j])
        for (c in 0 until config.ceps) {
            var sum = 0.0
            for (j in energies.indices) sum += energies[j] * dct[c * config.melFilters + j]
            coefficients[frame * config.ceps + c] = sum * lifterWeights[c]
        }
    }

    private fun preEmphasise(samples: FloatArray): DoubleArray {
        val out = DoubleArray(samples.size)
        for (n in samples.indices) {
            out[n] = if (n == 0) samples[0].toDouble() else samples[n] - config.preEmphasis * samples[n - 1]
        }
        return out
    }

    private fun frameCount(length: Int): Int {
        if (length <= config.frameSamples) return 1
        val extra = length - config.frameSamples
        return 1 + (extra + config.hopSamples - 1) / config.hopSamples
    }

    private fun delta(values: DoubleArray, frames: Int, dim: Int): DoubleArray {
        val n = config.deltaWindow
        val denominator = 2.0 * (1..n).sumOf { it * it }
        val out = DoubleArray(values.size)
        for (t in 0 until frames) {
            for (d in 0 until dim) {
                var sum = 0.0
                for (i in 1..n) {
                    val ahead = minOf(t + i, frames - 1)
                    val behind = maxOf(t - i, 0)
                    sum += i * (values[ahead * dim + d] - values[behind * dim + d])
                }
                out[t * dim + d] = sum / denominator
            }
        }
        return out
    }

    private fun cmvn(values: DoubleArray, frames: Int, dim: Int): DoubleArray {
        val out = DoubleArray(values.size)
        if (frames == 0) return out
        for (d in 0 until dim) {
            var mean = 0.0
            for (t in 0 until frames) mean += values[t * dim + d]
            mean /= frames
            var variance = 0.0
            for (t in 0 until frames) variance += (values[t * dim + d] - mean).let { it * it }
            val std = sqrt(variance / frames)
            for (t in 0 until frames) out[t * dim + d] = (values[t * dim + d] - mean) / (std + config.cmvnEpsilon)
        }
        return out
    }

    /** Cepstra of every frame, row-major `[frames, ceps]`, and the log energy of every frame. */
    internal class Cepstra(
        val frames: Int,
        val coefficients: DoubleArray,
        val logEnergy: DoubleArray,
    )

    /** Features before CMVN, row-major `[frames, 39]`. */
    internal class RawFeatures(
        val frames: Int,
        val values: DoubleArray,
    )

    private fun DoubleArray.toFloatArray(): FloatArray = FloatArray(size) { this[it].toFloat() }

    private companion object {
        /** `numpy.finfo(float).eps`, the floor python_speech_features uses instead of a fixed 1e-10. */
        const val EPSILON = 2.220446049250313e-16

        /** Orthonormal DCT-II matrix `[outputs, inputs]`, row-major. */
        fun dctMatrix(outputs: Int, inputs: Int): DoubleArray {
            val matrix = DoubleArray(outputs * inputs)
            for (k in 0 until outputs) {
                val scale = if (k == 0) sqrt(1.0 / inputs) else sqrt(2.0 / inputs)
                for (n in 0 until inputs) {
                    matrix[k * inputs + n] = scale * cos(PI * k * (2 * n + 1) / (2.0 * inputs))
                }
            }
            return matrix
        }

        fun lifterWeight(index: Int, lifter: Int): Double = 1.0 + (lifter / 2.0) * sin(PI * index / lifter)
    }
}
