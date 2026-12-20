package app.puriyum.eval

import app.puriyum.core.model.Candidate
import app.puriyum.core.model.GateDecision
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.RejectReason
import app.puriyum.core.recognition.RecognitionLatency
import java.util.Locale

/** Per-utterance evaluation record. */
data class SampleOutcome(
    val speakerId: String,
    val truth: PhraseId,
    val decision: GateDecision,
    val latency: RecognitionLatency,
)

/** Aggregate accuracy, gate rate, and latency statistics over decided test utterances. */
data class EvalMetrics(
    val decidedCount: Int,
    val tooShortCount: Int,
    val top1Accuracy: Double,
    val top3Accuracy: Double,
    val confidentCount: Int,
    val confidentPrecision: Double?,
    val confidentRate: Double,
    val ambiguousRate: Double,
    val rejectRate: Double,
    val oovRejectRate: Double,
    val lowConfidenceRejectRate: Double,
    val meanPreprocessMs: Double,
    val meanEncodeMs: Double,
    val meanMatchAndGateMs: Double,
    val meanTotalMs: Double,
)

/** Complete evaluation report for one dataset and encoder configuration. */
data class EvalReport(
    val datasetName: String,
    val dateIso: String,
    val hostDescription: String,
    val encoderName: String,
    val takesPerPhrase: Int,
    val speakerCount: Int,
    val phraseCount: Int,
    val enrolledTakes: Int,
    val testTakes: Int,
    val trainWallMs: Long?,
    val metrics: EvalMetrics,
    val note: String,
)

/** Computes and formats evaluation metrics without external formatting libraries. */
object EvalMetricsCalculator {
    private const val TOP_K = 3
    private const val PERCENT_SCALE = 100.0
    const val DEFAULT_NOTE: String =
        "Synthetic, typical TTS speech (espeak-ng -v ta), not dysarthric; " +
            "host JVM on Apple silicon, not an Android phone."

    fun compute(outcomes: List<SampleOutcome>, tooShortCount: Int): EvalMetrics {
        if (outcomes.isEmpty()) return emptyMetrics(tooShortCount)
        val n = outcomes.size.toDouble()
        val counts = tallyDecisions(outcomes)
        val precision =
            if (counts.confident == 0) {
                null
            } else {
                counts.confidentCorrect.toDouble() / counts.confident
            }
        return EvalMetrics(
            decidedCount = outcomes.size,
            tooShortCount = tooShortCount,
            top1Accuracy = counts.top1Correct / n,
            top3Accuracy = counts.top3Correct / n,
            confidentCount = counts.confident,
            confidentPrecision = precision,
            confidentRate = counts.confident / n,
            ambiguousRate = counts.ambiguous / n,
            rejectRate = counts.reject / n,
            oovRejectRate = counts.oovReject / n,
            lowConfidenceRejectRate = counts.lowConfReject / n,
            meanPreprocessMs = outcomes.sumOf { it.latency.trimAndFeaturesMs } / n,
            meanEncodeMs = outcomes.sumOf { it.latency.encoderMs } / n,
            meanMatchAndGateMs = outcomes.sumOf { it.latency.matchingMs + it.latency.gateMs } / n,
            meanTotalMs = outcomes.sumOf { it.latency.totalMs } / n,
        )
    }

    fun formatConsoleTable(report: EvalReport): String {
        val m = report.metrics
        return buildString {
            appendLine("=== Puriyum Evaluation Report ===")
            appendLine("Dataset        : ${report.datasetName}")
            appendLine("Date           : ${report.dateIso}")
            appendLine("Host           : ${report.hostDescription}")
            appendLine("Encoder        : ${report.encoderName}")
            appendLine("Takes / phrase : ${report.takesPerPhrase}")
            appendLine("Speakers       : ${report.speakerCount}")
            appendLine("Phrases        : ${report.phraseCount}")
            appendLine("Enrolled takes : ${report.enrolledTakes}")
            appendLine("Test takes     : ${report.testTakes} (decided=${m.decidedCount}, tooShort=${m.tooShortCount})")
            report.trainWallMs?.let { appendLine("Head train ms  : $it") }
            appendLine("--------------------------------")
            appendLine("Top-1 accuracy       : ${fmtPct(m.top1Accuracy)}")
            appendLine("Top-3 accuracy       : ${fmtPct(m.top3Accuracy)}")
            appendLine("Confident precision  : ${m.confidentPrecision?.let(::fmtPct) ?: "n/a"} (n=${m.confidentCount})")
            appendLine("Confident rate       : ${fmtPct(m.confidentRate)}")
            appendLine("Ambiguous rate       : ${fmtPct(m.ambiguousRate)}")
            appendLine(
                "Reject rate          : ${fmtPct(m.rejectRate)} " +
                    "(OOV=${fmtPct(m.oovRejectRate)}, LowConf=${fmtPct(m.lowConfidenceRejectRate)})",
            )
            appendLine("--------------------------------")
            appendLine("Mean preprocess ms   : ${fmtMs(m.meanPreprocessMs)}")
            appendLine("Mean encode ms       : ${fmtMs(m.meanEncodeMs)}")
            appendLine("Mean match+gate ms   : ${fmtMs(m.meanMatchAndGateMs)}")
            appendLine("Mean total ms        : ${fmtMs(m.meanTotalMs)}")
            appendLine("Note: ${report.note}")
        }
    }

    fun formatMarkdownSection(report: EvalReport): String {
        val m = report.metrics
        val precision = m.confidentPrecision?.let { "${fmtPct(it)} (n=${m.confidentCount})" } ?: "n/a (n=0)"
        val headTrain = report.trainWallMs?.let { "$it ms" } ?: "n/a (MFCC-only)"
        return buildString {
            appendLine("## ${report.datasetName} - `${report.encoderName}` (${report.dateIso})")
            appendLine()
            appendLine("- **Host**: ${report.hostDescription}")
            appendLine("- **Note**: ${report.note}")
            appendLine()
            appendLine("| Metric | Value |")
            appendLine("|---|---:|")
            appendLine("| Encoder | `${report.encoderName}` |")
            appendLine("| Takes per phrase | ${report.takesPerPhrase} |")
            appendLine("| Speakers | ${report.speakerCount} |")
            appendLine("| Phrases | ${report.phraseCount} |")
            appendLine("| Enrolled takes | ${report.enrolledTakes} |")
            val testSummary = "${report.testTakes} (${m.decidedCount} / ${m.tooShortCount})"
            appendLine("| Test takes (decided / tooShort) | $testSummary |")
            appendLine("| Head train time | $headTrain |")
            appendLine("| Top-1 accuracy | ${fmtPct(m.top1Accuracy)} |")
            appendLine("| Top-3 accuracy | ${fmtPct(m.top3Accuracy)} |")
            appendLine("| Confident precision | $precision |")
            appendLine("| Confident rate | ${fmtPct(m.confidentRate)} |")
            appendLine("| Ambiguous rate | ${fmtPct(m.ambiguousRate)} |")
            appendLine("| Reject rate | ${fmtPct(m.rejectRate)} |")
            val rejectDetail = "${fmtPct(m.oovRejectRate)} / ${fmtPct(m.lowConfidenceRejectRate)}"
            appendLine("| Reject (OOV / Low confidence) | $rejectDetail |")
            appendLine("| Mean latency: preprocess (trim + features) | ${fmtMs(m.meanPreprocessMs)} ms |")
            appendLine("| Mean latency: encode | ${fmtMs(m.meanEncodeMs)} ms |")
            appendLine("| Mean latency: match + gate | ${fmtMs(m.meanMatchAndGateMs)} ms |")
            appendLine("| Mean latency: total | ${fmtMs(m.meanTotalMs)} ms |")
        }
    }

    private class Tally {
        var top1Correct = 0
        var top3Correct = 0
        var confident = 0
        var confidentCorrect = 0
        var ambiguous = 0
        var reject = 0
        var oovReject = 0
        var lowConfReject = 0
    }

    private fun tallyDecisions(outcomes: List<SampleOutcome>): Tally {
        val tally = Tally()
        for (sample in outcomes) {
            val ranked = rankedCandidates(sample.decision)
            if (ranked.firstOrNull()?.phraseId == sample.truth) tally.top1Correct++
            if (ranked.take(TOP_K).any { it.phraseId == sample.truth }) tally.top3Correct++
            recordVerdict(tally, sample)
        }
        return tally
    }

    private fun recordVerdict(tally: Tally, sample: SampleOutcome) {
        when (val decision = sample.decision) {
            is GateDecision.Confident -> {
                tally.confident++
                if (decision.candidate.phraseId == sample.truth) tally.confidentCorrect++
            }

            is GateDecision.Ambiguous -> {
                tally.ambiguous++
            }

            is GateDecision.Reject -> {
                tally.reject++
                if (decision.reason == RejectReason.OUT_OF_VOCABULARY) {
                    tally.oovReject++
                } else {
                    tally.lowConfReject++
                }
            }
        }
    }

    private fun rankedCandidates(decision: GateDecision): List<Candidate> =
        when (decision) {
            is GateDecision.Confident -> decision.ranked
            is GateDecision.Ambiguous -> decision.options
            is GateDecision.Reject -> decision.ranked
        }

    private fun emptyMetrics(tooShortCount: Int): EvalMetrics =
        EvalMetrics(
            decidedCount = 0,
            tooShortCount = tooShortCount,
            top1Accuracy = 0.0,
            top3Accuracy = 0.0,
            confidentCount = 0,
            confidentPrecision = null,
            confidentRate = 0.0,
            ambiguousRate = 0.0,
            rejectRate = 0.0,
            oovRejectRate = 0.0,
            lowConfidenceRejectRate = 0.0,
            meanPreprocessMs = 0.0,
            meanEncodeMs = 0.0,
            meanMatchAndGateMs = 0.0,
            meanTotalMs = 0.0,
        )

    private fun fmtPct(value: Double): String = String.format(Locale.US, "%.2f%%", value * PERCENT_SCALE)

    private fun fmtMs(value: Double): String = String.format(Locale.US, "%.1f", value)
}
