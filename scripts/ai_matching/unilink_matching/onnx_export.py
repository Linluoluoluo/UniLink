"""把在线图策略导出成 Java ONNX Runtime 可加载的固定张量图。"""

from __future__ import annotations

from collections.abc import Sequence
from pathlib import Path
from typing import Any

import torch
from torch import Tensor, nn

from .graph import HeterogeneousGraph, relation_key
from .online_model import ONLINE_NODE_TYPES, ONLINE_RELATIONS, OnlineGraphInput, OnlineGraphMatchingPolicy


EMBEDDING_DIM = 128
MAXIMUM_ENTITIES = 32
MAXIMUM_GROUPS = 10
MAXIMUM_USERS = 24
MAXIMUM_GROUP_ENTITIES = 10
MAXIMUM_NODES = {
    "user": 33,
    "intent": 33,
    "post": 33,
    "activity": 33,
    "keyword": 161,
}
MAXIMUM_RELATION_EDGES = {
    relation: (160 if relation[0] == "keyword" or relation[2] == "keyword" else 32)
    for relation in ONLINE_RELATIONS
}

NODE_INPUT_NAMES = tuple(f"node_{name}" for name in ONLINE_NODE_TYPES)
EDGE_INPUT_NAMES = tuple(f"edge_{relation_key(relation)}" for relation in ONLINE_RELATIONS)
STATE_INPUT_NAMES = (
    "candidate_entity_types",
    "candidate_entity_indices",
    "candidate_user_indices",
    "focus_entity_type",
    "focus_entity_index",
    "group_entity_types",
    "group_entity_indices",
    "group_entity_padding",
    "group_scalar_features",
    "pair_features",
    "policy_scalar_features",
    "action_mask",
    "wait_mask",
    "operation_mask",
    "group_mask",
    "entity_mask",
    "user_mask",
)
INPUT_NAMES = (*NODE_INPUT_NAMES, *EDGE_INPUT_NAMES, *STATE_INPUT_NAMES)
OUTPUT_NAMES = (
    "action_type_logits",
    "wait_duration_logits",
    "operation_logits",
    "group_pointer_logits",
    "entity_pointer_logits",
    "user_pointer_logits",
    "value",
    "group_operation_logits",
    "edit_entity_logits",
    "show_user_logits",
    "compatibility_logits",
)


class OnnxOnlinePolicy(nn.Module):
    """仅接受 Tensor 的部署包装层；固定 padding 让 Java 无需构造动态 ONNX 图。"""

    def __init__(self, policy: OnlineGraphMatchingPolicy) -> None:
        super().__init__()
        self.policy = policy.eval()
        self.node_types = policy.node_types
        self.relations = policy.relations
        self.input_names = (
            *(f"node_{node_type}" for node_type in self.node_types),
            *(f"edge_{relation_key(relation)}" for relation in self.relations),
            *STATE_INPUT_NAMES,
        )

    def position_pairs(self, values: dict[str, Tensor]):
        return None

    def forward(self, *values: Tensor) -> tuple[Tensor, ...]:
        if len(values) != len(self.input_names):
            raise ValueError(f"expected {len(self.input_names)} ONNX inputs, received {len(values)}")
        by_name = dict(zip(self.input_names, values))
        graph = HeterogeneousGraph(
            node_features={
                node_type: by_name[f"node_{node_type}"] for node_type in self.node_types
            },
            edge_index={
                relation: by_name[f"edge_{relation_key(relation)}"]
                for relation in self.relations
            },
        )
        pair_features = by_name["pair_features"]
        graph_input = OnlineGraphInput(
            graph=graph,
            candidate_entity_types=by_name["candidate_entity_types"],
            candidate_entity_indices=by_name["candidate_entity_indices"],
            candidate_user_indices=by_name["candidate_user_indices"],
            focus_entity_type=by_name["focus_entity_type"],
            focus_entity_index=by_name["focus_entity_index"],
            group_entity_types=by_name["group_entity_types"],
            group_entity_indices=by_name["group_entity_indices"],
            group_entity_padding=by_name["group_entity_padding"],
            group_scalar_features=by_name["group_scalar_features"],
            pair_features=pair_features,
            pair_targets=torch.zeros_like(pair_features[..., 0]),
            policy_scalar_features=by_name["policy_scalar_features"],
            position_pairs=self.position_pairs(by_name),
        )
        output = self.policy._forward_batched(
            graph_input,
            action_mask=by_name["action_mask"],
            wait_mask=by_name["wait_mask"],
            operation_mask=by_name["operation_mask"],
            group_mask=by_name["group_mask"],
            entity_mask=by_name["entity_mask"],
            user_mask=by_name["user_mask"],
        )
        if (
            output.group_operation_logits is None
            or output.edit_entity_logits is None
            or output.show_user_logits is None
            or output.compatibility_logits is None
        ):
            raise ValueError("online graph policy must expose conditional action logits")
        outputs = (
            output.action_type_logits,
            output.wait_duration_logits,
            output.operation_logits,
            output.group_pointer_logits,
            output.entity_pointer_logits,
            output.user_pointer_logits,
            output.value,
            output.group_operation_logits,
            output.edit_entity_logits,
            output.show_user_logits,
            output.compatibility_logits,
        )
        return outputs if output.position_logits is None else (*outputs, output.position_logits)


def example_inputs(entities=MAXIMUM_ENTITIES, users=MAXIMUM_USERS) -> tuple[Tensor, ...]:
    nodes = tuple(
        torch.zeros(MAXIMUM_NODES[node_type], EMBEDDING_DIM, dtype=torch.float32)
        for node_type in ONLINE_NODE_TYPES
    )
    edges = tuple(
        torch.zeros(2, MAXIMUM_RELATION_EDGES[relation], dtype=torch.long)
        for relation in ONLINE_RELATIONS
    )
    candidate_entity_types = torch.full((1, entities), -1, dtype=torch.long)
    candidate_entity_indices = torch.zeros(1, entities, dtype=torch.long)
    candidate_user_indices = torch.zeros(1, users, dtype=torch.long)
    focus_entity_type = torch.full((1,), -1, dtype=torch.long)
    focus_entity_index = torch.zeros(1, dtype=torch.long)
    group_entity_types = torch.full(
        (1, MAXIMUM_GROUPS, MAXIMUM_GROUP_ENTITIES), -1, dtype=torch.long
    )
    group_entity_indices = torch.zeros_like(group_entity_types)
    group_entity_padding = torch.ones_like(group_entity_types, dtype=torch.bool)
    group_scalar_features = torch.zeros(1, MAXIMUM_GROUPS, 8, dtype=torch.float32)
    pair_features = torch.zeros(1, entities, 6, dtype=torch.float32)
    policy_scalar_features = torch.zeros(1, 24, dtype=torch.float32)
    action_mask = torch.tensor([[True, False, False, False]], dtype=torch.bool)
    wait_mask = torch.ones(1, 3, dtype=torch.bool)
    operation_mask = torch.ones(1, 2, dtype=torch.bool)
    group_mask = torch.zeros(1, MAXIMUM_GROUPS, dtype=torch.bool)
    entity_mask = torch.zeros(1, entities, dtype=torch.bool)
    user_mask = torch.zeros(1, users, dtype=torch.bool)
    group_mask[0, 0] = True
    entity_mask[0, 0] = True
    user_mask[0, 0] = True
    state = (
        candidate_entity_types,
        candidate_entity_indices,
        candidate_user_indices,
        focus_entity_type,
        focus_entity_index,
        group_entity_types,
        group_entity_indices,
        group_entity_padding,
        group_scalar_features,
        pair_features,
        policy_scalar_features,
        action_mask,
        wait_mask,
        operation_mask,
        group_mask,
        entity_mask,
        user_mask,
    )
    return (*nodes, *edges, *state)


def randomized_inputs(seed: int = 20261128) -> tuple[Tensor, ...]:
    """构造含真实边、两类实体与候选组的固定图，用于防止零输入掩盖导出误差。"""

    generator = torch.Generator().manual_seed(seed)
    values = {name: value.clone() for name, value in zip(INPUT_NAMES, example_inputs())}
    for node_type in ONLINE_NODE_TYPES:
        node = values[f"node_{node_type}"]
        node.copy_(torch.randn(node.shape, generator=generator) * 0.15)
    edge_pattern = torch.tensor([[1, 2, 1, 2], [1, 2, 2, 1]], dtype=torch.long)
    for relation in ONLINE_RELATIONS:
        values[f"edge_{relation_key(relation)}"][:, :4] = edge_pattern

    values["candidate_entity_types"][0, :4] = torch.tensor([0, 1, 0, 1])
    values["candidate_entity_indices"][0, :4] = torch.tensor([1, 1, 2, 2])
    values["candidate_user_indices"][0, :4] = torch.tensor([1, 2, 3, 4])
    values["focus_entity_type"][0] = 0
    values["focus_entity_index"][0] = 1
    values["group_entity_types"][0, 0, :2] = torch.tensor([0, 1])
    values["group_entity_indices"][0, 0, :2] = torch.tensor([1, 1])
    values["group_entity_padding"][0, 0, :2] = False
    values["group_entity_types"][0, 1, :2] = torch.tensor([0, 0])
    values["group_entity_indices"][0, 1, :2] = torch.tensor([1, 2])
    values["group_entity_padding"][0, 1, :2] = False
    values["group_scalar_features"].copy_(
        torch.rand(values["group_scalar_features"].shape, generator=generator)
    )
    values["pair_features"].copy_(
        torch.rand(values["pair_features"].shape, generator=generator)
    )
    values["policy_scalar_features"].copy_(
        torch.rand(values["policy_scalar_features"].shape, generator=generator)
    )
    values["action_mask"].fill_(True)
    values["wait_mask"].fill_(True)
    values["operation_mask"].fill_(True)
    values["group_mask"].fill_(False)
    values["group_mask"][0, :2] = True
    values["entity_mask"].fill_(False)
    values["entity_mask"][0, :4] = True
    values["user_mask"].fill_(False)
    values["user_mask"][0, :4] = True
    return tuple(values[name] for name in INPUT_NAMES)


def load_policy(checkpoint_path: Path) -> tuple[OnnxOnlinePolicy, dict[str, Any]]:
    checkpoint = torch.load(checkpoint_path, map_location="cpu", weights_only=False)
    if checkpoint.get("modelType") != OnlineGraphMatchingPolicy.MODEL_TYPE:
        raise ValueError("ONNX export requires an online HGT checkpoint")
    config = checkpoint["simulatorConfig"]
    expected = {
        "embedding_dim": EMBEDDING_DIM,
        "maximum_entity_candidates": MAXIMUM_ENTITIES,
        "maximum_group_candidates": MAXIMUM_GROUPS,
        "maximum_user_candidates": MAXIMUM_USERS,
        "maximum_group_entities": MAXIMUM_GROUP_ENTITIES,
    }
    for name, value in expected.items():
        if int(config[name]) != value:
            raise ValueError(f"checkpoint {name}={config[name]} does not match ONNX contract {value}")
    policy = OnlineGraphMatchingPolicy(input_dim=EMBEDDING_DIM)
    policy.load_state_dict(checkpoint["policyStateDict"])
    return OnnxOnlinePolicy(policy), checkpoint


def export_checkpoint(checkpoint_path: Path, output_path: Path) -> Path:
    wrapper, checkpoint = load_policy(checkpoint_path)
    output_path.parent.mkdir(parents=True, exist_ok=True)
    inputs = example_inputs()
    fastpath_enabled = torch.backends.mha.get_fastpath_enabled()
    torch.backends.mha.set_fastpath_enabled(False)
    try:
        with torch.inference_mode():
            torch.onnx.export(
                wrapper,
                inputs,
                output_path,
                input_names=list(INPUT_NAMES),
                output_names=list(OUTPUT_NAMES),
                opset_version=18,
                do_constant_folding=True,
                dynamo=True,
                external_data=False,
            )
    finally:
        torch.backends.mha.set_fastpath_enabled(fastpath_enabled)
    import onnx

    metadata = checkpoint.get("runMetadata", {})
    update = int(metadata.get("bestUpdate") or len(checkpoint.get("history", [])))
    exported = onnx.load(output_path)
    onnx.helper.set_model_props(
        exported,
        {
            "unilink.modelType": OnlineGraphMatchingPolicy.MODEL_TYPE,
            "unilink.policyName": f"hgt-ppo-onnx-u{update}",
            "unilink.embeddingDimension": str(EMBEDDING_DIM),
            "unilink.maximumEntities": str(MAXIMUM_ENTITIES),
            "unilink.maximumGroups": str(MAXIMUM_GROUPS),
            "unilink.maximumUsers": str(MAXIMUM_USERS),
            "unilink.maximumGroupEntities": str(MAXIMUM_GROUP_ENTITIES),
            "unilink.decodeTemperature": "0.8",
            "unilink.decodeTopK": "2",
            "unilink.rollouts": "2",
            "unilink.maximumActions": "48",
        },
    )
    onnx.save(exported, output_path)
    return output_path


def compare_outputs(
    expected: Sequence[Tensor], actual: Sequence[Any], *, absolute_tolerance: float = 1e-4
) -> float:
    if len(expected) != len(actual):
        raise AssertionError("ONNX output count does not match PyTorch")
    maximum_difference = 0.0
    for torch_value, onnx_value in zip(expected, actual):
        difference = torch.from_numpy(onnx_value) - torch_value.detach().cpu()
        maximum_difference = max(maximum_difference, float(difference.abs().max().item()))
    if maximum_difference > absolute_tolerance:
        raise AssertionError(
            f"ONNX numerical difference {maximum_difference:.6g} exceeds {absolute_tolerance}"
        )
    return maximum_difference
