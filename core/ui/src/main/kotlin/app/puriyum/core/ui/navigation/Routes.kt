package app.puriyum.core.ui.navigation

import app.puriyum.core.model.Source
import kotlinx.serialization.Serializable

/** Which kind of phrase teaching flow a [TeachPhrase] route opens. */
@Serializable
public enum class TeachMode {
    /** A new phrase the person adds. */
    NEW,

    /** A word a family member teaches. */
    FAMILY_WORD,

    /** An existing phrase that is recorded again. */
    RERECORD,
}

/** First screen of onboarding. */
@Serializable
public data object Welcome

/** Consent to record the voice for the person's own use. */
@Serializable
public data object Consent

/** Picks the phrases the person says most. */
@Serializable
public data object ChoosePhrases

/** Records one phrase. [phraseIndex] counts from zero in the chosen list. */
@Serializable
public data class Record(
    val phraseIndex: Int,
)

/** Shows training progress. */
@Serializable
public data object Learning

/** Lets the person try the freshly learned voice model. */
@Serializable
public data object QuickTest

/** Imports a voice model from another phone. */
@Serializable
public data object ImportModel

/** Home screen with the push-to-talk button. */
@Serializable
public data object Speak

/** Asks the person to pick between close candidates for utterance [utteranceId]. */
@Serializable
public data class DidYouMean(
    val utteranceId: String,
)

/** Confirms a critical phrase before it is spoken; [source] is the entry point that led here. */
@Serializable
public data class MedicineCheck(
    val phraseId: String,
    val source: Source,
)

/** Silent screen shown when the recogniser is not sure about utterance [utteranceId]. */
@Serializable
public data class NotSure(
    val utteranceId: String,
)

/** Conversation view after phrase [phraseId] was spoken. */
@Serializable
public data class Conversation(
    val phraseId: String,
)

/** Phrase board with large tiles. */
@Serializable
public data object Board

/** History of spoken phrases. */
@Serializable
public data object History

/** Privacy summary and delete-everything control. */
@Serializable
public data object Privacy

/** PIN gate in front of the caregiver area. */
@Serializable
public data object CaregiverPin

/** Caregiver area for therapist and family. */
@Serializable
public data object Caregiver

/** Teaches a phrase; [phraseId] is null when [mode] is [TeachMode.NEW]. */
@Serializable
public data class TeachPhrase(
    val mode: TeachMode,
    val phraseId: String? = null,
)

/** On-device AI panel that shows which accelerator runs the encoder. */
@Serializable
public data object OnDeviceAi
