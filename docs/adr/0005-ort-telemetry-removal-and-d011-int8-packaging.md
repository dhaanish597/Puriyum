# ADR-0005: ONNX Runtime telemetry removal and int8-only packaging in generic APK

## Status

Accepted

## Date

2026-12-20

## Context

Two concrete issues were discovered while wiring `onnxruntime-android` 1.32.0 and packaging the Whisper tiny encoder:

1. Bytecode inspection (`javap -c`) of `onnxruntime-android` 1.32.0 showed that it registers a `ContentProvider` (`ai.onnxruntime.TelemetryInitializer`) whose `onCreate()` instantiates `ai.onnxruntime.telemetry.HttpClient`. Even without `INTERNET` permission, shipping a telemetry HTTP initializer violates INV-07 ("no telemetry, analytics or crash SDKs").
2. The fp32 Whisper tiny encoder (`whisper_tiny_encoder_fp32.onnx`) is 32,904,992 bytes (~32.9 MB), on top of the int8 encoder (10,124,977 bytes, ~10.1 MB) and ONNX Runtime native libraries. Section 24 sets a 45 MB budget for the `generic` APK, and NNAPI quality/op support with int8 varies by vendor and is unmeasured.

## Decision

1. **Strip telemetry initializer (D-018)**: `app/src/main/AndroidManifest.xml` removes `ai.onnxruntime.TelemetryInitializer` with `tools:node="remove"`. It also removes `androidx.work.impl.diagnostics.DiagnosticsReceiver` and `androidx.profileinstaller.ProfileInstallReceiver` to minimize exported surface. `ExportedComponentScanner` allowlists `androidx.work.impl.background.systemjob.SystemJobService` only when guarded by `android:permission="android.permission.BIND_JOB_SERVICE"`.
2. **Package only int8 in `generic` flavor (D-011)**: Only `whisper_tiny_encoder_int8.onnx` is committed in `app/src/main/assets/models/` and stored uncompressed (`noCompress += "onnx"`). The fp32 encoder is fetched on demand into `models_cache/` via `./scripts/fetch_models.sh --with-fp32` for offline evaluation and the future P2 `snapdragon` flavor.
3. **Skip NNAPI without fp32**: In the `generic` flavor, `AcceleratorSelector` skips the NNAPI candidate (which requires fp32) and runs on XNNPACK or CPU. Following INV-09, UI copy states "on this phone" instead of "on the AI chip".

## Consequences

- **Positive**: Removes an unintended telemetry initializer before it executes at app startup. Saves ~32.9 MB of model weight in the generic APK while keeping a SHA-256 verified int8 Whisper encoder available offline. Keeps UI accelerator claims honest.
- **Negative**: The `generic` build cannot use NNAPI or QNN HTP hardware acceleration. Upgrading `onnxruntime-android` requires re-checking its merged manifest and bytecode for new telemetry providers or receivers.

## Alternatives

- **Keep `TelemetryInitializer` and rely solely on missing `INTERNET` permission**: Rejected because it violates INV-07 and could trigger startup failures or policy flags during audit.
- **Bundle both fp32 and int8 models in the generic APK**: Rejected because it adds ~32.9 MB directly on top of the 45 MB generic APK target.
- **Run NNAPI with the int8 model**: Rejected for the prototype because vendor op support and numerical quality on int8 NNAPI are unmeasured.
