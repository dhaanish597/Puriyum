package app.puriyum.core.data.usecase

import app.puriyum.core.recognition.Calibration
import app.puriyum.core.recognition.FusionWeights
import app.puriyum.core.recognition.LooMetrics
import app.puriyum.core.recognition.PhraseLooResult
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ModelJsonCodecTest {
    @Test
    fun calibrationRoundTripPreservesAllFieldsIncludingDOovMfcc() {
        val original = sampleCalibration()

        val encoded = ModelJsonCodec.encodeCalibration(original)
        val decoded = ModelJsonCodec.decodeCalibration(encoded)

        assertThat(decoded).isEqualTo(original)
        assertThat(decoded?.dOovMfcc).isEqualTo(1.25f)
    }

    private fun sampleCalibration(): Calibration =
        Calibration(
            weights = FusionWeights(mfcc = 0.25f, embedding = 0.50f, head = 0.25f),
            temperature = 0.85f,
            tauConfident = 0.72f,
            delta = 0.20f,
            tauMin = 0.25f,
            dOov = 0.42f,
            mfccOnly = false,
            loo =
                LooMetrics(
                    top1 = 0.90f,
                    top3 = 1.0f,
                    meanMargin = 0.35f,
                    perPhrase =
                        listOf(
                            PhraseLooResult(
                                phraseId = "water",
                                takes = 2,
                                top1Correct = 2,
                                meanMargin = 0.40f,
                                confusedWith = null,
                            ),
                            PhraseLooResult(
                                phraseId = "pain",
                                takes = 2,
                                top1Correct = 1,
                                meanMargin = 0.30f,
                                confusedWith = "water",
                            ),
                        ),
                ),
            dOovMfcc = 1.25f,
        )

    @Test
    fun metricsRoundTripPreservesAllFields() {
        val original =
            TrainingMetrics(
                encoderId = "whisper-tiny-int8",
                trainDurationMs = 1_234L,
                encodeDurationMs = 5_678L,
                totalTakes = 24,
                phraseCount = 12,
                goodCount = 10,
                weakCount = 2,
                acceleratorProvider = "QNN_HTP",
                isAccelerated = true,
            )

        val encoded = ModelJsonCodec.encodeMetrics(original)
        val decoded = ModelJsonCodec.decodeMetrics(encoded)

        assertThat(decoded).isEqualTo(original)
    }

    @Test
    fun decodeReturnsNullForBlankOrMalformedJson() {
        val badInputs = listOf("", "   ", "{", "{\"weights\":}", "[]", "null")
        badInputs.forEach { raw ->
            assertThat(ModelJsonCodec.decodeCalibration(raw)).isNull()
            assertThat(ModelJsonCodec.decodeMetrics(raw)).isNull()
        }
    }

    @Test
    fun decodeCalibrationAcceptsOlderPayloadWithoutDOovMfccAndUnknownKeys() {
        val legacyJson =
            """
            {
              "weights": {"mfcc": 1.0, "embedding": 0.0, "head": 0.0},
              "temperature": 1.0,
              "tauConfident": 0.8,
              "delta": 0.2,
              "tauMin": 0.25,
              "dOov": 1.5,
              "mfccOnly": true,
              "loo": {"top1": 1.0, "top3": 1.0, "meanMargin": 0.5, "perPhrase": []},
              "futureField": 42
            }
            """.trimIndent()

        val decoded = ModelJsonCodec.decodeCalibration(legacyJson)

        assertThat(decoded).isNotNull()
        assertThat(decoded?.dOovMfcc).isNull()
        assertThat(decoded?.mfccOnly).isTrue()
    }
}
