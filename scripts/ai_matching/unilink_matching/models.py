"""HGT、候选组集合编码器与分层 Masked PPO 网络。"""

from __future__ import annotations

from dataclasses import dataclass
from math import sqrt
from typing import Iterable

import torch
from torch import Tensor, nn
from torch.nn import functional as F

from .graph import HeterogeneousGraph, Relation, relation_key, segment_softmax


class HGTLayer(nn.Module):
    """小型异构图 Transformer 层。

    注意力在目标节点的所有入边之间统一归一化，而不是按关系分别归一化，
    因而不同关系会真实竞争注意力权重。
    """

    def __init__(
        self,
        node_types: Iterable[str],
        relations: Iterable[Relation],
        hidden_dim: int,
        heads: int,
        dropout: float,
    ) -> None:
        super().__init__()
        if hidden_dim % heads != 0:
            raise ValueError("hidden_dim must be divisible by heads")
        self.node_types = tuple(node_types)
        self.relations = tuple(relations)
        self.hidden_dim = hidden_dim
        self.heads = heads
        self.head_dim = hidden_dim // heads

        self.query = nn.ModuleDict({node_type: nn.Linear(hidden_dim, hidden_dim) for node_type in self.node_types})
        self.key = nn.ModuleDict({node_type: nn.Linear(hidden_dim, hidden_dim) for node_type in self.node_types})
        self.value = nn.ModuleDict({node_type: nn.Linear(hidden_dim, hidden_dim) for node_type in self.node_types})
        self.output = nn.ModuleDict({node_type: nn.Linear(hidden_dim, hidden_dim) for node_type in self.node_types})
        self.norm = nn.ModuleDict({node_type: nn.LayerNorm(hidden_dim) for node_type in self.node_types})
        self.skip = nn.ParameterDict({node_type: nn.Parameter(torch.zeros(1)) for node_type in self.node_types})

        self.relation_attention = nn.ParameterDict()
        self.relation_message = nn.ParameterDict()
        self.relation_prior = nn.ParameterDict()
        for relation in self.relations:
            key = relation_key(relation)
            attention = nn.Parameter(torch.empty(heads, self.head_dim, self.head_dim))
            message = nn.Parameter(torch.empty(heads, self.head_dim, self.head_dim))
            nn.init.xavier_uniform_(attention)
            nn.init.xavier_uniform_(message)
            self.relation_attention[key] = attention
            self.relation_message[key] = message
            self.relation_prior[key] = nn.Parameter(torch.ones(heads))
        self.dropout = nn.Dropout(dropout)

    def forward(self, node_embeddings: dict[str, Tensor], edge_index: dict[Relation, Tensor]) -> dict[str, Tensor]:
        incoming: dict[str, list[tuple[Tensor, Tensor, Tensor]]] = {
            node_type: [] for node_type in self.node_types
        }

        for relation in self.relations:
            indexes = edge_index.get(relation)
            if indexes is None or indexes.shape[1] == 0:
                continue
            source_type, _, target_type = relation
            source_indexes, target_indexes = indexes[0], indexes[1]
            edge_count = source_indexes.shape[0]

            query = self.query[target_type](node_embeddings[target_type][target_indexes]).view(
                edge_count, self.heads, self.head_dim
            )
            key = self.key[source_type](node_embeddings[source_type][source_indexes]).view(
                edge_count, self.heads, self.head_dim
            )
            value = self.value[source_type](node_embeddings[source_type][source_indexes]).view(
                edge_count, self.heads, self.head_dim
            )

            relation_name = relation_key(relation)
            transformed_key = torch.einsum(
                "ehd,hdf->ehf", key, self.relation_attention[relation_name]
            )
            transformed_value = torch.einsum(
                "ehd,hdf->ehf", value, self.relation_message[relation_name]
            )
            attention_score = (query * transformed_key).sum(dim=-1) / sqrt(self.head_dim)
            attention_score = attention_score * self.relation_prior[relation_name]
            incoming[target_type].append((target_indexes, attention_score, transformed_value))

        output: dict[str, Tensor] = {}
        for node_type in self.node_types:
            current = node_embeddings[node_type]
            if incoming[node_type]:
                target_indexes = torch.cat([item[0] for item in incoming[node_type]], dim=0)
                attention_score = torch.cat([item[1] for item in incoming[node_type]], dim=0)
                messages = torch.cat([item[2] for item in incoming[node_type]], dim=0)
                attention = segment_softmax(attention_score.float(), target_indexes, current.shape[0])
                aggregated = torch.zeros(
                    current.shape[0],
                    self.heads,
                    self.head_dim,
                    device=current.device,
                    dtype=current.dtype,
                )
                weighted_messages = (messages * attention.unsqueeze(-1)).to(aggregated.dtype)
                aggregated.index_add_(0, target_indexes, weighted_messages)
                update = self.output[node_type](aggregated.flatten(start_dim=1))
            else:
                update = torch.zeros_like(current)

            residual_weight = torch.sigmoid(self.skip[node_type])
            mixed = residual_weight * self.dropout(update) + (1.0 - residual_weight) * current
            output[node_type] = F.gelu(self.norm[node_type](mixed))
        return output


class HeterogeneousGraphTransformer(nn.Module):
    """类型专用输入投影加两层 HGT。"""

    def __init__(
        self,
        input_dims: dict[str, int],
        relations: Iterable[Relation],
        hidden_dim: int = 128,
        heads: int = 4,
        layers: int = 2,
        dropout: float = 0.1,
    ) -> None:
        super().__init__()
        if layers < 1:
            raise ValueError("layers must be positive")
        self.node_types = tuple(input_dims)
        self.relations = tuple(relations)
        self.hidden_dim = hidden_dim
        self.input_projection = nn.ModuleDict(
            {
                node_type: nn.Sequential(
                    nn.Linear(input_dim, hidden_dim),
                    nn.LayerNorm(hidden_dim),
                    nn.GELU(),
                )
                for node_type, input_dim in input_dims.items()
            }
        )
        self.layers = nn.ModuleList(
            [
                HGTLayer(self.node_types, self.relations, hidden_dim, heads, dropout)
                for _ in range(layers)
            ]
        )

    def forward(self, graph: HeterogeneousGraph) -> dict[str, Tensor]:
        # torch.export/ONNX cannot specialize data-dependent Python validation.
        # Runtime and training calls still validate every graph; deployment export
        # relies on the fixed-shape contract checked by onnx_export.py instead.
        if not torch.compiler.is_compiling():
            graph.validate()
        embeddings = {
            node_type: self.input_projection[node_type](features)
            for node_type, features in graph.node_features.items()
        }
        for layer in self.layers:
            embeddings = layer(embeddings, graph.edge_index)
        return embeddings


class PairCompatibilityHeads(nn.Module):
    """三个共享输入格式、参数独立的两两兼容度预测头。"""

    PAIR_KINDS = ("intent_intent", "intent_post", "post_post")

    def __init__(self, hidden_dim: int = 128, pair_feature_dim: int = 6, dropout: float = 0.1) -> None:
        super().__init__()
        self.hidden_dim = hidden_dim
        self.pair_feature_dim = pair_feature_dim
        input_dim = hidden_dim * 3 + pair_feature_dim
        self.heads = nn.ModuleDict(
            {
                pair_kind: nn.Sequential(
                    nn.Linear(input_dim, 256),
                    nn.GELU(),
                    nn.Dropout(dropout),
                    nn.Linear(256, 64),
                    nn.GELU(),
                    nn.Linear(64, 1),
                )
                for pair_kind in self.PAIR_KINDS
            }
        )

    def forward(
        self,
        left: Tensor,
        right: Tensor,
        pair_features: Tensor,
        pair_kind: str,
    ) -> Tensor:
        if pair_kind not in self.heads:
            raise ValueError(f"unknown pair kind: {pair_kind}")
        if left.shape != right.shape or left.shape[-1] != self.hidden_dim:
            raise ValueError("pair embeddings must have matching hidden dimensions")
        if pair_features.shape[:-1] != left.shape[:-1] or pair_features.shape[-1] != self.pair_feature_dim:
            raise ValueError("pair feature shape does not match embeddings")
        # 和、绝对差与逐维乘积均与输入顺序无关，避免同类型实体调换顺序后分数改变。
        symmetric_features = torch.cat(
            [left + right, torch.abs(left - right), left * right, pair_features], dim=-1
        )
        return self.heads[pair_kind](symmetric_features).squeeze(-1)


class SetAttentionBlock(nn.Module):
    def __init__(self, hidden_dim: int, heads: int, dropout: float) -> None:
        super().__init__()
        self.attention = nn.MultiheadAttention(hidden_dim, heads, dropout=dropout, batch_first=True)
        self.norm1 = nn.LayerNorm(hidden_dim)
        self.norm2 = nn.LayerNorm(hidden_dim)
        self.feed_forward = nn.Sequential(
            nn.Linear(hidden_dim, hidden_dim * 2),
            nn.GELU(),
            nn.Dropout(dropout),
            nn.Linear(hidden_dim * 2, hidden_dim),
        )
        self.dropout = nn.Dropout(dropout)

    def forward(self, values: Tensor, padding_mask: Tensor) -> Tensor:
        attended, _ = self.attention(
            values,
            values,
            values,
            key_padding_mask=padding_mask,
            need_weights=False,
        )
        values = self.norm1(values + self.dropout(attended))
        return self.norm2(values + self.dropout(self.feed_forward(values)))


class CandidateGroupEncoder(nn.Module):
    """无位置编码的 Set Transformer 候选组编码器。"""

    def __init__(
        self,
        hidden_dim: int = 128,
        heads: int = 4,
        scalar_feature_dim: int = 8,
        dropout: float = 0.1,
    ) -> None:
        super().__init__()
        self.hidden_dim = hidden_dim
        self.scalar_feature_dim = scalar_feature_dim
        self.entity_type_embedding = nn.Embedding(2, hidden_dim)
        self.blocks = nn.ModuleList(
            [SetAttentionBlock(hidden_dim, heads, dropout) for _ in range(2)]
        )
        self.pool_seed = nn.Parameter(torch.empty(1, 1, hidden_dim))
        nn.init.normal_(self.pool_seed, std=0.02)
        self.pool_attention = nn.MultiheadAttention(hidden_dim, heads, dropout=dropout, batch_first=True)
        self.scalar_projection = nn.Sequential(
            nn.Linear(scalar_feature_dim, 32),
            nn.GELU(),
            nn.Linear(32, 32),
        )
        self.output = nn.Sequential(
            nn.Linear(hidden_dim + 32, hidden_dim),
            nn.LayerNorm(hidden_dim),
            nn.GELU(),
        )

    def forward(
        self,
        entity_embeddings: Tensor,
        entity_type_ids: Tensor,
        padding_mask: Tensor,
        scalar_features: Tensor,
    ) -> Tensor:
        if entity_embeddings.ndim != 3 or entity_embeddings.shape[-1] != self.hidden_dim:
            raise ValueError("entity_embeddings must be [batch, entities, hidden]")
        if entity_type_ids.shape != entity_embeddings.shape[:2]:
            raise ValueError("entity_type_ids must match the entity axes")
        if padding_mask.shape != entity_embeddings.shape[:2] or padding_mask.dtype != torch.bool:
            raise ValueError("padding_mask must be boolean [batch, entities]")
        if not torch.compiler.is_compiling():
            valid_groups = (~padding_mask).any(dim=1).all()
            if valid_groups.is_cuda:
                torch._assert_async(valid_groups, "candidate groups must contain at least one entity")
            elif not valid_groups:
                raise ValueError("candidate groups must contain at least one entity")
        if scalar_features.shape != (entity_embeddings.shape[0], self.scalar_feature_dim):
            raise ValueError("scalar feature shape mismatch")

        values = entity_embeddings + self.entity_type_embedding(entity_type_ids)
        values = values.masked_fill(padding_mask.unsqueeze(-1), 0.0)
        for block in self.blocks:
            values = block(values, padding_mask)
            values = values.masked_fill(padding_mask.unsqueeze(-1), 0.0)

        seed = self.pool_seed.expand(values.shape[0], -1, -1)
        pooled, _ = self.pool_attention(
            seed,
            values,
            values,
            key_padding_mask=padding_mask,
            need_weights=False,
        )
        scalar_embedding = self.scalar_projection(scalar_features)
        return self.output(torch.cat([pooled.squeeze(1), scalar_embedding], dim=-1))


def masked_logits(logits: Tensor, valid_mask: Tensor, name: str) -> Tensor:
    """将非法动作设为极小值，并阻止整行无合法动作。"""

    if valid_mask.shape != logits.shape or valid_mask.dtype != torch.bool:
        raise ValueError(f"{name} mask must be boolean and match logits")
    if not torch.compiler.is_compiling():
        valid_samples = valid_mask.any(dim=-1).all()
        if valid_samples.is_cuda:
            torch._assert_async(valid_samples, f"{name} has a sample without any valid option")
        elif not valid_samples:
            raise ValueError(f"{name} has a sample without any valid option")
    return logits.masked_fill(~valid_mask, torch.finfo(logits.dtype).min)


@dataclass(frozen=True)
class PolicyOutput:
    action_type_logits: Tensor
    wait_duration_logits: Tensor
    operation_logits: Tensor
    group_pointer_logits: Tensor
    entity_pointer_logits: Tensor
    user_pointer_logits: Tensor
    value: Tensor
    group_operation_logits: Tensor | None = None
    edit_entity_logits: Tensor | None = None
    show_user_logits: Tensor | None = None
    compatibility_logits: Tensor | None = None
    compatibility_targets: Tensor | None = None
    position_logits: Tensor | None = None
    position_targets: Tensor | None = None


class MaskedHierarchicalActorCritic(nn.Module):
    """四类动作与变长参数指针组成的分层 Actor-Critic。"""

    ACTION_TYPES = ("WAIT", "CREATE_GROUP", "EDIT_GROUP", "SHOW_GROUP")
    OPERATIONS = ("ADD", "REMOVE")
    WAIT_MINUTES = (5, 30, 120)

    def __init__(
        self,
        context_dim: int = 128,
        candidate_dim: int = 128,
        model_dim: int = 256,
        *,
        conditional_parameters: bool = False,
    ) -> None:
        super().__init__()
        self.model_dim = model_dim
        self.candidate_dim = candidate_dim
        self.conditional_parameters = conditional_parameters
        self.trunk = nn.Sequential(
            nn.Linear(context_dim, model_dim),
            nn.LayerNorm(model_dim),
            nn.GELU(),
            nn.Linear(model_dim, model_dim),
            nn.GELU(),
        )
        self.action_type_head = nn.Linear(model_dim, len(self.ACTION_TYPES))
        self.wait_duration_head = nn.Linear(model_dim, len(self.WAIT_MINUTES))
        self.operation_head = nn.Linear(model_dim, len(self.OPERATIONS))
        self.value_head = nn.Sequential(nn.Linear(model_dim, 128), nn.GELU(), nn.Linear(128, 1))

        self.group_query = nn.Linear(model_dim, candidate_dim)
        self.entity_query = nn.Linear(model_dim, candidate_dim)
        self.user_query = nn.Linear(model_dim, candidate_dim)
        self.group_key = nn.Linear(candidate_dim, candidate_dim, bias=False)
        self.entity_key = nn.Linear(candidate_dim, candidate_dim, bias=False)
        self.user_key = nn.Linear(candidate_dim, candidate_dim, bias=False)
        if conditional_parameters:
            self.group_operation_head = nn.Sequential(
                nn.Linear(model_dim + candidate_dim, model_dim),
                nn.GELU(),
                nn.Linear(model_dim, len(self.OPERATIONS)),
            )
            self.edit_group_query = nn.Linear(candidate_dim, candidate_dim, bias=False)
            self.edit_entity_key = nn.Linear(candidate_dim, candidate_dim, bias=False)
            self.edit_operation_bias = nn.Parameter(torch.zeros(len(self.OPERATIONS), candidate_dim))
            self.show_group_query = nn.Linear(candidate_dim, candidate_dim, bias=False)
            self.show_user_key = nn.Linear(candidate_dim, candidate_dim, bias=False)

    @staticmethod
    def _pointer_logits(query: Tensor, keys: Tensor, key_layer: nn.Module) -> Tensor:
        transformed_keys = key_layer(keys)
        return torch.einsum("bd,bnd->bn", query, transformed_keys) / sqrt(keys.shape[-1])

    def forward(
        self,
        context: Tensor,
        group_candidates: Tensor,
        entity_candidates: Tensor,
        user_candidates: Tensor,
        *,
        action_mask: Tensor,
        wait_mask: Tensor,
        operation_mask: Tensor,
        group_mask: Tensor,
        entity_mask: Tensor,
        user_mask: Tensor,
    ) -> PolicyOutput:
        state = self.trunk(context)
        action_type_logits = masked_logits(self.action_type_head(state), action_mask, "action")
        wait_duration_logits = masked_logits(self.wait_duration_head(state), wait_mask, "wait")
        operation_logits = masked_logits(self.operation_head(state), operation_mask, "operation")
        group_pointer_logits = masked_logits(
            self._pointer_logits(self.group_query(state), group_candidates, self.group_key),
            group_mask,
            "group pointer",
        )
        entity_pointer_logits = masked_logits(
            self._pointer_logits(self.entity_query(state), entity_candidates, self.entity_key),
            entity_mask,
            "entity pointer",
        )
        user_pointer_logits = masked_logits(
            self._pointer_logits(self.user_query(state), user_candidates, self.user_key),
            user_mask,
            "user pointer",
        )
        group_operation_logits: Tensor | None = None
        edit_entity_logits: Tensor | None = None
        show_user_logits: Tensor | None = None
        if self.conditional_parameters:
            expanded_state = state.unsqueeze(1).expand(-1, group_candidates.shape[1], -1)
            group_operation_logits = self.group_operation_head(
                torch.cat([expanded_state, group_candidates], dim=-1)
            )
            edit_group = self.edit_group_query(group_candidates)
            edit_entity = self.edit_entity_key(entity_candidates)
            edit_entity_logits = torch.einsum("bgd,bed->bge", edit_group, edit_entity)
            operation_bias = torch.einsum(
                "bed,od->boe", edit_entity, self.edit_operation_bias
            )
            edit_entity_logits = (
                edit_entity_logits.unsqueeze(2) + operation_bias.unsqueeze(1)
            ) / sqrt(self.candidate_dim)
            show_user_logits = torch.einsum(
                "bgd,bud->bgu",
                self.show_group_query(group_candidates),
                self.show_user_key(user_candidates),
            ) / sqrt(self.candidate_dim)
        return PolicyOutput(
            action_type_logits=action_type_logits,
            wait_duration_logits=wait_duration_logits,
            operation_logits=operation_logits,
            group_pointer_logits=group_pointer_logits,
            entity_pointer_logits=entity_pointer_logits,
            user_pointer_logits=user_pointer_logits,
            value=self.value_head(state).squeeze(-1),
            group_operation_logits=group_operation_logits,
            edit_entity_logits=edit_entity_logits,
            show_user_logits=show_user_logits,
        )


def masked_mean(values: Tensor, valid_mask: Tensor) -> Tensor:
    if valid_mask.shape != values.shape[:2]:
        raise ValueError("pooling mask shape mismatch")
    weights = valid_mask.to(values.dtype).unsqueeze(-1)
    return (values * weights).sum(dim=1) / weights.sum(dim=1).clamp_min(1.0)


class UniLinkMatchingModel(nn.Module):
    """把图编码、兼容度、候选组编码与 PPO 网络组合成单一可保存模型。"""

    def __init__(
        self,
        input_dims: dict[str, int],
        relations: Iterable[Relation],
        *,
        hidden_dim: int = 128,
        pair_feature_dim: int = 6,
        group_scalar_dim: int = 8,
        policy_scalar_dim: int = 24,
    ) -> None:
        super().__init__()
        self.hidden_dim = hidden_dim
        self.policy_scalar_dim = policy_scalar_dim
        self.graph_encoder = HeterogeneousGraphTransformer(
            input_dims=input_dims,
            relations=relations,
            hidden_dim=hidden_dim,
        )
        self.compatibility = PairCompatibilityHeads(hidden_dim, pair_feature_dim)
        self.group_encoder = CandidateGroupEncoder(hidden_dim, scalar_feature_dim=group_scalar_dim)
        self.context_projection = nn.Sequential(
            nn.Linear(hidden_dim * 3 + policy_scalar_dim, 256),
            nn.LayerNorm(256),
            nn.GELU(),
            nn.Linear(256, hidden_dim),
        )
        self.policy = MaskedHierarchicalActorCritic(hidden_dim, hidden_dim)

    def build_policy_context(
        self,
        target_embedding: Tensor,
        group_candidates: Tensor,
        entity_candidates: Tensor,
        group_mask: Tensor,
        entity_mask: Tensor,
        scalar_features: Tensor,
    ) -> Tensor:
        if scalar_features.shape != (target_embedding.shape[0], self.policy_scalar_dim):
            raise ValueError("policy scalar feature shape mismatch")
        return self.context_projection(
            torch.cat(
                [
                    target_embedding,
                    masked_mean(group_candidates, group_mask),
                    masked_mean(entity_candidates, entity_mask),
                    scalar_features,
                ],
                dim=-1,
            )
        )

