# `:core:dsp` (pure JVM)

## Purpose

Audio math: framing, windows, FFT, MFCC, Whisper log-mel, energy VAD trim, resampling, augmentations, WAV read and write, DTW, float16 codec.

## Public API

Planned (milestone M2). Nothing is implemented in the skeleton.

## Dependencies

`:core:model`.

## Notes

Explicit API mode is on and Kover requires 80 percent line coverage once the module has code. Resource files such as `whisper_mel_80.bin` live under `src/main/resources`.
