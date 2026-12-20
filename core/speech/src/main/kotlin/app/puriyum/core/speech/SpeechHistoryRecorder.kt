package app.puriyum.core.speech

import app.puriyum.core.recognition.SpeakAuthorization

/**
 * Records a history entry whenever [SpeechOutput.speak] speaks a phrase (source of truth section 15).
 *
 * `:core:speech` does not depend on `:core:data`; `:app` provides the implementation backed by Room.
 */
public fun interface SpeechHistoryRecorder {
    /**
     * Persists that [authorization] was spoken.
     *
     * @param authorization The user-authorized speak token.
     * @param usedFamilyVoice True when a family voice clip was played instead of TTS.
     */
    public suspend fun recordSpoken(
        authorization: SpeakAuthorization,
        usedFamilyVoice: Boolean,
    )
}
