package app.puriyum.core.data.keys

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [KeyManager] backed by the Android Keystore, alias [MASTER_KEY_ALIAS].
 *
 * The key is AES-256 GCM, needs no user authentication (the person may not manage biometrics) and requires a
 * randomised IV per encryption.
 */
@Singleton
public class AndroidKeystoreKeyManager
    @Inject
    constructor() : KeyManager {
        private val lock = Any()

        override fun masterKey(): SecretKey =
            synchronized(lock) {
                val store = loadStore()
                (store.getKey(MASTER_KEY_ALIAS, null) as? SecretKey) ?: generate()
            }

        override fun deleteKeys() {
            synchronized(lock) {
                val store = loadStore()
                if (store.containsAlias(MASTER_KEY_ALIAS)) store.deleteEntry(MASTER_KEY_ALIAS)
            }
        }

        private fun loadStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

        private fun generate(): SecretKey {
            val spec =
                KeyGenParameterSpec
                    .Builder(MASTER_KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_SIZE_BITS)
                    .setUserAuthenticationRequired(false)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            generator.init(spec)
            return generator.generateKey()
        }

        public companion object {
            /** Keystore alias of the master key. */
            public const val MASTER_KEY_ALIAS: String = "puriyum_master"
            private const val ANDROID_KEYSTORE = "AndroidKeyStore"
            private const val KEY_SIZE_BITS = 256
        }
    }
