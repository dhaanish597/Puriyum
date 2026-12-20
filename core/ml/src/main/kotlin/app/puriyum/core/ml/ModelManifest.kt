package app.puriyum.core.ml

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Schema of `app/src/main/assets/models/manifest.json`.
 *
 * Unknown fields are ignored so manifest metadata can grow without breaking older readers.
 *
 * @property repository Source model repository name.
 * @property revision Pinned commit hash or revision of the source model repository.
 * @property models Encoder model entries described by this manifest.
 */
@Serializable
public data class ModelManifest(
    val repository: String,
    val revision: String,
    val models: List<ModelEntry>,
) {
    /** Returns the first entry whose [ModelEntry.role] matches [role], or null if absent. */
    public fun findByRole(role: String): ModelEntry? = models.firstOrNull { it.role == role }

    /** Parsing helpers for [ModelManifest]. */
    public companion object {
        private val json: Json = Json { ignoreUnknownKeys = true }

        /** Decodes a [ModelManifest] from its raw JSON string. */
        public fun parse(rawJson: String): ModelManifest = json.decodeFromString(serializer(), rawJson)
    }
}

/**
 * Single ONNX model entry from `manifest.json`.
 *
 * @property file Simple file name inside the models directory (no path separators).
 * @property sha256 Expected lowercase hex SHA-256 digest of the model bytes.
 * @property sizeBytes Expected exact size of the model file in bytes.
 * @property licence Licence identifier for attribution.
 * @property role Logical role such as `encoder_int8` or `encoder_fp32`.
 * @property committed Whether the file is expected to be committed in git.
 * @property inputName Name of the ONNX input tensor.
 * @property outputName Name of the ONNX output tensor.
 * @property inputShape Expected input tensor dimensions.
 * @property outputShape Expected output tensor dimensions.
 */
@Serializable
public data class ModelEntry(
    val file: String,
    val sha256: String,
    val sizeBytes: Long,
    val licence: String = "",
    val role: String,
    val committed: Boolean = false,
    val inputName: String = MlConfig.DEFAULT_INPUT_NAME,
    val outputName: String = MlConfig.DEFAULT_OUTPUT_NAME,
    val inputShape: List<Int> = emptyList(),
    val outputShape: List<Int> = emptyList(),
)
