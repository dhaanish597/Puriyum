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
