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

    def to(self, device: torch.device | str) -> "OnlineGraphInput":
        return OnlineGraphInput(
            graph=self.graph.to(device),
            candidate_entity_types=self.candidate_entity_types.to(device),
            candidate_entity_indices=self.candidate_entity_indices.to(device),
            candidate_user_indices=self.candidate_user_indices.to(device),
            focus_entity_type=self.focus_entity_type.to(device),
            focus_entity_index=self.focus_entity_index.to(device),
            group_entity_types=self.group_entity_types.to(device),
            group_entity_indices=self.group_entity_indices.to(device),
            group_entity_padding=self.group_entity_padding.to(device),
            group_scalar_features=self.group_scalar_features.to(device),
            pair_features=self.pair_features.to(device),
            pair_targets=self.pair_targets.to(device),
            policy_scalar_features=self.policy_scalar_features.to(device),
        )


class OnlineGraphMatchingPolicy(nn.Module):
    """将完整图模型真正放进每次在线 PPO 前向和反向传播。"""

    MODEL_TYPE = "online_hgt_set_transformer_v1"

    def __init__(self, input_dim: int = 128, hidden_dim: int = 128) -> None:
        super().__init__()
        self.input_dim = input_dim
        self.hidden_dim = hidden_dim
        self.graph_encoder = HeterogeneousGraphTransformer(
            {node_type: input_dim for node_type in ONLINE_NODE_TYPES},
            ONLINE_RELATIONS,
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
        expanded_target = target.expand_as(candidates)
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
        focus_type = int(graph_input.focus_entity_type.item())
        candidate_types = graph_input.candidate_entity_types
        if focus_type == 0:
            return torch.where(candidate_types == 0, intent_intent, intent_post)
        if focus_type == 1:
            return torch.where(candidate_types == 1, post_post, intent_post)
        return torch.zeros_like(intent_intent)

    def forward_observation(self, observation: Any) -> PolicyOutput:
        graph_input: OnlineGraphInput | None = observation.graph_input
        if graph_input is None:
            raise ValueError("graph observations are required by OnlineGraphMatchingPolicy")
        embeddings = self.graph_encoder(graph_input.graph)

        entity_candidates = self._entity_embeddings(
            embeddings,
            graph_input.candidate_entity_types,
            graph_input.candidate_entity_indices,
        )
        focus_type = int(graph_input.focus_entity_type.item())
        if focus_type in (0, 1):
            focus = self._entity_embeddings(
                embeddings,
                graph_input.focus_entity_type.reshape(1),
                graph_input.focus_entity_index.reshape(1),
            )
        else:
            focus = torch.zeros(
                1,
                self.hidden_dim,
                device=entity_candidates.device,
                dtype=entity_candidates.dtype,
            )

        compatibility_logits = self._compatibility_logits(
            focus.expand_as(entity_candidates), entity_candidates, graph_input
        )
        entity_candidates = self.compatibility_fusion(
            torch.cat([entity_candidates, compatibility_logits.sigmoid().unsqueeze(-1)], dim=-1)
        )

        group_entities = self._entity_embeddings(
            embeddings,
            graph_input.group_entity_types,
            graph_input.group_entity_indices,
        )
        group_padding = graph_input.group_entity_padding.clone()
        empty_groups = group_padding.all(dim=1)
        group_padding[empty_groups, 0] = False
        group_candidates = self.group_encoder(
            group_entities,
            graph_input.group_entity_types.clamp_min(0),
            group_padding,
            graph_input.group_scalar_features,
        )
        user_candidates = embeddings["user"][graph_input.candidate_user_indices.clamp_min(0)]

        group_batch = group_candidates.unsqueeze(0)
        entity_batch = entity_candidates.unsqueeze(0)
        user_batch = user_candidates.unsqueeze(0)
        context = self.context_projection(
            torch.cat(
                [
                    focus,
                    masked_mean(group_batch, observation.group_mask),
                    masked_mean(entity_batch, observation.entity_mask),
                    graph_input.policy_scalar_features,
                ],
                dim=-1,
            )
        )
        output = self.policy(
            context,
            group_batch,
            entity_batch,
            user_batch,
            action_mask=observation.action_mask,
            wait_mask=observation.wait_mask,
            operation_mask=observation.operation_mask,
            group_mask=observation.group_mask,
            entity_mask=observation.entity_mask,
            user_mask=observation.user_mask,
        )
        return replace(
            output,
            compatibility_logits=compatibility_logits.unsqueeze(0),
            compatibility_targets=graph_input.pair_targets.unsqueeze(0),
        )

    def forward(self, observation: Any) -> PolicyOutput:
        return self.forward_observation(observation)
