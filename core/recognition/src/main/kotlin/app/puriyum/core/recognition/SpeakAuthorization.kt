package app.puriyum.core.recognition

import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.SelectionOrigin
import app.puriyum.core.model.Source

/**
 * A user's explicit selection of one phrase in the current interaction (INV-01, section 13.7).
 *
 * Can only be created through [from] with a [SelectionOrigin] from a UI click handler. Recognition outputs carry
 * [app.puriyum.core.model.Candidate] values, which cannot be turned into a [UserSelection] without a click event.
 *
 * @property phraseId Identifier of the selected phrase.
 */
@JvmInline
public value class UserSelection internal constructor(
    public val phraseId: PhraseId,
) {
    public companion object {
        /**
         * Creates a [UserSelection] from an explicit UI click [origin].
         *
         * @param origin UI event proof (such as `ClickEvent` from `:core:ui`).
         * @param phraseId Identifier of the phrase the user tapped.
         */
        @Suppress("UNUSED_PARAMETER")
        public fun from(origin: SelectionOrigin, phraseId: PhraseId): UserSelection = UserSelection(phraseId)
    }
}

/**
 * Proof of a second explicit user tap on the Medicine check screen (INV-02, section 13.7).
 */
public class UserTap internal constructor() {
    public companion object {
        /**
         * Creates a [UserTap] from an explicit UI click [origin] on the confirmation button.
         *
         * @param origin UI event proof (such as `ClickEvent` from `:core:ui`).
         */
        @Suppress("UNUSED_PARAMETER")
        public fun from(origin: SelectionOrigin): UserTap = UserTap()
    }
}

/**
 * Token required by `SpeechOutput.speak` to produce any audio output (INV-01).
 *
 * Can only be created by [SelectionAuthorizer] (for non-critical phrases) or [PendingSafetyConfirmation.confirm]
 * (for critical phrases after the Medicine check screen).
 *
 * @property phrase The phrase authorised to be spoken.
 * @property source Entry point that initiated the selection.
 * @property confirmedSafety True when the phrase passed the explicit Medicine check confirmation.
 */
public class SpeakAuthorization private constructor(
    public val phrase: Phrase,
    public val source: Source,
    public val confirmedSafety: Boolean,
) {
    internal companion object {
        fun create(phrase: Phrase, source: Source, confirmedSafety: Boolean): SpeakAuthorization =
            SpeakAuthorization(phrase = phrase, source = source, confirmedSafety = confirmedSafety)
    }
}

/**
 * Held state for a safety-critical phrase waiting for confirmation on the Medicine check screen (INV-02).
 *
 * @property phrase The critical phrase awaiting confirmation.
 * @property source Entry point that initiated the selection.
 */
public class PendingSafetyConfirmation private constructor(
    public val phrase: Phrase,
    public val source: Source,
) {
    /**
     * Upgrades this pending check into a [SpeakAuthorization] after the user taps "Yes, say it".
     *
     * @param tap Proof of the confirmation tap on the Medicine check screen.
     */
    @Suppress("UNUSED_PARAMETER")
    public fun confirm(tap: UserTap): SpeakAuthorization =
        SpeakAuthorization.create(phrase = phrase, source = source, confirmedSafety = true)

    internal companion object {
        fun create(phrase: Phrase, source: Source): PendingSafetyConfirmation =
            PendingSafetyConfirmation(phrase = phrase, source = source)
    }
}

/** Outcome of [SelectionAuthorizer.authorize]. */
public sealed interface AuthorizationResult {
    /**
     * Phrase is non-critical and may be spoken immediately.
     *
     * @property authorization Token to pass to `SpeechOutput.speak`.
     */
    public data class Authorized(
        val authorization: SpeakAuthorization,
    ) : AuthorizationResult

    /**
     * Phrase is safety-critical and must pass the Medicine check screen before speaking (INV-02).
     *
     * @property pending Confirmation handle that upgrades to [SpeakAuthorization] only on [UserTap].
     */
    public data class NeedsSafetyConfirmation(
        val pending: PendingSafetyConfirmation,
    ) : AuthorizationResult
}

/**
 * Enforces INV-01 and INV-02 by controlling every path to [SpeakAuthorization] (section 13.7).
 *
 * A non-critical phrase selected by the user is authorised immediately. A safety-critical phrase (medicine, pain, or
 * emergency) always returns [AuthorizationResult.NeedsSafetyConfirmation] regardless of [Source].
 */
public class SelectionAuthorizer {
    /**
     * Evaluates a [selection] for [phrase] coming from [source].
     *
     * @param selection Explicit user selection of the phrase.
     * @param phrase Full phrase record whose id must match [selection].
     * @param source Entry point where the selection happened.
     * @return [AuthorizationResult.NeedsSafetyConfirmation] if [phrase] is critical, otherwise
     *   [AuthorizationResult.Authorized].
     */
    public fun authorize(
        selection: UserSelection,
        phrase: Phrase,
        source: Source,
    ): AuthorizationResult {
        require(selection.phraseId == phrase.id) {
            "Selection phrase ${selection.phraseId.value} does not match ${phrase.id.value}"
        }
        return if (phrase.critical) {
            AuthorizationResult.NeedsSafetyConfirmation(PendingSafetyConfirmation.create(phrase, source))
        } else {
            AuthorizationResult.Authorized(SpeakAuthorization.create(phrase, source, confirmedSafety = false))
        }
    }
}
