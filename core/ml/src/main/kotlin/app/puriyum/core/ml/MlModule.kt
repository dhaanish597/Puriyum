package app.puriyum.core.ml

import android.os.SystemClock
import app.puriyum.core.recognition.EmbeddingPooling
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt bindings for `:core:ml`.
 *
 * Binds [AcceleratorCache] to [InMemoryAcceleratorCache] by default; `:app` can replace this binding
 * with a DataStore-backed implementation when wiring persistent settings.
 */
@Module
@InstallIn(SingletonComponent::class)
public abstract class MlModule {
    /** Binds the default in-memory [AcceleratorCache]. */
    @Binds
    @Singleton
    public abstract fun bindAcceleratorCache(impl: InMemoryAcceleratorCache): AcceleratorCache

    /** Provides concrete `:core:ml` singletons. */
    public companion object {
        /** Provides immutable ML configuration constants. */
        @Provides
        @Singleton
        public fun provideMlConfig(): MlConfig = MlConfig()

        /** Provides the [EmbeddingPooling] helper used by [WhisperEncoder]. */
        @Provides
        @Singleton
        public fun provideEmbeddingPooling(): EmbeddingPooling = EmbeddingPooling()

        /** Provides the thread-safe ring buffer of stage latencies for the OnDeviceAi panel. */
        @Provides
        @Singleton
        public fun provideLatencyRingBuffer(config: MlConfig): LatencyRingBuffer =
            LatencyRingBuffer(config.latencyBufferCapacity)

        /** Provides [AcceleratorSelector] timed with `SystemClock.elapsedRealtimeNanos()`. */
        @Provides
        @Singleton
        public fun provideAcceleratorSelector(
            config: MlConfig,
            cache: AcceleratorCache,
        ): AcceleratorSelector =
            AcceleratorSelector(
                config = config,
                cache = cache,
                nanoClock = SystemClock::elapsedRealtimeNanos,
            )
    }
}
