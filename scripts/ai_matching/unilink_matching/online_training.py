"""在线模拟环境上的 PPO rollout 与参数更新。"""

from __future__ import annotations

from collections.abc import Callable
from dataclasses import asdict, dataclass, replace
from math import isfinite
from pathlib import Path
from time import perf_counter
from typing import Any

import torch
from torch import Tensor
from torch.nn import functional as F

from .batched_actions import decode_on_cpu, evaluate_factorized_batch, slice_actor
from .models import MaskedHierarchicalActorCritic, PolicyOutput
from .online_simulator import (
    ConcreteActionDistribution,
    OnlineMatchingSimulator,
    PolicyObservation,
    SimAction,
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
    rollout_envs: int = 1
    precision: str = "auto"
    target_kl: float | None = None

    def validate(self) -> None:
        if min(self.updates, self.rollout_steps, self.epochs_per_update, self.minibatch_size) < 1:
            raise ValueError("updates, rollout_steps, epochs and minibatch_size must be positive")
        if self.rollout_envs < 1 or self.rollout_steps % self.rollout_envs:
            raise ValueError("rollout_steps must be divisible by rollout_envs")
        if self.precision not in {"auto", "fp32", "bf16"}:
            raise ValueError("precision must be auto, fp32 or bf16")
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
        if self.target_kl is not None and (not isfinite(self.target_kl) or self.target_kl <= 0):
            raise ValueError("target KL must be finite and positive")


@dataclass(frozen=True)
class RolloutTransition:
    observation: PolicyObservation
    action_index: int
    old_log_probability: Tensor
    value: Tensor
    reward: float
    done: bool


@dataclass
class HeldoutEpisode:
    environment: OnlineMatchingSimulator
    observation: PolicyObservation
    generator: torch.Generator
    total_reward: float = 0.0
    viable_total: float = 0.0
    diversity_total: float = 0.0
    decisions: int = 0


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
        supported_bf16 = self.device.type == "cuda" and torch.cuda.is_bf16_supported()
        if config.precision == "bf16" and not supported_bf16:
            raise ValueError("bf16 requires a compatible CUDA device")
        self.use_bf16 = supported_bf16 and config.precision != "fp32"
        optimizer_options: dict[str, Any] = {}
        if self.device.type == "cuda":
            optimizer_options["fused"] = True
            torch.set_float32_matmul_precision("high")
        self.optimizer = torch.optim.AdamW(
            self.policy.parameters(), lr=config.learning_rate, **optimizer_options
        )
        self.environments = [environment] + [
            environment.fork(replace(environment.config, seed=environment.config.seed + index * 1000003))
            for index in range(1, config.rollout_envs)
        ]
        self.observations = [item.reset() for item in self.environments]
        self.history: list[dict[str, Any]] = []

    def _autocast(self):
        return torch.autocast(self.device.type, dtype=torch.bfloat16, enabled=self.use_bf16)

    def _forward_for_decoding(self, observations: list[PolicyObservation]) -> PolicyOutput:
        with self._autocast():
            forward = getattr(self.policy, "forward_observations", None)
            if forward is not None and len(observations) > 1:
                output = forward(observations)
            else:
                batches = [policy_forward(self.policy, obs.to(self.device)) for obs in observations]
                if len(batches) == 1:
                    output = batches[0]
                else:
                    def cat(field: str):
                        return torch.cat([getattr(item, field) for item in batches])

                    output = PolicyOutput(**{
                        key: cat(key) for key in (
                            "action_type_logits", "wait_duration_logits", "operation_logits",
                            "group_pointer_logits", "entity_pointer_logits", "user_pointer_logits", "value",
                            "group_operation_logits", "edit_entity_logits", "show_user_logits",
                        )
                        if getattr(batches[0], key) is not None
                    })
        return decode_on_cpu(output)

    def _collect_rollout(self) -> tuple[list[RolloutTransition], Tensor, dict[str, Any]]:
        transitions: list[RolloutTransition] = []
        reward_total = 0.0
        action_counts = {name: 0 for name in MaskedHierarchicalActorCritic.ACTION_TYPES}
        event_counts: dict[str, int] = {}
        latest_info: dict[str, Any] = {}
        candidate_group_reward_total = 0.0
        self.policy.eval()
        for _ in range(self.config.rollout_steps // self.config.rollout_envs):
            with torch.no_grad():
                output = self._forward_for_decoding(self.observations)
            for index, (environment, observation) in enumerate(zip(self.environments, self.observations)):
                distribution = ConcreteActionDistribution(slice_actor(output, index), observation)
                action_index, action, log_probability, _ = distribution.sample(calculate_entropy=False)
                metrics_before = environment.metrics.as_dict()
                next_observation, reward, done, latest_info = environment.step(action)
                metrics_after = latest_info.get("metrics", {})
                candidate_group_reward_total += float(latest_info.get("candidateGroupReward", 0.0))
                for name in set(metrics_before) | set(metrics_after):
                    delta = int(metrics_after.get(name, 0)) - int(metrics_before.get(name, 0))
                    if delta > 0:
                        event_counts[name] = event_counts.get(name, 0) + delta
                transitions.append(
                    RolloutTransition(observation, action_index, log_probability.detach(),
                                      output.value[index].detach(), reward, done)
                )
                reward_total += reward
                action_counts[action.name] += 1
                self.observations[index] = environment.reset() if done else next_observation

        with torch.no_grad():
            if all(item.done for item in transitions[-self.config.rollout_envs:]):
                next_value = torch.zeros(self.config.rollout_envs)
            else:
                next_value = self._forward_for_decoding(self.observations).value.detach()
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
    def _compatibility_loss(output: PolicyOutput, valid: Tensor) -> Tensor:
        if output.compatibility_logits is None or output.compatibility_targets is None:
            return output.value.new_zeros(())
        per_entity = F.binary_cross_entropy_with_logits(
            output.compatibility_logits.float(), output.compatibility_targets.float(), reduction="none",
        )
        loss = (per_entity * valid).sum() / valid.sum().clamp_min(1)
        if output.position_logits is not None and output.position_logits.numel():
            loss = loss + F.binary_cross_entropy_with_logits(
                output.position_logits.float(), output.position_targets.float()
            )
        return loss

    def _evaluate_transition(
        self, transition: RolloutTransition
    ) -> tuple[Tensor, Tensor, Tensor, Tensor]:
        observation = transition.observation.to(self.device)
        output = policy_forward(self.policy, observation)
        distribution = ConcreteActionDistribution(output, observation)
        log_probability, entropy = distribution.evaluate(transition.action_index)
        compatibility_loss = self._compatibility_loss(output, observation.entity_mask)
        return log_probability, entropy, output.value[0], compatibility_loss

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
        with self._autocast():
            output = forward_observations(observations)
        log_probabilities, entropies = evaluate_factorized_batch(
            output, observations, [item.action_index for item in transitions]
        )
        valid = torch.cat([item.entity_mask for item in observations], dim=0).to(self.device)
        compatibility_loss = self._compatibility_loss(output, valid)
        return (
            log_probabilities,
            entropies,
            output.value.float(),
            compatibility_loss,
        )

    def warm_start_from_demonstrations(
        self,
        select_action: Callable[[OnlineMatchingSimulator, PolicyObservation], SimAction],
        steps: int,
        epochs: int,
    ) -> list[float]:
        environments = [
            item.fork(replace(item.config, seed=item.config.seed + 780001), for_evaluation=True)
            for item in self.environments
        ]
        observations = [item.reset() for item in environments]
        transitions: list[RolloutTransition] = []
        unused = torch.zeros(())
        for step in range(steps):
            index = step % len(environments)
            env, obs = environments[index], observations[index]
            action = select_action(env, obs)
            next_obs, reward, done, _ = env.step(action)
            transitions.append(RolloutTransition(obs, obs.actions.index(action), unused, unused, reward, done))
            observations[index] = env.reset() if done else next_obs

        self.policy.train()
        losses = []
        self.optimizer.state.clear()
        for _ in range(epochs):
            permutation = torch.randperm(len(transitions)).tolist()
            batch_losses = []
            for start in range(0, len(permutation), self.config.minibatch_size):
                batch = [transitions[index] for index in permutation[start:start + self.config.minibatch_size]]
                log_probability, _, _, compatibility = self._evaluate_batch(batch)
                loss = -log_probability.mean() + self.config.compatibility_loss_coefficient * compatibility
                self.optimizer.zero_grad(set_to_none=True)
                loss.backward()
                torch.nn.utils.clip_grad_norm_(self.policy.parameters(), self.config.max_gradient_norm)
                self.optimizer.step()
                batch_losses.append(loss.detach())
            losses.append(torch.stack(batch_losses).mean().item())
        self.optimizer.state.clear()
        return losses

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
        batch_metrics: list[Tensor] = []
        stop_early = False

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
                batch_metrics.append(torch.stack((
                    total_loss.detach(), loss.policy.detach(), loss.value.detach(),
                    loss.entropy.detach(), loss.approximate_kl.detach(), compatibility_loss.detach(),
                )))
                if self.config.target_kl is not None and loss.approximate_kl.item() > self.config.target_kl:
                    stop_early = True
                    break
                self.optimizer.zero_grad(set_to_none=True)
                total_loss.backward()
                torch.nn.utils.clip_grad_norm_(self.policy.parameters(), self.config.max_gradient_norm)
                self.optimizer.step()
            if stop_early:
                break

        names = ("loss", "policyLoss", "valueLoss", "entropy", "approximateKl", "compatibilityLoss")
        return dict(zip(names, torch.stack(batch_metrics).mean(0).cpu().tolist()))

    def _heldout_evaluation(self) -> dict[str, Any] | None:
        if self.config.evaluation_seed_count == 0:
            return None
        episode_rewards: list[float] = []
        selection_rates: list[float] = []
        formal_groups: list[int] = []
        filled_positions: list[int] = []
        effective_shows: list[int] = []
        duplicate_shows: list[int] = []
        viable_group_means: list[float] = []
        diversity_means: list[float] = []
        action_counts = {name: 0 for name in MaskedHierarchicalActorCritic.ACTION_TYPES}
        long_waits = 0
        self.policy.eval()
        seed_start = self.config.evaluation_seed_start
        seed_stop = seed_start + self.config.evaluation_seed_count
        for batch_start in range(seed_start, seed_stop, self.config.rollout_envs):
            active: list[HeldoutEpisode] = []
            for seed in range(batch_start, min(batch_start + self.config.rollout_envs, seed_stop)):
                simulator_config = replace(
                    self.environment.config, seed=seed,
                    build_graph_observations=hasattr(self.policy, "forward_observation"),
                )
                environment = self.environment.fork(simulator_config, for_evaluation=True)
                active.append(HeldoutEpisode(environment, environment.reset(seed=seed),
                                             torch.Generator().manual_seed(seed + 99173)))
            while active:
                with torch.inference_mode():
                    output = self._forward_for_decoding([item.observation for item in active])
                remaining = []
                for index, item in enumerate(active):
                    _, action, _, _ = ConcreteActionDistribution(
                        slice_actor(output, index), item.observation
                    ).sample(
                        temperature=self.config.decode_temperature,
                        top_k=self.config.decode_top_k,
                        generator=item.generator,
                        calculate_entropy=False,
                    )
                    item.observation, reward, done, info = item.environment.step(action)
                    item.total_reward += reward
                    item.decisions += 1
                    action_counts[action.name] += 1
                    potential = info["candidateGroupPotential"]
                    item.viable_total += float(potential["viableGroupCount"])
                    item.diversity_total += float(potential["diversityScore"])
                    if not done:
                        remaining.append(item)
                        continue
                    metrics = info["metrics"]
                    arrivals = max(1, int(metrics.get("arrivals", 0)))
                    episode_rewards.append(item.total_reward)
                    selection_rates.append(int(metrics.get("formalSelections", 0)) / arrivals)
                    formal_groups.append(int(metrics.get("formalGroups", 0)))
                    filled_positions.append(int(metrics.get("filledPositions", 0)))
                    effective_shows.append(int(metrics.get("effectiveShows", 0)))
                    duplicate_shows.append(int(metrics.get("duplicateExposures", 0)))
                    viable_group_means.append(item.viable_total / item.decisions)
                    diversity_means.append(item.diversity_total / item.decisions)
                    long_waits += int(metrics.get("actionableLongWaits", 0))
                active = remaining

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
            "filledPositions": average(filled_positions),
            "effectiveShows": average(effective_shows),
            "duplicateExposures": average(duplicate_shows),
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
            started = perf_counter()
            transitions, next_value, rollout = self._collect_rollout()
            rollout_seconds = perf_counter() - started
            shape = (-1, self.config.rollout_envs)
            rewards = torch.tensor([item.reward for item in transitions], dtype=torch.float32).reshape(shape)
            values = torch.stack([item.value for item in transitions]).reshape(shape)
            dones = torch.tensor([item.done for item in transitions], dtype=torch.bool).reshape(shape)
            advantages, returns = generalized_advantage_estimate(
                rewards,
                values,
                dones,
                next_value,
                gamma=self.config.gamma,
                gae_lambda=self.config.gae_lambda,
            )
            started = perf_counter()
            losses = self._update_policy(
                transitions,
                advantages.flatten(),
                returns.flatten(),
                entropy_coefficient,
            )
            update_seconds = perf_counter() - started
            started = perf_counter()
            heldout_evaluation = self._heldout_evaluation()
            record = {
                "update": update + 1,
                "rolloutReward": rollout["reward"],
                "actionCounts": rollout["actionCounts"],
                "eventCounts": rollout["eventCounts"],
                "environment": rollout["environment"],
                "entropyCoefficient": entropy_coefficient,
                "timing": {"rolloutSeconds": rollout_seconds, "updateSeconds": update_seconds,
                           "heldoutSeconds": perf_counter() - started},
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
        for parameter_group in self.optimizer.param_groups:
            parameter_group["lr"] = self.config.learning_rate
        self.history = list(checkpoint.get("history", []))
        return checkpoint

    def save_checkpoint(self, path: Path, run_metadata: dict[str, Any] | None = None) -> None:
        path.parent.mkdir(parents=True, exist_ok=True)
        temporary = path.with_suffix(path.suffix + ".tmp")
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
            temporary,
        )
        temporary.replace(path)

