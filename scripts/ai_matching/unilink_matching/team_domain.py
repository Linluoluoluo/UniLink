"""Research and competition input schema and position-level compatibility."""

from __future__ import annotations

import json
from dataclasses import dataclass, replace
from functools import lru_cache
from pathlib import Path

import torch
from torch import Tensor, nn

from .online_model import ONLINE_NODE_TYPES, ONLINE_RELATIONS, OnlineGraphMatchingPolicy, PositionPairs
from .online_simulator import OnlineSimulatorConfig, SimulatedEntity


TEAM_NODE_TYPES = (*ONLINE_NODE_TYPES, "position", "skill", "track")
TEAM_RELATIONS = (*ONLINE_RELATIONS,
    ("post", "has_position", "position"), ("position", "in_post", "post"),
    ("user", "offers_skill", "skill"), ("skill", "offered_by", "user"),
    ("position", "needs_skill", "skill"), ("skill", "needed_by", "position"),
    ("activity", "has_track", "track"), ("track", "in_activity", "activity"),
    ("intent", "selects_track", "track"), ("track", "selected_by_intent", "intent"),
    ("post", "selects_track", "track"), ("track", "selected_by_post", "post"),
)

# Stable simulation tags. Each responsibility has one primary skill and transferable neighbors.
ROLE_SKILLS = {
    "modelling": ("statistics", "python", "visualization"),
    "software": ("python", "frontend", "testing"),
    "hardware": ("electronics", "cad", "testing"),
    "experiments": ("experiment", "documentation", "statistics"),
    "fieldwork": ("survey", "interview", "statistics"),
    "writing": ("literature", "documentation", "interview"),
    "design": ("visualization", "frontend", "cad"),
    "presentation": ("presentation", "documentation", "visualization"),
}
GOALS = ("learn", "deliver", "award", "research_result")
COLLABORATION = ("online", "in_person", "hybrid", "either")
STAGES = ("explore", "design", "collect", "analyse", "write")
OUTPUTS = ("paper", "report", "dataset", "code", "prototype", "field_report")
RESOURCES = ("data", "equipment", "lab", "supervision")


@dataclass(frozen=True)
class TeamSimulatorConfig(OnlineSimulatorConfig):
    base_step_minutes: int = 30
    episode_steps: int = 336
    arrival_rate_per_hour_min: float = 0.12
    arrival_rate_per_hour_max: float = 0.55
    repeat_show_cooldown_steps: int = 24
    dual_entry_probability: float = 0.28
    dense_training: bool = False

    def with_active_users(self, count: int) -> TeamSimulatorConfig:
        """Use a full opening population while keeping the policy's per-step shortlist."""
        if count < 1:
            raise ValueError("active users must be positive")
        return replace(self, initial_users_min=count, initial_users_max=count, maximum_active_users=count)

    def with_dense_training(self) -> TeamSimulatorConfig:
        return replace(
            self.with_active_users(128), dense_training=True,
            maximum_entity_candidates=64, maximum_user_candidates=48,
        )


@dataclass(frozen=True)
class Topic:
    id: str
    task: str
    category: str
    name: str
    tracks: tuple[str, ...] = ()
    school_level: str | None = None


@lru_cache(maxsize=1)
def team_catalog() -> tuple[Topic, ...]:
    path = Path(__file__).resolve().parents[1] / "data" / "team_label_schema.json"
    raw = json.loads(path.read_text(encoding="utf-8"))
    return tuple(
        [Topic(key, "competition", category, name, tuple(tracks), level)
         for key, category, name, level, tracks in raw["competitions"]]
        + [Topic(key, "research", category, name) for key, category, name in raw["researchDirections"]]
    )


@dataclass
class Position:
    id: str
    role: str
    required_skills: tuple[str, ...]
    bonus_skills: tuple[str, ...]
    seats: int
    weekly_hours: int | None
    duration_weeks: int | None
    start_week: int | None
    deadline_step: int
    filled: int = 0
    reserved: int = 0
    has_strict_hours: bool = False

    @property
    def available(self) -> int:
        return self.seats - self.filled - self.reserved


@dataclass
class TeamEntity(SimulatedEntity):
    topic: Topic | None = None
    edition: int | None = None
    track: str | None = None
    scope: str = "category"
    project_id: str | None = None
    secondary_direction: str | None = None
    participation: str = "either"
    roles: tuple[str, ...] = ()
    preferred_roles: tuple[str, ...] = ()
    skills: tuple[str, ...] = ()
    weekly_hours: int | None = None
    duration_weeks: int | None = None
    start_week: int | None = None
    collaboration: str | None = None
    goal: str | None = None
    research_stage: str | None = None
    outputs: tuple[str, ...] = ()
    resources: tuple[str, ...] = ()
    positions: tuple[Position, ...] = ()


def same_target(left: TeamEntity, right: TeamEntity) -> bool:
    if left.topic.task != right.topic.task:
        return False
    if left.topic.task == "research":
        if ((left.scope == "exact" or right.scope == "exact")
                and left.project_id and right.project_id and left.project_id != right.project_id):
            return False
        if left.entity_type == right.entity_type == "POST":
            return left.project_id == right.project_id
        return subject_similarity(left, right) > 0
    if left.topic.id != right.topic.id:
        if left.entity_type == right.entity_type == "POST":
            return False
        if left.scope == "exact" or right.scope == "exact":
            return False
        return subject_similarity(left, right) > 0
    return (
        (left.edition is None or right.edition is None or left.edition == right.edition)
        and (left.track is None or right.track is None or left.track == right.track)
    )


def subject_similarity(left: TeamEntity, right: TeamEntity) -> float:
    if left.topic.task != right.topic.task:
        return 0.0
    if left.topic.id == right.topic.id:
        return 1.0
    if left.secondary_direction == right.topic.id or right.secondary_direction == left.topic.id:
        return 0.75
    return 0.45 if left.topic.category == right.topic.category else 0.0


def period_fit(intent: TeamEntity, position: Position) -> float:
    if intent.duration_weeks is None or position.duration_weeks is None:
        return 0.5
    if intent.start_week is None or position.start_week is None:
        return min(1.0, intent.duration_weeks / position.duration_weeks)
    overlap = min(intent.start_week + intent.duration_weeks, position.start_week + position.duration_weeks)
    overlap -= max(intent.start_week, position.start_week)
    return max(0, overlap) / position.duration_weeks


def position_features(intent: TeamEntity, position: Position) -> tuple[float, ...]:
    skills = set(intent.skills)
    required = set(position.required_skills)
    extras = set(position.bonus_skills)
    transferable = {tag for role in ROLE_SKILLS.values() if skills.intersection(role) for tag in role}
    direct = len(skills & required) / max(1, len(required))
    related = len((transferable - skills) & required) / max(1, len(required))
    bonus = len(skills & extras) / max(1, len(extras))
    role_match = float(position.role in intent.roles)
    willing = float(position.role in intent.preferred_roles)
    hours_known = intent.weekly_hours is not None and position.weekly_hours is not None
    hours_fit = min(1.0, intent.weekly_hours / max(1, position.weekly_hours)) if hours_known else 0.5
    return direct, related, bonus, role_match, willing, hours_fit, period_fit(intent, position), float(hours_known)


def position_score(features: tuple[float, ...]) -> float:
    weights = (0.32, 0.13, 0.08, 0.15, 0.08, 0.14, 0.10)
    return sum(weight * value for weight, value in zip(weights, features))


def position_eligible(intent: TeamEntity, position: Position, now: int) -> bool:
    return position.available > 0 and now < position.deadline_step and (
        not position.has_strict_hours or intent.weekly_hours is None or position.weekly_hours is None
        or intent.weekly_hours >= position.weekly_hours
    )


def position_coverage(options: dict[str, tuple[str, ...]], capacities: dict[str, int]) -> int:
    """Maximum bipartite cardinality with one seat per person and capacities per position."""
    occupied: dict[tuple[str, int], str] = {}

    def place(user: str, seen: set[tuple[str, int]]) -> bool:
        for position in options[user]:
            for index in range(capacities[position]):
                seat = (position, index)
                if seat in seen:
                    continue
                seen.add(seat)
                if seat not in occupied or place(occupied[seat], seen):
                    occupied[seat] = user
                    return True
        return False

    return sum(place(user, set()) for user in options)


class TeamGraphMatchingPolicy(OnlineGraphMatchingPolicy):
    MODEL_TYPE = "team_hgt_set_transformer_v1"
    node_types = TEAM_NODE_TYPES
    relations = TEAM_RELATIONS

    def __init__(self, input_dim: int = 128, hidden_dim: int = 128) -> None:
        super().__init__(input_dim, hidden_dim)
        self.position_head = nn.Sequential(
            nn.Linear(hidden_dim * 2 + 8, hidden_dim), nn.GELU(), nn.Linear(hidden_dim, 1)
        )

    def _score_positions(
        self, embeddings: dict[str, Tensor], pairs: PositionPairs | None
    ) -> tuple[Tensor | None, Tensor | None]:
        if pairs is None:
            raise ValueError("team policy requires position observations")
        encoded = torch.cat((
            embeddings["intent"][pairs.intent_indices],
            embeddings["position"][pairs.position_indices],
            pairs.features,
        ), dim=-1)
        return self.position_head(encoded).squeeze(-1), pairs.targets
