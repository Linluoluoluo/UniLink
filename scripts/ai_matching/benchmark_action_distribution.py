"""32/64/128 个活跃需求窗口下的分层动作压力测试。"""

from __future__ import annotations

import argparse
import json
import statistics
import time
from dataclasses import replace
from pathlib import Path
from typing import Callable

import torch

from unilink_matching.models import MaskedHierarchicalActorCritic
from unilink_matching.graph import HeterogeneousGraph
from unilink_matching.online_model import (
    ONLINE_NODE_TYPES,
    ONLINE_RELATIONS,
    OnlineGraphInput,
    OnlineGraphMatchingPolicy,
)
from unilink_matching.team_domain import TeamGraphMatchingPolicy, TeamSimulatorConfig
from unilink_matching.team_simulator import TeamMatchingSimulator
from unilink_matching.online_simulator import (
    ConcreteActionDistribution,
    PolicyObservation,
    SimAction,
    policy_forward,
)


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Stress factorized actions by active-demand tier")
    parser.add_argument("--tiers", default="32,64,128")
    parser.add_argument("--domain", choices=["buddy", "team"], default="buddy")
    parser.add_argument("--groups", type=int, default=10)
    parser.add_argument("--users", type=int, default=24)
    parser.add_argument("--warmup", type=int, default=10)
    parser.add_argument("--runs", type=int, default=50)
    parser.add_argument("--p95-budget-ms", type=float, default=100.0)
    parser.add_argument("--output", type=Path)
    return parser.parse_args()


def percentile(values: list[float], probability: float) -> float:
    ordered = sorted(values)
    return ordered[round((len(ordered) - 1) * probability)]


def latency_summary(values: list[float]) -> dict[str, float]:
    return {
        "mean": statistics.fmean(values),
        "p50": percentile(values, 0.50),
        "p95": percentile(values, 0.95),
        "min": min(values),
        "max": max(values),
    }


def measure(function: Callable[[], object], warmup: int, runs: int) -> dict[str, float]:
    for _ in range(warmup):
        function()
    durations: list[float] = []
    for _ in range(runs):
        started = time.perf_counter()
        function()
        durations.append((time.perf_counter() - started) * 1000.0)
    return latency_summary(durations)


def build_actions(groups: int, entities: int, users: int) -> tuple[SimAction, ...]:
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
    return tuple(actions)


def build_observation(groups: int, entities: int, users: int, dimension: int) -> PolicyObservation:
    return PolicyObservation(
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
        actions=build_actions(groups, entities, users),
        graph_input=None,
    )


def build_graph_input(groups: int, entities: int, users: int, dimension: int) -> OnlineGraphInput:
    intent_count = (entities + 1) // 2
    post_count = entities // 2
    activity_count = min(8, entities)
    keyword_count = min(16, max(1, entities))
    node_features = {
        "user": torch.randn(users + 1, dimension),
        "intent": torch.randn(intent_count + 1, dimension),
        "post": torch.randn(post_count + 1, dimension),
        "activity": torch.randn(activity_count + 1, dimension),
        "keyword": torch.randn(keyword_count + 1, dimension),
    }
    relation_edges = {relation: ([], []) for relation in ONLINE_RELATIONS}
    entity_types = torch.empty(entities, dtype=torch.long)
    entity_indexes = torch.empty(entities, dtype=torch.long)
    intent_index = 1
    post_index = 1
    for entity_index in range(entities):
        type_id = entity_index % 2
        node_type = "post" if type_id else "intent"
        typed_index = post_index if type_id else intent_index
        if type_id:
            post_index += 1
        else:
            intent_index += 1
        entity_types[entity_index] = type_id
        entity_indexes[entity_index] = typed_index
        user_index = entity_index % users + 1
        activity_index = entity_index % activity_count + 1
        publishes = ("user", "publishes", node_type)
        owned_by = (node_type, "owned_by", "user")
        describes = ("activity", "describes", node_type)
        in_activity = (node_type, "in_activity", "activity")
        relation_edges[publishes][0].append(user_index)
        relation_edges[publishes][1].append(typed_index)
        relation_edges[owned_by][0].append(typed_index)
        relation_edges[owned_by][1].append(user_index)
        relation_edges[describes][0].append(activity_index)
        relation_edges[describes][1].append(typed_index)
        relation_edges[in_activity][0].append(typed_index)
        relation_edges[in_activity][1].append(activity_index)
        for offset in range(2):
            keyword_index = (entity_index + offset) % keyword_count + 1
            keyword_describes = ("keyword", "describes", node_type)
            has_keyword = (node_type, "has_keyword", "keyword")
            relation_edges[keyword_describes][0].append(keyword_index)
            relation_edges[keyword_describes][1].append(typed_index)
            relation_edges[has_keyword][0].append(typed_index)
            relation_edges[has_keyword][1].append(keyword_index)
    graph = HeterogeneousGraph(
        node_features={node_type: node_features[node_type] for node_type in ONLINE_NODE_TYPES},
        edge_index={
            relation: torch.tensor([sources, targets], dtype=torch.long)
            if sources
            else torch.empty(2, 0, dtype=torch.long)
            for relation, (sources, targets) in relation_edges.items()
        },
    )
    group_entity_types = torch.full((groups, 10), -1, dtype=torch.long)
    group_entity_indexes = torch.zeros((groups, 10), dtype=torch.long)
    group_padding = torch.ones((groups, 10), dtype=torch.bool)
    for group_index in range(groups):
        for member_index in range(3):
            entity_index = (group_index * 3 + member_index) % entities
            group_entity_types[group_index, member_index] = entity_types[entity_index]
            group_entity_indexes[group_index, member_index] = entity_indexes[entity_index]
            group_padding[group_index, member_index] = False
    return OnlineGraphInput(
        graph=graph,
        candidate_entity_types=entity_types,
        candidate_entity_indices=entity_indexes,
        candidate_user_indices=torch.arange(1, users + 1, dtype=torch.long),
        focus_entity_type=entity_types[0],
        focus_entity_index=entity_indexes[0],
        group_entity_types=group_entity_types,
        group_entity_indices=group_entity_indexes,
        group_entity_padding=group_padding,
        group_scalar_features=torch.rand(groups, 8),
        pair_features=torch.rand(entities, 6),
        pair_targets=torch.rand(entities),
        policy_scalar_features=torch.rand(1, 24),
    )


def run_tier(
    active_demands: int,
    groups: int,
    users: int,
    warmup: int,
    runs: int,
    p95_budget_ms: float,
) -> dict[str, object]:
    dimension = 128
    observation = build_observation(groups, active_demands, users, dimension)
    actor_policy = MaskedHierarchicalActorCritic(
        context_dim=dimension,
        candidate_dim=dimension,
        conditional_parameters=True,
    ).eval()
    graph_input = build_graph_input(groups, active_demands, users, dimension)
    graph_observation = replace(observation, graph_input=graph_input)
    graph_policy = OnlineGraphMatchingPolicy(input_dim=dimension).eval()
    with torch.inference_mode():
        output = policy_forward(actor_policy, observation)
        actor_policy_latency = measure(
            lambda: policy_forward(actor_policy, observation), warmup, runs
        )
        distribution_latency = measure(
            lambda: ConcreteActionDistribution(output, observation).sample(deterministic=True),
            warmup,
            runs,
        )
        decision_latency = measure(
            lambda: ConcreteActionDistribution(
                policy_forward(actor_policy, observation), observation
            ).sample(deterministic=True),
            warmup,
            runs,
        )
        graph_policy_latency = measure(
            lambda: policy_forward(graph_policy, graph_observation), warmup, runs
        )
        graph_decision_latency = measure(
            lambda: ConcreteActionDistribution(
                policy_forward(graph_policy, graph_observation), graph_observation
            ).sample(deterministic=True),
            warmup,
            runs,
        )
    float_count = (
        (1 + groups + active_demands + users) * dimension
        + groups * 2 * active_demands
        + groups * users
        + sum(value.numel() for value in graph_input.graph.node_features.values())
        + graph_input.group_scalar_features.numel()
        + graph_input.pair_features.numel()
        + graph_input.pair_targets.numel()
        + graph_input.policy_scalar_features.numel()
    )
    return {
        "activeDemands": active_demands,
        "candidateGroups": groups,
        "candidateUsers": users,
        "concreteActions": len(observation.actions),
        "approximateInputAndLogitMiB": float_count * 4 / (1024 * 1024),
        "actorOnlyPolicyForwardMs": actor_policy_latency,
        "factorizedDistributionMs": distribution_latency,
        "actorOnlyDecisionMs": decision_latency,
        "fullGraphPolicyForwardMs": graph_policy_latency,
        "fullGraphDecisionMs": graph_decision_latency,
        "fullGraphDecisionsPerSecondAtP95": 1000.0 / graph_decision_latency["p95"],
        "p95BudgetMs": p95_budget_ms,
        "meetsP95Budget": graph_decision_latency["p95"] <= p95_budget_ms,
    }


def run_team_tier(active_demands, groups, users, warmup, runs, p95_budget_ms):
    environment = TeamMatchingSimulator(TeamSimulatorConfig(
        initial_users_min=active_demands, initial_users_max=active_demands,
        maximum_active_users=active_demands, maximum_entity_candidates=active_demands,
        maximum_group_candidates=groups, maximum_user_candidates=users, dual_entry_probability=0,
    ))
    environment.reset(seed=20261127)
    entities = tuple(environment.entities)
    for seed in entities[:groups]:
        group, _ = environment.core.create_group(seed)
        for candidate in entities:
            if environment._can_add(group.group_id,candidate):
                environment.core.edit_group(group.group_id,"ADD",candidate,expected_version=group.version)
                if len(group.entity_ids) == 4:
                    break
    observation = environment.observe()
    policy = TeamGraphMatchingPolicy().eval()

    def decide(observation):
        return ConcreteActionDistribution(policy_forward(policy, observation), observation).sample(
            deterministic=True
        )

    with torch.inference_mode():
        decision = measure(lambda: decide(observation), warmup, runs)
        online = measure(lambda: decide(environment.observe()), warmup, runs)
    return {
        "activeDemands": len(entities),
        "candidateGroups": len(observation.group_ids),
        "candidateUsers": len(observation.user_ids),
        "concreteActions": len(observation.actions),
        "positionPairs": len(observation.graph_input.position_pairs.keys),
        "fullGraphDecisionMs": decision,
        "observationAndDecisionMs": online,
        "fullGraphDecisionsPerSecondAtP95": 1000.0 / decision["p95"],
        "p95BudgetMs": p95_budget_ms,
        "meetsP95Budget": decision["p95"] <= p95_budget_ms,
    }


def main() -> None:
    args = parse_args()
    tiers = [int(value.strip()) for value in args.tiers.split(",") if value.strip()]
    if not tiers or min(tiers) < 1:
        raise ValueError("tiers must contain positive integers")
    if min(args.groups, args.users, args.warmup, args.runs) < 1:
        raise ValueError("groups, users, warmup and runs must be positive")
    if args.p95_budget_ms <= 0:
        raise ValueError("p95-budget-ms must be positive")
    torch.manual_seed(20261127)
    torch.set_num_threads(1)
    run = run_team_tier if args.domain == "team" else run_tier
    tier_results = [
        run(
            tier,
            args.groups,
            args.users,
            args.warmup,
            args.runs,
            args.p95_budget_ms,
        )
        for tier in tiers
    ]
    result = {
        "scenario": "team recruitment simulator" if args.domain == "team" else "worst-case fully legal action window",
        "device": "cpu",
        "runsPerTier": args.runs,
        "allTiersPassed": all(bool(item["meetsP95Budget"]) for item in tier_results),
        "tiers": tier_results,
    }
    output = json.dumps(result, ensure_ascii=False, indent=2)
    print(output)
    if args.output is not None:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(output + "\n", encoding="utf-8")
    if not result["allTiersPassed"]:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
