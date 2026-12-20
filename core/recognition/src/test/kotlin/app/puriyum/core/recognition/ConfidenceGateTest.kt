package app.puriyum.core.recognition

import app.puriyum.core.model.Candidate
import app.puriyum.core.model.GateDecision
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.RejectReason
import com.google.common.truth.Truth.assertThat
import kotlin.test.Test

class ConfidenceGateTest {
    private val gate = ConfidenceGate()
    private val calibration =
        Calibration(
            weights = FusionWeights(0.3f, 0.45f, 0.25f),
            temperature = 1f,
            tauConfident = 0.75f,
            delta = 0.25f,
            tauMin = 0.25f,
            dOov = 1.0f,
            mfccOnly = false,
            loo = LooMetrics(1f, 1f, 0.5f, emptyList()),
        )

    private fun candidate(name: String, p: Float, dEmb: Float? = 0.5f, dMfcc: Float = 0.5f) =
        Candidate(PhraseId(name), p, dEmb, dMfcc)

    private class Case(
        val name: String,
        val candidates: List<Candidate>,
        val expected: String,
    )

    private fun kind(decision: GateDecision): String =
        when (decision) {
            is GateDecision.Confident -> "confident"
            is GateDecision.Ambiguous -> "ambiguous"
            is GateDecision.Reject -> "reject:${decision.reason}"
        }

    private fun case(name: String, expected: String, vararg candidates: Candidate) =
        Case(name, candidates.toList(), expected)

    @Test
    fun `boundary table`() {
        val cases =
            listOf(
                case("clear winner", "confident", candidate("a", 0.9f), candidate("b", 0.05f)),
                case("P and margin exactly on thresholds", "confident", candidate("a", 0.75f), candidate("b", 0.5f)),
                case("P just below tauConfident", "ambiguous", candidate("a", 0.7499f), candidate("b", 0.1f)),
                case("margin just below delta", "ambiguous", candidate("a", 0.8f), candidate("b", 0.5501f)),
                case("single candidate has margin P1", "confident", candidate("a", 0.8f)),
                case("P exactly tauMin", "ambiguous", candidate("a", 0.25f), candidate("b", 0.2f)),
                case("P just below tauMin", "reject:LOW_CONFIDENCE", candidate("a", 0.2499f), candidate("b", 0.2f)),
                case("distance exactly dOov is not OOV", "confident", candidate("a", 0.9f, dEmb = 1.0f)),
                case("distance just above dOov", "reject:OUT_OF_VOCABULARY", candidate("a", 0.9f, dEmb = 1.0001f)),
                case("OOV wins over high probability", "reject:OUT_OF_VOCABULARY", candidate("a", 0.99f, dEmb = 5f)),
                case("empty ranking", "reject:LOW_CONFIDENCE"),
            )
        for (case in cases) assertThat(kind(gate.decide(case.candidates, calibration))).isEqualTo(case.expected)
    }

    @Test
    fun `ambiguous keeps at most three options of at least 5 percent`() {
        val ranked = listOf(candidate("a", 0.4f), candidate("b", 0.3f), candidate("c", 0.05f), candidate("d", 0.2f))
        val decision = gate.decide(ranked, calibration) as GateDecision.Ambiguous
        assertThat(decision.options.map { it.phraseId.value }).containsExactly("a", "b", "d").inOrder()
        val small = listOf(candidate("a", 0.4f), candidate("b", 0.3f), candidate("c", 0.0499f))
        val trimmed = gate.decide(small, calibration) as GateDecision.Ambiguous
        assertThat(trimmed.options.map { it.phraseId.value }).containsExactly("a", "b").inOrder()
        val many = List(5) { candidate("p$it", 0.3f - it * 0.01f) }
        assertThat((gate.decide(many, calibration) as GateDecision.Ambiguous).options).hasSize(3)
    }

    @Test
    fun `input order does not matter and ranked list is returned`() {
        val shuffled = listOf(candidate("b", 0.05f), candidate("a", 0.9f))
        val decision = gate.decide(shuffled, calibration) as GateDecision.Confident
        assertThat(decision.candidate.phraseId.value).isEqualTo("a")
        assertThat(decision.ranked.map { it.phraseId.value }).containsExactly("a", "b").inOrder()
        val reject = gate.decide(listOf(candidate("a", 0.1f)), calibration) as GateDecision.Reject
        assertThat(reject.reason).isEqualTo(RejectReason.LOW_CONFIDENCE)
        assertThat(reject.ranked).hasSize(1)
    }

    @Test
    fun `mfcc only calibration compares the mfcc distance`() {
        val mfcc = calibration.copy(mfccOnly = true)
        val outside = candidate("a", 0.9f, dEmb = null, dMfcc = 2f)
        val inside = candidate("a", 0.9f, dEmb = 50f, dMfcc = 0.5f)
        assertThat(kind(gate.decide(listOf(outside), mfcc))).isEqualTo("reject:OUT_OF_VOCABULARY")
        assertThat(kind(gate.decide(listOf(inside), mfcc))).isEqualTo("confident")
        val missing = candidate("a", 0.9f, dEmb = null, dMfcc = 0.5f)
        assertThat(kind(gate.decide(listOf(missing), calibration))).isEqualTo("confident")
    }

    @Test
    fun `missing embedding distance uses dOovMfcc when present`() {
        val withMfccOov = calibration.copy(dOov = 0.5f, dOovMfcc = 10f)
        val validFallback = candidate("a", 0.9f, dEmb = null, dMfcc = 5f)
        val oovFallback = candidate("a", 0.9f, dEmb = null, dMfcc = 10.1f)
        assertThat(kind(gate.decide(listOf(validFallback), withMfccOov))).isEqualTo("confident")
        assertThat(kind(gate.decide(listOf(oovFallback), withMfccOov))).isEqualTo("reject:OUT_OF_VOCABULARY")
    }

    @Test
    fun `nan distance or threshold fails closed to out of vocabulary`() {
        val nanEmb = candidate("a", 0.9f, dEmb = Float.NaN, dMfcc = 0.5f)
        val nanMfcc = candidate("a", 0.9f, dEmb = null, dMfcc = Float.NaN)
        val nanThreshold = calibration.copy(dOov = Float.NaN)
        assertThat(kind(gate.decide(listOf(nanEmb), calibration))).isEqualTo("reject:OUT_OF_VOCABULARY")
        assertThat(kind(gate.decide(listOf(nanMfcc), calibration))).isEqualTo("reject:OUT_OF_VOCABULARY")
        assertThat(kind(gate.decide(listOf(candidate("a", 0.9f)), nanThreshold)))
            .isEqualTo("reject:OUT_OF_VOCABULARY")
    }
}
