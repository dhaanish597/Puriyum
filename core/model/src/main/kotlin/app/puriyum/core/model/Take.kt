package app.puriyum.core.model

/** Why a [Take] was recorded. */
public enum class TakeOrigin {
    /** Recorded during enrolment. */
    ENROL,

    /** Recorded again to replace a weak take. */
    RERECORD,

    /** Recorded during a quick test. */
    QUICK_TEST,

    /** Kept after the person confirmed a recognised phrase. */
    CONFIRMED_USE,
}

/**
 * One recording of a phrase used to learn the voice.
 *
 * @property id Stable take id.
 * @property phraseId The phrase that was said.
 * @property durationMs Length of the trimmed speech in milliseconds.
 * @property speechRmsDb Speech RMS level in dBFS (decibels relative to full scale, so zero or negative).
 * @property origin Why the take exists.
 * @property createdAt Creation time in epoch milliseconds.
 */
public data class Take(
    val id: TakeId,
    val phraseId: PhraseId,
    val durationMs: Int,
    val speechRmsDb: Float,
    val origin: TakeOrigin,
    val createdAt: Long,
)
