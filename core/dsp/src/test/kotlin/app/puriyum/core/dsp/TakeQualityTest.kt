package app.puriyum.core.dsp

import com.google.common.truth.Truth.assertThat
import kotlin.test.Test

class TakeQualityTest {
    private val quality = TakeQuality()
    private val fine = FloatArray(16_000) { 0.1f }

    @Test
    fun goodTakeHasNoIssues() {
        assertThat(quality.assess(fine, speechMs = 1_000, speechRmsDb = -25f)).isEmpty()
    }

    @Test
    fun tooShortAt299msButNotAt300ms() {
        assertThat(quality.assess(fine, 299, -25f)).containsExactly(TakeIssue.TOO_SHORT)
        assertThat(quality.assess(fine, 300, -25f)).isEmpty()
    }

    @Test
    fun tooLongAbove6s() {
        assertThat(quality.assess(fine, 6_000, -25f)).isEmpty()
        assertThat(quality.assess(fine, 6_001, -25f)).containsExactly(TakeIssue.TOO_LONG)
    }

    @Test
    fun tooLongUsesTheSpanSoPausesDoNotHideALongTake() {
        // 4 s of speech frames spread over a 7 s span with long pauses.
        assertThat(quality.assess(fine, speechMs = 4_000, speechRmsDb = -25f, speechSpanMs = 7_000))
            .containsExactly(TakeIssue.TOO_LONG)
        assertThat(quality.assess(fine, speechMs = 4_000, speechRmsDb = -25f, speechSpanMs = 6_000)).isEmpty()
        // Too short still counts speech frames only, not the span.
        assertThat(quality.assess(fine, speechMs = 200, speechRmsDb = -25f, speechSpanMs = 2_000))
            .containsExactly(TakeIssue.TOO_SHORT)
    }

    @Test
    fun tooQuietBelowMinus45Dbfs() {
        assertThat(quality.assess(fine, 1_000, -45f)).isEmpty()
        assertThat(quality.assess(fine, 1_000, -45.1f)).containsExactly(TakeIssue.TOO_QUIET)
    }

    @Test
    fun clippedWhenMoreThanOnePercentOfSamplesAreAtOrAbove099() {
        val atLimit = FloatArray(1_000) { if (it < 10) 0.99f else 0.1f }
        val over = FloatArray(1_000) { if (it < 11) -0.995f else 0.1f }

        assertThat(quality.assess(atLimit, 1_000, -25f)).isEmpty()
        assertThat(quality.assess(over, 1_000, -25f)).containsExactly(TakeIssue.CLIPPED)
        assertThat(quality.clippedFraction(FloatArray(0))).isEqualTo(0f)
    }

    @Test
    fun severalIssuesAreReportedInOrder() {
        val clipped = FloatArray(100) { 1f }

        assertThat(quality.assess(clipped, 100, -60f))
            .containsExactly(TakeIssue.TOO_SHORT, TakeIssue.TOO_QUIET, TakeIssue.CLIPPED)
            .inOrder()
    }

    @Test
    fun mismatchNeedsSixPhrasesAndThreeTimesTheMedian() {
        val pairwise = floatArrayOf(1f, 2f, 3f)

        assertThat(quality.isInconsistent(6.1f, pairwise, phraseCount = 6)).isTrue()
        assertThat(quality.isInconsistent(6f, pairwise, phraseCount = 6)).isFalse()
        assertThat(quality.isInconsistent(100f, pairwise, phraseCount = 5)).isFalse()
        assertThat(quality.isInconsistent(100f, FloatArray(0), phraseCount = 10)).isFalse()
    }

    @Test
    fun medianOfEvenCountAveragesTheMiddleValues() {
        val pairwise = floatArrayOf(1f, 2f, 4f, 5f)

        assertThat(quality.isInconsistent(9.1f, pairwise, 6)).isTrue()
        assertThat(quality.isInconsistent(9f, pairwise, 6)).isFalse()
    }

    @Test
    fun issuesMapToMessageKeys() {
        assertThat(TakeIssue.entries.map { it.messageKey })
            .containsExactly(
                "take_too_short",
                "take_too_long",
                "take_too_quiet",
                "take_clipped",
                "take_inconsistent",
            ).inOrder()
        assertThat(TakeIssue.INCONSISTENT.isBlocking).isFalse()
        assertThat(TakeIssue.CLIPPED.isBlocking).isTrue()
    }
}
