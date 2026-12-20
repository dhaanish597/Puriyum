package app.puriyum.core.data.keys

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

/** Thrown when the stored database key cannot be created or decrypted, for example after the master key was lost. */
public class DatabaseKeyException(
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)

/**
 * The SQLCipher passphrase: 32 random bytes encrypted with the master key and stored at
 * `filesDir/keys/db.key.enc` as `[iv(12)][ciphertext+tag]` (source of truth 18.3).
 *
 * @param keyManager Supplies the master key.
 * @param keyFile The encrypted key file.
 * @param random Source of the passphrase bytes.
 */
public class DatabaseKey(
    private val keyManager: KeyManager,
    private val keyFile: File,
    private val random: SecureRandom = SecureRandom(),
) {
    /**
     * Returns a fresh copy of the passphrase, creating and storing it on the first call. The caller owns the
     * array and must zero it with [ByteArray.fill] when done, or use [use].
     *
     * @throws DatabaseKeyException when the file cannot be read, written or decrypted.
     */
    @Synchronized
    public fun load(): ByteArray = if (keyFile.exists()) decryptStored() else createAndStore()

    /** Runs [block] with the passphrase and zeroes the array afterwards, even when [block] throws. */
    public fun <T> use(block: (ByteArray) -> T): T {
        val passphrase = load()
        try {
            return block(passphrase)
        } finally {
            passphrase.fill(0)
        }
    }

    private fun createAndStore(): ByteArray {
        val passphrase = ByteArray(PASSPHRASE_BYTES).also { random.nextBytes(it) }
        val temp = File("${keyFile.path}$TEMP_SUFFIX")
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, keyManager.masterKey())
            val blob = cipher.iv + cipher.doFinal(passphrase)
            keyFile.parentFile?.mkdirs()
            temp.writeBytes(blob)
            Files.move(temp.toPath(), keyFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            return passphrase
        } catch (e: GeneralSecurityException) {
            temp.delete()
            passphrase.fill(0)
            throw DatabaseKeyException("Could not encrypt the database key", e)
        } catch (e: IOException) {
            temp.delete()
            passphrase.fill(0)
            throw DatabaseKeyException("Could not store the database key", e)
        }
    }

    private fun decryptStored(): ByteArray =
        try {
            val blob = keyFile.readBytes()
            if (blob.size <= IV_BYTES) {
                throw DatabaseKeyException("Database key file is truncated")
            }
            decryptBlob(blob)
        } catch (e: GeneralSecurityException) {
            throw DatabaseKeyException("Could not decrypt the database key", e)
        } catch (e: IOException) {
            throw DatabaseKeyException("Could not read the database key", e)
        }

    private fun decryptBlob(blob: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(TAG_BITS, blob, 0, IV_BYTES)
        cipher.init(Cipher.DECRYPT_MODE, keyManager.masterKey(), spec)
        return cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES)
    }

    private companion object {
        const val PASSPHRASE_BYTES = 32
        const val IV_BYTES = 12
        const val TAG_BITS = 128
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TEMP_SUFFIX = ".tmp"
    }
}
