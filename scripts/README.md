# Scripts

Prerequisites: Python 3.12 venv at `.venv/`, and Node.js on PATH (only for `unpack_prototype.py`).
All Python scripts run with the project virtual environment: `.venv/bin/python` (Python 3.12).
The outputs of every script below are committed (except the large fp32 model and `models_cache/`),
so the Gradle build and tests never need Python or the network.

| Script | Run | Writes |
|---|---|---|
| `unpack_prototype.py` | `.venv/bin/python scripts/unpack_prototype.py` | `docs/prototype/NN-name.html`, `EN-NN-name.html`, a `.txt` summary next to each, and `INDEX.md` |
| `fetch_models.sh` | `./scripts/fetch_models.sh [--ci] [--with-fp32]` | Missing int8 model in `app/src/main/assets/models/`; with `--with-fp32` also the fp32 model in `models_cache/`; all verified against `manifest.json` |
| `inspect_model.py` | `.venv/bin/python scripts/inspect_model.py app/src/main/assets/models/whisper_tiny_encoder_int8.onnx` | Prints only: tensor names, types and shapes, op types, and CPU inference time on zeros |
| `golden/generate_golden.py` | `.venv/bin/python scripts/golden/generate_golden.py` | Fixture WAVs, MFCC and Whisper log-mel golden data, the mel filter bank, and the encoder reference values |

## unpack_prototype.py

Unpacks the self-extracting prototype `Puriyum_prototype_screens.html` (28 boards: 14 Tamil-first,
14 English). Each board becomes a static HTML file (default state, no scripts, no fonts; system fonts
are used) and a text summary with visible strings, hex colours and sizes. The bundle structure is
described in the script docstring.

## fetch_models.sh

Reads `app/src/main/assets/models/manifest.json` (pinned Hugging Face revision, SHA-256, size, `location`).
Idempotent: a file that exists with the right SHA-256 is skipped; a wrong SHA-256, wrong size or failed
download removes the partial file and exits non-zero. By default (and with `--ci`) it fetches only models
with `"committed": true` (the int8 encoder), which is nothing when it is already in git. `--with-fp32`
also downloads the fp32 encoder (about 33 MB) into `models_cache/` (git-ignored) for evaluation and the
future snapdragon flavor. The fp32 file is never placed in `app/src/main/assets/models/`, because it
would be packed into the generic APK. `manifest.json` also lists `whisper_mel_80.bin` under `resources`.

## golden/generate_golden.py

Deterministic (fixed seeds). Reference implementations: `python_speech_features` for MFCC and
`transformers.WhisperFeatureExtractor` for Whisper log-mel. Pinned versions are in
`golden/requirements.txt`. The script header documents the exact formulas the Kotlin port must match.

| Output | Location |
|---|---|
| Fixture WAVs (PCM16 mono 16 kHz): `tone_sweep_1200ms`, `noise_3000ms`, `speech_like_mfcc` | `core/dsp/src/test/resources/golden/` |
| `mfcc_speech_like.json` | same folder |
| `whisper_logmel_<fixture>.json` and `.bin` (float32 little-endian [80, 3000]) | same folder |
| `whisper_mel_80.bin` (float32 little-endian [80, 201]) | `core/dsp/src/main/resources/` |
| `encoder_ref.json` (int8 and fp32 encoder reference values) | `scripts/golden/out/` |

The encoder reference needs the int8 model in `app/src/main/assets/models/` and the fp32 model in
`models_cache/`; run `./scripts/fetch_models.sh --with-fp32` first. Re-running the script produces byte-identical outputs on the same
library versions.
