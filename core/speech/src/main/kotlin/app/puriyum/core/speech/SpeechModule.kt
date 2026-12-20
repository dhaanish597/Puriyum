package app.puriyum.core.speech

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Binds `:core:speech` public interfaces to their Android implementations.
 *
 * Host callbacks [FamilyVoiceResolver], [SpeechSettingsProvider], and [SpeechHistoryRecorder]
 * are intentionally left unbound here so `:app` can wire them to `:core:data` without colliding
 * Hilt bindings. Internal collaborators (`TtsEngine`, `AudioFocusController`) are intentionally
 * not bound so nothing outside `:core:speech` can bypass [SpeechOutput] (INV-01).
 */
@Module
@InstallIn(SingletonComponent::class)
public abstract class SpeechModule {
    /** Binds [SpeechOutput] to [AndroidSpeechOutput]. */
    @Binds
    @Singleton
    public abstract fun bindSpeechOutput(impl: AndroidSpeechOutput): SpeechOutput

    /** Binds [CaptionEngine] to [AndroidOnDeviceCaptionEngine]. */
    @Binds
    @Singleton
    public abstract fun bindCaptionEngine(impl: AndroidOnDeviceCaptionEngine): CaptionEngine
}
