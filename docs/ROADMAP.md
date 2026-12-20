# Roadmap

Planned work after the `0.1.0-prototype` release (P2 items from `PURIYUM_SOURCE_OF_TRUTH.md` sections 3.3 and 30 M11, plus follow-ups identified during M0 to M9).

## P2: Finale build (target device: iQOO 16)

1. **`snapdragon` build flavor (ORT QNN HTP)**
   - Add a `snapdragon` product flavor in `:app` under the existing `accel` flavor dimension.
   - Package the ONNX Runtime QNN execution provider and fp32 encoder weights to run on the Hexagon NPU.
   - Enable honest "on the AI chip" copy when QNN HTP is active (INV-09).

2. **`whisper-base` encoder option**
   - Add support for a larger Whisper base encoder as an optional asset in the `snapdragon` flavor.
   - Compare accuracy and latency against `whisper-tiny-int8` and `whisper-tiny-fp32` using `:tools:eval`.

3. **Animated QR stream transfer**
   - Complement `.puriyum` encrypted file sharing with camera-based phone-to-phone model transfer using animated QR codes (ZXing + CameraX).
   - Keep zero network permissions (INV-04).

4. **sherpa-onnx live captions**
   - Add an offline Tamil caption backend using sherpa-onnx Whisper when the device's built-in Android speech recogniser lacks an offline Tamil pack.

5. **Baseline profile and macrobenchmarks**
   - Add a baseline profile module and macrobenchmark suite to measure and optimize cold start and frame timing (60 fps on Galaxy F15, 120 fps capable on iQOO 16).
   - Re-check whether `androidx.profileinstaller.ProfileInstallReceiver` stays removed under `verifyExportedComponents`.

## Post-prototype engineering improvements

6. **ABI splits for APK budget**
   - Configure ABI splits (or per-ABI builds) so the `generic` APK meets the 45 MB budget from section 24 instead of bundling native libraries for all 4 ABIs (~186 MB debug build).

7. **Dark theme**
   - Add a dark colour palette and system theme toggle in `:core:designsystem` while preserving WCAG contrast targets for Tamil and English text.

8. **OOV calibration tuning on real dysarthric speech**
   - In the synthetic smoke evaluation ([EVALUATION.md](EVALUATION.md)), OOV rejection was 75.00% (`mfcc-only`) and 95.95% (`whisper-tiny-int8`) because `dOov` was calibrated from two clean, same-speed enrolment takes while test takes varied in speed and carried 15 dB SNR noise.
   - Collect consented recordings from real dysarthric speakers and tune `dOov` / `dOovMfcc`, augmentation during calibration, and `ConfidenceGate` margins against real field variation (quiet and noisy rooms).

## Explicitly out of scope

Per `PURIYUM_SOURCE_OF_TRUTH.md` section 3.4: cloud sync, user accounts, analytics, ads, crash reporting services, open-vocabulary dysarthric ASR, voice cloning and iOS.
