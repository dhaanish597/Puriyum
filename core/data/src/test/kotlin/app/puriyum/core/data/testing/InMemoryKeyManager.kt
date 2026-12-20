package app.puriyum.core.data.testing

import app.puriyum.core.data.keys.KeyManager
import java.security.SecureRandom
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * A [KeyManager] that keeps a random AES-256 key in memory.
 *
 * For tests only: the key is not protected by hardware and is lost with the process.
 */
class InMemoryKeyManager : KeyManager {
    private var key: SecretKey? = null

    /** How many times [deleteKeys] has been called. */
    var deleteCount: Int = 0
        private set

    /** True while a key exists. */
    val hasKey: Boolean get() = key != null

    @Synchronized
    override fun masterKey(): SecretKey {
        val existing = key
        if (existing != null) return existing
        val bytes = ByteArray(KEY_BYTES).also { SecureRandom().nextBytes(it) }
        return SecretKeySpec(bytes, "AES").also { key = it }
    }

    @Synchronized
    override fun deleteKeys() {
        key = null
        deleteCount += 1
    }

    private companion object {
        const val KEY_BYTES = 32
    }
}
