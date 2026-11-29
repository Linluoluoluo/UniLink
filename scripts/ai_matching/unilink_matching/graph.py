"""异构图数据结构和无需第三方 scatter 库的分段 softmax。"""

from __future__ import annotations

from dataclasses import dataclass, field
import torch
from torch import Tensor

Relation = tuple[str, str, str]


@dataclass(frozen=True)
class HeterogeneousGraph:
    """HGT 的最小批数据结构。

    node_features 中每类节点可以有不同输入维度；edge_index 的每个值均为
    ``[2, edge_count]``，第一行为源节点下标、第二行为目标节点下标。
    """

    node_features: dict[str, Tensor]
    edge_index: dict[Relation, Tensor]
    _validated: bool = field(default=False, repr=False, init=False)

    def to(self, device: torch.device | str) -> "HeterogeneousGraph":
        # Validate while indexes are still on CPU so bounds checks do not synchronize CUDA.
        device = torch.device(device)
        if device.type == "cuda":
            self.validate()
        moved = HeterogeneousGraph(
            node_features={name: value.to(device, non_blocking=True) for name, value in self.node_features.items()},
            edge_index={relation: value.to(device, non_blocking=True) for relation, value in self.edge_index.items()},
        )
        if device.type == "cuda":
            object.__setattr__(moved, "_validated", True)
        return moved

    def validate(self) -> None:
        if self._validated:
            return
        for node_type, features in self.node_features.items():
            if features.ndim != 2:
                raise ValueError(f"{node_type} features must be [nodes, features]")
        for relation, indexes in self.edge_index.items():
            source_type, _, target_type = relation
            if source_type not in self.node_features or target_type not in self.node_features:
                raise ValueError(f"unknown node type in relation {relation}")
            if indexes.ndim != 2 or indexes.shape[0] != 2:
                raise ValueError(f"edge index for {relation} must be [2, edges]")
            if indexes.dtype != torch.long:
                raise ValueError(f"edge index for {relation} must use torch.long")
            if indexes.numel() == 0:
                continue
            if int(indexes[0].min()) < 0 or int(indexes[0].max()) >= self.node_features[source_type].shape[0]:
                raise ValueError(f"source index out of range for {relation}")
            if int(indexes[1].min()) < 0 or int(indexes[1].max()) >= self.node_features[target_type].shape[0]:
                raise ValueError(f"target index out of range for {relation}")


def relation_key(relation: Relation) -> str:
    """把关系三元组转换成可用于 ``ModuleDict`` 的稳定键。"""

    return "___".join(relation)


def segment_softmax(scores: Tensor, segment_ids: Tensor, segment_count: int) -> Tensor:
    """对每个目标节点的所有入边分别做稳定 softmax。

    ``scores`` 为 ``[edges, heads]``。该实现只依赖 PyTorch 自带的
    ``scatter_reduce_`` 和 ``index_add_``，避免额外引入 torch-scatter。
    """

    if scores.ndim != 2:
        raise ValueError("scores must be [edges, heads]")
    if segment_ids.ndim != 1 or segment_ids.shape[0] != scores.shape[0]:
        raise ValueError("segment_ids must contain one item per edge")
    if scores.shape[0] == 0:
        return scores

    expanded_ids = segment_ids[:, None].expand(-1, scores.shape[1])
    maximum = torch.full(
        (segment_count, scores.shape[1]),
        -torch.inf,
        dtype=scores.dtype,
        device=scores.device,
    )
    maximum.scatter_reduce_(0, expanded_ids, scores, reduce="amax", include_self=True)
    exponentials = torch.exp(scores - maximum[segment_ids])
    denominator = torch.zeros_like(maximum)
    denominator.index_add_(0, segment_ids, exponentials)
    return exponentials / denominator[segment_ids].clamp_min(torch.finfo(scores.dtype).eps)

