package app.puriyum.core.data.export

import app.puriyum.core.model.PhraseSource
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.file.Paths
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts and decrypts `.puriyum` transfer bundles for offline phone-to-phone migration (source of truth 19.1).
 *
 * File layout: `[magic "PURM"(4)][version(1)][salt(16)][iv(12)][ciphertext+tag]`.
 * Encryption uses AES-256-GCM with the 33-byte header passed as AAD and a key derived via
 * PBKDF2-HMAC-SHA256 from a 6-digit pairing code (16-byte salt, 210,000 iterations).
 * Decryption rejects path traversal (ZIP slip), duplicate entries, oversized payloads (> 200 MB),
 * invalid schemas, and manifest count mismatches.
 *
 * @param random Source of pairing codes, salts, and IVs.
 */
public class ExportCodec(
    private val random: SecureRandom = SecureRandom(),
) {
    /** Generates a uniformly random zero-padded 6-digit pairing code. */
    public fun generatePairingCode(): String =
        random.nextInt(PAIRING_CODE_BOUND).toString().padStart(PAIRING_CODE_LENGTH, '0')

    /** Returns true when [code] is exactly [PAIRING_CODE_LENGTH] ASCII digits. */
    public fun isValidPairingCode(code: String): Boolean =
        code.length == PAIRING_CODE_LENGTH && code.all { it in '0'..'9' }

    /** Validates, zips, and encrypts [bundle] with [pairingCode]. */
    public fun encode(
        bundle: ExportBundle,
        pairingCode: String,
    ): ExportResult {
        val validationError = validateBundleForExport(bundle, pairingCode)
        if (validationError != null) return ExportResult.Failed(validationError)
        return try {
            val zipBytes = buildZip(bundle)
            val encrypted = encryptZip(zipBytes, pairingCode)
            ExportResult.Ok(encrypted)
        } catch (_: IOException) {
            ExportResult.Failed(ExportError.IO)
        } catch (_: GeneralSecurityException) {
            ExportResult.Failed(ExportError.CRYPTO_FAILED)
        }
    }

    /** Validates the header, decrypts [encryptedBytes] with [pairingCode], and validates archive contents. */
    public fun decode(
        encryptedBytes: ByteArray,
        pairingCode: String,
    ): ImportResult {
        val headerError = validateHeaderAndCode(encryptedBytes, pairingCode)
        if (headerError != null) return headerError
        val zipBytes =
            try {
                decryptZip(encryptedBytes, pairingCode)
            } catch (_: GeneralSecurityException) {
                return ImportResult.Failed(ImportError.DECRYPT_FAILED, "Authentication failed")
            }
        return parseAndValidateZip(zipBytes)
    }

    private fun validateBundleForExport(
        bundle: ExportBundle,
        pairingCode: String,
    ): ExportError? {
        val countsMatch = bundle.manifest.counts == actualCounts(bundle)
        val validNames =
            bundle.takes.keys.all(ExportArchive::isSafeWavFileName) &&
                bundle.familyVoices.keys.all(ExportArchive::isSafeWavFileName)
        val contentProblem = ExportValidator.validateContents(bundle.phrases, bundle.familyVoices, bundle.model)
        val totalAudioBytes =
            bundle.takes.values.sumOf { it.size.toLong() } +
                bundle.familyVoices.values.sumOf { it.size.toLong() }
        return when {
            !isValidPairingCode(pairingCode) -> ExportError.INVALID_CODE
            bundle.manifest.format != FORMAT_VERSION || !countsMatch || !validNames -> ExportError.INVALID_BUNDLE
            contentProblem != null -> ExportError.INVALID_BUNDLE
            totalAudioBytes > MAX_UNCOMPRESSED_BYTES -> ExportError.SIZE_LIMIT_EXCEEDED
            else -> null
        }
    }

    private fun actualCounts(bundle: ExportBundle): ExportCounts =
        ExportCounts(
            phrases = bundle.phrases.size,
            takes = bundle.takes.size,
            familyVoices = bundle.familyVoices.size,
            hasModel = bundle.model != null,
        )

    private fun encryptZip(
        zipBytes: ByteArray,
        pairingCode: String,
    ): ByteArray {
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val header = buildHeader(salt, iv)
        val key = deriveKey(pairingCode, salt)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(header)
        val ciphertext = cipher.doFinal(zipBytes)
        return header + ciphertext
    }

    private fun buildHeader(
        salt: ByteArray,
        iv: ByteArray,
    ): ByteArray {
        val header = ByteArray(HEADER_BYTES)
        MAGIC.copyInto(header, destinationOffset = 0)
        header[MAGIC.size] = FORMAT_VERSION.toByte()
        salt.copyInto(header, destinationOffset = SALT_OFFSET)
        iv.copyInto(header, destinationOffset = IV_OFFSET)
        return header
    }

    private fun validateHeaderAndCode(
        bytes: ByteArray,
        pairingCode: String,
    ): ImportResult.Failed? {
        if (!isValidPairingCode(pairingCode)) {
            return ImportResult.Failed(ImportError.INVALID_CODE, "Pairing code must be 6 digits")
        }
        if (bytes.size < MAGIC.size || !bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            return ImportResult.Failed(ImportError.BAD_MAGIC, "Missing PURM magic header")
        }
        return when {
            bytes.size <= MAGIC.size -> {
                ImportResult.Failed(ImportError.INVALID_ARCHIVE, "Export file is truncated")
            }

            bytes[MAGIC.size] != FORMAT_VERSION.toByte() -> {
                ImportResult.Failed(ImportError.UNSUPPORTED_VERSION, "Unsupported export format version")
            }

            bytes.size < HEADER_BYTES + TAG_BYTES -> {
                ImportResult.Failed(ImportError.INVALID_ARCHIVE, "Export file is truncated")
            }

            else -> {
                null
            }
        }
    }

    private fun decryptZip(
        encryptedBytes: ByteArray,
        pairingCode: String,
    ): ByteArray {
        val header = encryptedBytes.copyOfRange(0, HEADER_BYTES)
        val salt = encryptedBytes.copyOfRange(SALT_OFFSET, IV_OFFSET)
        val iv = encryptedBytes.copyOfRange(IV_OFFSET, HEADER_BYTES)
        val key = deriveKey(pairingCode, salt)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(header)
        return cipher.doFinal(encryptedBytes, HEADER_BYTES, encryptedBytes.size - HEADER_BYTES)
    }

    private fun deriveKey(
        pairingCode: String,
        salt: ByteArray,
    ): SecretKeySpec {
        val chars = pairingCode.toCharArray()
        val spec = PBEKeySpec(chars, salt, PBKDF2_ITERATIONS, KEY_BITS)
        var encoded: ByteArray? = null
        try {
            encoded = SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
            return SecretKeySpec(encoded, KEY_ALGORITHM)
        } finally {
            encoded?.fill(0)
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    private fun buildZip(bundle: ExportBundle): ByteArray = ExportArchive.buildZip(bundle)

    private fun parseAndValidateZip(zipBytes: ByteArray): ImportResult = ExportArchive.parseAndValidateZip(zipBytes)

    public companion object {
        /** Four-byte magic header `"PURM"` for transfer archives. */
        public val MAGIC: ByteArray = "PURM".toByteArray(Charsets.US_ASCII)

        /** Current export archive format version. */
        public const val FORMAT_VERSION: Int = 1

        /** Number of digits in a pairing code. */
        public const val PAIRING_CODE_LENGTH: Int = 6

        /** PBKDF2-HMAC-SHA256 iteration count (source of truth 19.1). */
        public const val PBKDF2_ITERATIONS: Int = 210_000

        /** Salt length in bytes. */
        public const val SALT_BYTES: Int = 16

        /** AES-GCM IV length in bytes. */
        public const val IV_BYTES: Int = 12

        /** Header size in bytes: magic(4) + version(1) + salt(16) + iv(12). */
        public const val HEADER_BYTES: Int = 4 + 1 + SALT_BYTES + IV_BYTES

        /** Maximum total uncompressed payload size (200 MB, source of truth 22.3). */
        public const val MAX_UNCOMPRESSED_BYTES: Long = 200L * 1024 * 1024

        /** Maximum number of ZIP entries allowed in an archive. */
        public const val MAX_ENTRIES: Int = 10_000

        /** Recommended file extension for exported bundles. */
        public const val FILE_EXTENSION: String = ".puriyum"

        /** MIME type used when sharing exported bundles offline. */
        public const val MIME_TYPE: String = "application/octet-stream"

        private const val SALT_OFFSET = 4 + 1
        private const val IV_OFFSET = SALT_OFFSET + SALT_BYTES
        private const val TAG_BYTES = 16
        private const val TAG_BITS = 128
        private const val KEY_BITS = 256
        private const val PAIRING_CODE_BOUND = 1_000_000
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val KEY_ALGORITHM = "AES"
    }
}

/** Handles ZIP serialization, path-traversal checks, size limits, and JSON schema validation for [ExportCodec]. */
internal object ExportArchive {
    private const val BUFFER_BYTES = 8 * 1024
    private const val VIRTUAL_ROOT = "/puriyum-export"
    private const val MANIFEST_ENTRY = "manifest.json"
    private const val PHRASES_ENTRY = "phrases.json"
    private const val MODEL_ENTRY = "model.json"
    private const val TAKES_PREFIX = "takes/"
    private const val FAMILY_PREFIX = "family/"
    private val SAFE_WAV_PATTERN = Regex("[A-Za-z0-9][A-Za-z0-9._-]*\\.wav")
    private val json = Json { ignoreUnknownKeys = false }
    private val phraseListSerializer = ListSerializer(ExportPhrase.serializer())

    fun isSafeWavFileName(name: String): Boolean = SAFE_WAV_PATTERN.matches(name)

    fun buildZip(bundle: ExportBundle): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            writeEntry(zip, MANIFEST_ENTRY, json.encodeToString(ExportManifest.serializer(), bundle.manifest))
            writeEntry(zip, PHRASES_ENTRY, json.encodeToString(phraseListSerializer, bundle.phrases))
            bundle.model?.let {
                writeEntry(zip, MODEL_ENTRY, json.encodeToString(ExportModel.serializer(), it))
            }
            bundle.takes.toSortedMap().forEach { (name, bytes) -> writeBinaryEntry(zip, "$TAKES_PREFIX$name", bytes) }
            bundle.familyVoices.toSortedMap().forEach { (name, bytes) ->
                writeBinaryEntry(zip, "$FAMILY_PREFIX$name", bytes)
            }
        }
        return out.toByteArray()
    }

    fun parseAndValidateZip(zipBytes: ByteArray): ImportResult =
        when (val entries = readZipEntries(zipBytes)) {
            is ArchiveReadResult.Failed -> entries.failure
            is ArchiveReadResult.Ok -> assembleBundle(entries.entries)
        }

    private fun writeEntry(
        zip: ZipOutputStream,
        entryName: String,
        content: String,
    ) {
        writeBinaryEntry(zip, entryName, content.toByteArray(Charsets.UTF_8))
    }

    private fun writeBinaryEntry(
        zip: ZipOutputStream,
        entryName: String,
        bytes: ByteArray,
    ) {
        zip.putNextEntry(ZipEntry(entryName))
        zip.write(bytes)
        zip.closeEntry()
    }

    private fun readZipEntries(zipBytes: ByteArray): ArchiveReadResult {
        val entries = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0L
        return try {
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
                readAllZipEntries(zip, entries) { added ->
                    totalBytes += added
                    totalBytes <= ExportCodec.MAX_UNCOMPRESSED_BYTES
                }
            }
        } catch (_: ZipException) {
            ArchiveReadResult.Failed(ImportResult.Failed(ImportError.INVALID_ARCHIVE, "Malformed ZIP archive"))
        } catch (_: IOException) {
            ArchiveReadResult.Failed(ImportResult.Failed(ImportError.IO, "Could not read ZIP archive"))
        }
    }

    private fun readAllZipEntries(
        zip: ZipInputStream,
        entries: MutableMap<String, ByteArray>,
        withinTotalLimit: (Long) -> Boolean,
    ): ArchiveReadResult {
        var entry = zip.nextEntry
        while (entry != null) {
            val check = validateZipEntry(entry, entries)
            if (check != null) return ArchiveReadResult.Failed(check)
            val content =
                readBoundedEntry(zip, withinTotalLimit)
                    ?: return ArchiveReadResult.Failed(
                        ImportResult.Failed(ImportError.SIZE_LIMIT_EXCEEDED, "Archive exceeds 200 MB limit"),
                    )
            entries[entry.name] = content
            zip.closeEntry()
            entry = zip.nextEntry
        }
        return ArchiveReadResult.Ok(entries)
    }

    private fun validateZipEntry(
        entry: ZipEntry,
        seen: Map<String, ByteArray>,
    ): ImportResult.Failed? {
        val name = entry.name
        return when {
            seen.size >= ExportCodec.MAX_ENTRIES -> {
                ImportResult.Failed(ImportError.SIZE_LIMIT_EXCEEDED, "Too many archive entries")
            }

            entry.isDirectory || !isSafeArchivePath(name) -> {
                ImportResult.Failed(ImportError.UNSAFE_ENTRY, "Unsafe archive entry: $name")
            }

            !isAllowedEntryPath(name) -> {
                ImportResult.Failed(ImportError.UNSAFE_ENTRY, "Unexpected archive entry: $name")
            }

            seen.containsKey(name) -> {
                ImportResult.Failed(ImportError.INVALID_ARCHIVE, "Duplicate archive entry: $name")
            }

            else -> {
                null
            }
        }
    }

    private fun readBoundedEntry(
        zip: ZipInputStream,
        withinTotalLimit: (Long) -> Boolean,
    ): ByteArray? {
        val buffer = ByteArray(BUFFER_BYTES)
        val out = ByteArrayOutputStream()
        var read = zip.read(buffer)
        while (read >= 0) {
            if (!withinTotalLimit(read.toLong())) return null
            out.write(buffer, 0, read)
            read = zip.read(buffer)
        }
        return out.toByteArray()
    }

    private fun assembleBundle(entries: Map<String, ByteArray>): ImportResult {
        val manifest = parseManifest(entries[MANIFEST_ENTRY])
        val phrases = parsePhrases(entries[PHRASES_ENTRY])
        val modelBytes = entries[MODEL_ENTRY]
        val model = modelBytes?.let { parseModel(it) }
        return when {
            manifest == null -> {
                ImportResult.Failed(ImportError.INVALID_MANIFEST, "Missing or invalid manifest.json")
            }

            manifest.format != ExportCodec.FORMAT_VERSION -> {
                ImportResult.Failed(ImportError.UNSUPPORTED_VERSION, "Unsupported manifest format")
            }

            phrases == null -> {
                ImportResult.Failed(ImportError.INVALID_SCHEMA, "Missing or invalid phrases.json")
            }

            modelBytes != null && model == null -> {
                ImportResult.Failed(ImportError.INVALID_SCHEMA, "Invalid model.json")
            }

            else -> {
                finishBundle(manifest, phrases, model, entries)
            }
        }
    }

    private fun finishBundle(
        manifest: ExportManifest,
        phrases: List<ExportPhrase>,
        model: ExportModel?,
        entries: Map<String, ByteArray>,
    ): ImportResult {
        val takes = entries.filterKeys { it.startsWith(TAKES_PREFIX) }.mapKeys { it.key.removePrefix(TAKES_PREFIX) }
        val family = entries.filterKeys { it.startsWith(FAMILY_PREFIX) }.mapKeys { it.key.removePrefix(FAMILY_PREFIX) }
        val contentProblem = ExportValidator.validateContents(phrases, family, model)
        val actual = ExportCounts(phrases.size, takes.size, family.size, model != null)
        return when {
            contentProblem != null -> {
                ImportResult.Failed(ImportError.INVALID_SCHEMA, contentProblem)
            }

            manifest.counts != actual -> {
                ImportResult.Failed(ImportError.COUNT_MISMATCH, "Manifest counts do not match archive entries")
            }

            else -> {
                ImportResult.Ok(ExportBundle(manifest, phrases, takes, family, model))
            }
        }
    }

    private fun parseManifest(bytes: ByteArray?): ExportManifest? =
        bytes?.let { decodeOrNull(ExportManifest.serializer(), it) }

    private fun parsePhrases(bytes: ByteArray?): List<ExportPhrase>? =
        bytes?.let { decodeOrNull(phraseListSerializer, it) }

    private fun parseModel(bytes: ByteArray): ExportModel? = decodeOrNull(ExportModel.serializer(), bytes)

    private fun <T> decodeOrNull(
        serializer: kotlinx.serialization.KSerializer<T>,
        bytes: ByteArray,
    ): T? =
        try {
            json.decodeFromString(serializer, bytes.toString(Charsets.UTF_8))
        } catch (_: SerializationException) {
            null
        }

    private fun isSafeArchivePath(name: String): Boolean {
        val hasForbiddenChars = name.isEmpty() || name.startsWith('/') || name.contains('\\')
        if (hasForbiddenChars || name.contains('\u0000')) return false
        val segments = name.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) return false
        val root = Paths.get(VIRTUAL_ROOT).normalize()
        return root.resolve(name).normalize().startsWith(root)
    }

    private fun isAllowedEntryPath(name: String): Boolean =
        when {
            name == MANIFEST_ENTRY || name == PHRASES_ENTRY || name == MODEL_ENTRY -> true
            name.startsWith(TAKES_PREFIX) -> isSafeWavFileName(name.removePrefix(TAKES_PREFIX))
            name.startsWith(FAMILY_PREFIX) -> isSafeWavFileName(name.removePrefix(FAMILY_PREFIX))
            else -> false
        }

    private sealed interface ArchiveReadResult {
        data class Ok(
            val entries: Map<String, ByteArray>,
        ) : ArchiveReadResult

        data class Failed(
            val failure: ImportResult.Failed,
        ) : ArchiveReadResult
    }
}

/** Validates phrase metadata, family voice references, and model head payloads for [ExportCodec]. */
internal object ExportValidator {
    private val ALLOWED_SOURCES = PhraseSource.entries.map { it.name }.toSet()

    fun validateContents(
        phrases: List<ExportPhrase>,
        familyVoices: Map<String, ByteArray>,
        model: ExportModel?,
    ): String? = validatePhrases(phrases, familyVoices) ?: model?.let(::validateModel)

    private fun validatePhrases(
        phrases: List<ExportPhrase>,
        familyVoices: Map<String, ByteArray>,
    ): String? {
        val seenIds = HashSet<String>(phrases.size)
        for (phrase in phrases) {
            val problem = validatePhrase(phrase, seenIds, familyVoices)
            if (problem != null) return problem
        }
        return null
    }

    private fun validatePhrase(
        phrase: ExportPhrase,
        seenIds: MutableSet<String>,
        familyVoices: Map<String, ByteArray>,
    ): String? {
        val familyFile = phrase.familyVoiceFile
        return when {
            phrase.id.isBlank() || phrase.textTa.isBlank() || phrase.categoryId.isBlank() -> {
                "Phrase has blank id, textTa, or categoryId"
            }

            !seenIds.add(phrase.id) -> {
                "Duplicate phrase ids"
            }

            phrase.source !in ALLOWED_SOURCES -> {
                "Invalid phrase source: ${phrase.source}"
            }

            familyFile != null && !ExportArchive.isSafeWavFileName(familyFile) -> {
                "Unsafe family voice file name: $familyFile"
            }

            familyFile != null && !familyVoices.containsKey(familyFile) -> {
                "Missing family voice file: $familyFile"
            }

            else -> {
                null
            }
        }
    }

    private fun validateModel(model: ExportModel): String? {
        val weights = decodeBase64(model.headWeightsBase64) ?: return "Invalid headWeightsBase64"
        val bias = decodeBase64(model.headBiasBase64) ?: return "Invalid headBiasBase64"
        val classes = model.phraseOrder.size
        val aligned = weights.size % Float.SIZE_BYTES == 0 && bias.size % Float.SIZE_BYTES == 0
        val expectedBiasBytes = classes.toLong() * Float.SIZE_BYTES
        val consistentShape =
            if (classes == 0) {
                weights.isEmpty() && bias.isEmpty()
            } else {
                bias.size.toLong() == expectedBiasBytes &&
                    weights.isNotEmpty() &&
                    (weights.size / Float.SIZE_BYTES) % classes == 0
            }
        return if (!aligned || !consistentShape) {
            "Inconsistent model head dimensions"
        } else {
            null
        }
    }

    private fun decodeBase64(value: String): ByteArray? =
        try {
            Base64.getDecoder().decode(value)
        } catch (_: IllegalArgumentException) {
            null
        }
}
