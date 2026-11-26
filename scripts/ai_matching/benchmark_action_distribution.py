"""测量满载候选窗口下分层具体动作分布的 CPU 延迟。"""

from __future__ import annotations

import argparse
import json
import statistics
import time

import torch

from unilink_matching.models import MaskedHierarchicalActorCritic
from unilink_matching.online_simulator import (
    ConcreteActionDistribution,
    PolicyObservation,
    SimAction,
    policy_forward,
)


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Benchmark factorized concrete action sampling")
    parser.add_argument("--warmup", type=int, default=10)
    parser.add_argument("--runs", type=int, default=50)
    return parser.parse_args()


def percentile(values: list[float], probability: float) -> float:
    ordered = sorted(values)
    return ordered[round((len(ordered) - 1) * probability)]


def main() -> None:
    args = parse_args()
    if min(args.warmup, args.runs) < 1:
        raise ValueError("warmup and runs must be positive")
    torch.manual_seed(20261126)
    torch.set_num_threads(1)
    groups, entities, users, dimension = 10, 32, 24, 128
    actions = [SimAction(action_type=0, wait_duration_index=index) for index in range(3)]
    actions.extend(
        SimAction(action_type=1, entity_index=index, entity_id=f"e{index}")
        for index in range(entities)
    )
    for group_index in range(groups):
        for operation_index in range(2):
            actions.extend(
                SimAction(
                    action_type=2,
                    group_index=group_index,
                    operation_index=operation_index,
                    entity_index=entity_index,
                    group_id=f"g{group_index}",
                    entity_id=f"e{entity_index}",
                )
                for entity_index in range(entities)
            )
        actions.extend(
            SimAction(
                action_type=3,
                group_index=group_index,
                user_index=user_index,
                group_id=f"g{group_index}",
                user_id=f"u{user_index}",
            )
            for user_index in range(users)
        )
    observation = PolicyObservation(
        context=torch.randn(1, dimension),
        group_candidates=torch.randn(1, groups, dimension),
        entity_candidates=torch.randn(1, entities, dimension),
        user_candidates=torch.randn(1, users, dimension),
        action_mask=torch.ones(1, 4, dtype=torch.bool),
        wait_mask=torch.ones(1, 3, dtype=torch.bool),
        operation_mask=torch.ones(1, 2, dtype=torch.bool),
        group_mask=torch.ones(1, groups, dtype=torch.bool),
        entity_mask=torch.ones(1, entities, dtype=torch.bool),
        user_mask=torch.ones(1, users, dtype=torch.bool),
        group_ids=tuple(f"g{index}" for index in range(groups)),
        entity_ids=tuple(f"e{index}" for index in range(entities)),
        user_ids=tuple(f"u{index}" for index in range(users)),
        actions=tuple(actions),
        graph_input=None,
    )
    policy = MaskedHierarchicalActorCritic(context_dim=dimension, candidate_dim=dimension).eval()
    with torch.inference_mode():
        output = policy_forward(policy, observation)
        for _ in range(args.warmup):
            ConcreteActionDistribution(output, observation).sample(deterministic=True)
        durations: list[float] = []
        for _ in range(args.runs):
            started = time.perf_counter()
            ConcreteActionDistribution(output, observation).sample(deterministic=True)
            durations.append((time.perf_counter() - started) * 1000.0)
    print(
        json.dumps(
            {
                "concreteActions": len(actions),
                "groups": groups,
                "entities": entities,
                "users": users,
                "runs": args.runs,
                "milliseconds": {
                    "mean": statistics.fmean(durations),
                    "p50": percentile(durations, 0.50),
                    "p95": percentile(durations, 0.95),
                    "min": min(durations),
                    "max": max(durations),
                },
            },
            indent=2,
        )
    )


if __name__ == "__main__":
    main()
