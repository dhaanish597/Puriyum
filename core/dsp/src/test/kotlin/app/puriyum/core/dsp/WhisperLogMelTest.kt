package app.puriyum.core.dsp

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.test.Test

class WhisperLogMelTest {
    private val tolerance = 2e-3f
    private val logMel = WhisperLogMel()

    private fun maxAbs(expected: FloatArray, actual: FloatArray): Float {
        assertThat(actual.size).isEqualTo(expected.size)
        return expected.indices.maxOf { abs(expected[it] - actual[it]) }
    }

    private fun checkFixture(name: String) {
        val samples = GoldenData.wavSamples("$name.wav")
        val expected = GoldenData.floats("whisper_logmel_$name.bin")

        val start = System.nanoTime()
        val actual = logMel.compute(samples)
        val millis = (System.nanoTime() - start) / 1e6

        val error = maxAbs(expected, actual)
        println("WhisperLogMel $name: max abs error $error, optimised compute ${"%.1f".format(millis)} ms (cold)")
        assertThat(actual.size).isEqualTo(80 * 3000)
        assertThat(error).isLessThan(tolerance)
    }

    @Test
    fun toneSweepMatchesWhisperFeatureExtractor() = checkFixture("tone_sweep_1200ms")

    @Test
    fun noiseMatchesWhisperFeatureExtractor() = checkFixture("noise_3000ms")

    @Test
    fun optimisedPathEqualsFullComputation() {
        for (name in listOf("tone_sweep_1200ms", "noise_3000ms")) {
            val samples = GoldenData.wavSamples("$name.wav")
            val full = logMel.compute(samples, optimised = false)
            val fast = logMel.compute(samples, optimised = true)
            println("WhisperLogMel $name: optimised vs full max abs diff ${maxAbs(full, fast)}")
            assertThat(maxAbs(full, fast)).isEqualTo(0f)
        }
    }

    @Test
    fun paddedFramesEqualGoldenConstant() {
        val meta = GoldenData.json("whisper_logmel_tone_sweep_1200ms.json")
        val constant = meta.getValue("paddedFrameConstant").toString().toFloat()
        val touching = GoldenData.int(meta.getValue("framesTouchingRealAudio"))
        val actual = logMel.compute(GoldenData.wavSamples("tone_sweep_1200ms.wav"))

        for (mel in 0 until 80) {
            for (t in touching until 3000) {
                assertThat(actual[mel * 3000 + t]).isWithin(1e-6f).of(constant)
            }
        }
        assertThat(logMel.computedFrames(19_200)).isAtLeast(touching)
    }

    @Test
    fun longInputIsTruncatedToThirtySeconds() {
        val long = FloatArray(500_000) { if (it % 2 == 0) 0.1f else -0.1f }
        val result = logMel.compute(long)
        assertThat(result.size).isEqualTo(80 * 3000)
        assertThat(result.all { it.isFinite() }).isTrue()
    }

    @Test
    fun silenceGivesTheConstantEverywhere() {
        val result = logMel.compute(FloatArray(1600))
        assertThat(result.toSet().size).isEqualTo(1)
    }

    @Test
    fun melFilterResourceHasExpectedSizeAndChecksum() {
        val bytes = checkNotNull(javaClass.classLoader.getResourceAsStream("whisper_mel_80.bin")).use { it.readBytes() }
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        assertThat(bytes.size).isEqualTo(64_320)
        val manifest = File("../../app/src/main/assets/models/manifest.json")
        check(manifest.exists()) { "Manifest not found at ${manifest.absolutePath}" }
        val entry =
            Json
                .parseToJsonElement(manifest.readText())
                .jsonObject
                .getValue("resources")
                .jsonArray
                .map { it.jsonObject }
                .first { it.getValue("file").jsonPrimitive.content == "whisper_mel_80.bin" }
        assertThat(digest).isEqualTo(entry.getValue("sha256").jsonPrimitive.content)
    }

    @Test
    fun timingForThreeSecondInput() {
        val samples = GoldenData.wavSamples("noise_3000ms.wav")
        repeat(3) { logMel.compute(samples) }
        val runs = 5
        val start = System.nanoTime()
        repeat(runs) { logMel.compute(samples) }
        val warmMs = (System.nanoTime() - start) / 1e6 / runs
        println("WhisperLogMel 3 s input, optimised, warm average over $runs runs: ${"%.1f".format(warmMs)} ms")
        val fullStart = System.nanoTime()
        logMel.compute(samples, optimised = false)
        val fullMs = (System.nanoTime() - fullStart) / 1e6
        println("WhisperLogMel 3 s input, full 3000 frames, warm single run: ${"%.1f".format(fullMs)} ms")
        // Timing is reported only; a loaded machine must not fail the build. Sanity bound is generous.
        assertThat(warmMs).isLessThan(60_000.0)
    }
}
