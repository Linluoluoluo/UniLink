"""仅监听本机的 UniLink 智能成局模型推理服务。"""

from __future__ import annotations

import argparse
import json
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any

from unilink_matching.production_inference import ProductionMatchingPlanner


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Serve the UniLink trained matching policy")
    parser.add_argument(
        "--checkpoint",
        type=Path,
        default=Path("training_runs/graph-softwait-topk-gpu-002-resume/best-checkpoint.pt"),
    )
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8091)
    parser.add_argument("--device", choices=["cpu", "cuda"], default="cpu")
    parser.add_argument("--temperature", type=float, default=0.8)
    parser.add_argument("--top-k", type=int, default=2)
    parser.add_argument("--rollouts", type=int, default=1)
    parser.add_argument("--maximum-actions", type=int, default=32)
    return parser.parse_args()


class InferenceHandler(BaseHTTPRequestHandler):
    planner: ProductionMatchingPlanner
    maximum_body_bytes = 4 * 1024 * 1024

    def _write(self, status: HTTPStatus, value: dict[str, Any]) -> None:
        body = json.dumps(value, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        self.send_response(status.value)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self) -> None:  # noqa: N802
        if self.path != "/health":
            self._write(HTTPStatus.NOT_FOUND, {"error": "not found"})
            return
        self._write(HTTPStatus.OK, self.planner.health())

    def do_POST(self) -> None:  # noqa: N802
        if self.path != "/v1/propose":
            self._write(HTTPStatus.NOT_FOUND, {"error": "not found"})
            return
        try:
            content_length = int(self.headers.get("Content-Length", "0"))
            if content_length <= 0 or content_length > self.maximum_body_bytes:
                raise ValueError("invalid request body size")
            request = json.loads(self.rfile.read(content_length))
            if not isinstance(request, dict):
                raise ValueError("request must be a JSON object")
            self._write(HTTPStatus.OK, self.planner.propose(request))
        except (KeyError, TypeError, ValueError, json.JSONDecodeError) as error:
            self._write(HTTPStatus.BAD_REQUEST, {"error": str(error)})
        except Exception as error:  # pragma: no cover - keeps model internals off the wire
            self._write(HTTPStatus.INTERNAL_SERVER_ERROR, {"error": type(error).__name__})

    def log_message(self, format: str, *args: Any) -> None:
        print(f"Inference | {self.address_string()} | {format % args}", flush=True)


def main() -> None:
    args = parse_args()
    planner = ProductionMatchingPlanner.from_checkpoint(
        args.checkpoint,
        device=args.device,
        temperature=args.temperature,
        top_k=args.top_k,
        rollouts=args.rollouts,
        maximum_actions=args.maximum_actions,
    )
    InferenceHandler.planner = planner
    server = ThreadingHTTPServer((args.host, args.port), InferenceHandler)
    health = planner.health()
    print(
        f"UniLink inference ready | http://{args.host}:{args.port} | "
        f"policy={health['policyName']} device={health['device']} "
        f"sha256={health['checkpointSha256']}",
        flush=True,
    )
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
