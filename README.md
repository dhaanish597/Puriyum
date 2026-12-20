# Puriyum (புரியும்)

An offline Android app that learns the speech of a stroke survivor or a person with cerebral palsy on the phone and speaks their chosen phrases clearly in Tamil.

[![CI](https://github.com/dhaanish597/Puriyum/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/dhaanish597/Puriyum/actions/workflows/ci.yml)
![License](https://img.shields.io/badge/license-Apache--2.0-blue)
![minSdk](https://img.shields.io/badge/minSdk-26-green)

[Download the Android APK](https://github.com/dhaanish597/Puriyum/releases/tag/v0.1.0-prototype) · [Watch the Galaxy F15 demo](https://youtu.be/Y0px_VgJie4)

## The problem

About 9.4 million people in India live after a stroke, with over 12.5 lakh new strokes a year (GBD 2021 Stroke Collaborators, Lancet Neurology 2024), and 19.98 lakh people in India have a speech disability (Census of India 2011). India graduates about 2,500 speech-language therapy students a year (Indian BASLP intake data, approximate). General speech recognisers fail on dysarthric speech, Google Project Relate is English-only and not accepting new users (Google Play listing, Sep 2026), and personal speech models trained on about 50 utterances kept errors under 15% for 93% of speakers with mild impairment (Google Research, arXiv:2106.10259, 2021).

## What it does

- Learns a user's own closed set of phrases (up to 60) from two takes per everyday phrase and three per critical phrase, directly on the phone with no internet connection.
- Speaks chosen phrases clearly in Tamil using Android Text-to-Speech (with English fallback) or recorded family voice clips.
- Requires explicit user confirmation before any audio output, and a second confirmation on Medicine check for medicine, pain and emergency phrases.
- Provides a quick phrase board with optional dwell-to-select, two-way conversation captions (Android on-device speech recognition), and 30-day auto-deleted local history.
- Includes PIN-locked caregiver tools for phrase quality review, re-recording, teaching new phrases, family-only words, and encrypted `.puriyum` model transfer between phones.

![Four Galaxy F15 screenshots showing Tamil setup, offline learning, medicine confirmation and an unsure result](docs/images/screens.png)

On a Galaxy F15 in airplane mode, a 20-phrase recovery run completed after one phrase with a missing recording was deselected. The run used synthetic Tamil inputs through the phone microphone. Android used the installed English TTS fallback on that device. Real-user recognition accuracy is still unmeasured.

## How it works

```mermaid
flowchart LR
  Mic[AudioCapture\nAudioRecord 16k] --> Trim[Energy VAD trim\n+ RMS normalise]
  Trim --> MFCC[MFCC 39-d\n:core:dsp]
  Trim --> LogMel[Whisper log-mel 80x3000\n:core:dsp]
  LogMel --> Enc[WhisperEncoder ONNX\nQNN / NNAPI / XNNPACK / CPU]
  MFCC --> DTW1[DTW vs templates]
  Enc --> DTW2[DTW cosine vs templates]
  Enc --> Pool[Mean+std pooling] --> Head[Personal head\nsoftmax, trained on device]
  DTW1 --> Fuse[Score fusion + temperature]
  DTW2 --> Fuse
  Head --> Fuse
  Fuse --> Gate{Confidence gate}
  Gate -->|Confident| Heard[HeardYou sheet]
  Gate -->|Ambiguous| DYM[Did you mean]
  Gate -->|Reject| NS[Not sure, silent]
  Heard --> Auth[SelectionAuthorizer]
  DYM --> Auth
  Auth -->|critical| MC[Medicine check]
  Auth -->|normal| Out[SpeechOutput TTS / family voice]
  MC --> Out
```

1. **Capture and trim**: `AudioCapture` records 16 kHz mono PCM16 audio on push-to-talk only. `:core:dsp` trims silence using energy VAD and normalises amplitude.
2. **Feature extraction**: `:core:dsp` computes 39-dimensional MFCCs and 80x3000 Whisper log-mel spectrograms in pure Kotlin.
3. **Encoding**: `WhisperEncoder` in `:core:ml` runs the int8 Whisper tiny encoder through ONNX Runtime to produce frame embeddings, which are pooled into utterance vectors.
4. **Matching and personal head**: The system compares takes with banded DTW (MFCC and neural embeddings) and scores pooled embeddings with a small personal softmax head trained on the phone.
5. **Fusion and gate**: `ScoreFusion` combines the scores and `ConfidenceGate` returns `Confident`, `Ambiguous`, `Reject` or `OutOfVocabulary`.
6. **Authorization and speech**: Only an explicit user tap builds `UserSelection` and passes through `SelectionAuthorizer`. Critical phrases always route through Medicine check before `SpeechOutput` speaks.

## Why it is safe

Puriyum follows three runtime rules:

- **Speak only when sure**: Nothing is spoken automatically from a recognition result. `SpeechOutput.speak()` requires a `SpeakAuthorization` token built from a UI click event. See [`SpeakAuthorization.kt`](core/recognition/src/main/kotlin/app/puriyum/core/recognition/SpeakAuthorization.kt).
- **Medicine waits for a yes**: Critical phrases (medicine, pain and emergency) always return `NeedsSafetyConfirmation` from `SelectionAuthorizer`, from every entry point (voice, board, quick reply and history replay). See [`SpeakAuthorization.kt`](core/recognition/src/main/kotlin/app/puriyum/core/recognition/SpeakAuthorization.kt) and [`PendingSafetyHolder.kt`](feature/speak/src/main/kotlin/app/puriyum/feature/speak/PendingSafetyHolder.kt).
- **Never guess out loud**: When the gate returns `Reject` or `OutOfVocabulary`, the UI stays silent and opens the Not sure screen. See [`ConfidenceGate.kt`](core/recognition/src/main/kotlin/app/puriyum/core/recognition/ConfidenceGate.kt).

### Safety and privacy invariants

| ID | Invariant | Enforcement in repo |
|---|---|---|
| INV-01 | Audio output only through `SpeakAuthorization` from a user selection in a UI handler. | `SpeakAuthorization` private constructors + `SelectionAuthorizer` in [`SpeakAuthorization.kt`](core/recognition/src/main/kotlin/app/puriyum/core/recognition/SpeakAuthorization.kt); `DefaultSpeechOutput` in [`DefaultSpeechOutput.kt`](core/speech/src/main/kotlin/app/puriyum/core/speech/DefaultSpeechOutput.kt) |
| INV-02 | Critical phrases always pass Medicine check from every entry point. | `SelectionAuthorizer.authorize()` and `PendingSafetyConfirmation.confirm()` |
| INV-03 | Unsure gate stays silent (Not sure screen). | `ConfidenceGate` in [`ConfidenceGate.kt`](core/recognition/src/main/kotlin/app/puriyum/core/recognition/ConfidenceGate.kt) |
| INV-04 | No `INTERNET`, `ACCESS_NETWORK_STATE` or `ACCESS_WIFI_STATE` in any merged manifest. | `tools:node="remove"` in [`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml) + `verifyNoNetworkPermissions` task |
| INV-05 | Recordings, features and model encrypted at rest. | SQLCipher (`puriyum.db`) in [`DataModule.kt`](core/data/src/main/kotlin/app/puriyum/core/data/di/DataModule.kt), AES-256-GCM files in [`EncryptedFileStore.kt`](core/data/src/main/kotlin/app/puriyum/core/data/files/EncryptedFileStore.kt), master key in [`AndroidKeystoreKeyManager.kt`](core/data/src/main/kotlin/app/puriyum/core/data/keys/AndroidKeystoreKeyManager.kt) |
| INV-06 | Delete everything wipes all data, settings and keys and returns to Welcome. | [`WipeAllDataUseCase.kt`](core/data/src/main/kotlin/app/puriyum/core/data/wipe/WipeAllDataUseCase.kt) |
| INV-07 | No telemetry, analytics, crash SDKs or sockets. | `ForbiddenImport` in [`config/detekt/detekt.yml`](config/detekt/detekt.yml); `ai.onnxruntime.TelemetryInitializer` removed in [`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml) (D-018) |
| INV-08 | Push-to-talk only; capture stops on `ON_STOP`. | Lifecycle hooks in onboarding, speak and care screens |
| INV-09 | "On the AI chip" copy only when an NPU or GPU delegate is active. | `AcceleratorInfo` and [`LearningCopy.kt`](core/data/src/main/kotlin/app/puriyum/core/data/usecase/LearningCopy.kt) |
| INV-10 | All UI strings live in `values/` and `values-ta/`. | Android Lint `HardcodedText`/`MissingTranslation` + custom detekt rule `NoHardcodedComposeText` |

## Privacy

- **Offline-only architecture**: [`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml) removes `INTERNET`, `ACCESS_NETWORK_STATE` and `ACCESS_WIFI_STATE` with `tools:node="remove"`, and sets `android:allowBackup="false"`, `android:fullBackupContent="false"` and `android:usesCleartextTraffic="false"`. The Gradle task `verifyNoNetworkPermissions` checks the merged manifest during `check` and `assemble`. The app declares `RECORD_AUDIO` and `VIBRATE`. The merged APK also declares WorkManager dependencies and an app-scoped receiver permission. Android reported no network permissions.
- **Encryption at rest**: `puriyum.db` is encrypted with SQLCipher 4.22.0 using a 32-byte random passphrase wrapped by an AES-256-GCM master key in Android Keystore (`puriyum_master`). Voice recordings and features are stored as AES-256-GCM files via `EncryptedFileStore`.
- **Telemetry removed**: `onnxruntime-android` 1.32.0 registers `ai.onnxruntime.TelemetryInitializer`, which instantiates `ai.onnxruntime.telemetry.HttpClient`. Puriyum removes that provider in the manifest (see [ADR-0005](docs/adr/0005-ort-telemetry-removal-and-d011-int8-packaging.md) and [D-018](docs/DECISIONS.md)).
- **Delete everything**: `WipeAllDataUseCase` stops audio, cancels WorkManager jobs, closes the database, deletes database files, audio directories, model caches and DataStore files, and deletes the Keystore master key.

## On-device AI

- **Encoder**: `whisper_tiny_encoder_int8.onnx` (10,124,977 bytes, SHA-256 verified from [`app/src/main/assets/models/manifest.json`](app/src/main/assets/models/manifest.json), MIT licence). The fp32 model is kept out of the generic APK (see [D-011](docs/DECISIONS.md)).
- **Execution providers**: `AcceleratorSelector` probes QNN HTP (reserved for P2 `snapdragon` flavor), NNAPI (skipped in generic flavor without fp32 model), XNNPACK and CPU, running 3 timed warm-ups. If the neural encoder fails, recognition falls back to MFCC-DTW.
- **Generic flavor copy**: Because the generic flavor ships only the int8 model and runs on XNNPACK or CPU, the UI honestly states "on this phone" instead of "on the AI chip" (INV-09).

| Measurement | Environment | Value |
|---|---|---|
| Whisper log-mel (3 s audio, partial-frame path) | Host Mac (Apple silicon, JVM) | ~34 ms |
| Whisper log-mel (3 s audio, full 3,000 frames) | Host Mac (Apple silicon, JVM) | ~143 ms |
| ORT int8 encoder single encode (1.5 s input) | Host Mac (Apple silicon, JVM) | 52.76 ms (warm-up 60.95 ms) |
| `:tools:eval` total mean latency (`mfcc-only`) | Host Mac (Apple silicon, JVM) | 7.6 ms |
| `:tools:eval` total mean latency (`whisper-tiny-int8`) | Host Mac (Apple silicon, JVM) | 78.4 ms |
| On-phone training recovery (20 phrases, 46 recordings) | Galaxy F15, Debug, some cached features | ~160 s |
| Real dysarthric speaker accuracy | Consented volunteers | **not yet measured** |

See [docs/PERFORMANCE.md](docs/PERFORMANCE.md) for the full breakdown and Android target budgets.

## Build and run

### Prerequisites

- JDK 17 (on macOS with Homebrew: `export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home`)
- Android SDK with `platforms;android-37.0`, `build-tools;37.0.0` and `platform-tools` (`export ANDROID_HOME=$HOME/Library/Android/sdk`)
- Optional for scripts and synthetic dataset generation: Python 3.12 virtual environment (`.venv/`) and `espeak-ng`

### Commands

```bash
# 1. Verify committed int8 model checksum (add --with-fp32 to download fp32 into models_cache/)
./scripts/fetch_models.sh

# 2. Build generic debug APK
./gradlew assembleGenericDebug

# 3. Install on a connected Android phone
adb install -r app/build/outputs/apk/generic/debug/app-generic-debug.apk

# 4. Run all static checks, manifest checks, lint and unit tests
./gradlew check

# 5. Run offline evaluation CLI (see tools/eval/README.md for dataset generation)
.venv/bin/python scripts/eval/generate_synthetic_dataset.py
./gradlew :tools:eval:run --args="--data datasets/synthetic_ta_espeak --encoder mfcc --takes 2 --out docs/EVALUATION.md"
./gradlew :tools:eval:run --args="--data datasets/synthetic_ta_espeak --encoder whisper-tiny --takes 2 --out docs/EVALUATION.md --model app/src/main/assets/models/whisper_tiny_encoder_int8.onnx"
```

## Project structure

| Module | Type | Responsibility |
|---|---|---|
| `:app` | Android app | `PuriyumApp` (Hilt), `MainActivity`, NavHost, manifest, `FileProvider`, `generic` flavor |
| `:core:model` | JVM | Value types (`Phrase`, `Take`, `Candidate`, `GateDecision`, `SelectionOrigin`, `AcceleratorInfo`) |
| `:core:dsp` | JVM | FFT, MFCC, Whisper log-mel, VAD trim, quality checks, DTW, WAV IO, float16 codec, augmentations |
| `:core:recognition` | JVM | `TemplateStore`, `PersonalHead`, `HeadTrainer`, `ScoreFusion`, `Calibrator`, `ConfidenceGate`, `Recognizer`, `SpeakAuthorization` |
| `:core:ml` | Android lib | `ModelAssetLoader`, `AcceleratorSelector`, `WhisperEncoder` (ONNX Runtime), `LatencyRingBuffer` |
| `:core:audio` | Android lib | `AudioCapture` (16 kHz mono PCM16 push-to-talk), `LevelMeter`, `AutoStopPolicy`, `AudioPlayer` |
| `:core:speech` | Android lib | `SpeechOutput`, `AndroidTtsEngine` (internal), `FAMILY_VOICE` playback, `AndroidOnDeviceCaptionEngine` |
| `:core:data` | Android lib | Room + SQLCipher, `AndroidKeystoreKeyManager`, `DatabaseKey`, `EncryptedFileStore`, DataStore, seed loader, `ExportCodec`, `WipeAllDataUseCase`, shared use cases |
| `:core:designsystem` | Android lib | Theme, 20 colour tokens, Inter and Noto Sans Tamil variable fonts, 20 Compose components |
| `:core:ui` | Android lib | `BilingualText`, `dwellClickable`, `ClickEvent`, microphone permission helpers, navigation routes |
| `:feature:onboarding` | Android lib | Welcome, Consent, ChoosePhrases, Record, Learning, QuickTest |
| `:feature:speak` | Android lib | Speak home, HeardYou, DidYouMean, MedicineCheck, Conversation, NotSure, Quick Phrase Board |
| `:feature:care` | Android lib | CaregiverPin, Caregiver dashboard, TeachPhrase, History, Privacy, ImportModel, OnDeviceAi, `HistoryRetentionWorker` |
| `:tools:eval` | JVM app | Offline evaluation CLI over WAV datasets |
| `:tools:detekt-rules` | JVM lib | Custom detekt rules (`NoNonNullAssertion`, `NoRunBlocking`, `NoHardcodedComposeText`) |
| `build-logic` | Included build | Convention plugins and manifest/dependency verification tasks |

Dependency rules (enforced by `verifyModuleDependencies`): feature modules never depend on each other; `:core:dsp` and `:core:recognition` have no Android dependencies; nothing depends on `:app`.

## Evaluation

Current evaluation report: [docs/EVALUATION.md](docs/EVALUATION.md).

On the synthetic smoke dataset (`datasets/synthetic_ta_espeak`, generated with `espeak-ng -v ta`, typical TTS speech, **not dysarthric**, 37 Tamil phrases, 1 speaker, 2 enrolled takes per phrase, 148 test takes), host JVM runs produced:

- `mfcc-only`: 100.00% top-1, 100.00% top-3, 100.00% confident precision (n=36), 75.00% reject rate (all OOV), 7.6 ms mean total latency.
- `whisper-tiny-int8`: 98.65% top-1, 100.00% top-3, 100.00% confident precision (n=6), 95.95% reject rate (all OOV), 1487 ms head train time, 78.4 ms mean total latency.

The high OOV reject rate reflects calibrating `dOov` from two clean, same-speed synthetic takes while test takes varied in speed and carried 15 dB SNR noise. This dataset validates the pipeline end to end and makes no claim about clinical accuracy. **Android phone timings and real dysarthric speaker accuracy: not yet measured.**

## Status, roadmap, licences and intended use

### Current status

Version `0.1.0-prototype` (milestones M0 through M9 complete in code and host checks). CI workflow is committed at [`.github/workflows/ci.yml`](.github/workflows/ci.yml) and has not yet run because there is no GitHub remote yet.

### Roadmap

Planned P2 work for the finale build (including the `snapdragon` flavor for QNN HTP on iQOO 16, `whisper-base`, animated QR transfer, sherpa-onnx live captions, baseline profile, ABI splits, dark theme and OOV calibration tuning on real dysarthric speech) is tracked in [docs/ROADMAP.md](docs/ROADMAP.md).

### Licences and acknowledgements

Puriyum is licensed under the Apache License, Version 2.0 ([LICENSE](LICENSE)). Third-party licences (OpenAI Whisper weights, ONNX Runtime, Inter, Noto Sans Tamil, SQLCipher, AndroidX/Jetpack, Kotlin/kotlinx, Dagger/Hilt, librosa mel filter bank values) are listed in [NOTICE](NOTICE). Font OFL texts are stored in `core/designsystem/src/main/assets/licences/`.

### Intended use statement

Puriyum is a prototype assistive communication aid for a user's own enrolled phrases. It is not a diagnostic tool, does not score or grade speech clinically, and is not a certified medical device. Under CDSCO's 2026 guidance (`CDSCO/MD/GD/MDSW/01/2026`), software that assists a disability may be treated as medical device software; formal regulatory review is required before clinical distribution.

### Documentation index

- [CHANGELOG.md](CHANGELOG.md): Release history for `0.1.0-prototype`.
- [PROGRESS.md](PROGRESS.md): Milestone build log.
- [HUMAN_TASKS.md](HUMAN_TASKS.md): Ordered manual tasks for the project owner.
- [docs/DECISIONS.md](docs/DECISIONS.md): Deviations and implementation decisions (D-001 to D-018).
- [docs/EVALUATION.md](docs/EVALUATION.md): Measured offline evaluation results.
- [docs/PERFORMANCE.md](docs/PERFORMANCE.md): Measured host timings, APK size notes and Android target budgets.
- [docs/TEST_PLAN.md](docs/TEST_PLAN.md): Manual device verification checklist.
- [docs/ROADMAP.md](docs/ROADMAP.md): P2 finale and post-prototype items.
- [docs/TRANSLATIONS_TO_REVIEW.md](docs/TRANSLATIONS_TO_REVIEW.md): Tamil string keys requiring native-speaker review.
- [docs/adr/](docs/adr/): Architecture Decision Records (ADR-0001 to ADR-0005).
