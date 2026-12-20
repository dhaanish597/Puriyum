package app.puriyum.feature.speak

import app.puriyum.core.data.usecase.LearnFromConfirmedUseCase
import app.puriyum.core.data.usecase.PendingUtterance
import app.puriyum.core.data.usecase.PendingUtteranceStore
import app.puriyum.core.data.usecase.RecogniseUtteranceUseCase
import app.puriyum.core.recognition.SelectionAuthorizer
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Hilt bindings connecting Speak feature seams to real `:core:data` and `:core:recognition` collaborators. */
@Module
@InstallIn(SingletonComponent::class)
internal object SpeakModule {
    @Provides
    fun provideSpeakUtteranceRecognizer(useCase: RecogniseUtteranceUseCase): SpeakUtteranceRecognizer =
        SpeakUtteranceRecognizer { samples -> useCase(samples) }

    @Provides
    fun provideConfirmedUtteranceLearner(useCase: LearnFromConfirmedUseCase): ConfirmedUtteranceLearner =
        ConfirmedUtteranceLearner { utteranceId, phraseId -> useCase.confirm(utteranceId, phraseId) }

    @Provides
    fun provideTeachInboxSaver(useCase: LearnFromConfirmedUseCase): TeachInboxSaver =
        TeachInboxSaver { utteranceId -> useCase.saveToTeachInbox(utteranceId) }

    @Provides
    fun provideUtteranceLookup(store: PendingUtteranceStore): UtteranceLookup =
        object : UtteranceLookup {
            override fun get(utteranceId: String): PendingUtterance? = store.get(utteranceId)

            override fun discard(utteranceId: String) {
                store.remove(utteranceId)
            }
        }

    @Provides
    @Singleton
    fun provideSelectionAuthorizer(): SelectionAuthorizer = SelectionAuthorizer()
}
