package app.puriyum.core.dsp

import kotlin.math.abs

/**
 * A problem found in a recorded take (source of truth 11.4).
 *
 * @property messageKey String resource key the UI shows for this issue.
 * @property isBlocking True when the take must be re-recorded, false for a soft warning the person may keep.
 */
public enum class TakeIssue(
    public val messageKey: String,
    public val isBlocking: Boolean,
) {
    /** Speech shorter than 0.3 s. */
    TOO_SHORT("take_too_short", true),

    /** Speech longer than 6 s. */
    TOO_LONG("take_too_long", true),

    /** Speech level below -45 dBFS before normalisation. */
    TOO_QUIET("take_too_quiet", true),

    /** More than 1 percent of samples at or above 0.99 in absolute value. */
    CLIPPED("take_clipped", true),

    /** Much further from the first take than the other takes are from each other. A soft warning. */
    INCONSISTENT("take_inconsistent", false),
}

/**
 * Pure quality checks for enrolment takes. Nothing here touches audio hardware or storage.
 *
 * @property config Thresholds for the checks.
 */
public class TakeQuality(
    private val config: DspConfig = DspConfig(),
) {
    /**
     * Checks the signal level and length rules.
     *
     * @param samples Trimmed take before normalisation, mono in [-1, 1].
     * @param speechMs Speech time in milliseconds: frames above the speech threshold times the hop, pauses not
     *   counted. The "too short" check (under 300 ms) uses this.
     * @param speechSpanMs Time in milliseconds from the first to the last speech frame, pauses included, without
     *   padding (`Trimmed.speechSpanSamples` converted). The "too long" check (over 6 s) uses this, so a long take
     *   with pauses is still rejected. Defaults to [speechMs].
     * @param speechRmsDb Speech RMS in dBFS before normalisation, from [TrimResult.Trimmed.speechRmsDb].
     * @return The issues found, in declaration order. Empty when the take is fine.
     */
    public fun assess(
        samples: FloatArray,
        speechMs: Int,
        speechRmsDb: Float,
        speechSpanMs: Int = speechMs,
    ): List<TakeIssue> =
        buildList {
            if (speechMs < config.minSpeechMs) add(TakeIssue.TOO_SHORT)
            if (speechSpanMs > config.maxSpeechMs) add(TakeIssue.TOO_LONG)
            if (speechRmsDb < config.quietRmsDbfs) add(TakeIssue.TOO_QUIET)
            if (clippedFraction(samples) > config.clipMaxFraction) add(TakeIssue.CLIPPED)
        }

    /**
     * Applies the mismatch rule: take 2 is inconsistent when its DTW distance to take 1 is more than three times
     * the median pairwise distance of all accepted takes so far, and only once enough phrases exist.
     *
     * @param distanceToFirstTake Normalised DTW distance of the new take to the first take.
     * @param acceptedPairwiseDistances Normalised DTW distances between pairs of accepted takes.
     * @param phraseCount Number of phrases that exist so far.
     * @return True when the take should get the soft [TakeIssue.INCONSISTENT] warning.
     */
    public fun isInconsistent(
        distanceToFirstTake: Float,
        acceptedPairwiseDistances: FloatArray,
        phraseCount: Int,
    ): Boolean {
        if (phraseCount < config.mismatchMinPhrases || acceptedPairwiseDistances.isEmpty()) return false
        return distanceToFirstTake > config.mismatchFactor * median(acceptedPairwiseDistances)
    }

    /** Fraction of [samples] with `|x|` at or above the clip amplitude. Zero for empty input. */
    public fun clippedFraction(samples: FloatArray): Float {
        if (samples.isEmpty()) return 0f
        return samples.count { abs(it) >= config.clipAmplitude }.toFloat() / samples.size
    }

    private fun median(values: FloatArray): Float {
        val sorted = values.sortedArray()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2f
    }
}
