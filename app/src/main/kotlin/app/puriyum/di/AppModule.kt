package app.puriyum.di

import android.content.Context
import androidx.work.WorkManager
import app.puriyum.core.audio.AudioCapture
import app.puriyum.core.data.files.EncryptedFileStore
import app.puriyum.core.data.files.FileStoreResult
import app.puriyum.core.data.files.StoreDirectory
import app.puriyum.core.data.repo.HistoryRepository
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.data.usecase.EncoderProvider
import app.puriyum.core.data.usecase.LearnFromConfirmedUseCase
import app.puriyum.core.data.usecase.PendingUtteranceStore
import app.puriyum.core.data.usecase.RecogniseUtteranceUseCase
import app.puriyum.core.data.wipe.WipeHook
import app.puriyum.core.dsp.Wav
import app.puriyum.core.dsp.WavReadResult
import app.puriyum.core.model.HistoryEvent
import app.puriyum.core.model.Outcome
import app.puriyum.core.model.Source
import app.puriyum.core.recognition.SpeakAuthorization
import app.puriyum.core.speech.CaptionEngine
import app.puriyum.core.speech.FamilyVoiceResolver
import app.puriyum.core.speech.SpeechHistoryRecorder
import app.puriyum.core.speech.SpeechOutput
import app.puriyum.core.speech.SpeechSettings
import app.puriyum.core.speech.SpeechSettingsProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * App-level Hilt bindings connecting feature and core modules that do not depend on each other.
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class AppModule {
    @Binds
    @Singleton
    abstract fun bindEncoderProvider(impl: AppEncoderProvider): EncoderProvider

    @Binds
    @Singleton
    abstract fun bindWipeHook(impl: AppWipeHook): WipeHook

    companion object {
        @Provides
        @Singleton
        fun provideFamilyVoiceResolver(
            phraseRepository: PhraseRepository,
            encryptedFileStore: EncryptedFileStore,
        ): FamilyVoiceResolver =
            FamilyVoiceResolver { phraseId ->
                val fileName = phraseRepository.familyVoiceFile(phraseId)
                if (fileName.isNullOrBlank()) {
                    null
                } else {
                    when (val file = encryptedFileStore.read(StoreDirectory.FAMILY, fileName)) {
                        is FileStoreResult.Ok -> (Wav.read(file.value) as? WavReadResult.Success)?.samples
                        is FileStoreResult.Failed -> null
                    }
                }
            }

        @Provides
        @Singleton
        fun provideSpeechSettingsProvider(
            settingsRepository: SettingsRepository,
        ): SpeechSettingsProvider =
            SpeechSettingsProvider {
                val settings = settingsRepository.settings.first()
                SpeechSettings(
                    voiceOutput = settings.voiceOutput,
                    speechRate = settings.speechRate,
                    uiLanguage = settings.uiLanguage,
                )
            }

        @Provides
        @Singleton
        fun provideSpeechHistoryRecorder(
            historyRepository: HistoryRepository,
            timeSource: TimeSource,
        ): SpeechHistoryRecorder =
            SpeechHistoryRecorder { authorization, _ ->
                historyRepository.record(
                    HistoryEvent(
                        id = UUID.randomUUID().toString(),
                        at = timeSource.nowMillis(),
                        phraseId = authorization.phrase.id,
                        outcome = outcomeFor(authorization),
                        source = authorization.source,
                        candidates = emptyList(),
                        latencyMs = null,
                    ),
                )
            }

        private fun outcomeFor(authorization: SpeakAuthorization): Outcome =
            when {
                authorization.confirmedSafety -> Outcome.CONFIRMED
                authorization.source == Source.BOARD -> Outcome.BOARD
                authorization.source == Source.QUICK_REPLY -> Outcome.QUICK_REPLY
                else -> Outcome.SPOKEN
            }
    }
}

/** Coordinates audio, speech, captions, caches, and background work shutdown during a full wipe (INV-06). */
@Singleton
internal class AppWipeHook
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val audioCapture: AudioCapture,
        private val speechOutput: SpeechOutput,
        private val captionEngine: CaptionEngine,
        private val pendingUtteranceStore: PendingUtteranceStore,
        private val recogniseUtteranceUseCase: RecogniseUtteranceUseCase,
        private val learnFromConfirmedUseCase: LearnFromConfirmedUseCase,
        private val encoderProvider: AppEncoderProvider,
    ) : WipeHook {
        override suspend fun stopAudioAndSpeech() {
            audioCapture.stop()
            speechOutput.stop()
            captionEngine.stop()
            pendingUtteranceStore.clear()
            recogniseUtteranceUseCase.clearCache()
            learnFromConfirmedUseCase.resetRetrainCounter()
            encoderProvider.reset()
        }

        override suspend fun cancelBackgroundWork() {
            try {
                WorkManager.getInstance(context).cancelAllWork()
            } catch (_: IllegalStateException) {
                // WorkManager may not be initialized in unit or instrumentation test environments.
            }
        }
    }
