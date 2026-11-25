"""PPO 的 GAE 与 clipped objective。"""

from __future__ import annotations

from dataclasses import dataclass

import torch
from torch import Tensor
from torch.nn import functional as F


def generalized_advantage_estimate(
    rewards: Tensor,
    values: Tensor,
    dones: Tensor,
    next_value: Tensor,
    *,
    gamma: float = 0.99,
    gae_lambda: float = 0.95,
) -> tuple[Tensor, Tensor]:
    """计算 ``[time, batch]`` 轨迹的 GAE 与 returns。"""

    if rewards.shape != values.shape or rewards.shape != dones.shape:
        raise ValueError("rewards, values and dones must have matching [time, batch] shapes")
    if rewards.ndim != 2 or next_value.shape != rewards.shape[1:]:
        raise ValueError("invalid rollout tensor shapes")
    advantages = torch.zeros_like(rewards)
    running_advantage = torch.zeros_like(next_value)
    following_value = next_value
    for step in range(rewards.shape[0] - 1, -1, -1):
        not_done = 1.0 - dones[step].to(rewards.dtype)
        temporal_difference = rewards[step] + gamma * following_value * not_done - values[step]
        running_advantage = temporal_difference + gamma * gae_lambda * not_done * running_advantage
        advantages[step] = running_advantage
        following_value = values[step]
    return advantages, advantages + values


@dataclass(frozen=True)
class PpoLoss:
    total: Tensor
    policy: Tensor
    value: Tensor
    entropy: Tensor
    approximate_kl: Tensor
    clipped_fraction: Tensor


def clipped_ppo_loss(
    new_log_probabilities: Tensor,
    old_log_probabilities: Tensor,
    advantages: Tensor,
    predicted_values: Tensor,
    returns: Tensor,
    entropies: Tensor,
    *,
    clip_ratio: float = 0.2,
    value_coefficient: float = 0.5,
    entropy_coefficient: float = 0.01,
) -> PpoLoss:
    """标准 PPO clipped loss；调用方可对分层动作 log-probability 求和后传入。"""

    tensors = (
        new_log_probabilities,
        old_log_probabilities,
        advantages,
        predicted_values,
        returns,
        entropies,
    )
    if any(tensor.shape != new_log_probabilities.shape for tensor in tensors):
        raise ValueError("all PPO loss inputs must have matching shapes")
    normalized_advantages = (advantages - advantages.mean()) / advantages.std(unbiased=False).clamp_min(1e-8)
    log_ratio = new_log_probabilities - old_log_probabilities
    ratio = torch.exp(log_ratio)
    unclipped = ratio * normalized_advantages
    clipped = ratio.clamp(1.0 - clip_ratio, 1.0 + clip_ratio) * normalized_advantages
    policy_loss = -torch.minimum(unclipped, clipped).mean()
    value_loss = F.mse_loss(predicted_values, returns)
    entropy = entropies.mean()
    total = policy_loss + value_coefficient * value_loss - entropy_coefficient * entropy
    with torch.no_grad():
        approximate_kl = ((ratio - 1.0) - log_ratio).mean()
        clipped_fraction = ((ratio - 1.0).abs() > clip_ratio).to(ratio.dtype).mean()
    return PpoLoss(total, policy_loss, value_loss, entropy, approximate_kl, clipped_fraction)

