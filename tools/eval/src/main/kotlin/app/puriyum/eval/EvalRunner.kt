package app.puriyum.eval

import app.puriyum.core.dsp.Dtw
import app.puriyum.core.dsp.EnergyTrimmer
import app.puriyum.core.dsp.FeatureMatrix
import app.puriyum.core.dsp.LocalCost
import app.puriyum.core.dsp.Mfcc
import app.puriyum.core.dsp.Normaliser
import app.puriyum.core.dsp.TrimResult
import app.puriyum.core.dsp.WhisperLogMel
import app.puriyum.core.model.PhraseId
import app.puriyum.core.recognition.ActiveVoiceModel
import app.puriyum.core.recognition.CalibrationInput
import app.puriyum.core.recognition.Calibrator
import app.puriyum.core.recognition.EncodedUtterance
import app.puriyum.core.recognition.HeadTrainer
import app.puriyum.core.recognition.LooQuery
import app.puriyum.core.recognition.NeuralEncoder
import app.puriyum.core.recognition.PersonalHead
import app.puriyum.core.recognition.RecognitionConfig
import app.puriyum.core.recognition.RecognitionOutcome
import app.puriyum.core.recognition.Recognizer
import app.puriyum.core.recognition.TakeTemplate
import app.puriyum.core.recognition.TemplateStore
import app.puriyum.core.recognition.TrainingTake
import java.nio.file.Path
import java.time.LocalDate

/** Runs speaker-by-speaker enrolment, calibration, and recognition evaluation over a [Dataset]. */
class EvalRunner(
    private val recognitionConfig: RecognitionConfig = RecognitionConfig(),
    private val audioLoader: WavAudioLoader = WavAudioLoader(recognitionConfig.dsp),
    private val dateProvider: () -> String = { LocalDate.now().toString() },
    private val hostProvider: () -> String = ::detectHostDescription,
) {
    private val trimmer = EnergyTrimmer(recognitionConfig.dsp)
    private val normaliser = Normaliser(recognitionConfig.dsp)
    private val mfccExtractor = Mfcc(recognitionConfig.dsp)
    private val calibrator = Calibrator(recognitionConfig)
    private val headTrainer = HeadTrainer(recognitionConfig)
    private val dtw = Dtw(recognitionConfig.dsp)

    suspend fun run(dataset: Dataset, config: EvalConfig, encoder: NeuralEncoder?): EvalReport {
        val logMel = if (encoder != null) WhisperLogMel(recognitionConfig.dsp) else null
        val recognizer = Recognizer(encoder = encoder, config = recognitionConfig)
        val state = RunAccumulator()
        for (speaker in dataset.speakers) {
            evaluateSpeaker(speaker, config, encoder, logMel, recognizer, state)
        }
        check(state.enrolledTakes > 0) { "No eligible phrases found with at least ${config.takesPerPhrase + 1} takes." }
        val metrics = EvalMetricsCalculator.compute(state.outcomes, state.tooShortCount)
        return EvalReport(
            datasetName = dataset.name,
            dateIso = dateProvider(),
            hostDescription = hostProvider(),
            encoderName = config.encoder.modelEncoderId,
            takesPerPhrase = config.takesPerPhrase,
            speakerCount = state.speakersEvaluated,
            phraseCount = state.phraseCount,
            enrolledTakes = state.enrolledTakes,
            testTakes = state.testTakes,
            trainWallMs = if (config.encoder == EncoderKind.WHISPER_TINY) state.trainWallMs else null,
            metrics = metrics,
            note = EvalMetricsCalculator.DEFAULT_NOTE,
        )
    }

    private suspend fun evaluateSpeaker(
        speaker: SpeakerDataset,
        config: EvalConfig,
        encoder: NeuralEncoder?,
        logMel: WhisperLogMel?,
        recognizer: Recognizer,
        state: RunAccumulator,
    ) {
        val eligible = speaker.phrases.filter { it.wavFiles.size > config.takesPerPhrase }
        if (eligible.size < MIN_PHRASES_FOR_CALIBRATION) return
        val phraseIds = eligible.map { it.phraseId }
        val enrolled = enrolSpeaker(eligible, config.takesPerPhrase, encoder, logMel)
        val headResult = trainHeadIfNeural(phraseIds, enrolled, config.seed, encoder != null)
        val model = buildActiveModel(phraseIds, enrolled, headResult?.head, config)
        state.recordSpeaker(phraseIds.size, enrolled.size, headResult?.wallMillis ?: 0L)
        testSpeaker(speaker.speakerId, eligible, config.takesPerPhrase, recognizer, model, state)
    }

    private suspend fun enrolSpeaker(
        phrases: List<PhraseTakes>,
        takesPerPhrase: Int,
        encoder: NeuralEncoder?,
        logMel: WhisperLogMel?,
    ): List<EnrolledTake> {
        val out = ArrayList<EnrolledTake>(phrases.size * takesPerPhrase)
        for ((phraseIndex, phrase) in phrases.withIndex()) {
            for (path in phrase.wavFiles.take(takesPerPhrase)) {
                out += extractEnrolledTake(phrase.phraseId, phraseIndex, path, encoder, logMel)
            }
        }
        return out
    }

    private suspend fun extractEnrolledTake(
        phraseId: PhraseId,
        phraseIndex: Int,
        path: Path,
        encoder: NeuralEncoder?,
        logMel: WhisperLogMel?,
    ): EnrolledTake {
        val samples = loadSamples(path)
        val trimmed = trimmer.trim(samples)
        check(trimmed is TrimResult.Trimmed) { "Enrolment take is too short after VAD trim: $path" }
        val slice = samples.copyOfRange(trimmed.start, trimmed.end)
        val normalised = normaliser.normalise(slice).samples
        val mfcc = mfccExtractor.extract(normalised)
        val encoded =
            if (encoder != null && logMel != null) {
                val seconds = slice.size.toFloat() / recognitionConfig.dsp.sampleRate
                encoder.encode(logMel.compute(normalised), seconds)
            } else {
                null
            }
        return EnrolledTake(
            phraseId = phraseId,
            phraseIndex = phraseIndex,
            mfcc = mfcc,
            encoded = encoded,
            embMatrix = encoded?.let { toFeatureMatrix(it.frames) },
        )
    }

    private suspend fun trainHeadIfNeural(
        phraseIds: List<PhraseId>,
        enrolled: List<EnrolledTake>,
        seed: Long,
        useNeural: Boolean,
    ) = if (useNeural) {
        val takes =
            enrolled.map { take ->
                val encoded = checkNotNull(take.encoded) { "Missing neural encoding for enrolment take" }
                TrainingTake(take.phraseId, encoded.frames, encoded.pooled)
            }
        headTrainer.train(phraseIds, takes, seed = seed)
    } else {
        null
    }

    private fun buildActiveModel(
        phraseIds: List<PhraseId>,
        enrolled: List<EnrolledTake>,
        head: PersonalHead?,
        config: EvalConfig,
    ): ActiveVoiceModel {
        val templates = TemplateStore(phraseIds, enrolled.map { TakeTemplate(it.phraseId, it.mfcc, it.embMatrix) })
        val looQueries = buildLooQueries(phraseIds.size, enrolled, head)
        val calibration = calibrator.calibrate(CalibrationInput(phraseIds, looQueries)).calibration
        return ActiveVoiceModel(
            version = MODEL_VERSION,
            encoderId = config.encoder.modelEncoderId,
            templates = templates,
            head = head,
            calibration = calibration,
        )
    }

    private fun buildLooQueries(phraseCount: Int, enrolled: List<EnrolledTake>, head: PersonalHead?): List<LooQuery> =
        enrolled.mapIndexed { heldOutIndex, heldOut ->
            val dMfcc = FloatArray(phraseCount) { Float.POSITIVE_INFINITY }
            val dEmb = if (head != null) FloatArray(phraseCount) { Float.POSITIVE_INFINITY } else null
            for (i in enrolled.indices) {
                if (i == heldOutIndex) continue
                val other = enrolled[i]
                val m = dtw.distance(heldOut.mfcc, other.mfcc, LocalCost.EUCLIDEAN, Float.POSITIVE_INFINITY)
                if (m < dMfcc[other.phraseIndex]) dMfcc[other.phraseIndex] = m
                if (dEmb != null) {
                    val qEmb = checkNotNull(heldOut.embMatrix)
                    val oEmb = checkNotNull(other.embMatrix)
                    val e = dtw.distance(qEmb, oEmb, LocalCost.COSINE, Float.POSITIVE_INFINITY)
                    if (e < dEmb[other.phraseIndex]) dEmb[other.phraseIndex] = e
                }
            }
            val headLogProb = head?.logProbabilities(checkNotNull(heldOut.encoded).pooled)
            LooQuery(heldOut.phraseIndex, dMfcc, dEmb, headLogProb)
        }

    private suspend fun testSpeaker(
        speakerId: String,
        phrases: List<PhraseTakes>,
        takesPerPhrase: Int,
        recognizer: Recognizer,
        model: ActiveVoiceModel,
        state: RunAccumulator,
    ) {
        for (phrase in phrases) {
            for (path in phrase.wavFiles.drop(takesPerPhrase)) {
                val samples = loadSamples(path)
                state.testTakes++
                when (val outcome = recognizer.recognize(samples, model)) {
                    RecognitionOutcome.TooShort -> {
                        state.tooShortCount++
                    }

                    is RecognitionOutcome.Decided -> {
                        state.outcomes += SampleOutcome(speakerId, phrase.phraseId, outcome.decision, outcome.latency)
                    }
                }
            }
        }
    }

    private fun loadSamples(path: Path): FloatArray =
        when (val loaded = audioLoader.load(path)) {
            is AudioLoadResult.Success -> loaded.samples
            is AudioLoadResult.Failure -> throw IllegalStateException(loaded.reason)
        }

    private fun toFeatureMatrix(frames: Array<FloatArray>): FeatureMatrix {
        val count = frames.size
        val dim = frames[0].size
        val flat = FloatArray(count * dim)
        for (i in 0 until count) frames[i].copyInto(flat, destinationOffset = i * dim)
        return FeatureMatrix(frames = count, dim = dim, data = flat)
    }

    private class EnrolledTake(
        val phraseId: PhraseId,
        val phraseIndex: Int,
        val mfcc: FeatureMatrix,
        val encoded: EncodedUtterance?,
        val embMatrix: FeatureMatrix?,
    )

    private class RunAccumulator {
        var speakersEvaluated = 0
        var phraseCount = 0
        var enrolledTakes = 0
        var testTakes = 0
        var tooShortCount = 0
        var trainWallMs = 0L
        val outcomes = ArrayList<SampleOutcome>()

        fun recordSpeaker(phrases: Int, enrolled: Int, trainMs: Long) {
            speakersEvaluated++
            phraseCount += phrases
            enrolledTakes += enrolled
            trainWallMs += trainMs
        }
    }

    companion object {
        private const val MIN_PHRASES_FOR_CALIBRATION = 2
        private const val MODEL_VERSION = 1

        fun detectHostDescription(): String {
            val os = System.getProperty("os.name") ?: "unknown-os"
            val arch = System.getProperty("os.arch") ?: "unknown-arch"
            val jvm = System.getProperty("java.version") ?: "unknown-jvm"
            return "$os ($arch), JVM $jvm, CPU"
        }
    }
}
