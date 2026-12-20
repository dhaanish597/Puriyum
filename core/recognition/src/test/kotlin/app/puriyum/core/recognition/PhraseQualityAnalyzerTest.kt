package app.puriyum.core.recognition

import app.puriyum.core.model.HistoryEvent
import app.puriyum.core.model.Outcome
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseQualityStatus
import app.puriyum.core.model.Source
import app.puriyum.core.model.WeakReason
import com.google.common.truth.Truth.assertThat
import kotlin.test.Test

class PhraseQualityAnalyzerTest {
    private val analyzer = PhraseQualityAnalyzer()
    private val a = PhraseId("a")
    private val b = PhraseId("b")

    private fun take(truth: PhraseId, predicted: PhraseId, margin: Float) =
        LooTakeResult(truth, predicted, margin, 0.8f)

    private fun single(info: PhraseTakeInfo, takes: List<LooTakeResult>) =
        analyzer.analyze(3, listOf(info), takes).single()

    @Test
    fun `good when every take is top 1 with margin at least 0_15`() {
        val q = single(PhraseTakeInfo(a, false, 2), listOf(take(a, a, 0.15f), take(a, a, 0.5f)))
        assertThat(q.status).isEqualTo(PhraseQualityStatus.GOOD)
        assertThat(q.reason).isNull()
        assertThat(q.modelVersion).isEqualTo(3)
        assertThat(q.phraseId).isEqualTo(a)
    }

    @Test
    fun `weak with low margin`() {
        val q = single(PhraseTakeInfo(a, false, 2), listOf(take(a, a, 0.1f), take(a, a, 0.15f)))
        assertThat(q.status).isEqualTo(PhraseQualityStatus.WEAK)
        assertThat(q.reason).isEqualTo(WeakReason.LowMargin)
    }

    @Test
    fun `weak when confused with another phrase names the most frequent one`() {
        val c = PhraseId("c")
        val takes = listOf(take(a, b, 0.4f), take(a, c, 0.4f), take(a, c, 0.4f), take(a, a, 0.9f))
        val q = single(PhraseTakeInfo(a, false, 4), takes)
        assertThat(q.reason).isEqualTo(WeakReason.ConfusedWith(c))
    }

    @Test
    fun `confusion tie breaks deterministically by phrase id ascending`() {
        val c = PhraseId("c")
        val takes = listOf(take(a, c, 0.4f), take(a, b, 0.4f), take(a, a, 0.9f))
        val q = single(PhraseTakeInfo(a, false, 3), takes)
        assertThat(q.reason).isEqualTo(WeakReason.ConfusedWith(b))
    }

    @Test
    fun `too few takes beats other reasons`() {
        val takes = listOf(take(a, b, 0.4f))
        assertThat(single(PhraseTakeInfo(a, false, 1), takes).reason).isEqualTo(WeakReason.TooFewTakes)
        assertThat(single(PhraseTakeInfo(a, false, 0), emptyList()).reason).isEqualTo(WeakReason.TooFewTakes)
    }

    @Test
    fun `critical phrases need three takes`() {
        val takes = listOf(take(a, a, 0.9f), take(a, a, 0.9f))
        assertThat(single(PhraseTakeInfo(a, true, 2), takes).reason).isEqualTo(WeakReason.TooFewTakes)
        assertThat(single(PhraseTakeInfo(a, true, 3), takes).status).isEqualTo(PhraseQualityStatus.GOOD)
        assertThat(single(PhraseTakeInfo(a, false, 2), takes).status).isEqualTo(PhraseQualityStatus.GOOD)
    }

    @Test
    fun `phrase with enough takes but no held out result is weak with low margin`() {
        assertThat(single(PhraseTakeInfo(a, false, 3), emptyList()).reason).isEqualTo(WeakReason.LowMargin)
    }

    @Test
    fun `analyses each phrase separately`() {
        val takes = listOf(take(a, a, 0.9f), take(a, a, 0.9f), take(b, a, 0.2f), take(b, b, 0.9f))
        val result = analyzer.analyze(1, listOf(PhraseTakeInfo(a, false, 2), PhraseTakeInfo(b, false, 2)), takes)
        assertThat(result.map { it.status })
            .containsExactly(PhraseQualityStatus.GOOD, PhraseQualityStatus.WEAK)
            .inOrder()
    }

    private val now = 10L * DAY
    private var counter = 0

    private fun event(
        phrase: PhraseId?,
        at: Long,
        outcome: Outcome = Outcome.SPOKEN,
        source: Source = Source.VOICE,
    ) = HistoryEvent("e${counter++}", at, phrase, outcome, source, emptyList(), null)

    /** [repeats] unresolved attempts each followed 20 s later by a choice of [a]. */
    private fun repeatedPairs(repeats: Int, start: Long = now - 2 * DAY): List<HistoryEvent> =
        (0 until repeats).flatMap {
            val t = start + it * 10 * MINUTE
            listOf(event(null, t, Outcome.STAYED_QUIET), event(a, t + 20_000))
        }

    @Test
    fun `often repeated needs three repeats and thirty percent of uses`() {
        val events = repeatedPairs(3) + List(5) { event(a, now - DAY + it * MINUTE) }
        assertThat(analyzer.oftenRepeated(events, now)).containsExactly(a)
    }

    @Test
    fun `two repeats are not enough`() {
        assertThat(analyzer.oftenRepeated(repeatedPairs(2), now)).isEmpty()
    }

    @Test
    fun `share below thirty percent is not flagged`() {
        val events = repeatedPairs(3) + List(10) { event(a, now - DAY + it * MINUTE) }
        // 3 repeats out of 13 uses.
        assertThat(analyzer.oftenRepeated(events, now)).isEmpty()
    }

    @Test
    fun `a gap over 60 seconds or another source does not count`() {
        val slow =
            (0 until 3).flatMap {
                val t = now - DAY + it * 10 * MINUTE
                listOf(event(null, t, Outcome.STAYED_QUIET), event(a, t + 61_000))
            }
        assertThat(analyzer.oftenRepeated(slow, now)).isEmpty()
        val board =
            (0 until 3).flatMap {
                val t = now - DAY + it * 10 * MINUTE
                listOf(event(null, t, Outcome.STAYED_QUIET), event(a, t + 5_000, source = Source.BOARD))
            }
        assertThat(analyzer.oftenRepeated(board, now)).isEmpty()
    }

    @Test
    fun `previous attempt must be unresolved`() {
        val resolved =
            (0 until 3).flatMap {
                val t = now - DAY + it * 10 * MINUTE
                listOf(event(b, t), event(a, t + 5_000))
            }
        assertThat(analyzer.oftenRepeated(resolved, now)).isEmpty()
    }

    @Test
    fun `events older than seven days are ignored`() {
        assertThat(analyzer.oftenRepeated(repeatedPairs(4, start = now - 8 * DAY), now)).isEmpty()
        val mixed = repeatedPairs(2, start = now - 8 * DAY) + repeatedPairs(2, start = now - DAY)
        assertThat(analyzer.oftenRepeated(mixed, now)).isEmpty()
    }

    private companion object {
        const val MINUTE = 60_000L
        const val DAY = 24 * 60 * MINUTE
    }
}
