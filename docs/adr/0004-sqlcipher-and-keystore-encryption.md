# ADR-0004: SQLCipher database and Android Keystore encryption at rest

## Status

Accepted

## Date

2026-12-20

## Context

Puriyum stores personal voice recordings, extracted audio features, enrolled phrases, history events, caregiver PIN hash and the user's trained voice model on the phone. Even without network access, device theft, backup extraction or filesystem inspection could expose sensitive speech data if stored in plaintext.

## Decision

Encrypt all persisted user data at rest (INV-05):

- **Database**: Room (`puriyum.db`, schema v1 exported to `core/data/schemas/`) is encrypted using `net.zetetic:sqlcipher-android:4.22.0` (`DataModule.provideDatabase`).
- **Master key**: `AndroidKeystoreKeyManager` generates an AES-256-GCM master key under alias `puriyum_master` in `AndroidKeyStore` with `setUserAuthenticationRequired(false)` (users may not manage biometrics) and `setRandomizedEncryptionRequired(true)`.
- **Database passphrase**: `DatabaseKey` creates 32 random bytes, encrypts them with the master key as `[iv(12)][ciphertext+tag]` under `filesDir/keys/db.key.enc`, and decrypts them when opening the database. Per D-015, `DataModule.provideDatabase` does not zero the passphrase array immediately after constructing `SupportOpenHelperFactory(passphrase)` because SQLCipher 4.22.0 keeps that reference without copying it.
- **Audio and feature files**: `EncryptedFileStore` encrypts files under `takes`, `family` and `inbox` using AES-256-GCM.
- **Portable exports**: `ExportCodec` wraps `.puriyum` transfer bundles (`PURM` v1) encrypted with a user-entered 6-digit pairing code and validates schema, size limit (200 MB) and ZIP-slip safety on import.
- **Wipe**: `WipeAllDataUseCase` (INV-06) stops audio, cancels background work, closes the database, deletes database files (including WAL/SHM/journal), data directories, model caches and DataStore files, and deletes the `puriyum_master` key from Android Keystore.

## Consequences

- **Positive**: Voice data, model weights and history remain unreadable without the Android Keystore master key. Deleting the master key during wipe makes any leftover ciphertext unrecoverable. Backups are disabled (`allowBackup="false"`, `fullBackupContent="false"`).
- **Negative**: SQLCipher adds native library size to the APK and requires `noBackupFilesDir`/key handling care. Losing or corrupting the Keystore entry causes `DatabaseKeyException`, requiring re-setup. Passing the unzeroed `ByteArray` into `SupportOpenHelperFactory` (D-015) means the passphrase remains in heap memory while `SupportHelper` holds it.

## Alternatives

- **Plain Room with encrypted audio blobs only**: Rejected because phrase text, family-only words, history timestamps and trained model parameters would stay readable in SQLite.
- **Biometric-locked Keystore key**: Rejected because stroke or cerebral palsy users may not have biometrics enrolled and must be able to speak immediately without unlocking a biometric prompt.
