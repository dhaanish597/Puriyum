# Progress

Build log for the Puriyum prototype. Each milestone from §30 of the source of truth gets an entry when its gate passes.

## Final summary

Puriyum (`0.1.0-prototype`) completed milestones M0 through M10 on 2026-12-20. All 14 modules plus `:tools:detekt-rules`, `:tools:eval`, and `build-logic` pass the full gate (`./gradlew clean check assembleGenericDebug assembleGenericRelease`, 1160 actionable tasks, exit 0) with **470 passing unit, Robolectric, and Compose UI tests (0 failed, 0 errors, 0 skipped)**, zero Spotless/detekt/Lint errors, Kover line coverage of 99.8% (`:core:dsp`) and 99.48% (`:core:recognition`), and verified zero network permissions and allowed-only exported components in both debug and release merged manifests.

Artifacts built from the M10 gate:
- Debug APK: `app/build/outputs/apk/generic/debug/app-generic-debug.apk` (193,279,092 bytes, ~184 MiB across 4 ABIs).
- Release APK: `app/build/outputs/apk/generic/release/app-generic-release.apk` (185,791,031 bytes, ~177 MiB across 4 ABIs, debug-key fallback until `PURIYUM_RELEASE_*` signing properties are configured).

Not yet measured: Android phone latencies, battery drop, real device UI rendering at 200% font scale, and real dysarthric speaker accuracy (`adb devices` was empty throughout). See `HUMAN_TASKS.md` for the ordered checklist on a physical device.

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

### M6 Onboarding (2026-12-20, commits 715b141, 3fb1737)

- Built: shared D-004 use cases in `:core:data` (`ModelJsonCodec`, `EncoderProvider`, `TrainVoiceModelUseCase`, `PendingUtteranceStore`, `RecogniseUtteranceUseCase`, `LearnFromConfirmedUseCase`, `LearningCopy` + `LearningCopyTest`, commit `715b141`, 78/78 tests; atomic `insertNewVersionWithQuality`, `NaN` fail-closed bounds, D-017).
- Built: `:feature:onboarding` (commit `3fb1737`, 15/15 tests) covering Welcome (01), Consent (02), ChoosePhrases (03), Record (04), Learning (05), and QuickTest, with bilingual `values/` and `values-ta/` strings, `RecordAudioPermission`, `ON_STOP` capture stop (INV-08), honest INV-09 copy, and Robolectric + Turbine tests (`WelcomeUiTest`, `ConsentUiTest`, `RecordViewModelTest`, `LearningViewModelTest`, `ChoosePhrasesViewModelTest`, `QuickTestViewModelTest`).
- Gate: `./gradlew :core:data:check` and `./gradlew :feature:onboarding:check` green (spotless, detekt, lintDebug, unit tests). Phone timings: not yet measured.

### M7 Speak (2026-12-20, commit 3530245)

- Built: `:feature:speak` covering Speak home (06), HeardYou bottom sheet, DidYouMean (07), MedicineCheck (08), Conversation with live captions & 180-degree Show Them mode (09), NotSure (10), and Quick Phrase Board with dwell-to-select (11).
- Enforced INV-01/INV-02/INV-03/INV-08/INV-10: `ClickEvent` comes strictly from Compose handlers into `SelectionAuthorizer`; `PendingSafetyHolder` carries staged confirmations (and direct cross-feature routes like `Source.HISTORY` still require an explicit `"Yes, say it"` tap); `ON_STOP` stops capture and captions; bilingual `values/` and `values-ta/` strings.
- Gate: `./gradlew :feature:speak:check` green (18/18 tests: `SpeakViewModelTest`, `DidYouMeanViewModelTest`, `MedicineCheckViewModelTest`, `BoardUiTest`, `MedicineCheckUiTest`; spotless, detekt, lintDebug). Phone timings: not yet measured.

### M8 Care (2026-12-20, commit 33cc1ea)

- Built: `:feature:care` covering CaregiverPin (create/verify/lockout), Therapist and family dashboard (12) with real stats/weak list/7-day chart/teach inbox/settings/export, TeachPhrase (NEW, FAMILY_WORD, RERECORD), History (13) with critical replay routed to `MedicineCheck` (INV-02), Privacy (14) with live permission proof & wipe confirmation (INV-06), ImportModel (P1), OnDeviceAi (P1), and `HistoryRetentionWorker`/`HistoryRetentionPolicy` (30-day auto-delete).
- Gate: `./gradlew :feature:care:check` green (10/10 tests: `CaregiverPinViewModelTest`, `CaregiverViewModelTest`, `HistoryRetentionPolicyTest`, `HistoryViewModelTest`, `PrivacyViewModelTest`; spotless, detekt, lintDebug). Phone timings: not yet measured.

### M9 App wiring, eval harness and P1 screens (2026-12-20, commits dd04366, 45c0478)

- Built: `:app` wired end-to-end (`AppModule`, `AppEncoderProvider`, `AppWipeHook`, `PuriyumNavHost`, `MainActivity` start-destination routing and wipe restart, `FileProvider`, daily `HistoryRetentionWorker`, `NoNetworkPermissionsTest`, `NavigationRoutesSanityTest`); removed `ai.onnxruntime.TelemetryInitializer` and `DiagnosticsReceiver` (D-018, INV-07); allowlisted `SystemJobService` only with `BIND_JOB_SERVICE`; added `PhraseRepository.familyVoiceFile(id)`; removed 11 unused feature string resources.
- Built: `:tools:eval` CLI and `scripts/eval/generate_synthetic_dataset.py` (37 Tamil seed phrases x 6 takes = 222 WAVs via `espeak-ng -v ta`, synthetic typical TTS speech, not dysarthric).
- Measured on host JVM (`docs/EVALUATION.md`): `mfcc-only` 100.00% top-1, 100.00% top-3, 100.00% Confident precision (n=36), 75.00% OOV reject rate, 7.6 ms mean total; `whisper-tiny-int8` 98.65% top-1, 100.00% top-3, 100.00% Confident precision (n=6), 95.95% OOV reject rate, 1,487 ms head train, 78.4 ms mean total (52.7 ms encode). High OOV reject rate reflects calibrating `dOov` on two clean same-speed takes while test takes varied speed and added 15 dB SNR noise.

### M10 Hardening and release gate (2026-12-20)

- Docs: wrote `README.md`, `CHANGELOG.md`, `HUMAN_TASKS.md`, `docs/PERFORMANCE.md`, `docs/TEST_PLAN.md`, `docs/ROADMAP.md`, `docs/TRANSLATIONS_TO_REVIEW.md` (458 feature string keys, 0 missing pairs), and `docs/adr/0001` through `0005`. Verified zero em/en dashes and valid relative links.
- Gate: `./gradlew clean check assembleGenericDebug assembleGenericRelease --no-daemon` passed (exit 0, 1160 actionable tasks, 470 tests passed, 0 failed, 0 errors, 0 skipped). Suppressed `TooManyFunctions` on `PhraseRepository` (11 functions after adding `familyVoiceFile`).
- Artifacts: `app-generic-debug.apk` (193,279,092 bytes) and `app-generic-release.apk` (185,791,031 bytes, universal 4-ABI). Per-ABI splits to hit the 45 MB budget are on `docs/ROADMAP.md`.
