# `:core:data` (Android library)

## Purpose

Room with SQLCipher, DAOs, repositories, `EncryptedFileStore`, `KeyManager`, DataStore settings, seed loader, export and import codec, the use cases that span modules, and `WipeAllDataUseCase`.

## Public API

Planned (milestone M5). Nothing is implemented in the skeleton.

## Dependencies

`:core:model`, `:core:recognition`. It never depends on `:core:ml` (see D-004).

## Notes

Recordings, features and the model are encrypted at rest (INV-05). Explicit API mode is on.
