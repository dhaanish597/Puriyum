package app.puriyum.core.model

/** Stable identifier of a [Phrase]. */
@JvmInline
public value class PhraseId(
    public val value: String,
)

/** Stable identifier of a [Take] (one recording of a phrase). */
@JvmInline
public value class TakeId(
    public val value: String,
)
