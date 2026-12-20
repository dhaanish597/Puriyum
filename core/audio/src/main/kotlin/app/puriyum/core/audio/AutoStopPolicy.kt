package app.puriyum.core.audio

/** What the capture loop should do after a chunk. */
public sealed interface StopDecision {
    /** Keep recording. */
    public data object Continue : StopDecision

    /** End the capture for [reason]. */
    public data class Stop(
        val reason: StopReason,
    ) : StopDecision
}

/**
 * Online speech detection and auto-stop (11.1). Speech is a chunk whose energy is above
 * max(noise floor + margin, floor). The noise floor starts at `speechFloorDb - speechMarginDb`,
 * drops immediately to quieter chunks, and otherwise rises by [AudioConfig.noiseRiseDbPerChunk]
 * per chunk.
 *
 * With the default settings (20 ms chunk, -50 dBFS floor, 9 dB margin, 0.05 dB/chunk = 2.5 dB/s),
 * steady background noise above -50 dBFS starts as speech and later reads as silence once the
 * rising floor plus margin catches up: at -45 dBFS the threshold catches up near 2 s (auto-stop
 * near 3.5 s), at -40 dBFS near 4 s (auto-stop near 5.5 s), and at about -33.75 dBFS or louder
 * (such as -30 dBFS) capture runs to [AudioConfig.maxCaptureMs].
 *
 * The capture stops after [AudioConfig.silenceStopMs] of continuous silence once speech was heard
 * (never before [AudioConfig.minCaptureMs]), or at [AudioConfig.maxCaptureMs]. Time is counted in
 * samples. Not thread safe.
 */
public class AutoStopPolicy(
    private val config: AudioConfig = AudioConfig(),
) {
    private var elapsedSamples = 0
    private var silentSamples = 0
    private var noiseFloorDb = config.speechFloorDb - config.speechMarginDb
    private var speechSeen = false

    /** True once a speech chunk was heard. */
    public val speechDetected: Boolean get() = speechSeen

    /** Feeds one chunk of [count] samples and returns the decision. */
    public fun onChunk(chunk: ShortArray, count: Int): StopDecision {
        if (count <= 0) return StopDecision.Continue
        val db = LevelMeter.rmsDb(chunk, count)
        elapsedSamples += count
        if (isSpeech(db)) {
            speechSeen = true
            silentSamples = 0
        } else {
            silentSamples += count
        }
        return decide()
    }

    private fun isSpeech(db: Float): Boolean {
        noiseFloorDb =
            when {
                db < noiseFloorDb -> db
                else -> noiseFloorDb + config.noiseRiseDbPerChunk
            }
        val threshold = maxOf(noiseFloorDb + config.speechMarginDb, config.speechFloorDb)
        return db > threshold
    }

    private fun decide(): StopDecision =
        when {
            elapsedSamples >= config.maxSamples -> StopDecision.Stop(StopReason.MAX_DURATION)

            speechSeen && elapsedSamples >= config.samplesFor(config.minCaptureMs) &&
                silentSamples >= config.samplesFor(config.silenceStopMs) -> StopDecision.Stop(StopReason.SILENCE)

            else -> StopDecision.Continue
        }
}
