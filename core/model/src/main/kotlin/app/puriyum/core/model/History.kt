package app.puriyum.core.model

/** What happened to a recognised or chosen phrase. */
public enum class Outcome {
    /** The phrase was spoken. */
    SPOKEN,

    /** The person confirmed a suggested phrase. */
    CONFIRMED,

    /** The person chose to stay quiet. */
    STAYED_QUIET,

    /** The phrase was chosen on the board. */
    BOARD,

    /** The phrase was chosen as a quick reply. */
    QUICK_REPLY,
}

/**
 * One entry in the history.
 *
 * @property id Stable event id.
 * @property at Time in epoch milliseconds.
 * @property phraseId The phrase involved, or null when none was chosen.
 * @property outcome What happened.
 * @property source The entry point that led here.
 * @property candidates Ranked candidates the recogniser produced, empty for board and quick reply.
 * @property latencyMs Time from end of speech to result in milliseconds, or null when not measured.
 */
public data class HistoryEvent(
    val id: String,
    val at: Long,
    val phraseId: PhraseId?,
    val outcome: Outcome,
    val source: Source,
    val candidates: List<Candidate>,
    val latencyMs: Int?,
)
