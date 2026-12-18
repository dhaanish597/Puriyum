# Puriyum: working notes for Claude Code

Puriyum is an offline Android app that learns a person's slurred (dysarthric) speech on the phone and speaks their chosen phrases clearly in Tamil.

## Sources of truth

1. `PURIYUM_SOURCE_OF_TRUTH.md` wins over everything. Read the sections relevant to your task before writing code.
2. `Puriyum_prototype_screens.html` holds the approved screen designs. The unpacked screens are in `docs/prototype/` (run `.venv/bin/python scripts/unpack_prototype.py` to regenerate).
3. `docs/DECISIONS.md` records every deviation from the source of truth. `PROGRESS.md` is the build log. `HUMAN_TASKS.md` lists what only the owner can do.

## Environment

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=$HOME/Library/Android/sdk
```

Python tools: `.venv/bin/python` (Python 3.12; numpy, librosa, transformers, onnx, onnxruntime, python_speech_features).

## Commands

| Purpose | Command |
|---|---|
| Fetch and verify models | `./scripts/fetch_models.sh` |
| Debug APK | `./gradlew assembleGenericDebug` |
| Unit tests | `./gradlew testDebugUnitTest` (Android modules) and `./gradlew test` (JVM modules) |
| All checks | `./gradlew check` (spotless, detekt, lint, tests, `verifyNoNetworkPermissions`) |
| Full gate | `./gradlew clean check assembleGenericDebug assembleGenericRelease` |
| Golden data | `.venv/bin/python scripts/golden/generate_golden.py` |

## Module map (§9.2)

| Module | Kind | Holds |
|---|---|---|
| `:app` | Android app | Application, MainActivity, NavHost, manifest, flavors |
| `:core:model` | JVM | Value types |
| `:core:dsp` | JVM | FFT, MFCC, Whisper log-mel, VAD trim, DTW, WAV, float16 |
| `:core:recognition` | JVM | Head, fusion, calibration, gate, authorizer types, Recognizer |
| `:core:ml` | Android | ONNX Runtime WhisperEncoder, AcceleratorSelector, model loader |
| `:core:audio` | Android | AudioCapture, AudioPlayer |
| `:core:speech` | Android | SpeechOutput (TTS, family voice), CaptionEngine |
| `:core:data` | Android | Room + SQLCipher, KeyManager, encrypted files, DataStore, seed loader, use cases, wipe |
| `:core:designsystem` | Android | Theme, tokens, fonts, components |
| `:core:ui` | Android | BilingualText, dwellClickable, ClickEvent marker, routes |
| `:feature:onboarding`, `:feature:speak`, `:feature:care` | Android | Screens and ViewModels |
| `:tools:eval` | JVM app | Evaluation CLI |
| `build-logic` | included build | Convention plugins |

Rules: features never depend on each other; `:core:dsp` and `:core:recognition` have no Android dependencies; nothing depends on `:app`.

## Invariants (§4), each enforced in code and tested

- INV-01 Audio output only through `SpeakAuthorization`, built from a user selection in a UI handler.
- INV-02 Critical phrases (medicine, pain, emergency) always pass Medicine check, from every entry point.
- INV-03 Unsure gate means silence (Not sure screen).
- INV-04 No INTERNET, ACCESS_NETWORK_STATE or ACCESS_WIFI_STATE in any merged manifest (`verifyNoNetworkPermissions`).
- INV-05 Recordings, features and model encrypted at rest (SQLCipher, AES-256-GCM with Keystore).
- INV-06 Delete everything wipes all data and keys and returns to Welcome.
- INV-07 No telemetry, no sockets (detekt ForbiddenImport).
- INV-08 Push-to-talk only; capture stops on ON_STOP.
- INV-09 "On the AI chip" copy only when an NPU or GPU delegate is active.
- INV-10 All UI strings in `values/` and `values-ta/`.

## Conventions

- Conventional Commits: `feat(dsp): ...`, `test(recognition): ...`, `docs: ...`, `build: ...`. One logical change per commit. Never commit `local.properties`, keystores or secrets.
- Code standards in §26: explicit API in `:core:*` JVM modules, KDoc on public API, no `!!`, no TODO, constants in `RecognitionConfig`.
- Never fake results. Unmeasured numbers are written "not yet measured".
- Docs use plain English without em dashes.
- A GateGuard hook may ask for facts before a first Bash command or a first file write. State them briefly and retry.
