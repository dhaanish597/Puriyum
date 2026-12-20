# ADR-0002: Personal head over frozen Whisper tiny encoder (hybrid matching)

## Status

Accepted

## Date

2026-12-20

## Context

General open-vocabulary speech recognisers fail on dysarthric speech, and no production open-vocabulary model learns personal dysarthric speech in Tamil on a budget Android phone. At the same time, pure template matching (MFCC-DTW alone) can lose accuracy under speed variation and background noise. Running large end-to-end LLM or fine-tuning a full Whisper encoder on a phone is too slow and memory-intensive.

## Decision

Puriyum uses a closed-set personal recognition pipeline (up to 60 user-enrolled phrases) combining three signals inside `:core:recognition`:

1. **MFCC-DTW**: 39-dimensional MFCC sequences compared with diagonal-banded Sakoe-Chiba DTW (D-012) against enrolled templates (`:core:dsp`). Works even if the neural encoder fails or is unavailable.
2. **Neural-embedding DTW**: Frame embeddings from a frozen `whisper_tiny_encoder_int8.onnx` encoder (384-d) run via ONNX Runtime (`:core:ml`), compared with cosine DTW.
3. **Personal softmax head**: Mean-and-std pooled encoder embeddings classified by a small linear softmax head (`PersonalHead`, trained on-device by `HeadTrainer` with frame-subset re-pooling, mixup, Gaussian noise and L2 re-normalisation; D-016).

`ScoreFusion` combines the scores and `Calibrator` derives thresholds and `dOov` / `dOovMfcc` from enrolled takes (approximating leave-one-out calibration with the full head to bound compute). `ConfidenceGate` returns `Confident`, `Ambiguous`, `Reject` or `OutOfVocabulary`.

## Consequences

- **Positive**: Learns personal speech on-device in seconds on the host JVM (1487 ms head train time for 37 phrases in `:tools:eval`) and stays compact (`whisper_tiny_encoder_int8.onnx` is ~10.1 MB). Graceful runtime fallback to MFCC-DTW if the neural encoder cannot initialize. Supports custom and family-only words with zero cloud training.
- **Negative**: Recognises only enrolled phrases (closed set), not free-form dictation. High sensitivity to enrolment variation: on the synthetic smoke dataset, OOV rejection was high (75.00% MFCC, 95.95% Whisper) because `dOov` was calibrated from clean, same-speed takes; tuning on real dysarthric speech is tracked in `docs/ROADMAP.md`.

## Alternatives

- **Open-vocabulary ASR (Whisper decoder or cloud API)**: Rejected due to poor dysarthric accuracy, large model/latency cost, and cloud dependency.
- **Pure MFCC-DTW only**: Retained as a fallback path, but paired with neural embeddings and a trained head for better separability on similar phrases.
- **Fine-tuning the full Whisper encoder on-device**: Rejected because memory, heat and training time exceed budget phone limits.
