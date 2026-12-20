# Changelog

All notable changes to Puriyum are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project uses Semantic Versioning with pre-release labels for prototype builds.

## [0.1.0-prototype] - 2026-12-20

First complete offline prototype covering milestones M0 through M9. Built and verified on macOS (Apple silicon, host JVM). Android device timings and real dysarthric speaker accuracy are not yet measured.

### Added

- **M0 Environment**: Documented local toolchain (JDK 17, Android SDK `platforms;android-37.0`, `build-tools;37.0.0`, `platform-tools`, Python 3.12 `.venv/`, `espeak-ng` with Tamil voice).
- **M1 Skeleton**: Multi-module Gradle 9.9.4 / AGP 9.5.3 / Kotlin 2.4.21 project with 14 app/library/tool modules, `build-logic` convention plugins, `:tools:detekt-rules` custom rules (`NoNonNullAssertion`, `NoRunBlocking`, `NoHardcodedComposeText`), Spotless/ktlint, Lint error checks, Kover gates, `verifyNoNetworkPermissions`, `verifyExportedComponents`, `verifyModuleDependencies`, CI workflow (`.github/workflows/ci.yml`, not yet run), `LICENSE`, `NOTICE`, model download/verification script (`scripts/fetch_models.sh`), prototype unpacker (`scripts/unpack_prototype.py`), mel filter export and golden test data generator (`scripts/golden/generate_golden.py`).
- **M2 DSP core (`:core:dsp`)**: Radix-2 and Bluestein FFT, MFCC (matching `python_speech_features`, D-010), Whisper log-mel with partial-frame optimization, energy VAD trimmer, normaliser, take quality checks, diagonal-banded DTW (D-012), WAV IO, half-float codec, resampler and augmentations. 86 unit tests, 99.8% line coverage.
- **M3 Design system (`:core:designsystem`, `:core:ui`)**: 20 colour tokens, 8 typography styles, variable Inter and Noto Sans Tamil fonts with OFL licences (D-013), spacing and touch target constants, 20 Compose components with previews, `BilingualText`, `dwellClickable`, `ClickEvent`, microphone permission helpers and type-safe navigation routes. 46 unit tests across both modules.
- **M4 Recognition core (`:core:recognition`)**: Pure-JVM `RecognitionConfig`, `EmbeddingPooling`, `TemplateStore`, `PersonalHead`, `HeadTrainer`, `HeadOptimizer`, `HeadAugmenter`, `ScoreFusion`, `Calibrator`, `ConfidenceGate`, `PhraseQualityAnalyzer`, `Recognizer`, and `SpeakAuthorization`/`SelectionAuthorizer`/`PendingSafetyConfirmation` with private constructors and internal factories. 70 unit tests, 99.48% line coverage.
- **M5 Platform adapters (`:core:audio`, `:core:ml`, `:core:speech`, `:core:data`)**:
  - Push-to-talk 16 kHz mono PCM16 `AudioCapture` with `NoiseSuppressor`, `LevelMeter`, `AutoStopPolicy` and `AudioPlayer`.
  - `ModelAssetLoader` with SHA-256 verification, `AcceleratorSelector` (D-011), `LatencyRingBuffer` and ONNX Runtime `WhisperEncoder`.
  - `SpeechOutput` / `DefaultSpeechOutput` / `AndroidSpeechOutput` accepting only `SpeakAuthorization` (INV-01), internal `AndroidTtsEngine` (`ta-IN` with `en-IN` fallback, `0.9x` rate for critical phrases), `FAMILY_VOICE` playback and `AndroidOnDeviceCaptionEngine` (API 31+).
  - Room + SQLCipher (`puriyum.db`, schema v1), `AndroidKeystoreKeyManager`, `DatabaseKey` (D-015), `EncryptedFileStore`, DataStore settings, `SeedPackLoader` (37 phrases, 21 defaults, D-014), `PinHasher`, `ExportCodec` (`PURM` v1), `WipeAllDataUseCase` (INV-06) and Hilt `DataModule`.
- **M6 Onboarding (`:core:data` use cases, `:feature:onboarding`)**: Shared `TrainVoiceModelUseCase`, `RecogniseUtteranceUseCase`, `LearnFromConfirmedUseCase`, `PendingUtteranceStore`, `ModelJsonCodec`, `LearningCopy` (D-017). Screens for Welcome, Consent, ChoosePhrases, Record, Learning and QuickTest with `ON_STOP` capture stop (INV-08) and bilingual string resources.
- **M7 Speak (`:feature:speak`)**: Speak home, HeardYou bottom sheet, DidYouMean, MedicineCheck (`PendingSafetyHolder`, INV-02), Conversation with live captions and 180-degree Show Them mode, NotSure (INV-03) and Quick Phrase Board with dwell-to-select.
- **M8 Care (`:feature:care`)**: CaregiverPin (create, verify, lockout), Therapist and family dashboard (stats, weak list, 7-day chart, teach inbox, settings, export), TeachPhrase (`NEW`, `FAMILY_WORD`, `RERECORD`), History with critical replay routed through MedicineCheck (INV-02), Privacy with live permission proof and wipe confirmation (INV-06), ImportModel, OnDeviceAi diagnostics panel and `HistoryRetentionWorker` (30-day auto-delete).
- **M9 App wiring and evaluation (`:app`, `:tools:eval`)**: Hilt bindings, navigation graphs, `FileProvider` for `.puriyum` exports, `tools:node="remove"` for `ai.onnxruntime.TelemetryInitializer` and `DiagnosticsReceiver` (D-018), evaluation CLI (`:tools:eval`), synthetic Tamil smoke dataset script (`scripts/eval/generate_synthetic_dataset.py`) and measured host JVM evaluation report (`docs/EVALUATION.md`).

### Security

- Removed `INTERNET`, `ACCESS_NETWORK_STATE` and `ACCESS_WIFI_STATE` permissions via manifest merger rules and enforced removal with `verifyNoNetworkPermissions`.
- Removed `ai.onnxruntime.TelemetryInitializer` (`onnxruntime-android` 1.32.0) to prevent `ai.onnxruntime.telemetry.HttpClient` initialization (INV-07, D-018).
- Removed exported `androidx.profileinstaller.ProfileInstallReceiver` and `androidx.work.impl.diagnostics.DiagnosticsReceiver`; allowlisted `SystemJobService` only with `android.permission.BIND_JOB_SERVICE`.
- Enforced `allowBackup="false"`, `fullBackupContent="false"` and `usesCleartextTraffic="false"`.

### Known limitations

- Android device latencies (Galaxy F15, iQOO 16) and real dysarthric speaker accuracy are not yet measured.
- Only the int8 Whisper tiny encoder is packaged in the `generic` flavor (D-011); UI copy states "on this phone" instead of "on the AI chip".
- Synthetic smoke evaluation shows high OOV rejection because `dOov` was calibrated from two clean same-speed takes; tuning on real dysarthric speech is tracked in `docs/ROADMAP.md`.
- Tamil strings added during M6 to M8 are machine-drafted and require native-speaker review (`docs/TRANSLATIONS_TO_REVIEW.md`).
- Release signing falls back to debug key until `PURIYUM_RELEASE_*` properties are configured locally.
