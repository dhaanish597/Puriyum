# `:core:ml` (Android library)

## Purpose

ONNX Runtime session management, the `WhisperEncoder` implementation of `NeuralEncoder`, `AcceleratorSelector`, model asset verification and stage latency tracking.

## Public API

- `MlConfig`: Immutable constants for model paths, tensor shapes, thread caps and benchmark counts.
- `ModelManifest`, `ModelEntry`: `@Serializable` schema for `assets/models/manifest.json`.
- `ModelFileVerifier`, `ModelAssetLoader`, `ModelLoadResult`: SHA-256 verification and copy-if-changed extraction into `noBackupFilesDir/models/`.
- `AcceleratorSelector`, `DeviceCapabilities`, `ProviderProbe`, `ProbedSession`, `AcceleratorCache`, `InMemoryAcceleratorCache`, `AcceleratorSelection`: Execution provider ordering (QNN HTP, NNAPI, XNNPACK, CPU), 3-run warm-up benchmarking and cache support (source of truth section 17, D-011).
- `OrtProviderProbe`, `OrtProbedSession`: ONNX Runtime implementation of `ProviderProbe`.
- `WhisperEncoder`: Implements `NeuralEncoder` and `Closeable`, delegates pooling to `EmbeddingPooling.encode`, drives INV-09 `AcceleratorInfo` and records encode latency.
- `LatencyRingBuffer`, `LatencyStage`, `LatencySample`, `LatencyStats`: Thread-safe fixed-capacity (20 per stage) in-memory latency ring buffer.
- `MlModule`: Hilt bindings for `:core:ml`.

## Dependencies

`:core:recognition`, `:core:model`, `kotlinx-serialization-json`, `kotlinx-coroutines-android`, `onnxruntime-android` (`onnxruntime` JVM in unit tests).

## Notes

`MlModule` binds `AcceleratorCache` to `InMemoryAcceleratorCache` by default; `:app` can substitute a DataStore-backed implementation when wiring persistent settings. Explicit API mode is strict.
