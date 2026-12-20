package app.puriyum.core.ml

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** Outcome of resolving and verifying a packaged model file. */
public sealed interface ModelLoadResult {
    /**
     * The model file exists at [file], matches [entry]'s expected byte size and SHA-256 checksum,
     * and is ready to open with ONNX Runtime.
     */
    public data class Loaded(
        val file: File,
        val entry: ModelEntry,
    ) : ModelLoadResult

    /** The requested model or manifest entry is not packaged in this build (for example fp32 in generic). */
    public data class Missing(
        val fileName: String,
    ) : ModelLoadResult

    /** The extracted file failed SHA-256 verification against the manifest. */
    public data class ChecksumMismatch(
        val fileName: String,
        val expected: String,
        val actual: String,
    ) : ModelLoadResult

    /** An I/O error prevented reading, copying or verifying the model file. */
    public data class IoError(
        val fileName: String,
        val message: String,
    ) : ModelLoadResult
}

/**
 * Pure-JVM helpers for SHA-256 verification and safe copy-if-changed extraction of model files.
 *
 * Separated from Android `AssetManager` so unit tests can exercise good, tampered and missing
 * model flows without a device or Robolectric.
 */
public object ModelFileVerifier {
    private const val COPY_BUFFER_BYTES: Int = 8_192
    private const val BYTE_HEX_MASK: Int = 0xFF
    private const val NIBBLE_BITS: Int = 4
    private const val LOW_NIBBLE_MASK: Int = 0x0F
    private const val HEX_DIGITS: String = "0123456789abcdef"

    /** Computes the lowercase hex SHA-256 digest of all bytes in [stream]. Does not close [stream]. */
    public fun sha256Hex(stream: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var read = stream.read(buffer)
        while (read != -1) {
            if (read > 0) digest.update(buffer, 0, read)
            read = stream.read(buffer)
        }
        return digest.digest().toLowerHex()
    }

    /** Computes the lowercase hex SHA-256 digest of [file]. */
    public fun sha256Hex(file: File): String = file.inputStream().use { sha256Hex(it) }

    /**
     * Checks whether [fileName] is a single safe file name with no directory traversal components.
     */
    public fun isSafeFileName(fileName: String): Boolean =
        fileName.isNotBlank() &&
            !fileName.contains('\u0000') &&
            !fileName.contains('/') &&
            !fileName.contains('\\') &&
            fileName != "." &&
            !fileName.contains("..")

    /**
     * Verifies an existing local [file] against [entry]'s expected size and SHA-256 checksum.
     *
     * Returns [ModelLoadResult.Missing] if [file] does not exist, [ModelLoadResult.ChecksumMismatch]
     * if size or digest differs, or [ModelLoadResult.Loaded] if valid.
     */
    public fun verifyExistingFile(file: File, entry: ModelEntry): ModelLoadResult {
        if (!isSafeFileName(entry.file)) {
            return ModelLoadResult.IoError(entry.file, "Unsafe model file name")
        }
        if (!file.isFile) {
            return ModelLoadResult.Missing(entry.file)
        }
        return try {
            val actual = sha256Hex(file)
            if (file.length() == entry.sizeBytes && actual.equals(entry.sha256, ignoreCase = true)) {
                ModelLoadResult.Loaded(file, entry)
            } else {
                ModelLoadResult.ChecksumMismatch(entry.file, entry.sha256.lowercase(), actual)
            }
        } catch (e: IOException) {
            ModelLoadResult.IoError(entry.file, e.message ?: "Failed to verify model file")
        }
    }

    /**
     * Ensures [targetFile] holds the verified bytes for [entry].
     *
     * If [targetFile] already exists with the expected size and SHA-256 digest, it is reused without
     * copying. Otherwise bytes are streamed from [openAsset] into a temporary sibling file, hashed
     * while copying, checked against [entry], and atomically renamed into place. A mismatch deletes
     * the temporary file and never leaves unverified bytes at [targetFile].
     */
    public fun copyAndVerify(
        entry: ModelEntry,
        targetFile: File,
        openAsset: () -> InputStream?,
    ): ModelLoadResult =
        when {
            !isSafeFileName(entry.file) -> ModelLoadResult.IoError(entry.file, "Unsafe model file name")
            isAlreadyValid(targetFile, entry) -> ModelLoadResult.Loaded(targetFile, entry)
            else -> copyFromAsset(entry, targetFile, openAsset)
        }

    private fun copyFromAsset(
        entry: ModelEntry,
        targetFile: File,
        openAsset: () -> InputStream?,
    ): ModelLoadResult =
        try {
            val source = openAsset()
            if (source == null) {
                ModelLoadResult.Missing(entry.file)
            } else {
                source.use { copyToTempAndPromote(it, targetFile, entry) }
            }
        } catch (_: FileNotFoundException) {
            ModelLoadResult.Missing(entry.file)
        } catch (e: IOException) {
            ModelLoadResult.IoError(entry.file, e.message ?: "Failed to copy model asset")
        }

    private fun isAlreadyValid(targetFile: File, entry: ModelEntry): Boolean {
        if (!targetFile.isFile || targetFile.length() != entry.sizeBytes) return false
        return try {
            sha256Hex(targetFile).equals(entry.sha256, ignoreCase = true)
        } catch (_: IOException) {
            false
        }
    }

    private fun copyToTempAndPromote(
        source: InputStream,
        targetFile: File,
        entry: ModelEntry,
    ): ModelLoadResult {
        val parent = targetFile.parentFile ?: return ModelLoadResult.IoError(entry.file, "Target has no parent dir")
        if (!parent.exists() && !parent.mkdirs()) {
            return ModelLoadResult.IoError(entry.file, "Could not create models directory")
        }
        val tempFile = File.createTempFile("${targetFile.name}.tmp.", ".tmp", parent)
        var promoted = false
        return try {
            val actualDigest = streamWithSha256(source, tempFile)
            val expectedDigest = entry.sha256.lowercase()
            val digestMatches = actualDigest == expectedDigest && tempFile.length() == entry.sizeBytes
            if (!digestMatches) {
                ModelLoadResult.ChecksumMismatch(entry.file, expectedDigest, actualDigest)
            } else {
                val result = promoteTempFile(tempFile, targetFile, entry)
                promoted = result is ModelLoadResult.Loaded
                result
            }
        } finally {
            if (!promoted) {
                tempFile.delete()
            }
        }
    }

    private fun promoteTempFile(
        tempFile: File,
        targetFile: File,
        entry: ModelEntry,
    ): ModelLoadResult {
        val error =
            when {
                targetFile.exists() && !targetFile.delete() -> "Could not replace existing model file"
                !tempFile.renameTo(targetFile) -> "Could not move verified model file into place"
                else -> null
            }
        return if (error != null) {
            ModelLoadResult.IoError(entry.file, error)
        } else {
            ModelLoadResult.Loaded(targetFile, entry)
        }
    }

    private fun streamWithSha256(source: InputStream, tempFile: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        tempFile.outputStream().use { out ->
            var read = source.read(buffer)
            while (read != -1) {
                if (read > 0) {
                    digest.update(buffer, 0, read)
                    out.write(buffer, 0, read)
                }
                read = source.read(buffer)
            }
            out.flush()
        }
        return digest.digest().toLowerHex()
    }

    private fun ByteArray.toLowerHex(): String {
        val chars = CharArray(size * 2)
        for (i in indices) {
            val value = this[i].toInt() and BYTE_HEX_MASK
            chars[i * 2] = HEX_DIGITS[value ushr NIBBLE_BITS]
            chars[i * 2 + 1] = HEX_DIGITS[value and LOW_NIBBLE_MASK]
        }
        return String(chars)
    }
}

/**
 * Loads `manifest.json` from Android assets and extracts verified ONNX models to
 * `noBackupFilesDir/models/` so model files are excluded from cloud backup (source of truth 22.1).
 *
 * Call methods on a background dispatcher because copying and hashing take several milliseconds.
 */
@Singleton
public class ModelAssetLoader
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val config: MlConfig = MlConfig(),
    ) {
        private val modelsDir: File
            get() = File(context.noBackupFilesDir, config.modelsDirName)

        /** Reads and parses `models/manifest.json` from APK assets, returning null if missing or invalid. */
        public fun loadManifest(): ModelManifest? =
            try {
                val path = "${config.assetModelsDir}/${config.manifestFileName}"
                val raw =
                    context.assets
                        .open(path)
                        .bufferedReader()
                        .use { it.readText() }
                ModelManifest.parse(raw)
            } catch (_: IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }

        /** Returns true if the APK assets contain the file declared for [role] in [manifest]. */
        public fun isAssetPresent(role: String, manifest: ModelManifest? = loadManifest()): Boolean {
            val entry = manifest?.findByRole(role) ?: return false
            if (!ModelFileVerifier.isSafeFileName(entry.file)) return false
            return try {
                val list = context.assets.list(config.assetModelsDir).orEmpty()
                entry.file in list
            } catch (_: IOException) {
                false
            }
        }

        /**
         * Extracts and verifies the model identified by [role] (for example `encoder_int8` or `encoder_fp32`).
         *
         * Missing assets (such as `encoder_fp32` in the generic flavor per D-011) return [ModelLoadResult.Missing].
         */
        public fun loadModel(role: String, manifest: ModelManifest? = loadManifest()): ModelLoadResult {
            val entry = manifest?.findByRole(role) ?: return ModelLoadResult.Missing(role)
            val target = File(modelsDir, entry.file)
            val assetPath = "${config.assetModelsDir}/${entry.file}"
            return ModelFileVerifier.copyAndVerify(entry, target) {
                try {
                    context.assets.open(assetPath)
                } catch (_: FileNotFoundException) {
                    null
                }
            }
        }

        /** Returns the directory under `noBackupFilesDir` reserved for extracted models and QNN caches. */
        public fun modelsDirectory(): File = modelsDir
    }
