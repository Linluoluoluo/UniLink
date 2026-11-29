from __future__ import annotations

import tempfile
import unittest
from pathlib import Path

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

    def test_seeded_temperature_top_k_decoding_is_reproducible_and_legal(self) -> None:
        environment = OnlineMatchingSimulator(self.simulator_config())
        observation = environment.reset()
        policy = MaskedHierarchicalActorCritic(context_dim=128, candidate_dim=128, model_dim=64)
        output = policy_forward(policy, observation)
        distribution = ConcreteActionDistribution(output, observation)
        left_generator = torch.Generator().manual_seed(771)
        right_generator = torch.Generator().manual_seed(771)
        left = [
            distribution.sample(
                temperature=0.8, top_k=2, generator=left_generator
            )[1].signature()
            for _ in range(20)
        ]
        right = [
            distribution.sample(
                temperature=0.8, top_k=2, generator=right_generator
            )[1].signature()
            for _ in range(20)
        ]
        legal = {candidate.signature() for candidate in observation.actions}
        self.assertEqual(left, right)
        self.assertTrue(all(action in legal for action in left))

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

    def test_checkpoint_recovers_history_with_new_learning_rate(self) -> None:
        config = self.simulator_config(episode_steps=8, build_graph_observations=False)
        original = OnlinePpoTrainer(
            MaskedHierarchicalActorCritic(context_dim=128, candidate_dim=128, model_dim=64),
            OnlineMatchingSimulator(config),
            OnlineTrainerConfig(updates=1, rollout_steps=2, epochs_per_update=1, minibatch_size=2),
        )
        history = original.train()
        resumed = OnlinePpoTrainer(
            MaskedHierarchicalActorCritic(context_dim=128, candidate_dim=128, model_dim=64),
            OnlineMatchingSimulator(config),
            OnlineTrainerConfig(updates=1, initial_update=1, total_schedule_updates=2, learning_rate=1e-4),
        )
        with tempfile.TemporaryDirectory() as directory:
            checkpoint = Path(directory) / "latest.pt"
            original.save_checkpoint(checkpoint)
            resumed.load_checkpoint(checkpoint)
            self.assertEqual([checkpoint], list(checkpoint.parent.iterdir()))
        self.assertEqual(history, resumed.history)
        self.assertEqual(1e-4, resumed.optimizer.param_groups[0]["lr"])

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

    def test_batched_graph_forward_matches_individual_graphs(self) -> None:
        first_environment = OnlineMatchingSimulator(self.simulator_config(seed=41))
        second_environment = OnlineMatchingSimulator(self.simulator_config(seed=43))
        observations = [first_environment.reset(), second_environment.reset()]
        policy = OnlineGraphMatchingPolicy(input_dim=128, hidden_dim=128).eval()
        with torch.inference_mode():
            individual = [policy.forward_observation(item) for item in observations]
            batched = policy.forward_observations(observations)
        for index, expected in enumerate(individual):
            for field_name in (
                "action_type_logits",
                "wait_duration_logits",
                "operation_logits",
                "group_pointer_logits",
                "entity_pointer_logits",
                "user_pointer_logits",
                "value",
                "compatibility_logits",
            ):
                expected_value = getattr(expected, field_name)
                actual_value = getattr(batched, field_name)
                self.assertTrue(
                    torch.allclose(expected_value, actual_value[index : index + 1], atol=2e-5),
                    field_name,
                )

    def test_entropy_coefficient_anneals_to_configured_final_value(self) -> None:
        environment = OnlineMatchingSimulator(
            self.simulator_config(episode_steps=32, build_graph_observations=False)
        )
        policy = MaskedHierarchicalActorCritic(context_dim=128, candidate_dim=128, model_dim=64)
        trainer = OnlinePpoTrainer(
            policy,
            environment,
            OnlineTrainerConfig(
                updates=3,
                rollout_steps=4,
                epochs_per_update=1,
                minibatch_size=4,
                entropy_coefficient=0.01,
                entropy_coefficient_final=0.001,
            ),
        )
        history = trainer.train()
        self.assertAlmostEqual(history[0]["entropyCoefficient"], 0.01)
        self.assertAlmostEqual(history[1]["entropyCoefficient"], 0.0055)
        self.assertAlmostEqual(history[2]["entropyCoefficient"], 0.001)

    def test_fixed_seed_heldout_evaluation_is_reproducible(self) -> None:
        environment = OnlineMatchingSimulator(
            self.simulator_config(episode_steps=20, build_graph_observations=False)
        )
        policy = MaskedHierarchicalActorCritic(context_dim=128, candidate_dim=128, model_dim=64)
        trainer = OnlinePpoTrainer(
            policy,
            environment,
            OnlineTrainerConfig(
                updates=1,
                rollout_steps=2,
                epochs_per_update=1,
                minibatch_size=2,
                evaluation_seed_count=2,
                evaluation_seed_start=9001,
            ),
        )
        self.assertEqual(trainer._heldout_evaluation(), trainer._heldout_evaluation())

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

    def test_actionable_long_wait_uses_soft_penalty_without_masking(self) -> None:
        environment = OnlineMatchingSimulator(
            self.simulator_config(initial_users_min=4, initial_users_max=4)
        )
        observation = environment.reset()
        entities = list(environment.entities.values())
        left = entities[0]
        right = next(item for item in entities if item.owner_user_id != left.owner_user_id)
        right.activity_category = left.activity_category
        right.activity_project = left.activity_project
        right.keywords = left.keywords
        right.window_start_step = left.window_start_step
        right.window_end_step = left.window_end_step
        left.current_member_ids = ()
        right.current_member_ids = ()
        left.maximum_people = 10
        right.maximum_people = 10
        self.assertTrue(environment._has_actionable_demand())
        self.assertTrue(observation.wait_mask.all())
        long_wait = next(
            action
            for action in observation.actions
            if action.name == "WAIT" and action.wait_duration_index == 1
        )
        _, _, _, info = environment.step(long_wait)
        self.assertAlmostEqual(info["actionableLongWaitPenalty"], -0.15)
        self.assertTrue(info["actionableDemandBeforeAction"])


if __name__ == "__main__":
    unittest.main()
