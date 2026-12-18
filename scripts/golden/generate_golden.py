#!/usr/bin/env python3
"""Generate deterministic golden test data for :core:dsp (source of truth sections 12, 25.2, 25.3).

Run: .venv/bin/python scripts/golden/generate_golden.py
Outputs are committed, so the Gradle tests never need Python.

Writes
  core/dsp/src/main/resources/whisper_mel_80.bin          float32 LE [80, 201], row-major
  core/dsp/src/test/resources/golden/tone_sweep_1200ms.wav, noise_3000ms.wav, speech_like_mfcc.wav
  core/dsp/src/test/resources/golden/mfcc_speech_like.json
  core/dsp/src/test/resources/golden/whisper_logmel_<fixture>.json + .bin   (float32 LE [80, 3000])
  scripts/golden/out/encoder_ref.json                      int8 and fp32 encoder reference values

All fixtures use fixed seeds. Every number in the JSON files comes from the reference code.

=====================================================================================
MFCC reference: python_speech_features 0.6 (function mfcc), exact behaviour
=====================================================================================
Call: mfcc(signal, samplerate=16000, winlen=0.025, winstep=0.01, numcep=13, nfilt=26,
           nfft=512, lowfreq=20, highfreq=7600, preemph=0.97, ceplifter=22,
           appendEnergy=True, winfunc=numpy.hamming)
Input: float64 samples = int16 / 32768.0 (exact). All arithmetic is float64.

1. Pre-emphasis: y[0] = x[0]; y[n] = x[n] - 0.97 * x[n-1] for n >= 1.
2. Framing (sigproc.framesig): frame_len = round_half_up(0.025 * 16000) = 400, frame_step = 160.
   numframes = 1 if len <= 400 else 1 + ceil((len - 400) / 160). The signal is zero padded at the
   end to (numframes - 1) * 160 + 400 samples, so the last frame is zero padded. No centre padding,
   no padding at the start. Each frame is multiplied by numpy.hamming(400), which is the SYMMETRIC
   Hamming window 0.54 - 0.46 * cos(2*pi*n / 399), n = 0..399.
3. Power spectrum (sigproc.powspec): rfft of the windowed frame zero padded to NFFT = 512, giving 257
   bins; pspec = (1 / 512) * |X[k]|^2 (note 1/NFFT, NOT 1/frame_len).
4. Frame energy: energy = sum over the 257 bins of pspec (windowed frame, bins not doubled).
   If energy == 0 it is replaced by numpy.finfo(float).eps (2.220446049250313e-16). The library
   comment says "unwindowed" but the frames are already windowed.
5. Mel filter bank (base.get_filterbanks): mel(f) = 2595 * log10(1 + f / 700) (HTK scale),
   inverse f = 700 * (10^(m / 2595) - 1). 28 points linearly spaced in mel between mel(20) and
   mel(7600). bin[i] = floor((512 + 1) * hz[i] / 16000) (integer FFT bin; note nfft + 1). For filter
   j = 0..25 with edges bin[j], bin[j+1], bin[j+2]:
     for i in [bin[j], bin[j+1]):   w[j][i] = (i - bin[j]) / (bin[j+1] - bin[j])      (rising)
     for i in [bin[j+1], bin[j+2]): w[j][i] = (bin[j+2] - i) / (bin[j+2] - bin[j+1])  (falling)
   (the peak bin bin[j+1] has weight 1, bin[j+2] has weight 0). Filter weights are NOT area
   normalised. Filter energies = pspec . w^T, shape [T, 26]; zero results are replaced by eps.
6. log: natural log (numpy.log) of the filter energies, with the eps floor above (this differs from
   the 1e-10 floor written in section 12.1; with eps the two agree except for digital silence).
7. DCT: scipy.fftpack.dct(type=2, norm='ortho') along the filter axis, keep the first 13 outputs.
8. Lifter (base.lifter), applied to all 13 coefficients n = 0..12:
     c[n] *= 1 + (22 / 2) * sin(pi * n / 22)        (factor for n = 0 is 1)
9. appendEnergy: c0 is then REPLACED by the natural log of the frame energy from step 4
   (after lifting, so lifting does not affect it).
Then, outside mfcc():
10. Deltas (base.delta with N = 2): d[t] = sum_{n=-2..2} n * c[t+n] / 10, where the denominator is
    2 * (1^2 + 2^2) = 10 and the sequence is padded by edge replication (numpy.pad mode='edge')
    N frames on both sides. Delta-delta is delta applied to the delta matrix, same rule.
11. Concatenate [c (13), d (13), dd (13)] per frame -> [T, 39].
12. CMVN per utterance, per dimension: x = (x - mean_t(x)) / (std_t(x) + 1e-5), with numpy.std using
    ddof = 0 (population standard deviation).

=====================================================================================
Whisper log-mel reference: transformers.WhisperFeatureExtractor (default whisper-tiny settings)
=====================================================================================
80 mels, n_fft 400, hop 160, chunk 30 s, sampling rate 16000, no dithering, no normalisation.
Pipeline (checked here against an independent numpy re-implementation):
1. Pad (or truncate) the waveform with zeros at the end to 480000 samples.
2. STFT: reflect pad 200 samples (n_fft / 2) on both sides of the padded waveform (centre = True),
   frames of 400 samples with hop 160, periodic Hann window w[n] = 0.5 - 0.5 * cos(2*pi*n / 400),
   n = 0..399 (denominator 400, not 399). rfft with n = 400 gives 201 bins.
3. Power: |X|^2 (no scaling). 480000 / 160 + 1 = 3001 frames; the LAST frame is dropped -> 3000.
4. Mel: filters [80, 201] (librosa Slaney scale and Slaney area normalisation) times the power
   spectrogram -> [80, 3000].
5. log10(max(mel, 1e-10)).
6. x = max(x, max_over_all_80x3000(x) - 8.0).
7. x = (x + 4.0) / 4.0.
Fully padded frames have mel power 0, so after step 5 they equal -10 and after steps 6 and 7 they all
equal the constant (max(-10, global_max - 8) + 4) / 4. A frame i covers original samples
[160 * i - 200, 160 * i + 200), so it touches real audio when 160 * i - 200 <= N - 1, i.e. there
are floor((N + 199) / 160) + 1 such frames (capped at 3000) for N real samples. The JSON stores that
count, the constant, and the first frame index that equals the constant exactly. The global max in
step 6 is attained on real-audio frames, so computing only the first frames (plus margin) and
filling the rest with the constant is exactly equivalent.
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

import numpy as np
import soundfile as sf

ROOT = Path(__file__).resolve().parents[2]
GOLDEN_DIR = ROOT / "core" / "dsp" / "src" / "test" / "resources" / "golden"
MEL_BIN = ROOT / "core" / "dsp" / "src" / "main" / "resources" / "whisper_mel_80.bin"
OUT_DIR = ROOT / "scripts" / "golden" / "out"
MODELS_DIR = ROOT / "app" / "src" / "main" / "assets" / "models"
CACHE_DIR = ROOT / "models_cache"

SAMPLE_RATE = 16000
SEED = 20240601
INT16_SCALE = 32768.0
MFCC_PARAMS = {
    "samplerate": SAMPLE_RATE, "winlen": 0.025, "winstep": 0.01, "numcep": 13, "nfilt": 26,
    "nfft": 512, "lowfreq": 20, "highfreq": 7600, "preemph": 0.97, "ceplifter": 22,
    "appendEnergy": True, "winfunc": "numpy.hamming", "delta_N": 2, "cmvn_std_epsilon": 1e-5,
    "cmvn_ddof": 0, "frame_length_samples": 400, "frame_step_samples": 160,
}
DEBUG_MFCC_FRAME = 10
WHISPER_SAMPLES = 480_000
WHISPER_FRAMES = 3000
WHISPER_HOP = 160
WHISPER_N_FFT = 400
FIXTURE_PEAK = 0.6


# ------------------------------------------------------------------ fixtures

def to_int16(signal: np.ndarray, peak: float) -> np.ndarray:
    scaled = signal / np.max(np.abs(signal)) * peak
    return np.round(np.clip(scaled, -1.0, 1.0) * 32767.0).astype(np.int16)


def harmonic_sum(phase: np.ndarray, f0: np.ndarray, weights) -> np.ndarray:
    """Sum of harmonics of ``f0`` below 7.5 kHz; ``weights(k, t_index)`` gives amplitudes."""
    out = np.zeros_like(phase)
    for k in range(1, int(7500 / f0.min()) + 1):
        amp = weights(k)
        out += np.where(k * f0 < 7500, amp, 0.0) * np.sin(k * phase)
    return out


def make_tone_sweep() -> np.ndarray:
    n = int(1.2 * SAMPLE_RATE)
    t = np.arange(n) / SAMPLE_RATE
    f0 = 130.0 + 110.0 * (t / 1.2) ** 1.3
    phase = 2 * np.pi * np.cumsum(f0) / SAMPLE_RATE
    voiced = harmonic_sum(phase, f0, lambda k: 1.0 / k)
    syllables = 0.55 + 0.45 * np.cos(2 * np.pi * 3.5 * t)
    fade = np.clip(np.minimum(t, 1.2 - t) / 0.03, 0.0, 1.0)
    envelope = np.sin(np.pi * t / 1.2) ** 0.7 * syllables * fade
    return to_int16(voiced * envelope, FIXTURE_PEAK)


def make_noise() -> np.ndarray:
    rng = np.random.default_rng(SEED)
    return to_int16(rng.normal(0.0, 0.1, int(3.0 * SAMPLE_RATE)), 0.45)


def make_speech_like() -> np.ndarray:
    n = SAMPLE_RATE
    t = np.arange(n) / SAMPLE_RATE
    f0 = 110.0 + 30.0 * t + 4.0 * np.sin(2 * np.pi * 5.0 * t)
    phase = 2 * np.pi * np.cumsum(f0) / SAMPLE_RATE
    formants = [(500 + 250 * t, 90.0, 1.0), (1500 - 400 * t, 140.0, 0.7), (2500 + 100 * np.sin(2 * np.pi * t), 200.0, 0.4)]

    def weights(k: int) -> np.ndarray:
        freq = k * f0
        bumps = sum(g * np.exp(-0.5 * ((freq - centre) / bw) ** 2) for centre, bw, g in formants)
        return (0.02 + bumps) / k ** 0.5

    voiced = harmonic_sum(phase, f0, weights)
    rng = np.random.default_rng(SEED + 1)
    syllables = np.clip(np.sin(2 * np.pi * 3.0 * t) * 1.6 + 0.4, 0.05, 1.0)
    fade = np.clip(np.minimum(t, 1.0 - t) / 0.02, 0.0, 1.0)
    signal = voiced / np.max(np.abs(voiced)) * syllables * fade + rng.normal(0.0, 0.004, n)
    return to_int16(signal, 0.7)


def write_fixtures() -> dict[str, np.ndarray]:
    GOLDEN_DIR.mkdir(parents=True, exist_ok=True)
    fixtures = {
        "tone_sweep_1200ms": make_tone_sweep(),
        "noise_3000ms": make_noise(),
        "speech_like_mfcc": make_speech_like(),
    }
    for name, samples in fixtures.items():
        sf.write(GOLDEN_DIR / f"{name}.wav", samples, SAMPLE_RATE, subtype="PCM_16")
        print(f"wrote {name}.wav: {len(samples)} samples, peak {np.max(np.abs(samples))}")
    return fixtures


def read_wav_int16(name: str) -> np.ndarray:
    samples, rate = sf.read(GOLDEN_DIR / f"{name}.wav", dtype="int16")
    assert rate == SAMPLE_RATE and samples.ndim == 1
    return samples


# ------------------------------------------------------------------ MFCC

def mfcc_stages(signal: np.ndarray) -> dict:
    """Run python_speech_features stage by stage and check it against the library's mfcc()."""
    from python_speech_features import base, delta, sigproc
    from scipy.fftpack import dct

    p = MFCC_PARAMS
    emph = sigproc.preemphasis(signal, p["preemph"])
    frames = sigproc.framesig(emph, p["winlen"] * p["samplerate"], p["winstep"] * p["samplerate"], np.hamming)
    pspec = sigproc.powspec(frames, p["nfft"])
    energy = np.where(pspec.sum(1) == 0, np.finfo(float).eps, pspec.sum(1))
    fbank = base.get_filterbanks(p["nfilt"], p["nfft"], p["samplerate"], p["lowfreq"], p["highfreq"])
    fb_energy = pspec @ fbank.T
    fb_energy = np.where(fb_energy == 0, np.finfo(float).eps, fb_energy)
    ceps = base.lifter(dct(np.log(fb_energy), type=2, axis=1, norm="ortho")[:, : p["numcep"]], p["ceplifter"])
    ceps[:, 0] = np.log(energy)
    reference = base.mfcc(
        signal, p["samplerate"], p["winlen"], p["winstep"], p["numcep"], p["nfilt"], p["nfft"],
        p["lowfreq"], p["highfreq"], p["preemph"], p["ceplifter"], p["appendEnergy"], np.hamming,
    )
    assert np.array_equal(ceps, reference), "staged pipeline differs from python_speech_features.mfcc"
    d1 = delta(ceps, p["delta_N"])
    d2 = delta(d1, p["delta_N"])
    return {"pspec": pspec, "fb_energy": fb_energy, "energy": energy, "ceps": ceps,
            "features": np.concatenate([ceps, d1, d2], axis=1), "filterbank": fbank}


def cmvn(features: np.ndarray) -> tuple[np.ndarray, np.ndarray, np.ndarray]:
    mean = features.mean(axis=0)
    std = features.std(axis=0, ddof=MFCC_PARAMS["cmvn_ddof"])
    return (features - mean) / (std + MFCC_PARAMS["cmvn_std_epsilon"]), mean, std


def write_mfcc_golden() -> None:
    name = "speech_like_mfcc"
    samples = read_wav_int16(name)
    stages = mfcc_stages(samples.astype(np.float64) / INT16_SCALE)
    normalised, mean, std = cmvn(stages["features"])
    frame = DEBUG_MFCC_FRAME
    golden = {
        "description": "python_speech_features 0.6 MFCC + delta + delta-delta + per-utterance CMVN; see generate_golden.py header",
        "wavFile": f"{name}.wav",
        "sampleCount": int(len(samples)),
        "sampleScaling": "float64 sample = int16 / 32768.0",
        "params": MFCC_PARAMS,
        "frameCount": int(stages["ceps"].shape[0]),
        "debugFrameIndex": frame,
        "powerSpectrumFrame": stages["pspec"][frame].tolist(),
        "filterbankEnergiesFrame": stages["fb_energy"][frame].tolist(),
        "logEnergy": np.log(stages["energy"]).tolist(),
        "cepstra13": stages["ceps"].tolist(),
        "featuresBeforeCmvn": stages["features"].tolist(),
        "cmvnMean": mean.tolist(),
        "cmvnStd": std.tolist(),
        "features": normalised.tolist(),
        "shape": list(normalised.shape),
    }
    path = GOLDEN_DIR / "mfcc_speech_like.json"
    path.write_text(json.dumps(golden), encoding="utf-8")
    print(f"wrote {path.name}: shape {normalised.shape}, {path.stat().st_size} bytes")


# ------------------------------------------------------------------ Whisper log-mel

def export_mel_filters() -> np.ndarray:
    import librosa
    from transformers import WhisperFeatureExtractor

    filters = librosa.filters.mel(sr=SAMPLE_RATE, n_fft=WHISPER_N_FFT, n_mels=80).astype("<f4")
    assert filters.shape == (80, 201)
    MEL_BIN.parent.mkdir(parents=True, exist_ok=True)
    MEL_BIN.write_bytes(np.ascontiguousarray(filters).tobytes())
    hf_filters = np.asarray(WhisperFeatureExtractor().mel_filters).T
    diff = float(np.max(np.abs(filters.astype(np.float64) - hf_filters)))
    print(f"wrote {MEL_BIN.name}: {MEL_BIN.stat().st_size} bytes; max abs diff vs WhisperFeatureExtractor filters = {diff:.3e}")
    return filters


def numpy_whisper_logmel(samples: np.ndarray, filters: np.ndarray) -> tuple[np.ndarray, float]:
    """Independent re-implementation of the pipeline in the header (float64)."""
    padded = np.zeros(WHISPER_SAMPLES)
    padded[: len(samples)] = samples
    reflected = np.pad(padded, WHISPER_N_FFT // 2, mode="reflect")
    window = 0.5 - 0.5 * np.cos(2 * np.pi * np.arange(WHISPER_N_FFT) / WHISPER_N_FFT)
    count = 1 + (len(reflected) - WHISPER_N_FFT) // WHISPER_HOP
    index = np.arange(WHISPER_N_FFT)[None, :] + WHISPER_HOP * np.arange(count)[:, None]
    power = np.abs(np.fft.rfft(reflected[index] * window, axis=1)) ** 2
    mel = filters.astype(np.float64) @ power[:-1].T
    log_spec = np.log10(np.maximum(mel, 1e-10))
    log_max = float(log_spec.max())
    log_spec = np.maximum(log_spec, log_max - 8.0)
    return (log_spec + 4.0) / 4.0, log_max


def frames_touching_audio(sample_count: int) -> int:
    return min(WHISPER_FRAMES, (sample_count + WHISPER_N_FFT // 2 - 1) // WHISPER_HOP + 1)


def whisper_golden(name: str, extractor, filters: np.ndarray) -> np.ndarray:
    samples = read_wav_int16(name)
    audio = (samples.astype(np.float64) / INT16_SCALE).astype(np.float32)
    logmel = extractor(audio, sampling_rate=SAMPLE_RATE, return_tensors="np").input_features[0].astype(np.float32)
    assert logmel.shape == (80, WHISPER_FRAMES)
    mine, log_max = numpy_whisper_logmel(audio.astype(np.float64), filters)
    cross_check = float(np.max(np.abs(mine - logmel)))
    touching = frames_touching_audio(len(samples))
    constant = float(logmel[0, -1])
    tail = logmel[:, touching:]
    assert np.all(tail == tail[0, 0]) and abs(float(tail[0, 0]) - constant) == 0.0, "padded frames are not constant"
    varying = np.where(np.any(logmel != logmel[0, -1], axis=0))[0]
    first_constant = int(varying.max()) + 1 if varying.size else 0
    (GOLDEN_DIR / f"whisper_logmel_{name}.bin").write_bytes(np.ascontiguousarray(logmel, dtype="<f4").tobytes())
    meta = {
        "description": "transformers.WhisperFeatureExtractor() output for the fixture WAV; see generate_golden.py header",
        "wavFile": f"{name}.wav",
        "sampleCount": int(len(samples)),
        "sampleScaling": "float32 sample = int16 / 32768.0",
        "binFile": f"whisper_logmel_{name}.bin",
        "binFormat": "float32 little-endian, row-major, shape [80, 3000] (mel bin major)",
        "shape": [80, WHISPER_FRAMES],
        "framesTouchingRealAudio": touching,
        "firstConstantFrameIndex": first_constant,  # all frames from here on equal the constant exactly
        "paddedFrameConstant": constant,
        "globalMaxLog10BeforeClamp": log_max,
        "clampFloorLog10": log_max - 8.0,
        "min": float(logmel.min()),
        "max": float(logmel.max()),
        "firstFrameFirst8": logmel[:8, 0].tolist(),
        "numpyReimplementationMaxAbsDiff": cross_check,
        "melFilterBin": "core/dsp/src/main/resources/whisper_mel_80.bin",
    }
    (GOLDEN_DIR / f"whisper_logmel_{name}.json").write_text(json.dumps(meta, indent=2), encoding="utf-8")
    print(f"wrote whisper_logmel_{name}: touching={touching} firstConstant={first_constant} "
          f"constant={constant:.6f} numpy cross-check max abs diff={cross_check:.2e}")
    return logmel


# ------------------------------------------------------------------ encoder reference

def encoder_reference(logmel: np.ndarray) -> None:
    import hashlib

    import onnxruntime as ort

    models = {"int8": MODELS_DIR / "whisper_tiny_encoder_int8.onnx", "fp32": CACHE_DIR / "whisper_tiny_encoder_fp32.onnx"}
    result = {"input": "whisper_logmel_tone_sweep_1200ms (golden), shape [1, 80, 3000]", "onnxruntime": ort.__version__,
              "provider": "CPUExecutionProvider", "variants": {}}
    outputs = {}
    for key, path in models.items():
        file = path.name
        if not path.exists():
            print(f"skip encoder reference for {key}: {path} missing (run scripts/fetch_models.sh --with-fp32)")
            continue
        session = ort.InferenceSession(str(path), providers=["CPUExecutionProvider"])
        out = session.run(None, {"input_features": logmel[None, ...]})[0]
        frames = out[0]
        outputs[key] = frames
        result["variants"][key] = {
            "file": file,
            "sha256": hashlib.sha256(path.read_bytes()).hexdigest(),
            "outputShape": list(out.shape),
            "first3FramesFirst8Dims": frames[:3, :8].tolist(),
            "l2NormFrames0To9": np.linalg.norm(frames[:10], axis=1).tolist(),
        }
    if len(outputs) == 2:
        a, b = outputs["int8"][:60], outputs["fp32"][:60]
        cos = np.sum(a * b, axis=1) / (np.linalg.norm(a, axis=1) * np.linalg.norm(b, axis=1))
        result["int8VsFp32CosineFirst60Frames"] = {"mean": float(cos.mean()), "min": float(cos.min())}
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    (OUT_DIR / "encoder_ref.json").write_text(json.dumps(result, indent=2), encoding="utf-8")
    print(f"wrote encoder_ref.json for {sorted(outputs)}")


def main() -> int:
    write_fixtures()
    write_mfcc_golden()
    filters = export_mel_filters()
    from transformers import WhisperFeatureExtractor

    extractor = WhisperFeatureExtractor()
    logmels = {name: whisper_golden(name, extractor, filters) for name in ("tone_sweep_1200ms", "noise_3000ms")}
    encoder_reference(logmels["tone_sweep_1200ms"])
    return 0


if __name__ == "__main__":
    sys.exit(main())
