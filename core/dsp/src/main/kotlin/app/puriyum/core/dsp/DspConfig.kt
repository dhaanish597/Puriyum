package app.puriyum.core.dsp

/**
 * Every constant used by the audio math in `:core:dsp`, with the defaults from source of truth Appendix B
 * and sections 11 to 13. `RecognitionConfig` in `:core:recognition` references this class so the numbers
 * live in one place.
 *
 * All instances are immutable. Time values are milliseconds, frequencies are hertz and levels are dB.
 *
 * @property sampleRate Sample rate of all audio in hertz.
 * @property frameMs Analysis frame length in milliseconds for MFCC and trimming (25 ms).
 * @property hopMs Hop between analysis frames in milliseconds (10 ms).
 * @property preEmphasis Pre-emphasis coefficient: `y[n] = x[n] - preEmphasis * x[n - 1]`.
 * @property fftSize FFT size used by MFCC, a power of two at least as large as the frame length.
 * @property melFilters Number of triangular mel filters for MFCC.
 * @property ceps Number of cepstral coefficients kept for MFCC (before deltas).
 * @property lifter Sinusoidal liftering parameter L for MFCC.
 * @property melLowHz Lowest filter edge of the MFCC mel bank in hertz.
 * @property melHighHz Highest filter edge of the MFCC mel bank in hertz.
 * @property deltaWindow Regression half window N for deltas and delta-deltas.
 * @property cmvnEpsilon Value added to the standard deviation before dividing in CMVN.
 * @property vadMarginDb Margin above the noise floor that counts as speech in dB.
 * @property vadFloorDb Absolute lower bound of the speech threshold in dB.
 * @property vadNoisePercentile Percentile (0 to 1) of frame energies used as the noise floor.
 * @property padMs Padding added on each side of the detected speech in milliseconds.
 * @property minSpeechFrames Minimum number of speech frames, below which a take is too short.
 * @property energyFloor Value added to the mean square before taking the dB so silence is finite.
 * @property targetRmsDbfs Level the normaliser scales speech to, in dBFS.
 * @property minGainDb Smallest gain the normaliser applies in dB.
 * @property maxGainDb Largest gain the normaliser applies in dB.
 * @property minSpeechMs Shortest acceptable speech in a take in milliseconds.
 * @property maxSpeechMs Longest acceptable speech in a take in milliseconds.
 * @property quietRmsDbfs Speech RMS below this level before normalisation is too quiet, in dBFS.
 * @property clipAmplitude Absolute sample value from which a sample counts as clipped.
 * @property clipMaxFraction Largest allowed fraction of clipped samples (0.01 means 1 percent).
 * @property mismatchFactor A take is inconsistent when its distance exceeds this multiple of the median distance.
 * @property mismatchMinPhrases Number of phrases that must exist before the mismatch rule applies.
 * @property dtwBandFraction Sakoe-Chiba band half width as a fraction of the longer sequence.
 * @property dtwMinBand Smallest Sakoe-Chiba band half width in frames.
 * @property dtwAbandonFactor Early abandon factor: a row minimum above best times this factor ends the search.
 * @property whisperSamples Samples in one Whisper chunk (30 s).
 * @property whisperFrames Frames in the Whisper log-mel output.
 * @property whisperFftSize Whisper STFT size.
 * @property whisperHop Whisper STFT hop in samples.
 * @property whisperMels Number of Whisper mel bins.
 * @property whisperTailSeconds Extra seconds of frames the partial-frame optimisation computes after the audio.
 * @property whisperLogFloor Floor applied to the mel power before the base 10 logarithm.
 * @property whisperClampRange Range below the maximum log value where Whisper clamps, in log10 units.
 * @property whisperOffset Offset added before the final scale of the Whisper log-mel.
 * @property whisperScale Divisor of the final Whisper log-mel scale.
 */
public data class DspConfig(
    val sampleRate: Int = DEFAULT_SAMPLE_RATE,
    val frameMs: Int = 25,
    val hopMs: Int = 10,
    val preEmphasis: Double = 0.97,
    val fftSize: Int = 512,
    val melFilters: Int = 26,
    val ceps: Int = 13,
    val lifter: Int = 22,
    val melLowHz: Double = 20.0,
    val melHighHz: Double = 7_600.0,
    val deltaWindow: Int = 2,
    val cmvnEpsilon: Double = 1e-5,
    val vadMarginDb: Float = 9f,
    val vadFloorDb: Float = DEFAULT_VAD_FLOOR_DB,
    val vadNoisePercentile: Float = 0.10f,
    val padMs: Int = 150,
    val minSpeechFrames: Int = 30,
    val energyFloor: Double = 1e-10,
    val targetRmsDbfs: Float = DEFAULT_TARGET_RMS_DBFS,
    val minGainDb: Float = DEFAULT_MIN_GAIN_DB,
    val maxGainDb: Float = 24f,
    val minSpeechMs: Int = 300,
    val maxSpeechMs: Int = 6_000,
    val quietRmsDbfs: Float = DEFAULT_QUIET_RMS_DBFS,
    val clipAmplitude: Float = 0.99f,
    val clipMaxFraction: Float = 0.01f,
    val mismatchFactor: Float = 3f,
    val mismatchMinPhrases: Int = 6,
    val dtwBandFraction: Float = 0.25f,
    val dtwMinBand: Int = 8,
    val dtwAbandonFactor: Float = 1.5f,
    val whisperSamples: Int = 480_000,
    val whisperFrames: Int = 3_000,
    val whisperFftSize: Int = 400,
    val whisperHop: Int = 160,
    val whisperMels: Int = 80,
    val whisperTailSeconds: Int = 1,
    val whisperLogFloor: Double = 1e-10,
    val whisperClampRange: Double = 8.0,
    val whisperOffset: Double = 4.0,
    val whisperScale: Double = 4.0,
) {
    /** Frame length in samples, derived from [frameMs] and [sampleRate]. */
    val frameSamples: Int get() = sampleRate * frameMs / MS_PER_SECOND

    /** Hop in samples, derived from [hopMs] and [sampleRate]. */
    val hopSamples: Int get() = sampleRate * hopMs / MS_PER_SECOND

    /** Number of FFT bins of a real signal of [fftSize] samples. */
    val spectrumBins: Int get() = fftSize / 2 + 1

    /** Final feature dimension of [Mfcc]: cepstra, deltas and delta-deltas. */
    val mfccDim: Int get() = ceps * 3

    /** Number of Whisper spectrum bins for [whisperFftSize]. */
    val whisperBins: Int get() = whisperFftSize / 2 + 1

    private companion object {
        const val MS_PER_SECOND = 1_000
    }
}

/** Value of a sample in [-1, 1] for a PCM16 value, as used throughout the reference data. */
internal const val PCM16_SCALE: Float = 32_768f

/** The one place the 16 kHz sample rate is defined; [Wav.SAMPLE_RATE] and [DspConfig.sampleRate] use it. */
internal const val DEFAULT_SAMPLE_RATE = 16_000
private const val DEFAULT_VAD_FLOOR_DB = -50f
private const val DEFAULT_TARGET_RMS_DBFS = -20f
private const val DEFAULT_MIN_GAIN_DB = -6f
private const val DEFAULT_QUIET_RMS_DBFS = -45f
