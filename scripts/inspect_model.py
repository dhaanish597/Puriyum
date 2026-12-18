#!/usr/bin/env python3
"""Print input and output tensors of an ONNX model and time one CPU inference on zeros.

Usage: .venv/bin/python scripts/inspect_model.py MODEL.onnx [MODEL2.onnx ...]
Exit code is non-zero if any model fails to load or run on onnxruntime CPU.
"""
from __future__ import annotations

import sys
import time
from pathlib import Path

import numpy as np
import onnx
import onnxruntime as ort

ORT_TO_NUMPY = {
    "tensor(float)": np.float32,
    "tensor(float16)": np.float16,
    "tensor(int64)": np.int64,
    "tensor(int32)": np.int32,
}
DEFAULT_DIM = 1  # used for unknown symbolic dimensions
# Symbolic dimension names exported by optimum for the Whisper encoder, mapped to Whisper's fixed sizes.
KNOWN_DIMS = {"batch_size": 1, "feature_size": 80, "encoder_sequence_length": 3000}


def concrete_shape(shape: list) -> list[int]:
    return [d if isinstance(d, int) else KNOWN_DIMS.get(d, DEFAULT_DIM) for d in shape]


def inspect(path: Path) -> bool:
    print(f"== {path} ({path.stat().st_size} bytes)")
    graph = onnx.load(str(path), load_external_data=False).graph
    ops = sorted({node.op_type for node in graph.node})
    print(f"opset imports: {[(o.domain or 'ai.onnx', o.version) for o in onnx.load(str(path), load_external_data=False).opset_import]}")
    print(f"op types ({len(ops)}): {', '.join(ops)}")
    try:
        session = ort.InferenceSession(str(path), providers=["CPUExecutionProvider"])
    except Exception as error:  # report any load failure and keep going
        print(f"FAILED to load on CPU: {error}")
        return False
    for kind, items in (("input", session.get_inputs()), ("output", session.get_outputs())):
        for item in items:
            print(f"{kind}: name={item.name} type={item.type} shape={item.shape}")
    feeds = {
        i.name: np.zeros(concrete_shape(i.shape), dtype=ORT_TO_NUMPY[i.type]) for i in session.get_inputs()
    }
    try:
        started = time.perf_counter()
        outputs = session.run(None, feeds)
        first_ms = (time.perf_counter() - started) * 1000
        started = time.perf_counter()
        session.run(None, feeds)
        second_ms = (time.perf_counter() - started) * 1000
    except Exception as error:
        print(f"FAILED to run on CPU: {error}")
        return False
    for meta, value in zip(session.get_outputs(), outputs):
        print(f"result: {meta.name} dtype={value.dtype} shape={list(value.shape)}")
    print(f"CPU inference on zeros: first run {first_ms:.1f} ms, second run {second_ms:.1f} ms")
    return True


def main(argv: list[str]) -> int:
    if not argv:
        print(__doc__)
        return 2
    results = [inspect(Path(arg)) for arg in argv]
    return 0 if all(results) else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
