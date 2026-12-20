package app.puriyum.core.data.usecase

import app.puriyum.core.recognition.Calibration
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Aggregated metrics persisted as JSON in `VoiceModel.metrics` (source of truth 17 and 18.1).
 *
 * Contains no audio, embeddings, or phrase text.
 *
 * @property encoderId Identifier of the encoder used for training, or `"mfcc-only"`.
 * @property trainDurationMs Wall-clock duration of personal head training in milliseconds.
 * @property encodeDurationMs Wall-clock duration of feature extraction and encoding in milliseconds.
 * @property totalTakes Total number of takes included in training.
 * @property phraseCount Number of phrases represented in the trained model.
 * @property goodCount Number of phrases rated `GOOD` after calibration.
 * @property weakCount Number of phrases rated `WEAK` after calibration.
 * @property acceleratorProvider Provider id reported by the active encoder (for example `QNN_HTP`, `XNNPACK`, `NONE`).
 * @property isAccelerated True only when an NPU or GPU delegate was active during encoding (INV-09).
 */
@Serializable
public data class TrainingMetrics(
    val encoderId: String,
    val trainDurationMs: Long,
    val encodeDurationMs: Long,
    val totalTakes: Int,
    val phraseCount: Int,
    val goodCount: Int,
    val weakCount: Int,
    val acceleratorProvider: String,
    val isAccelerated: Boolean,
)

/**
 * Pure JSON codec for [Calibration] (including `dOovMfcc`) and [TrainingMetrics].
 *
 * Decode functions return `null` on blank or malformed JSON instead of throwing.
 */
public object ModelJsonCodec {
    private val json: Json = Json { ignoreUnknownKeys = true }

    /** Encodes [calibration] (including `dOovMfcc`) as a JSON string. */
    public fun encodeCalibration(calibration: Calibration): String =
        json.encodeToString(Calibration.serializer(), calibration)

    /** Decodes a [Calibration] JSON string, returning `null` if blank or malformed. */
    public fun decodeCalibration(raw: String): Calibration? =
        if (raw.isBlank()) {
            null
        } else {
            try {
                json.decodeFromString(Calibration.serializer(), raw)
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }

    /** Encodes [metrics] as a JSON string. */
    public fun encodeMetrics(metrics: TrainingMetrics): String =
        json.encodeToString(TrainingMetrics.serializer(), metrics)

    /** Decodes a [TrainingMetrics] JSON string, returning `null` if blank or malformed. */
    public fun decodeMetrics(raw: String): TrainingMetrics? =
        if (raw.isBlank()) {
            null
        } else {
            try {
                json.decodeFromString(TrainingMetrics.serializer(), raw)
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }
}
