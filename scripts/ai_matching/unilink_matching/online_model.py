"""在线仿真使用的完整 HGT、兼容度、Set Transformer 与 PPO 模型。"""

from __future__ import annotations

from dataclasses import dataclass, replace
from typing import Any

import torch
from torch import Tensor, nn

from .graph import HeterogeneousGraph, Relation
from .models import (
    CandidateGroupEncoder,
    HeterogeneousGraphTransformer,
    MaskedHierarchicalActorCritic,
    PairCompatibilityHeads,
    PolicyOutput,
    masked_mean,
)


ONLINE_NODE_TYPES = ("user", "intent", "post", "activity", "keyword")
ONLINE_RELATIONS: tuple[Relation, ...] = (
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


@dataclass(frozen=True)
class OnlineGraphInput:
    """动态异构图与候选组集合的可训练输入。索引均指向各自节点类型。"""

    graph: HeterogeneousGraph
    candidate_entity_types: Tensor
    candidate_entity_indices: Tensor
    candidate_user_indices: Tensor
    focus_entity_type: Tensor
    focus_entity_index: Tensor
    group_entity_types: Tensor
    group_entity_indices: Tensor
    group_entity_padding: Tensor
    group_scalar_features: Tensor
    pair_features: Tensor
    pair_targets: Tensor
    policy_scalar_features: Tensor
    position_pairs: PositionPairs | None = None

    def to(self, device: torch.device | str) -> "OnlineGraphInput":
        return OnlineGraphInput(
            graph=self.graph.to(device),
            candidate_entity_types=self.candidate_entity_types.to(device, non_blocking=True),
            candidate_entity_indices=self.candidate_entity_indices.to(device, non_blocking=True),
            candidate_user_indices=self.candidate_user_indices.to(device, non_blocking=True),
            focus_entity_type=self.focus_entity_type.to(device, non_blocking=True),
            focus_entity_index=self.focus_entity_index.to(device, non_blocking=True),
            group_entity_types=self.group_entity_types.to(device, non_blocking=True),
            group_entity_indices=self.group_entity_indices.to(device, non_blocking=True),
            group_entity_padding=self.group_entity_padding.to(device, non_blocking=True),
            group_scalar_features=self.group_scalar_features.to(device, non_blocking=True),
            pair_features=self.pair_features.to(device, non_blocking=True),
            pair_targets=self.pair_targets.to(device, non_blocking=True),
            policy_scalar_features=self.policy_scalar_features.to(device, non_blocking=True),
            position_pairs=self.position_pairs.to(device) if self.position_pairs is not None else None,
        )


@dataclass(frozen=True)
class PositionPairs:
    intent_indices: Tensor
    position_indices: Tensor
    features: Tensor
    targets: Tensor
    keys: tuple[tuple[str, str], ...]

    def to(self, device: torch.device | str) -> PositionPairs:
        return PositionPairs(
            self.intent_indices.to(device, non_blocking=True), self.position_indices.to(device, non_blocking=True),
            self.features.to(device, non_blocking=True), self.targets.to(device, non_blocking=True), self.keys,
        )


def _offset_entity_indices(
    entity_types: Tensor,
    entity_indices: Tensor,
    node_offsets: dict[str, int],
) -> Tensor:
    result = entity_indices.clone()
    result = torch.where(entity_types == 0, result + node_offsets["intent"], result)
    result = torch.where(entity_types == 1, result + node_offsets["post"], result)
    return result


def batch_online_graph_inputs(inputs: list[OnlineGraphInput]) -> OnlineGraphInput:
    """把多张互不相连的在线异构图拼成一张 disjoint graph。

    HGT 只需执行一次大图前向，节点之间没有跨样本边，因此结果与逐图前向等价，
    同时可以让 CUDA 并行处理整个 PPO minibatch。
    """

    if not inputs:
        raise ValueError("at least one graph input is required")
    node_types = tuple(inputs[0].graph.node_features)
    node_features = {
        node_type: torch.cat([item.graph.node_features[node_type] for item in inputs], dim=0)
        for node_type in node_types
    }
    offsets: list[dict[str, int]] = []
    running = {node_type: 0 for node_type in node_types}
    for item in inputs:
        offsets.append(dict(running))
        for node_type in node_types:
            running[node_type] += item.graph.node_features[node_type].shape[0]

    edge_index: dict[Relation, Tensor] = {}
    for relation in inputs[0].graph.edge_index:
        source_type, _, target_type = relation
        pieces: list[Tensor] = []
        for item, item_offsets in zip(inputs, offsets):
            indexes = item.graph.edge_index[relation].clone()
            indexes[0] += item_offsets[source_type]
            indexes[1] += item_offsets[target_type]
            pieces.append(indexes)
        edge_index[relation] = torch.cat(pieces, dim=1)

    def stack_entity_indexes(types_name: str, indexes_name: str) -> Tensor:
        return torch.stack(
            [
                _offset_entity_indices(
                    getattr(item, types_name), getattr(item, indexes_name), item_offsets
                )
                for item, item_offsets in zip(inputs, offsets)
            ]
        )

    position_pairs = None
    if inputs[0].position_pairs is not None:
        pairs = [item.position_pairs for item in inputs]
        if not all(pair is not None for pair in pairs):
            raise ValueError("cannot mix buddy and team position observations")
        position_pairs = PositionPairs(
            torch.cat([pair.intent_indices + offset["intent"] for pair, offset in zip(pairs, offsets)]),
            torch.cat([pair.position_indices + offset["position"] for pair, offset in zip(pairs, offsets)]),
            torch.cat([pair.features for pair in pairs]),
            torch.cat([pair.targets for pair in pairs]),
            tuple(key for pair in pairs for key in pair.keys),
        )
    return OnlineGraphInput(
        graph=HeterogeneousGraph(node_features=node_features, edge_index=edge_index),
        candidate_entity_types=torch.stack(
            [item.candidate_entity_types for item in inputs]
        ),
        candidate_entity_indices=stack_entity_indexes(
            "candidate_entity_types", "candidate_entity_indices"
        ),
        candidate_user_indices=torch.stack(
            [
                item.candidate_user_indices + item_offsets["user"]
                for item, item_offsets in zip(inputs, offsets)
            ]
        ),
        focus_entity_type=torch.stack([item.focus_entity_type for item in inputs]),
        focus_entity_index=torch.stack(
            [
                _offset_entity_indices(
                    item.focus_entity_type,
                    item.focus_entity_index,
                    item_offsets,
                )
                for item, item_offsets in zip(inputs, offsets)
            ]
        ),
        group_entity_types=torch.stack([item.group_entity_types for item in inputs]),
        group_entity_indices=stack_entity_indexes(
            "group_entity_types", "group_entity_indices"
        ),
        group_entity_padding=torch.stack([item.group_entity_padding for item in inputs]),
        group_scalar_features=torch.stack([item.group_scalar_features for item in inputs]),
        pair_features=torch.stack([item.pair_features for item in inputs]),
        pair_targets=torch.stack([item.pair_targets for item in inputs]),
        policy_scalar_features=torch.cat(
            [item.policy_scalar_features for item in inputs], dim=0
        ),
        position_pairs=position_pairs,
    )


class OnlineGraphMatchingPolicy(nn.Module):
    """将完整图模型真正放进每次在线 PPO 前向和反向传播。"""

    MODEL_TYPE = "online_hgt_set_transformer_v1"
    node_types = ONLINE_NODE_TYPES
    relations = ONLINE_RELATIONS

    def __init__(self, input_dim: int = 128, hidden_dim: int = 128) -> None:
        super().__init__()
        self.input_dim = input_dim
        self.hidden_dim = hidden_dim
        self.graph_encoder = HeterogeneousGraphTransformer(
            {node_type: input_dim for node_type in self.node_types},
            self.relations,
            hidden_dim=hidden_dim,
            heads=4,
            layers=2,
            dropout=0.0,
        )
        self.compatibility = PairCompatibilityHeads(
            hidden_dim=hidden_dim,
            pair_feature_dim=6,
            dropout=0.0,
        )
        self.compatibility_fusion = nn.Sequential(
            nn.Linear(hidden_dim + 1, hidden_dim),
            nn.LayerNorm(hidden_dim),
            nn.GELU(),
        )
        self.group_encoder = CandidateGroupEncoder(
            hidden_dim=hidden_dim,
            heads=4,
            scalar_feature_dim=8,
            dropout=0.0,
        )
        self.context_projection = nn.Sequential(
            nn.Linear(hidden_dim * 3 + 24, 256),
            nn.LayerNorm(256),
            nn.GELU(),
            nn.Linear(256, hidden_dim),
        )
        self.policy = MaskedHierarchicalActorCritic(
            context_dim=hidden_dim,
            candidate_dim=hidden_dim,
            conditional_parameters=True,
        )

    @staticmethod
    def _entity_embeddings(
        embeddings: dict[str, Tensor],
        entity_types: Tensor,
        entity_indices: Tensor,
    ) -> Tensor:
        safe_indices = entity_indices.clamp_min(0)
        intent = embeddings["intent"][safe_indices.clamp_max(embeddings["intent"].shape[0] - 1)]
        post = embeddings["post"][safe_indices.clamp_max(embeddings["post"].shape[0] - 1)]
        zeros = torch.zeros_like(intent)
        return torch.where(
            (entity_types == 0).unsqueeze(-1),
            intent,
            torch.where((entity_types == 1).unsqueeze(-1), post, zeros),
        )

    def _compatibility_logits(
        self,
        target: Tensor,
        candidates: Tensor,
        graph_input: OnlineGraphInput,
    ) -> Tensor:
        expanded_target = target.unsqueeze(1).expand_as(candidates)
        pair_features = graph_input.pair_features
        intent_intent = self.compatibility(
            expanded_target, candidates, pair_features, "intent_intent"
        )
        intent_post = self.compatibility(
            expanded_target, candidates, pair_features, "intent_post"
        )
        post_post = self.compatibility(
            expanded_target, candidates, pair_features, "post_post"
        )
        focus_types = graph_input.focus_entity_type.unsqueeze(1)
        candidate_types = graph_input.candidate_entity_types
        logits = torch.where(
            focus_types == 0,
            torch.where(candidate_types == 0, intent_intent, intent_post),
            torch.where(candidate_types == 1, post_post, intent_post),
        )
        valid = (focus_types >= 0) & (candidate_types >= 0)
        return torch.where(valid, logits, torch.zeros_like(logits))

    def _forward_batched(
        self,
        graph_input: OnlineGraphInput,
        *,
        action_mask: Tensor,
        wait_mask: Tensor,
        operation_mask: Tensor,
        group_mask: Tensor,
        entity_mask: Tensor,
        user_mask: Tensor,
    ) -> PolicyOutput:
        embeddings = self.graph_encoder(graph_input.graph)

        entity_candidates = self._entity_embeddings(
            embeddings,
            graph_input.candidate_entity_types,
            graph_input.candidate_entity_indices,
        )
        focus = self._entity_embeddings(
            embeddings,
            graph_input.focus_entity_type,
            graph_input.focus_entity_index,
        )

        compatibility_logits = self._compatibility_logits(
            focus, entity_candidates, graph_input
        )
        entity_candidates = self.compatibility_fusion(
            torch.cat([entity_candidates, compatibility_logits.sigmoid().unsqueeze(-1)], dim=-1)
        )

        group_entities = self._entity_embeddings(
            embeddings,
            graph_input.group_entity_types,
            graph_input.group_entity_indices,
        )
        batch_size, group_count, group_entity_count = graph_input.group_entity_types.shape
        group_padding = graph_input.group_entity_padding.reshape(
            batch_size * group_count, group_entity_count
        ).clone()
        empty_groups = group_padding.all(dim=1)
        group_padding[:, 0] &= ~empty_groups
        group_candidates = self.group_encoder(
            group_entities.reshape(
                batch_size * group_count, group_entity_count, self.hidden_dim
            ),
            graph_input.group_entity_types.reshape(
                batch_size * group_count, group_entity_count
            ).clamp_min(0),
            group_padding,
            graph_input.group_scalar_features.reshape(batch_size * group_count, -1),
        ).reshape(batch_size, group_count, self.hidden_dim)
        user_candidates = embeddings["user"][graph_input.candidate_user_indices.clamp_min(0)]

        context = self.context_projection(
            torch.cat(
                [
                    focus,
                    masked_mean(group_candidates, group_mask),
                    masked_mean(entity_candidates, entity_mask),
                    graph_input.policy_scalar_features,
                ],
                dim=-1,
            )
        )
        output = self.policy(
            context,
            group_candidates,
            entity_candidates,
            user_candidates,
            action_mask=action_mask,
            wait_mask=wait_mask,
            operation_mask=operation_mask,
            group_mask=group_mask,
            entity_mask=entity_mask,
            user_mask=user_mask,
        )
        position_logits, position_targets = self._score_positions(embeddings, graph_input.position_pairs)
        return replace(
            output,
            compatibility_logits=compatibility_logits,
            compatibility_targets=graph_input.pair_targets,
            position_logits=position_logits,
            position_targets=position_targets,
        )

    def _score_positions(
        self, embeddings: dict[str, Tensor], pairs: PositionPairs | None
    ) -> tuple[Tensor | None, Tensor | None]:
        return None, None

    @staticmethod
    def _single_as_batch(graph_input: OnlineGraphInput) -> OnlineGraphInput:
        return OnlineGraphInput(
            graph=graph_input.graph,
            candidate_entity_types=graph_input.candidate_entity_types.unsqueeze(0),
            candidate_entity_indices=graph_input.candidate_entity_indices.unsqueeze(0),
            candidate_user_indices=graph_input.candidate_user_indices.unsqueeze(0),
            focus_entity_type=graph_input.focus_entity_type.reshape(1),
            focus_entity_index=graph_input.focus_entity_index.reshape(1),
            group_entity_types=graph_input.group_entity_types.unsqueeze(0),
            group_entity_indices=graph_input.group_entity_indices.unsqueeze(0),
            group_entity_padding=graph_input.group_entity_padding.unsqueeze(0),
            group_scalar_features=graph_input.group_scalar_features.unsqueeze(0),
            pair_features=graph_input.pair_features.unsqueeze(0),
            pair_targets=graph_input.pair_targets.unsqueeze(0),
            policy_scalar_features=graph_input.policy_scalar_features,
            position_pairs=graph_input.position_pairs,
        )

    def forward_observation(self, observation: Any) -> PolicyOutput:
        graph_input: OnlineGraphInput | None = observation.graph_input
        if graph_input is None:
            raise ValueError("graph observations are required by OnlineGraphMatchingPolicy")
        return self._forward_batched(
            self._single_as_batch(graph_input),
            action_mask=observation.action_mask,
            wait_mask=observation.wait_mask,
            operation_mask=observation.operation_mask,
            group_mask=observation.group_mask,
            entity_mask=observation.entity_mask,
            user_mask=observation.user_mask,
        )

    def forward_observations(self, observations: list[Any]) -> PolicyOutput:
        graph_inputs: list[OnlineGraphInput] = []
        for observation in observations:
            if observation.graph_input is None:
                raise ValueError("graph observations are required by OnlineGraphMatchingPolicy")
            graph_inputs.append(observation.graph_input)
        device = next(self.parameters()).device
        batched = batch_online_graph_inputs(graph_inputs).to(device)
        return self._forward_batched(
            batched,
            action_mask=torch.cat([item.action_mask for item in observations]).to(device, non_blocking=True),
            wait_mask=torch.cat([item.wait_mask for item in observations]).to(device, non_blocking=True),
            operation_mask=torch.cat([item.operation_mask for item in observations]).to(device, non_blocking=True),
            group_mask=torch.cat([item.group_mask for item in observations]).to(device, non_blocking=True),
            entity_mask=torch.cat([item.entity_mask for item in observations]).to(device, non_blocking=True),
            user_mask=torch.cat([item.user_mask for item in observations]).to(device, non_blocking=True),
        )

    def forward(self, observation: Any) -> PolicyOutput:
        return self.forward_observation(observation)
