"""事件驱动的在线候选组模拟器。

用户数量随时间随机变化。用户耐心、接受、忽略、响应延迟、退出和帖子合并确认
都由隐藏概率控制，策略只能看到产品允许暴露的状态。
"""

from __future__ import annotations

import hashlib
import math
import random
from collections import defaultdict
from dataclasses import dataclass, field
from typing import Any

import torch
from torch import Tensor

from .environment import CandidateGroupEnvironment, Entity, EntityKind, GroupStatus
from .graph import HeterogeneousGraph
from .models import MaskedHierarchicalActorCritic, PolicyOutput
from .online_model import ONLINE_NODE_TYPES, ONLINE_RELATIONS, OnlineGraphInput
from .synthetic_data import load_default_schema


@dataclass(frozen=True)
class OnlineSimulatorConfig:
    seed: int = 20261125
    school_id: str = "school-sim-01"
    base_step_minutes: int = 5
    episode_steps: int = 288
    initial_users_min: int = 6
    initial_users_max: int = 12
    arrival_rate_per_hour_min: float = 0.8
    arrival_rate_per_hour_max: float = 4.0
    maximum_active_users: int = 160
    maximum_entity_candidates: int = 32
    maximum_group_candidates: int = 10
    maximum_user_candidates: int = 24
    maximum_group_entities: int = 10
    embedding_dim: int = 128
    repeat_show_cooldown_steps: int = 6
    build_graph_observations: bool = True

    def validate(self) -> None:
        if self.base_step_minutes < 1:
            raise ValueError("base_step_minutes must be positive")
        if self.episode_steps < 2:
            raise ValueError("episode_steps must be at least 2")
        if not 1 <= self.initial_users_min <= self.initial_users_max:
            raise ValueError("invalid initial user range")
        if self.arrival_rate_per_hour_min <= 0 or self.arrival_rate_per_hour_max < self.arrival_rate_per_hour_min:
            raise ValueError("invalid arrival rate range")
        if min(
            self.maximum_entity_candidates,
            self.maximum_group_candidates,
            self.maximum_user_candidates,
            self.maximum_group_entities,
        ) < 1:
            raise ValueError("candidate limits must be positive")
        if self.embedding_dim < 104:
            raise ValueError("embedding_dim must be at least 104 for the observable feature layout")


@dataclass
class SimulatedUser:
    user_id: str
    arrival_step: int
    preferred_projects: tuple[str, ...]
    patience_steps: int
    base_acceptance_probability: float
    ignore_probability: float
    response_delay_steps: int
    exit_probability_per_hour: float
    merge_acceptance_probability: float
    active: bool = True
    committed_group_id: str | None = None
    exposure_count: int = 0
    entity_ids: list[str] = field(default_factory=list)


@dataclass
class SimulatedEntity:
    entity_id: str
    entity_type: str
    owner_user_id: str
    activity_category: str
    activity_project: str
    keywords: tuple[str, ...]
    window_start_step: int
    window_end_step: int
    deadline_step: int
    minimum_people: int
    maximum_people: int
    organizer_willingness: bool
    current_member_ids: tuple[str, ...]
    active: bool = True


@dataclass(frozen=True)
class PendingResponse:
    due_step: int
    group_id: str
    user_id: str
    positions: tuple[tuple[str, str, str], ...] | None = None


@dataclass(frozen=True)
class CandidateGroupPotential:
    viable_group_count: int
    desired_group_count: int
    quantity_score: float
    coverage_score: float
    diversity_score: float
    total: float

    def as_dict(self) -> dict[str, float | int]:
        return {
            "viableGroupCount": self.viable_group_count,
            "desiredGroupCount": self.desired_group_count,
            "quantityScore": self.quantity_score,
            "coverageScore": self.coverage_score,
            "diversityScore": self.diversity_score,
            "total": self.total,
        }


@dataclass(frozen=True)
class SimAction:
    action_type: int
    wait_duration_index: int | None = None
    group_index: int | None = None
    operation_index: int | None = None
    entity_index: int | None = None
    user_index: int | None = None
    group_id: str | None = None
    entity_id: str | None = None
    user_id: str | None = None

    @property
    def name(self) -> str:
        return MaskedHierarchicalActorCritic.ACTION_TYPES[self.action_type]

    def signature(self) -> tuple[Any, ...]:
        return (
            self.action_type,
            self.wait_duration_index,
            self.group_id,
            self.operation_index,
            self.entity_id,
            self.user_id,
        )

    def as_dict(self) -> dict[str, Any]:
        result: dict[str, Any] = {"action": self.name}
        if self.wait_duration_index is not None:
            result["waitMinutes"] = MaskedHierarchicalActorCritic.WAIT_MINUTES[self.wait_duration_index]
        if self.group_id is not None:
            result["groupId"] = self.group_id
        if self.operation_index is not None:
            result["operation"] = MaskedHierarchicalActorCritic.OPERATIONS[self.operation_index]
        if self.entity_id is not None:
            result["entityId"] = self.entity_id
        if self.user_id is not None:
            result["userId"] = self.user_id
        return result


@dataclass(frozen=True)
class PolicyObservation:
    context: Tensor
    group_candidates: Tensor
    entity_candidates: Tensor
    user_candidates: Tensor
    action_mask: Tensor
    wait_mask: Tensor
    operation_mask: Tensor
    group_mask: Tensor
    entity_mask: Tensor
    user_mask: Tensor
    group_ids: tuple[str, ...]
    entity_ids: tuple[str, ...]
    user_ids: tuple[str, ...]
    actions: tuple[SimAction, ...]
    graph_input: OnlineGraphInput | None

    def to(self, device: torch.device | str) -> "PolicyObservation":
        return PolicyObservation(
            context=self.context.to(device),
            group_candidates=self.group_candidates.to(device),
            entity_candidates=self.entity_candidates.to(device),
            user_candidates=self.user_candidates.to(device),
            action_mask=self.action_mask.to(device),
            wait_mask=self.wait_mask.to(device),
            operation_mask=self.operation_mask.to(device),
            group_mask=self.group_mask.to(device),
            entity_mask=self.entity_mask.to(device),
            user_mask=self.user_mask.to(device),
            group_ids=self.group_ids,
            entity_ids=self.entity_ids,
            user_ids=self.user_ids,
            actions=self.actions,
            graph_input=self.graph_input.to(device) if self.graph_input is not None else None,
        )


class ConcreteActionDistribution:
    """按动作树因子化采样，不构造或归一化扁平的具体动作全集。"""

    def __init__(self, output: PolicyOutput, observation: PolicyObservation, *, mask_device=None) -> None:
        if output.action_type_logits.shape[0] != 1:
            raise ValueError("online simulation currently expects batch size 1")
        self.output = output
        self.observation = observation
        self.actions = observation.actions
        if not self.actions:
            raise ValueError("at least one concrete action is required")
        device = mask_device if mask_device is not None else output.action_type_logits.device
        self.type_mask = torch.zeros(output.action_type_logits.shape[1], dtype=torch.bool, device=device)
        self.wait_mask = torch.zeros(output.wait_duration_logits.shape[1], dtype=torch.bool, device=device)
        self.create_entity_mask = torch.zeros(output.entity_pointer_logits.shape[1], dtype=torch.bool, device=device)
        group_count = output.group_pointer_logits.shape[1]
        entity_count = output.entity_pointer_logits.shape[1]
        user_count = output.user_pointer_logits.shape[1]
        operation_count = output.operation_logits.shape[1]
        self.edit_group_mask = torch.zeros(group_count, dtype=torch.bool, device=device)
        self.edit_operation_mask = torch.zeros(
            group_count, operation_count, dtype=torch.bool, device=device
        )
        self.edit_entity_mask = torch.zeros(
            group_count, operation_count, entity_count, dtype=torch.bool, device=device
        )
        self.show_group_mask = torch.zeros(group_count, dtype=torch.bool, device=device)
        self.show_user_mask = torch.zeros(
            group_count, user_count, dtype=torch.bool, device=device
        )
        self._index_by_parameters: dict[tuple[int | None, ...], int] = {}
        type_indexes: list[int] = []
        wait_indexes: list[int] = []
        create_entity_indexes: list[int] = []
        edit_group_indexes: list[int] = []
        edit_operation_indexes: list[int] = []
        edit_entity_indexes: list[int] = []
        show_group_indexes: list[int] = []
        show_user_indexes: list[int] = []
        for action_index, action in enumerate(self.actions):
            type_indexes.append(action.action_type)
            if action.action_type == 0:
                assert action.wait_duration_index is not None
                wait_indexes.append(action.wait_duration_index)
            elif action.action_type == 1:
                assert action.entity_index is not None
                create_entity_indexes.append(action.entity_index)
            elif action.action_type == 2:
                assert action.group_index is not None and action.operation_index is not None
                assert action.entity_index is not None
                edit_group_indexes.append(action.group_index)
                edit_operation_indexes.append(action.operation_index)
                edit_entity_indexes.append(action.entity_index)
            elif action.action_type == 3:
                assert action.group_index is not None and action.user_index is not None
                show_group_indexes.append(action.group_index)
                show_user_indexes.append(action.user_index)
            else:
                raise ValueError(f"unknown action type: {action.action_type}")
            parameters = (
                action.action_type,
                action.wait_duration_index,
                action.group_index,
                action.operation_index,
                action.entity_index,
                action.user_index,
            )
            self._index_by_parameters[parameters] = action_index
        self.type_mask[type_indexes] = True
        self.wait_mask[wait_indexes] = True
        self.create_entity_mask[create_entity_indexes] = True
        if edit_group_indexes:
            edit_group_tensor = torch.tensor(edit_group_indexes, device=device)
            edit_operation_tensor = torch.tensor(edit_operation_indexes, device=device)
            edit_entity_tensor = torch.tensor(edit_entity_indexes, device=device)
            self.edit_group_mask[edit_group_tensor] = True
            self.edit_operation_mask[edit_group_tensor, edit_operation_tensor] = True
            self.edit_entity_mask[
                edit_group_tensor, edit_operation_tensor, edit_entity_tensor
            ] = True
        if show_group_indexes:
            show_group_tensor = torch.tensor(show_group_indexes, device=device)
            show_user_tensor = torch.tensor(show_user_indexes, device=device)
            self.show_group_mask[show_group_tensor] = True
            self.show_user_mask[show_group_tensor, show_user_tensor] = True

    @staticmethod
    def _distribution(
        logits: Tensor,
        mask: Tensor,
        *,
        temperature: float = 1.0,
        top_k: int | None = None,
    ) -> torch.distributions.Categorical:
        if not bool(mask.any()):
            raise ValueError("factorized action branch has no valid option")
        if temperature <= 0:
            raise ValueError("temperature must be positive")
        if top_k is not None and top_k < 1:
            raise ValueError("top_k must be positive when provided")
        constrained_mask = mask.clone()
        valid_count = int(mask.sum().item())
        if top_k is not None and top_k < valid_count:
            masked_logits = logits.masked_fill(~mask, torch.finfo(logits.dtype).min)
            retained = torch.topk(masked_logits, k=top_k).indices
            constrained_mask.zero_()
            constrained_mask[retained] = True
        return torch.distributions.Categorical(
            logits=(logits / temperature).masked_fill(
                ~constrained_mask, torch.finfo(logits.dtype).min
            )
        )

    @staticmethod
    def _pick(
        distribution: torch.distributions.Categorical,
        deterministic: bool,
        generator: torch.Generator | None = None,
    ) -> Tensor:
        if deterministic:
            return distribution.logits.argmax()
        if generator is None:
            return distribution.sample()
        return torch.multinomial(
            distribution.probs,
            num_samples=1,
            replacement=True,
            generator=generator,
        ).squeeze(0)

    def _operation_logits(self, group_index: int) -> Tensor:
        if self.output.group_operation_logits is not None:
            return self.output.group_operation_logits[0, group_index]
        return self.output.operation_logits[0]

    def _edit_entity_logits(self, group_index: int, operation_index: int) -> Tensor:
        if self.output.edit_entity_logits is not None:
            return self.output.edit_entity_logits[0, group_index, operation_index]
        return self.output.entity_pointer_logits[0]

    def _show_user_logits(self, group_index: int) -> Tensor:
        if self.output.show_user_logits is not None:
            return self.output.show_user_logits[0, group_index]
        return self.output.user_pointer_logits[0]

    @staticmethod
    def _masked_probabilities_and_entropy(logits: Tensor, mask: Tensor) -> tuple[Tensor, Tensor]:
        valid_rows = mask.any(dim=-1, keepdim=True)
        safe_mask = mask.clone()
        if torch.any(~valid_rows):
            safe_mask[..., 0] = safe_mask[..., 0] | ~valid_rows.squeeze(-1)
        masked = logits.masked_fill(~safe_mask, torch.finfo(logits.dtype).min)
        log_probabilities = torch.log_softmax(masked, dim=-1)
        probabilities = log_probabilities.exp() * safe_mask.to(logits.dtype)
        probabilities = probabilities * valid_rows.to(logits.dtype)
        entropy = -(probabilities * log_probabilities).sum(dim=-1)
        return probabilities, entropy

    def _log_probability(self, action: SimAction) -> Tensor:
        type_distribution = self._distribution(self.output.action_type_logits[0], self.type_mask)
        action_type = torch.tensor(action.action_type, device=self.output.value.device)
        result = type_distribution.log_prob(action_type)
        if action.action_type == 0:
            assert action.wait_duration_index is not None
            branch = self._distribution(self.output.wait_duration_logits[0], self.wait_mask)
            result = result + branch.log_prob(torch.tensor(action.wait_duration_index, device=result.device))
        elif action.action_type == 1:
            assert action.entity_index is not None
            branch = self._distribution(self.output.entity_pointer_logits[0], self.create_entity_mask)
            result = result + branch.log_prob(torch.tensor(action.entity_index, device=result.device))
        elif action.action_type == 2:
            assert action.group_index is not None and action.operation_index is not None
            assert action.entity_index is not None
            group_distribution = self._distribution(
                self.output.group_pointer_logits[0], self.edit_group_mask
            )
            result = result + group_distribution.log_prob(
                torch.tensor(action.group_index, device=result.device)
            )
            operation_distribution = self._distribution(
                self._operation_logits(action.group_index),
                self.edit_operation_mask[action.group_index],
            )
            result = result + operation_distribution.log_prob(
                torch.tensor(action.operation_index, device=result.device)
            )
            entity_distribution = self._distribution(
                self._edit_entity_logits(action.group_index, action.operation_index),
                self.edit_entity_mask[action.group_index, action.operation_index],
            )
            result = result + entity_distribution.log_prob(
                torch.tensor(action.entity_index, device=result.device)
            )
        elif action.action_type == 3:
            assert action.group_index is not None and action.user_index is not None
            group_distribution = self._distribution(
                self.output.group_pointer_logits[0], self.show_group_mask
            )
            result = result + group_distribution.log_prob(
                torch.tensor(action.group_index, device=result.device)
            )
            user_distribution = self._distribution(
                self._show_user_logits(action.group_index), self.show_user_mask[action.group_index]
            )
            result = result + user_distribution.log_prob(
                torch.tensor(action.user_index, device=result.device)
            )
        return result

    def entropy(self) -> Tensor:
        """用熵的链式法则精确计算具体动作联合分布的熵。"""

        type_probabilities, entropy = self._masked_probabilities_and_entropy(
            self.output.action_type_logits[0], self.type_mask
        )
        if bool(self.wait_mask.any()):
            _, wait_entropy = self._masked_probabilities_and_entropy(
                self.output.wait_duration_logits[0], self.wait_mask
            )
            entropy = entropy + type_probabilities[0] * wait_entropy
        if bool(self.create_entity_mask.any()):
            _, create_entropy = self._masked_probabilities_and_entropy(
                self.output.entity_pointer_logits[0], self.create_entity_mask
            )
            entropy = entropy + type_probabilities[1] * create_entropy
        if bool(self.edit_group_mask.any()):
            group_probabilities, group_entropy = self._masked_probabilities_and_entropy(
                self.output.group_pointer_logits[0], self.edit_group_mask
            )
            operation_logits = (
                self.output.group_operation_logits[0]
                if self.output.group_operation_logits is not None
                else self.output.operation_logits[0]
                .unsqueeze(0)
                .expand(self.edit_operation_mask.shape[0], -1)
            )
            operation_probabilities, operation_entropy = self._masked_probabilities_and_entropy(
                operation_logits, self.edit_operation_mask
            )
            edit_entity_logits = (
                self.output.edit_entity_logits[0]
                if self.output.edit_entity_logits is not None
                else self.output.entity_pointer_logits[0]
                .reshape(1, 1, -1)
                .expand(*self.edit_entity_mask.shape)
            )
            _, entity_entropy = self._masked_probabilities_and_entropy(
                edit_entity_logits, self.edit_entity_mask
            )
            per_group_entropy = operation_entropy + (
                operation_probabilities * entity_entropy
            ).sum(dim=-1)
            conditional_entropy = group_entropy + (
                group_probabilities * per_group_entropy
            ).sum(dim=-1)
            entropy = entropy + type_probabilities[2] * conditional_entropy
        if bool(self.show_group_mask.any()):
            group_probabilities, group_entropy = self._masked_probabilities_and_entropy(
                self.output.group_pointer_logits[0], self.show_group_mask
            )
            show_user_logits = (
                self.output.show_user_logits[0]
                if self.output.show_user_logits is not None
                else self.output.user_pointer_logits[0]
                .unsqueeze(0)
                .expand(self.show_user_mask.shape[0], -1)
            )
            _, user_entropy = self._masked_probabilities_and_entropy(
                show_user_logits, self.show_user_mask
            )
            conditional_entropy = group_entropy + (
                group_probabilities * user_entropy
            ).sum(dim=-1)
            entropy = entropy + type_probabilities[3] * conditional_entropy
        return entropy

    def sample(
        self,
        deterministic: bool = False,
        *,
        temperature: float = 1.0,
        top_k: int | None = None,
        generator: torch.Generator | None = None,
        calculate_entropy: bool = True,
    ) -> tuple[int, SimAction, Tensor, Tensor]:
        """从合法动作树采样。

        ``temperature`` 与 ``top_k`` 会逐层应用，因此非法动作永远不会被重新放入
        候选集合；传入固定种子的 ``generator`` 可得到可复现但非 argmax 的解码。
        """

        distribution_args = {"temperature": temperature, "top_k": top_k}
        type_distribution = self._distribution(
            self.output.action_type_logits[0], self.type_mask, **distribution_args
        )
        action_type = int(self._pick(type_distribution, deterministic, generator).item())
        wait_index = group_index = operation_index = entity_index = user_index = None
        if action_type == 0:
            branch = self._distribution(
                self.output.wait_duration_logits[0], self.wait_mask, **distribution_args
            )
            wait_index = int(self._pick(branch, deterministic, generator).item())
        elif action_type == 1:
            branch = self._distribution(
                self.output.entity_pointer_logits[0], self.create_entity_mask, **distribution_args
            )
            entity_index = int(self._pick(branch, deterministic, generator).item())
        elif action_type == 2:
            group_distribution = self._distribution(
                self.output.group_pointer_logits[0], self.edit_group_mask, **distribution_args
            )
            group_index = int(self._pick(group_distribution, deterministic, generator).item())
            operation_distribution = self._distribution(
                self._operation_logits(group_index),
                self.edit_operation_mask[group_index],
                **distribution_args,
            )
            operation_index = int(
                self._pick(operation_distribution, deterministic, generator).item()
            )
            entity_distribution = self._distribution(
                self._edit_entity_logits(group_index, operation_index),
                self.edit_entity_mask[group_index, operation_index],
                **distribution_args,
            )
            entity_index = int(self._pick(entity_distribution, deterministic, generator).item())
        elif action_type == 3:
            group_distribution = self._distribution(
                self.output.group_pointer_logits[0], self.show_group_mask, **distribution_args
            )
            group_index = int(self._pick(group_distribution, deterministic, generator).item())
            user_distribution = self._distribution(
                self._show_user_logits(group_index),
                self.show_user_mask[group_index],
                **distribution_args,
            )
            user_index = int(self._pick(user_distribution, deterministic, generator).item())
        parameters = (
            action_type,
            wait_index,
            group_index,
            operation_index,
            entity_index,
            user_index,
        )
        index_value = self._index_by_parameters[parameters]
        action = self.actions[index_value]
        entropy = self.entropy() if calculate_entropy else self.output.value.new_zeros(())
        return index_value, action, self._log_probability(action), entropy

    def evaluate(self, action_index: int) -> tuple[Tensor, Tensor]:
        if not 0 <= action_index < len(self.actions):
            raise IndexError("concrete action index out of range")
        return self._log_probability(self.actions[action_index]), self.entropy()

    def probabilities(self) -> Tensor:
        """仅供测试和诊断；训练与采样不会展开联合动作概率。"""

        return torch.stack([self._log_probability(action).exp() for action in self.actions])


def policy_forward(policy: torch.nn.Module, observation: PolicyObservation) -> PolicyOutput:
    forward_observation = getattr(policy, "forward_observation", None)
    if forward_observation is not None:
        return forward_observation(observation)
    return policy(
        observation.context,
        observation.group_candidates,
        observation.entity_candidates,
        observation.user_candidates,
        action_mask=observation.action_mask,
        wait_mask=observation.wait_mask,
        operation_mask=observation.operation_mask,
        group_mask=observation.group_mask,
        entity_mask=observation.entity_mask,
        user_mask=observation.user_mask,
    )


class OnlineMatchingSimulator:
    """随机用户群体上的事件驱动在线训练环境。"""

    graph_node_types = ONLINE_NODE_TYPES
    graph_relations = ONLINE_RELATIONS

    @property
    def wait_minutes(self) -> tuple[int, ...]:
        return tuple(self.schema["ppo"]["waitMinutes"])

    def __init__(self, config: OnlineSimulatorConfig, schema: dict[str, Any] | None = None) -> None:
        config.validate()
        self.config = config
        self.schema = schema or load_default_schema()
        self.catalog: dict[str, list[str]] = self.schema["activityCatalog"]
        self.project_to_category = {
            project: category
            for category, projects in self.catalog.items()
            for project in projects
        }
        self.projects = tuple(self.project_to_category)
        self.keyword_pools: dict[str, list[str]] = self.schema["keywordPools"]
        self.episode_index = -1
        self.rng = random.Random(config.seed)
        self.core = CandidateGroupEnvironment(
            max_posts_per_group=self.schema["candidateGroup"]["maxPostsPerCandidateGroup"],
            repeat_show_cooldown=config.repeat_show_cooldown_steps,
        )
        self.users: dict[str, SimulatedUser] = {}
        self.entities: dict[str, SimulatedEntity] = {}
        self.pending_responses: list[PendingResponse] = []
        self.formal_members: dict[str, set[str]] = defaultdict_set()
        self.established_groups: set[str] = set()
        self.blocked_pairs: set[tuple[str, str]] = set()
        self.current_step = 0
        self.user_counter = 0
        self.entity_counter = 0
        self.arrival_rate_per_hour = config.arrival_rate_per_hour_min
        self.metrics: CounterLike = CounterLike()
        self.last_observation: PolicyObservation | None = None

    def fork(self, config: OnlineSimulatorConfig, *, for_evaluation: bool = False):
        return type(self)(config, self.schema)

    def reset(self, seed: int | None = None) -> PolicyObservation:
        self.episode_index += 1
        episode_seed = seed if seed is not None else self.config.seed + self.episode_index * 1009
        self.rng = random.Random(episode_seed)
        self.core = CandidateGroupEnvironment(
            max_posts_per_group=self.schema["candidateGroup"]["maxPostsPerCandidateGroup"],
            repeat_show_cooldown=self.config.repeat_show_cooldown_steps,
        )
        self.users = {}
        self.entities = {}
        self.pending_responses = []
        self.formal_members = defaultdict_set()
        self.established_groups = set()
        self.blocked_pairs = set()
        self.current_step = 0
        self.user_counter = 0
        self.entity_counter = 0
        self.arrival_rate_per_hour = self.rng.uniform(
            self.config.arrival_rate_per_hour_min,
            self.config.arrival_rate_per_hour_max,
        )
        self.metrics = CounterLike()
        initial_users = self.rng.randint(self.config.initial_users_min, self.config.initial_users_max)
        for _ in range(initial_users):
            self._arrive_user()
        self._create_random_blocks()
        return self.observe()

    def _sample_poisson(self, expectation: float) -> int:
        threshold = math.exp(-expectation)
        product = 1.0
        count = 0
        while product > threshold:
            count += 1
            product *= self.rng.random()
        return count - 1

    def _arrival_multiplier(self) -> float:
        minute_of_day = (8 * 60 + self.current_step * self.config.base_step_minutes) % (24 * 60)
        hour = minute_of_day / 60.0
        if 0 <= hour < 7:
            return 0.25
        if 11 <= hour < 14 or 17 <= hour < 22:
            return 1.45
        return 0.85

    def _arrive_user(self) -> None:
        if self.active_user_count >= self.config.maximum_active_users:
            return
        self.user_counter += 1
        user_id = f"sim-user-{self.user_counter:06d}"
        preferred_count = self.rng.randint(1, 4)
        user = SimulatedUser(
            user_id=user_id,
            arrival_step=self.current_step,
            preferred_projects=tuple(self.rng.sample(self.projects, preferred_count)),
            patience_steps=self.rng.randint(18, 180),
            base_acceptance_probability=self.rng.betavariate(4, 3),
            ignore_probability=self.rng.betavariate(1.5, 8),
            response_delay_steps=max(1, int(self.rng.lognormvariate(1.1, 0.65))),
            exit_probability_per_hour=self.rng.betavariate(1.2, 40),
            merge_acceptance_probability=self.rng.betavariate(5, 2.5),
        )
        self.users[user_id] = user
        self._create_entity_for_user(user)
        self.metrics.increment("arrivals")

    def _create_entity_for_user(self, user: SimulatedUser) -> None:
        self.entity_counter += 1
        entity_type = "INTENT" if self.rng.random() < 0.62 else "POST"
        prefix = "intent" if entity_type == "INTENT" else "post"
        entity_id = f"sim-{prefix}-{self.entity_counter:06d}"
        project = self.rng.choice(user.preferred_projects) if self.rng.random() < 0.75 else self.rng.choice(self.projects)
        category = self.project_to_category[project]
        start_step = self.current_step + self.rng.randint(6, 288)
        duration_steps = self.rng.choice((6, 12, 18, 24, 36))
        minimum_people = self.rng.randint(2, 4)
        maximum_people = self.rng.randint(minimum_people, min(10, minimum_people + 5))
        keyword_count = self.rng.randint(1, min(5, len(self.keyword_pools[category])))
        entity = SimulatedEntity(
            entity_id=entity_id,
            entity_type=entity_type,
            owner_user_id=user.user_id,
            activity_category=category,
            activity_project=project,
            keywords=tuple(self.rng.sample(self.keyword_pools[category], keyword_count)),
            window_start_step=start_step,
            window_end_step=start_step + duration_steps,
            deadline_step=min(start_step - 1, self.current_step + self.rng.randint(12, 144)),
            minimum_people=minimum_people,
            maximum_people=maximum_people,
            organizer_willingness=(entity_type == "POST" or self.rng.random() < 0.58),
            current_member_ids=(user.user_id,),
        )
        self.entities[entity_id] = entity
        user.entity_ids.append(entity_id)
        self.core.register_entity(
            Entity(
                entity_id=entity_id,
                owner_user_id=user.user_id,
                school_id=self.config.school_id,
                kind=EntityKind.INTENT if entity_type == "INTENT" else EntityKind.POST,
                participant_user_ids=(),
            )
        )

    def _create_random_blocks(self) -> None:
        active_ids = [user.user_id for user in self.users.values() if user.active]
        for _ in range(max(1, len(active_ids) // 12)):
            if len(active_ids) >= 2:
                self.blocked_pairs.add(tuple(sorted(self.rng.sample(active_ids, 2))))

    @property
    def active_user_count(self) -> int:
        return sum(user.active and user.committed_group_id is None for user in self.users.values())

    def _is_entity_selectable(self, entity_id: str) -> bool:
        entity = self.entities.get(entity_id)
        core_entity = self.core.entities.get(entity_id)
        if entity is None or core_entity is None:
            return False
        user = self.users[entity.owner_user_id]
        return (
            entity.active
            and user.active
            and user.committed_group_id is None
            and core_entity.active
            and not core_entity.committed
            and not core_entity.merged
            and entity.deadline_step > self.current_step
        )

    def _pair_time_score(self, left: SimulatedEntity, right: SimulatedEntity) -> float:
        overlap = max(
            0,
            min(left.window_end_step, right.window_end_step)
            - max(left.window_start_step, right.window_start_step),
        )
        if overlap > 0:
            return 0.65 + 0.35 * (1.0 - math.exp(-overlap / 18.0))
        if left.window_end_step <= right.window_start_step:
            gap = right.window_start_step - left.window_end_step
        else:
            gap = left.window_start_step - right.window_end_step
        return 0.65 * math.exp(-(gap * self.config.base_step_minutes) / 120.0)

    @staticmethod
    def _keyword_score(left: SimulatedEntity, right: SimulatedEntity) -> float:
        left_keywords = set(left.keywords)
        right_keywords = set(right.keywords)
        return len(left_keywords & right_keywords) / max(1, len(left_keywords | right_keywords))

    def _entity_compatibility(self, left: SimulatedEntity, right: SimulatedEntity) -> float:
        project = 1.0 if left.activity_project == right.activity_project else (
            0.45 if left.activity_category == right.activity_category else 0.0
        )
        score = 0.5 * project + 0.32 * self._pair_time_score(left, right) + 0.18 * self._keyword_score(left, right)
        return max(0.0, min(1.0, score))

    def _can_add(self, group_id: str, entity_id: str) -> bool:
        if not self.core.can_add(group_id, entity_id) or not self._is_entity_selectable(entity_id):
            return False
        group_user_ids = self.core.group_user_ids(group_id)
        entity_user_ids = self.core.entities[entity_id].user_ids
        for left in group_user_ids:
            for right in entity_user_ids:
                if left != right and tuple(sorted((left, right))) in self.blocked_pairs:
                    return False
        combined_users = group_user_ids | entity_user_ids
        entity_ids = [*self.core.groups[group_id].entity_ids, entity_id]
        maximum_capacity = min(self.entities[item].maximum_people for item in entity_ids)
        return len(combined_users) <= maximum_capacity

    @staticmethod
    def _stable_bucket(value: str, buckets: int) -> int:
        return int.from_bytes(hashlib.sha256(value.encode("utf-8")).digest()[:4], "big") % buckets

    def _entity_embedding(self, entity: SimulatedEntity) -> Tensor:
        vector = torch.zeros(self.config.embedding_dim, dtype=torch.float32)
        vector[self._stable_bucket(f"category:{entity.activity_category}", 16)] = 1.0
        vector[16 + self._stable_bucket(f"project:{entity.activity_project}", 32)] = 1.0
        for keyword in entity.keywords:
            vector[48 + self._stable_bucket(f"keyword:{keyword}", 32)] += 1.0 / len(entity.keywords)
        vector[80] = 1.0 if entity.entity_type == "POST" else 0.0
        vector[81] = float(entity.organizer_willingness)
        vector[82] = entity.minimum_people / 10.0
        vector[83] = entity.maximum_people / 10.0
        vector[84] = len(set(entity.current_member_ids)) / 10.0
        vector[85] = min(1.0, max(0.0, (entity.deadline_step - self.current_step) / 144.0))
        vector[86] = min(1.0, max(0.0, (entity.window_start_step - self.current_step) / 288.0))
        vector[87] = float(self._is_entity_selectable(entity.entity_id))
        return vector

    def _user_embedding(self, user: SimulatedUser) -> Tensor:
        vector = torch.zeros(self.config.embedding_dim, dtype=torch.float32)
        for project in user.preferred_projects:
            vector[16 + self._stable_bucket(f"project:{project}", 32)] += 1.0 / len(user.preferred_projects)
        vector[80] = min(1.0, (self.current_step - user.arrival_step) / 180.0)
        vector[81] = min(1.0, user.exposure_count / 10.0)
        vector[82] = float(user.active)
        vector[83] = float(user.committed_group_id is not None)
        vector[84] = min(
            1.0,
            sum(
                user.user_id in self.core.group_user_ids(group.group_id)
                for group in self.core.groups.values()
                if group.status == GroupStatus.ACTIVE
            )
            / 10.0,
        )
        return vector

    def _group_embedding(self, group_id: str) -> Tensor:
        group = self.core.groups[group_id]
        embeddings = [self._entity_embedding(self.entities[entity_id]) for entity_id in group.entity_ids]
        vector = torch.stack(embeddings).mean(dim=0)
        vector = vector.clone()
        vector[88] = len(group.entity_ids) / 10.0
        vector[89] = len(self.core.group_post_ids(group_id)) / 3.0
        vector[90] = len(self.core.group_user_ids(group_id)) / 10.0
        vector[91] = min(1.0, group.version / 20.0)
        vector[92] = min(1.0, len(group.shown_at_step) / 10.0)
        return vector

    @staticmethod
    def _pad_embeddings(values: list[Tensor], maximum: int, dimension: int) -> tuple[Tensor, Tensor]:
        matrix = torch.zeros(1, maximum, dimension, dtype=torch.float32)
        mask = torch.zeros(1, maximum, dtype=torch.bool)
        for index, value in enumerate(values[:maximum]):
            matrix[0, index] = value
            mask[0, index] = True
        # 网络各指针头要求至少一个合法位置；动态动作集合不会引用这个哑位置。
        if not mask.any():
            mask[0, 0] = True
        return matrix, mask

    def _focus_entity(self) -> SimulatedEntity | None:
        selectable = [entity for entity in self.entities.values() if self._is_entity_selectable(entity.entity_id)]
        if not selectable:
            return None
        return max(
            selectable,
            key=lambda entity: self.current_step - self.users[entity.owner_user_id].arrival_step,
        )

    def _candidate_entity_ids(self, focus: SimulatedEntity | None) -> tuple[str, ...]:
        selectable = [entity for entity in self.entities.values() if self._is_entity_selectable(entity.entity_id)]
        if focus is None:
            selectable.sort(key=lambda entity: entity.entity_id)
        else:
            selectable.sort(
                key=lambda entity: (
                    entity.entity_id != focus.entity_id,
                    -self._entity_compatibility(focus, entity),
                    entity.entity_id,
                )
            )
        return tuple(
            entity.entity_id for entity in selectable[: self.config.maximum_entity_candidates]
        )

    def _candidate_group_ids(self) -> tuple[str, ...]:
        groups = [group for group in self.core.groups.values() if group.status == GroupStatus.ACTIVE and group.entity_ids]
        groups.sort(
            key=lambda group: (
                -len(self.core.group_user_ids(group.group_id)),
                len(group.shown_at_step),
                group.group_id,
            )
        )
        return tuple(group.group_id for group in groups[: self.config.maximum_group_candidates])

    def _candidate_group_potential(self) -> CandidateGroupPotential:
        active_entity_ids = {
            entity_id for entity_id in self.entities if self._is_entity_selectable(entity_id)
        }
        desired_group_count = min(
            self.config.maximum_group_candidates,
            max(1, math.ceil(len(active_entity_ids) / 3.0)),
        )
        unique_signatures: dict[frozenset[str], str] = {}
        for group in self.core.groups.values():
            if group.status != GroupStatus.ACTIVE:
                continue
            signature = frozenset(
                entity_id
                for entity_id in group.entity_ids
                if entity_id in active_entity_ids
            )
            if len(signature) < 2:
                continue
            if not self._viable_group(signature):
                continue
            user_ids = {
                user_id
                for entity_id in signature
                for user_id in self.core.entities[entity_id].user_ids
            }
            if len(user_ids) < 2:
                continue
            unique_signatures.setdefault(signature, group.group_id)

        signatures = tuple(unique_signatures)
        viable_group_count = len(signatures)
        quantity_score = min(1.0, viable_group_count / desired_group_count)
        covered_entities = set().union(*signatures) if signatures else set()
        coverage_score = len(covered_entities) / max(1, len(active_entity_ids))
        if viable_group_count < 2:
            diversity_score = 0.0
        else:
            distances = [
                1.0 - len(left & right) / max(1, len(left | right))
                for left_index, left in enumerate(signatures)
                for right in signatures[left_index + 1 :]
            ]
            diversity_score = sum(distances) / len(distances)

        reward_config = self.schema["ppo"]["reward"]
        total = (
            reward_config["candidateGroupQuantityPotential"] * quantity_score
            + reward_config["candidateGroupCoveragePotential"] * coverage_score
            + reward_config["candidateGroupDiversityPotential"] * diversity_score
        )
        return CandidateGroupPotential(
            viable_group_count=viable_group_count,
            desired_group_count=desired_group_count,
            quantity_score=quantity_score,
            coverage_score=coverage_score,
            diversity_score=diversity_score,
            total=total,
        )

    def _viable_group(self, entity_ids: frozenset[str]) -> bool:
        return True

    def _has_actionable_demand(self) -> bool:
        """是否至少存在一对可以组成候选组的活跃需求。

        该判断只用于奖励塑形，不参与动作掩码：即使满足条件，30/120 分钟等待
        仍然是合法动作，策略可以在确有必要时承担惩罚后选择等待。
        """

        threshold = float(
            self.schema["ppo"]["softConstraintThresholds"][
                "actionableDemandCompatibility"
            ]
        )
        selectable = [
            self.entities[entity_id]
            for entity_id in self.entities
            if self._is_entity_selectable(entity_id)
        ]
        for left_index, left in enumerate(selectable):
            for right in selectable[left_index + 1 :]:
                if left.owner_user_id == right.owner_user_id:
                    continue
                if tuple(sorted((left.owner_user_id, right.owner_user_id))) in self.blocked_pairs:
                    continue
                combined_users = {
                    *left.current_member_ids,
                    *right.current_member_ids,
                    left.owner_user_id,
                    right.owner_user_id,
                }
                if len(combined_users) > min(left.maximum_people, right.maximum_people):
                    continue
                if self._entity_compatibility(left, right) >= threshold:
                    return True
        return False

    def _candidate_user_ids(self, group_ids: tuple[str, ...]) -> tuple[str, ...]:
        relevant: list[str] = []
        seen: set[str] = set()
        for group_id in group_ids:
            for user_id in sorted(self.core.group_user_ids(group_id)):
                if user_id not in seen and self.users[user_id].active and self.users[user_id].committed_group_id is None:
                    relevant.append(user_id)
                    seen.add(user_id)
        for user in sorted(self.users.values(), key=lambda item: (item.arrival_step, item.user_id)):
            if user.user_id not in seen and user.active and user.committed_group_id is None:
                relevant.append(user.user_id)
                seen.add(user.user_id)
        return tuple(relevant[: self.config.maximum_user_candidates])

    def _build_actions(
        self,
        group_ids: tuple[str, ...],
        entity_ids: tuple[str, ...],
        user_ids: tuple[str, ...],
    ) -> tuple[SimAction, ...]:
        actions: list[SimAction] = [
            SimAction(action_type=0, wait_duration_index=index)
            for index in range(len(self.wait_minutes))
        ]
        singleton_entity_ids = {
            group.entity_ids[0] for group in self.core.groups.values()
            if group.status == GroupStatus.ACTIVE and len(group.entity_ids) == 1
        }
        pending_responses = {(item.group_id, item.user_id) for item in self.pending_responses}
        for entity_index, entity_id in enumerate(entity_ids):
            if self._is_entity_selectable(entity_id) and entity_id not in singleton_entity_ids:
                actions.append(
                    SimAction(
                        action_type=1,
                        entity_index=entity_index,
                        entity_id=entity_id,
                    )
                )
        for group_index, group_id in enumerate(group_ids):
            group = self.core.groups[group_id]
            for entity_index, entity_id in enumerate(entity_ids):
                if self._can_add(group_id, entity_id):
                    actions.append(
                        SimAction(
                            action_type=2,
                            group_index=group_index,
                            operation_index=0,
                            entity_index=entity_index,
                            group_id=group_id,
                            entity_id=entity_id,
                        )
                    )
                if entity_id in group.entity_ids and len(group.entity_ids) > 1:
                    actions.append(
                        SimAction(
                            action_type=2,
                            group_index=group_index,
                            operation_index=1,
                            entity_index=entity_index,
                            group_id=group_id,
                            entity_id=entity_id,
                        )
                    )
            member_ids = self.core.group_user_ids(group_id)
            if len(member_ids) < 2:
                continue
            for user_index, user_id in enumerate(user_ids):
                if (
                    user_id in member_ids
                    and (group_id, user_id) not in pending_responses
                    and self.core.can_show(group_id, user_id)
                    and self._can_expose(group_id, user_id)
                ):
                    actions.append(
                        SimAction(
                            action_type=3,
                            group_index=group_index,
                            user_index=user_index,
                            group_id=group_id,
                            user_id=user_id,
                        )
                    )
        return tuple(actions)

    def _can_expose(self, group_id: str, user_id: str) -> bool:
        return True

    def _on_show(self, group_id: str, user: SimulatedUser) -> tuple[PendingResponse | None, float]:
        return PendingResponse(self.current_step + user.response_delay_steps, group_id, user.user_id), 0.0

    def _extend_graph(self, node_features, relation_edges, user_indexes, entity_indexes, activity_indexes):
        return None

    def _pair_features(self, focus: SimulatedEntity, candidate: SimulatedEntity) -> list[float]:
        return [
            float(focus.activity_project == candidate.activity_project),
            float(focus.activity_category == candidate.activity_category),
            self._pair_time_score(focus, candidate),
            self._keyword_score(focus, candidate),
            min(focus.maximum_people, candidate.maximum_people) / 10.0,
            float(focus.organizer_willingness or candidate.organizer_willingness),
        ]

    def _build_graph_input(
        self,
        focus: SimulatedEntity | None,
        entity_ids: tuple[str, ...],
        group_ids: tuple[str, ...],
        user_ids: tuple[str, ...],
    ) -> OnlineGraphInput:
        graph_entity_ids: list[str] = list(entity_ids)
        seen_entities = set(graph_entity_ids)
        if focus is not None and focus.entity_id not in seen_entities:
            graph_entity_ids.append(focus.entity_id)
            seen_entities.add(focus.entity_id)
        for group_id in group_ids:
            for entity_id in self.core.groups[group_id].entity_ids:
                if entity_id not in seen_entities:
                    graph_entity_ids.append(entity_id)
                    seen_entities.add(entity_id)

        graph_user_ids = list(user_ids)
        seen_users = set(graph_user_ids)
        for entity_id in graph_entity_ids:
            owner_user_id = self.entities[entity_id].owner_user_id
            if owner_user_id not in seen_users:
                graph_user_ids.append(owner_user_id)
                seen_users.add(owner_user_id)

        node_features: dict[str, list[Tensor]] = {
            node_type: [torch.zeros(self.config.embedding_dim, dtype=torch.float32)]
            for node_type in self.graph_node_types
        }
        user_indexes: dict[str, int] = {}
        for user_id in graph_user_ids:
            user_indexes[user_id] = len(node_features["user"])
            node_features["user"].append(self._user_embedding(self.users[user_id]))

        activity_indexes: dict[str, int] = {}
        keyword_indexes: dict[str, int] = {}
        entity_indexes: dict[str, tuple[int, int]] = {}
        relation_edges: dict[tuple[str, str, str], tuple[list[int], list[int]]] = {
            relation: ([], []) for relation in self.graph_relations
        }

        for entity_id in graph_entity_ids:
            entity = self.entities[entity_id]
            node_type = "post" if entity.entity_type == "POST" else "intent"
            type_id = 1 if node_type == "post" else 0
            entity_index = len(node_features[node_type])
            entity_indexes[entity_id] = (type_id, entity_index)
            node_features[node_type].append(self._entity_embedding(entity))

            owner_index = user_indexes[entity.owner_user_id]
            publishes = ("user", "publishes", node_type)
            owned_by = (node_type, "owned_by", "user")
            relation_edges[publishes][0].append(owner_index)
            relation_edges[publishes][1].append(entity_index)
            relation_edges[owned_by][0].append(entity_index)
            relation_edges[owned_by][1].append(owner_index)

            activity_key = entity.activity_project
            if activity_key not in activity_indexes:
                activity_indexes[activity_key] = len(node_features["activity"])
                activity_vector = torch.zeros(self.config.embedding_dim, dtype=torch.float32)
                activity_vector[
                    self._stable_bucket(f"category:{entity.activity_category}", 16)
                ] = 1.0
                activity_vector[
                    16 + self._stable_bucket(f"project:{entity.activity_project}", 32)
                ] = 1.0
                node_features["activity"].append(activity_vector)
            activity_index = activity_indexes[activity_key]
            describes = ("activity", "describes", node_type)
            in_activity = (node_type, "in_activity", "activity")
            relation_edges[describes][0].append(activity_index)
            relation_edges[describes][1].append(entity_index)
            relation_edges[in_activity][0].append(entity_index)
            relation_edges[in_activity][1].append(activity_index)

            for keyword in entity.keywords:
                if keyword not in keyword_indexes:
                    keyword_indexes[keyword] = len(node_features["keyword"])
                    keyword_vector = torch.zeros(self.config.embedding_dim, dtype=torch.float32)
                    keyword_vector[48 + self._stable_bucket(f"keyword:{keyword}", 32)] = 1.0
                    node_features["keyword"].append(keyword_vector)
                keyword_index = keyword_indexes[keyword]
                keyword_describes = ("keyword", "describes", node_type)
                has_keyword = (node_type, "has_keyword", "keyword")
                relation_edges[keyword_describes][0].append(keyword_index)
                relation_edges[keyword_describes][1].append(entity_index)
                relation_edges[has_keyword][0].append(entity_index)
                relation_edges[has_keyword][1].append(keyword_index)

        position_pairs = self._extend_graph(
            node_features, relation_edges, user_indexes, entity_indexes, activity_indexes
        )
        graph = HeterogeneousGraph(
            node_features={
                node_type: torch.stack(features) for node_type, features in node_features.items()
            },
            edge_index={
                relation: torch.tensor([sources, targets], dtype=torch.long)
                if sources
                else torch.empty(2, 0, dtype=torch.long)
                for relation, (sources, targets) in relation_edges.items()
            },
        )

        candidate_entity_types = torch.full(
            (self.config.maximum_entity_candidates,), -1, dtype=torch.long
        )
        candidate_entity_indices = torch.zeros(
            self.config.maximum_entity_candidates, dtype=torch.long
        )
        pair_features = torch.zeros(
            self.config.maximum_entity_candidates, 6, dtype=torch.float32
        )
        pair_targets = torch.zeros(self.config.maximum_entity_candidates, dtype=torch.float32)
        for index, entity_id in enumerate(entity_ids):
            type_id, entity_index = entity_indexes[entity_id]
            candidate_entity_types[index] = type_id
            candidate_entity_indices[index] = entity_index
            if focus is not None:
                candidate = self.entities[entity_id]
                pair_features[index] = torch.tensor(
                    self._pair_features(focus, candidate),
                    dtype=torch.float32,
                )
                pair_targets[index] = self._entity_compatibility(focus, candidate)

        candidate_user_indices = torch.zeros(
            self.config.maximum_user_candidates, dtype=torch.long
        )
        for index, user_id in enumerate(user_ids):
            candidate_user_indices[index] = user_indexes[user_id]

        group_entity_types = torch.full(
            (self.config.maximum_group_candidates, self.config.maximum_group_entities),
            -1,
            dtype=torch.long,
        )
        group_entity_indices = torch.zeros_like(group_entity_types)
        group_entity_padding = torch.ones_like(group_entity_types, dtype=torch.bool)
        group_scalar_features = torch.zeros(
            self.config.maximum_group_candidates, 8, dtype=torch.float32
        )
        for group_index, group_id in enumerate(group_ids):
            group = self.core.groups[group_id]
            member_ids = group.entity_ids[: self.config.maximum_group_entities]
            for member_index, entity_id in enumerate(member_ids):
                type_id, entity_index = entity_indexes[entity_id]
                group_entity_types[group_index, member_index] = type_id
                group_entity_indices[group_index, member_index] = entity_index
                group_entity_padding[group_index, member_index] = False
            compatibility = (
                sum(
                    self._entity_compatibility(focus, self.entities[entity_id])
                    for entity_id in member_ids
                )
                / max(1, len(member_ids))
                if focus is not None
                else 0.0
            )
            maximum_capacity = min(self.entities[item].maximum_people for item in member_ids)
            group_scalar_features[group_index] = torch.tensor(
                [
                    len(member_ids) / self.config.maximum_group_entities,
                    len(self.core.group_post_ids(group_id)) / 3.0,
                    len(self.core.group_user_ids(group_id)) / 10.0,
                    min(1.0, group.version / 20.0),
                    min(1.0, len(group.shown_at_step) / 10.0),
                    compatibility,
                    min(1.0, len(self.core.group_user_ids(group_id)) / max(1, maximum_capacity)),
                    min(
                        1.0,
                        (
                            self.current_step
                            - min(
                                self.users[self.entities[item].owner_user_id].arrival_step
                                for item in member_ids
                            )
                        )
                        / 144.0,
                    ),
                ],
                dtype=torch.float32,
            )

        focus_type = -1
        focus_index = 0
        if focus is not None:
            focus_type, focus_index = entity_indexes[focus.entity_id]
        policy_scalars = torch.zeros(1, 24, dtype=torch.float32)
        policy_scalars[0, :8] = torch.tensor(
            [
                min(1.0, self.active_user_count / self.config.maximum_active_users),
                min(1.0, len(entity_ids) / self.config.maximum_entity_candidates),
                min(1.0, len(group_ids) / self.config.maximum_group_candidates),
                min(1.0, len(self.pending_responses) / 20.0),
                min(1.0, self.arrival_rate_per_hour / self.config.arrival_rate_per_hour_max),
                self.current_step / self.config.episode_steps,
                math.sin(2.0 * math.pi * self.current_step / 288.0),
                math.cos(2.0 * math.pi * self.current_step / 288.0),
            ],
            dtype=torch.float32,
        )
        return OnlineGraphInput(
            graph=graph,
            candidate_entity_types=candidate_entity_types,
            candidate_entity_indices=candidate_entity_indices,
            candidate_user_indices=candidate_user_indices,
            focus_entity_type=torch.tensor(focus_type, dtype=torch.long),
            focus_entity_index=torch.tensor(focus_index, dtype=torch.long),
            group_entity_types=group_entity_types,
            group_entity_indices=group_entity_indices,
            group_entity_padding=group_entity_padding,
            group_scalar_features=group_scalar_features,
            pair_features=pair_features,
            pair_targets=pair_targets,
            policy_scalar_features=policy_scalars,
            position_pairs=position_pairs,
        )

    def observe(self) -> PolicyObservation:
        self.core.current_step = self.current_step
        focus = self._focus_entity()
        entity_ids = self._candidate_entity_ids(focus)
        group_ids = self._candidate_group_ids()
        user_ids = self._candidate_user_ids(group_ids)

        entity_embeddings = [self._entity_embedding(self.entities[entity_id]) for entity_id in entity_ids]
        group_embeddings = [self._group_embedding(group_id) for group_id in group_ids]
        user_embeddings = [self._user_embedding(self.users[user_id]) for user_id in user_ids]
        entity_matrix, entity_mask = self._pad_embeddings(
            entity_embeddings, self.config.maximum_entity_candidates, self.config.embedding_dim
        )
        group_matrix, group_mask = self._pad_embeddings(
            group_embeddings, self.config.maximum_group_candidates, self.config.embedding_dim
        )
        user_matrix, user_mask = self._pad_embeddings(
            user_embeddings, self.config.maximum_user_candidates, self.config.embedding_dim
        )

        context = (
            self._entity_embedding(focus)
            if focus is not None
            else torch.zeros(self.config.embedding_dim, dtype=torch.float32)
        ).unsqueeze(0)
        context = context.clone()
        context[0, 96] = min(1.0, self.active_user_count / self.config.maximum_active_users)
        context[0, 97] = min(1.0, len(entity_ids) / self.config.maximum_entity_candidates)
        context[0, 98] = min(1.0, len(group_ids) / self.config.maximum_group_candidates)
        context[0, 99] = min(1.0, len(self.pending_responses) / 20.0)
        context[0, 100] = min(1.0, self.arrival_rate_per_hour / self.config.arrival_rate_per_hour_max)
        context[0, 101] = self.current_step / self.config.episode_steps

        actions = self._build_actions(group_ids, entity_ids, user_ids)
        graph_input = (
            self._build_graph_input(focus, entity_ids, group_ids, user_ids)
            if self.config.build_graph_observations
            else None
        )
        action_mask = torch.zeros(1, 4, dtype=torch.bool)
        for action in actions:
            action_mask[0, action.action_type] = True
        observation = PolicyObservation(
            context=context,
            group_candidates=group_matrix,
            entity_candidates=entity_matrix,
            user_candidates=user_matrix,
            action_mask=action_mask,
            wait_mask=torch.ones(1, 3, dtype=torch.bool),
            operation_mask=torch.ones(1, 2, dtype=torch.bool),
            group_mask=group_mask,
            entity_mask=entity_mask,
            user_mask=user_mask,
            group_ids=group_ids,
            entity_ids=entity_ids,
            user_ids=user_ids,
            actions=actions,
            graph_input=graph_input,
        )
        self.last_observation = observation
        return observation

    def _process_response(self, response: PendingResponse) -> float:
        group = self.core.groups.get(response.group_id)
        user = self.users.get(response.user_id)
        if (
            group is None
            or user is None
            or group.status != GroupStatus.ACTIVE
            or not user.active
            or user.committed_group_id is not None
        ):
            self.metrics.increment("invalidatedResponses")
            return self.schema["ppo"]["reward"]["candidateInvalidationPenalty"]
        if self.rng.random() < user.ignore_probability:
            self.metrics.increment("ignoredResponses")
            return 0.0

        own_entities = [
            self.entities[entity_id]
            for entity_id in user.entity_ids
            if entity_id in self.entities
        ]
        other_entities = [
            self.entities[entity_id]
            for entity_id in group.entity_ids
            if self.entities[entity_id].owner_user_id != user.user_id
        ]
        if own_entities and other_entities:
            group_score = max(
                self._entity_compatibility(own, other)
                for own in own_entities
                for other in other_entities
            )
        else:
            group_score = 0.35
        acceptance_probability = min(
            0.95,
            max(0.03, user.base_acceptance_probability * (0.35 + 0.9 * group_score)),
        )
        if self.rng.random() >= acceptance_probability:
            self.metrics.increment("rejectedResponses")
            return 0.0

        reward = self.schema["ppo"]["reward"]["firstFormalSelection"]
        self.formal_members[response.group_id].add(user.user_id)
        user.committed_group_id = response.group_id
        self.metrics.increment("formalSelections")

        post_ids = self.core.group_post_ids(response.group_id)
        if len(post_ids) >= 2:
            all_accept = all(
                self.rng.random()
                < self.users[self.entities[post_id].owner_user_id].merge_acceptance_probability
                for post_id in post_ids
            )
            try:
                proposal = self.core.propose_post_merge(response.group_id, expected_version=group.version)
                if all_accept:
                    for post_id in post_ids:
                        owner_id = self.entities[post_id].owner_user_id
                        self.core.record_merge_consent(response.group_id, post_id, owner_id, True)
                    _, merge_reward = self.core.finalize_post_merge(
                        response.group_id,
                        expected_version=proposal.version,
                    )
                    reward += merge_reward
                    self.metrics.increment("postMerges")
                else:
                    rejected_post = post_ids[0]
                    owner_id = self.entities[rejected_post].owner_user_id
                    self.core.record_merge_consent(response.group_id, rejected_post, owner_id, False)
                    reward += self.schema["ppo"]["reward"]["mergeRejectionOrConflictPenalty"]
                    self.metrics.increment("mergeRejections")
            except ValueError:
                reward += self.schema["ppo"]["reward"]["mergeRejectionOrConflictPenalty"]
                self.metrics.increment("mergeConflicts")

        try:
            self.core.commit_user(user.user_id)
        except ValueError:
            pass
        if len(self.formal_members[response.group_id]) >= 2 and response.group_id not in self.established_groups:
            self.established_groups.add(response.group_id)
            reward += self.schema["ppo"]["reward"]["formalGroupEstablished"]
            self.metrics.increment("formalGroups")
        return reward

    def _expire_and_depart(self) -> float:
        reward = 0.0
        for entity in self.entities.values():
            if entity.active and entity.deadline_step <= self.current_step:
                entity.active = False
                self.core.entities[entity.entity_id].active = False
                self.metrics.increment("expiredEntities")
        for user in self.users.values():
            if not user.active:
                continue
            waited = self.current_step - user.arrival_step
            patience_exhausted = user.committed_group_id is None and waited >= user.patience_steps
            spontaneous_departure = (
                self.rng.random()
                < user.exit_probability_per_hour * self.config.base_step_minutes / 60.0
            )
            if patience_exhausted or spontaneous_departure:
                user.active = False
                for entity_id in user.entity_ids:
                    self.entities[entity_id].active = False
                    self.core.entities[entity_id].active = False
                self.metrics.increment("departures")
                if user.committed_group_id is not None:
                    reward += self.schema["ppo"]["reward"]["candidateInvalidationPenalty"]
                    self.metrics.increment("postSelectionExits")
        self.core.cleanup_invalid_entities()
        return reward

    def _advance_minutes(self, minutes: int) -> float:
        reward = 0.0
        ticks = max(1, math.ceil(minutes / self.config.base_step_minutes))
        for _ in range(ticks):
            self.current_step += 1
            self.core.current_step = self.current_step
            expectation = (
                self.arrival_rate_per_hour
                * self._arrival_multiplier()
                * self.config.base_step_minutes
                / 60.0
            )
            for _ in range(self._sample_poisson(expectation)):
                self._arrive_user()
            due = [response for response in self.pending_responses if response.due_step <= self.current_step]
            self.pending_responses = [
                response for response in self.pending_responses if response.due_step > self.current_step
            ]
            for response in due:
                reward += self._process_response(response)
            reward += self._expire_and_depart()
        return reward

    def step(self, action: SimAction) -> tuple[PolicyObservation, float, bool, dict[str, Any]]:
        if self.last_observation is None:
            raise RuntimeError("reset or observe must be called before step")
        legal_signatures = {candidate.signature() for candidate in self.last_observation.actions}
        if action.signature() not in legal_signatures:
            raise ValueError(f"action is not legal in the current state: {action.as_dict()}")

        potential_before = self._candidate_group_potential()
        legacy_shaping = "potentialDiscount" not in self.schema["ppo"]
        actionable_demand_before = legacy_shaping and self._has_wait_opportunity(potential_before)
        reward = 0.0
        actionable_long_wait_penalty = 0.0
        operation_minutes = self._episode_minutes(self.config.base_step_minutes)
        if action.action_type == 0:
            assert action.wait_duration_index is not None
            operation_minutes = self._episode_minutes(self.wait_minutes[action.wait_duration_index])
            reward += self.schema["ppo"]["reward"]["waitCostPerMinute"] * operation_minutes
            long_wait_minutes = int(
                self.schema["ppo"]["softConstraintThresholds"]["longWaitMinutes"]
            )
            if not legacy_shaping and operation_minutes >= long_wait_minutes:
                actionable_demand_before = self._has_wait_opportunity(potential_before)
            if actionable_demand_before and operation_minutes >= long_wait_minutes:
                actionable_long_wait_penalty = (
                    self.schema["ppo"]["reward"]["actionableLongWaitPenaltyPer30Minutes"]
                    * operation_minutes
                    / self.schema["ppo"]["softConstraintThresholds"].get("penaltyUnitMinutes", 30)
                )
                reward += actionable_long_wait_penalty
                self.metrics.increment("actionableLongWaits")
            self.metrics.increment("waitActions")
        elif action.action_type == 1:
            assert action.entity_id is not None
            _, cost = self.core.create_group(action.entity_id)
            reward += cost
            self.metrics.increment("createActions")
        elif action.action_type == 2:
            assert action.group_id is not None and action.entity_id is not None and action.operation_index is not None
            group = self.core.groups[action.group_id]
            operation = MaskedHierarchicalActorCritic.OPERATIONS[action.operation_index]
            _, cost = self.core.edit_group(
                action.group_id,
                operation,
                action.entity_id,
                expected_version=group.version,
            )
            reward += cost
            self.metrics.increment("editActions")
        elif action.action_type == 3:
            assert action.group_id is not None and action.user_id is not None
            group = self.core.groups[action.group_id]
            _, cost = self.core.show_group(
                action.group_id,
                action.user_id,
                expected_version=group.version,
            )
            reward += cost
            user = self.users[action.user_id]
            user.exposure_count += 1
            response, extra_reward = self._on_show(action.group_id, user)
            if response is not None:
                self.pending_responses.append(response)
            reward += extra_reward
            self.metrics.increment("showActions")
        else:
            raise ValueError(f"unknown action type: {action.action_type}")

        potential_after_action = self._candidate_group_potential()
        reward += self._advance_minutes(operation_minutes)
        current_potential = self._candidate_group_potential()
        done = self.current_step >= self.config.episode_steps
        discount = self.schema["ppo"].get("potentialDiscount")
        target = potential_after_action.total if discount is None else (
            0.0 if done else discount * current_potential.total
        )
        candidate_group_reward = target - potential_before.total
        reward += candidate_group_reward
        observation = self.observe()
        info = {
            "currentStep": self.current_step,
            "activeUsers": self.active_user_count,
            "activeEntities": sum(self._is_entity_selectable(entity_id) for entity_id in self.entities),
            "activeCandidateGroups": sum(
                group.status == GroupStatus.ACTIVE for group in self.core.groups.values()
            ),
            "pendingResponses": len(self.pending_responses),
            "actionableDemandBeforeAction": actionable_demand_before,
            "actionableLongWaitPenalty": actionable_long_wait_penalty,
            "candidateGroupReward": candidate_group_reward,
            "candidateGroupPotentialAfterAction": potential_after_action.as_dict(),
            "candidateGroupPotential": current_potential.as_dict(),
            "metrics": self.metrics.as_dict(),
        }
        return observation, float(reward), done, info

    def _episode_minutes(self, operation_minutes: int) -> int:
        return operation_minutes

    def _has_wait_opportunity(self, potential: CandidateGroupPotential) -> bool:
        return potential.viable_group_count == 0 and self._has_actionable_demand()


class CounterLike:
    def __init__(self) -> None:
        self.values: dict[str, int] = {}

    def increment(self, name: str, amount: int = 1) -> None:
        self.values[name] = self.values.get(name, 0) + amount

    def as_dict(self) -> dict[str, int]:
        return dict(sorted(self.values.items()))


def defaultdict_set() -> dict[str, set[str]]:
    return defaultdict(set)

