package app.puriyum.core.data.export

import kotlinx.serialization.Serializable

/**
 * Counts stored in [ExportManifest] and verified against actual ZIP entries on import.
 *
 * @property phrases Number of phrases in `phrases.json`.
 * @property takes Number of `.wav` files under `takes/`.
 * @property familyVoices Number of `.wav` files under `family/`.
 * @property hasModel True when `model.json` is included in the bundle.
 */
@Serializable
public data class ExportCounts(
    val phrases: Int,
    val takes: Int,
    val familyVoices: Int,
    val hasModel: Boolean,
)

/**
 * Bundle metadata stored as `manifest.json` inside an exported archive (source of truth 19.1).
 *
 * @property format Export format version, currently 1.
 * @property appVersion App version string that created the export.
 * @property encoderId Identifier of the encoder used for the stored model.
 * @property featureVersion Version of the feature extraction definition.
 * @property createdAt Export timestamp in epoch milliseconds.
 * @property counts Entry counts verified on import.
 */
@Serializable
public data class ExportManifest(
    val format: Int = ExportCodec.FORMAT_VERSION,
    val appVersion: String,
    val encoderId: String,
    val featureVersion: Int,
    val createdAt: Long,
    val counts: ExportCounts,
)

/**
 * Serializable representation of a phrase in `phrases.json`.
 *
 * @property id Stable phrase identifier.
 * @property textTa Displayed Tamil text.
 * @property textEn Displayed English text.
 * @property spokenTa Text spoken by Tamil TTS.
 * @property spokenEn Text spoken by English TTS.
 * @property categoryId Category identifier.
 * @property critical True when safety confirmation is required (INV-02).
 * @property source Origin enum name (`SEED`, `CUSTOM`, `FAMILY_WORD`).
 * @property familyWordLabel Optional label for family-only words.
 * @property active True when the phrase is active on the board.
 * @property familyVoiceFile Optional plain filename under `family/`.
 * @property createdAt Creation time in epoch milliseconds.
 * @property usageCount Number of times spoken.
 */
@Serializable
public data class ExportPhrase(
    val id: String,
    val textTa: String,
    val textEn: String,
    val spokenTa: String,
    val spokenEn: String,
    val categoryId: String,
    val critical: Boolean,
    val source: String,
    val familyWordLabel: String? = null,
    val active: Boolean,
    val familyVoiceFile: String? = null,
    val createdAt: Long,
    val usageCount: Int = 0,
)

/**
 * Optional trained head and calibration stored as `model.json` in the export archive.
 *
 * @property version Model version number.
 * @property createdAt Creation time in epoch milliseconds.
 * @property encoderId Encoder identifier the head was trained on.
 * @property phraseOrder Ordered phrase IDs matching the head output rows.
 * @property headWeightsBase64 Little-endian float32 head weights encoded as Base64.
 * @property headBiasBase64 Little-endian float32 head bias encoded as Base64.
 * @property calibrationJson Calibration JSON owned by `:core:recognition`.
 * @property metricsJson Training metrics JSON owned by `:core:recognition`.
 */
@Serializable
public data class ExportModel(
    val version: Int,
    val createdAt: Long,
    val encoderId: String,
    val phraseOrder: List<String>,
    val headWeightsBase64: String,
    val headBiasBase64: String,
    val calibrationJson: String,
    val metricsJson: String,
)

/**
 * Full decrypted contents of a `.puriyum` transfer bundle (source of truth 19.1).
 *
 * @property manifest Archive metadata and verified counts.
 * @property phrases Exported phrase definitions.
 * @property takes Map of plain `.wav` filename to audio bytes (under `takes/`).
 * @property familyVoices Map of plain `.wav` filename to audio bytes (under `family/`).
 * @property model Optional trained head and calibration JSON.
 */
@Suppress("ArrayInDataClass")
public data class ExportBundle(
    val manifest: ExportManifest,
    val phrases: List<ExportPhrase>,
    val takes: Map<String, ByteArray>,
    val familyVoices: Map<String, ByteArray>,
    val model: ExportModel? = null,
)

/** Errors returned by [ExportCodec.encode]. */
public enum class ExportError {
    /** Pairing code is not exactly 6 ASCII digits. */
    INVALID_CODE,

    /** Bundle metadata, counts, or filenames failed validation. */
    INVALID_BUNDLE,

    /** Total uncompressed payload exceeds the 200 MB safety limit. */
    SIZE_LIMIT_EXCEEDED,

    /** Key derivation or encryption failed. */
    CRYPTO_FAILED,

    /** Writing the ZIP stream failed. */
    IO,
}

/** Result of [ExportCodec.encode]. */
@Suppress("ArrayInDataClass")
public sealed interface ExportResult {
    /** Encrypted `.puriyum` bytes ready for sharing. */
    public data class Ok(
        val bytes: ByteArray,
    ) : ExportResult

    /** Export failed with [error]. */
    public data class Failed(
        val error: ExportError,
    ) : ExportResult
}

/** Errors returned by [ExportCodec.decode]. */
public enum class ImportError {
    /** Pairing code is not exactly 6 ASCII digits. */
    INVALID_CODE,

    /** Header does not start with the `"PURM"` magic bytes. */
    BAD_MAGIC,

    /** File format version is not supported. */
    UNSUPPORTED_VERSION,

    /** Decryption or authentication tag verification failed (wrong code or tampered file). */
    DECRYPT_FAILED,

    /** Archive contained an unsafe path (for example `..`, leading `/`, or unexpected directory). */
    UNSAFE_ENTRY,

    /** Archive is truncated, malformed, or contains duplicate entries. */
    INVALID_ARCHIVE,

    /** `manifest.json` is missing, malformed, or has an unsupported format version. */
    INVALID_MANIFEST,

    /** `phrases.json` or `model.json` is missing or fails schema validation. */
    INVALID_SCHEMA,

    /** Actual entry counts do not match `manifest.counts`. */
    COUNT_MISMATCH,

    /** Archive exceeds entry count or uncompressed size limits (200 MB). */
    SIZE_LIMIT_EXCEEDED,

    /** Reading the decrypted archive failed. */
    IO,
}

/** Result of [ExportCodec.decode]. */
public sealed interface ImportResult {
    /** Decrypted and validated bundle. */
    public data class Ok(
        val bundle: ExportBundle,
    ) : ImportResult

    /** Import failed with [error] and optional plain-English [detail]. */
    public data class Failed(
        val error: ImportError,
        val detail: String = "",
    ) : ImportResult
}
