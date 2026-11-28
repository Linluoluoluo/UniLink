"""导出并校验供 Spring ONNX Runtime 使用的 UniLink 智能成局模型。"""

from __future__ import annotations

import argparse
from pathlib import Path

import torch

from unilink_matching.onnx_export import (
    INPUT_NAMES,
    compare_outputs,
    example_inputs,
    export_checkpoint,
    load_policy,
    randomized_inputs,
)


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Export UniLink matching checkpoint to ONNX")
    parser.add_argument(
        "--checkpoint",
        type=Path,
        default=Path("training_runs/graph-softwait-topk-gpu-002-resume/best-checkpoint.pt"),
    )
    parser.add_argument(
        "--output",
        type=Path,
        default=Path("../../server/src/main/resources/models/unilink-matching.onnx"),
    )
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    output = export_checkpoint(args.checkpoint.resolve(strict=True), args.output.resolve())
    wrapper, _ = load_policy(args.checkpoint.resolve(strict=True))
    try:
        import onnxruntime as ort
    except ImportError as error:  # pragma: no cover - command gives an actionable dependency error
        raise RuntimeError("onnxruntime is required to verify the exported model") from error
    session = ort.InferenceSession(str(output), providers=["CPUExecutionProvider"])
    differences: list[float] = []
    for inputs in (example_inputs(), randomized_inputs()):
        with torch.inference_mode():
            expected = wrapper(*inputs)
        actual = session.run(
            None, {name: value.numpy() for name, value in zip(INPUT_NAMES, inputs)}
        )
        differences.append(compare_outputs(expected, actual))
    difference = max(differences)
    print(
        f"ONNX export ready | path={output} size={output.stat().st_size} "
        f"inputs={len(INPUT_NAMES)} maxAbsDiff={difference:.6g}",
        flush=True,
    )


if __name__ == "__main__":
    main()
