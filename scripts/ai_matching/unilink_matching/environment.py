"""供 PPO 训练使用的确定性候选组状态机。

该环境刻意把业务硬约束放在神经网络之外：PPO 只能提出候选组合，正式加入、
帖子合并和新建活动必须经过用户确认与原子状态转移。
"""

from __future__ import annotations

from dataclasses import dataclass, field
from enum import Enum


class EntityKind(str, Enum):
    INTENT = "INTENT"
    POST = "POST"


class GroupStatus(str, Enum):
    ACTIVE = "ACTIVE"
    WAITING_MERGE_CONSENT = "WAITING_MERGE_CONSENT"
    CONVERTED = "CONVERTED"
    EXPIRED = "EXPIRED"


class MergeStatus(str, Enum):
    AVAILABLE = "AVAILABLE"
    WAITING_OWNER_CONSENT = "WAITING_OWNER_CONSENT"
    MERGED = "MERGED"
    REJECTED = "REJECTED"


@dataclass
class Entity:
    entity_id: str
    owner_user_id: str
    school_id: str
    kind: EntityKind
    participant_user_ids: tuple[str, ...] = ()
    active: bool = True
    committed: bool = False
    merged: bool = False

    @property
    def user_ids(self) -> set[str]:
        return {self.owner_user_id, *self.participant_user_ids}


@dataclass
class CandidateGroup:
    group_id: str
    school_id: str
    entity_ids: list[str]
    version: int = 1
    status: GroupStatus = GroupStatus.ACTIVE
    merge_status: MergeStatus = MergeStatus.AVAILABLE
    merge_consents: dict[str, bool | None] = field(default_factory=dict)
    shown_at_step: dict[str, int] = field(default_factory=dict)


@dataclass(frozen=True)
class FormalActivity:
    activity_id: str
    school_id: str
    source_post_ids: tuple[str, ...]
    user_ids: tuple[str, ...]


class CandidateGroupEnvironment:
    """候选组模拟环境及动作掩码所依赖的约束真值。"""

    CREATE_COST = -0.02
    EDIT_COST = -0.01
    SHOW_COST = -0.03

    def __init__(self, max_posts_per_group: int = 3, repeat_show_cooldown: int = 3) -> None:
        if max_posts_per_group < 1:
            raise ValueError("max_posts_per_group must be positive")
        if repeat_show_cooldown < 0:
            raise ValueError("repeat_show_cooldown cannot be negative")
        self.max_posts_per_group = max_posts_per_group
        self.repeat_show_cooldown = repeat_show_cooldown
        self.entities: dict[str, Entity] = {}
        self.groups: dict[str, CandidateGroup] = {}
        self.formal_activities: dict[str, FormalActivity] = {}
        self.current_step = 0
        self._next_group_id = 1
        self._next_activity_id = 1

    def register_entity(self, entity: Entity) -> None:
        if entity.entity_id in self.entities:
            raise ValueError(f"entity already exists: {entity.entity_id}")
        self.entities[entity.entity_id] = entity

    def _entity(self, entity_id: str) -> Entity:
        try:
            return self.entities[entity_id]
        except KeyError as error:
            raise ValueError(f"unknown entity: {entity_id}") from error

    def _group(self, group_id: str) -> CandidateGroup:
        try:
            return self.groups[group_id]
        except KeyError as error:
            raise ValueError(f"unknown candidate group: {group_id}") from error

    @staticmethod
    def _require_version(group: CandidateGroup, expected_version: int) -> None:
        if group.version != expected_version:
            raise ValueError(
                f"candidate group version conflict: expected {expected_version}, actual {group.version}"
            )

    @staticmethod
    def _require_active_group(group: CandidateGroup) -> None:
        if group.status != GroupStatus.ACTIVE:
            raise ValueError(f"candidate group is not editable: {group.status.value}")

    @staticmethod
    def _require_selectable_entity(entity: Entity) -> None:
        if not entity.active or entity.committed or entity.merged:
            raise ValueError(f"entity is not selectable: {entity.entity_id}")

    def group_user_ids(self, group_id: str) -> set[str]:
        group = self._group(group_id)
        user_ids: set[str] = set()
        for entity_id in group.entity_ids:
            user_ids.update(self._entity(entity_id).user_ids)
        return user_ids

    def group_post_ids(self, group_id: str) -> list[str]:
        group = self._group(group_id)
        return [
            entity_id
            for entity_id in group.entity_ids
            if self._entity(entity_id).kind == EntityKind.POST
        ]

    def create_group(self, seed_entity_id: str) -> tuple[CandidateGroup, float]:
        seed = self._entity(seed_entity_id)
        self._require_selectable_entity(seed)
        group_id = f"cg-{self._next_group_id}"
        self._next_group_id += 1
        group = CandidateGroup(group_id=group_id, school_id=seed.school_id, entity_ids=[seed.entity_id])
        self.groups[group_id] = group
        return group, self.CREATE_COST

    def can_add(self, group_id: str, entity_id: str) -> bool:
        try:
            group = self._group(group_id)
            entity = self._entity(entity_id)
            self._require_active_group(group)
            self._require_selectable_entity(entity)
            if entity.school_id != group.school_id or entity_id in group.entity_ids:
                return False
            if entity.kind == EntityKind.POST and len(self.group_post_ids(group_id)) >= self.max_posts_per_group:
                return False
            return True
        except ValueError:
            return False

    def edit_group(
        self,
        group_id: str,
        operation: str,
        entity_id: str,
        *,
        expected_version: int,
    ) -> tuple[CandidateGroup, float]:
        group = self._group(group_id)
        self._require_active_group(group)
        self._require_version(group, expected_version)

        if operation == "ADD":
            if not self.can_add(group_id, entity_id):
                raise ValueError(f"entity cannot be added to candidate group: {entity_id}")
            group.entity_ids.append(entity_id)
        elif operation == "REMOVE":
            if entity_id not in group.entity_ids:
                raise ValueError(f"entity is not in candidate group: {entity_id}")
            if len(group.entity_ids) == 1:
                raise ValueError("cannot remove the final entity; expire the group instead")
            group.entity_ids.remove(entity_id)
        else:
            raise ValueError(f"unknown edit operation: {operation}")

        group.version += 1
        return group, self.EDIT_COST

    def can_show(self, group_id: str, user_id: str) -> bool:
        group = self._group(group_id)
        if group.status != GroupStatus.ACTIVE or user_id not in self.group_user_ids(group_id):
            return False
        last_step = group.shown_at_step.get(user_id)
        return last_step is None or self.current_step - last_step >= self.repeat_show_cooldown

    def show_group(
        self,
        group_id: str,
        user_id: str,
        *,
        expected_version: int,
    ) -> tuple[dict[str, object], float]:
        group = self._group(group_id)
        self._require_active_group(group)
        self._require_version(group, expected_version)
        if not self.can_show(group_id, user_id):
            raise ValueError("candidate group cannot be shown to this user now")
        # 详情先于选择：返回组内全部实体引用，调用方据此加载帖子/意向详情。
        details: dict[str, object] = {
            "groupId": group.group_id,
            "version": group.version,
            "targetUserId": user_id,
            "entityIds": tuple(group.entity_ids),
            "deduplicatedUserIds": tuple(sorted(self.group_user_ids(group_id))),
        }
        group.shown_at_step[user_id] = self.current_step
        group.version += 1
        return details, self.SHOW_COST

    def wait(self, minutes: int) -> float:
        if minutes not in (5, 30, 120):
            raise ValueError("wait duration must be one of 5, 30 or 120 minutes")
        self.current_step += 1
        return -0.001 * minutes

    def commit_user(self, user_id: str) -> float:
        """模拟用户正式选择；同一用户的实体从其他候选组消失。"""

        changed = False
        for entity in self.entities.values():
            if entity.owner_user_id == user_id and entity.active and not entity.merged:
                entity.committed = True
                changed = True
        if not changed:
            raise ValueError(f"user has no selectable entity: {user_id}")
        self.cleanup_invalid_entities()
        return 1.0

    def cleanup_invalid_entities(self) -> None:
        """清理撤回、过期、已组队或已合并实体，并递增受影响组版本。"""

        for group in self.groups.values():
            if group.status not in (GroupStatus.ACTIVE, GroupStatus.WAITING_MERGE_CONSENT):
                continue
            retained = [
                entity_id
                for entity_id in group.entity_ids
                if (entity := self._entity(entity_id)).active and not entity.committed and not entity.merged
            ]
            if retained != group.entity_ids:
                group.entity_ids = retained
                group.version += 1
            if not group.entity_ids:
                group.status = GroupStatus.EXPIRED

    def propose_post_merge(self, group_id: str, *, expected_version: int) -> CandidateGroup:
        group = self._group(group_id)
        self._require_active_group(group)
        self._require_version(group, expected_version)
        post_ids = self.group_post_ids(group_id)
        if len(post_ids) < 2:
            raise ValueError("at least two posts are required for a merge proposal")
        group.merge_consents = {post_id: None for post_id in post_ids}
        group.merge_status = MergeStatus.WAITING_OWNER_CONSENT
        group.status = GroupStatus.WAITING_MERGE_CONSENT
        group.version += 1
        return group

    def record_merge_consent(self, group_id: str, post_id: str, owner_user_id: str, accepted: bool) -> None:
        group = self._group(group_id)
        if group.status != GroupStatus.WAITING_MERGE_CONSENT:
            raise ValueError("candidate group is not waiting for merge consent")
        if post_id not in group.merge_consents:
            raise ValueError("post is not part of the merge proposal")
        if self._entity(post_id).owner_user_id != owner_user_id:
            raise ValueError("only the post owner can decide merge consent")
        group.merge_consents[post_id] = accepted
        if not accepted:
            group.merge_status = MergeStatus.REJECTED
            group.status = GroupStatus.ACTIVE
        group.version += 1

    def finalize_post_merge(self, group_id: str, *, expected_version: int) -> tuple[FormalActivity, float]:
        group = self._group(group_id)
        self._require_version(group, expected_version)
        if group.merge_status != MergeStatus.WAITING_OWNER_CONSENT:
            raise ValueError("candidate group has no pending merge proposal")
        if not group.merge_consents or not all(value is True for value in group.merge_consents.values()):
            raise ValueError("all post owners must accept before merging")

        post_ids = tuple(group.merge_consents)
        activity_id = f"activity-{self._next_activity_id}"
        self._next_activity_id += 1
        activity = FormalActivity(
            activity_id=activity_id,
            school_id=group.school_id,
            source_post_ids=post_ids,
            user_ids=tuple(sorted(self.group_user_ids(group_id))),
        )
        self.formal_activities[activity_id] = activity
        for post_id in post_ids:
            post = self._entity(post_id)
            post.merged = True
            post.active = False
        group.merge_status = MergeStatus.MERGED
        group.status = GroupStatus.CONVERTED
        group.version += 1
        self.cleanup_invalid_entities()
        return activity, 1.5

