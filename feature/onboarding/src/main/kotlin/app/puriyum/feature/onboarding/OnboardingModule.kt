package app.puriyum.feature.onboarding

import android.content.Context
import android.provider.Settings
import app.puriyum.core.data.seed.SeedPackLoader
import app.puriyum.core.data.usecase.LearnFromConfirmedUseCase
import app.puriyum.core.data.usecase.RecogniseUtteranceUseCase
import app.puriyum.core.data.usecase.TrainVoiceModelUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent

/** Hilt bindings connecting onboarding seams to real `:core:data` and Android services. */
@Module
@InstallIn(SingletonComponent::class)
internal object OnboardingModule {
    @Provides
    fun provideSeedPackSource(
        @ApplicationContext context: Context,
        loader: SeedPackLoader,
    ): SeedPackSource = SeedPackSource { loader.load(context) }

    @Provides
    fun provideAirplaneModeStatus(
        @ApplicationContext context: Context,
    ): AirplaneModeStatus =
        AirplaneModeStatus {
            Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
        }

    @Provides
    fun provideVoiceModelTrainer(useCase: TrainVoiceModelUseCase): VoiceModelTrainer =
        VoiceModelTrainer { useCase.execute() }

    @Provides
    fun provideUtteranceRecognizer(useCase: RecogniseUtteranceUseCase): UtteranceRecognizer =
        UtteranceRecognizer { samples -> useCase(samples) }

    @Provides
    fun provideConfirmedSampleLearner(useCase: LearnFromConfirmedUseCase): ConfirmedSampleLearner =
        ConfirmedSampleLearner { utteranceId, phraseId -> useCase.confirm(utteranceId, phraseId) }
}
