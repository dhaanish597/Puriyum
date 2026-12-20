# `:core:speech` (Android library)

## Purpose

Platform adapters for authorized speech output (Tamil/English Android TTS and family-voice clip playback) and on-device live captions.

## Public API

- `SpeechOutput` (`AndroidSpeechOutput`): sole speech boundary accepting only a `SpeakAuthorization` token (INV-01), emitting `SpeechEvent` updates, applying slower rate for critical phrases, awaiting TTS init status before selecting Tamil or English fallback, recording history only after playback or synthesis completes, and never logging phrase text.
- `FamilyVoiceResolver`, `SpeechSettingsProvider`, `SpeechHistoryRecorder`: host callbacks wired by `:app` via Hilt so this module stays independent of `:core:data`.
- `CaptionEngine` (`AndroidOnDeviceCaptionEngine`), `CaptionBackoffPolicy`, `CaptionAvailabilityResolver`: on-device `SpeechRecognizer` wrapper (API 31+ / 33+ model download, API 34+ `ModelDownloadListener`) with 300 ms silence restart, bounded exponential backoff for hard errors, and `en-IN` fallback.
- `SpeechModule`: Hilt bindings for `SpeechOutput` and `CaptionEngine`. Internal collaborators (`TtsEngine`, `AndroidTtsEngine`, `AudioFocusController`, `AndroidAudioFocusController`, `DefaultSpeechOutput`) are not exposed or bound.

## Dependencies

`:core:recognition`, `:core:audio`, `kotlinx-coroutines-android`, Hilt.

## Notes

`:app` must provide Hilt bindings for `FamilyVoiceResolver`, `SpeechSettingsProvider`, and `SpeechHistoryRecorder`. No network imports or permissions are used (INV-04, INV-07).
