package app.puriyum.core.speech

import app.puriyum.core.recognition.SpeakAuthorization
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Sole audio output boundary for Puriyum (INV-01, source of truth section 15).
 *
 * [speak] accepts only a [SpeakAuthorization] created by user selection (and Medicine check
 * confirmation for critical phrases). Raw text, phrases, and recognition candidates cannot be
 * passed directly.
 */
public interface SpeechOutput {
    /** Current availability of the text-to-speech engine. */
    public val ttsStatus: StateFlow<TtsStatus>

    /**
     * Speaks the phrase carried by [authorization] using family voice when available and preferred,
     * otherwise text-to-speech.
     *
     * Cancelling collection stops active audio output.
     */
    public fun speak(authorization: SpeakAuthorization): Flow<SpeechEvent>

    /** Stops any active family voice playback or text-to-speech utterance immediately. */
    public fun stop()

    /** Initializes the text-to-speech engine ahead of first use (for app startup). */
    public fun warmUp()
}
