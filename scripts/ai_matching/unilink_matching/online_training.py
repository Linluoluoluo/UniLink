"""在线模拟环境上的 PPO rollout 与参数更新。"""

from __future__ import annotations

from collections.abc import Callable
from dataclasses import asdict, dataclass, fields, replace
from pathlib import Path
from typing import Any

import torch
from torch import Tensor
from torch.nn import functional as F

from .models import MaskedHierarchicalActorCritic, PolicyOutput
from .online_simulator import (
    ConcreteActionDistribution,
    OnlineMatchingSimulator,
    PolicyObservation,
    policy_forward,
)
from .training import clipped_ppo_loss, generalized_advantage_estimate


@dataclass(frozen=True)
class OnlineTrainerConfig:
    updates: int = 8
    initial_update: int = 0
    total_schedule_updates: int | None = None
    rollout_steps: int = 96
    epochs_per_update: int = 3
    minibatch_size: int = 32
    learning_rate: float = 3e-4
    gamma: float = 0.99
    gae_lambda: float = 0.95
    clip_ratio: float = 0.2
    value_coefficient: float = 0.5
    entropy_coefficient: float = 0.01
    entropy_coefficient_final: float = 0.001
    max_gradient_norm: float = 0.5
    compatibility_loss_coefficient: float = 0.1
    evaluation_seed_count: int = 0
    evaluation_seed_start: int = 20300001
    decode_temperature: float = 0.8
    decode_top_k: int = 2
    device: str = "cpu"

    def validate(self) -> None:
        if min(self.updates, self.rollout_steps, self.epochs_per_update, self.minibatch_size) < 1:
            raise ValueError("updates, rollout_steps, epochs and minibatch_size must be positive")
        total_updates = self.total_schedule_updates or self.updates
        if self.initial_update < 0 or self.initial_update + self.updates > total_updates:
            raise ValueError("invalid resumed update range")
        if self.learning_rate <= 0:
            raise ValueError("learning_rate must be positive")
        if self.compatibility_loss_coefficient < 0:
            raise ValueError("compatibility_loss_coefficient cannot be negative")
        if self.entropy_coefficient < 0 or self.entropy_coefficient_final < 0:
            raise ValueError("entropy coefficients cannot be negative")
        if self.evaluation_seed_count < 0:
            raise ValueError("evaluation_seed_count cannot be negative")
        if self.decode_temperature <= 0 or self.decode_top_k < 1:
            raise ValueError("invalid constrained decoding configuration")
        if not 0 < self.gamma <= 1 or not 0 <= self.gae_lambda <= 1:
            raise ValueError("invalid discount configuration")


@dataclass(frozen=True)
class RolloutTransition:
    observation: PolicyObservation
    action_index: int
    old_log_probability: Tensor
    value: Tensor
    reward: float
    done: bool


class OnlinePpoTrainer:
    def __init__(
        self,
        policy: torch.nn.Module,
        environment: OnlineMatchingSimulator,
        config: OnlineTrainerConfig,
    ) -> None:
        config.validate()
        self.policy = policy
        self.environment = environment
        self.config = config
        self.device = torch.device(config.device)
        self.policy.to(self.device)
        optimizer_options: dict[str, Any] = {}
        if self.device.type == "cuda":
            optimizer_options["fused"] = True
            torch.set_float32_matmul_precision("high")
        self.optimizer = torch.optim.AdamW(
            self.policy.parameters(), lr=config.learning_rate, **optimizer_options
        )
        self.observation = environment.reset()
        self.history: list[dict[str, Any]] = []

    def _collect_rollout(self) -> tuple[list[RolloutTransition], Tensor, dict[str, Any]]:
        transitions: list[RolloutTransition] = []
        reward_total = 0.0
        action_counts = {name: 0 for name in MaskedHierarchicalActorCritic.ACTION_TYPES}
        event_counts: dict[str, int] = {}
        latest_info: dict[str, Any] = {}
        candidate_group_reward_total = 0.0
        self.policy.eval()
        for _ in range(self.config.rollout_steps):
            device_observation = self.observation.to(self.device)
            with torch.no_grad():
                output = policy_forward(self.policy, device_observation)
                distribution = ConcreteActionDistribution(output, device_observation)
                action_index, action, log_probability, _ = distribution.sample(deterministic=False)
            metrics_before = self.environment.metrics.as_dict()
            next_observation, reward, done, latest_info = self.environment.step(action)
            metrics_after = latest_info.get("metrics", {})
            candidate_group_reward_total += float(latest_info.get("candidateGroupReward", 0.0))
            for name in set(metrics_before) | set(metrics_after):
                delta = int(metrics_after.get(name, 0)) - int(metrics_before.get(name, 0))
                if delta > 0:
                    event_counts[name] = event_counts.get(name, 0) + delta
            transitions.append(
                RolloutTransition(
                    observation=self.observation,
                    action_index=action_index,
                    old_log_probability=log_probability.detach().cpu(),
                    value=output.value[0].detach().cpu(),
                    reward=reward,
                    done=done,
                )
            )
            reward_total += reward
            action_counts[action.name] += 1
            self.observation = self.environment.reset() if done else next_observation

        with torch.no_grad():
            if transitions[-1].done:
                next_value = torch.tensor([0.0])
            else:
                next_output = policy_forward(self.policy, self.observation.to(self.device))
                next_value = next_output.value.detach().cpu()
        latest_info = {
            **latest_info,
            "candidateGroupReward": candidate_group_reward_total,
        }
        rollout_summary = {
            "reward": reward_total,
            "actionCounts": action_counts,
            "eventCounts": event_counts,
            "environment": latest_info,
        }
        return transitions, next_value, rollout_summary

    @staticmethod
    def _compatibility_loss(output: PolicyOutput, observation: PolicyObservation) -> Tensor:
        if output.compatibility_logits is None or output.compatibility_targets is None:
            return output.value.new_zeros(())
        valid = observation.entity_mask
        return F.binary_cross_entropy_with_logits(
            output.compatibility_logits[valid],
            output.compatibility_targets[valid],
        )

    def _evaluate_transition(
        self, transition: RolloutTransition
    ) -> tuple[Tensor, Tensor, Tensor, Tensor]:
        observation = transition.observation.to(self.device)
        output = policy_forward(self.policy, observation)
        distribution = ConcreteActionDistribution(output, observation)
        log_probability, entropy = distribution.evaluate(transition.action_index)
        compatibility_loss = self._compatibility_loss(output, observation)
        return log_probability, entropy, output.value[0], compatibility_loss

    @staticmethod
    def _slice_policy_output(output: PolicyOutput, index: int) -> PolicyOutput:
        updates: dict[str, Tensor | None] = {}
        for field in fields(output):
            value = getattr(output, field.name)
            updates[field.name] = value[index : index + 1] if value is not None else None
        return replace(output, **updates)

    def _evaluate_batch(
        self, transitions: list[RolloutTransition]
    ) -> tuple[Tensor, Tensor, Tensor, Tensor]:
        forward_observations = getattr(self.policy, "forward_observations", None)
        if forward_observations is None:
            evaluated = [self._evaluate_transition(transition) for transition in transitions]
            return (
                torch.stack([item[0] for item in evaluated]),
                torch.stack([item[1] for item in evaluated]),
                torch.stack([item[2] for item in evaluated]),
                torch.stack([item[3] for item in evaluated]).mean(),
            )

        observations = [transition.observation for transition in transitions]
        output = forward_observations(observations)
        log_probabilities: list[Tensor] = []
        entropies: list[Tensor] = []
        for index, transition in enumerate(transitions):
            sliced = self._slice_policy_output(output, index)
            distribution = ConcreteActionDistribution(sliced, transition.observation)
            log_probability, entropy = distribution.evaluate(transition.action_index)
            log_probabilities.append(log_probability)
            entropies.append(entropy)
        if output.compatibility_logits is None or output.compatibility_targets is None:
            compatibility_loss = output.value.new_zeros(())
        else:
            valid = torch.cat([item.entity_mask for item in observations], dim=0).to(self.device)
            compatibility_loss = F.binary_cross_entropy_with_logits(
                output.compatibility_logits[valid], output.compatibility_targets[valid]
            )
        return (
            torch.stack(log_probabilities),
            torch.stack(entropies),
            output.value,
            compatibility_loss,
        )

    def _update_policy(
        self,
        transitions: list[RolloutTransition],
        advantages: Tensor,
        returns: Tensor,
        entropy_coefficient: float,
    ) -> dict[str, float]:
        old_log_probabilities = torch.stack(
            [transition.old_log_probability for transition in transitions]
        ).to(self.device)
        advantages = advantages.to(self.device)
        returns = returns.to(self.device)
        indexes = torch.arange(len(transitions))
        totals: list[float] = []
        policy_losses: list[float] = []
        value_losses: list[float] = []
        entropy_values: list[float] = []
        kl_values: list[float] = []
        compatibility_losses: list[float] = []

        self.policy.train()
        for _ in range(self.config.epochs_per_update):
            permutation = indexes[torch.randperm(len(indexes))]
            for start in range(0, len(permutation), self.config.minibatch_size):
                batch_indexes = permutation[start : start + self.config.minibatch_size].tolist()
                batch_transitions = [transitions[index] for index in batch_indexes]
                new_log_probability, entropy, values, compatibility_loss = self._evaluate_batch(
                    batch_transitions
                )
                batch_tensor = torch.tensor(batch_indexes, device=self.device, dtype=torch.long)
                loss = clipped_ppo_loss(
                    new_log_probability,
                    old_log_probabilities[batch_tensor],
                    advantages[batch_tensor],
                    values,
                    returns[batch_tensor],
                    entropy,
                    clip_ratio=self.config.clip_ratio,
                    value_coefficient=self.config.value_coefficient,
                    entropy_coefficient=entropy_coefficient,
                )
                total_loss = (
                    loss.total
                    + self.config.compatibility_loss_coefficient * compatibility_loss
                )
                self.optimizer.zero_grad(set_to_none=True)
                total_loss.backward()
                torch.nn.utils.clip_grad_norm_(self.policy.parameters(), self.config.max_gradient_norm)
                self.optimizer.step()
                totals.append(float(total_loss.detach()))
                policy_losses.append(float(loss.policy.detach()))
                value_losses.append(float(loss.value.detach()))
                entropy_values.append(float(loss.entropy.detach()))
                kl_values.append(float(loss.approximate_kl.detach()))
                compatibility_losses.append(float(compatibility_loss.detach()))

        def average(values: list[float]) -> float:
            return sum(values) / max(1, len(values))

        return {
            "loss": average(totals),
            "policyLoss": average(policy_losses),
            "valueLoss": average(value_losses),
            "entropy": average(entropy_values),
            "approximateKl": average(kl_values),
            "compatibilityLoss": average(compatibility_losses),
        }

    def _heldout_evaluation(self) -> dict[str, Any] | None:
        if self.config.evaluation_seed_count == 0:
            return None
        episode_rewards: list[float] = []
        selection_rates: list[float] = []
        formal_groups: list[int] = []
        viable_group_means: list[float] = []
        diversity_means: list[float] = []
        action_counts = {name: 0 for name in MaskedHierarchicalActorCritic.ACTION_TYPES}
        long_waits = 0
        self.policy.eval()
        for seed in range(
            self.config.evaluation_seed_start,
            self.config.evaluation_seed_start + self.config.evaluation_seed_count,
        ):
            simulator_values = {
                **asdict(self.environment.config),
                "seed": seed,
                "build_graph_observations": hasattr(self.policy, "forward_observation"),
            }
            environment = OnlineMatchingSimulator(type(self.environment.config)(**simulator_values))
            observation = environment.reset(seed=seed)
            generator = torch.Generator(device=self.device.type)
            generator.manual_seed(seed + 99173)
            episode_reward = 0.0
            viable_total = 0.0
            diversity_total = 0.0
            decisions = 0
            info: dict[str, Any] = {"metrics": {}}
            done = False
            while not done:
                with torch.inference_mode():
                    device_observation = observation.to(self.device)
                    output = policy_forward(self.policy, device_observation)
                    _, action, _, _ = ConcreteActionDistribution(
                        output, device_observation
                    ).sample(
                        temperature=self.config.decode_temperature,
                        top_k=self.config.decode_top_k,
                        generator=generator,
                    )
                observation, reward, done, info = environment.step(action)
                episode_reward += reward
                decisions += 1
                action_counts[action.name] += 1
                potential = info["candidateGroupPotential"]
                viable_total += float(potential["viableGroupCount"])
                diversity_total += float(potential["diversityScore"])
            metrics = info["metrics"]
            arrivals = max(1, int(metrics.get("arrivals", 0)))
            episode_rewards.append(episode_reward)
            selection_rates.append(int(metrics.get("formalSelections", 0)) / arrivals)
            formal_groups.append(int(metrics.get("formalGroups", 0)))
            viable_group_means.append(viable_total / max(1, decisions))
            diversity_means.append(diversity_total / max(1, decisions))
            long_waits += int(metrics.get("actionableLongWaits", 0))

        def average(values: list[float] | list[int]) -> float:
            return float(sum(values) / max(1, len(values)))

        total_actions = sum(action_counts.values())
        return {
            "seedStart": self.config.evaluation_seed_start,
            "seedCount": self.config.evaluation_seed_count,
            "decodeMode": "seeded_temperature_top_k",
            "temperature": self.config.decode_temperature,
            "topK": self.config.decode_top_k,
            "reward": average(episode_rewards),
            "selectionRate": average(selection_rates),
            "formalGroups": average(formal_groups),
            "meanViableGroups": average(viable_group_means),
            "meanCandidateGroupDiversity": average(diversity_means),
            "waitShare": action_counts["WAIT"] / max(1, total_actions),
            "actionableLongWaits": long_waits,
            "actionCounts": action_counts,
        }

    def train(
        self,
        on_update: Callable[[dict[str, Any]], None] | None = None,
    ) -> list[dict[str, Any]]:
        total_updates = self.config.total_schedule_updates or self.config.updates
        for local_update in range(self.config.updates):
            update = self.config.initial_update + local_update
            progress = update / max(1, total_updates - 1)
            entropy_coefficient = (
                self.config.entropy_coefficient
                + progress
                * (self.config.entropy_coefficient_final - self.config.entropy_coefficient)
            )
            transitions, next_value, rollout = self._collect_rollout()
            rewards = torch.tensor([[transition.reward] for transition in transitions], dtype=torch.float32)
            values = torch.stack([transition.value for transition in transitions]).unsqueeze(1)
            dones = torch.tensor([[transition.done] for transition in transitions], dtype=torch.bool)
            advantages, returns = generalized_advantage_estimate(
                rewards,
                values,
                dones,
                next_value,
                gamma=self.config.gamma,
                gae_lambda=self.config.gae_lambda,
            )
            losses = self._update_policy(
                transitions,
                advantages.squeeze(1),
                returns.squeeze(1),
                entropy_coefficient,
            )
            heldout_evaluation = self._heldout_evaluation()
            record = {
                "update": update + 1,
                "rolloutReward": rollout["reward"],
                "actionCounts": rollout["actionCounts"],
                "eventCounts": rollout["eventCounts"],
                "environment": rollout["environment"],
                "entropyCoefficient": entropy_coefficient,
                **losses,
            }
            if heldout_evaluation is not None:
                record["heldoutEvaluation"] = heldout_evaluation
            self.history.append(record)
            if on_update is not None:
                on_update(record)
        return self.history

    def load_checkpoint(self, path: Path) -> dict[str, Any]:
        checkpoint = torch.load(path, map_location=self.device, weights_only=False)
        expected_model_type = getattr(self.policy, "MODEL_TYPE", "legacy_masked_actor_critic")
        if checkpoint.get("modelType", "legacy_masked_actor_critic") != expected_model_type:
            raise ValueError("checkpoint model type does not match the configured policy")
        self.policy.load_state_dict(checkpoint["policyStateDict"])
        self.optimizer.load_state_dict(checkpoint["optimizerStateDict"])
        self.history = list(checkpoint.get("history", []))
        return checkpoint

    def save_checkpoint(self, path: Path, run_metadata: dict[str, Any] | None = None) -> None:
        path.parent.mkdir(parents=True, exist_ok=True)
        torch.save(
            {
                "policyStateDict": self.policy.state_dict(),
                "optimizerStateDict": self.optimizer.state_dict(),
                "trainerConfig": asdict(self.config),
                "simulatorConfig": asdict(self.environment.config),
                "runMetadata": run_metadata or {},
                "modelType": getattr(self.policy, "MODEL_TYPE", "legacy_masked_actor_critic"),
                "history": self.history,
            },
            path,
        )

