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
from .models import MaskedHierarchicalActorCritic, PolicyOutput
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
    embedding_dim: int = 128
    repeat_show_cooldown_steps: int = 6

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
        )


class ConcreteActionDistribution:
    """把分层策略头与动态合法动作集合组合成一个严格归一化分布。"""

    def __init__(self, output: PolicyOutput, observation: PolicyObservation) -> None:
        if output.action_type_logits.shape[0] != 1:
            raise ValueError("online simulation currently expects batch size 1")
        self.actions = observation.actions
        if not self.actions:
            raise ValueError("at least one concrete action is required")
        action_type_logits = output.action_type_logits[0]
        type_present = torch.zeros_like(action_type_logits, dtype=torch.bool)
        for action in self.actions:
            type_present[action.action_type] = True
        type_log_probability = torch.log_softmax(
            action_type_logits.masked_fill(~type_present, torch.finfo(action_type_logits.dtype).min), dim=0
        )

        scores: list[Tensor] = []
        for action in self.actions:
            score = type_log_probability[action.action_type]
            same_type = [candidate for candidate in self.actions if candidate.action_type == action.action_type]
            if action.action_type == 0:
                valid_wait = torch.zeros_like(output.wait_duration_logits[0], dtype=torch.bool)
                for candidate in same_type:
                    assert candidate.wait_duration_index is not None
                    valid_wait[candidate.wait_duration_index] = True
                wait_log_probability = torch.log_softmax(
                    output.wait_duration_logits[0].masked_fill(
                        ~valid_wait, torch.finfo(output.wait_duration_logits.dtype).min
                    ),
                    dim=0,
                )
                assert action.wait_duration_index is not None
                score = score + wait_log_probability[action.wait_duration_index]
            elif action.action_type == 1:
                valid_entity = torch.zeros_like(output.entity_pointer_logits[0], dtype=torch.bool)
                for candidate in same_type:
                    assert candidate.entity_index is not None
                    valid_entity[candidate.entity_index] = True
                entity_log_probability = torch.log_softmax(
                    output.entity_pointer_logits[0].masked_fill(
                        ~valid_entity, torch.finfo(output.entity_pointer_logits.dtype).min
                    ),
                    dim=0,
                )
                assert action.entity_index is not None
                score = score + entity_log_probability[action.entity_index]
            elif action.action_type == 2:
                valid_group = torch.zeros_like(output.group_pointer_logits[0], dtype=torch.bool)
                for candidate in same_type:
                    assert candidate.group_index is not None
                    valid_group[candidate.group_index] = True
                group_log_probability = torch.log_softmax(
                    output.group_pointer_logits[0].masked_fill(
                        ~valid_group, torch.finfo(output.group_pointer_logits.dtype).min
                    ),
                    dim=0,
                )
                assert action.group_index is not None and action.operation_index is not None
                score = score + group_log_probability[action.group_index]

                group_actions = [candidate for candidate in same_type if candidate.group_index == action.group_index]
                valid_operation = torch.zeros_like(output.operation_logits[0], dtype=torch.bool)
                for candidate in group_actions:
                    assert candidate.operation_index is not None
                    valid_operation[candidate.operation_index] = True
                operation_log_probability = torch.log_softmax(
                    output.operation_logits[0].masked_fill(
                        ~valid_operation, torch.finfo(output.operation_logits.dtype).min
                    ),
                    dim=0,
                )
                score = score + operation_log_probability[action.operation_index]

                operation_actions = [
                    candidate
                    for candidate in group_actions
                    if candidate.operation_index == action.operation_index
                ]
                valid_entity = torch.zeros_like(output.entity_pointer_logits[0], dtype=torch.bool)
                for candidate in operation_actions:
                    assert candidate.entity_index is not None
                    valid_entity[candidate.entity_index] = True
                entity_log_probability = torch.log_softmax(
                    output.entity_pointer_logits[0].masked_fill(
                        ~valid_entity, torch.finfo(output.entity_pointer_logits.dtype).min
                    ),
                    dim=0,
                )
                assert action.entity_index is not None
                score = score + entity_log_probability[action.entity_index]
            elif action.action_type == 3:
                valid_group = torch.zeros_like(output.group_pointer_logits[0], dtype=torch.bool)
                for candidate in same_type:
                    assert candidate.group_index is not None
                    valid_group[candidate.group_index] = True
                group_log_probability = torch.log_softmax(
                    output.group_pointer_logits[0].masked_fill(
                        ~valid_group, torch.finfo(output.group_pointer_logits.dtype).min
                    ),
                    dim=0,
                )
                assert action.group_index is not None
                score = score + group_log_probability[action.group_index]
                group_actions = [candidate for candidate in same_type if candidate.group_index == action.group_index]
                valid_user = torch.zeros_like(output.user_pointer_logits[0], dtype=torch.bool)
                for candidate in group_actions:
                    assert candidate.user_index is not None
                    valid_user[candidate.user_index] = True
                user_log_probability = torch.log_softmax(
                    output.user_pointer_logits[0].masked_fill(
                        ~valid_user, torch.finfo(output.user_pointer_logits.dtype).min
                    ),
                    dim=0,
                )
                assert action.user_index is not None
                score = score + user_log_probability[action.user_index]
            else:
                raise ValueError(f"unknown action type: {action.action_type}")
            scores.append(score)

        self.logits = torch.stack(scores)
        self.distribution = torch.distributions.Categorical(logits=self.logits)

    def sample(self, deterministic: bool = False) -> tuple[int, SimAction, Tensor, Tensor]:
        index = self.logits.argmax() if deterministic else self.distribution.sample()
        index_value = int(index.item())
        return (
            index_value,
            self.actions[index_value],
            self.distribution.log_prob(index),
            self.distribution.entropy(),
        )

    def evaluate(self, action_index: int) -> tuple[Tensor, Tensor]:
        index = torch.tensor(action_index, device=self.logits.device)
        return self.distribution.log_prob(index), self.distribution.entropy()


def policy_forward(
    policy: MaskedHierarchicalActorCritic,
    observation: PolicyObservation,
) -> PolicyOutput:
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
            for index in range(len(MaskedHierarchicalActorCritic.WAIT_MINUTES))
        ]
        for entity_index, entity_id in enumerate(entity_ids):
            duplicate_singleton = any(
                group.status == GroupStatus.ACTIVE and group.entity_ids == [entity_id]
                for group in self.core.groups.values()
            )
            if self._is_entity_selectable(entity_id) and not duplicate_singleton:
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
            for user_index, user_id in enumerate(user_ids):
                pending = any(
                    item.group_id == group_id and item.user_id == user_id
                    for item in self.pending_responses
                )
                if (
                    len(self.core.group_user_ids(group_id)) >= 2
                    and not pending
                    and self.core.can_show(group_id, user_id)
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

        reward = 0.0
        operation_minutes = self.config.base_step_minutes
        if action.action_type == 0:
            assert action.wait_duration_index is not None
            operation_minutes = MaskedHierarchicalActorCritic.WAIT_MINUTES[action.wait_duration_index]
            reward += self.schema["ppo"]["reward"]["waitCostPerMinute"] * operation_minutes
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
            self.pending_responses.append(
                PendingResponse(
                    due_step=self.current_step + user.response_delay_steps,
                    group_id=action.group_id,
                    user_id=action.user_id,
                )
            )
            self.metrics.increment("showActions")
        else:
            raise ValueError(f"unknown action type: {action.action_type}")

        reward += self._advance_minutes(operation_minutes)
        done = self.current_step >= self.config.episode_steps
        observation = self.observe()
        info = {
            "currentStep": self.current_step,
            "activeUsers": self.active_user_count,
            "activeEntities": sum(self._is_entity_selectable(entity_id) for entity_id in self.entities),
            "activeCandidateGroups": sum(
                group.status == GroupStatus.ACTIVE for group in self.core.groups.values()
            ),
            "pendingResponses": len(self.pending_responses),
            "metrics": self.metrics.as_dict(),
        }
        return observation, float(reward), done, info


class CounterLike:
    def __init__(self) -> None:
        self.values: dict[str, int] = {}

    def increment(self, name: str, amount: int = 1) -> None:
        self.values[name] = self.values.get(name, 0) + amount

    def as_dict(self) -> dict[str, int]:
        return dict(sorted(self.values.items()))


def defaultdict_set() -> dict[str, set[str]]:
    return defaultdict(set)

