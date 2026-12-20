# `:core:audio` (Android library)

## Purpose

Push-to-talk capture with live levels and auto-stop, and playback of family-voice clips.

## Public API

- `AudioCapture`: `levels` (0..1, attack 0.5, release 0.1, at most 30 Hz), `isRecording`, `suspend record(): CaptureResult`, `stop()`.
- `CaptureResult.Captured(pcm, durationMs, reason)` or `CaptureResult.Failed(RecordingError)`; `RecordingError` is `PermissionDenied`, `DeviceUnavailable`, `TooShort` or `Interrupted`.
- `AudioPlayer`: `isPlaying`, `suspend play(pcm)`, `stop()`. Uses `USAGE_ASSISTANCE_ACCESSIBILITY` and `CONTENT_TYPE_SPEECH`.
- `AndroidAudioCapture`, `AndroidAudioPlayer` (production) and `AudioModule` (Hilt bindings).
- Testable cores: `PcmAudioCapture` over `PcmSourceFactory`, `PcmAudioPlayer` over `PcmTrackFactory`, `LevelMeter`, `AutoStopPolicy`, `AudioConfig`.

## Behaviour

- 16 kHz mono PCM16, `VOICE_RECOGNITION` with `MIC` fallback, `NoiseSuppressor` when available, never automatic gain control.
- Auto-stop after 1.5 s of silence once speech was heard, hard maximum 8 s, minimum 0.4 s (shorter is `TooShort`).
- The noise floor starts at -59 dBFS and rises at 0.05 dB per 20 ms chunk (2.5 dB/s). Steady noise at -45 dBFS adapts to silence near 2 s and stops near 3.5 s; at -40 dBFS it stops near 5.5 s; steady noise at about -33.75 dBFS or louder (such as -30 dBFS) runs to the 8 s maximum.
- INV-08: nothing records unless the UI calls `record()`. The UI must call `stop()` on `ON_STOP`. No service, no wake lock.
- Does not depend on `:core:data`; the app binds a wipe hook that calls `stop()` on both interfaces.

## Dependencies

`:core:dsp`, `:core:model`.
