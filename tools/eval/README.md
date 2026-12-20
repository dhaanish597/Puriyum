# `:tools:eval` (pure JVM application)

Offline evaluation command line over WAV datasets using `:core:dsp` and `:core:recognition`.

## Usage

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=$HOME/Library/Android/sdk

./gradlew :tools:eval:run --args="--data datasets/synthetic_ta_espeak --encoder mfcc --takes 2 --out docs/EVALUATION.md"
./gradlew :tools:eval:run --args="--data datasets/synthetic_ta_espeak --encoder whisper-tiny --takes 2 --out docs/EVALUATION.md --model app/src/main/assets/models/whisper_tiny_encoder_int8.onnx"
```

## Dataset layout

`datasets/<name>/<speaker>/<phraseId>/<n>.wav` (PCM16 mono; non-16 kHz files are resampled via `:core:dsp`).
Takes are sorted numerically; the first `--takes` enrol each speaker and calibrate, and the rest are tested.

## Synthetic smoke dataset

```bash
.venv/bin/python scripts/eval/generate_synthetic_dataset.py
```

Uses `espeak-ng -v ta` on the 37 Tamil seed phrases (3 speeds x 2 pitches, 15 dB SNR noise on 3 of 6 takes).
This is synthetic typical TTS speech, not dysarthric speech.
