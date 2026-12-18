package app.puriyum.core.model

/** Where a phrase came from. */
public enum class PhraseSource {
    /** Shipped with the app. */
    SEED,

    /** Added by the person or a helper. */
    CUSTOM,

    /** A family word: a personal word only the family understands. */
    FAMILY_WORD,
}

/**
 * A phrase category shown on the board.
 *
 * @property id Stable category id.
 * @property nameTa Tamil name.
 * @property nameEn English name.
 * @property sortOrder Position on the board, ascending.
 */
public data class Category(
    val id: String,
    val nameTa: String,
    val nameEn: String,
    val sortOrder: Int,
)

/**
 * A phrase the person can say.
 *
 * `spokenTa` and `spokenEn` are what text to speech says. For a family-only word they hold the meaning,
 * never the person's own word (source of truth section 15).
 *
 * @property id Stable phrase id.
 * @property textTa Tamil text shown on screen.
 * @property textEn English text shown on screen.
 * @property spokenTa Tamil text sent to text to speech.
 * @property spokenEn English text sent to text to speech.
 * @property categoryId Id of the owning [Category].
 * @property critical True for medicine, pain and emergency phrases that always need the medicine check (INV-02).
 * @property source Where the phrase came from.
 * @property familyWordLabel Label for a family word, or null.
 * @property active False when the person hid the phrase.
 * @property hasFamilyVoice True when a family voice recording exists for the phrase.
 * @property createdAt Creation time in epoch milliseconds.
 * @property usageCount How many times the phrase has been spoken.
 */
public data class Phrase(
    val id: PhraseId,
    val textTa: String,
    val textEn: String,
    val spokenTa: String,
    val spokenEn: String,
    val categoryId: String,
    val critical: Boolean,
    val source: PhraseSource,
    val familyWordLabel: String?,
    val active: Boolean,
    val hasFamilyVoice: Boolean,
    val createdAt: Long,
    val usageCount: Int,
)
