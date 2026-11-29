"""在随机用户在线环境中直接训练分层 PPO。"""

from __future__ import annotations

import argparse
import math
import time
from pathlib import Path

import torch

from unilink_matching.models import MaskedHierarchicalActorCritic
from unilink_matching.online_model import OnlineGraphMatchingPolicy
from unilink_matching.online_simulator import OnlineMatchingSimulator, OnlineSimulatorConfig
from unilink_matching.online_training import OnlinePpoTrainer, OnlineTrainerConfig
from unilink_matching.team_domain import TeamGraphMatchingPolicy, TeamSimulatorConfig
from unilink_matching.team_simulator import TeamMatchingSimulator
from unilink_matching.training_logging import TrainingRunLogger, unique_train_id, validate_train_id


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Train UniLink PPO in the online simulator")
    parser.add_argument("--seed", type=int, default=20261125)
    parser.add_argument("--updates", type=int, default=8)
    parser.add_argument("--rollout-steps", type=int, default=96)
    parser.add_argument("--rollout-envs", type=int, help="parallel observation batch; CUDA defaults to up to 8")
    parser.add_argument("--epochs", type=int, default=3)
    parser.add_argument("--minibatch-size", type=int, default=32)
    parser.add_argument("--learning-rate", type=float, default=3e-4)
    parser.add_argument("--entropy-initial", type=float, default=0.01)
    parser.add_argument("--entropy-final", type=float, default=0.001)
    parser.add_argument("--episode-steps", type=int)
    parser.add_argument("--domain", choices=["buddy", "team"], default="buddy")
    parser.add_argument(
        "--active-users", type=int,
        help="team only: start each episode with this many distinct users and cap concurrent users at this number",
    )
    parser.add_argument("--eval-seeds", type=int, default=4)
    parser.add_argument("--eval-seed-start", type=int, default=20300001)
    parser.add_argument("--decode-temperature", type=float, default=0.8)
    parser.add_argument("--decode-top-k", type=int, default=2)
    parser.add_argument("--device", choices=["cpu", "cuda"], default="cpu")
    parser.add_argument("--precision", choices=["auto", "fp32", "bf16"], default="auto")
    parser.add_argument("--cpu-threads", type=int, help="PyTorch CPU threads; CUDA defaults to one")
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
    parser.add_argument("--resume-from", type=Path)
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    if args.device == "cuda" and not torch.cuda.is_available():
        raise RuntimeError("CUDA was requested but is not available")
    if args.log_every < 1:
        raise ValueError("log-every must be positive")
    cpu_threads = args.cpu_threads if args.cpu_threads is not None else (1 if args.device == "cuda" else None)
    if cpu_threads is not None:
        if cpu_threads < 1:
            raise ValueError("cpu-threads must be positive")
        torch.set_num_threads(cpu_threads)
    rollout_envs = args.rollout_envs
    if rollout_envs is None:
        rollout_envs = math.gcd(8, args.rollout_steps) if args.device == "cuda" and args.model == "graph" else 1
    torch.manual_seed(args.seed)
    resume_checkpoint = None
    initial_update = 0
    if args.resume_from is not None:
        resume_checkpoint = torch.load(args.resume_from, map_location="cpu", weights_only=False)
        initial_update = len(resume_checkpoint.get("history", []))
        if initial_update >= args.updates:
            raise ValueError("resume checkpoint already reached the requested total updates")
    train_id = (
        validate_train_id(args.train_id)
        if args.train_id is not None
        else unique_train_id(args.run_root, args.seed)
    )
    if args.domain == "team" and args.model != "graph":
        raise ValueError("the team domain uses the HGT graph policy")
    if args.active_users is not None and args.domain != "team":
        raise ValueError("--active-users applies to the team domain")
    if args.resume_from is not None and args.domain == "team":
        previous = resume_checkpoint["simulatorConfig"]
        previous_opening = previous["initial_users_min"]
        previous_fixed = previous_opening == previous["initial_users_max"] == previous["maximum_active_users"]
        if args.active_users is None and previous_fixed:
            args.active_users = previous_opening
    config_type = TeamSimulatorConfig if args.domain == "team" else OnlineSimulatorConfig
    simulator_config = config_type(
        seed=args.seed,
        episode_steps=config_type.episode_steps if args.episode_steps is None else args.episode_steps,
    )
    if args.domain == "team":
        if args.active_users is not None:
            simulator_config = simulator_config.with_active_users(args.active_users)
        environment = TeamMatchingSimulator(simulator_config)
        policy = TeamGraphMatchingPolicy(input_dim=simulator_config.embedding_dim)
    elif args.model == "graph":
        environment = OnlineMatchingSimulator(simulator_config)
        policy = OnlineGraphMatchingPolicy(input_dim=simulator_config.embedding_dim)
    else:
        environment = OnlineMatchingSimulator(simulator_config)
        policy = MaskedHierarchicalActorCritic(
            context_dim=simulator_config.embedding_dim,
            candidate_dim=simulator_config.embedding_dim,
        )
    trainer = OnlinePpoTrainer(
        policy,
        environment,
        OnlineTrainerConfig(
            updates=args.updates - initial_update,
            initial_update=initial_update,
            total_schedule_updates=args.updates,
            rollout_steps=args.rollout_steps,
            epochs_per_update=args.epochs,
            minibatch_size=args.minibatch_size,
            learning_rate=args.learning_rate,
            entropy_coefficient=args.entropy_initial,
            entropy_coefficient_final=args.entropy_final,
            evaluation_seed_count=args.eval_seeds,
            evaluation_seed_start=args.eval_seed_start,
            decode_temperature=args.decode_temperature,
            decode_top_k=args.decode_top_k,
            device=args.device,
            rollout_envs=rollout_envs,
            precision=args.precision,
        ),
    )
    resume_metadata = (
        trainer.load_checkpoint(args.resume_from)["runMetadata"]
        if args.resume_from is not None
        else {}
    )
    with TrainingRunLogger(
        args.run_root,
        train_id,
        total_updates=args.updates,
        log_every=args.log_every,
    ) as logger:
        checkpoint_path = args.checkpoint or logger.checkpoint_path
        best_checkpoint_path = logger.run_dir / "best-checkpoint.pt"
        if checkpoint_path.exists():
            raise FileExistsError(f"refusing to overwrite checkpoint: {checkpoint_path}")
        run_config = {
            "updates": args.updates,
            "rolloutSteps": args.rollout_steps,
            "rolloutEnvs": rollout_envs,
            "precision": "bf16" if trainer.use_bf16 else "fp32",
            "epochs": args.epochs,
            "minibatchSize": args.minibatch_size,
            "learningRate": args.learning_rate,
            "entropyInitial": args.entropy_initial,
            "entropyFinal": args.entropy_final,
            "episodeSteps": simulator_config.episode_steps,
            "evaluationSeeds": args.eval_seeds,
            "evaluationSeedStart": args.eval_seed_start,
            "decodeTemperature": args.decode_temperature,
            "decodeTopK": args.decode_top_k,
            "device": args.device,
            "seed": args.seed,
            "model": args.model,
            "domain": args.domain,
            "activeUsers": args.active_users,
        }
        logger.start(run_config, checkpoint_path)
        started_at = time.perf_counter()
        best_score = float(resume_metadata.get("bestHeldoutReward", -float("inf")))
        best_update = int(resume_metadata.get("bestUpdate") or 0)
        if args.resume_from is not None:
            trainer.save_checkpoint(
                best_checkpoint_path,
                run_metadata={
                    **resume_metadata,
                    "trainId": train_id,
                    "resumedFrom": str(args.resume_from.resolve()),
                },
            )
            logger.resume(args.resume_from, initial_update, best_score)

        def report(record):
            nonlocal best_score, best_update
            logger.update(record, time.perf_counter() - started_at)
            evaluation = record.get("heldoutEvaluation")
            if evaluation is None:
                return
            score = float(evaluation["reward"])
            if score <= best_score:
                return
            best_score = score
            best_update = int(record["update"])
            trainer.save_checkpoint(
                best_checkpoint_path,
                run_metadata={
                    "trainId": train_id,
                    "bestUpdate": best_update,
                    "bestHeldoutReward": best_score,
                    "decodeMode": evaluation["decodeMode"],
                    "decodeTemperature": args.decode_temperature,
                    "decodeTopK": args.decode_top_k,
                },
            )
            logger.best(best_update, best_score, best_checkpoint_path)

        try:
            history = trainer.train(on_update=report)
            trainer.save_checkpoint(
                checkpoint_path,
                run_metadata={
                    "trainId": train_id,
                    "logPath": str(logger.log_path.resolve()),
                    "bestCheckpointPath": str(best_checkpoint_path.resolve())
                    if best_update > 0
                    else None,
                    "bestUpdate": best_update or None,
                    "bestHeldoutReward": best_score if best_update > 0 else None,
                },
            )
            logger.finish(history, time.perf_counter() - started_at, checkpoint_path)
        except Exception as error:
            logger.write(f"Failed | {type(error).__name__}: {error}")
            raise


if __name__ == "__main__":
    main()
