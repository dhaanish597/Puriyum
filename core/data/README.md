# `:core:data` (Android library)

## Purpose

Encrypted persistence, repositories, settings, seed loading, offline transfer archive codec, caregiver PIN hashing, and full data wipe for Puriyum.

## Public API

- Keys and files: `KeyManager`, `AndroidKeystoreKeyManager`, `DatabaseKey`, `DatabaseKeyException`, `EncryptedFileStore`, `StoreDirectory`, `FileStoreResult`.
- Repositories and time: `ProfileRepository`, `PhraseRepository`, `TakeRepository`, `VoiceModelRepository`, `PhraseQualityRepository`, `HistoryRepository`, `TeachInboxRepository`, `TimeSource`.
- Settings and PIN: `SettingsRepository`, `Settings`, `OnboardingStep`, `AcceleratorChoice`, `PinHasher`, `CaregiverPin`.
- Codec, seed, storage, wipe, DI: `FloatCodec`, `ExportCodec`, `ExportBundle`, `ExportResult`, `ImportResult`, `SeedPackLoader`, `StorageCheck`, `WipeAllDataUseCase`, `WipeHook`, `WipePaths`, `DatabaseCloser`, `IoDispatcher`.

## Dependencies

`:core:model`, `:core:recognition`, `:core:dsp`, Room, SQLCipher, DataStore, Hilt, kotlinx-serialization. Never depends on `:core:ml` (see D-004).

## Notes

Recordings, features, and the database are encrypted at rest (INV-05). `WipeAllDataUseCase` removes data, preferences, and keys (INV-06). Explicit API mode is strict; Room schemas export to `core/data/schemas/`.
