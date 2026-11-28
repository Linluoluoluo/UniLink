"""把真实业务实体转换为训练时图状态，并用 best checkpoint 规划候选组。"""

from __future__ import annotations

import hashlib
import math
import threading
from collections import Counter, OrderedDict
from dataclasses import dataclass
from datetime import datetime, timedelta
from itertools import combinations
from pathlib import Path
from typing import Any

import torch

from .environment import CandidateGroupEnvironment, Entity, EntityKind, GroupStatus
from .models import MaskedHierarchicalActorCritic
from .online_model import OnlineGraphMatchingPolicy
from .online_simulator import (
    ConcreteActionDistribution,
    CounterLike,
    OnlineMatchingSimulator,
    OnlineSimulatorConfig,
    SimulatedEntity,
    SimulatedUser,
    policy_forward,
)


@dataclass(frozen=True)
class ProductionWindow:
    start: datetime
    end: datetime


@dataclass(frozen=True)
class ProductionEntity:
    entity_type: str
    entity_id: str
    owner_id: str
    activity_category: str
    activity_project: str
    time_windows: tuple[ProductionWindow, ...]
    minimum_people: int
    maximum_people: int
    deadline: datetime
    organizer_willingness: bool
    keywords: tuple[str, ...]
    created_at: datetime

    @property
    def key(self) -> str:
        return f"{self.entity_type}:{self.entity_id}"

    @classmethod
    def parse(cls, value: dict[str, Any]) -> "ProductionEntity":
        entity_type = str(value.get("entityType", "")).upper()
        if entity_type not in {"INTENT", "POST"}:
            raise ValueError("entityType must be INTENT or POST")
        windows = tuple(
            ProductionWindow(_parse_time(item["start"]), _parse_time(item["end"]))
            for item in value.get("timeWindows", [])
        )
        if not windows or any(item.end <= item.start for item in windows):
            raise ValueError("each entity requires at least one valid time window")
        minimum_people = int(value["minimumPeople"])
        maximum_people = int(value["maximumPeople"])
        if minimum_people < 2 or maximum_people < minimum_people:
            raise ValueError("invalid people range")
        keywords = tuple(str(item).strip() for item in value.get("keywords", []) if str(item).strip())
        if not keywords:
            raise ValueError("keywords cannot be empty")
        created_at = _parse_time(value.get("createdAt") or value["deadline"])
        return cls(
            entity_type=entity_type,
            entity_id=str(value["entityId"]),
            owner_id=str(value["ownerId"]),
            activity_category=str(value["activityCategory"]),
            activity_project=str(value["activityProject"]),
            time_windows=windows,
            minimum_people=minimum_people,
            maximum_people=maximum_people,
            deadline=_parse_time(value["deadline"]),
            organizer_willingness=bool(value.get("organizerWillingness", False)),
            keywords=keywords[:5],
            created_at=created_at,
        )


def _parse_time(value: Any) -> datetime:
    if not isinstance(value, str):
        raise ValueError("timestamps must be ISO-8601 strings")
    return datetime.fromisoformat(value.replace("Z", "+00:00")).replace(tzinfo=None)


def _time_score(left: ProductionWindow, right: ProductionWindow) -> float:
    overlap_minutes = (
        min(left.end, right.end) - max(left.start, right.start)
    ).total_seconds() / 60.0
    if overlap_minutes > 0:
        return 0.65 + 0.35 * (1.0 - math.exp(-overlap_minutes / 90.0))
    gap = min(abs((left.end - right.start).total_seconds()), abs((right.end - left.start).total_seconds()))
    return 0.65 * math.exp(-(gap / 60.0) / 120.0)


class ProductionMatchingPlanner:
    """在线模型的无状态生产规划器；数据库硬约束仍由 Java 服务执行。"""

    def __init__(
        self,
        policy: torch.nn.Module,
        simulator_config: OnlineSimulatorConfig,
        *,
        device: torch.device,
        policy_name: str,
        checkpoint_update: int,
        checkpoint_sha256: str,
        temperature: float = 0.8,
        top_k: int = 2,
        rollouts: int = 2,
        maximum_actions: int = 48,
    ) -> None:
        if temperature <= 0 or top_k < 1 or rollouts < 1 or maximum_actions < 1:
            raise ValueError("invalid production decoding configuration")
        self.policy = policy.to(device).eval()
        self.simulator_config = simulator_config
        self.device = device
        self.policy_name = policy_name
        self.checkpoint_update = checkpoint_update
        self.checkpoint_sha256 = checkpoint_sha256
        self.temperature = temperature
        self.top_k = top_k
        self.rollouts = rollouts
        self.maximum_actions = maximum_actions
        self._lock = threading.Lock()
        self._response_cache: OrderedDict[str, dict[str, Any]] = OrderedDict()
        self._maximum_cache_entries = 128

    @classmethod
    def from_checkpoint(
        cls,
        checkpoint_path: Path,
        *,
        device: str = "cpu",
        temperature: float = 0.8,
        top_k: int = 2,
        rollouts: int = 2,
        maximum_actions: int = 48,
    ) -> "ProductionMatchingPlanner":
        resolved = checkpoint_path.expanduser().resolve(strict=True)
        torch_device = torch.device(device)
        if torch_device.type == "cuda" and not torch.cuda.is_available():
            raise RuntimeError("CUDA was requested but is not available")
        checkpoint = torch.load(resolved, map_location=torch_device, weights_only=False)
        if checkpoint.get("modelType") != OnlineGraphMatchingPolicy.MODEL_TYPE:
            raise ValueError("production inference requires an online HGT checkpoint")
        simulator_values = dict(checkpoint["simulatorConfig"])
        simulator_values["build_graph_observations"] = True
        simulator_config = OnlineSimulatorConfig(**simulator_values)
        policy = OnlineGraphMatchingPolicy(input_dim=simulator_config.embedding_dim)
        policy.load_state_dict(checkpoint["policyStateDict"])
        metadata = checkpoint.get("runMetadata", {})
        update = int(metadata.get("bestUpdate") or len(checkpoint.get("history", [])))
        sha256 = hashlib.sha256(resolved.read_bytes()).hexdigest()
        return cls(
            policy,
            simulator_config,
            device=torch_device,
            policy_name=f"hgt-ppo-best-u{update}",
            checkpoint_update=update,
            checkpoint_sha256=sha256,
            temperature=temperature,
            top_k=top_k,
            rollouts=rollouts,
            maximum_actions=maximum_actions,
        )

    def health(self) -> dict[str, Any]:
        return {
            "status": "UP",
            "modelType": OnlineGraphMatchingPolicy.MODEL_TYPE,
            "policyName": self.policy_name,
            "checkpointUpdate": self.checkpoint_update,
            "checkpointSha256": self.checkpoint_sha256,
            "device": str(self.device),
            "temperature": self.temperature,
            "topK": self.top_k,
            "rollouts": self.rollouts,
            "maximumActions": self.maximum_actions,
            "cachedSnapshots": len(self._response_cache),
        }

    def propose(self, request: dict[str, Any]) -> dict[str, Any]:
        now = _parse_time(request["now"])
        limit = max(1, min(40, int(request.get("limit", 40))))
        school_id = str(request["schoolId"])
        entities = [ProductionEntity.parse(item) for item in request.get("entities", [])]
        entities = [item for item in entities if item.deadline > now and item.time_windows]
        keys = [item.key for item in entities]
        if len(keys) != len(set(keys)):
            raise ValueError("duplicate production entity reference")
        if len(entities) < 2:
            return self._response([], Counter(), 0, 0)

        request_id = str(request.get("requestId", "")).strip()
        if not request_id or len(request_id) > 128:
            raise ValueError("requestId must be a non-empty snapshot fingerprint")
        request_seed = int.from_bytes(
            hashlib.sha256(
                (request_id + "|" + "|".join(sorted(keys))).encode("utf-8")
            ).digest()[:8],
            "big",
        )
        collected: dict[tuple[str, ...], dict[str, Any]] = {}
        total_actions: Counter[str] = Counter()
        executed_actions = 0
        with self._lock:
            cached = self._response_cache.get(request_id)
            if cached is not None:
                self._response_cache.move_to_end(request_id)
                return cached
            for rollout_index in range(self.rollouts):
                environment, originals = self._build_environment(
                    school_id, now, entities, request_seed + rollout_index * 1009
                )
                generator = torch.Generator(device=self.device.type)
                generator.manual_seed(request_seed + rollout_index * 7919)
                shown_group_ids: set[str] = set()
                for _ in range(self.maximum_actions):
                    observation = environment.observe()
                    with torch.inference_mode():
                        device_observation = observation.to(self.device)
                        output = policy_forward(self.policy, device_observation)
                        _, action, _, _ = ConcreteActionDistribution(
                            output, device_observation
                        ).sample(
                            temperature=self.temperature,
                            top_k=self.top_k,
                            generator=generator,
                        )
                    total_actions[action.name] += 1
                    executed_actions += 1
                    if action.action_type == 0:
                        break
                    if action.action_type == 1 and action.entity_id is not None:
                        environment.core.create_group(action.entity_id)
                    elif action.action_type == 2 and action.group_id is not None and action.entity_id is not None:
                        group = environment.core.groups[action.group_id]
                        environment.core.edit_group(
                            action.group_id,
                            MaskedHierarchicalActorCritic.OPERATIONS[action.operation_index or 0],
                            action.entity_id,
                            expected_version=group.version,
                        )
                    elif action.action_type == 3 and action.group_id is not None and action.user_id is not None:
                        group = environment.core.groups[action.group_id]
                        environment.core.show_group(
                            action.group_id, action.user_id, expected_version=group.version
                        )
                        shown_group_ids.add(action.group_id)
                    if len(collected) >= limit:
                        break
                self._collect_groups(
                    environment, originals, now, shown_group_ids, collected, limit
                )
                if len(collected) >= limit:
                    break
            proposals = sorted(collected.values(), key=lambda item: item["score"], reverse=True)[:limit]
            response = self._response(proposals, total_actions, executed_actions, len(entities))
            self._response_cache[request_id] = response
            self._response_cache.move_to_end(request_id)
            while len(self._response_cache) > self._maximum_cache_entries:
                self._response_cache.popitem(last=False)
            return response

    def _response(
        self,
        proposals: list[dict[str, Any]],
        action_counts: Counter[str],
        executed_actions: int,
        entity_count: int,
    ) -> dict[str, Any]:
        return {
            "policyName": self.policy_name,
            "proposals": proposals,
            "diagnostics": {
                "inputEntities": entity_count,
                "executedActions": executed_actions,
                "actionCounts": dict(action_counts),
            },
        }

    def _representative_window(
        self, entity: ProductionEntity, entities: list[ProductionEntity]
    ) -> ProductionWindow:
        peers = [
            item
            for item in entities
            if item.owner_id != entity.owner_id
            and item.activity_category == entity.activity_category
        ]
        if not peers:
            return entity.time_windows[0]
        return max(
            entity.time_windows,
            key=lambda window: sum(
                max(_time_score(window, peer_window) for peer_window in peer.time_windows)
                for peer in peers
            ),
        )

    def _build_environment(
        self,
        school_id: str,
        now: datetime,
        entities: list[ProductionEntity],
        seed: int,
    ) -> tuple[OnlineMatchingSimulator, dict[str, ProductionEntity]]:
        config_values = {**self.simulator_config.__dict__, "seed": seed}
        environment = OnlineMatchingSimulator(OnlineSimulatorConfig(**config_values))
        environment.reset(seed=seed)
        environment.core = CandidateGroupEnvironment(
            max_posts_per_group=environment.schema["candidateGroup"]["maxPostsPerCandidateGroup"],
            repeat_show_cooldown=environment.config.repeat_show_cooldown_steps,
        )
        environment.users.clear()
        environment.entities.clear()
        environment.pending_responses.clear()
        environment.established_groups.clear()
        environment.blocked_pairs.clear()
        environment.current_step = 0
        environment.core.current_step = 0
        environment.metrics = CounterLike()
        environment.last_observation = None
        originals = {item.key: item for item in entities}

        projects_by_owner: dict[str, list[str]] = {}
        created_by_owner: dict[str, datetime] = {}
        for item in entities:
            projects_by_owner.setdefault(item.owner_id, []).append(item.activity_project)
            created_by_owner[item.owner_id] = min(
                created_by_owner.get(item.owner_id, item.created_at), item.created_at
            )
        for owner_id, projects in projects_by_owner.items():
            waited = max(0, math.floor((now - created_by_owner[owner_id]).total_seconds() / 300.0))
            environment.users[owner_id] = SimulatedUser(
                user_id=owner_id,
                arrival_step=-waited,
                preferred_projects=tuple(dict.fromkeys(projects)),
                patience_steps=10_000,
                base_acceptance_probability=0.5,
                ignore_probability=0.0,
                response_delay_steps=1,
                exit_probability_per_hour=0.0,
                merge_acceptance_probability=0.5,
            )

        for item in entities:
            window = self._representative_window(item, entities)
            category = environment.project_to_category.get(
                item.activity_project, item.activity_category
            )
            simulated = SimulatedEntity(
                entity_id=item.key,
                entity_type=item.entity_type,
                owner_user_id=item.owner_id,
                activity_category=category,
                activity_project=item.activity_project,
                keywords=item.keywords,
                window_start_step=math.floor((window.start - now).total_seconds() / 300.0),
                window_end_step=max(1, math.ceil((window.end - now).total_seconds() / 300.0)),
                deadline_step=max(1, math.ceil((item.deadline - now).total_seconds() / 300.0)),
                minimum_people=item.minimum_people,
                maximum_people=item.maximum_people,
                organizer_willingness=item.organizer_willingness,
                current_member_ids=(),
            )
            environment.entities[item.key] = simulated
            environment.users[item.owner_id].entity_ids.append(item.key)
            environment.core.register_entity(
                Entity(
                    entity_id=item.key,
                    owner_user_id=item.owner_id,
                    school_id=school_id,
                    kind=EntityKind(item.entity_type),
                )
            )
        return environment, originals

    def _collect_groups(
        self,
        environment: OnlineMatchingSimulator,
        originals: dict[str, ProductionEntity],
        now: datetime,
        shown_group_ids: set[str],
        collected: dict[tuple[str, ...], dict[str, Any]],
        limit: int,
    ) -> None:
        groups = sorted(
            environment.core.groups.values(),
            key=lambda group: (group.group_id not in shown_group_ids, group.group_id),
        )
        for group in groups:
            # CREATE/EDIT only maintain an internal candidate. The production database
            # receives it after the learned policy explicitly chooses SHOW_GROUP.
            if group.status != GroupStatus.ACTIVE or group.group_id not in shown_group_ids:
                continue
            members = [originals[item] for item in group.entity_ids if item in originals]
            owner_ids = {item.owner_id for item in members}
            if len(members) < 2 or len(owner_ids) < 2:
                continue
            signature = tuple(sorted(item.key for item in members))
            if signature in collected:
                continue
            simulated = [environment.entities[item.key] for item in members]
            pairs = list(combinations(simulated, 2))
            score = sum(environment._entity_compatibility(left, right) for left, right in pairs) / len(pairs)
            time_score = sum(environment._pair_time_score(left, right) for left, right in pairs) / len(pairs)
            starts = [item.window_start_step for item in simulated]
            ends = [item.window_end_step for item in simulated]
            start_step = max(starts)
            end_step = min(ends)
            if end_step <= start_step:
                end_step = max(ends)
            if end_step <= start_step:
                end_step = start_step + 1
            collected[signature] = {
                "members": [
                    {"entityType": item.entity_type, "entityId": item.entity_id}
                    for item in members
                ],
                "suggestedStart": (now + timedelta(minutes=5 * start_step)).isoformat(),
                "suggestedEnd": (now + timedelta(minutes=5 * end_step)).isoformat(),
                "score": max(0.0, min(1.0, score)),
                "timeScore": max(0.0, min(1.0, time_score)),
                "expiresAt": min(item.deadline for item in members).isoformat(),
            }
            if len(collected) >= limit:
                return
