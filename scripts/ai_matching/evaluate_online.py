"""用独立随机种子正式评估 PPO、规则启发式与随机合法动作基线。"""

from __future__ import annotations

import argparse
import csv
import json
import math
import os
import random
import statistics
import time
from collections import Counter
from concurrent.futures import ProcessPoolExecutor
from dataclasses import replace
from datetime import datetime, timezone, timedelta
from itertools import combinations
from pathlib import Path
from typing import Any

import torch

from unilink_matching.models import MaskedHierarchicalActorCritic
from unilink_matching.online_model import OnlineGraphMatchingPolicy
from unilink_matching.online_simulator import (
    ConcreteActionDistribution,
    OnlineMatchingSimulator,
    OnlineSimulatorConfig,
    PolicyObservation,
    SimAction,
    policy_forward,
)
from unilink_matching.team_domain import TeamGraphMatchingPolicy, TeamSimulatorConfig
from unilink_matching.team_heuristic import select_recruitment_action
from unilink_matching.team_simulator import TeamMatchingSimulator


SHANGHAI = timezone(timedelta(hours=8))


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Evaluate UniLink matching policies")
    parser.add_argument(
        "--checkpoint",
        type=Path,
        default=Path("training_runs/baseline-001/checkpoint.pt"),
    )
    parser.add_argument("--seeds", type=int, default=100)
    parser.add_argument("--seed-start", type=int, default=20270001)
    parser.add_argument("--device", choices=["cpu", "cuda"], default="cpu")
    parser.add_argument("--eval-id", type=str)
    parser.add_argument("--output-root", type=Path, default=Path("training_runs/evaluations"))
    parser.add_argument("--progress-every", type=int, default=10)
    parser.add_argument("--workers", type=int, default=min(4, os.cpu_count() or 1))
    parser.add_argument("--skip-random", action="store_true")
    parser.add_argument("--decode-temperature", type=float, default=0.8)
    parser.add_argument("--decode-top-k", type=int, default=2)
    parser.add_argument("--effective-show-budget", type=int)
    return parser.parse_args()


def percentile(values: list[float], probability: float) -> float:
    ordered = sorted(values)
    position = (len(ordered) - 1) * probability
    lower = math.floor(position)
    upper = math.ceil(position)
    if lower == upper:
        return ordered[lower]
    weight = position - lower
    return ordered[lower] * (1.0 - weight) + ordered[upper] * weight


def summarize(values: list[float]) -> dict[str, float]:
    mean = statistics.fmean(values)
    deviation = statistics.stdev(values) if len(values) > 1 else 0.0
    return {
        "mean": mean,
        "sd": deviation,
        "ci95HalfWidth": 1.96 * deviation / math.sqrt(len(values)),
        "p10": percentile(values, 0.10),
        "median": percentile(values, 0.50),
        "p90": percentile(values, 0.90),
        "min": min(values),
        "max": max(values),
    }


class RuleHeuristicPolicy:
    """只读取产品可见字段的强规则基线，不读取接受率、耐心等隐藏变量。"""

    @staticmethod
    def _group_pair_score(environment: OnlineMatchingSimulator, group_id: str) -> float:
        entities = [environment.entities[item] for item in environment.core.groups[group_id].entity_ids]
        pairs = list(combinations(entities, 2))
        if not pairs:
            return 0.0
        return statistics.fmean(environment._entity_compatibility(left, right) for left, right in pairs)

    @staticmethod
    def _entity_to_group_score(
        environment: OnlineMatchingSimulator, entity_id: str, group_id: str
    ) -> float:
        entity = environment.entities[entity_id]
        others = [
            environment.entities[item]
            for item in environment.core.groups[group_id].entity_ids
            if item != entity_id and environment.entities[item].owner_user_id != entity.owner_user_id
        ]
        if not others:
            return 0.35
        return statistics.fmean(environment._entity_compatibility(entity, other) for other in others)

    def select(
        self, environment: OnlineMatchingSimulator, observation: PolicyObservation
    ) -> SimAction:
        if isinstance(environment, TeamMatchingSimulator) and environment.config.dense_training:
            return select_recruitment_action(environment, observation)
        best_action: SimAction | None = None
        best_utility = -math.inf
        for action in observation.actions:
            utility = -1.0
            if action.action_type == 0:
                assert action.wait_duration_index is not None
                wait_minutes = environment.wait_minutes[action.wait_duration_index]
                utility = 0.15 - 0.2 * wait_minutes / environment.wait_minutes[-1]
            elif action.action_type == 1:
                assert action.entity_id is not None
                entity = environment.entities[action.entity_id]
                owner = environment.users[entity.owner_user_id]
                waiting = min(1.0, (environment.current_step - owner.arrival_step) / 72.0)
                deadline = min(1.0, max(0.0, (entity.deadline_step - environment.current_step) / 144.0))
                utility = 1.0 + 0.35 * waiting + 0.15 * (1.0 - deadline)
            elif action.action_type == 2:
                assert action.group_id is not None and action.entity_id is not None
                score = self._entity_to_group_score(environment, action.entity_id, action.group_id)
                if action.operation_index == 0 and score >= 0.52:
                    group_size = len(environment.core.group_user_ids(action.group_id))
                    utility = 3.0 + 1.4 * score + 0.08 * min(group_size, 5)
                elif action.operation_index == 1 and score < 0.30:
                    utility = 1.8 + (0.30 - score)
            elif action.action_type == 3:
                assert action.group_id is not None and action.user_id is not None
                own_entities = [
                    environment.entities[item]
                    for item in environment.users[action.user_id].entity_ids
                    if item in environment.entities and environment.entities[item].active
                ]
                other_entities = [
                    environment.entities[item]
                    for item in environment.core.groups[action.group_id].entity_ids
                    if environment.entities[item].owner_user_id != action.user_id
                ]
                if own_entities and other_entities:
                    score = max(
                        environment._entity_compatibility(own, other)
                        for own in own_entities
                        for other in other_entities
                    )
                else:
                    score = self._group_pair_score(environment, action.group_id)
                if score >= 0.50:
                    group_size = len(environment.core.group_user_ids(action.group_id))
                    utility = 4.0 + 1.8 * score + 0.1 * min(group_size, 5)
            if utility > best_utility:
                best_action = action
                best_utility = utility
        if best_action is None:
            raise RuntimeError("heuristic received no legal action")
        return best_action

def load_policy(checkpoint: dict[str, Any], device: torch.device) -> torch.nn.Module:
    simulator_config = checkpoint["simulatorConfig"]
    model_type = checkpoint.get("modelType", "legacy_masked_actor_critic")
    if model_type == TeamGraphMatchingPolicy.MODEL_TYPE:
        policy = TeamGraphMatchingPolicy(input_dim=simulator_config["embedding_dim"])
    elif model_type == OnlineGraphMatchingPolicy.MODEL_TYPE:
        policy: torch.nn.Module = OnlineGraphMatchingPolicy(
            input_dim=simulator_config["embedding_dim"]
        )
    elif model_type == "legacy_masked_actor_critic":
        policy = MaskedHierarchicalActorCritic(
            context_dim=simulator_config["embedding_dim"],
            candidate_dim=simulator_config["embedding_dim"],
        )
    else:
        raise ValueError(f"unsupported checkpoint model type: {model_type}")
    policy.load_state_dict(checkpoint["policyStateDict"])
    policy.to(device).eval()
    return policy


def run_episode(
    seed: int,
    simulator_config: dict[str, Any],
    policy_name: str,
    trained_policy: torch.nn.Module,
    device: torch.device,
    decode_temperature: float,
    decode_top_k: int,
    effective_show_budget: int | None = None,
) -> dict[str, Any]:
    needs_graph = policy_name == "trained" and isinstance(trained_policy, OnlineGraphMatchingPolicy)
    team = isinstance(trained_policy, TeamGraphMatchingPolicy)
    config_type = TeamSimulatorConfig if team else OnlineSimulatorConfig
    config = config_type(
        **{
            **simulator_config,
            "seed": seed,
            "build_graph_observations": needs_graph,
        }
    )
    environment = TeamMatchingSimulator(config) if team else OnlineMatchingSimulator(config)
    if isinstance(environment, TeamMatchingSimulator):
        environment.effective_show_budget = effective_show_budget
    observation = environment.reset(seed=seed)
    heuristic = RuleHeuristicPolicy()
    action_rng = random.Random(seed + 880301)
    policy_generator = torch.Generator(device=device.type)
    policy_generator.manual_seed(seed + 99173)
    total_reward = 0.0
    decisions = 0
    budget_drain_actions = 0
    inference_seconds = 0.0
    action_counts: Counter[str] = Counter()
    max_active_users = environment.active_user_count
    initial_active_users = max_active_users
    max_active_entities = len(environment.entities)
    max_active_groups = 0
    max_viable_groups = 0
    viable_group_total = 0.0
    diversity_total = 0.0
    coverage_total = 0.0
    candidate_group_reward_total = 0.0
    info: dict[str, Any] = {"metrics": {}}
    done = False
    while not done:
        started = time.perf_counter()
        settling_budget = (
            isinstance(environment, TeamMatchingSimulator) and environment.effective_show_limit_reached()
        )
        if settling_budget:
            # Pending applications and invitations depend on the displayed positions, not later group edits.
            if environment.config.build_graph_observations:
                environment.config = replace(environment.config, build_graph_observations=False)
            action = next(
                action for action in reversed(observation.actions) if action.action_type == 0
            )
            budget_drain_actions += 1
        elif policy_name == "trained":
            with torch.inference_mode():
                device_observation = observation.to(device)
                output = policy_forward(trained_policy, device_observation)
                _, action, _, _ = ConcreteActionDistribution(
                    output, device_observation
                ).sample(
                    temperature=decode_temperature,
                    top_k=decode_top_k,
                    generator=policy_generator,
                )
        elif policy_name == "heuristic":
            action = heuristic.select(environment, observation)
        elif policy_name == "random":
            actions_by_type: dict[int, list[SimAction]] = {}
            for candidate in observation.actions:
                actions_by_type.setdefault(candidate.action_type, []).append(candidate)
            selected_type = action_rng.choice(sorted(actions_by_type))
            action = action_rng.choice(actions_by_type[selected_type])
        else:
            raise ValueError(f"unknown policy: {policy_name}")
        if not settling_budget:
            inference_seconds += time.perf_counter() - started
        observation, reward, done, info = environment.step(action)
        total_reward += reward
        decisions += 1
        action_counts[action.name] += 1
        max_active_users = max(max_active_users, environment.active_user_count)
        max_active_entities = max(
            max_active_entities,
            sum(environment._is_entity_selectable(item) for item in environment.entities),
        )
        max_active_groups = max(max_active_groups, int(info["activeCandidateGroups"]))
        potential = info["candidateGroupPotential"]
        viable_group_count = int(potential["viableGroupCount"])
        max_viable_groups = max(max_viable_groups, viable_group_count)
        viable_group_total += viable_group_count
        diversity_total += float(potential["diversityScore"])
        coverage_total += float(potential["coverageScore"])
        candidate_group_reward_total += float(info["candidateGroupReward"])

    metrics = info["metrics"]
    arrivals = int(metrics.get("arrivals", 0))
    selections = int(metrics.get("formalSelections", 0))
    shows = int(metrics.get("showActions", 0))
    departures = int(metrics.get("departures", 0))
    post_selection_exits = int(metrics.get("postSelectionExits", 0))
    effective_shows = int(metrics.get("effectiveShows", 0))
    filled_positions = int(metrics.get("filledPositions", 0))
    return {
        "policy": policy_name,
        "seed": seed,
        "reward": total_reward,
        "rewardPerArrival": total_reward / max(1, arrivals),
        "arrivals": arrivals,
        "intents": sum(item.entity_type == "INTENT" for item in environment.entities.values()),
        "posts": sum(item.entity_type == "POST" for item in environment.entities.values()),
        "formalSelections": selections,
        "formalGroups": int(metrics.get("formalGroups", 0)),
        "postMerges": int(metrics.get("postMerges", 0)),
        **({
            "applications": int(metrics.get("applications", 0)),
            "invitations": int(metrics.get("invitations", 0)),
            "acceptedInvitations": int(metrics.get("acceptedInvitations", 0)),
            "expiredInvitations": int(metrics.get("expiredInvitations", 0)),
            "filledPositions": filled_positions,
            "effectiveShows": effective_shows,
            "budgetDrainActions": budget_drain_actions,
            "nonApplicantShows": int(metrics.get("nonApplicantShows", 0)),
            "effectiveShowBudgetReached": effective_show_budget is not None
                and effective_shows >= effective_show_budget,
            "duplicateExposures": int(metrics.get("duplicateExposures", 0)),
            "invitationAcceptanceRate": int(metrics.get("acceptedInvitations", 0)) /
                max(1, int(metrics.get("invitations", 0))),
        } if team else {}),
        **({
            "meanConcurrentUsers": environment.population_sum / max(1, environment.population_ticks),
            "shareAtLeast112": environment.dense_ticks / max(1, environment.population_ticks),
        } if isinstance(environment, TeamMatchingSimulator) and environment.config.dense_training else {}),
        "selectionRate": selections / max(1, arrivals),
        "showAcceptanceRate": selections / max(1, shows),
        "groupRate": int(metrics.get("formalGroups", 0)) / max(1, arrivals),
        "unmatchedDepartureRate": (departures - post_selection_exits) / max(1, arrivals),
        "invalidatedResponses": int(metrics.get("invalidatedResponses", 0)),
        "decisions": decisions,
        "simulatedMinutes": environment.current_step * config.base_step_minutes,
        "initialActiveUsers": initial_active_users,
        "maxActiveUsers": max_active_users,
        "maxActiveEntities": max_active_entities,
        "maxActiveGroups": max_active_groups,
        "maxViableGroups": max_viable_groups,
        "meanViableGroups": viable_group_total / max(1, decisions),
        "meanCandidateGroupDiversity": diversity_total / max(1, decisions),
        "meanCandidateGroupCoverage": coverage_total / max(1, decisions),
        "candidateGroupReward": candidate_group_reward_total,
        "inferenceMillisecondsPerDecision": inference_seconds * 1000.0 / max(1, decisions - budget_drain_actions),
        **{f"actions.{name}": action_counts.get(name, 0) for name in MaskedHierarchicalActorCritic.ACTION_TYPES},
    }


_WORKER_CHECKPOINT: dict[str, Any] | None = None
_WORKER_POLICY: torch.nn.Module | None = None


def initialize_worker(checkpoint_path: str) -> None:
    global _WORKER_CHECKPOINT, _WORKER_POLICY
    torch.set_num_threads(1)
    _WORKER_CHECKPOINT = torch.load(checkpoint_path, map_location="cpu", weights_only=False)
    _WORKER_POLICY = load_policy(_WORKER_CHECKPOINT, torch.device("cpu"))


def evaluate_seed_in_worker(
    task: tuple[int, tuple[str, ...], float, int, int | None]
) -> list[dict[str, Any]]:
    seed, policy_names, decode_temperature, decode_top_k, effective_show_budget = task
    if _WORKER_CHECKPOINT is None or _WORKER_POLICY is None:
        raise RuntimeError("evaluation worker was not initialized")
    return [
        run_episode(
            seed,
            _WORKER_CHECKPOINT["simulatorConfig"],
            policy_name,
            _WORKER_POLICY,
            torch.device("cpu"),
            decode_temperature,
            decode_top_k,
            effective_show_budget,
        )
        for policy_name in policy_names
    ]


SCALAR_FIELDS = (
    "reward",
    "rewardPerArrival",
    "arrivals",
    "intents",
    "posts",
    "formalSelections",
    "formalGroups",
    "postMerges",
    "selectionRate",
    "showAcceptanceRate",
    "groupRate",
    "unmatchedDepartureRate",
    "invalidatedResponses",
    "decisions",
    "simulatedMinutes",
    "initialActiveUsers",
    "maxActiveUsers",
    "maxActiveEntities",
    "maxActiveGroups",
    "maxViableGroups",
    "meanViableGroups",
    "meanCandidateGroupDiversity",
    "meanCandidateGroupCoverage",
    "candidateGroupReward",
    "inferenceMillisecondsPerDecision",
)


def aggregate(records: list[dict[str, Any]]) -> dict[str, Any]:
    team_fields = (
        "applications", "invitations", "acceptedInvitations", "expiredInvitations", "filledPositions",
        "duplicateExposures", "invitationAcceptanceRate", "effectiveShows", "nonApplicantShows",
        "effectiveShowBudgetReached", "budgetDrainActions",
    ) if "applications" in records[0] else ()
    dense_fields = ("meanConcurrentUsers", "shareAtLeast112") if "meanConcurrentUsers" in records[0] else ()
    effective_shows = sum(int(record.get("effectiveShows", 0)) for record in records)
    filled_positions = sum(int(record.get("filledPositions", 0)) for record in records)
    return {
        "episodes": len(records),
        "metrics": {
            field: summarize([float(record[field]) for record in records])
            for field in (*SCALAR_FIELDS, *team_fields, *dense_fields)
        },
        **({"fillsPer100EffectiveShows": 100 * filled_positions / effective_shows}
           if effective_shows else {}),
        "actionTotals": {
            name: sum(int(record[f"actions.{name}"]) for record in records)
            for name in MaskedHierarchicalActorCritic.ACTION_TYPES
        },
    }


def paired_delta(
    left: list[dict[str, Any]], right: list[dict[str, Any]], field: str
) -> dict[str, Any]:
    deltas = [float(a[field]) - float(b[field]) for a, b in zip(left, right)]
    return {
        **summarize(deltas),
        "leftWins": sum(value > 0 for value in deltas),
        "ties": sum(value == 0 for value in deltas),
        "rightWins": sum(value < 0 for value in deltas),
    }


def main() -> None:
    args = parse_args()
    if args.seeds < 2:
        raise ValueError("seeds must be at least 2")
    if args.progress_every < 1:
        raise ValueError("progress-every must be positive")
    if args.workers < 1:
        raise ValueError("workers must be positive")
    if args.decode_temperature <= 0 or args.decode_top_k < 1:
        raise ValueError("invalid constrained decoding configuration")
    if args.device == "cuda" and not torch.cuda.is_available():
        raise RuntimeError("CUDA was requested but is not available")
    torch.set_num_threads(1)
    device = torch.device(args.device)
    checkpoint = torch.load(args.checkpoint, map_location=device, weights_only=False)
    trained_policy = load_policy(checkpoint, device)
    if args.effective_show_budget is not None:
        if args.effective_show_budget < 1:
            raise ValueError("effective-show-budget must be positive")
        if not isinstance(trained_policy, TeamGraphMatchingPolicy) or not checkpoint["simulatorConfig"].get("dense_training"):
            raise ValueError("effective-show-budget requires a dense team checkpoint")
    seeds = list(range(args.seed_start, args.seed_start + args.seeds))
    policy_names = ["trained", "heuristic"] + ([] if args.skip_random else ["random"])
    records_by_policy: dict[str, list[dict[str, Any]]] = {name: [] for name in policy_names}
    started = time.perf_counter()
    print(
        f"Evaluation | checkpoint={args.checkpoint.resolve()} | seeds={args.seeds} | "
        f"policies={','.join(policy_names)} | "
        f"decode=T{args.decode_temperature:.2f}/top-{args.decode_top_k} | budget={args.effective_show_budget}"
    )
    if args.workers > 1 and args.device == "cpu":
        tasks = [
            (seed, tuple(policy_names), args.decode_temperature, args.decode_top_k, args.effective_show_budget)
            for seed in seeds
        ]
        with ProcessPoolExecutor(
            max_workers=args.workers,
            initializer=initialize_worker,
            initargs=(str(args.checkpoint.resolve()),),
        ) as executor:
            results = executor.map(evaluate_seed_in_worker, tasks, chunksize=1)
            for index, seed_records in enumerate(results, start=1):
                for record in seed_records:
                    records_by_policy[str(record["policy"])].append(record)
                if index == 1 or index % args.progress_every == 0 or index == len(seeds):
                    elapsed = time.perf_counter() - started
                    print(f"Progress | {index:>3}/{len(seeds)} seeds | elapsed={elapsed:>7.1f}s")
    else:
        for index, seed in enumerate(seeds, start=1):
            for policy_name in policy_names:
                records_by_policy[policy_name].append(
                    run_episode(
                        seed,
                        checkpoint["simulatorConfig"],
                        policy_name,
                        trained_policy,
                        device,
                        args.decode_temperature,
                        args.decode_top_k,
                        args.effective_show_budget,
                    )
                )
            if index == 1 or index % args.progress_every == 0 or index == len(seeds):
                elapsed = time.perf_counter() - started
                print(f"Progress | {index:>3}/{len(seeds)} seeds | elapsed={elapsed:>7.1f}s")

    eval_id = args.eval_id or datetime.now(SHANGHAI).strftime("eval-%Y%m%d-%H%M%S")
    output_dir = args.output_root / eval_id
    output_dir.mkdir(parents=True, exist_ok=False)
    all_records = [record for name in policy_names for record in records_by_policy[name]]
    comparison_fields = ("reward", "selectionRate", "formalGroups", "unmatchedDepartureRate")
    if isinstance(trained_policy, TeamGraphMatchingPolicy):
        comparison_fields += ("filledPositions", "invitationAcceptanceRate", "effectiveShows")
    report = {
        "evaluationId": eval_id,
        "generatedAt": datetime.now(SHANGHAI).isoformat(),
        "checkpoint": str(args.checkpoint.resolve()),
        "modelType": checkpoint.get("modelType", "legacy_masked_actor_critic"),
        "parameterCount": sum(parameter.numel() for parameter in trained_policy.parameters()),
        "seedStart": args.seed_start,
        "independentSeeds": args.seeds,
        "effectiveShowBudget": args.effective_show_budget,
        "afterEffectiveShowBudget": "settle_until_episode_end" if args.effective_show_budget is not None else None,
        "episodeMinutes": checkpoint["simulatorConfig"]["episode_steps"]
        * checkpoint["simulatorConfig"]["base_step_minutes"],
        "trainedDecode": {
            "mode": "seeded_temperature_top_k",
            "temperature": args.decode_temperature,
            "topK": args.decode_top_k,
        },
        "heuristicUsesHiddenBehavior": False,
        "policies": {name: aggregate(records_by_policy[name]) for name in policy_names},
        "trainedMinusHeuristic": {
            field: paired_delta(records_by_policy["trained"], records_by_policy["heuristic"], field)
            for field in comparison_fields
        },
        "elapsedSeconds": time.perf_counter() - started,
    }
    if args.effective_show_budget is not None:
        common = [
            index for index in range(len(seeds))
            if all(records_by_policy[name][index]["effectiveShowBudgetReached"] for name in policy_names)
        ]
        report["sameBudgetReached"] = {
            "seeds": len(common),
            "policies": {
                name: aggregate([records_by_policy[name][index] for index in common])
                for name in policy_names
            } if common else {},
        }
        comparable = [index for index in range(len(seeds)) if all(
            records_by_policy[name][index]["effectiveShowBudgetReached"] for name in ("trained", "heuristic")
        )]
        report["sameBudgetTrainedVsHeuristic"] = {
            "seeds": len(comparable),
            "trainedMinusHeuristicFilledPositions": paired_delta(
                [records_by_policy["trained"][index] for index in comparable],
                [records_by_policy["heuristic"][index] for index in comparable],
                "filledPositions",
            ) if comparable else None,
        }
    report_path = output_dir / "report.json"
    episode_path = output_dir / "episodes.csv"
    report_path.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    with episode_path.open("w", newline="", encoding="utf-8-sig") as stream:
        writer = csv.DictWriter(stream, fieldnames=list(all_records[0]))
        writer.writeheader()
        writer.writerows(all_records)
    print(f"Report | {report_path.resolve()}")
    print(f"Episodes | {episode_path.resolve()}")
    for name in policy_names:
        reward = report["policies"][name]["metrics"]["reward"]
        selection = report["policies"][name]["metrics"]["selectionRate"]
        print(
            f"{name:>9} | reward={reward['mean']:.3f} +/- {reward['ci95HalfWidth']:.3f} | "
            f"selection={selection['mean'] * 100:.2f}% +/- {selection['ci95HalfWidth'] * 100:.2f}pp"
        )


if __name__ == "__main__":
    main()
