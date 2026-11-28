"""一次可复现的 HGT + Set Transformer + Masked PPO 训练烟雾演示。"""

from __future__ import annotations

import json

import torch
from torch import Tensor
from torch.nn import functional as F

from unilink_matching.environment import CandidateGroupEnvironment, Entity, EntityKind
from unilink_matching.graph import HeterogeneousGraph, Relation
from unilink_matching.models import UniLinkMatchingModel
from unilink_matching.policy import evaluate_actions, sample_action
from unilink_matching.training import clipped_ppo_loss


INPUT_DIMS = {"user": 12, "intent": 18, "post": 20, "activity": 8, "keyword": 8}
RELATIONS: tuple[Relation, ...] = (
    ("user", "publishes", "intent"),
    ("intent", "owned_by", "user"),
    ("user", "publishes", "post"),
    ("post", "owned_by", "user"),
    ("activity", "describes", "intent"),
    ("intent", "in_activity", "activity"),
    ("activity", "describes", "post"),
    ("post", "in_activity", "activity"),
    ("keyword", "describes", "intent"),
    ("intent", "has_keyword", "keyword"),
    ("keyword", "describes", "post"),
    ("post", "has_keyword", "keyword"),
)


def edge(source: list[int], target: list[int]) -> Tensor:
    return torch.tensor([source, target], dtype=torch.long)


def build_graph(generator: torch.Generator) -> HeterogeneousGraph:
    node_features = {
        "user": torch.randn(6, INPUT_DIMS["user"], generator=generator),
        "intent": torch.randn(4, INPUT_DIMS["intent"], generator=generator),
        "post": torch.randn(4, INPUT_DIMS["post"], generator=generator),
        "activity": torch.randn(3, INPUT_DIMS["activity"], generator=generator),
        "keyword": torch.randn(6, INPUT_DIMS["keyword"], generator=generator),
    }
    edge_index = {
        RELATIONS[0]: edge([0, 1, 2, 3], [0, 1, 2, 3]),
        RELATIONS[1]: edge([0, 1, 2, 3], [0, 1, 2, 3]),
        RELATIONS[2]: edge([1, 2, 4, 5], [0, 1, 2, 3]),
        RELATIONS[3]: edge([0, 1, 2, 3], [1, 2, 4, 5]),
        RELATIONS[4]: edge([0, 0, 1, 2], [0, 1, 2, 3]),
        RELATIONS[5]: edge([0, 1, 2, 3], [0, 0, 1, 2]),
        RELATIONS[6]: edge([0, 1, 1, 2], [0, 1, 2, 3]),
        RELATIONS[7]: edge([0, 1, 2, 3], [0, 1, 1, 2]),
        RELATIONS[8]: edge([0, 1, 1, 2, 3, 4], [0, 0, 1, 2, 2, 3]),
        RELATIONS[9]: edge([0, 0, 1, 2, 2, 3], [0, 1, 1, 2, 3, 4]),
        RELATIONS[10]: edge([0, 2, 3, 3, 4, 5], [0, 0, 1, 2, 2, 3]),
        RELATIONS[11]: edge([0, 0, 1, 2, 2, 3], [0, 2, 3, 3, 4, 5]),
    }
    return HeterogeneousGraph(node_features=node_features, edge_index=edge_index)


def build_group_and_policy_inputs(model: UniLinkMatchingModel, embeddings: dict[str, Tensor]) -> dict[str, Tensor]:
    zero = torch.zeros_like(embeddings["intent"][0])
    group_entities = torch.stack(
        [
            torch.stack([embeddings["intent"][0], embeddings["post"][0], embeddings["post"][1], zero]),
            torch.stack([embeddings["intent"][1], embeddings["intent"][2], embeddings["post"][2], zero]),
        ]
    )
    group_types = torch.tensor([[0, 1, 1, 0], [0, 0, 1, 0]], dtype=torch.long)
    group_padding = torch.tensor([[False, False, False, True], [False, False, False, True]])
    group_scalars = torch.tensor(
        [[3, 1, 2, 0.75, 0.60, 0.85, 0, 1], [3, 2, 1, 0.65, 0.55, 0.80, 1, 0]],
        dtype=torch.float32,
    )
    encoded_groups = model.group_encoder(group_entities, group_types, group_padding, group_scalars)

    group_candidates = torch.stack(
        [
            torch.stack([encoded_groups[0], encoded_groups[1], encoded_groups[0]]),
            torch.stack([encoded_groups[1], encoded_groups[0], encoded_groups[1]]),
        ]
    )
    entity_candidates = torch.stack(
        [
            torch.stack([embeddings["intent"][0], embeddings["post"][0], embeddings["post"][1], embeddings["intent"][3]]),
            torch.stack([embeddings["intent"][1], embeddings["post"][2], embeddings["intent"][2], embeddings["post"][3]]),
        ]
    )
    user_candidates = torch.stack([embeddings["user"][:4], embeddings["user"][2:6]])
    group_mask = torch.tensor([[True, True, False], [True, True, True]])
    entity_mask = torch.tensor([[True, True, True, False], [True, True, True, True]])
    user_mask = torch.tensor([[True, True, True, False], [True, True, True, True]])
    policy_scalars = torch.randn(2, model.policy_scalar_dim)
    target = torch.stack([embeddings["intent"][0], embeddings["intent"][1]])
    context = model.build_policy_context(
        target,
        group_candidates,
        entity_candidates,
        group_mask,
        entity_mask,
        policy_scalars,
    )
    return {
        "encoded_groups": encoded_groups,
        "context": context,
        "group_candidates": group_candidates,
        "entity_candidates": entity_candidates,
        "user_candidates": user_candidates,
        "group_mask": group_mask,
        "entity_mask": entity_mask,
        "user_mask": user_mask,
    }


def policy_forward(model: UniLinkMatchingModel, inputs: dict[str, Tensor]):
    return model.policy(
        inputs["context"],
        inputs["group_candidates"],
        inputs["entity_candidates"],
        inputs["user_candidates"],
        action_mask=torch.tensor([[True, True, True, True], [True, False, True, True]]),
        wait_mask=torch.ones(2, 3, dtype=torch.bool),
        operation_mask=torch.ones(2, 2, dtype=torch.bool),
        group_mask=inputs["group_mask"],
        entity_mask=inputs["entity_mask"],
        user_mask=inputs["user_mask"],
    )


def run_environment_demo() -> dict[str, object]:
    environment = CandidateGroupEnvironment(max_posts_per_group=3)
    for entity in (
        Entity("intent-1", "user-1", "school-1", EntityKind.INTENT),
        Entity("post-1", "user-2", "school-1", EntityKind.POST, ("user-1",)),
        Entity("post-2", "user-3", "school-1", EntityKind.POST),
    ):
        environment.register_entity(entity)
    group, _ = environment.create_group("intent-1")
    group, _ = environment.edit_group(group.group_id, "ADD", "post-1", expected_version=group.version)
    group, _ = environment.edit_group(group.group_id, "ADD", "post-2", expected_version=group.version)
    details, _ = environment.show_group(group.group_id, "user-1", expected_version=group.version)
    group = environment.propose_post_merge(group.group_id, expected_version=group.version)
    environment.record_merge_consent(group.group_id, "post-1", "user-2", True)
    environment.record_merge_consent(group.group_id, "post-2", "user-3", True)
    activity, reward = environment.finalize_post_merge(group.group_id, expected_version=group.version)
    return {
        "deduplicatedUsers": details["deduplicatedUserIds"],
        "sourcePostIds": activity.source_post_ids,
        "formalActivityId": activity.activity_id,
        "mergeReward": reward,
    }


def main() -> None:
    torch.manual_seed(20261125)
    generator = torch.Generator().manual_seed(20261125)
    model = UniLinkMatchingModel(INPUT_DIMS, RELATIONS)
    optimizer = torch.optim.AdamW(model.parameters(), lr=3e-4)
    graph = build_graph(generator)

    # 阶段一烟雾训练：三类兼容度共享 HGT，预测头独立。
    model.train()
    embeddings = model.graph_encoder(graph)
    pair_features = torch.rand(2, 6, generator=generator)
    compatibility_loss = torch.tensor(0.0)
    pair_batches = (
        (embeddings["intent"][:2], embeddings["intent"][2:4], "intent_intent"),
        (embeddings["intent"][:2], embeddings["post"][:2], "intent_post"),
        (embeddings["post"][:2], embeddings["post"][2:4], "post_post"),
    )
    for left, right, pair_kind in pair_batches:
        logits = model.compatibility(left, right, pair_features, pair_kind)
        labels = torch.tensor([1.0, 0.0])
        compatibility_loss = compatibility_loss + F.binary_cross_entropy_with_logits(logits, labels)
    optimizer.zero_grad()
    compatibility_loss.backward()
    optimizer.step()

    # 阶段二烟雾训练：冻结与否由训练脚本控制；此处验证完整分层 PPO 反向传播。
    embeddings = model.graph_encoder(graph)
    policy_inputs = build_group_and_policy_inputs(model, embeddings)
    output = policy_forward(model, policy_inputs)
    decisions = sample_action(output, deterministic=False)
    actions = [decision.action for decision in decisions]
    new_log_probabilities, entropies = evaluate_actions(output, actions)
    old_log_probabilities = new_log_probabilities.detach() + torch.tensor([0.03, -0.02])
    advantages = torch.tensor([1.0, -0.4])
    returns = output.value.detach() + torch.tensor([0.8, -0.2])
    ppo = clipped_ppo_loss(
        new_log_probabilities,
        old_log_probabilities,
        advantages,
        output.value,
        returns,
        entropies,
    )
    optimizer.zero_grad()
    ppo.total.backward()
    optimizer.step()

    print(
        json.dumps(
            {
                "architecture": "2-layer HGT + Set Transformer + hierarchical masked PPO",
                "compatibilityLoss": round(float(compatibility_loss.detach()), 6),
                "ppoLoss": round(float(ppo.total.detach()), 6),
                "sampledActions": [decision.action.as_command() for decision in decisions],
                "environment": run_environment_demo(),
            },
            ensure_ascii=False,
            indent=2,
        )
    )


if __name__ == "__main__":
    main()

