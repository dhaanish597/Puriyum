package app.puriyum.core.recognition

import app.puriyum.core.model.Candidate
import app.puriyum.core.model.GateDecision
import app.puriyum.core.model.RejectReason

/**
 * Decides what a ranked recognition result means (source of truth 13.5). A pure function of its inputs.
 *
 * The result never authorises speech: it only says which screen to show (13.6).
 *
 * @property config Source of the option count and the smallest probability shown as an option.
 */
public class ConfidenceGate(
    private val config: RecognitionConfig = RecognitionConfig(),
) {
    /**
     * Applies the gate.
     *
     * 1. The best candidate's distance above `dOov` gives Reject(OUT_OF_VOCABULARY). The embedding distance is
     *    compared, or the MFCC distance when the calibration is MFCC only or when no embedding distance is present
     *    (using [Calibration.dOovMfcc] when available, otherwise [Calibration.dOov]). NaN fails closed to
     *    Reject(OUT_OF_VOCABULARY) per INV-03.
     * 2. `P1 >= tauConfident` and `P1 - P2 >= delta` gives Confident.
     * 3. `P1 >= tauMin` gives Ambiguous with up to three options of `P >= 0.05`.
     * 4. Otherwise Reject(LOW_CONFIDENCE).
     *
     * @param candidates Ranked candidates. They are sorted by probability here, highest first, so the order of the
     * argument does not matter. An empty list gives Reject(LOW_CONFIDENCE).
     * @param calibration Thresholds fitted for the active model.
     */
    public fun decide(candidates: List<Candidate>, calibration: Calibration): GateDecision {
        val ranked = candidates.sortedByDescending { it.probability }
        val first = ranked.firstOrNull() ?: return GateDecision.Reject(RejectReason.LOW_CONFIDENCE, ranked)
        val embeddingDistance = first.embeddingDistance
        val distance: Float
        val threshold: Float
        if (calibration.mfccOnly) {
            distance = first.mfccDistance
            threshold = calibration.dOov
        } else if (embeddingDistance != null) {
            distance = embeddingDistance
            threshold = calibration.dOov
        } else {
            distance = first.mfccDistance
            threshold = calibration.dOovMfcc ?: calibration.dOov
        }
        if (!(distance <= threshold)) return GateDecision.Reject(RejectReason.OUT_OF_VOCABULARY, ranked)
        val margin = first.probability - (ranked.getOrNull(1)?.probability ?: 0f)
        return when {
            first.probability >= calibration.tauConfident && margin >= calibration.delta -> {
                GateDecision.Confident(first, ranked)
            }

            first.probability >= calibration.tauMin -> {
                GateDecision.Ambiguous(options(ranked))
            }

            else -> {
                GateDecision.Reject(RejectReason.LOW_CONFIDENCE, ranked)
            }
        }
    }

    private fun options(ranked: List<Candidate>): List<Candidate> =
        ranked.take(config.ambiguousMaxOptions).filter { it.probability >= config.ambiguousMinProbability }
}
