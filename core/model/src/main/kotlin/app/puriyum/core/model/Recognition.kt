package app.puriyum.core.model

/**
 * One scored phrase candidate.
 *
 * @property phraseId The candidate phrase.
 * @property probability Calibrated probability P from source of truth section 13.3, in [0, 1].
 * @property embeddingDistance Neural embedding distance (unitless, smaller is closer), null when the neural
 * encoder is unavailable.
 * @property mfccDistance MFCC DTW distance (unitless, smaller is closer).
 */
public data class Candidate(
    val phraseId: PhraseId,
    val probability: Float,
    val embeddingDistance: Float?,
    val mfccDistance: Float,
)

/** Why the gate rejected an utterance. */
public enum class RejectReason {
    /** The utterance does not resemble any known phrase. */
    OUT_OF_VOCABULARY,

    /** The best candidate was not confident enough. */
    LOW_CONFIDENCE,
}

/**
 * The gate's verdict on an utterance. A decision carries no authorization to speak (INV-01): speaking needs a
 * user selection.
 */
public sealed interface GateDecision {
    /**
     * One candidate is clearly ahead.
     *
     * @property candidate The leading candidate.
     * @property ranked All candidates, sorted by probability descending, non-empty, starting with [candidate].
     */
    public data class Confident(
        val candidate: Candidate,
        val ranked: List<Candidate>,
    ) : GateDecision

    /**
     * Several candidates are close, so the person picks.
     *
     * @property options The close candidates, sorted by probability descending and non-empty (at most 3).
     */
    public data class Ambiguous(
        val options: List<Candidate>,
    ) : GateDecision

    /**
     * Nothing is good enough, so the app stays silent (INV-03).
     *
     * @property reason Why the utterance was rejected.
     * @property ranked All candidates, sorted by probability descending, possibly empty.
     */
    public data class Reject(
        val reason: RejectReason,
        val ranked: List<Candidate>,
    ) : GateDecision
}

/** How strongly a candidate matches, shown on the Did you mean screen. */
public enum class MatchStrength {
    /** Probability at or above 0.60. */
    STRONG,

    /** Probability at or above 0.30 and below 0.60. */
    POSSIBLE,

    /** Probability below 0.30. */
    UNLIKELY,
    ;

    public companion object {
        /** Lowest probability labelled [STRONG] (source of truth section 13.5). */
        public const val STRONG_THRESHOLD: Float = 0.60f

        /** Lowest probability labelled [POSSIBLE] (source of truth section 13.5). */
        public const val POSSIBLE_THRESHOLD: Float = 0.30f

        /**
         * Maps a calibrated [probability] in [0, 1] to its strength label. Values outside that range or NaN are
         * not meaningful; NaN yields [UNLIKELY].
         */
        public fun of(probability: Float): MatchStrength =
            when {
                probability >= STRONG_THRESHOLD -> STRONG
                probability >= POSSIBLE_THRESHOLD -> POSSIBLE
                else -> UNLIKELY
            }
    }
}
