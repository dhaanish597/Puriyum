package app.puriyum.feature.speak

import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.Source
import app.puriyum.core.recognition.PendingSafetyConfirmation
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Snapshot of a safety-critical phrase staged for the Medicine check screen (INV-02).
 *
 * @property confirmation Pending authorization handle that can only be upgraded with a UI `UserTap`.
 * @property utteranceId Optional in-memory utterance id to save as a `CONFIRMED_USE` take only after Yes is tapped.
 */
public class StagedSafetyCheck(
    public val confirmation: PendingSafetyConfirmation,
    public val utteranceId: String? = null,
)

/**
 * Process-scoped holder transferring a [PendingSafetyConfirmation] from Speak, DidYouMean, or Board
 * into the Medicine check route (INV-02).
 *
 * Thread-safe and strictly in-memory: never writes audio or phrase text to disk.
 */
@Singleton
public class PendingSafetyHolder
    @Inject
    constructor() {
        private val lock = Any()
        private var current: StagedSafetyCheck? = null

        /** Stages [pending] with an optional [utteranceId] for the next Medicine check destination. */
        public fun stage(
            pending: PendingSafetyConfirmation,
            utteranceId: String? = null,
        ) {
            synchronized(lock) {
                current = StagedSafetyCheck(confirmation = pending, utteranceId = utteranceId)
            }
        }

        /** Returns the staged check if it matches [phraseId] and [source], leaving it staged. */
        public fun peek(
            phraseId: PhraseId,
            source: Source,
        ): StagedSafetyCheck? =
            synchronized(lock) {
                current?.takeIf { it.confirmation.phrase.id == phraseId && it.confirmation.source == source }
            }

        /** Removes and returns the staged check if it matches [phraseId] and [source]. */
        public fun consume(
            phraseId: PhraseId,
            source: Source,
        ): StagedSafetyCheck? =
            synchronized(lock) {
                val match =
                    current?.takeIf { it.confirmation.phrase.id == phraseId && it.confirmation.source == source }
                if (match != null) {
                    current = null
                }
                match
            }

        /** Clears any staged confirmation (for example on Back, No, or data wipe). */
        public fun clear() {
            synchronized(lock) {
                current = null
            }
        }
    }
