"""在随机用户在线环境中直接训练分层 PPO。"""

from __future__ import annotations

import argparse
import time
from pathlib import Path

import torch

from unilink_matching.models import MaskedHierarchicalActorCritic
from unilink_matching.online_model import OnlineGraphMatchingPolicy
from unilink_matching.online_simulator import OnlineMatchingSimulator, OnlineSimulatorConfig
from unilink_matching.online_training import OnlinePpoTrainer, OnlineTrainerConfig
from unilink_matching.training_logging import TrainingRunLogger, unique_train_id, validate_train_id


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
    parser.add_argument(
        "--model",
        choices=["graph", "legacy"],
        default="graph",
        help="graph uses HGT + compatibility heads + Set Transformer; legacy keeps the old PPO-only policy",
    )
    parser.add_argument("--train-id", type=str)
    parser.add_argument("--run-root", type=Path, default=Path("training_runs"))
    parser.add_argument("--log-every", type=int, default=1)
    parser.add_argument("--checkpoint", type=Path)
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    if args.device == "cuda" and not torch.cuda.is_available():
        raise RuntimeError("CUDA was requested but is not available")
    if args.log_every < 1:
        raise ValueError("log-every must be positive")
    torch.manual_seed(args.seed)
    train_id = (
        validate_train_id(args.train_id)
        if args.train_id is not None
        else unique_train_id(args.run_root, args.seed)
    )
    simulator_config = OnlineSimulatorConfig(seed=args.seed, episode_steps=args.episode_steps)
    environment = OnlineMatchingSimulator(simulator_config)
    if args.model == "graph":
        policy = OnlineGraphMatchingPolicy(input_dim=simulator_config.embedding_dim)
    else:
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
    with TrainingRunLogger(
        args.run_root,
        train_id,
        total_updates=args.updates,
        log_every=args.log_every,
    ) as logger:
        checkpoint_path = args.checkpoint or logger.checkpoint_path
        if checkpoint_path.exists():
            raise FileExistsError(f"refusing to overwrite checkpoint: {checkpoint_path}")
        run_config = {
            "updates": args.updates,
            "rolloutSteps": args.rollout_steps,
            "epochs": args.epochs,
            "minibatchSize": args.minibatch_size,
            "learningRate": args.learning_rate,
            "episodeSteps": args.episode_steps,
            "device": args.device,
            "seed": args.seed,
            "model": args.model,
        }
        logger.start(run_config, checkpoint_path)
        started_at = time.perf_counter()

        def report(record):
            logger.update(record, time.perf_counter() - started_at)

        try:
            history = trainer.train(on_update=report)
            trainer.save_checkpoint(
                checkpoint_path,
                run_metadata={"trainId": train_id, "logPath": str(logger.log_path.resolve())},
            )
            logger.finish(history, time.perf_counter() - started_at, checkpoint_path)
        except Exception as error:
            logger.write(f"Failed | {type(error).__name__}: {error}")
            raise


if __name__ == "__main__":
    main()
