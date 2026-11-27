from __future__ import annotations

import unittest

import torch

from unilink_matching.models import PolicyOutput
from unilink_matching.online_simulator import OnlineSimulatorConfig
from unilink_matching.production_inference import ProductionMatchingPlanner


class ScriptedPolicy(torch.nn.Module):
    """Create one group, add a second entity, then show it."""

    def __init__(self) -> None:
        super().__init__()
        self.calls = 0

    def forward_observation(self, observation):
        self.calls += 1
        graph_input = observation.graph_input
        assert graph_input is not None
        group_count = len(observation.group_ids)
        first_group_size = (
            int((~graph_input.group_entity_padding[0]).sum()) if group_count else 0
        )
        action_type = 1 if group_count == 0 else 2 if first_group_size == 1 else 3

        def logits(size: int, selected: int = 0) -> torch.Tensor:
            value = torch.full((1, size), -20.0)
            value[0, min(selected, size - 1)] = 20.0
            return value

        return PolicyOutput(
            action_type_logits=logits(4, action_type),
            wait_duration_logits=logits(3),
            operation_logits=logits(2),
            group_pointer_logits=logits(observation.group_mask.shape[1]),
            entity_pointer_logits=logits(
                observation.entity_mask.shape[1], 0 if group_count == 0 else 1
            ),
            user_pointer_logits=logits(observation.user_mask.shape[1]),
            value=torch.zeros(1),
        )


class ProductionInferenceTest(unittest.TestCase):
    def test_policy_actions_become_a_valid_production_proposal(self) -> None:
        planner = ProductionMatchingPlanner(
            ScriptedPolicy(),
            OnlineSimulatorConfig(
                seed=7,
                episode_steps=32,
                initial_users_min=2,
                initial_users_max=2,
                maximum_entity_candidates=8,
                maximum_group_candidates=4,
                maximum_user_candidates=8,
                maximum_group_entities=4,
            ),
            device=torch.device("cpu"),
            policy_name="scripted-test",
            checkpoint_update=1,
            checkpoint_sha256="test",
            temperature=0.8,
            top_k=1,
            rollouts=1,
            maximum_actions=3,
        )
        request = {
            "schoolId": "1",
            "requestId": "production-test",
            "now": "2026-11-27T12:00:00",
            "limit": 4,
            "entities": [
                self.entity("INTENT", "1", "11"),
                self.entity("POST", "2", "12"),
            ],
        }

        response = planner.propose(request)

        self.assertEqual(response["policyName"], "scripted-test")
        self.assertEqual(len(response["proposals"]), 1)
        references = {
            (item["entityType"], item["entityId"])
            for item in response["proposals"][0]["members"]
        }
        self.assertEqual(references, {("INTENT", "1"), ("POST", "2")})
        self.assertEqual(
            response["diagnostics"]["actionCounts"],
            {"CREATE_GROUP": 1, "EDIT_GROUP": 1, "SHOW_GROUP": 1},
        )

    def test_identical_snapshot_uses_bounded_inference_cache(self) -> None:
        policy = ScriptedPolicy()
        planner = ProductionMatchingPlanner(
            policy,
            OnlineSimulatorConfig(
                seed=7,
                episode_steps=32,
                initial_users_min=2,
                initial_users_max=2,
                maximum_entity_candidates=8,
                maximum_group_candidates=4,
                maximum_user_candidates=8,
                maximum_group_entities=4,
            ),
            device=torch.device("cpu"),
            policy_name="scripted-test",
            checkpoint_update=1,
            checkpoint_sha256="test",
            temperature=0.8,
            top_k=1,
            rollouts=1,
            maximum_actions=3,
        )
        request = {
            "schoolId": "1",
            "requestId": "stable-snapshot",
            "now": "2026-11-27T12:00:00",
            "limit": 4,
            "entities": [
                self.entity("INTENT", "1", "11"),
                self.entity("POST", "2", "12"),
            ],
        }

        first = planner.propose(request)
        second = planner.propose(request)

        self.assertIs(first, second)
        self.assertEqual(policy.calls, 3)

    def test_group_is_not_proposed_before_show_action(self) -> None:
        planner = ProductionMatchingPlanner(
            ScriptedPolicy(),
            OnlineSimulatorConfig(
                seed=7,
                episode_steps=32,
                initial_users_min=2,
                initial_users_max=2,
                maximum_entity_candidates=8,
                maximum_group_candidates=4,
                maximum_user_candidates=8,
                maximum_group_entities=4,
            ),
            device=torch.device("cpu"),
            policy_name="scripted-test",
            checkpoint_update=1,
            checkpoint_sha256="test",
            temperature=0.8,
            top_k=1,
            rollouts=1,
            maximum_actions=2,
        )
        response = planner.propose(
            {
                "schoolId": "1",
                "requestId": "not-shown-test",
                "now": "2026-11-27T12:00:00",
                "limit": 4,
                "entities": [
                    self.entity("INTENT", "1", "11"),
                    self.entity("POST", "2", "12"),
                ],
            }
        )

        self.assertEqual(response["proposals"], [])
        self.assertEqual(
            response["diagnostics"]["actionCounts"],
            {"CREATE_GROUP": 1, "EDIT_GROUP": 1},
        )

    @staticmethod
    def entity(entity_type: str, entity_id: str, owner_id: str) -> dict[str, object]:
        return {
            "entityType": entity_type,
            "entityId": entity_id,
            "ownerId": owner_id,
            "activityCategory": "sport",
            "activityProject": "羽毛球",
            "timeWindows": [
                {"start": "2026-11-27T18:00:00", "end": "2026-11-27T20:00:00"}
            ],
            "minimumPeople": 2,
            "maximumPeople": 4,
            "deadline": "2026-11-27T17:00:00",
            "organizerWillingness": True,
            "keywords": ["新手", "轻松"],
            "createdAt": "2026-11-27T10:00:00",
        }


if __name__ == "__main__":
    unittest.main()
