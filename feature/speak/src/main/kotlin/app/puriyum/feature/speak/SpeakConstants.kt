package app.puriyum.feature.speak

import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseSource
import java.util.Locale

/** Shared layout and behaviour constants for the Speak feature. */
internal object SpeakConstants {
    const val WAVEFORM_BAR_COUNT: Int = 24
    const val MINI_WAVEFORM_BAR_COUNT: Int = 10
    const val SAID_OFTEN_COUNT: Int = 2
    const val MAX_CANDIDATES: Int = 3
    const val CATEGORY_ALL_ID: String = "all"
    const val ROTATION_UPSIDE_DOWN: Float = 180f
    const val ROTATION_NORMAL: Float = 0f

    val TAMIL_LOCALE: Locale = Locale.forLanguageTag("ta-IN")

    /**
     * Built-in non-critical quick replies for the Conversation screen (source of truth section 8).
     * These are separate from enrolled phrases so they are always available.
     */
    val QUICK_REPLIES: List<Phrase> =
        listOf(
            quickReply("quick_reply.yes", "ஆமாம்", "Yes"),
            quickReply("quick_reply.no", "இல்லை", "No"),
            quickReply("quick_reply.wait", "இருங்க", "Please wait"),
            quickReply("quick_reply.thanks", "நன்றி", "Thank you"),
        )

    private fun quickReply(
        id: String,
        textTa: String,
        textEn: String,
    ): Phrase =
        Phrase(
            id = PhraseId(id),
            textTa = textTa,
            textEn = textEn,
            spokenTa = textTa,
            spokenEn = textEn,
            categoryId = "quick_reply",
            critical = false,
            source = PhraseSource.SEED,
            familyWordLabel = null,
            active = true,
            hasFamilyVoice = false,
            createdAt = 0L,
            usageCount = 0,
        )
}
