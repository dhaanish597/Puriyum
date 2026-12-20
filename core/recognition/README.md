# `:core:recognition` (pure JVM)

## Purpose

On-device personal recognition logic and speech-safety authorization: neural encoder interface, embedding pooling, personal softmax head and trainer, template store, score fusion, leave-one-out calibrator, confidence gate, phrase quality analyzer, `Recognizer` orchestration, and the `SpeakAuthorization` / `SelectionAuthorizer` types enforcing INV-01 and INV-02.

## Public API

- `RecognitionConfig`: every tunable recognition constant (Appendix B).
- `NeuralEncoder`, `EncoderInfo`, `EncodedUtterance`, `EmbeddingPooling`: encoder contract and frame/utterance pooling.
- `PersonalHead`, `HeadTrainer`, `TrainingTake`, `HeadTrainingResult`: multinomial logistic regression head trained on device.
- `TemplateStore`, `TakeTemplate`, `ScoreFusion`, `FusionWeights`: DTW template matching and calibrated score fusion.
- `Calibrator`, `Calibration`, `CalibrationInput`, `CalibrationOutcome`, `LooMetrics`: leave-one-out calibration.
- `ConfidenceGate`, `PhraseQualityAnalyzer`: Confident / Ambiguous / Reject gate and weak-phrase diagnosis.
- `Recognizer`, `ActiveVoiceModel`, `RecognitionOutcome`, `RecognitionLatency`: end-to-end recognition pipeline.
- `SelectionAuthorizer`, `UserSelection`, `UserTap`, `SpeakAuthorization`, `PendingSafetyConfirmation`, `AuthorizationResult`: type-enforced INV-01 and INV-02 guards.

## Dependencies

`:core:model`, `:core:dsp`, `kotlinx-coroutines-core`, `kotlinx-serialization-json`.

## Notes

Explicit API mode is enabled and Kover enforces 80 percent line coverage. Zero Android dependencies.
