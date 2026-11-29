"""训练进度的终端与文件双写日志。"""

from __future__ import annotations

import re
from collections import deque
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, TextIO


SHANGHAI = timezone(timedelta(hours=8))
TRAIN_ID_PATTERN = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$")


def validate_train_id(train_id: str) -> str:
    if not TRAIN_ID_PATTERN.fullmatch(train_id):
        raise ValueError(
            "train-id must be 1-64 characters using letters, numbers, dot, underscore or hyphen"
        )
    return train_id


def default_train_id(seed: int, now: datetime | None = None) -> str:
    timestamp = (now or datetime.now(SHANGHAI)).astimezone(SHANGHAI)
    return f"train-{timestamp:%Y%m%d-%H%M%S}-s{seed}"


def unique_train_id(run_root: Path, seed: int, now: datetime | None = None) -> str:
    base = default_train_id(seed, now)
    if not (run_root / base).exists():
        return base
    suffix = 2
    while (run_root / f"{base}-{suffix:02d}").exists():
        suffix += 1
    return f"{base}-{suffix:02d}"


def format_duration(seconds: float) -> str:
    total = max(0, int(round(seconds)))
    hours, remainder = divmod(total, 3600)
    minutes, seconds = divmod(remainder, 60)
    return f"{hours:02d}:{minutes:02d}:{seconds:02d}"


class TrainingRunLogger:
    """所有正常训练输出都通过该对象同步写入 stdout 与 train.log。"""

    def __init__(
        self,
        run_root: Path,
        train_id: str,
        *,
        total_updates: int,
        log_every: int,
    ) -> None:
        if total_updates < 1 or log_every < 1:
            raise ValueError("total_updates and log_every must be positive")
        self.train_id = validate_train_id(train_id)
        self.total_updates = total_updates
        self.log_every = log_every
        self.run_dir = run_root / self.train_id
        if self.run_dir.exists() and any(self.run_dir.iterdir()):
            raise FileExistsError(f"training run already exists: {self.run_dir}")
        self.run_dir.mkdir(parents=True, exist_ok=True)
        self.log_path = self.run_dir / "train.log"
        self.checkpoint_path = self.run_dir / "checkpoint.pt"
        self._file: TextIO = self.log_path.open("w", encoding="utf-8", newline="\n")
        self._recent_rewards: deque[float] = deque(maxlen=10)
        self._event_keys = ("formalSelections", "formalGroups", "postMerges")

    def __enter__(self) -> "TrainingRunLogger":
        return self

    def __exit__(self, exc_type, exc_value, traceback) -> None:
        self.close()

    def close(self) -> None:
        if not self._file.closed:
            self._file.close()

    def write(self, message: str = "") -> None:
        print(message, flush=True)
        self._file.write(message + "\n")
        self._file.flush()

    def start(self, config: dict[str, Any], checkpoint_path: Path) -> None:
        self.write("=" * 96)
        self.write(f"UniLink Online PPO | train-id={self.train_id}")
        self.write(
            "Config | "
            f"updates={config['updates']} rollout={config['rolloutSteps']} epochs={config['epochs']} "
            f"batch={config['minibatchSize']} lr={config['learningRate']:.6f} "
            f"episode={config['episodeSteps']} device={config['device']} seed={config['seed']} "
            f"model={config.get('model', 'legacy')} "
            f"envs={config.get('rolloutEnvs', 1)} precision={config.get('precision', 'fp32')}"
            + (f" opening/cap={config['activeUsers']}" if config.get("activeUsers") is not None else "")
        )
        self.write(
            "Schedule | "
            f"entropy={config.get('entropyInitial', 0.01):.4f}->"
            f"{config.get('entropyFinal', 0.001):.4f} | "
            f"heldout={config.get('evaluationSeeds', 0)} fixed seeds | "
            f"decode=T{config.get('decodeTemperature', 0.8):.2f}/top-"
            f"{config.get('decodeTopK', 2)}"
        )
        self.write(f"Log | {self.log_path.resolve()}")
        self.write(f"Checkpoint | {checkpoint_path.resolve()}")
        self.write("-" * 96)
        event_caption = "events(S/G/M)"
        if config.get("domain") == "team":
            self._event_keys = ("applications", "invitations", "acceptedInvitations")
            event_caption = "events(A/I/J)"
        self.write(
            f"update      reward/avg10    {event_caption}  actions(W/C/E/S)  users/groups/viable  "
            "cgR    loss/compat/H/coef/KL       eval(R/S/W)       elapsed"
        )

    def update(self, record: dict[str, Any], elapsed_seconds: float) -> None:
        reward = float(record["rolloutReward"])
        self._recent_rewards.append(reward)
        update = int(record["update"])
        if update != 1 and update != self.total_updates and update % self.log_every != 0:
            return
        average_reward = sum(self._recent_rewards) / len(self._recent_rewards)
        events = record.get("eventCounts", {})
        actions = record.get("actionCounts", {})
        environment = record.get("environment", {})
        evaluation = record.get("heldoutEvaluation", {})
        timing = record.get("timing")
        evaluation_text = (
            f"{float(evaluation['reward']):>6.2f}/"
            f"{float(evaluation['selectionRate']) * 100:>4.1f}%/"
            f"{float(evaluation['waitShare']) * 100:>4.1f}%"
            if evaluation
            else "     -/    -/    -"
        )
        self.write(
            f"[{update:04d}/{self.total_updates:04d}] "
            f"{reward:>7.3f}/{average_reward:>7.3f}  "
            + "/".join(f"{int(events.get(key, 0)):>3}" for key in self._event_keys) + "            "
            + f"{int(actions.get('WAIT', 0)):>3}/"
            f"{int(actions.get('CREATE_GROUP', 0)):>3}/"
            f"{int(actions.get('EDIT_GROUP', 0)):>3}/"
            f"{int(actions.get('SHOW_GROUP', 0)):>3}      "
            f"{int(environment.get('activeUsers', 0)):>3}/"
            f"{int(environment.get('activeCandidateGroups', 0)):>3}/"
            f"{int(environment.get('candidateGroupPotential', {}).get('viableGroupCount', 0)):>3}  "
            f"{float(environment.get('candidateGroupReward', 0.0)):>6.3f}  "
            f"{float(record['loss']):>7.4f}/"
            f"{float(record.get('compatibilityLoss', 0.0)):>6.3f}/"
            f"{float(record['entropy']):>6.3f}/"
            f"{float(record.get('entropyCoefficient', 0.0)):>5.3f}/"
            f"{float(record['approximateKl']):>7.4f}  "
            f"{evaluation_text}  "
            f"{format_duration(elapsed_seconds)}"
            + (f"  R/U/E={timing['rolloutSeconds']:.1f}/{timing['updateSeconds']:.1f}/"
               f"{timing['heldoutSeconds']:.1f}s" if timing else "")
        )

    def best(self, update: int, reward: float, checkpoint_path: Path) -> None:
        self.write(
            f"Best | update={update:04d} heldoutReward={reward:.3f} | "
            f"{checkpoint_path.resolve()}"
        )

    def resume(self, checkpoint_path: Path, completed_updates: int, best_reward: float) -> None:
        self.write(
            f"Resume | from={checkpoint_path.resolve()} completed={completed_updates} "
            f"bestHeldoutReward={best_reward:.3f}"
        )

    def finish(self, history: list[dict[str, Any]], elapsed_seconds: float, checkpoint_path: Path) -> None:
        recent = [float(record["rolloutReward"]) for record in history[-10:]]
        recent_average = sum(recent) / max(1, len(recent))
        self.write("-" * 96)
        self.write(
            f"Done | updates={len(history)} avg10={recent_average:.3f} "
            f"elapsed={format_duration(elapsed_seconds)}"
        )
        self.write(f"Checkpoint | {checkpoint_path.resolve()}")
        self.write(f"Log | {self.log_path.resolve()}")
        self.write("=" * 96)
