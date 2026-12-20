package app.puriyum.feature.speak

import app.puriyum.core.data.usecase.LearnConfirmedResult
import app.puriyum.core.data.usecase.PendingUtterance
import app.puriyum.core.data.usecase.RecogniseOutcome
import app.puriyum.core.data.usecase.TeachInboxSaveResult
import app.puriyum.core.model.PhraseId

/** Thin seam over `RecogniseUtteranceUseCase` so ViewModels stay fast and unit-testable. */
public fun interface SpeakUtteranceRecognizer {
    /** Recognises one mono 16 kHz utterance in `[-1, 1]`. */
    public suspend fun recognise(samples: FloatArray): RecogniseOutcome
}

/** Thin seam over `LearnFromConfirmedUseCase.confirm` for deterministic ViewModel testing. */
public fun interface ConfirmedUtteranceLearner {
    /** Stores a confirmed utterance as a `CONFIRMED_USE` take for [phraseId]. */
    public suspend fun confirm(
        utteranceId: String,
        phraseId: PhraseId,
    ): LearnConfirmedResult
}

/** Thin seam over `LearnFromConfirmedUseCase.saveToTeachInbox` for deterministic ViewModel testing. */
public fun interface TeachInboxSaver {
    /** Saves a rejected utterance into the encrypted teach inbox. */
    public suspend fun saveToTeachInbox(utteranceId: String): TeachInboxSaveResult
}

/** Thin seam over `PendingUtteranceStore` for reading or discarding pending utterances in memory. */
public interface UtteranceLookup {
    /** Returns the pending utterance for [utteranceId], or null if missing or expired. */
    public fun get(utteranceId: String): PendingUtterance?

    /** Removes the pending utterance for [utteranceId] from memory without persisting it. */
    public fun discard(utteranceId: String)
}
