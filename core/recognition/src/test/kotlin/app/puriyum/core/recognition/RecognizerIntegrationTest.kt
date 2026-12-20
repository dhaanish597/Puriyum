package app.puriyum.core.recognition

import app.puriyum.core.dsp.DspConfig
import app.puriyum.core.dsp.Dtw
import app.puriyum.core.dsp.EnergyTrimmer
import app.puriyum.core.dsp.FeatureMatrix
import app.puriyum.core.dsp.LocalCost
import app.puriyum.core.dsp.Mfcc
import app.puriyum.core.dsp.Normaliser
import app.puriyum.core.dsp.TrimResult
import app.puriyum.core.dsp.WhisperLogMel
import app.puriyum.core.model.AcceleratorInfo
import app.puriyum.core.model.ExecutionProvider
import app.puriyum.core.model.GateDecision
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.RejectReason
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertFailsWith

/**
 * End-to-end JVM integration test for [Recognizer] (source of truth 25.2 item 11): enrols 10 distinct synthetic
 * phrases with 2 takes each, trains the personal head and calibrator, and verifies >= 90% top-1 accuracy on
 * perturbed queries.
 */
class RecognizerIntegrationTest {
    private val config = RecognitionConfig()
    private val dsp = DspConfig()
    private val encoder = MelBandFakeEncoder()

    @Test
    fun `enrols ten synthetic phrases and recognises perturbed queries at 90 percent or better`() =
        runBlocking {
            val phraseIds = List(PHRASE_COUNT) { PhraseId("p$it") }
            val enrolled = enrolAll(phraseIds)
            val model = buildModel(phraseIds, enrolled)
            val recognizer = Recognizer(encoder = encoder, config = config)

            var correct = 0
            for (p in 0 until PHRASE_COUNT) {
                val query = synthesizePhrase(p, seed = 1_000 + p, freqJitter = 12f, noiseAmp = 0.015f)
                val outcome = recognizer.recognize(query, model)
                assertThat(outcome).isInstanceOf(RecognitionOutcome.Decided::class.java)
                val decided = outcome as RecognitionOutcome.Decided
                val top1 = topCandidate(decided.decision)
                if (top1 == phraseIds[p]) correct++
            }
            val accuracy = correct.toFloat() / PHRASE_COUNT
            assertThat(accuracy).isAtLeast(0.90f)
        }

    @Test
    fun `silent audio returns TooShort without running gate`() =
        runBlocking {
            val phraseIds = List(2) { PhraseId("p$it") }
            val model = buildModel(phraseIds, enrolAll(phraseIds))
            val recognizer = Recognizer(encoder = encoder, config = config)
            val silence = FloatArray(dsp.sampleRate)
            assertThat(recognizer.recognize(silence, model)).isEqualTo(RecognitionOutcome.TooShort)
        }

    @Test
    fun `mfcc only fallback recognises without neural encoder`() =
        runBlocking {
            val phraseIds = List(4) { PhraseId("p$it") }
            val enrolled = enrolAll(phraseIds)
            val templates =
                TemplateStore(
                    phraseIds = phraseIds,
                    templates = enrolled.map { TakeTemplate(it.phraseId, it.mfcc, embedding = null) },
                    config = config,
                )
            val calibration =
                Calibration(
                    weights = FusionWeights(1f, 0f, 0f),
                    temperature = 1f,
                    tauConfident = 0.7f,
                    delta = 0.2f,
                    tauMin = 0.25f,
                    dOov = 100f,
                    mfccOnly = true,
                    loo = LooMetrics(1f, 1f, 0.5f, emptyList()),
                )
            val model = ActiveVoiceModel(1, "mfcc-only", templates, head = null, calibration = calibration)
            val recognizer = Recognizer(encoder = null, config = config)

            val query = synthesizePhrase(2, seed = 999, freqJitter = 8f, noiseAmp = 0.01f)
            val outcome = recognizer.recognize(query, model) as RecognitionOutcome.Decided
            assertThat(outcome.encoded).isNull()
            assertThat(outcome.latency.encoderMs).isEqualTo(0L)
            assertThat(topCandidate(outcome.decision)).isEqualTo(phraseIds[2])
        }

    @Test
    fun `neural trained model falls back to mfcc only without false oov rejection`() =
        runBlocking {
            val phraseIds = List(4) { PhraseId("p$it") }
            val enrolled = enrolAll(phraseIds)
            val model = buildModel(phraseIds, enrolled)
            assertThat(model.calibration.mfccOnly).isFalse()
            assertThat(model.calibration.dOovMfcc).isNotNull()

            val recognizer = Recognizer(encoder = null, config = config)
            for (p in phraseIds.indices) {
                val query = synthesizePhrase(p, seed = 2_000 + p, freqJitter = 6f, noiseAmp = 0.008f)
                val outcome = recognizer.recognize(query, model) as RecognitionOutcome.Decided
                assertThat(outcome.encoded).isNull()
                assertThat(outcome.latency.encoderMs).isEqualTo(0L)
                val decision = outcome.decision
                if (decision is GateDecision.Reject) {
                    assertThat(decision.reason).isNotEqualTo(RejectReason.OUT_OF_VOCABULARY)
                }
                assertThat(topCandidate(decision)).isEqualTo(phraseIds[p])
            }
        }

    @Test
    fun `model and template store validate phrase id order and uniqueness`() =
        runBlocking {
            val phraseIds = List(2) { PhraseId("p$it") }
            val enrolled = enrolAll(phraseIds)
            val model = buildModel(phraseIds, enrolled)
            val reversedHead =
                PersonalHead(
                    phraseIds = phraseIds.reversed(),
                    dim = checkNotNull(model.head).dim,
                    weights = checkNotNull(model.head).weights(),
                    bias = checkNotNull(model.head).bias(),
                )
            assertFailsWith<IllegalArgumentException> {
                ActiveVoiceModel(
                    version = 1,
                    encoderId = model.encoderId,
                    templates = model.templates,
                    head = reversedHead,
                    calibration = model.calibration,
                )
            }
            assertFailsWith<IllegalArgumentException> {
                TemplateStore(
                    phraseIds = listOf(phraseIds[0], phraseIds[0]),
                    templates = enrolled.map { TakeTemplate(it.phraseId, it.mfcc) },
                    config = config,
                )
            }
            Unit
        }

    private suspend fun enrolAll(phraseIds: List<PhraseId>): List<EnrolledTake> {
        val trimmer = EnergyTrimmer(dsp)
        val normaliser = Normaliser(dsp)
        val mfcc = Mfcc(dsp)
        val logMel = WhisperLogMel(dsp)
        val out = mutableListOf<EnrolledTake>()
        for (p in phraseIds.indices) {
            for (t in 0 until TAKES_PER_PHRASE) {
                val audio = synthesizePhrase(p, seed = p * 10 + t, freqJitter = 5f * t, noiseAmp = 0.008f)
                val trimmed = trimmer.trim(audio) as TrimResult.Trimmed
                val slice = audio.copyOfRange(trimmed.start, trimmed.end)
                val norm = normaliser.normalise(slice).samples
                val mfccMat = mfcc.extract(norm)
                val mel = logMel.compute(norm)
                val enc = encoder.encode(mel, slice.size.toFloat() / dsp.sampleRate)
                out += EnrolledTake(phraseIds[p], p, mfccMat, enc, toMatrix(enc.frames))
            }
        }
        return out
    }

    private suspend fun buildModel(
        phraseIds: List<PhraseId>,
        enrolled: List<EnrolledTake>,
    ): ActiveVoiceModel {
        val headTrainer = HeadTrainer(config)
        val headResult =
            headTrainer.train(
                phraseIds = phraseIds,
                takes = enrolled.map { TrainingTake(it.phraseId, it.encoded.frames, it.encoded.pooled) },
                seed = 1L,
            )
        val queries = buildLooQueries(phraseIds, enrolled, headResult.head)
        val calOutcome = Calibrator(config).calibrate(CalibrationInput(phraseIds, queries))
        val templates =
            TemplateStore(
                phraseIds = phraseIds,
                templates = enrolled.map { TakeTemplate(it.phraseId, it.mfcc, it.embMatrix) },
                config = config,
            )
        return ActiveVoiceModel(
            version = 1,
            encoderId = encoder.info.id,
            templates = templates,
            head = headResult.head,
            calibration = calOutcome.calibration,
        )
    }

    private fun buildLooQueries(
        phraseIds: List<PhraseId>,
        enrolled: List<EnrolledTake>,
        head: PersonalHead,
    ): List<LooQuery> {
        val dtw = Dtw(dsp)
        return enrolled.mapIndexed { idx, heldOut ->
            val dMfcc = FloatArray(phraseIds.size)
            val dEmb = FloatArray(phraseIds.size)
            for (p in phraseIds.indices) {
                var bestM = Float.POSITIVE_INFINITY
                var bestE = Float.POSITIVE_INFINITY
                for (otherIdx in enrolled.indices) {
                    if (otherIdx == idx || enrolled[otherIdx].phraseIndex != p) continue
                    val dm = dtw.distance(heldOut.mfcc, enrolled[otherIdx].mfcc, LocalCost.EUCLIDEAN)
                    val de = dtw.distance(heldOut.embMatrix, enrolled[otherIdx].embMatrix, LocalCost.COSINE)
                    if (dm < bestM) bestM = dm
                    if (de < bestE) bestE = de
                }
                dMfcc[p] = bestM
                dEmb[p] = bestE
            }
            LooQuery(heldOut.phraseIndex, dMfcc, dEmb, head.logProbabilities(heldOut.encoded.pooled))
        }
    }

    private fun synthesizePhrase(
        index: Int,
        seed: Int,
        freqJitter: Float,
        noiseAmp: Float,
    ): FloatArray {
        val rng = Random(seed)
        val sr = dsp.sampleRate
        val totalSamples = sr // 1.0 s with 150 ms leading/trailing silence and 700 ms signal
        val out = FloatArray(totalSamples)
        val f1 = 220f + index * 190f + freqJitter
        val f2 = 650f + ((index * 3) % PHRASE_COUNT) * 210f - freqJitter
        val start = sr * 15 / 100
        val mid = sr * 50 / 100
        val end = sr * 85 / 100
        for (i in out.indices) {
            val noise = (rng.nextFloat() * 2f - 1f) * noiseAmp
            val tone =
                when {
                    i in start until mid -> {
                        0.35f * sin(2.0 * PI * f1 * i / sr).toFloat() +
                            0.18f * sin(2.0 * PI * (f1 * 2f) * i / sr).toFloat()
                    }

                    i in mid until end -> {
                        0.35f * sin(2.0 * PI * f2 * i / sr).toFloat() +
                            0.18f * sin(2.0 * PI * (f2 * 1.5f) * i / sr).toFloat()
                    }

                    else -> {
                        0f
                    }
                }
            out[i] = (tone + noise).coerceIn(-1f, 1f)
        }
        return out
    }

    private fun topCandidate(decision: GateDecision): PhraseId? =
        when (decision) {
            is GateDecision.Confident -> decision.candidate.phraseId
            is GateDecision.Ambiguous -> decision.options.firstOrNull()?.phraseId
            is GateDecision.Reject -> decision.ranked.firstOrNull()?.phraseId
        }

    private fun toMatrix(frames: Array<FloatArray>): FeatureMatrix {
        val dim = frames[0].size
        val flat = FloatArray(frames.size * dim)
        for (i in frames.indices) frames[i].copyInto(flat, i * dim)
        return FeatureMatrix(frames.size, dim, flat)
    }

    private class EnrolledTake(
        val phraseId: PhraseId,
        val phraseIndex: Int,
        val mfcc: FeatureMatrix,
        val encoded: EncodedUtterance,
        val embMatrix: FeatureMatrix,
    )

    /**
     * Deterministic fake [NeuralEncoder] that pools the 80 Whisper mel bins into 16-d frames over the active speech
     * window and feeds them through [EmbeddingPooling], exercising the full neural path in pure JVM tests.
     */
    private class MelBandFakeEncoder : NeuralEncoder {
        private val pooling = EmbeddingPooling()

        override val info: EncoderInfo =
            EncoderInfo(
                id = "fake-mel-16",
                dim = EMB_DIM,
                frameMs = 40,
                accelerator = AcceleratorInfo(ExecutionProvider.CPU),
            )

        override suspend fun encode(logMel: FloatArray, speechSeconds: Float): EncodedUtterance {
            val melFrames = 3_000
            val rawCount = (speechSeconds * 50f).toInt().coerceIn(4, 500)
            val raw =
                Array(rawCount) { t ->
                    val melT = (t * 2).coerceAtMost(melFrames - 1)
                    FloatArray(EMB_DIM) { d ->
                        var sum = 0f
                        for (b in 0 until BINS_PER_DIM) {
                            sum += logMel[(d * BINS_PER_DIM + b) * melFrames + melT]
                        }
                        sum / BINS_PER_DIM
                    }
                }
            return pooling.encode(raw, speechSeconds)
        }

        private companion object {
            const val EMB_DIM = 16
            const val BINS_PER_DIM = 5
        }
    }

    private companion object {
        const val PHRASE_COUNT = 10
        const val TAKES_PER_PHRASE = 2
    }
}
