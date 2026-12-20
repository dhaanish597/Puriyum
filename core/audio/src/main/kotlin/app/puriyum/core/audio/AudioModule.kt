package app.puriyum.core.audio

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Binds the audio interfaces to their Android implementations. */
@Module
@InstallIn(SingletonComponent::class)
public abstract class AudioModule {
    /** Binds [AudioCapture]. */
    @Binds
    @Singleton
    public abstract fun bindAudioCapture(impl: AndroidAudioCapture): AudioCapture

    /** Binds [AudioPlayer]. */
    @Binds
    @Singleton
    public abstract fun bindAudioPlayer(impl: AndroidAudioPlayer): AudioPlayer
}
