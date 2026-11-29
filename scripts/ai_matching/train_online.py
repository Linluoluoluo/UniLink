"""在随机用户在线环境中直接训练分层 PPO。"""

from __future__ import annotations

import argparse
import math
import shutil
import time
from pathlib import Path

import torch

from unilink_matching.models import MaskedHierarchicalActorCritic
from unilink_matching.online_model import OnlineGraphMatchingPolicy
from unilink_matching.online_simulator import OnlineMatchingSimulator, OnlineSimulatorConfig
from unilink_matching.online_training import OnlinePpoTrainer, OnlineTrainerConfig
from unilink_matching.team_domain import TeamGraphMatchingPolicy, TeamSimulatorConfig
from unilink_matching.team_heuristic import select_recruitment_action
from unilink_matching.team_simulator import TeamMatchingSimulator
from unilink_matching.training_logging import TrainingRunLogger, unique_train_id, validate_train_id


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Train UniLink PPO in the online simulator")
    parser.add_argument("--seed", type=int, default=20261125)
    parser.add_argument("--updates", type=int, default=8)
    parser.add_argument("--end-update", type=int, help="pause here while keeping --updates as the schedule horizon")
    parser.add_argument("--rollout-steps", type=int, default=96)
    parser.add_argument("--rollout-envs", type=int, help="parallel observation batch; CUDA defaults to up to 8")
    parser.add_argument("--epochs", type=int, default=3)
    parser.add_argument("--minibatch-size", type=int, default=32)
    parser.add_argument("--learning-rate", type=float, default=3e-4)
    parser.add_argument("--target-kl", type=float)
    parser.add_argument("--entropy-initial", type=float, default=0.01)
    parser.add_argument("--entropy-final", type=float, default=0.001)
    parser.add_argument("--episode-steps", type=int)
    parser.add_argument("--domain", choices=["buddy", "team"], default="buddy")
    parser.add_argument("--dense-training", action="store_true",
                        help="team only: use the 128-user load, wider window and outcome-driven rewards")
    parser.add_argument("--fast-feedback", action="store_true",
                        help="dense training pilot only: faster application and invitation responses in rollouts")
    parser.add_argument("--demonstration-steps", type=int, default=0)
    parser.add_argument("--demonstration-epochs", type=int, default=12)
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
    parser.add_argument("--checkpoint-every", type=int, default=0)
    parser.add_argument("--resume-from", type=Path)
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    if args.device == "cuda" and not torch.cuda.is_available():
        raise RuntimeError("CUDA was requested but is not available")
    if args.log_every < 1:
        raise ValueError("log-every must be positive")
    if args.checkpoint_every < 0:
        raise ValueError("checkpoint-every cannot be negative")
    if args.dense_training and (args.domain != "team" or args.active_users not in (None, 128)):
        raise ValueError("--dense-training requires the team domain and a 128-user population")
    if args.fast_feedback and not args.dense_training:
        raise ValueError("--fast-feedback requires --dense-training")
    if args.demonstration_steps < 0 or args.demonstration_epochs < 1 or (
        args.demonstration_steps and not args.dense_training
    ):
        raise ValueError("demonstration warm start requires dense team training and positive steps and epochs")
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
    end_update = args.updates if args.end_update is None else args.end_update
    if not initial_update < end_update <= args.updates:
        raise ValueError("--end-update must be after the starting update and at most --updates")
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
        if args.dense_training:
            simulator_config = simulator_config.with_dense_training()
        environment = TeamMatchingSimulator(simulator_config)
        environment.fast_feedback = args.fast_feedback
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
            updates=end_update - initial_update,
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
            target_kl=args.target_kl,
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
            "activeUsers": 128 if args.dense_training else args.active_users,
        }
        logger.start(run_config, checkpoint_path)
        if args.dense_training:
            logger.write(f"Dense | window=64/48 | fast-feedback={args.fast_feedback} | end-update={end_update}")
        if args.target_kl is not None or args.checkpoint_every:
            logger.write(f"Recovery | target-kl={args.target_kl} | checkpoint-every={args.checkpoint_every}")
        started_at = time.perf_counter()
        saved_score = resume_metadata.get("bestHeldoutReward")
        best_score = float(saved_score) if saved_score is not None else -float("inf")
        best_key = tuple(resume_metadata.get("bestSelectionKey") or ())
        best_update = int(resume_metadata.get("bestUpdate") or 0)
        if not best_key and not args.dense_training and saved_score is not None:
            best_key = (best_score,)
        if args.resume_from is not None:
            previous_best = Path(resume_metadata.get("bestCheckpointPath") or args.resume_from)
            if not previous_best.is_file():
                previous_best = args.resume_from.with_name("best-checkpoint.pt")
            if previous_best.is_file() and best_key:
                shutil.copyfile(previous_best, best_checkpoint_path)
            else:
                best_update, best_key, best_score = 0, (), -float("inf")
            logger.resume(args.resume_from, initial_update, best_score)

        def consider_checkpoint(update, evaluation, source="ppo"):
            nonlocal best_score, best_update, best_key
            if evaluation is None:
                return
            score = float(evaluation["reward"])
            key = (score,)
            if args.dense_training:
                key = (float(evaluation["filledPositions"]), -float(evaluation["duplicateExposures"]), score)
            if best_key and key <= best_key:
                return
            best_key = key
            best_score = score
            best_update = update
            trainer.save_checkpoint(
                best_checkpoint_path,
                run_metadata={
                    "trainId": train_id,
                    "bestUpdate": best_update,
                    "bestHeldoutReward": best_score,
                    "bestSelectionKey": best_key,
                    "selectionSource": source,
                    "decodeMode": evaluation["decodeMode"],
                    "decodeTemperature": args.decode_temperature,
                    "decodeTopK": args.decode_top_k,
                },
            )
            logger.best(best_update, best_score, best_checkpoint_path)
            if args.dense_training:
                logger.write(f"Heldout | fills={evaluation['filledPositions']:.2f} | "
                             f"effective-shows={evaluation['effectiveShows']:.1f} | "
                             f"duplicates={evaluation['duplicateExposures']:.1f}")

        def checkpoint_metadata():
            return {
                "trainId": train_id,
                "logPath": str(logger.log_path.resolve()),
                "bestCheckpointPath": str(best_checkpoint_path.resolve()) if best_key else None,
                "bestUpdate": best_update if best_key else None,
                "bestHeldoutReward": best_score if best_key else None,
                "bestSelectionKey": best_key,
            }

        def report(record):
            logger.update(record, time.perf_counter() - started_at)
            update = int(record["update"])
            consider_checkpoint(update, record.get("heldoutEvaluation"))
            if args.checkpoint_every and update % args.checkpoint_every == 0:
                trainer.save_checkpoint(logger.run_dir / "latest-checkpoint.pt", checkpoint_metadata())

        try:
            if args.demonstration_steps:
                logger.write(f"Warm start | examples={args.demonstration_steps} | epochs={args.demonstration_epochs}")
                losses = trainer.warm_start_from_demonstrations(
                    select_recruitment_action, args.demonstration_steps, args.demonstration_epochs
                )
                logger.write(f"Warm start | loss={losses[0]:.4f}->{losses[-1]:.4f}")
                consider_checkpoint(initial_update, trainer._heldout_evaluation(), source="demonstration")
            history = trainer.train(on_update=report)
            trainer.save_checkpoint(checkpoint_path, checkpoint_metadata())
            logger.finish(history, time.perf_counter() - started_at, checkpoint_path)
        except Exception as error:
            logger.write(f"Failed | {type(error).__name__}: {error}")
            raise


if __name__ == "__main__":
    main()
