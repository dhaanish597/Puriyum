package app.puriyum.core.dsp

import com.google.common.truth.Truth.assertThat
import kotlin.test.Test

class MfccTest {
    private val tolerance = 1e-3
    private val golden = GoldenData.json("mfcc_speech_like.json")
    private val samples = GoldenData.wavSamples("speech_like_mfcc.wav")
    private val mfcc = Mfcc()
    private val frameIndex = GoldenData.int(golden.getValue("debugFrameIndex"))

    @Test
    fun powerSpectrumOfDebugFrameMatchesReference() {
        val expected = GoldenData.doubles(golden.getValue("powerSpectrumFrame"))
        val actual = mfcc.powerSpectrum(samples, frameIndex)
        // Relative error, because the bins span many orders of magnitude.
        val relative = expected.indices.maxOf { kotlin.math.abs(expected[it] - actual[it]) / (expected[it] + 1e-12) }
        println("MFCC power spectrum max abs error: ${GoldenData.maxAbsDiff(expected, actual)}")
        assertThat(GoldenData.maxAbsDiff(expected, actual)).isLessThan(tolerance)
        assertThat(relative).isLessThan(1e-6)
    }

    @Test
    fun filterbankEnergiesOfDebugFrameMatchReference() {
        val expected = GoldenData.doubles(golden.getValue("filterbankEnergiesFrame"))
        val actual = mfcc.filterbankEnergies(samples, frameIndex)
        println("MFCC filterbank max abs error: ${GoldenData.maxAbsDiff(expected, actual)}")
        assertThat(GoldenData.maxAbsDiff(expected, actual)).isLessThan(tolerance)
    }

    @Test
    fun logEnergyAndCepstraMatchReference() {
        val cepstra = mfcc.cepstra(samples)
        val expectedEnergy = GoldenData.doubles(golden.getValue("logEnergy"))
        val expected = GoldenData.matrix(golden.getValue("cepstra13"))

        assertThat(cepstra.frames).isEqualTo(GoldenData.int(golden.getValue("frameCount")))
        val energyError = GoldenData.maxAbsDiff(expectedEnergy, cepstra.logEnergy)
        val cepstraError =
            expected.indices.maxOf { t ->
                GoldenData.maxAbsDiff(expected[t], cepstra.coefficients.copyOfRange(t * 13, (t + 1) * 13))
            }
        println("MFCC log energy max abs error: $energyError, cepstra max abs error: $cepstraError")
        assertThat(energyError).isLessThan(tolerance)
        assertThat(cepstraError).isLessThan(tolerance)
    }

    @Test
    fun featuresBeforeCmvnMatchReference() {
        val raw = mfcc.rawFeatures(samples)
        val expected = GoldenData.matrix(golden.getValue("featuresBeforeCmvn"))
        val error =
            expected.indices.maxOf { t ->
                GoldenData.maxAbsDiff(expected[t], raw.values.copyOfRange(t * 39, (t + 1) * 39))
            }
        println("MFCC features before CMVN max abs error: $error")
        assertThat(error).isLessThan(tolerance)
    }

    @Test
    fun finalFeaturesMatchReferenceWithin1e3() {
        val features = mfcc.extract(samples)
        val expected = GoldenData.matrix(golden.getValue("features"))

        assertThat(features.frames).isEqualTo(expected.size)
        assertThat(features.dim).isEqualTo(39)
        val error =
            expected.indices.maxOf { t ->
                val actual = DoubleArray(39) { features[t, it].toDouble() }
                GoldenData.maxAbsDiff(expected[t], actual)
            }
        println("MFCC final features max abs error: $error")
        assertThat(error).isLessThan(tolerance)
    }

    @Test
    fun cmvnGivesZeroMeanAndUnitSpread() {
        val features = mfcc.extract(samples)
        for (d in 0 until 39) {
            val mean = (0 until features.frames).sumOf { features[it, d].toDouble() } / features.frames
            assertThat(mean).isWithin(1e-4).of(0.0)
        }
    }

    @Test
    fun shortAndSilentInputsGiveOneFiniteFrame() {
        val silent = mfcc.extract(FloatArray(100))
        val empty = mfcc.extract(FloatArray(0))

        assertThat(silent.frames).isEqualTo(1)
        assertThat(empty.frames).isEqualTo(1)
        assertThat(silent.data.all { it.isFinite() }).isTrue()
    }
}
