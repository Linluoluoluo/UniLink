from __future__ import annotations

import unittest

import torch

from unilink_matching.models import MaskedHierarchicalActorCritic
from unilink_matching.online_model import OnlineGraphMatchingPolicy
from unilink_matching.online_simulator import (
    ConcreteActionDistribution,
    OnlineMatchingSimulator,
    OnlineSimulatorConfig,
    policy_forward,
)
from unilink_matching.online_training import OnlinePpoTrainer, OnlineTrainerConfig


class OnlineSimulatorTest(unittest.TestCase):
    def setUp(self) -> None:
        torch.manual_seed(23)

    @staticmethod
    def simulator_config(**overrides):
        values = {
            "seed": 23,
            "episode_steps": 96,
            "initial_users_min": 4,
            "initial_users_max": 6,
            "maximum_entity_candidates": 12,
            "maximum_group_candidates": 6,
            "maximum_user_candidates": 12,
        }
        values.update(overrides)
        return OnlineSimulatorConfig(**values)

    def test_concrete_distribution_contains_only_legal_actions(self) -> None:
        environment = OnlineMatchingSimulator(self.simulator_config())
        observation = environment.reset()
        policy = MaskedHierarchicalActorCritic(context_dim=128, candidate_dim=128, model_dim=64)
        output = policy_forward(policy, observation)
        distribution = ConcreteActionDistribution(output, observation)
        probabilities = distribution.probabilities()
        self.assertTrue(torch.allclose(probabilities.sum(), torch.tensor(1.0), atol=1e-6))
        flat_entropy = -(probabilities * probabilities.clamp_min(1e-12).log()).sum()
        self.assertTrue(torch.allclose(distribution.entropy(), flat_entropy, atol=1e-5))
        for _ in range(12):
            _, action, _, _ = distribution.sample()
            self.assertIn(action.signature(), {candidate.signature() for candidate in observation.actions})

    def test_population_changes_with_stochastic_arrivals_and_departures(self) -> None:
        environment = OnlineMatchingSimulator(
            self.simulator_config(
                initial_users_min=2,
                initial_users_max=2,
                arrival_rate_per_hour_min=18.0,
                arrival_rate_per_hour_max=18.0,
                maximum_active_users=60,
                episode_steps=160,
            )
        )
        observation = environment.reset()
        counts = [environment.active_user_count]
        for _ in range(4):
            wait = next(
                action
                for action in observation.actions
                if action.name == "WAIT" and action.wait_duration_index == 1
            )
            observation, _, _, _ = environment.step(wait)
            counts.append(environment.active_user_count)
        self.assertGreater(max(counts), min(counts))
        self.assertGreater(environment.metrics.as_dict().get("arrivals", 0), 2)

    def test_hidden_behavior_is_not_part_of_policy_observation(self) -> None:
        environment = OnlineMatchingSimulator(self.simulator_config())
        observation = environment.reset()
        exposed_names = set(observation.__dict__)
        self.assertNotIn("base_acceptance_probability", exposed_names)
        self.assertNotIn("patience_steps", exposed_names)
        self.assertNotIn("merge_acceptance_probability", exposed_names)
        self.assertTrue(any(user.base_acceptance_probability > 0 for user in environment.users.values()))

    def test_delayed_probabilistic_response_is_processed(self) -> None:
        environment = OnlineMatchingSimulator(self.simulator_config(initial_users_min=6, initial_users_max=6))
        observation = environment.reset()
        create = next(action for action in observation.actions if action.name == "CREATE_GROUP")
        observation, _, _, _ = environment.step(create)
        edit = next(
            action
            for action in observation.actions
            if action.name == "EDIT_GROUP" and action.operation_index == 0
        )
        observation, _, _, _ = environment.step(edit)
        show = next(action for action in observation.actions if action.name == "SHOW_GROUP")
        target = environment.users[show.user_id]
        target.ignore_probability = 1.0
        target.response_delay_steps = 1
        environment.step(show)
        self.assertGreaterEqual(environment.metrics.as_dict().get("ignoredResponses", 0), 1)

    def test_online_ppo_smoke_update_changes_parameters(self) -> None:
        environment = OnlineMatchingSimulator(self.simulator_config(episode_steps=64))
        policy = MaskedHierarchicalActorCritic(context_dim=128, candidate_dim=128, model_dim=64)
        before = policy.action_type_head.weight.detach().clone()
        trainer = OnlinePpoTrainer(
            policy,
            environment,
            OnlineTrainerConfig(
                updates=1,
                rollout_steps=8,
                epochs_per_update=1,
                minibatch_size=8,
                learning_rate=1e-3,
            ),
        )
        history = trainer.train()
        after = policy.action_type_head.weight.detach()
        self.assertEqual(len(history), 1)
        self.assertTrue(torch.isfinite(torch.tensor(history[0]["loss"])))
        self.assertFalse(torch.allclose(before, after))

    def test_graph_online_ppo_updates_hgt_compatibility_and_set_transformer(self) -> None:
        environment = OnlineMatchingSimulator(self.simulator_config(episode_steps=48))
        policy = OnlineGraphMatchingPolicy(input_dim=128, hidden_dim=128)
        before = {
            "hgt": policy.graph_encoder.input_projection["user"][0].weight.detach().clone(),
            "compatibility": policy.compatibility.heads["intent_post"][0].weight.detach().clone(),
            "set": policy.group_encoder.output[0].weight.detach().clone(),
        }
        trainer = OnlinePpoTrainer(
            policy,
            environment,
            OnlineTrainerConfig(
                updates=1,
                rollout_steps=6,
                epochs_per_update=1,
                minibatch_size=6,
                learning_rate=1e-3,
            ),
        )
        history = trainer.train()
        self.assertTrue(torch.isfinite(torch.tensor(history[0]["compatibilityLoss"])))
        self.assertFalse(
            torch.allclose(before["hgt"], policy.graph_encoder.input_projection["user"][0].weight)
        )
        self.assertFalse(
            torch.allclose(
                before["compatibility"], policy.compatibility.heads["intent_post"][0].weight
            )
        )
        self.assertFalse(torch.allclose(before["set"], policy.group_encoder.output[0].weight))

    def test_candidate_group_potential_rewards_distinct_viable_groups_only(self) -> None:
        environment = OnlineMatchingSimulator(
            self.simulator_config(initial_users_min=6, initial_users_max=6)
        )
        environment.reset()
        entity_ids = list(environment.entities)[:4]
        first, _ = environment.core.create_group(entity_ids[0])
        environment.core.edit_group(
            first.group_id,
            "ADD",
            entity_ids[1],
            expected_version=first.version,
        )
        one_group = environment._candidate_group_potential()

        second, _ = environment.core.create_group(entity_ids[2])
        environment.core.edit_group(
            second.group_id,
            "ADD",
            entity_ids[3],
            expected_version=second.version,
        )
        two_groups = environment._candidate_group_potential()
        self.assertEqual(one_group.viable_group_count, 1)
        self.assertEqual(two_groups.viable_group_count, 2)
        self.assertGreater(two_groups.diversity_score, 0.0)
        self.assertGreater(two_groups.total, one_group.total)

        duplicate, _ = environment.core.create_group(entity_ids[0])
        environment.core.edit_group(
            duplicate.group_id,
            "ADD",
            entity_ids[1],
            expected_version=duplicate.version,
        )
        duplicated = environment._candidate_group_potential()
        self.assertEqual(duplicated.viable_group_count, 2)
        self.assertAlmostEqual(duplicated.total, two_groups.total)

    def test_editing_singleton_into_viable_group_emits_shaping_reward(self) -> None:
        environment = OnlineMatchingSimulator(
            self.simulator_config(initial_users_min=6, initial_users_max=6)
        )
        observation = environment.reset()
        create = next(action for action in observation.actions if action.name == "CREATE_GROUP")
        observation, _, _, _ = environment.step(create)
        edit = next(
            action
            for action in observation.actions
            if action.name == "EDIT_GROUP" and action.operation_index == 0
        )
        _, _, _, info = environment.step(edit)
        self.assertGreater(info["candidateGroupReward"], 0.0)
        self.assertGreaterEqual(info["candidateGroupPotentialAfterAction"]["viableGroupCount"], 1)


if __name__ == "__main__":
    unittest.main()
