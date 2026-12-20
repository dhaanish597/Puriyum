package app.puriyum.core.recognition

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertFailsWith

class CalibratorTest {
    private val calibrator = Calibrator()
    private val phraseCount = 6
    private val ids = SyntheticEmbeddings.ids(phraseCount)

    /** [signal] is how much closer the true phrase is, [noise] the random spread of every distance. */
    private fun queries(
        perPhrase: Int,
        signal: Float,
        noise: Float,
        seed: Int,
        withEmbeddings: Boolean = true,
        genuine: (Int) -> Float = { 1f },
        headSignal: Float = 2.8f,
    ): List<LooQuery> {
        val random = Random(seed)

        fun row(truth: Int, scale: Float) =
            FloatArray(phraseCount) { c ->
                val base = if (c == truth) genuine(truth) else genuine(truth) + signal
                base * scale + random.nextFloat() * noise
            }
        return buildList {
            for (truth in 0 until phraseCount) {
                repeat(perPhrase) {
                    val head =
                        FloatArray(phraseCount) { c ->
                            (if (c == truth) -3f + headSignal else -3f) - random.nextFloat() * noise * 3f
                        }
                    add(
                        LooQuery(
                            truth,
                            row(truth, 1f),
                            if (withEmbeddings) row(truth, 0.5f) else null,
                            if (withEmbeddings) head else null,
                        ),
                    )
                }
            }
        }
    }

    @Test
    fun `thresholds stay within bounds`() {
        val out = calibrator.calibrate(CalibrationInput(ids, queries(4, signal = 1f, noise = 0.8f, seed = 1)))
        val c = out.calibration
        assertThat(c.tauConfident).isAtLeast(0.55f)
        assertThat(c.tauConfident).isAtMost(0.95f)
        assertThat(c.temperature).isAtLeast(0.2f)
        assertThat(c.temperature).isAtMost(3.0f)
        assertThat(c.tauMin).isEqualTo(0.25f)
        assertThat(c.delta).isAnyOf(0.20f, 0.30f)
        assertThat(c.weights.mfcc).isAtLeast(0.1f - 1e-6f)
        assertThat(c.weights.embedding).isAtLeast(0.1f - 1e-6f)
        assertThat(c.weights.head).isAtLeast(0.1f - 1e-6f)
        assertThat(c.weights.mfcc + c.weights.embedding + c.weights.head).isWithin(1e-5f).of(1f)
        assertThat(c.mfccOnly).isFalse()
        assertThat(c.dOov).isGreaterThan(0f)
        assertThat(out.takes).hasSize(24)
    }

    @Test
    fun `weights are multiples of 0_05`() {
        val w = calibrator.calibrate(CalibrationInput(ids, queries(4, 1f, 0.8f, seed = 2))).calibration.weights
        for (v in listOf(w.mfcc, w.embedding, w.head)) assertThat(abs(v * 20 - Math.round(v * 20))).isLessThan(1e-4f)
    }

    @Test
    fun `precision constraint holds on the selected held out takes`() {
        val out = calibrator.calibrate(CalibrationInput(ids, queries(6, signal = 1.5f, noise = 1.2f, seed = 3)))
        val c = out.calibration
        val chosen = out.takes.filter { it.probability >= c.tauConfident && it.margin >= c.delta }
        assertThat(c.tauConfident).isLessThan(0.95f)
        assertThat(chosen).isNotEmpty()
        assertThat(chosen.count { it.isTop1 }.toFloat() / chosen.size).isAtLeast(0.97f)
        assertThat(c.loo.top1).isAtLeast(0.5f)
    }

    @Test
    fun `tauConfident is the smallest value meeting the precision`() {
        // 17 strong correct takes and 1 wrong take with a moderate score force an interior threshold in (0.55, 0.95).
        val base = queries(3, signal = 3f, noise = 0.05f, seed = 3).toMutableList()
        val flipped = base[0]
        base[0] =
            LooQuery(
                phraseIndex = flipped.phraseIndex,
                dMfcc =
                    FloatArray(phraseCount) { c ->
                        when (c) {
                            1 -> 0.5f
                            2 -> 0.8f
                            else -> 2.4f
                        }
                    },
                dEmb = null,
                headLogProb = null,
            )
        // Use MFCC-only so weights are fixed, placing the wrong take's probability inside (0.55, 0.95).
        val mfccOnlyQueries =
            base.mapIndexed { idx, q ->
                if (idx == 0) q else LooQuery(q.phraseIndex, q.dMfcc, null, null)
            }
        val out = calibrator.calibrate(CalibrationInput(ids, mfccOnlyQueries))
        val c = out.calibration
        assertThat(c.tauConfident).isGreaterThan(0.55f)
        assertThat(c.tauConfident).isLessThan(0.95f)
        val lower = c.tauConfident - 0.01f
        val chosen = out.takes.filter { it.probability >= lower && it.margin >= c.delta }
        val ok = chosen.isNotEmpty() && chosen.count { it.isTop1 }.toFloat() / chosen.size >= 0.97f
        assertThat(ok).isFalse()
    }

    @Test
    fun `falls back to 0_95 when no threshold reaches the precision`() {
        val q = queries(4, signal = 0f, noise = 1f, seed = 4, headSignal = 0f)
        val out = calibrator.calibrate(CalibrationInput(ids, q))
        assertThat(out.calibration.tauConfident).isEqualTo(0.95f)
    }

    @Test
    fun `clean data picks the lowest tauConfident and delta 0_20`() {
        val out = calibrator.calibrate(CalibrationInput(ids, queries(4, signal = 3f, noise = 0.05f, seed = 5)))
        assertThat(out.calibration.loo.top1).isEqualTo(1f)
        assertThat(out.calibration.delta).isEqualTo(0.20f)
        assertThat(out.calibration.tauConfident).isEqualTo(0.55f)
        assertThat(out.takes.all { it.isTop1 }).isTrue()
    }

    @Test
    fun `delta rises to 0_30 when leave one out top 1 is below 85 percent`() {
        val q = queries(4, signal = 0f, noise = 1f, seed = 6, headSignal = 0f)
        val out = calibrator.calibrate(CalibrationInput(ids, q))
        assertThat(out.calibration.loo.top1).isLessThan(0.85f)
        assertThat(out.calibration.delta).isEqualTo(0.30f)
    }

    @Test
    fun `dOov is 1_3 times the 95th percentile of genuine embedding distances`() {
        // Genuine embedding distances are 1..21 (before the 0.5 scale used for embeddings: use direct values).
        val q =
            List(21) { i ->
                val truth = i % phraseCount
                val dEmb = FloatArray(phraseCount) { if (it == truth) (i + 1).toFloat() else 100f }
                val dM = FloatArray(phraseCount) { if (it == truth) 1f else 5f }
                val head = FloatArray(phraseCount) { if (it == truth) -0.1f else -4f }
                LooQuery(truth, dM, dEmb, head)
            }
        val c = calibrator.calibrate(CalibrationInput(ids, q)).calibration
        // Sorted genuine values 1..21, position 0.95 * 20 = 19 gives 20.
        assertThat(c.dOov).isWithin(1e-3f).of(26f)
        // MFCC genuine distances are all 1f, so dOovMfcc = 1.3 * 1f.
        assertThat(c.dOovMfcc).isWithin(1e-3f).of(1.3f)
    }

    @Test
    fun `percentile interpolates between neighbours`() {
        val q =
            List(10) { i ->
                val truth = i % phraseCount
                val dEmb = FloatArray(phraseCount) { if (it == truth) (i + 1).toFloat() else 100f }
                LooQuery(
                    truth,
                    FloatArray(phraseCount) { if (it == truth) 1f else 5f },
                    dEmb,
                    FloatArray(phraseCount) { if (it == truth) -0.1f else -4f },
                )
            }
        // Position 0.95 * 9 = 8.55 between 9 and 10 gives 9.55.
        assertThat(calibrator.calibrate(CalibrationInput(ids, q)).calibration.dOov).isWithin(1e-3f).of(1.3f * 9.55f)
    }

    @Test
    fun `mfcc only calibration uses mfcc distances and fixed weights`() {
        val q =
            List(12) { i ->
                val truth = i % phraseCount
                LooQuery(truth, FloatArray(phraseCount) { if (it == truth) (i + 1).toFloat() else 50f }, null, null)
            }
        val c = calibrator.calibrate(CalibrationInput(ids, q)).calibration
        assertThat(c.mfccOnly).isTrue()
        assertThat(c.weights).isEqualTo(FusionWeights(1f, 0f, 0f))
        // Genuine 1..12, position 0.95 * 11 = 10.45 gives 11.45.
        assertThat(c.dOov).isWithin(1e-3f).of(1.3f * 11.45f)
        assertThat(c.dOovMfcc).isEqualTo(c.dOov)
    }

    @Test
    fun `reports leave one out metrics per phrase including confusions`() {
        val q = queries(3, signal = 3f, noise = 0.05f, seed = 7).toMutableList()
        // Make the first take of phrase 0 look like phrase 1.
        val first = q[0]
        q[0] =
            LooQuery(
                0,
                first.dMfcc.also {
                    it[0] = 9f
                    it[1] = 0.1f
                },
                first.dEmb?.also {
                    it[0] = 9f
                    it[1] = 0.1f
                },
                first.headLogProb?.also {
                    it[0] = -9f
                    it[1] = -0.01f
                },
            )
        val out = calibrator.calibrate(CalibrationInput(ids, q))
        val loo = out.calibration.loo
        assertThat(loo.perPhrase).hasSize(phraseCount)
        val phrase0 = loo.perPhrase.first { it.phraseId == "p0" }
        assertThat(phrase0.takes).isEqualTo(3)
        assertThat(phrase0.top1Correct).isEqualTo(2)
        assertThat(phrase0.confusedWith).isEqualTo("p1")
        assertThat(loo.top1).isWithin(1e-4f).of(17f / 18f)
        assertThat(loo.top3).isAtLeast(loo.top1)
        assertThat(loo.meanMargin).isIn(
            com.google.common.collect.Range
                .closed(0f, 1f),
        )
        assertThat(out.takes[0].predicted.value).isEqualTo("p1")
    }

    @Test
    fun `calibration survives a json round trip`() {
        val c = calibrator.calibrate(CalibrationInput(ids, queries(3, 1f, 0.5f, seed = 8))).calibration
        val json = Json.encodeToString(c)
        assertThat(Json.decodeFromString<Calibration>(json)).isEqualTo(c)
    }

    @Test
    fun `rejects inconsistent input`() {
        val good = queries(2, 1f, 0.5f, seed = 9)
        assertFailsWith<IllegalArgumentException> { calibrator.calibrate(CalibrationInput(ids.take(1), good)) }
        assertFailsWith<IllegalArgumentException> {
            calibrator.calibrate(CalibrationInput(listOf(ids[0], ids[0]), good))
        }
        assertFailsWith<IllegalArgumentException> { calibrator.calibrate(CalibrationInput(ids, emptyList())) }
        val mixed = good + queries(1, 1f, 0.5f, seed = 9, withEmbeddings = false)
        assertFailsWith<IllegalArgumentException> { calibrator.calibrate(CalibrationInput(ids, mixed)) }
        val badIndex = listOf(LooQuery(99, FloatArray(phraseCount), null, null))
        assertFailsWith<IllegalArgumentException> { calibrator.calibrate(CalibrationInput(ids, badIndex)) }
        val badSize = listOf(LooQuery(0, FloatArray(2), null, null))
        assertFailsWith<IllegalArgumentException> { calibrator.calibrate(CalibrationInput(ids, badSize)) }
    }
}
