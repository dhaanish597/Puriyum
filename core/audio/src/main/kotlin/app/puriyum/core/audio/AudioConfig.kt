package app.puriyum.core.audio

private const val DEFAULT_LEVEL_FLOOR_DB = -60f
private const val DEFAULT_SPEECH_FLOOR_DB = -50f

/**
 * Constants for capture and playback (source of truth 11.1 and Appendix B). All times are in milliseconds.
 *
 * @property sampleRate Sample rate in hertz, shared with `:core:dsp`.
 * @property chunkMs Length of one read from the recorder.
 * @property maxCaptureMs Hard maximum length of one capture.
 * @property minCaptureMs Shortest capture that counts as a take.
 * @property silenceStopMs Continuous silence after speech that ends the capture.
 * @property levelAttack Smoothing factor of the level meter while the level rises.
 * @property levelRelease Smoothing factor of the level meter while the level falls.
 * @property levelMaxHz Largest number of level updates per second.
 * @property levelFloorDb Level in dBFS that maps to 0 on the meter.
 * @property minBufferBytes Smallest recorder buffer in bytes.
 * @property noiseRiseDbPerChunk How fast the online noise floor may rise, in dB per chunk.
 * @property speechMarginDb Margin above the noise floor that counts as speech, in dB.
 * @property speechFloorDb Absolute lower bound of the speech threshold, in dBFS.
 */
public data class AudioConfig(
    val sampleRate: Int = 16_000,
    val chunkMs: Int = 20,
    val maxCaptureMs: Int = 8_000,
    val minCaptureMs: Int = 400,
    val silenceStopMs: Int = 1_500,
    val levelAttack: Float = 0.5f,
    val levelRelease: Float = 0.1f,
    val levelMaxHz: Int = 30,
    val levelFloorDb: Float = DEFAULT_LEVEL_FLOOR_DB,
    val minBufferBytes: Int = 3_200,
    val noiseRiseDbPerChunk: Float = 0.05f,
    val speechMarginDb: Float = 9f,
    val speechFloorDb: Float = DEFAULT_SPEECH_FLOOR_DB,
) {
    init {
        require(sampleRate > 0) { "sampleRate must be positive" }
        require(chunkMs > 0) { "chunkMs must be positive" }
        require(maxCaptureMs > 0) { "maxCaptureMs must be positive" }
        require(minCaptureMs > 0) { "minCaptureMs must be positive" }
        require(silenceStopMs > 0) { "silenceStopMs must be positive" }
        require(minCaptureMs <= maxCaptureMs) { "minCaptureMs must be <= maxCaptureMs" }
        require(levelAttack in 0f..1f) { "levelAttack must be in 0..1" }
        require(levelRelease in 0f..1f) { "levelRelease must be in 0..1" }
        require(levelMaxHz > 0) { "levelMaxHz must be positive" }
        require(levelFloorDb < 0f) { "levelFloorDb must be negative" }
        require(minBufferBytes > 0) { "minBufferBytes must be positive" }
        require(noiseRiseDbPerChunk >= 0f) { "noiseRiseDbPerChunk must be non-negative" }
        require(speechMarginDb >= 0f) { "speechMarginDb must be non-negative" }
    }

    /** Samples in one recorder chunk. */
    public val chunkSamples: Int get() = samplesFor(chunkMs)

    /** Samples in the longest capture. */
    public val maxSamples: Int get() = samplesFor(maxCaptureMs)

    /** Converts a duration in milliseconds to a sample count. */
    public fun samplesFor(ms: Int): Int = (sampleRate.toLong() * ms / MS_PER_SECOND).toInt()

    /** Converts a sample count to whole milliseconds. */
    public fun msFor(samples: Int): Int = (samples.toLong() * MS_PER_SECOND / sampleRate).toInt()

    private companion object {
        const val MS_PER_SECOND = 1_000
    }
}
