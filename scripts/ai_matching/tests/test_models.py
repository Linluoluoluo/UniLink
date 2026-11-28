from __future__ import annotations

import unittest

import torch

from unilink_matching.graph import HeterogeneousGraph, segment_softmax
from unilink_matching.models import (
    CandidateGroupEncoder,
    HeterogeneousGraphTransformer,
    MaskedHierarchicalActorCritic,
    PairCompatibilityHeads,
)
from unilink_matching.policy import sample_action


class ModelTest(unittest.TestCase):
    def setUp(self) -> None:
        torch.manual_seed(7)

    def test_segment_softmax_normalizes_each_target(self) -> None:
        scores = torch.tensor([[1.0, 0.0], [2.0, 1.0], [4.0, 2.0]])
        segments = torch.tensor([0, 0, 1])
        result = segment_softmax(scores, segments, 2)
        self.assertTrue(torch.allclose(result[:2].sum(dim=0), torch.ones(2)))
        self.assertTrue(torch.allclose(result[2], torch.ones(2)))

    def test_hgt_shapes_and_gradient(self) -> None:
        relation = ("user", "publishes", "intent")
        graph = HeterogeneousGraph(
            node_features={"user": torch.randn(3, 5), "intent": torch.randn(2, 7)},
            edge_index={relation: torch.tensor([[0, 1, 2], [0, 0, 1]], dtype=torch.long)},
        )
        model = HeterogeneousGraphTransformer(
            {"user": 5, "intent": 7}, [relation], hidden_dim=16, heads=4, layers=2, dropout=0.0
        )
        output = model(graph)
        self.assertEqual(output["user"].shape, (3, 16))
        self.assertEqual(output["intent"].shape, (2, 16))
        sum(value.sum() for value in output.values()).backward()
        self.assertIsNotNone(model.input_projection["user"][0].weight.grad)

    def test_pair_compatibility_is_symmetric(self) -> None:
        head = PairCompatibilityHeads(hidden_dim=16, pair_feature_dim=3).eval()
        left = torch.randn(4, 16)
        right = torch.randn(4, 16)
        features = torch.randn(4, 3)
        first = head(left, right, features, "post_post")
        second = head(right, left, features, "post_post")
        self.assertTrue(torch.allclose(first, second, atol=1e-6))

    def test_group_encoder_is_permutation_invariant(self) -> None:
        encoder = CandidateGroupEncoder(hidden_dim=16, heads=4, scalar_feature_dim=4, dropout=0.0).eval()
        entities = torch.randn(1, 3, 16)
        types = torch.tensor([[0, 1, 0]])
        padding = torch.zeros(1, 3, dtype=torch.bool)
        scalars = torch.randn(1, 4)
        permutation = torch.tensor([2, 0, 1])
        original = encoder(entities, types, padding, scalars)
        reordered = encoder(entities[:, permutation], types[:, permutation], padding, scalars)
        self.assertTrue(torch.allclose(original, reordered, atol=1e-5))

    def test_policy_never_selects_masked_action_or_pointer(self) -> None:
        policy = MaskedHierarchicalActorCritic(context_dim=16, candidate_dim=16, model_dim=32).eval()
        output = policy(
            torch.randn(1, 16),
            torch.randn(1, 3, 16),
            torch.randn(1, 4, 16),
            torch.randn(1, 3, 16),
            action_mask=torch.tensor([[False, False, True, False]]),
            wait_mask=torch.tensor([[True, False, False]]),
            operation_mask=torch.tensor([[True, False]]),
            group_mask=torch.tensor([[False, True, False]]),
            entity_mask=torch.tensor([[False, False, True, False]]),
            user_mask=torch.tensor([[True, False, False]]),
        )
        decision = sample_action(output, deterministic=True)[0].action
        self.assertEqual(decision.name, "EDIT_GROUP")
        self.assertEqual(decision.group_index, 1)
        self.assertEqual(decision.entity_index, 2)
        self.assertEqual(decision.operation, 0)


if __name__ == "__main__":
    unittest.main()

