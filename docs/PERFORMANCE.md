# Performance

Every measured number in this file comes from a real run on the recorded hardware. Unmeasured numbers are marked "not yet measured".

## Host JVM measurements (measured)

Hardware: macOS 27.2 on Apple silicon (arm64), 10 cores, 16 GB RAM, JDK 17.0.21.1, CPU execution only. These numbers validate algorithm speed on the build machine and do not predict Android phone latency.

### M2 DSP timings (`:core:dsp`)

Source: [PROGRESS.md](../PROGRESS.md) (M2 entry, 2026-12-19).

| Measurement | Value |
|---|---|
| Max abs error vs golden reference (MFCC) | 1.2e-7 |
| Max abs error vs golden reference (Whisper log-mel) | 1.2e-7 |
| Whisper log-mel, 3 s audio, partial-frame path | ~34 ms |
| Whisper log-mel, 3 s audio, full 3,000 frames | ~143 ms |

### M5 ONNX Runtime smoke test (`:core:ml` model)

Source: [PROGRESS.md](../PROGRESS.md) (M5 entry, 2026-12-20). Artifact: `onnxruntime:1.32.0` (JVM) with `app/src/main/assets/models/whisper_tiny_encoder_int8.onnx` (10,124,977 bytes), 1.5 s audio input.

| Measurement | Value |
|---|---|
| Warm-up encode | 60.95 ms |
| Single encode | 52.76 ms |
| Ring buffer average | 52.53 ms |

### M9 `:tools:eval` stage latencies

Source: [EVALUATION.md](EVALUATION.md) (2026-12-20). Dataset: `datasets/synthetic_ta_espeak` (37 phrases, 1 synthetic speaker, 2 enrolled takes per phrase, 148 test takes).

| Stage | `mfcc-only` (mean) | `whisper-tiny-int8` (mean) |
|---|---:|---:|
| Head train time | n/a | 1487 ms |
| Preprocess (trim + features) | 0.6 ms | 7.2 ms |
| Encode | 0.0 ms | 52.7 ms |
| Match + gate | 7.0 ms | 18.5 ms |
| Total | 7.6 ms | 78.4 ms |

## APK size and budget

Target budget from `PURIYUM_SOURCE_OF_TRUTH.md` section 24:

- `generic` flavor target: <= 45 MB.
- `snapdragon` flavor target (P2, with fp32 encoder + QNN libraries): <= 80 MB.

Current measured artifacts:

| Artifact | Size | Notes |
|---|---|---|
| `app/src/main/assets/models/whisper_tiny_encoder_int8.onnx` | 10,124,977 bytes (~10.1 MB) | Verified from [`manifest.json`](../app/src/main/assets/models/manifest.json); stored uncompressed (`noCompress += "onnx"`). |
| `whisper_tiny_encoder_fp32.onnx` (not packaged) | 32,904,992 bytes (~32.9 MB) | Kept out of the generic APK per [D-011](DECISIONS.md). |
| `core/dsp/src/main/resources/whisper_mel_80.bin` | 64,320 bytes (~64 KB) | Verified from [`manifest.json`](../app/src/main/assets/models/manifest.json). |
| Debug APK (`app-generic-debug.apk`) | 193,279,092 bytes (~184 MiB / 193.3 MB) | Universal build containing native libraries for all 4 ABIs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) from the M10 gate. |
| Generic release APK (`app-generic-release.apk`) | 185,791,031 bytes (~177 MiB / 185.8 MB) | Universal 4-ABI release build from `./gradlew clean check assembleGenericDebug assembleGenericRelease` (debug-key fallback; configure `PURIYUM_RELEASE_*` before distribution). |

ABI splits are planned for P2 to meet the 45 MB generic APK target (see [ROADMAP.md](ROADMAP.md)).

## Android phone timings

Targets below come from `PURIYUM_SOURCE_OF_TRUTH.md` section 24. Device QA used an Android 14 Galaxy F15. The successful recovery run used synthetic Tamil played into the phone microphone and reused some cached feature extraction.

| Metric | Target Galaxy F15 (P0) | Measured Galaxy F15 | Target iQOO 16 (P2) | Measured iQOO 16 |
|---|---|---|---|---|
| End of speech to candidates shown | <= 1.2 s (CPU int8 encoder) | 2.6 and 2.9 s from Checking to reject in two screen-recorded trials. This excludes the time before Checking. | <= 250 ms | not yet measured |
| MFCC-only fallback latency | <= 150 ms | not yet measured | <= 50 ms | not yet measured |
| Training 24x2 takes, full pipeline | <= 120 s | ~160 s for the 20-phrase, 46-take recovery run on Debug. The reference 24-phrase workload was not measured. | <= 20 s | not yet measured |
| Incremental retrain (1 new phrase) | <= 60 s | not yet measured | <= 10 s | not yet measured |
| Idle CPU (Home, not listening) | ~0% (no polling, no running coroutines) | not yet measured | ~0% | not yet measured |
| UI frame rate | 60 fps during waveform animation, no jank > 2 frames | not yet measured | 120 fps capable | not yet measured |
| Java heap peak during training | <= 200 MB | not yet measured | <= 200 MB | not yet measured |
| Cold start to Home | <= 1.5 s | not yet measured | <= 0.8 s | not yet measured |
| Battery drop over 15 min use | not specified | not yet measured | not specified | not yet measured |
| Active execution provider | XNNPACK or CPU (D-011) | not yet measured | QNN HTP (P2 `snapdragon` flavor) | not yet measured |
