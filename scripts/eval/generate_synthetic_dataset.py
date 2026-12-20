#!/usr/bin/env python3
"""Generate a synthetic Tamil smoke-test dataset using espeak-ng.

Reads the 37 Tamil seed phrases from core/data/src/main/assets/phrases/seed_ta_v1.json
and renders 6 takes per phrase (3 speaking speeds x 2 pitches) as 16 kHz mono PCM16 WAVs
under datasets/synthetic_ta_espeak/synth_ta_01/<phraseId>/<n>.wav.

Take layout (sorted numerically for deterministic enrolment/test splits):
  1.wav: speed 145 wpm, pitch 40, clean (enrol take 1 when --takes 2)
  2.wav: speed 145 wpm, pitch 65, clean (enrol take 2 when --takes 2)
  3.wav: speed 120 wpm, pitch 40, clean
  4.wav: speed 120 wpm, pitch 65, +15 dB SNR deterministic babble+white noise
  5.wav: speed 170 wpm, pitch 40, +15 dB SNR deterministic babble+white noise
  6.wav: speed 170 wpm, pitch 65, +15 dB SNR deterministic babble+white noise

Half of all takes (3 of 6) include deterministic 15 dB SNR noise, and 200 ms of
leading/trailing margin is padded so energy VAD has a clean noise floor.

NOTE: This is synthetic, typical TTS speech, NOT dysarthric speech. It exists only
as a smoke test for the :tools:eval harness.
"""

from __future__ import annotations

import argparse
import io
import json
import shutil
import subprocess
import sys
import wave
from pathlib import Path

import librosa
import numpy as np

TARGET_SAMPLE_RATE = 16_000
PAD_SECONDS = 0.20
NOISE_SNR_DB = 15.0
RNG_SEED = 42
PCM16_SCALE = 32768.0

# (take_index, speed_wpm, pitch, add_noise)
TAKE_SPECS: list[tuple[int, int, int, bool]] = [
    (1, 145, 40, False),
    (2, 145, 65, False),
    (3, 120, 40, False),
    (4, 120, 65, True),
    (5, 170, 40, True),
    (6, 170, 65, True),
]


def find_espeak() -> str:
    homebrew = Path("/opt/homebrew/bin/espeak-ng")
    if homebrew.is_file():
        return str(homebrew)
    found = shutil.which("espeak-ng")
    if found:
        return found
    raise FileNotFoundError(
        "espeak-ng not found at /opt/homebrew/bin/espeak-ng or on PATH"
    )


def synthesise_pcm16(espeak: str, text: str, speed: int, pitch: int) -> tuple[np.ndarray, int]:
    cmd = [
        espeak,
        "-v",
        "ta",
        "-s",
        str(speed),
        "-p",
        str(pitch),
        "--stdout",
        text,
    ]
    proc = subprocess.run(cmd, check=True, capture_output=True)
    with wave.open(io.BytesIO(proc.stdout), "rb") as wf:
        if wf.getnchannels() != 1 or wf.getsampwidth() != 2:
            raise ValueError(
                f"Expected mono PCM16 from espeak-ng, got {wf.getnchannels()}ch {wf.getsampwidth() * 8}bit"
            )
        rate = wf.getframerate()
        raw = wf.readframes(wf.getnframes())
    samples = np.frombuffer(raw, dtype=np.int16).astype(np.float32) / PCM16_SCALE
    return samples, rate


def make_babble_white_noise(length: int, rng: np.random.Generator) -> np.ndarray:
    """Create deterministic babble-like noise (amplitude-modulated speech-band noise) plus white noise."""
    white = rng.standard_normal(length).astype(np.float32)
    # Smooth white noise with a short moving average to approximate speech-band energy.
    kernel_size = 11
    kernel = np.ones(kernel_size, dtype=np.float32) / kernel_size
    band = np.convolve(rng.standard_normal(length).astype(np.float32), kernel, mode="same")
    t = np.arange(length, dtype=np.float32) / TARGET_SAMPLE_RATE
    envelope = 0.55 + 0.45 * np.sin(2.0 * np.pi * 3.1 * t) * np.sin(2.0 * np.pi * 1.3 * t + 0.7)
    noise = 0.7 * (band * envelope) + 0.3 * white
    noise_rms = float(np.sqrt(np.mean(noise**2)) + 1e-12)
    return noise / noise_rms


def mix_at_snr(signal: np.ndarray, snr_db: float, rng: np.random.Generator) -> np.ndarray:
    """Pad with margin and mix deterministic noise scaled to snr_db relative to speech RMS."""
    pad = int(round(PAD_SECONDS * TARGET_SAMPLE_RATE))
    padded = np.pad(signal, (pad, pad), mode="constant")
    speech_rms = float(np.sqrt(np.mean(signal**2)) + 1e-12)
    noise_rms = speech_rms / (10.0 ** (snr_db / 20.0))
    noise = make_babble_white_noise(len(padded), rng) * noise_rms
    return np.clip(padded + noise, -1.0, 1.0)


def write_wav_16k(path: Path, samples: np.ndarray) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    pcm16 = np.clip(np.round(samples * PCM16_SCALE), -32768, 32767).astype(np.int16)
    with wave.open(str(path), "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(TARGET_SAMPLE_RATE)
        wf.writeframes(pcm16.tobytes())


def generate_dataset(seed_json: Path, out_dir: Path, speaker: str) -> tuple[int, int]:
    espeak = find_espeak()
    data = json.loads(seed_json.read_text(encoding="utf-8"))
    phrases = data["phrases"]
    rng = np.random.default_rng(RNG_SEED)
    pad = int(round(PAD_SECONDS * TARGET_SAMPLE_RATE))

    total_files = 0
    for phrase in phrases:
        phrase_id = phrase["id"]
        text = phrase["ta"]
        for take_idx, speed, pitch, add_noise in TAKE_SPECS:
            samples, rate = synthesise_pcm16(espeak, text, speed, pitch)
            if rate != TARGET_SAMPLE_RATE:
                samples = librosa.resample(samples, orig_sr=rate, target_sr=TARGET_SAMPLE_RATE)
            if add_noise:
                audio = mix_at_snr(samples, NOISE_SNR_DB, rng)
            else:
                audio = np.clip(np.pad(samples, (pad, pad), mode="constant"), -1.0, 1.0)
            wav_path = out_dir / speaker / phrase_id / f"{take_idx}.wav"
            write_wav_16k(wav_path, audio)
            total_files += 1
    return len(phrases), total_files


def main() -> int:
    repo_root = Path(__file__).resolve().parents[2]
    parser = argparse.ArgumentParser(description="Generate synthetic Tamil espeak-ng smoke dataset.")
    parser.add_argument(
        "--seed",
        type=Path,
        default=repo_root / "core/data/src/main/assets/phrases/seed_ta_v1.json",
        help="Path to seed_ta_v1.json",
    )
    parser.add_argument(
        "--out",
        type=Path,
        default=repo_root / "datasets/synthetic_ta_espeak",
        help="Output dataset root directory",
    )
    parser.add_argument("--speaker", default="synth_ta_01", help="Speaker subdirectory name")
    args = parser.parse_args()

    phrase_count, file_count = generate_dataset(args.seed, args.out, args.speaker)
    print(
        f"Generated {file_count} WAV files ({phrase_count} phrases x {len(TAKE_SPECS)} takes) "
        f"under {args.out / args.speaker}"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
