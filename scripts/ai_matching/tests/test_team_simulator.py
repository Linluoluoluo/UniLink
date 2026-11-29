from __future__ import annotations

import unittest
from dataclasses import replace

import torch

from unilink_matching.batched_actions import evaluate_factorized_batch, slice_actor
from unilink_matching.online_model import batch_online_graph_inputs
from unilink_matching.online_simulator import ConcreteActionDistribution
from unilink_matching.team_domain import (
    TeamGraphMatchingPolicy, TeamSimulatorConfig, position_coverage, same_target, team_catalog,
)
from unilink_matching.team_simulator import Application, TeamMatchingSimulator


class TeamSimulatorTest(unittest.TestCase):
    def setUp(self) -> None:
        self.environment = TeamMatchingSimulator(TeamSimulatorConfig(
            initial_users_min=32, initial_users_max=32, episode_steps=8,
        ))
        self.observation = self.environment.reset(seed=19)

    def test_catalog_and_open_wait_branches(self) -> None:
        self.assertEqual(82, sum(topic.task == "competition" for topic in team_catalog()))
        self.assertEqual(46, sum(topic.task == "research" for topic in team_catalog()))
        self.assertTrue(self.observation.wait_mask.all())
        self.assertEqual((30, 720, 1440), self.environment.wait_minutes)
        self.assertTrue(all(not entity.keywords for entity in self.environment.entities.values()))
        wait = next(a for a in self.observation.actions if a.wait_duration_index == 2)
        _, _, done, info = self.environment.step(wait)
        self.assertTrue(done)
        self.assertEqual(8, info["currentStep"])

    def test_full_opening_population_counts_users_independently_of_demands(self) -> None:
        config = TeamSimulatorConfig(episode_steps=8).with_active_users(128)
        environment = TeamMatchingSimulator(config)
        observation = environment.reset(seed=19)
        self.assertEqual(128, environment.active_user_count)
        self.assertEqual(128, len({item.owner_user_id for item in environment.entities.values()}))
        self.assertGreater(len(environment.entities), 128)
        self.assertEqual(32, len(observation.entity_ids))
        self.assertEqual(24, len(observation.user_ids))
        environment._arrive_user()
        self.assertEqual(128, len(environment.users))

    def test_dense_training_widens_windows_and_only_penalizes_long_wait(self) -> None:
        env = TeamMatchingSimulator(TeamSimulatorConfig().with_dense_training())
        env.fast_feedback = True
        obs = env.reset(seed=19)
        self.assertEqual((128, 64, 48), (env.active_user_count, len(obs.entity_ids), len(obs.user_ids)))
        self.assertTrue(obs.wait_mask.all())
        self.assertTrue(env.fork(env.config).fast_feedback)
        self.assertFalse(env.fork(env.config, for_evaluation=True).fast_feedback)
        action = next(action for action in obs.actions if action.wait_duration_index == 2)
        _, _, _, info = env.step(action)
        self.assertLess(info["actionableLongWaitPenalty"], 0)

    def test_dense_exposure_snapshot_survives_later_edits_and_deduplicates(self) -> None:
        env = TeamMatchingSimulator(TeamSimulatorConfig().with_dense_training())
        env.reset(seed=19)
        intent, post = next(
            (intent, post) for intent in env.entities.values() if intent.entity_type == "INTENT"
            for post in env.entities.values() if post.entity_type == "POST"
            if env._candidate_positions(intent, post)
        )
        group, _ = env.core.create_group(intent.entity_id)
        env.core.edit_group(group.group_id, "ADD", post.entity_id, expected_version=group.version)
        user = env.users[intent.owner_user_id]
        response, adjustment = env._on_show(group.group_id, user)
        self.assertAlmostEqual(-0.005, env.core.SHOW_COST + adjustment)
        self.assertEqual(1, env.metrics.values["effectiveShows"])
        env.effective_show_budget = 1
        self.assertTrue(env.effective_show_limit_reached())
        self.assertFalse(env._can_expose(group.group_id, user.user_id))
        duplicate, adjustment = env._on_show(group.group_id, user)
        self.assertIsNone(duplicate)
        self.assertAlmostEqual(-0.05, env.core.SHOW_COST + adjustment)
        env.core.edit_group(group.group_id, "REMOVE", post.entity_id, expected_version=group.version)
        outcomes = iter((1.0, 0.0))
        env.response_rng.random = lambda: next(outcomes, 0.0)
        self.assertAlmostEqual(0.10, env._process_response(response))
        self.assertIn((user.user_id, post.entity_id), env.applications)

    def test_each_student_counts_once_in_a_destination(self) -> None:
        self.assertEqual(1, position_coverage({"alice": ("a", "b")}, {"a": 1, "b": 1}))
        self.assertEqual(2, position_coverage(
            {"alice": ("a", "b"), "bob": ("a",)}, {"a": 1, "b": 1},
        ))

    def test_exact_edition_and_track_require_compatible_targets(self) -> None:
        entity = next(item for item in self.environment.entities.values() if item.topic.task == "competition")
        left = replace(entity, edition=2026, track="one")
        self.assertFalse(same_target(left, replace(left, edition=2027)))
        self.assertFalse(same_target(left, replace(left, track="two")))
        self.assertTrue(same_target(left, replace(left, track=None)))

    def test_expired_invitation_releases_once_and_never_fills(self) -> None:
        env = self.environment
        post = next(entity for entity in env.entities.values() if entity.entity_type == "POST")
        intent = next(entity for entity in env.entities.values()
                      if entity.entity_type == "INTENT" and entity.owner_user_id != post.owner_user_id)
        position = post.positions[0]
        position.reserved = 1
        key = (intent.owner_user_id, post.entity_id)
        env.applications[key] = Application(intent.entity_id, post.entity_id, position, 4, 1)
        env.current_step = 1
        env._expire_and_depart()
        env._expire_and_depart()
        self.assertEqual((0, 0), (position.reserved, position.filled))
        self.assertNotIn(key, env.applications)
        self.assertEqual(1, env.metrics.as_dict()["expiredInvitations"])

    def test_pending_apps_competing_for_last_seat_cannot_overbook(self) -> None:
        env = self.environment
        post = next(entity for entity in env.entities.values() if entity.entity_type == "POST")
        intents = [entity for entity in env.entities.values()
                   if entity.entity_type == "INTENT" and entity.owner_user_id != post.owner_user_id][:2]
        position = post.positions[0]
        position.seats = 1
        position.has_strict_hours = False
        for intent in intents:
            env.applications[intent.owner_user_id,post.entity_id] = Application(
                intent.entity_id,post.entity_id,position,env.current_step
            )
        env.response_rng.random = lambda: 0.0
        env._expire_and_depart()
        self.assertEqual(1, len(env.applications))
        self.assertEqual(1, position.reserved)
        app = next(iter(env.applications.values()))
        applicant = env.entities[app.intent_id]
        other_intent = replace(applicant, entity_id="unrelated-intent", scope="exact",
                               topic=next(topic for topic in team_catalog() if topic.task != post.topic.task))
        env.entities[other_intent.entity_id] = other_intent
        env.core.register_entity(replace(env.core.entities[applicant.entity_id], entity_id=other_intent.entity_id))
        env.users[applicant.owner_user_id].entity_ids.append(other_intent.entity_id)
        app.due_step = env.current_step
        env._expire_and_depart()
        self.assertEqual((0, 1), (position.reserved, position.filled))
        self.assertFalse(applicant.active)
        self.assertTrue(other_intent.active)

    def test_position_head_keeps_gap_ids_and_batches_without_cross_graph_indices(self) -> None:
        graph = self.observation.graph_input
        pairs = graph.position_pairs
        self.assertGreater(len(pairs.keys), 0)
        batch = batch_online_graph_inputs([graph, graph])
        self.assertEqual(pairs.keys + pairs.keys, batch.position_pairs.keys)
        model = TeamGraphMatchingPolicy().eval()
        with torch.inference_mode():
            single = model(self.observation).position_logits
            batched = model.forward_observations([self.observation, self.observation]).position_logits
        self.assertEqual(len(pairs.keys), len(single))
        torch.testing.assert_close(batched, torch.cat((single, single)))

    def test_batched_ppo_log_probability_and_entropy_match_single_paths(self) -> None:
        env = self.environment
        group, _ = env.core.create_group(self.observation.entity_ids[0])
        for entity_id in self.observation.entity_ids:
            if env._can_add(group.group_id, entity_id):
                env.core.edit_group(group.group_id, "ADD", entity_id, expected_version=group.version)
                break
        obs = env.observe()
        indices = [next(i for i, action in enumerate(obs.actions) if action.action_type == kind)
                   for kind in sorted({action.action_type for action in obs.actions})]
        self.assertIn(2, {obs.actions[i].action_type for i in indices})
        observations = [obs] * len(indices)
        model = TeamGraphMatchingPolicy()
        out = model.forward_observations(observations)
        logs, entropies = evaluate_factorized_batch(out, observations, indices)
        reference = [ConcreteActionDistribution(slice_actor(out, i), obs).evaluate(index)
                     for i, index in enumerate(indices)]
        torch.testing.assert_close(logs, torch.stack([result[0] for result in reference]))
        torch.testing.assert_close(entropies, torch.stack([result[1] for result in reference]))
        (logs + entropies).mean().backward()
        self.assertTrue(torch.isfinite(model.policy.action_type_head.weight.grad).all())
