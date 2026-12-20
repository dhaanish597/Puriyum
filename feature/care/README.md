# `:feature:care`

Caregiver, privacy, history, export/import, and diagnostics screens for Puriyum (M8, plus P1 screens).

## Screens

- `CaregiverPin`: 4-digit PIN gate with PBKDF2 hashing and progressive lockout.
- `Caregiver` (12): phrase stats, weak phrases with reasons, add/re-record actions, 7-day chart, teach inbox, settings, and encrypted `.puriyum` export.
- `TeachPhrase`: record takes (2 normal, 3 critical) for new phrases, family-only words, or re-records and retrain the model.
- `History` (13): day-grouped speak and stayed-quiet log with 30-day auto-delete toggle and safe replay routing through `SelectionAuthorizer`.
- `Privacy` (14): live permission proof from `PackageManager`, offline status rows, navigation links, and destructive wipe flow (INV-06).
- `ImportModel` (P1): pick and decrypt a `.puriyum` transfer bundle via SAF and pairing code.
- `OnDeviceAi` (P1): read-only hardware, execution provider, honest copy (INV-09), and latency ring buffer panel.

## Background Retention

- `HistoryRetentionPolicy` and `HistoryRetentionWorker`: delete history rows older than 30 days when `historyAutoDelete` is enabled.

## Dependencies

`:core:designsystem`, `:core:ui`, `:core:model`, `:core:data`, `:core:audio`, `:core:dsp`, `:core:ml`, `:core:speech`, `:core:recognition`, and WorkManager.
