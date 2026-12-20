package app.puriyum.core.data.files

import app.puriyum.core.data.keys.KeyManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.spec.GCMParameterSpec

/** Folders of the encrypted store, all under the app's private `filesDir`. */
public enum class StoreDirectory(
    /** Folder name below the store root. */
    public val folderName: String,
) {
    /** Enrolment and confirmed-use takes (`takes/{takeId}.wav.enc`). */
    TAKES("takes"),

    /** Family voice recordings. */
    FAMILY("family"),

    /** Teach inbox recordings. */
    INBOX("inbox"),
}

/** Why a store operation failed. */
public enum class FileStoreError {
    /** No such file. */
    NOT_FOUND,

    /** The file does not start with the Puriyum magic bytes. */
    BAD_MAGIC,

    /** The file format version is not supported. */
    UNSUPPORTED_VERSION,

    /** The file is truncated or its authentication tag does not match: it was modified or the key is wrong. */
    CORRUPT,

    /** The file name is not a plain file name (path separators are rejected). */
    INVALID_NAME,

    /** The disk could not be read or written. */
    IO,
}

/** Result of a store operation. */
public sealed interface FileStoreResult<out T> {
    /** The operation worked and produced [value]. */
    public data class Ok<T>(
        val value: T,
    ) : FileStoreResult<T>

    /** The operation failed for [error]. */
    public data class Failed(
        val error: FileStoreError,
    ) : FileStoreResult<Nothing>
}

/**
 * Encrypts files with AES-256-GCM using the master key (INV-05, source of truth 11.5 and 18.3).
 *
 * File layout: `[magic "PURI"(4)][version(1)][iv(12)][ciphertext+tag]`. Every file gets its own IV from the
 * cipher, so one key never encrypts two files under the same IV. Writes go to a temporary file first and are
 * renamed, so a crash never leaves a half-written file under the final name.
 *
 * @param root Directory that holds the [StoreDirectory] folders, normally `filesDir`.
 * @param keyManager Supplies the master key.
 */
public class EncryptedFileStore(
    private val root: File,
    private val keyManager: KeyManager,
) {
    /** Encrypts [plaintext] into `directory/name`, replacing any existing file. */
    public fun write(
        directory: StoreDirectory,
        name: String,
        plaintext: ByteArray,
    ): FileStoreResult<Unit> {
        if (!isPlainName(name)) return FileStoreResult.Failed(FileStoreError.INVALID_NAME)
        val folder = folder(directory)
        val target = File(folder, name)
        val temp = File(folder, "$name$TEMP_SUFFIX")
        return try {
            folder.mkdirs()
            writeEncrypted(temp, plaintext)
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            FileStoreResult.Ok(Unit)
        } catch (_: IOException) {
            temp.delete()
            FileStoreResult.Failed(FileStoreError.IO)
        } catch (_: GeneralSecurityException) {
            temp.delete()
            FileStoreResult.Failed(FileStoreError.IO)
        }
    }

    /** Decrypts `directory/name`. A modified file fails with [FileStoreError.CORRUPT], never with bad data. */
    public fun read(
        directory: StoreDirectory,
        name: String,
    ): FileStoreResult<ByteArray> {
        if (!isPlainName(name)) return FileStoreResult.Failed(FileStoreError.INVALID_NAME)
        val file = File(folder(directory), name)
        if (!file.isFile) return FileStoreResult.Failed(FileStoreError.NOT_FOUND)
        return try {
            file.inputStream().buffered().use { input -> readEncrypted(input) }
        } catch (_: IOException) {
            FileStoreResult.Failed(FileStoreError.CORRUPT)
        } catch (_: GeneralSecurityException) {
            FileStoreResult.Failed(FileStoreError.CORRUPT)
        }
    }

    /** Deletes `directory/name`. Returns true when a file was removed. */
    public fun delete(
        directory: StoreDirectory,
        name: String,
    ): Boolean = isPlainName(name) && File(folder(directory), name).delete()

    /** Returns true when `directory/name` exists. */
    public fun exists(
        directory: StoreDirectory,
        name: String,
    ): Boolean = isPlainName(name) && File(folder(directory), name).isFile

    /** Lists the stored file names of [directory], sorted. Temporary files are not listed. */
    public fun list(directory: StoreDirectory): List<String> =
        folder(directory)
            .listFiles { file -> file.isFile && !file.name.endsWith(TEMP_SUFFIX) }
            .orEmpty()
            .map { it.name }
            .sorted()

    private fun folder(directory: StoreDirectory): File = File(root, directory.folderName)

    private fun isPlainName(name: String): Boolean = name.isNotEmpty() && NAME_PATTERN.matches(name)

    private fun writeEncrypted(
        file: File,
        plaintext: ByteArray,
    ) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keyManager.masterKey())
        val iv = cipher.iv
        check(iv.size == IV_BYTES) { "Unexpected IV length ${iv.size}" }
        file.outputStream().buffered().use { raw ->
            raw.write(MAGIC)
            raw.write(VERSION)
            raw.write(iv)
            CipherOutputStream(raw, cipher).use { it.write(plaintext) }
        }
    }

    private fun readEncrypted(input: InputStream): FileStoreResult<ByteArray> {
        val header = readUpTo(input, HEADER_BYTES)
        val hasBadMagic =
            header.size >= MAGIC.size && !header.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)
        return when {
            hasBadMagic || header.size < MAGIC.size -> FileStoreResult.Failed(FileStoreError.BAD_MAGIC)
            header.size < HEADER_BYTES -> FileStoreResult.Failed(FileStoreError.CORRUPT)
            header[MAGIC.size] != VERSION.toByte() -> FileStoreResult.Failed(FileStoreError.UNSUPPORTED_VERSION)
            else -> decryptBody(input, header.copyOfRange(MAGIC.size + 1, HEADER_BYTES))
        }
    }

    private fun readUpTo(
        input: InputStream,
        length: Int,
    ): ByteArray {
        val buffer = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val count = input.read(buffer, offset, length - offset)
            if (count < 0) break
            offset += count
        }
        return if (offset == length) buffer else buffer.copyOf(offset)
    }

    private fun decryptBody(
        input: InputStream,
        iv: ByteArray,
    ): FileStoreResult<ByteArray> {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, keyManager.masterKey(), GCMParameterSpec(TAG_BITS, iv))
        val out = ByteArrayOutputStream()
        CipherInputStream(input, cipher).use { it.copyTo(out) }
        return FileStoreResult.Ok(out.toByteArray())
    }

    public companion object {
        /** The four magic bytes "PURI" at the start of every encrypted file. */
        public val MAGIC: ByteArray = "PURI".toByteArray(Charsets.US_ASCII)

        /** Current file format version. */
        public const val VERSION: Int = 1

        /** Length of the per-file IV in bytes. */
        public const val IV_BYTES: Int = 12

        /** Bytes before the ciphertext: magic, version and IV. */
        public const val HEADER_BYTES: Int = 4 + 1 + IV_BYTES

        private const val TAG_BITS = 128
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TEMP_SUFFIX = ".tmp"
        private val NAME_PATTERN = Regex("[A-Za-z0-9][A-Za-z0-9._-]*")
    }
}
