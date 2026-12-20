package app.puriyum.core.data.usecase

import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.recognition.RecognitionConfig
import app.puriyum.core.recognition.SpeakAuthorization
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

class RecogniseUtteranceUseCaseTest {
    private val fastConfig = RecognitionConfig(headMaxEpochs = 5, augmentPerTake = 2)

    @Test
    fun returnsNoModelWhenNoneIsActive() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val store = PendingUtteranceStore()
            val useCase =
                RecogniseUtteranceUseCase(
                    voiceModelRepository = FakeVoiceModelRepository(),
                    takeRepository = FakeTakeRepository(),
                    encoderProvider = FakeEncoderProvider(encoder = null),
                    pendingUtteranceStore = store,
                    timeSource = TimeSource { 1_000L },
                    ioDispatcher = dispatcher,
                    config = fastConfig,
                    featureVersion = CURRENT_FEATURE_VERSION,
                )

            val outcome = useCase(toneSignal(400f, durationMs = 500))
            assertThat(outcome).isEqualTo(RecogniseOutcome.NoModel)
            assertThat(store.size()).isEqualTo(0)
        }

    @Test
    fun returnsTooShortForSilenceWithoutStoringPendingUtterance() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val models = FakeVoiceModelRepository()
            val takes = FakeTakeRepository()
            val phrases = FakePhraseRepository(listOf(samplePhrase("water"), samplePhrase("pain")))
            takes.seedTake("w1", "water", toneWav(300f))
            takes.seedTake("w2", "water", toneWav(310f))
            takes.seedTake("p1", "pain", toneWav(1_100f))
            takes.seedTake("p2", "pain", toneWav(1_120f))
            trainModel(phrases, takes, models, dispatcher)

            val store = PendingUtteranceStore()
            val useCase =
                RecogniseUtteranceUseCase(
                    voiceModelRepository = models,
                    takeRepository = takes,
                    encoderProvider = FakeEncoderProvider(encoder = null),
                    pendingUtteranceStore = store,
                    timeSource = TimeSource { 2_000L },
                    ioDispatcher = dispatcher,
                    config = fastConfig,
                    featureVersion = CURRENT_FEATURE_VERSION,
                )

            val outcome = useCase(FloatArray(16_000))
            assertThat(outcome).isEqualTo(RecogniseOutcome.TooShort)
            assertThat(store.size()).isEqualTo(0)
        }

    @Test
    fun recognizesUtteranceStoresPendingAndRefreshesCacheOnVersionChange() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val models = FakeVoiceModelRepository()
            val takes = FakeTakeRepository()
            val phrases = FakePhraseRepository(listOf(samplePhrase("water"), samplePhrase("pain")))
            seedFourTakes(takes)
            trainModel(phrases, takes, models, dispatcher)
            takes.getFeaturesCalls = 0

            val store = PendingUtteranceStore()
            val useCase =
                RecogniseUtteranceUseCase(
                    voiceModelRepository = models,
                    takeRepository = takes,
                    encoderProvider = FakeEncoderProvider(encoder = null),
                    pendingUtteranceStore = store,
                    timeSource = TimeSource { 3_000L },
                    ioDispatcher = dispatcher,
                    config = fastConfig,
                    featureVersion = CURRENT_FEATURE_VERSION,
                )

            val utterance = (useCase(paddedToneSignal(305f)) as RecogniseOutcome.Recognized).utterance
            assertThat(store.get(utterance.id)).isEqualTo(utterance)
            assertThat(utterance.wav).isNotEmpty()
            assertThat(utterance.durationMs).isGreaterThan(0)
            assertThat(utterance.modelVersion).isEqualTo(1)
            assertThat(utterance.encoderId).isEqualTo(MFCC_ONLY_ENCODER_ID)

            assertCacheReuseAndReload(useCase, phrases, takes, models, store, dispatcher)
        }

    private suspend fun assertCacheReuseAndReload(
        useCase: RecogniseUtteranceUseCase,
        phrases: FakePhraseRepository,
        takes: FakeTakeRepository,
        models: FakeVoiceModelRepository,
        store: PendingUtteranceStore,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher,
    ) {
        val callsAfterFirstLoad = takes.getFeaturesCalls
        assertThat(callsAfterFirstLoad).isEqualTo(4)
        assertThat(useCase(paddedToneSignal(305f))).isInstanceOf(RecogniseOutcome.Recognized::class.java)
        assertThat(takes.getFeaturesCalls).isEqualTo(callsAfterFirstLoad)

        trainModel(phrases, takes, models, dispatcher)
        val callsBeforeReload = takes.getFeaturesCalls
        val second = useCase(paddedToneSignal(1_110f)) as RecogniseOutcome.Recognized
        assertThat(second.utterance.modelVersion).isEqualTo(2)
        assertThat(takes.getFeaturesCalls).isGreaterThan(callsBeforeReload)
        assertThat(store.size()).isEqualTo(3)

        val callsBeforeClear = takes.getFeaturesCalls
        useCase.clearCache()
        assertThat(useCase(paddedToneSignal(305f))).isInstanceOf(RecogniseOutcome.Recognized::class.java)
        assertThat(takes.getFeaturesCalls).isGreaterThan(callsBeforeClear)
    }

    private fun seedFourTakes(takes: FakeTakeRepository) {
        takes.seedTake("w1", "water", toneWav(300f))
        takes.seedTake("w2", "water", toneWav(310f))
        takes.seedTake("p1", "pain", toneWav(1_100f))
        takes.seedTake("p2", "pain", toneWav(1_120f))
    }

    @Test
    fun recogniseOutcomeAndPendingUtteranceNeverExposeSpeakAuthorization() {
        val types =
            listOf(
                RecogniseOutcome::class.java,
                RecogniseOutcome.NoModel::class.java,
                RecogniseOutcome.TooShort::class.java,
                RecogniseOutcome.Recognized::class.java,
                PendingUtterance::class.java,
            )
        types.forEach { clazz ->
            clazz.declaredFields.forEach { field ->
                assertThat(field.type).isNotEqualTo(SpeakAuthorization::class.java)
            }
            clazz.declaredMethods.forEach { method ->
                assertThat(method.returnType).isNotEqualTo(SpeakAuthorization::class.java)
            }
        }
    }

    private suspend fun trainModel(
        phrases: FakePhraseRepository,
        takes: FakeTakeRepository,
        models: FakeVoiceModelRepository,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher,
    ) {
        TrainVoiceModelUseCase(
            phraseRepository = phrases,
            takeRepository = takes,
            voiceModelRepository = models,
            encoderProvider = FakeEncoderProvider(encoder = null),
            timeSource = TimeSource { 1_000L },
            ioDispatcher = dispatcher,
            config = fastConfig,
            featureVersion = CURRENT_FEATURE_VERSION,
        ).execute().toList()
    }
}
