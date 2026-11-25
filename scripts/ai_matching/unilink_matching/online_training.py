"""在线模拟环境上的 PPO rollout 与参数更新。"""

from __future__ import annotations

from collections.abc import Callable
from dataclasses import asdict, dataclass
from pathlib import Path
from typing import Any

import torch
from torch import Tensor

from .models import MaskedHierarchicalActorCritic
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
    rollout_steps: int = 96
    epochs_per_update: int = 3
    minibatch_size: int = 32
    learning_rate: float = 3e-4
    gamma: float = 0.99
    gae_lambda: float = 0.95
    clip_ratio: float = 0.2
    value_coefficient: float = 0.5
    entropy_coefficient: float = 0.01
    max_gradient_norm: float = 0.5
    device: str = "cpu"

    def validate(self) -> None:
        if min(self.updates, self.rollout_steps, self.epochs_per_update, self.minibatch_size) < 1:
            raise ValueError("updates, rollout_steps, epochs and minibatch_size must be positive")
        if self.learning_rate <= 0:
            raise ValueError("learning_rate must be positive")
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
        policy: MaskedHierarchicalActorCritic,
        environment: OnlineMatchingSimulator,
        config: OnlineTrainerConfig,
    ) -> None:
        config.validate()
        self.policy = policy
        self.environment = environment
        self.config = config
        self.device = torch.device(config.device)
        self.policy.to(self.device)
        self.optimizer = torch.optim.AdamW(self.policy.parameters(), lr=config.learning_rate)
        self.observation = environment.reset()
        self.history: list[dict[str, Any]] = []

    def _collect_rollout(self) -> tuple[list[RolloutTransition], Tensor, dict[str, Any]]:
        transitions: list[RolloutTransition] = []
        reward_total = 0.0
        action_counts = {name: 0 for name in MaskedHierarchicalActorCritic.ACTION_TYPES}
        event_counts: dict[str, int] = {}
        latest_info: dict[str, Any] = {}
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
        rollout_summary = {
            "reward": reward_total,
            "actionCounts": action_counts,
            "eventCounts": event_counts,
            "environment": latest_info,
        }
        return transitions, next_value, rollout_summary

    def _evaluate_transition(self, transition: RolloutTransition) -> tuple[Tensor, Tensor, Tensor]:
        observation = transition.observation.to(self.device)
        output = policy_forward(self.policy, observation)
        distribution = ConcreteActionDistribution(output, observation)
        log_probability, entropy = distribution.evaluate(transition.action_index)
        return log_probability, entropy, output.value[0]

    def _update_policy(
        self,
        transitions: list[RolloutTransition],
        advantages: Tensor,
        returns: Tensor,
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

        self.policy.train()
        for _ in range(self.config.epochs_per_update):
            permutation = indexes[torch.randperm(len(indexes))]
            for start in range(0, len(permutation), self.config.minibatch_size):
                batch_indexes = permutation[start : start + self.config.minibatch_size].tolist()
                evaluated = [self._evaluate_transition(transitions[index]) for index in batch_indexes]
                new_log_probability = torch.stack([item[0] for item in evaluated])
                entropy = torch.stack([item[1] for item in evaluated])
                values = torch.stack([item[2] for item in evaluated])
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
                    entropy_coefficient=self.config.entropy_coefficient,
                )
                self.optimizer.zero_grad()
                loss.total.backward()
                torch.nn.utils.clip_grad_norm_(self.policy.parameters(), self.config.max_gradient_norm)
                self.optimizer.step()
                totals.append(float(loss.total.detach()))
                policy_losses.append(float(loss.policy.detach()))
                value_losses.append(float(loss.value.detach()))
                entropy_values.append(float(loss.entropy.detach()))
                kl_values.append(float(loss.approximate_kl.detach()))

        def average(values: list[float]) -> float:
            return sum(values) / max(1, len(values))

        return {
            "loss": average(totals),
            "policyLoss": average(policy_losses),
            "valueLoss": average(value_losses),
            "entropy": average(entropy_values),
            "approximateKl": average(kl_values),
        }

    def train(
        self,
        on_update: Callable[[dict[str, Any]], None] | None = None,
    ) -> list[dict[str, Any]]:
        for update in range(self.config.updates):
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
            )
            record = {
                "update": update + 1,
                "rolloutReward": rollout["reward"],
                "actionCounts": rollout["actionCounts"],
                "eventCounts": rollout["eventCounts"],
                "environment": rollout["environment"],
                **losses,
            }
            self.history.append(record)
            if on_update is not None:
                on_update(record)
        return self.history

    def save_checkpoint(self, path: Path, run_metadata: dict[str, Any] | None = None) -> None:
        path.parent.mkdir(parents=True, exist_ok=True)
        torch.save(
            {
                "policyStateDict": self.policy.state_dict(),
                "optimizerStateDict": self.optimizer.state_dict(),
                "trainerConfig": asdict(self.config),
                "simulatorConfig": asdict(self.environment.config),
                "runMetadata": run_metadata or {},
                "history": self.history,
            },
            path,
        )

