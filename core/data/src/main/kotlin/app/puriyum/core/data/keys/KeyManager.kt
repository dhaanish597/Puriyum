package app.puriyum.core.data.keys

import javax.crypto.SecretKey

/**
 * Owner of the master AES-256-GCM key (source of truth 18.3).
 *
 * The master key encrypts the database passphrase and every audio file. Production uses the Android Keystore
 * ([AndroidKeystoreKeyManager]); tests use an in-memory key because Robolectric has no Keystore.
 */
public interface KeyManager {
    /** Returns the master key, creating it on first use. The key never leaves the Keystore in production. */
    public fun masterKey(): SecretKey

    /** Deletes the master key. Anything encrypted with it becomes unreadable (INV-06). */
    public fun deleteKeys()
}
