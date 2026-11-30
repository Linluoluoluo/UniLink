"""Export and verify the trained recruitment policy for native Java ONNX Runtime."""

from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path

import onnx
import onnxruntime
import torch

from unilink_matching.graph import relation_key
from unilink_matching.online_model import PositionPairs
from unilink_matching.onnx_export import (
    INPUT_NAMES, OUTPUT_NAMES, STATE_INPUT_NAMES, OnnxOnlinePolicy, compare_outputs, example_inputs,
)
from unilink_matching.team_domain import TEAM_NODE_TYPES, TEAM_RELATIONS, TeamGraphMatchingPolicy, TeamSimulatorConfig, team_catalog
from unilink_matching.team_simulator import TeamMatchingSimulator

NODES = {"user": 65, "intent": 65, "post": 65, "activity": 129, "keyword": 1,
         "position": 257, "skill": 65, "track": 65}
EDGES = {
    relation: (1 if "keyword" in relation else 320 if {"position", "skill"}.intersection(relation) else 128)
    for relation in TEAM_RELATIONS
}
POSITION_INPUTS = ("position_intent_indices", "position_indices", "position_features")
PAIR_COUNT = 256


class OnnxTeamPolicy(OnnxOnlinePolicy):
    def __init__(self, policy):
        super().__init__(policy)
        self.input_names = (*self.input_names, *POSITION_INPUTS)

    def position_pairs(self, values):
        return PositionPairs(
            values["position_intent_indices"], values["position_indices"], values["position_features"],
            torch.zeros_like(values["position_features"][:, 0]), (),
        )


def padded_inputs(wrapper, observation=None):
    state = dict(zip(INPUT_NAMES, example_inputs(64, 48)))
    values = {f"node_{node}": torch.zeros(count, 128) for node, count in NODES.items()}
    values.update({f"edge_{relation_key(relation)}": torch.zeros(2, count, dtype=torch.long)
                   for relation, count in EDGES.items()})
    values.update({name: state[name] for name in STATE_INPUT_NAMES})
    values.update(position_intent_indices=torch.zeros(PAIR_COUNT, dtype=torch.long),
                  position_indices=torch.zeros(PAIR_COUNT, dtype=torch.long),
                  position_features=torch.zeros(PAIR_COUNT, 8))
    if observation is not None:
        graph = wrapper.policy._single_as_batch(observation.graph_input)
        for node, features in graph.graph.node_features.items():
            values[f"node_{node}"][1:1 + len(features)] = features
        for relation, indices in graph.graph.edge_index.items():
            values[f"edge_{relation_key(relation)}"][:, :indices.shape[1]] = indices + 1
        for name in STATE_INPUT_NAMES:
            source = getattr(graph, name, None)
            if source is None:
                source = getattr(observation, name)
            if name.endswith("_indices") or name == "focus_entity_index":
                source = source + 1
            values[name] = source
        pairs = graph.position_pairs
        count = len(pairs.intent_indices)
        values["position_intent_indices"][:count] = pairs.intent_indices + 1
        values["position_indices"][:count] = pairs.position_indices + 1
        values["position_features"][:count] = pairs.features
    return tuple(values[name] for name in wrapper.input_names)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--checkpoint", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    torch.set_num_threads(1)
    checkpoint = torch.load(args.checkpoint, map_location="cpu", weights_only=False)
    config = TeamSimulatorConfig(**checkpoint["simulatorConfig"])
    if checkpoint["modelType"] != TeamGraphMatchingPolicy.MODEL_TYPE or (
        config.embedding_dim, config.maximum_entity_candidates, config.maximum_group_candidates,
        config.maximum_user_candidates, config.maximum_group_entities,
    ) != (128, 64, 10, 48, 10):
        raise ValueError("checkpoint differs from the dense team deployment contract")
    policy = TeamGraphMatchingPolicy()
    policy.load_state_dict(checkpoint["policyStateDict"])
    wrapper = OnnxTeamPolicy(policy)
    torch.backends.mha.set_fastpath_enabled(False)
    env = TeamMatchingSimulator(TeamSimulatorConfig(episode_steps=8).with_dense_training().with_active_users(24))
    obs = env.reset(seed=19)
    group, _ = env.core.create_group(obs.entity_ids[0])
    added = next(entity for entity in obs.entity_ids if env._can_add(group.group_id, entity))
    env.core.edit_group(group.group_id, "ADD", added, expected_version=group.version)
    sample = padded_inputs(wrapper, env.observe())
    output = args.output.resolve()
    output.parent.mkdir(parents=True, exist_ok=True)
    with torch.inference_mode():
        torch.onnx.export(wrapper, sample, output, input_names=list(wrapper.input_names),
                          output_names=[*OUTPUT_NAMES, "position_logits"], opset_version=18,
                          dynamo=True, external_data=False)
    update = checkpoint["runMetadata"]["bestUpdate"]
    exported = onnx.load(output)
    onnx.helper.set_model_props(exported, {
        "unilink.modelType": TeamGraphMatchingPolicy.MODEL_TYPE,
        "unilink.policyName": f"team-hgt-ppo-onnx-u{update}",
        "unilink.decodeTemperature": "0.8", "unilink.decodeTopK": "2",
        "unilink.checkpointSha256": hashlib.sha256(args.checkpoint.read_bytes()).hexdigest(),
    })
    onnx.save(exported, output)
    options = onnxruntime.SessionOptions()
    options.intra_op_num_threads = 1
    session = onnxruntime.InferenceSession(str(output), options, providers=["CPUExecutionProvider"])
    differences = []
    for inputs in (sample, padded_inputs(wrapper)):
        with torch.inference_mode():
            expected = wrapper(*inputs)
        actual = session.run(None, {name: tensor.numpy() for name, tensor in zip(wrapper.input_names, inputs)})
        if not all(torch.isfinite(torch.from_numpy(value)).all().item() for value in actual):
            raise AssertionError("team ONNX returned a non-finite logit")
        differences.append(compare_outputs(expected, actual))
    print(f"{output} | update={update} | maxAbsDiff={max(differences):.6g}", flush=True)
    catalog = [[topic.id, topic.category, topic.name, topic.task == "research"] for topic in team_catalog()]
    output.with_name("team-matching-topics.json").write_text(
        json.dumps(catalog, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )


if __name__ == "__main__":
    main()
