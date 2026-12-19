# `:core:dsp` (pure JVM)

## Purpose

Audio math with no Android dependency: FFT, MFCC (python_speech_features conventions, decision D-010), Whisper
log-mel, energy VAD trimming, normalisation, take quality checks, DTW, WAV read and write, float16 and float32
codecs, resampling and seeded augmentations.

## Public API

- `DspConfig`: every constant (Appendix B and sections 11 to 13), with units.
- `Fft`, `Windows`, `Mfcc`, `FeatureMatrix`, `WhisperLogMel` (80 x 3000, partial-frame optimisation).
- `EnergyTrimmer` returning `TrimResult`, `Normaliser`, `TakeQuality` with `TakeIssue` message keys.
- `Dtw` with `LocalCost` (Euclidean or cosine, Sakoe-Chiba band, early abandon).
- `Wav` with `WavReadResult` and `WavError`, `Resampler`, `Augmentations`.
- Float codecs: `Float.toHalfBits()`, `Short.halfBitsToFloat()`, `toHalfBytes()`, `toFloat32Bytes()` and inverses.

## Dependencies

`:core:model`. Tests use the golden data in `src/test/resources/golden/` (made by `scripts/golden/generate_golden.py`).
The Whisper mel filters are the classpath resource `whisper_mel_80.bin`.

## Notes

Explicit API mode is on and Kover requires 80 percent line coverage. Instances of `Fft`, `Mfcc`, `WhisperLogMel` and
`Dtw` reuse scratch buffers and must not be shared between threads.
