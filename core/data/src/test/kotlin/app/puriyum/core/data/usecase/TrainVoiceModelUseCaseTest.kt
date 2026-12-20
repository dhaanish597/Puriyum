package app.puriyum.core.data.usecase

import app.puriyum.core.data.repo.NewVoiceModel
import app.puriyum.core.data.repo.TakeFeatures
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.dsp.Mfcc
import app.puriyum.core.dsp.Normaliser
import app.puriyum.core.dsp.Wav
import app.puriyum.core.model.ExecutionProvider
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseQuality
import app.puriyum.core.model.PhraseQualityStatus
import app.puriyum.core.model.TakeId
import app.puriyum.core.model.WeakReason
import app.puriyum.core.recognition.RecognitionConfig
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

class TrainVoiceModelUseCaseTest {
    private val fastConfig = RecognitionConfig(headMaxEpochs = 5, augmentPerTake = 2)

    @Test
    fun mfccOnlyPathEmitsOrderedStagesAndPersistsModelAndQuality() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val phrases =
                FakePhraseRepository(
                    listOf(samplePhrase("water"), samplePhrase("pain", critical = true), samplePhrase("help")),
                )
            val takes = FakeTakeRepository()
            takes.seedTake("w1", "water", toneWav(300f))
            takes.seedTake("w2", "water", toneWav(310f))
            takes.seedTake("p1", "pain", toneWav(900f))
            takes.seedTake("p2", "pain", toneWav(910f))
            val qualities = FakePhraseQualityRepository()
            val models = FakeVoiceModelRepository(qualities)
            val useCase =
                TrainVoiceModelUseCase(
                    phraseRepository = phrases,
                    takeRepository = takes,
                    voiceModelRepository = models,
                    encoderProvider = FakeEncoderProvider(encoder = null),
                    timeSource = TimeSource { 1_000L },
                    ioDispatcher = dispatcher,
                    config = fastConfig,
                    featureVersion = CURRENT_FEATURE_VERSION,
                )

            val events = useCase.execute().toList()
            val progress = events.filterIsInstance<TrainingEvent.Progress>().map { it.progress }
            val completed = events.filterIsInstance<TrainingEvent.Completed>().single().outcome

            assertMfccOnlySuccess(completed, models, qualities, takes)
            assertStageOrderAndMonotonicity(progress)
        }

    private suspend fun assertMfccOnlySuccess(
        completed: TrainingOutcome,
        models: FakeVoiceModelRepository,
        qualities: FakePhraseQualityRepository,
        takes: FakeTakeRepository,
    ) {
        val success = completed as TrainingOutcome.Success
        assertThat(success.modelVersion).isEqualTo(1)
        assertThat(success.metrics.encoderId).isEqualTo(MFCC_ONLY_ENCODER_ID)
        assertThat(success.metrics.isAccelerated).isFalse()
        assertThat(success.metrics.acceleratorProvider).isEqualTo(ExecutionProvider.NONE.name)

        val active = models.getActive()
        assertThat(active?.headWeights).isEmpty()
        assertThat(active?.headBias).isEmpty()
        val calibration = ModelJsonCodec.decodeCalibration(active?.calibration.orEmpty())
        assertThat(calibration?.mfccOnly).isTrue()
        assertThat(calibration?.dOovMfcc).isNotNull()
        assertThat(takes.putFeaturesCalls).isEqualTo(4)

        val storedQualities = qualities.current()
        assertThat(storedQualities).hasSize(3)
        assertThat(storedQualities.first { it.phraseId == PhraseId("help") }.reason)
            .isEqualTo(WeakReason.TooFewTakes)
        val painQuality = storedQualities.first { it.phraseId == PhraseId("pain") }
        assertThat(painQuality.status).isEqualTo(PhraseQualityStatus.WEAK)
        assertThat(painQuality.reason).isEqualTo(WeakReason.TooFewTakes)
    }

    @Test
    fun neuralPathTrainsHeadAndReportsAcceleratorFromEncoder() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val phrases = FakePhraseRepository(listOf(samplePhrase("water"), samplePhrase("food")))
            val takes = FakeTakeRepository()
            takes.seedTake("w1", "water", toneWav(300f))
            takes.seedTake("w2", "water", toneWav(310f))
            takes.seedTake("f1", "food", toneWav(1_200f))
            takes.seedTake("f2", "food", toneWav(1_220f))
            val qualities = FakePhraseQualityRepository()
            val models = FakeVoiceModelRepository(qualities)
            val encoder = FakeNeuralEncoder(id = "whisper-qnn", dim = 8, provider = ExecutionProvider.QNN_HTP)
            val useCase =
                TrainVoiceModelUseCase(
                    phraseRepository = phrases,
                    takeRepository = takes,
                    voiceModelRepository = models,
                    encoderProvider = FakeEncoderProvider(encoder),
                    timeSource = TimeSource { 2_000L },
                    ioDispatcher = dispatcher,
                    config = fastConfig,
                    featureVersion = CURRENT_FEATURE_VERSION,
                )

            val events = useCase.execute().toList()
            val completed = events.filterIsInstance<TrainingEvent.Completed>().single().outcome
            val success = completed as TrainingOutcome.Success

            assertThat(success.metrics.encoderId).isEqualTo("whisper-qnn")
            assertThat(success.metrics.isAccelerated).isTrue()
            assertThat(success.metrics.acceleratorProvider).isEqualTo(ExecutionProvider.QNN_HTP.name)
            assertThat(encoder.encodeCalls).isEqualTo(4)

            val active = models.getActive()
            assertThat(active?.headWeights).isNotEmpty()
            assertThat(active?.headBias).hasLength(2)
            assertThat(qualities.current().all { it.modelVersion == success.modelVersion }).isTrue()
        }

    @Test
    fun skipsCachedFeaturesMatchingVersionAndEncoder() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val phrases = FakePhraseRepository(listOf(samplePhrase("water"), samplePhrase("food")))
            val takes = FakeTakeRepository()
            val encoder = FakeNeuralEncoder(id = "whisper-cached", dim = 4, provider = ExecutionProvider.XNNPACK)
            val wavW1 = toneWav(300f)
            val cachedFeatures = buildNeuralTakeFeatures(encoder.info.id, wavW1, dim = 4)
            takes.seedTake("w1", "water", wavW1, initialFeatures = cachedFeatures)
            takes.seedTake("w2", "water", toneWav(320f))
            takes.seedTake("f1", "food", toneWav(1_000f))
            takes.seedTake("f2", "food", toneWav(1_050f))
            val qualities = FakePhraseQualityRepository()
            val models = FakeVoiceModelRepository(qualities)
            val useCase =
                TrainVoiceModelUseCase(
                    phraseRepository = phrases,
                    takeRepository = takes,
                    voiceModelRepository = models,
                    encoderProvider = FakeEncoderProvider(encoder),
                    timeSource = TimeSource { 3_000L },
                    ioDispatcher = dispatcher,
                    config = fastConfig,
                    featureVersion = CURRENT_FEATURE_VERSION,
                )

            val events = useCase.execute().toList()
            val completed = events.filterIsInstance<TrainingEvent.Completed>().single().outcome

            assertThat(completed).isInstanceOf(TrainingOutcome.Success::class.java)
            assertThat(encoder.encodeCalls).isEqualTo(3)
            assertThat(takes.readAudioCalls).isEqualTo(3)
            assertThat(takes.putFeaturesCalls).isEqualTo(3)
        }

    @Test
    fun keepsPreviousActiveModelOnFailure() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val phrases = FakePhraseRepository(listOf(samplePhrase("water"), samplePhrase("food")))
            val takes = seedFourTakes()
            takes.readFailureIds = setOf(TakeId("f2"))
            val models = FakeVoiceModelRepository()
            val previousVersion = seedPreviousModel(models)
            val useCase =
                TrainVoiceModelUseCase(
                    phraseRepository = phrases,
                    takeRepository = takes,
                    voiceModelRepository = models,
                    encoderProvider = FakeEncoderProvider(encoder = null),
                    timeSource = TimeSource { 4_000L },
                    ioDispatcher = dispatcher,
                    config = fastConfig,
                    featureVersion = CURRENT_FEATURE_VERSION,
                )

            val completed =
                useCase
                    .execute()
                    .toList()
                    .filterIsInstance<TrainingEvent.Completed>()
                    .single()
                    .outcome

            assertThat(completed).isInstanceOf(TrainingOutcome.Failed::class.java)
            val failed = completed as TrainingOutcome.Failed
            assertThat(failed.reason).isInstanceOf(TrainingError.AudioReadFailed::class.java)
            assertThat(models.getActive()?.version).isEqualTo(previousVersion)
            assertThat(models.versions()).containsExactly(previousVersion)
        }

    private fun seedFourTakes(): FakeTakeRepository =
        FakeTakeRepository().apply {
            seedTake("w1", "water", toneWav(300f))
            seedTake("w2", "water", toneWav(320f))
            seedTake("f1", "food", toneWav(1_000f))
            seedTake("f2", "food", toneWav(1_050f))
        }

    private suspend fun seedPreviousModel(models: FakeVoiceModelRepository): Int =
        models.insertNewVersion(
            NewVoiceModel(
                encoderId = MFCC_ONLY_ENCODER_ID,
                phraseOrder = listOf("water", "food"),
                headWeights = FloatArray(0),
                headBias = FloatArray(0),
                calibration = "{}",
                metrics = "{}",
            ),
        )

    @Test
    fun returnsNotEnoughPhrasesWhenFewerThanTwoPhrasesHaveTakes() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val phrases = FakePhraseRepository(listOf(samplePhrase("water"), samplePhrase("food")))
            val takes = FakeTakeRepository()
            takes.seedTake("w1", "water", toneWav(300f))
            takes.seedTake("w2", "water", toneWav(310f))
            val useCase =
                TrainVoiceModelUseCase(
                    phraseRepository = phrases,
                    takeRepository = takes,
                    voiceModelRepository = FakeVoiceModelRepository(),
                    encoderProvider = FakeEncoderProvider(encoder = null),
                    timeSource = TimeSource { 5_000L },
                    ioDispatcher = dispatcher,
                    config = fastConfig,
                    featureVersion = CURRENT_FEATURE_VERSION,
                )

            val completed =
                useCase
                    .execute()
                    .toList()
                    .filterIsInstance<TrainingEvent.Completed>()
                    .single()
                    .outcome
            assertThat(completed).isEqualTo(TrainingOutcome.NotEnoughPhrases)
        }

    @Test
    fun failOnInsertKeepsPreviousModelAndQualityUnchanged() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val phrases = FakePhraseRepository(listOf(samplePhrase("water"), samplePhrase("food")))
            val takes = seedFourTakes()
            val qualities = FakePhraseQualityRepository()
            val models = FakeVoiceModelRepository(qualities)
            val previousVersion = seedPreviousModel(models)
            val previousQuality =
                listOf(
                    PhraseQuality(PhraseId("water"), previousVersion, PhraseQualityStatus.GOOD, null),
                    PhraseQuality(PhraseId("food"), previousVersion, PhraseQualityStatus.WEAK, WeakReason.LowMargin),
                )
            qualities.replaceAll(previousQuality)
            models.failOnInsert = true

            val useCase =
                TrainVoiceModelUseCase(
                    phraseRepository = phrases,
                    takeRepository = takes,
                    voiceModelRepository = models,
                    encoderProvider = FakeEncoderProvider(encoder = null),
                    timeSource = TimeSource { 6_000L },
                    ioDispatcher = dispatcher,
                    config = fastConfig,
                    featureVersion = CURRENT_FEATURE_VERSION,
                )

            val completed =
                useCase
                    .execute()
                    .toList()
                    .filterIsInstance<TrainingEvent.Completed>()
                    .single()
                    .outcome

            assertThat(completed).isInstanceOf(TrainingOutcome.Failed::class.java)
            assertThat(models.getActive()?.version).isEqualTo(previousVersion)
            assertThat(qualities.current()).containsExactlyElementsIn(previousQuality)
        }

    @Test
    fun recomputesCorruptedEmptyMfccCacheRow() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val phrases = FakePhraseRepository(listOf(samplePhrase("water"), samplePhrase("food")))
            val takes = seedFourTakes()
            takes.putFeatures(TakeId("w1"), emptyMfccFeatures())
            takes.putFeaturesCalls = 0
            val useCase =
                TrainVoiceModelUseCase(
                    phraseRepository = phrases,
                    takeRepository = takes,
                    voiceModelRepository = FakeVoiceModelRepository(),
                    encoderProvider = FakeEncoderProvider(encoder = null),
                    timeSource = TimeSource { 7_000L },
                    ioDispatcher = dispatcher,
                    config = fastConfig,
                    featureVersion = CURRENT_FEATURE_VERSION,
                )

            val completed =
                useCase
                    .execute()
                    .toList()
                    .filterIsInstance<TrainingEvent.Completed>()
                    .single()
                    .outcome

            assertThat(completed).isInstanceOf(TrainingOutcome.Success::class.java)
            assertThat(takes.readAudioCalls).isEqualTo(4)
            assertThat(takes.putFeaturesCalls).isEqualTo(4)
            assertThat(takes.getFeatures(TakeId("w1"))?.mfcc).isNotEmpty()
        }

    private fun emptyMfccFeatures(): TakeFeatures =
        TakeFeatures(
            featureVersion = CURRENT_FEATURE_VERSION,
            encoderId = MFCC_ONLY_ENCODER_ID,
            mfcc = FloatArray(0),
            mfccFrames = 2,
            emb = FloatArray(0),
            embFrames = 0,
            embDim = 0,
            pooled = FloatArray(0),
        )

    @Test
    fun reportsNotAcceleratedWhenEncoderPresentButHeadCannotTrain() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val phrases = FakePhraseRepository(listOf(samplePhrase("water"), samplePhrase("food")))
            val takes = seedFourTakes()
            val encoder =
                FakeNeuralEncoder(id = "whisper-qnn", dim = 4, provider = ExecutionProvider.QNN_HTP).apply {
                    returnEmptyFrames = true
                }
            val models = FakeVoiceModelRepository()
            val useCase =
                TrainVoiceModelUseCase(
                    phraseRepository = phrases,
                    takeRepository = takes,
                    voiceModelRepository = models,
                    encoderProvider = FakeEncoderProvider(encoder),
                    timeSource = TimeSource { 8_000L },
                    ioDispatcher = dispatcher,
                    config = fastConfig,
                    featureVersion = CURRENT_FEATURE_VERSION,
                )

            val completed =
                useCase
                    .execute()
                    .toList()
                    .filterIsInstance<TrainingEvent.Completed>()
                    .single()
                    .outcome
            val success = completed as TrainingOutcome.Success

            assertThat(models.getActive()?.headWeights).isEmpty()
            assertThat(success.metrics.isAccelerated).isFalse()
            assertThat(success.metrics.acceleratorProvider).isEqualTo(ExecutionProvider.NONE.name)
            assertThat(success.metrics.encoderId).isEqualTo(MFCC_ONLY_ENCODER_ID)
        }

    private fun buildNeuralTakeFeatures(
        encoderId: String,
        wav: ByteArray,
        dim: Int,
    ): TakeFeatures {
        val pcm =
            app.puriyum.core.dsp.Wav
                .read(wav) as app.puriyum.core.dsp.WavReadResult.Success
        val normalised = Normaliser(fastConfig.dsp).normalise(Wav.toFloat(pcm.samples)).samples
        val mfcc = Mfcc(fastConfig.dsp).extract(normalised)
        val embFrames = 4
        val emb = FloatArray(embFrames * dim) { 1f / kotlin.math.sqrt(dim.toFloat()) }
        val pooled = FloatArray(dim * 2) { 1f / kotlin.math.sqrt((dim * 2).toFloat()) }
        return TakeFeatures(
            featureVersion = CURRENT_FEATURE_VERSION,
            encoderId = encoderId,
            mfcc = mfcc.data,
            mfccFrames = mfcc.frames,
            emb = emb,
            embFrames = embFrames,
            embDim = dim,
            pooled = pooled,
        )
    }

    private fun assertStageOrderAndMonotonicity(progress: List<TrainingProgress>) {
        val stagesSeen = progress.map { it.stage }.distinct()
        assertThat(stagesSeen)
            .containsExactly(
                TrainingStage.LOAD,
                TrainingStage.ENCODE,
                TrainingStage.TRAIN,
                TrainingStage.VALIDATE,
            ).inOrder()
        assertThat(progress.last().fraction).isEqualTo(1.0f)
        for (i in 1 until progress.size) {
            assertThat(progress[i].fraction).isAtLeast(progress[i - 1].fraction)
            assertThat(progress[i].stage.ordinal).isAtLeast(progress[i - 1].stage.ordinal)
        }
    }
}
