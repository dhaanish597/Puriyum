# Progress

Build log for the Puriyum prototype. Each milestone from §30 of the source of truth gets an entry when its gate passes.

## Final summary

Not yet written. It is written at the end of the build.

## Milestones

### M0 Environment (2026-12-18)

- Host: macOS 27.2 on Apple silicon (arm64), 10 cores, 16 GB RAM.
- JDK: Homebrew `openjdk@17` 17.0.21.1 at `/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home`. No JDK was installed before.
- Android SDK at `~/Library/Android/sdk`: command-line tools build 15641748 (downloaded from dl.google.com), `platform-tools` 37.0.3, `platforms;android-37.0`, `build-tools;37.0.0`. Licences accepted with `sdkmanager --licenses`.
- Python: Homebrew Python 3.12.16 in `.venv/` with numpy 2.5.5, librosa 1.0.1, transformers 5.27.1, onnx 1.24.0, onnxruntime 1.32.0, huggingface_hub 2.8.0, python_speech_features 0.6, scipy, soundfile.
- espeak-ng from Homebrew, with a Tamil voice (`ta`).
- Gradle wrapper: added in M1.
- No device connected (`adb devices` empty), so no install or emulator runs.

### M1 Skeleton (2026-12-18, commits 9c44504, a5ff625, e24ffb3)

- Built: Gradle 9.9.4, AGP 9.5.3, Kotlin 2.4.21 (D-007), Compose BOM 2026.09.00 (D-006), Hilt, KSP, Room, SQLCipher, ONNX Runtime in the catalog; convention plugins; all 14 modules plus `:tools:detekt-rules`; Hilt app with type-safe routes and placeholder screens; `verifyNoNetworkPermissions`, `verifyExportedComponents`, `verifyModuleDependencies` wired into `check` and `assemble`; detekt with custom rules (D-008); Spotless/ktlint; Lint as errors; Kover; CI workflow (not yet run, no remote); LICENSE and NOTICE.
- Scripts: prototype unpacked to `docs/prototype/` (28 boards); Whisper tiny encoder verified (`input_features` [1,80,3000] to `last_hidden_state` [1,1500,384]); int8 model committed, fp32 kept out of the APK (D-011); mel filters exported; golden data generated.
- Gate: `./gradlew clean check assembleGenericDebug assembleGenericRelease` green on the skeleton (19 tests), run by the implementer and re-checked by the reviewer for spotless, detekt and the verify tasks.
- Review: two Important findings fixed (`java.net.*` forbidden as a whole; exported profileinstaller receiver removed and a new exported-components check).

### M2 DSP core (2026-12-19, commit fd5e835)

- Built: FFT (radix-2 and Bluestein), MFCC, Whisper log-mel with the partial-frame optimisation, energy trimmer, normaliser, take quality checks, DTW with a diagonal band (D-012), WAV IO, half-float codec, resampler, augmentations.
- Tests: 86 in `:core:dsp`, including `FftTest`, `MfccTest`, `WhisperLogMelTest`, `DtwTest`, `TrimmerTest` (§25.2 items 1 to 5). Line coverage 99.8% (Kover gate 80%).
- Measured on the build Mac (Apple silicon, JVM): max abs error vs golden 1.2e-7 for MFCC and Whisper log-mel; log-mel for 3 s of audio about 34 ms with the partial-frame path, 143 ms for the full 3,000 frames. Phone timings: not yet measured.

### M3 Design system (2026-12-20, commit 076cf47)

- Built: `:core:designsystem` with all 20 colour tokens, 8 typography styles, variable Inter and Noto Sans Tamil fonts (D-013), OFL licences, spacing/touch targets, and all 20 §6.4 components with previews; `:core:ui` with `BilingualText`, `dwellClickable`/`DwellMachine`, `ClickEvent`, microphone permission helpers, and type-safe navigation routes.
- Review: 3 Important issues fixed (`ProgressRing` font scaling raised to 2.0x without silent clamping, `BottomNav` lineHeight aligned for Tamil vowel signs at 200%, `BilingualText` merged semantics for TalkBack) plus minor cleanups.
- Gate: `./gradlew :core:designsystem:check :core:ui:check` green (24 + 22 tests, spotless, detekt, lintDebug).

### M4 Recognition core (2026-12-20, commit 14cfc26)

- Built: `:core:recognition` (pure JVM, zero Android dependencies) with `RecognitionConfig`, `EmbeddingPooling`, `TemplateStore`, `PersonalHead`/`HeadTrainer`/`HeadOptimizer`/`HeadAugmenter`, `ScoreFusion`, `Calibrator`, `ConfidenceGate`, `PhraseQualityAnalyzer`, `Recognizer`, and `SpeakAuthorization` (private constructors + `internal companion object` factories so JVM bytecode also blocks direct construction).
- Review: 5 Important issues fixed (runtime neural-to-MFCC fallback now uses `dOovMfcc` instead of cosine `dOov`, `PersonalHeadTest` now partitions unseen takes and asserts the 10 s head budget, `ActiveVoiceModel` validates head/template phrase order, `HeadTrainer` validates non-empty uniform frames) plus minor fixes including NaN failing closed to `OUT_OF_VOCABULARY` and cached mel filters.
- Gate: `./gradlew :core:recognition:check :core:recognition:koverXmlReport` green (70/70 tests, Kover 99.48% line coverage, 100% class coverage, spotless, detekt, lint).
- Note: §25.2 items 6 to 11 all exist and pass. Phone timings: not yet measured.

### M5 Platform adapters (2026-12-20, commits dfffc20, 4dcfa87, 504f2b7, plus data commit)

- Built:
  - `:core:audio` (commit `dfffc20`): push-to-talk 16 kHz mono PCM16 `AudioCapture` (`VOICE_RECOGNITION` with `MIC` fallback, `NoiseSuppressor` when available, no AGC), `LevelMeter`, `AutoStopPolicy`, and `AudioPlayer` (`USAGE_ASSISTANCE_ACCESSIBILITY`). 33/33 tests.
  - `:core:ml` (commit `4dcfa87`): `ModelAssetLoader` with SHA-256 verification and `noBackupFilesDir/models/`, `AcceleratorSelector` (QNN HTP -> NNAPI -> XNNPACK -> CPU with 3 timed warm-ups, D-011), `LatencyRingBuffer`, and `WhisperEncoder` (ORT, `EmbeddingPooling`). 33/33 tests.
  - `:core:speech` (commit `504f2b7`): `SpeechOutput` / `AndroidSpeechOutput` (sole entry point taking `SpeakAuthorization`, INV-01), internal `AndroidTtsEngine` (`ta-IN` with `en-IN` fallback, `0.9x` rate for critical phrases, transient audio focus tokens), `FAMILY_VOICE` playback via `AudioPlayer`, and `AndroidOnDeviceCaptionEngine` (API 31+, API 33/34+ download support, bounded retry backoff). 33/33 tests.
  - `:core:data`: Room + SQLCipher (`puriyum.db`, schema v1 exported to `core/data/schemas/`), `AndroidKeystoreKeyManager`, `DatabaseKey` (D-015), `EncryptedFileStore`, DataStore settings, `SeedPackLoader` (D-014), `PinHasher`, `ExportCodec` (`PURM` v1 with ZIP-slip and schema validation), `WipeAllDataUseCase` (INV-06 fault-isolated wipe including DataStore and `noBackupFilesDir/models`), Hilt `DataModule`, and 47/47 tests.
- Review: every module in M5 was reviewed and hardened (atomic player/capture concurrency, ORT session lock & leak fixes, INV-01 `TtsEngine` encapsulation, cold-start `TAMIL_MISSING` race, wipe DataStore deletion & fault isolation, `ExportCodec` validation, `InMemoryKeyManager` moved to `src/test`).
- Measured on the build Mac (Apple silicon, JVM `onnxruntime:1.32.0`, `whisper_tiny_encoder_int8.onnx`, 1.5 s input): warm-up 60.95 ms, single encode 52.76 ms (ring buffer 52.53 ms). Android phone latencies: not yet measured.
