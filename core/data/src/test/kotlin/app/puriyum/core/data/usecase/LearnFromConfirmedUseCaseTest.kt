package app.puriyum.core.data.usecase

import app.puriyum.core.data.repo.AddTakeResult
import app.puriyum.core.data.repo.VoiceModelRecord
import app.puriyum.core.dsp.FeatureMatrix
import app.puriyum.core.model.Candidate
import app.puriyum.core.model.GateDecision
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.RejectReason
import app.puriyum.core.model.TakeOrigin
import app.puriyum.core.recognition.Calibration
import app.puriyum.core.recognition.EncodedUtterance
import app.puriyum.core.recognition.FusionWeights
import app.puriyum.core.recognition.LooMetrics
import app.puriyum.core.recognition.RecognitionLatency
import app.puriyum.core.recognition.RecognitionOutcome
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test

class LearnFromConfirmedUseCaseTest {
    @Test
    fun rejectsSavingWhenNeuralDistanceExceedsOnePointFiveDOov() =
        runTest {
            val store = PendingUtteranceStore()
            val takes = FakeTakeRepository()
            val inbox = FakeTeachInboxRepository()
            val models = FakeVoiceModelRepository()
            models.setActive(neuralModelRecord(dOov = 0.40f))
            val useCase = LearnFromConfirmedUseCase(store, takes, inbox, models, CURRENT_FEATURE_VERSION)

            val candidate =
                Candidate(PhraseId("water"), probability = 0.80f, embeddingDistance = 0.65f, mfccDistance = 0.5f)
            store.put(pending("u1", GateDecision.Confident(candidate, listOf(candidate))))

            val result = useCase.confirm("u1", PhraseId("water"))

            assertThat(result).isInstanceOf(LearnConfirmedResult.DistanceTooHigh::class.java)
            val rejected = result as LearnConfirmedResult.DistanceTooHigh
            assertThat(rejected.distance).isEqualTo(0.65f)
            assertThat(rejected.threshold).isWithin(1e-5f).of(0.60f)
            assertThat(takes.addedTakes).isEmpty()
            assertThat(store.get("u1")).isNull()
        }

    @Test
    fun storesConfirmedUseWhenWithinBoundAndTriggersRetrainAtFiveTakes() =
        runTest {
            val store = PendingUtteranceStore()
            val takes = FakeTakeRepository()
            val inbox = FakeTeachInboxRepository()
            val models = FakeVoiceModelRepository()
            models.setActive(neuralModelRecord(dOov = 0.40f))
            val useCase = LearnFromConfirmedUseCase(store, takes, inbox, models, CURRENT_FEATURE_VERSION)

            repeat(5) { index ->
                val id = "u$index"
                val candidate =
                    Candidate(PhraseId("water"), probability = 0.85f, embeddingDistance = 0.55f, mfccDistance = 0.3f)
                store.put(pending(id, GateDecision.Confident(candidate, listOf(candidate)), withEncoded = true))

                val result = useCase.confirm(id, PhraseId("water"))
                assertThat(result).isInstanceOf(LearnConfirmedResult.Saved::class.java)
                val saved = result as LearnConfirmedResult.Saved
                assertThat(saved.take.origin).isEqualTo(TakeOrigin.CONFIRMED_USE)
                assertThat(saved.pendingRetrainCount).isEqualTo(index + 1)
                assertThat(saved.shouldRetrain).isEqualTo(index + 1 >= 5)
            }

            assertThat(takes.addedTakes).hasSize(5)
            assertThat(takes.addedTakes.all { it.features != null }).isTrue()
            useCase.resetRetrainCounter()
            assertThat(useCase.pendingRetrainCount()).isEqualTo(0)
        }

    @Test
    fun saveToTeachInboxPersistsWavAndRemovesPendingUtterance() =
        runTest {
            val store = PendingUtteranceStore()
            val takes = FakeTakeRepository()
            val inbox = FakeTeachInboxRepository()
            val models = FakeVoiceModelRepository()
            val useCase = LearnFromConfirmedUseCase(store, takes, inbox, models, CURRENT_FEATURE_VERSION)

            val wavBytes = byteArrayOf(10, 20, 30, 40)
            store.put(
                pending(
                    id = "u-reject",
                    decision = GateDecision.Reject(RejectReason.OUT_OF_VOCABULARY, emptyList()),
                    wav = wavBytes,
                ),
            )

            val result = useCase.saveToTeachInbox("u-reject")

            assertThat(result).isInstanceOf(TeachInboxSaveResult.Saved::class.java)
            val saved = result as TeachInboxSaveResult.Saved
            assertThat(inbox.storedBytes(saved.item.id)).isEqualTo(wavBytes)
            assertThat(store.get("u-reject")).isNull()
            assertThat(useCase.saveToTeachInbox("missing")).isEqualTo(TeachInboxSaveResult.UtteranceNotFound)
        }

    @Test
    fun confirmReturnsNotFoundWhenUtteranceMissing() =
        runTest {
            val useCase =
                LearnFromConfirmedUseCase(
                    PendingUtteranceStore(),
                    FakeTakeRepository(),
                    FakeTeachInboxRepository(),
                    FakeVoiceModelRepository(),
                    CURRENT_FEATURE_VERSION,
                )
            assertThat(useCase.confirm("nope", PhraseId("water"))).isEqualTo(LearnConfirmedResult.UtteranceNotFound)
        }

    @Test
    fun rejectsNanDistanceAndNanThreshold() =
        runTest {
            val store = PendingUtteranceStore()
            val takes = FakeTakeRepository()
            val models = FakeVoiceModelRepository()
            models.setActive(neuralModelRecord(dOov = 0.40f))
            val useCase =
                LearnFromConfirmedUseCase(store, takes, FakeTeachInboxRepository(), models, CURRENT_FEATURE_VERSION)

            val nanDistance =
                Candidate(PhraseId("water"), probability = 0.80f, embeddingDistance = Float.NaN, mfccDistance = 0.5f)
            store.put(pending("u-nan-d", GateDecision.Confident(nanDistance, listOf(nanDistance))))
            val distResult = useCase.confirm("u-nan-d", PhraseId("water"))
            assertThat(distResult).isInstanceOf(LearnConfirmedResult.DistanceTooHigh::class.java)
            assertThat(store.get("u-nan-d")).isNull()

            val nanThresholdJson =
                neuralModelRecord(dOov = 0.40f).let { record ->
                    record.copy(calibration = record.calibration.replace("\"dOov\":0.4", "\"dOov\":\"NaN\""))
                }
            models.setActive(nanThresholdJson)
            val okCandidate =
                Candidate(PhraseId("water"), probability = 0.80f, embeddingDistance = 0.2f, mfccDistance = 0.5f)
            store.put(pending("u-nan-t", GateDecision.Confident(okCandidate, listOf(okCandidate))))
            val threshResult = useCase.confirm("u-nan-t", PhraseId("water"))
            assertThat(threshResult).isEqualTo(LearnConfirmedResult.DistanceUnavailable)
            assertThat(store.get("u-nan-t")).isNull()
            assertThat(takes.addedTakes).isEmpty()
        }

    @Test
    fun allowsExactOnePointFiveDOovBoundary() =
        runTest {
            val store = PendingUtteranceStore()
            val takes = FakeTakeRepository()
            val models = FakeVoiceModelRepository()
            models.setActive(neuralModelRecord(dOov = 0.40f))
            val useCase =
                LearnFromConfirmedUseCase(store, takes, FakeTeachInboxRepository(), models, CURRENT_FEATURE_VERSION)

            val boundary = 1.5f * 0.40f
            val candidate =
                Candidate(PhraseId("water"), probability = 0.85f, embeddingDistance = boundary, mfccDistance = 0.3f)
            store.put(pending("u-exact", GateDecision.Confident(candidate, listOf(candidate)), withEncoded = true))

            val result = useCase.confirm("u-exact", PhraseId("water"))
            assertThat(result).isInstanceOf(LearnConfirmedResult.Saved::class.java)
            assertThat(takes.addedTakes).hasSize(1)
        }

    @Test
    fun skipsReusingEncodedFeaturesOnEncoderMismatch() =
        runTest {
            val store = PendingUtteranceStore()
            val takes = FakeTakeRepository()
            val models = FakeVoiceModelRepository()
            models.setActive(neuralModelRecord(dOov = 0.40f))
            val useCase =
                LearnFromConfirmedUseCase(store, takes, FakeTeachInboxRepository(), models, CURRENT_FEATURE_VERSION)

            val candidate =
                Candidate(PhraseId("water"), probability = 0.85f, embeddingDistance = 0.45f, mfccDistance = 0.3f)
            store.put(
                pending(
                    id = "u-enc",
                    decision = GateDecision.Confident(candidate, listOf(candidate)),
                    withEncoded = true,
                    modelVersion = 1,
                    encoderId = "other-encoder",
                ),
            )

            val result = useCase.confirm("u-enc", PhraseId("water"))
            assertThat(result).isInstanceOf(LearnConfirmedResult.Saved::class.java)
            assertThat(takes.addedTakes.single().features).isNull()
        }

    @Test
    fun guardsAgainstModelVersionMismatch() =
        runTest {
            val store = PendingUtteranceStore()
            val takes = FakeTakeRepository()
            val models = FakeVoiceModelRepository()
            models.setActive(neuralModelRecord(dOov = 0.40f, version = 2))
            val useCase =
                LearnFromConfirmedUseCase(store, takes, FakeTeachInboxRepository(), models, CURRENT_FEATURE_VERSION)

            val candidate =
                Candidate(PhraseId("water"), probability = 0.85f, embeddingDistance = 0.45f, mfccDistance = 0.3f)
            store.put(
                pending(
                    id = "u-ver",
                    decision = GateDecision.Confident(candidate, listOf(candidate)),
                    withEncoded = true,
                    modelVersion = 1,
                    encoderId = "fake-whisper",
                ),
            )

            val result = useCase.confirm("u-ver", PhraseId("water"))
            assertThat(result).isEqualTo(LearnConfirmedResult.ModelChanged)
            assertThat(takes.addedTakes).isEmpty()
            assertThat(store.get("u-ver")).isNull()
        }

    @Test
    fun ambiguousPhraseOutsideOptionsReturnsDistanceUnavailable() =
        runTest {
            val store = PendingUtteranceStore()
            val takes = FakeTakeRepository()
            val models = FakeVoiceModelRepository()
            models.setActive(neuralModelRecord(dOov = 0.40f))
            val useCase =
                LearnFromConfirmedUseCase(store, takes, FakeTeachInboxRepository(), models, CURRENT_FEATURE_VERSION)

            val water = Candidate(PhraseId("water"), probability = 0.48f, embeddingDistance = 0.3f, mfccDistance = 0.2f)
            val food = Candidate(PhraseId("food"), probability = 0.46f, embeddingDistance = 0.35f, mfccDistance = 0.25f)
            store.put(pending("u-amb", GateDecision.Ambiguous(listOf(water, food))))

            val result = useCase.confirm("u-amb", PhraseId("help"))
            assertThat(result).isEqualTo(LearnConfirmedResult.DistanceUnavailable)
            assertThat(takes.addedTakes).isEmpty()
            assertThat(store.get("u-amb")).isNull()
        }

    @Test
    fun handlesCapReachedAndLowStorage() =
        runTest {
            val store = PendingUtteranceStore()
            val takes = FakeTakeRepository()
            val models = FakeVoiceModelRepository()
            models.setActive(neuralModelRecord(dOov = 0.40f))
            val useCase =
                LearnFromConfirmedUseCase(store, takes, FakeTeachInboxRepository(), models, CURRENT_FEATURE_VERSION)
            val candidate =
                Candidate(PhraseId("water"), probability = 0.85f, embeddingDistance = 0.45f, mfccDistance = 0.3f)

            takes.nextAddResultOverride = AddTakeResult.CapReached
            store.put(pending("u-cap", GateDecision.Confident(candidate, listOf(candidate))))
            assertThat(useCase.confirm("u-cap", PhraseId("water")))
                .isEqualTo(LearnConfirmedResult.NotSaved(AddTakeResult.CapReached))
            assertThat(store.get("u-cap")).isNull()

            takes.nextAddResultOverride = AddTakeResult.LowStorage
            store.put(pending("u-low", GateDecision.Confident(candidate, listOf(candidate))))
            assertThat(useCase.confirm("u-low", PhraseId("water")))
                .isEqualTo(LearnConfirmedResult.NotSaved(AddTakeResult.LowStorage))
            assertThat(store.get("u-low")).isNotNull()
        }

    private fun neuralModelRecord(
        dOov: Float,
        version: Int = 1,
    ): VoiceModelRecord {
        val calibration =
            Calibration(
                weights = FusionWeights(0.3f, 0.45f, 0.25f),
                temperature = 1.0f,
                tauConfident = 0.7f,
                delta = 0.2f,
                tauMin = 0.25f,
                dOov = dOov,
                mfccOnly = false,
                loo = LooMetrics(1.0f, 1.0f, 0.5f, emptyList()),
                dOovMfcc = 1.2f,
            )
        return VoiceModelRecord(
            version = version,
            createdAt = 1_000L,
            encoderId = "fake-whisper",
            phraseOrder = listOf("water"),
            headWeights = floatArrayOf(1f, 0f),
            headBias = floatArrayOf(0f),
            calibration = ModelJsonCodec.encodeCalibration(calibration),
            metrics = "{}",
        )
    }

    private fun pending(
        id: String,
        decision: GateDecision,
        wav: ByteArray = byteArrayOf(1, 2, 3),
        withEncoded: Boolean = false,
        modelVersion: Int = 1,
        encoderId: String = "fake-whisper",
    ): PendingUtterance {
        val encoded =
            if (withEncoded) {
                EncodedUtterance(
                    frames = arrayOf(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)),
                    pooled = floatArrayOf(0.5f, 0.5f, 0.5f, 0.5f),
                )
            } else {
                null
            }
        return PendingUtterance(
            id = id,
            wav = wav,
            durationMs = 500,
            speechRmsDb = -18f,
            result =
                RecognitionOutcome.Decided(
                    decision = decision,
                    latency = RecognitionLatency(1L, 2L, 1L, 1L),
                    trimmedSamples = FloatArray(10),
                    mfcc = FeatureMatrix(1, 2, floatArrayOf(0f, 1f)),
                    encoded = encoded,
                ),
            createdAtMs = 1_000L,
            modelVersion = modelVersion,
            encoderId = encoderId,
        )
    }
}
