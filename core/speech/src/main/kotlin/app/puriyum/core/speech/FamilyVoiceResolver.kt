package app.puriyum.core.speech

import app.puriyum.core.model.PhraseId

/**
 * Resolves a decrypted mono PCM16 16 kHz family voice clip for a phrase.
 *
 * `:core:speech` has no dependency on `:core:data`; `:app` implements this interface by looking up
 * the phrase's encrypted family voice file and decrypting it. Returning null tells [SpeechOutput]
 * to fall back to text-to-speech.
 */
public fun interface FamilyVoiceResolver {
    /**
     * Loads the decrypted family voice samples for [phraseId], or null if unavailable.
     *
     * @param phraseId Identifier of the phrase to play.
     * @return Mono PCM16 samples at 16 kHz, or null to fall back to TTS.
     */
    public suspend fun loadPcm(phraseId: PhraseId): ShortArray?
}
