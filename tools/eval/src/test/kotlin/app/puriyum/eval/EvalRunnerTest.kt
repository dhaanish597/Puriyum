package app.puriyum.eval

import app.puriyum.core.dsp.Wav
import app.puriyum.core.model.Candidate
import app.puriyum.core.model.GateDecision
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.RejectReason
import app.puriyum.core.recognition.RecognitionLatency
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.sin

class EvalRunnerTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parseArgsAcceptsValidMfccFlags() {
        val result = EvalCli.parseArgs(arrayOf("--data", "datasets/smoke", "--encoder", "mfcc", "--takes", "2"))
        assertThat(result).isInstanceOf(ParseResult.Success::class.java)
        val config = (result as ParseResult.Success).config
        assertThat(config.dataDir.toString()).isEqualTo("datasets/smoke")
        assertThat(config.encoder).isEqualTo(EncoderKind.MFCC)
        assertThat(config.takesPerPhrase).isEqualTo(2)
        assertThat(config.outFile).isNull()
        assertThat(config.seed).isEqualTo(EvalConfig.DEFAULT_SEED)
    }

    @Test
    fun parseArgsAcceptsWhisperFlagsWithOptionalOverrides() {
        val result =
            EvalCli.parseArgs(
                arrayOf(
                    "--data",
                    "datasets/ta",
                    "--encoder",
                    "whisper-tiny",
                    "--takes",
                    "3",
                    "--out",
                    "docs/EVALUATION.md",
                    "--model",
                    "models/custom.onnx",
                    "--seed",
                    "99",
                ),
            )
        val config = (result as ParseResult.Success).config
        assertThat(config.encoder).isEqualTo(EncoderKind.WHISPER_TINY)
        assertThat(config.takesPerPhrase).isEqualTo(3)
        assertThat(config.outFile.toString()).isEqualTo("docs/EVALUATION.md")
        assertThat(config.modelPath.toString()).isEqualTo("models/custom.onnx")
        assertThat(config.seed).isEqualTo(99L)
    }

    @Test
    fun parseArgsRejectsInvalidInputs() {
        assertThat(EvalCli.parseArgs(arrayOf("--encoder", "mfcc"))).isInstanceOf(ParseResult.Failure::class.java)
        assertThat(EvalCli.parseArgs(arrayOf("--data", "d"))).isInstanceOf(ParseResult.Failure::class.java)
        assertThat(
            EvalCli.parseArgs(arrayOf("--data", "d", "--encoder", "bad")),
        ).isInstanceOf(ParseResult.Failure::class.java)
        assertThat(
            EvalCli.parseArgs(arrayOf("--data", "d", "--encoder", "mfcc", "--takes", "1")),
        ).isInstanceOf(ParseResult.Failure::class.java)
        assertThat(
            EvalCli.parseArgs(arrayOf("--data", "d", "--encoder", "mfcc", "--unknown", "x")),
        ).isInstanceOf(ParseResult.Failure::class.java)
        assertThat(
            EvalCli.parseArgs(arrayOf("--data", "d", "--encoder")),
        ).isInstanceOf(ParseResult.Failure::class.java)
    }

    @Test
    fun computeMetricsHandlesMixedDecisionsAndLatencies() {
        val metrics = EvalMetricsCalculator.compute(mixedSampleOutcomes(), tooShortCount = 2)
        assertThat(metrics.decidedCount).isEqualTo(4)
        assertThat(metrics.tooShortCount).isEqualTo(2)
        assertThat(metrics.top1Accuracy).isWithin(1e-6).of(0.25)
        assertThat(metrics.top3Accuracy).isWithin(1e-6).of(0.75)
        assertThat(metrics.confidentCount).isEqualTo(2)
        assertThat(metrics.confidentPrecision).isWithin(1e-6).of(0.50)
        assertThat(metrics.confidentRate).isWithin(1e-6).of(0.50)
        assertThat(metrics.ambiguousRate).isWithin(1e-6).of(0.25)
        assertThat(metrics.rejectRate).isWithin(1e-6).of(0.25)
        assertThat(metrics.oovRejectRate).isWithin(1e-6).of(0.25)
        assertThat(metrics.lowConfidenceRejectRate).isWithin(1e-6).of(0.0)
        assertThat(metrics.meanPreprocessMs).isWithin(1e-6).of(15.0)
        assertThat(metrics.meanEncodeMs).isWithin(1e-6).of(50.0)
        assertThat(metrics.meanMatchAndGateMs).isWithin(1e-6).of(6.0)
        assertThat(metrics.meanTotalMs).isWithin(1e-6).of(71.0)
    }

    private fun mixedSampleOutcomes(): List<SampleOutcome> {
        val a = PhraseId("a")
        val b = PhraseId("b")
        val c = PhraseId("c")
        val d = PhraseId("d")
        return listOf(
            SampleOutcome(
                "s1",
                a,
                GateDecision.Confident(cand(a, 0.9f), listOf(cand(a, 0.9f), cand(b, 0.1f))),
                RecognitionLatency(trimAndFeaturesMs = 10, encoderMs = 40, matchingMs = 4, gateMs = 1),
            ),
            SampleOutcome(
                "s1",
                b,
                GateDecision.Confident(cand(a, 0.8f), listOf(cand(a, 0.8f), cand(b, 0.2f))),
                RecognitionLatency(trimAndFeaturesMs = 20, encoderMs = 60, matchingMs = 6, gateMs = 1),
            ),
            SampleOutcome(
                "s1",
                c,
                GateDecision.Ambiguous(listOf(cand(a, 0.4f), cand(c, 0.35f), cand(b, 0.25f))),
                RecognitionLatency(trimAndFeaturesMs = 15, encoderMs = 50, matchingMs = 5, gateMs = 1),
            ),
            SampleOutcome(
                "s1",
                d,
                GateDecision.Reject(
                    RejectReason.OUT_OF_VOCABULARY,
                    listOf(cand(a, 0.3f), cand(b, 0.25f), cand(c, 0.2f), cand(d, 0.1f)),
                ),
                RecognitionLatency(trimAndFeaturesMs = 15, encoderMs = 50, matchingMs = 5, gateMs = 1),
            ),
        )
    }

    @Test
    fun computeMetricsReturnsNullPrecisionWhenNoConfidentPredictions() {
        val a = PhraseId("a")
        val outcomes =
            listOf(
                SampleOutcome(
                    "s1",
                    a,
                    GateDecision.Reject(RejectReason.LOW_CONFIDENCE, listOf(cand(a, 0.2f))),
                    RecognitionLatency(trimAndFeaturesMs = 5, encoderMs = 0, matchingMs = 2, gateMs = 0),
                ),
            )
        val metrics = EvalMetricsCalculator.compute(outcomes, tooShortCount = 0)
        assertThat(metrics.confidentCount).isEqualTo(0)
        assertThat(metrics.confidentPrecision).isNull()
        assertThat(metrics.lowConfidenceRejectRate).isWithin(1e-6).of(1.0)
    }

    @Test
    fun datasetLoaderSortsNumericTakesDeterministically() {
        val root = tempFolder.newFolder("synthetic").toPath()
        val phraseDir = root.resolve("spk1/needs.water")
        Files.createDirectories(phraseDir)
        listOf("10.wav", "2.wav", "1.wav").forEach { Files.write(phraseDir.resolve(it), byteArrayOf(0)) }

        val loaded = DatasetLoader.load(root) as DatasetLoadResult.Success
        val names =
            loaded.dataset.speakers[0]
                .phrases[0]
                .wavFiles
                .map { it.fileName.toString() }
        assertThat(names).containsExactly("1.wav", "2.wav", "10.wav").inOrder()
    }

    @Test
    fun wavAudioLoaderReadsAndResamplesNon16kAudio() {
        val sampleRate = 22_050
        val count = sampleRate / 10
        val sine = FloatArray(count) { i -> (0.5 * sin(2.0 * PI * 440.0 * i / sampleRate)).toFloat() }
        val file = tempFolder.newFile("tone_22k.wav").toPath()
        Files.write(file, Wav.write(sine, sampleRate = sampleRate))

        val loaded = WavAudioLoader().load(file) as AudioLoadResult.Success
        assertThat(loaded.originalSampleRate).isEqualTo(sampleRate)
        assertThat(loaded.samples.size).isWithin(2).of(1_600)
    }

    @Test
    fun reportFormattersIncludeKeyFieldsAndHonestNote() {
        val report =
            EvalReport(
                datasetName = "synthetic_ta_espeak",
                dateIso = "2026-12-20",
                hostDescription = "Mac OS X (aarch64), JVM 17, CPU",
                encoderName = "mfcc-only",
                takesPerPhrase = 2,
                speakerCount = 1,
                phraseCount = 37,
                enrolledTakes = 74,
                testTakes = 148,
                trainWallMs = null,
                metrics = EvalMetricsCalculator.compute(emptyList(), tooShortCount = 0),
                note = EvalMetricsCalculator.DEFAULT_NOTE,
            )
        val console = EvalMetricsCalculator.formatConsoleTable(report)
        val markdown = EvalMetricsCalculator.formatMarkdownSection(report)
        assertThat(console).contains("synthetic_ta_espeak")
        assertThat(console).contains("not dysarthric")
        assertThat(console).contains("Confident precision  : n/a")
        assertThat(markdown).contains("| Encoder | `mfcc-only` |")
        assertThat(markdown).contains("| Confident precision | n/a (n=0) |")
    }

    private fun cand(id: PhraseId, prob: Float): Candidate =
        Candidate(phraseId = id, probability = prob, embeddingDistance = null, mfccDistance = 0.5f)
}
