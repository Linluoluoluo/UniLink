"""在随机用户在线环境中直接训练分层 PPO。"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

import torch

from unilink_matching.models import MaskedHierarchicalActorCritic
from unilink_matching.online_simulator import OnlineMatchingSimulator, OnlineSimulatorConfig
from unilink_matching.online_training import OnlinePpoTrainer, OnlineTrainerConfig


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Train UniLink PPO in the online simulator")
    parser.add_argument("--seed", type=int, default=20261125)
    parser.add_argument("--updates", type=int, default=8)
    parser.add_argument("--rollout-steps", type=int, default=96)
    parser.add_argument("--epochs", type=int, default=3)
    parser.add_argument("--minibatch-size", type=int, default=32)
    parser.add_argument("--learning-rate", type=float, default=3e-4)
    parser.add_argument("--episode-steps", type=int, default=288)
    parser.add_argument("--device", choices=["cpu", "cuda"], default="cpu")
    parser.add_argument("--checkpoint", type=Path, default=Path("checkpoints/online_ppo.pt"))
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    if args.device == "cuda" and not torch.cuda.is_available():
        raise RuntimeError("CUDA was requested but is not available")
    simulator_config = OnlineSimulatorConfig(seed=args.seed, episode_steps=args.episode_steps)
    environment = OnlineMatchingSimulator(simulator_config)
    policy = MaskedHierarchicalActorCritic(
        context_dim=simulator_config.embedding_dim,
        candidate_dim=simulator_config.embedding_dim,
    )
    trainer = OnlinePpoTrainer(
        policy,
        environment,
        OnlineTrainerConfig(
            updates=args.updates,
            rollout_steps=args.rollout_steps,
            epochs_per_update=args.epochs,
            minibatch_size=args.minibatch_size,
            learning_rate=args.learning_rate,
            device=args.device,
        ),
    )
    history = trainer.train()
    trainer.save_checkpoint(args.checkpoint)
    print(
        json.dumps(
            {
                "checkpoint": str(args.checkpoint.resolve()),
                "updates": len(history),
                "lastUpdate": history[-1],
            },
            ensure_ascii=False,
            indent=2,
        )
    )


if __name__ == "__main__":
    main()
