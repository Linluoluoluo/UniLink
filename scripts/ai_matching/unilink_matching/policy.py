"""分层动作采样与 PPO 重新评估。"""

from __future__ import annotations

from dataclasses import dataclass

import torch
from torch import Tensor
from torch.distributions import Categorical

from .models import MaskedHierarchicalActorCritic, PolicyOutput


@dataclass(frozen=True)
class HierarchicalAction:
    action_type: int
    wait_duration: int | None = None
    group_index: int | None = None
    operation: int | None = None
    entity_index: int | None = None
    user_index: int | None = None

    @property
    def name(self) -> str:
        return MaskedHierarchicalActorCritic.ACTION_TYPES[self.action_type]

    def as_command(self) -> dict[str, int | str]:
        command: dict[str, int | str] = {"action": self.name}
        if self.wait_duration is not None:
            command["waitMinutes"] = MaskedHierarchicalActorCritic.WAIT_MINUTES[self.wait_duration]
        if self.group_index is not None:
            command["groupIndex"] = self.group_index
        if self.operation is not None:
            command["operation"] = MaskedHierarchicalActorCritic.OPERATIONS[self.operation]
        if self.entity_index is not None:
            command["entityIndex"] = self.entity_index
        if self.user_index is not None:
            command["userIndex"] = self.user_index
        return command


@dataclass(frozen=True)
class PolicyDecision:
    action: HierarchicalAction
    log_probability: Tensor
    entropy: Tensor
    value: Tensor


def _choose(distribution: Categorical, deterministic: bool) -> Tensor:
    return distribution.logits.argmax(dim=-1) if deterministic else distribution.sample()


def sample_action(output: PolicyOutput, deterministic: bool = False) -> list[PolicyDecision]:
    """按动作类型只采样相关参数，避免给无关参数计算 PPO 概率。"""

    action_distribution = Categorical(logits=output.action_type_logits)
    action_types = _choose(action_distribution, deterministic)
    decisions: list[PolicyDecision] = []

    for batch_index, action_type_tensor in enumerate(action_types):
        action_type = int(action_type_tensor.item())
        log_probability = action_distribution.log_prob(action_types)[batch_index]
        entropy = action_distribution.entropy()[batch_index]
        action = HierarchicalAction(action_type=action_type)

        if action_type == 0:  # WAIT
            distribution = Categorical(logits=output.wait_duration_logits[batch_index])
            selected = _choose(distribution, deterministic)
            log_probability = log_probability + distribution.log_prob(selected)
            entropy = entropy + distribution.entropy()
            action = HierarchicalAction(action_type, wait_duration=int(selected.item()))
        elif action_type == 1:  # CREATE_GROUP
            distribution = Categorical(logits=output.entity_pointer_logits[batch_index])
            selected = _choose(distribution, deterministic)
            log_probability = log_probability + distribution.log_prob(selected)
            entropy = entropy + distribution.entropy()
            action = HierarchicalAction(action_type, entity_index=int(selected.item()))
        elif action_type == 2:  # EDIT_GROUP
            group_distribution = Categorical(logits=output.group_pointer_logits[batch_index])
            operation_distribution = Categorical(logits=output.operation_logits[batch_index])
            entity_distribution = Categorical(logits=output.entity_pointer_logits[batch_index])
            group = _choose(group_distribution, deterministic)
            operation = _choose(operation_distribution, deterministic)
            entity = _choose(entity_distribution, deterministic)
            log_probability = log_probability + group_distribution.log_prob(group)
            log_probability = log_probability + operation_distribution.log_prob(operation)
            log_probability = log_probability + entity_distribution.log_prob(entity)
            entropy = entropy + group_distribution.entropy()
            entropy = entropy + operation_distribution.entropy()
            entropy = entropy + entity_distribution.entropy()
            action = HierarchicalAction(
                action_type,
                group_index=int(group.item()),
                operation=int(operation.item()),
                entity_index=int(entity.item()),
            )
        elif action_type == 3:  # SHOW_GROUP
            group_distribution = Categorical(logits=output.group_pointer_logits[batch_index])
            user_distribution = Categorical(logits=output.user_pointer_logits[batch_index])
            group = _choose(group_distribution, deterministic)
            user = _choose(user_distribution, deterministic)
            log_probability = log_probability + group_distribution.log_prob(group)
            log_probability = log_probability + user_distribution.log_prob(user)
            entropy = entropy + group_distribution.entropy() + user_distribution.entropy()
            action = HierarchicalAction(
                action_type,
                group_index=int(group.item()),
                user_index=int(user.item()),
            )
        else:
            raise ValueError(f"unknown action type index: {action_type}")

        decisions.append(
            PolicyDecision(
                action=action,
                log_probability=log_probability,
                entropy=entropy,
                value=output.value[batch_index],
            )
        )
    return decisions


def evaluate_actions(output: PolicyOutput, actions: list[HierarchicalAction]) -> tuple[Tensor, Tensor]:
    """用当前策略重新计算已采样分层动作的 log-probability 与 entropy。"""

    if len(actions) != output.action_type_logits.shape[0]:
        raise ValueError("one action is required for each batch item")
    log_probabilities: list[Tensor] = []
    entropies: list[Tensor] = []
    for batch_index, action in enumerate(actions):
        action_distribution = Categorical(logits=output.action_type_logits[batch_index])
        action_index = torch.tensor(action.action_type, device=output.value.device)
        log_probability = action_distribution.log_prob(action_index)
        entropy = action_distribution.entropy()

        if action.action_type == 0:
            if action.wait_duration is None:
                raise ValueError("WAIT requires wait_duration")
            distribution = Categorical(logits=output.wait_duration_logits[batch_index])
            index = torch.tensor(action.wait_duration, device=output.value.device)
            log_probability = log_probability + distribution.log_prob(index)
            entropy = entropy + distribution.entropy()
        elif action.action_type == 1:
            if action.entity_index is None:
                raise ValueError("CREATE_GROUP requires entity_index")
            distribution = Categorical(logits=output.entity_pointer_logits[batch_index])
            index = torch.tensor(action.entity_index, device=output.value.device)
            log_probability = log_probability + distribution.log_prob(index)
            entropy = entropy + distribution.entropy()
        elif action.action_type == 2:
            if action.group_index is None or action.operation is None or action.entity_index is None:
                raise ValueError("EDIT_GROUP requires group, operation and entity indexes")
            for logits, index_value in (
                (output.group_pointer_logits[batch_index], action.group_index),
                (output.operation_logits[batch_index], action.operation),
                (output.entity_pointer_logits[batch_index], action.entity_index),
            ):
                distribution = Categorical(logits=logits)
                index = torch.tensor(index_value, device=output.value.device)
                log_probability = log_probability + distribution.log_prob(index)
                entropy = entropy + distribution.entropy()
        elif action.action_type == 3:
            if action.group_index is None or action.user_index is None:
                raise ValueError("SHOW_GROUP requires group and user indexes")
            for logits, index_value in (
                (output.group_pointer_logits[batch_index], action.group_index),
                (output.user_pointer_logits[batch_index], action.user_index),
            ):
                distribution = Categorical(logits=logits)
                index = torch.tensor(index_value, device=output.value.device)
                log_probability = log_probability + distribution.log_prob(index)
                entropy = entropy + distribution.entropy()
        else:
            raise ValueError(f"unknown action type index: {action.action_type}")

        log_probabilities.append(log_probability)
        entropies.append(entropy)
    return torch.stack(log_probabilities), torch.stack(entropies)

