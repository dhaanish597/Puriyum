package app.puriyum.core.recognition

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Fits fusion weights, temperature and gate thresholds from leave-one-take-out tables (source of truth 13.4).
 *
 * The caller computes distances with the held-out take removed from the DTW template sets. The head is trained once
 * on all takes and not retrained per held-out take, so head scores are slightly optimistic here (ADR-0005).
 *
 * @property config Grids, thresholds and defaults.
 */
public class Calibrator(
    private val config: RecognitionConfig = RecognitionConfig(),
) {
    private val fusion = ScoreFusion(config)

    /** Per query numbers under the final calibration. */
    private class QueryStat(
        val truth: Int,
        val probabilities: FloatArray,
    ) {
        val best: Int = probabilities.indices.maxByOrNull { probabilities[it] } ?: 0
        val p1: Float get() = probabilities[best]
        val margin: Float get() = p1 - probabilities.indices.filter { it != best }.maxOf { probabilities[it] }
        val correct: Boolean get() = best == truth
        val rankOfTruth: Int get() = probabilities.count { it > probabilities[truth] }
    }

    /**
     * Calibrates from [input].
     *
     * @throws IllegalArgumentException when the tables are empty, inconsistent or contain non-finite values.
     */
    public fun calibrate(input: CalibrationInput): CalibrationOutcome {
        validate(input)
        val mfccOnly = input.queries[0].dEmb == null
        val scores = input.queries.map { fusion.standardise(it.dMfcc, it.dEmb, it.headLogProb) }
        val truths = input.queries.map { it.phraseIndex }
        val weights = if (mfccOnly) FusionWeights(1f, 0f, 0f) else searchWeights(scores, truths)
        val fused = scores.map { fusion.fused(it, weights) }
        val temperature = fitTemperature(fused, truths)
        val stats = fused.indices.map { QueryStat(truths[it], softmax(fused[it], temperature)) }
        val top1 = stats.count { it.correct }.toFloat() / stats.size
        val delta = if (top1 < config.strictDeltaBelowTop1) config.deltaStrict else config.delta
        val dOovMfcc = config.oovFactor * genuineDistancePercentile(input, mfccOnly = true)
        val dOov = if (mfccOnly) dOovMfcc else config.oovFactor * genuineDistancePercentile(input, mfccOnly = false)
        val calibration =
            Calibration(
                weights = weights,
                temperature = temperature,
                tauConfident = tauConfident(stats, delta),
                delta = delta,
                tauMin = config.tauMin,
                dOov = dOov,
                mfccOnly = mfccOnly,
                loo = metrics(input, stats),
                dOovMfcc = dOovMfcc,
            )
        return CalibrationOutcome(calibration, takeResults(input, stats))
    }

    private fun validate(input: CalibrationInput) {
        require(input.phraseIds.size >= 2) { "At least two phrases are needed" }
        require(input.phraseIds.toSet().size == input.phraseIds.size) { "Phrase ids must be unique" }
        require(input.queries.isNotEmpty()) { "At least one held-out take is needed" }
        val withEmbedding = input.queries[0].dEmb != null
        for (q in input.queries) {
            require(q.phraseIndex in input.phraseIds.indices) { "phraseIndex out of range" }
            require((q.dEmb != null) == withEmbedding && (q.headLogProb != null) == withEmbedding) {
                "Embedding and head scores must be present for all queries or none"
            }
            require(q.dMfcc.size == input.phraseIds.size) { "One distance per phrase is required" }
        }
    }

    private fun searchWeights(scores: List<StandardisedScores>, truths: List<Int>): FusionWeights {
        val steps = config.weightGridSteps
        val floor = (config.minFusionWeight * steps).roundToInt()
        var best = config.fusionWeights
        var bestCorrect = -1
        var bestMargin = Double.NEGATIVE_INFINITY
        for (m in floor..steps - 2 * floor) {
            for (e in floor..steps - m - floor) {
                val candidate =
                    FusionWeights(
                        mfcc = m.toFloat() / steps,
                        embedding = e.toFloat() / steps,
                        head = (steps - m - e).toFloat() / steps,
                    )
                val stats =
                    scores.indices.map {
                        QueryStat(truths[it], softmax(fusion.fused(scores[it], candidate), config.temperature))
                    }
                val correct = stats.count { it.correct }
                val margin = stats.sumOf { it.margin.toDouble() } / stats.size
                if (correct > bestCorrect || (correct == bestCorrect && margin > bestMargin)) {
                    best = candidate
                    bestCorrect = correct
                    bestMargin = margin
                }
            }
        }
        return best
    }

    private fun fitTemperature(fused: List<FloatArray>, truths: List<Int>): Float {
        val count = ((config.temperatureMax - config.temperatureMin) / config.temperatureStep).roundToInt()
        var best = config.temperatureMin
        var bestNll = Double.POSITIVE_INFINITY
        for (i in 0..count) {
            val t = (config.temperatureMin.toDouble() + i * config.temperatureStep.toDouble()).toFloat()
            var nll = 0.0
            for (q in fused.indices) {
                nll -= ln(max(softmax(fused[q], t)[truths[q]], config.probabilityFloor).toDouble())
            }
            if (nll < bestNll) {
                bestNll = nll
                best = t
            }
        }
        return best
    }

    private fun tauConfident(stats: List<QueryStat>, delta: Float): Float {
        val count = ((config.tauConfidentMax - config.tauConfidentMin) / config.tauConfidentStep).roundToInt()
        for (i in 0..count) {
            val t = (config.tauConfidentMin.toDouble() + i * config.tauConfidentStep.toDouble()).toFloat()
            val chosen = stats.filter { it.p1 >= t && it.margin >= delta }
            if (chosen.isNotEmpty() && chosen.count { it.correct }.toFloat() / chosen.size >= config.targetPrecision) {
                return t
            }
        }
        return config.tauConfidentMax
    }

    private fun genuineDistancePercentile(input: CalibrationInput, mfccOnly: Boolean): Float {
        val genuine =
            input.queries
                .map { (if (mfccOnly) it.dMfcc else checkNotNull(it.dEmb))[it.phraseIndex] }
                .sorted()
        val position = config.oovPercentile * (genuine.size - 1)
        val low = position.toInt()
        val high = minOf(low + 1, genuine.size - 1)
        return genuine[low] + (position - low) * (genuine[high] - genuine[low])
    }

    private fun takeResults(input: CalibrationInput, stats: List<QueryStat>): List<LooTakeResult> =
        stats.map {
            LooTakeResult(input.phraseIds[it.truth], input.phraseIds[it.best], it.margin, it.p1)
        }

    private fun metrics(input: CalibrationInput, stats: List<QueryStat>): LooMetrics {
        val perPhrase =
            input.phraseIds.indices.mapNotNull { index ->
                val own = stats.filter { it.truth == index }
                if (own.isEmpty()) return@mapNotNull null
                val wrong = own.filter { !it.correct }.groupingBy { it.best }.eachCount()
                val confused =
                    wrong.entries
                        .sortedWith(compareBy({ -it.value }, { it.key }))
                        .firstOrNull()
                        ?.key
                PhraseLooResult(
                    phraseId = input.phraseIds[index].value,
                    takes = own.size,
                    top1Correct = own.count { it.correct },
                    meanMargin = own.map { it.margin }.average().toFloat(),
                    confusedWith = confused?.let { input.phraseIds[it].value },
                )
            }
        return LooMetrics(
            top1 = stats.count { it.correct }.toFloat() / stats.size,
            top3 = stats.count { it.rankOfTruth < TOP_K }.toFloat() / stats.size,
            meanMargin = stats.map { it.margin }.average().toFloat(),
            perPhrase = perPhrase,
        )
    }

    private companion object {
        const val TOP_K = 3
    }
}
