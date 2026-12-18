package app.puriyum.core.model

/** Whether a phrase is learned well. */
public enum class PhraseQualityStatus {
    /** The phrase is recognised reliably. */
    GOOD,

    /** The phrase needs more work. */
    WEAK,
}

/** Why a phrase is weak. */
public sealed interface WeakReason {
    /**
     * The phrase is often confused with [other].
     *
     * @property other The phrase it is confused with.
     */
    public data class ConfusedWith(
        val other: PhraseId,
    ) : WeakReason

    /** The phrase has too few takes. */
    public data object TooFewTakes : WeakReason

    /** The margin to the runner up is low. */
    public data object LowMargin : WeakReason

    /** The person often has to repeat the phrase. */
    public data object OftenRepeated : WeakReason
}

/**
 * Quality of one phrase under one voice model version.
 *
 * @property phraseId The phrase.
 * @property modelVersion The voice model version measured.
 * @property status Good or weak.
 * @property reason Why the phrase is weak, null when good.
 */
public data class PhraseQuality(
    val phraseId: PhraseId,
    val modelVersion: Int,
    val status: PhraseQualityStatus,
    val reason: WeakReason?,
)

/**
 * Facts about a trained voice model.
 *
 * @property version Model version, increasing.
 * @property createdAt Creation time in epoch milliseconds.
 * @property encoderId Id of the encoder the model was built on.
 * @property phraseCount Phrases covered.
 * @property takeCount Takes used.
 * @property looTop1 Leave one out top-1 accuracy as a fraction in [0, 1], null when not measured.
 * @property trainingMillis Training time in milliseconds, null when not measured.
 */
public data class VoiceModelInfo(
    val version: Int,
    val createdAt: Long,
    val encoderId: String,
    val phraseCount: Int,
    val takeCount: Int,
    val looTop1: Float?,
    val trainingMillis: Long?,
)
