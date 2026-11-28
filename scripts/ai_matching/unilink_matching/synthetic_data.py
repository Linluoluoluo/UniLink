"""基于最终标签表的可复现模拟数据生成器。"""

from __future__ import annotations

import hashlib
import json
import math
import random
from collections import Counter, defaultdict
from dataclasses import asdict, dataclass
from datetime import datetime, timedelta, timezone
from itertools import combinations
from pathlib import Path
from typing import Any, Iterable


SHANGHAI = timezone(timedelta(hours=8))
ACTIVE_INTENT_STATUS = "MATCHING"
ACTIVE_POST_STATUS = "RECRUITING"


@dataclass(frozen=True)
class GeneratorConfig:
    seed: int = 20261125
    school_count: int = 3
    user_count: int = 120
    entity_count: int = 240
    pair_sample_count: int = 1200
    scenario_count: int = 24
    start_time: str = "2026-12-01T08:00:00+08:00"
    train_percent: int = 80
    validation_percent: int = 10

    def validate(self) -> None:
        if self.school_count < 1:
            raise ValueError("school_count must be positive")
        if self.user_count < max(8, self.school_count * 3):
            raise ValueError("user_count is too small for the requested schools")
        if self.entity_count < 12:
            raise ValueError("entity_count must be at least 12")
        if self.pair_sample_count < 3:
            raise ValueError("pair_sample_count must be at least 3")
        if self.scenario_count < 1:
            raise ValueError("scenario_count must be positive")
        if self.train_percent <= 0 or self.validation_percent <= 0:
            raise ValueError("train and validation percentages must be positive")
        if self.train_percent + self.validation_percent >= 100:
            raise ValueError("train and validation percentages must leave a test split")
        datetime.fromisoformat(self.start_time)


@dataclass(frozen=True)
class GeneratedDataset:
    metadata: dict[str, Any]
    users: list[dict[str, Any]]
    entities: list[dict[str, Any]]
    pair_samples: list[dict[str, Any]]
    graph: dict[str, Any]
    simulator_hidden: list[dict[str, Any]]
    scenarios: list[dict[str, Any]]

    def fingerprint(self) -> str:
        payload = {
            "users": self.users,
            "entities": self.entities,
            "pairSamples": self.pair_samples,
            "graph": self.graph,
            "simulatorHidden": self.simulator_hidden,
            "scenarios": self.scenarios,
        }
        canonical = json.dumps(payload, ensure_ascii=False, sort_keys=True, separators=(",", ":"))
        return hashlib.sha256(canonical.encode("utf-8")).hexdigest()

    def write(self, output_dir: Path, *, overwrite: bool = False) -> None:
        output_dir.mkdir(parents=True, exist_ok=True)
        files = {
            "metadata.json": [self.metadata],
            "users.jsonl": self.users,
            "entities.jsonl": self.entities,
            "pair_samples.jsonl": self.pair_samples,
            "graph.json": [self.graph],
            "simulator_hidden.jsonl": self.simulator_hidden,
            "ppo_scenarios.jsonl": self.scenarios,
        }
        existing = [name for name in files if (output_dir / name).exists()]
        if existing and not overwrite:
            raise FileExistsError(f"refusing to overwrite generated files: {', '.join(existing)}")
        for name, records in files.items():
            path = output_dir / name
            if name.endswith(".jsonl"):
                text = "".join(
                    json.dumps(record, ensure_ascii=False, sort_keys=True) + "\n" for record in records
                )
            else:
                text = json.dumps(records[0], ensure_ascii=False, sort_keys=True, indent=2) + "\n"
            path.write_text(text, encoding="utf-8")


def load_default_schema() -> dict[str, Any]:
    path = Path(__file__).resolve().parent.parent / "data" / "final_label_schema.json"
    return json.loads(path.read_text(encoding="utf-8"))


class SyntheticDataGenerator:
    """生成 GNN 监督样本和 PPO 在线模拟场景。

    可见数据与模拟器隐藏变量分文件保存，防止把接受概率、耐心等未来信息误喂给模型。
    """

    FORBIDDEN_MODEL_KEYS = {
        "location",
        "campus",
        "region",
        "distance",
        "carpoolorigin",
        "carpooldestination",
        "carpooldeparturewindow",
        "dietaryrequirement",
        "foodsafetyconstraint",
        "feetype",
        "budget",
        "equipmentcondition",
        "venuestatus",
        "sportintensity",
        "sportplaystyle",
        "studystyle",
        "communicationpreference",
        "selfreportedskilllevel",
        "mbti",
        "zodiac",
        "appearancescore",
        "romanceintent",
        "inferredmentalstate",
        "majororcollegebonus",
        "predictednoshowprobability",
        "realtimelocation",
        "fullclassschedule",
    }

    def __init__(self, config: GeneratorConfig, schema: dict[str, Any] | None = None) -> None:
        config.validate()
        self.config = config
        self.schema = schema or load_default_schema()
        self.rng = random.Random(config.seed)
        self.start_time = datetime.fromisoformat(config.start_time).astimezone(SHANGHAI)
        self.catalog: dict[str, list[str]] = self.schema["activityCatalog"]
        self.project_to_category = {
            project: category
            for category, projects in self.catalog.items()
            for project in projects
        }
        self.projects = tuple(self.project_to_category)
        self.keyword_pools: dict[str, list[str]] = self.schema["keywordPools"]
        self._hidden_by_user: dict[str, dict[str, Any]] = {}
        self._arrival_by_entity: dict[str, int] = {}
        self._blocked_pairs: set[tuple[str, str]] = set()

    def generate(self) -> GeneratedDataset:
        self._validate_schema()
        users = self._generate_users()
        self._generate_hidden_user_behaviors(users)
        self._blocked_pairs = self._generate_blocked_pairs(users)
        entities = self._generate_entities(users)
        pair_samples = self._generate_pair_samples(users, entities)
        graph = self._build_graph(users, entities, pair_samples)
        scenarios = self._generate_scenarios(users, entities)
        simulator_hidden = [self._hidden_by_user[user["user_id"]] for user in users]

        metadata = {
            "schemaVersion": self.schema["schemaVersion"],
            "sourceWorkbookSha256": self.schema["sourceWorkbookSha256"],
            "generatorConfig": asdict(self.config),
            "counts": {
                "users": len(users),
                "entities": len(entities),
                "pairSamples": len(pair_samples),
                "graphEdges": len(graph["edges"]),
                "ppoScenarios": len(scenarios),
            },
            "pairFeatureOrder": [
                "overlapMinutesScaled",
                "nearestGapMinutesScaled",
                "fuzzyTimeScore",
                "projectExactScore",
                "keywordJaccard",
                "capacityCompatible",
            ],
            "modelExclusions": self.schema["excludedModelFields"],
            "notes": [
                "时间接近但不重叠的实体仍可成为正样本，时间只作连续软特征。",
                "simulator_hidden.jsonl 仅供环境采样，不得作为模型输入。",
                "地点、拼车起终点、饮食、费用、装备和个性画像不会出现在模型记录中。",
            ],
        }
        provisional = GeneratedDataset(
            metadata=metadata,
            users=users,
            entities=entities,
            pair_samples=pair_samples,
            graph=graph,
            simulator_hidden=simulator_hidden,
            scenarios=scenarios,
        )
        metadata["datasetFingerprint"] = provisional.fingerprint()
        dataset = GeneratedDataset(
            metadata=metadata,
            users=users,
            entities=entities,
            pair_samples=pair_samples,
            graph=graph,
            simulator_hidden=simulator_hidden,
            scenarios=scenarios,
        )
        self.validate_dataset(dataset)
        return dataset

    def _validate_schema(self) -> None:
        if any("其他" in category for category in self.catalog):
            raise ValueError("the final activity catalog cannot contain an 'other' category")
        projects = [project for values in self.catalog.values() for project in values]
        if any("其他" in project for project in projects):
            raise ValueError("the final activity catalog cannot contain an 'other' project")
        if len(projects) != len(set(projects)):
            raise ValueError("activity projects must be unique")
        if self.schema["candidateGroup"]["maxPostsPerCandidateGroup"] != 3:
            raise ValueError("final schema requires maxPostsPerCandidateGroup=3")
        if self.schema["ppo"]["actions"] != ["WAIT", "CREATE_GROUP", "EDIT_GROUP", "SHOW_GROUP"]:
            raise ValueError("unexpected PPO action schema")

    def _split(self, record_id: str) -> str:
        digest = hashlib.sha256(f"{self.config.seed}:{record_id}".encode("utf-8")).digest()
        percentile = int.from_bytes(digest[:4], "big") % 100
        if percentile < self.config.train_percent:
            return "train"
        if percentile < self.config.train_percent + self.config.validation_percent:
            return "validation"
        return "test"

    def _generate_users(self) -> list[dict[str, Any]]:
        users: list[dict[str, Any]] = []
        for index in range(self.config.user_count):
            user_id = f"user-{index + 1:05d}"
            school_id = f"school-{index % self.config.school_count + 1:02d}"
            preference_count = self.rng.randint(1, 4)
            preferred_projects = self.rng.sample(self.projects, preference_count)
            is_student = self.rng.random() < 0.94
            is_approved = self.rng.random() < 0.97
            history_count = self.rng.randint(0, 40)
            users.append(
                {
                    "user_id": user_id,
                    "school_id": school_id,
                    "identity": "STUDENT" if is_student else "ALUMNI",
                    "auth_status": "APPROVED" if is_approved else "PENDING",
                    "preferred_activity_projects": preferred_projects,
                    "historical_activity_count": history_count,
                    # 新用户用 null 表示未知，不能误写成 0。
                    "historical_positive_rate": (
                        None if history_count == 0 else round(self.rng.betavariate(6, 2), 4)
                    ),
                    "split": self._split(user_id),
                }
            )
        return users

    def _generate_hidden_user_behaviors(self, users: Iterable[dict[str, Any]]) -> None:
        for user in users:
            user_id = user["user_id"]
            self._hidden_by_user[user_id] = {
                "user_id": user_id,
                "arrival_step": self.rng.randint(0, 24),
                "patience_steps": self.rng.randint(4, 24),
                "base_acceptance_probability": round(self.rng.betavariate(4, 3), 4),
                "response_delay_steps": max(1, int(self.rng.lognormvariate(0.8, 0.55))),
                "exit_probability": round(self.rng.betavariate(1.5, 18), 4),
                "post_owner_merge_acceptance_probability": round(self.rng.betavariate(5, 2.5), 4),
            }

    def _generate_blocked_pairs(self, users: list[dict[str, Any]]) -> set[tuple[str, str]]:
        by_school: dict[str, list[str]] = defaultdict(list)
        for user in users:
            by_school[user["school_id"]].append(user["user_id"])
        blocked: set[tuple[str, str]] = set()
        target_count = max(1, self.config.user_count // 25)
        schools = tuple(by_school)
        while len(blocked) < target_count:
            school = self.rng.choice(schools)
            if len(by_school[school]) < 2:
                continue
            left, right = self.rng.sample(by_school[school], 2)
            blocked.add(tuple(sorted((left, right))))
        return blocked

    def _project_for_user(self, user: dict[str, Any]) -> str:
        if self.rng.random() < 0.72:
            return self.rng.choice(user["preferred_activity_projects"])
        return self.rng.choice(self.projects)

    def _keywords(self, category: str) -> list[str]:
        count = self.rng.randint(1, min(5, len(self.keyword_pools[category])))
        return self.rng.sample(self.keyword_pools[category], count)

    def _time_windows(self, *, intent: bool) -> list[list[str]]:
        window_count = self.rng.randint(1, 3) if intent else 1
        windows: list[tuple[datetime, datetime]] = []
        for _ in range(window_count):
            start_minutes = self.rng.randrange(60, 14 * 24 * 60, 30)
            duration = self.rng.choice((30, 60, 90, 120, 180, 240)) if intent else self.rng.choice((60, 90, 120, 180))
            start = self.start_time + timedelta(minutes=start_minutes)
            windows.append((start, start + timedelta(minutes=duration)))
        windows.sort(key=lambda item: item[0])
        return [[start.isoformat(), end.isoformat()] for start, end in windows]

    def _generate_entities(self, users: list[dict[str, Any]]) -> list[dict[str, Any]]:
        user_by_id = {user["user_id"]: user for user in users}
        approved_students_by_school: dict[str, list[str]] = defaultdict(list)
        for user in users:
            if user["identity"] == "STUDENT" and user["auth_status"] == "APPROVED":
                approved_students_by_school[user["school_id"]].append(user["user_id"])

        entities: list[dict[str, Any]] = []
        intent_index = 0
        post_index = 0
        for index in range(self.config.entity_count):
            owner = users[index % len(users)] if index < len(users) else self.rng.choice(users)
            entity_type = "INTENT" if self.rng.random() < 0.62 else "POST"
            if entity_type == "INTENT":
                intent_index += 1
                entity_id = f"intent-{intent_index:05d}"
            else:
                post_index += 1
                entity_id = f"post-{post_index:05d}"

            project = self._project_for_user(owner)
            category = self.project_to_category[project]
            time_windows = self._time_windows(intent=entity_type == "INTENT")
            minimum_people = self.rng.randint(2, 4)
            maximum_people = self.rng.randint(minimum_people, min(10, minimum_people + 5))
            arrival_step = self.rng.randint(0, 48)
            self._arrival_by_entity[entity_id] = arrival_step
            created_at = self.start_time + timedelta(minutes=30 * arrival_step)
            activity_start = datetime.fromisoformat(time_windows[0][0])
            deadline = min(activity_start - timedelta(minutes=30), created_at + timedelta(hours=self.rng.randint(4, 72)))
            if deadline <= created_at:
                deadline = created_at + timedelta(minutes=30)

            if entity_type == "INTENT":
                status = self.rng.choices(
                    ["MATCHING", "PAUSED", "JOINED", "EXPIRED", "WITHDRAWN"],
                    weights=[82, 6, 4, 5, 3],
                    k=1,
                )[0]
                current_members = [owner["user_id"]]
                organizer_willingness = self.rng.random() < 0.58
                smart_recruitment = True
            else:
                status = self.rng.choices(
                    ["RECRUITING", "IN_PROGRESS", "ENDED", "CANCELLED"],
                    weights=[82, 6, 8, 4],
                    k=1,
                )[0]
                eligible_members = [
                    user_id
                    for user_id in approved_students_by_school[owner["school_id"]]
                    if user_id != owner["user_id"]
                ]
                extra_member_count = min(self.rng.randint(0, max(0, minimum_people - 1)), len(eligible_members))
                current_members = [owner["user_id"], *self.rng.sample(eligible_members, extra_member_count)]
                organizer_willingness = True
                smart_recruitment = self.rng.random() < 0.9

            entity = {
                "entity_id": entity_id,
                "entity_type": entity_type,
                "owner_user_id": owner["user_id"],
                "school_id": owner["school_id"],
                "activity_category": category,
                "activity_project": project,
                "time_windows": time_windows,
                "minimum_people": minimum_people,
                "maximum_people": maximum_people,
                "deadline": deadline.isoformat(),
                "organizer_willingness": organizer_willingness,
                "keywords": self._keywords(category),
                "status": status,
                "current_member_ids": current_members,
                "current_member_count": len(set(current_members)),
                "activity_version": self.rng.randint(1, 4),
                "smart_recruitment": smart_recruitment,
                "created_at": created_at.isoformat(),
                "split": self._split(entity_id),
            }
            # 输入资格保留为显式状态，不用模型从身份或学校字段中猜测。
            entity["school_eligible"] = True
            entity["identity_eligible"] = (
                user_by_id[owner["user_id"]]["identity"] == "STUDENT"
                and user_by_id[owner["user_id"]]["auth_status"] == "APPROVED"
            )
            entities.append(entity)
        return entities

    @staticmethod
    def _parse_windows(entity: dict[str, Any]) -> list[tuple[datetime, datetime]]:
        return [
            (datetime.fromisoformat(start), datetime.fromisoformat(end))
            for start, end in entity["time_windows"]
        ]

    @staticmethod
    def time_features(left: dict[str, Any], right: dict[str, Any]) -> tuple[int, int, float]:
        """最大重叠、最近间隔和连续模糊时间分；没有重叠也不硬过滤。"""

        maximum_overlap = 0
        minimum_gap: int | None = None
        for left_start, left_end in SyntheticDataGenerator._parse_windows(left):
            for right_start, right_end in SyntheticDataGenerator._parse_windows(right):
                overlap = max(0, int((min(left_end, right_end) - max(left_start, right_start)).total_seconds() // 60))
                maximum_overlap = max(maximum_overlap, overlap)
                if overlap > 0:
                    gap = 0
                elif left_end <= right_start:
                    gap = int((right_start - left_end).total_seconds() // 60)
                else:
                    gap = int((left_start - right_end).total_seconds() // 60)
                minimum_gap = gap if minimum_gap is None else min(minimum_gap, gap)
        gap_minutes = minimum_gap or 0
        if maximum_overlap > 0:
            fuzzy_score = 0.65 + 0.35 * (1.0 - math.exp(-maximum_overlap / 90.0))
        else:
            fuzzy_score = 0.65 * math.exp(-gap_minutes / 120.0)
        return maximum_overlap, gap_minutes, round(max(0.0, min(1.0, fuzzy_score)), 6)

    @staticmethod
    def _keyword_jaccard(left: dict[str, Any], right: dict[str, Any]) -> float:
        left_keywords = set(left["keywords"])
        right_keywords = set(right["keywords"])
        union = left_keywords | right_keywords
        return 0.0 if not union else len(left_keywords & right_keywords) / len(union)

    @staticmethod
    def _pair_kind(left: dict[str, Any], right: dict[str, Any]) -> str:
        kinds = sorted((left["entity_type"], right["entity_type"]))
        if kinds == ["INTENT", "INTENT"]:
            return "intent_intent"
        if kinds == ["POST", "POST"]:
            return "post_post"
        return "intent_post"

    @staticmethod
    def _entity_active(entity: dict[str, Any]) -> bool:
        if entity["entity_type"] == "INTENT":
            return entity["status"] == ACTIVE_INTENT_STATUS
        return entity["status"] == ACTIVE_POST_STATUS and bool(entity["smart_recruitment"])

    @staticmethod
    def _sigmoid(value: float) -> float:
        return 1.0 / (1.0 + math.exp(-value))

    def _hard_failure_reasons(self, left: dict[str, Any], right: dict[str, Any]) -> list[str]:
        unique_users = set(left["current_member_ids"]) | set(right["current_member_ids"])
        capacity_compatible = len(unique_users) <= min(left["maximum_people"], right["maximum_people"])
        owner_pair = tuple(sorted((left["owner_user_id"], right["owner_user_id"])))
        reasons: list[str] = []
        if left["school_id"] != right["school_id"]:
            reasons.append("CROSS_SCHOOL")
        if left["owner_user_id"] == right["owner_user_id"]:
            reasons.append("SAME_OWNER")
        if owner_pair in self._blocked_pairs:
            reasons.append("BLOCKED")
        if not self._entity_active(left) or not self._entity_active(right):
            reasons.append("INACTIVE_ENTITY")
        if not left["identity_eligible"] or not right["identity_eligible"]:
            reasons.append("IDENTITY_INELIGIBLE")
        if not capacity_compatible:
            reasons.append("CAPACITY_EXCEEDED")
        return reasons

    def _pair_record(
        self,
        pair_id: str,
        left: dict[str, Any],
        right: dict[str, Any],
    ) -> dict[str, Any]:
        overlap, gap, fuzzy_time_score = self.time_features(left, right)
        same_project = left["activity_project"] == right["activity_project"]
        same_category = left["activity_category"] == right["activity_category"]
        project_score = 1.0 if same_project else (0.45 if same_category else 0.0)
        keyword_jaccard = self._keyword_jaccard(left, right)
        unique_users = set(left["current_member_ids"]) | set(right["current_member_ids"])
        capacity_compatible = len(unique_users) <= min(left["maximum_people"], right["maximum_people"])
        organizer_available = (
            left["entity_type"] == "POST"
            or right["entity_type"] == "POST"
            or left["organizer_willingness"]
            or right["organizer_willingness"]
        )
        hard_failure_reasons = self._hard_failure_reasons(left, right)
        hard_eligible = not hard_failure_reasons

        left_acceptance = self._hidden_by_user[left["owner_user_id"]]["base_acceptance_probability"]
        right_acceptance = self._hidden_by_user[right["owner_user_id"]]["base_acceptance_probability"]
        latent_acceptance = (left_acceptance + right_acceptance) / 2.0
        raw_score = (
            -2.3
            + 2.5 * project_score
            + 1.6 * fuzzy_time_score
            + 1.1 * keyword_jaccard
            + 0.45 * float(capacity_compatible)
            + 0.45 * float(organizer_available)
            + 1.2 * (latent_acceptance - 0.5)
            + self.rng.gauss(0.0, 0.22)
        )
        probability = self._sigmoid(raw_score) if hard_eligible else 0.0
        accepted = hard_eligible and self.rng.random() < probability
        pair_kind = self._pair_kind(left, right)

        return {
            "pair_id": pair_id,
            "pair_kind": pair_kind,
            "left_entity_id": left["entity_id"],
            "right_entity_id": right["entity_id"],
            "school_id": left["school_id"] if left["school_id"] == right["school_id"] else None,
            "features": {
                "overlap_minutes": overlap,
                "nearest_gap_minutes": gap,
                "fuzzy_time_score": fuzzy_time_score,
                "project_exact_score": project_score,
                "keyword_jaccard": round(keyword_jaccard, 6),
                "capacity_compatible": capacity_compatible,
                "organizer_available": organizer_available,
            },
            "model_feature_vector": [
                round(min(overlap, 360) / 360.0, 6),
                round(min(gap, 720) / 720.0, 6),
                fuzzy_time_score,
                project_score,
                round(keyword_jaccard, 6),
                float(capacity_compatible),
            ],
            "hard_eligible": hard_eligible,
            "hard_failure_reasons": hard_failure_reasons,
            "labels": {
                "compatibility_probability": round(probability, 6),
                "accepted": accepted,
                "post_merge_compatible": (
                    pair_kind == "post_post" and accepted and same_project and capacity_compatible
                ),
            },
            "split": self._split(pair_id),
        }

    def _generate_pair_samples(
        self,
        users: list[dict[str, Any]],
        entities: list[dict[str, Any]],
    ) -> list[dict[str, Any]]:
        del users
        intents = [entity for entity in entities if entity["entity_type"] == "INTENT"]
        posts = [entity for entity in entities if entity["entity_type"] == "POST"]
        buckets = {
            "intent_intent": (intents, intents),
            "intent_post": (intents, posts),
            "post_post": (posts, posts),
        }
        pair_kind_counts = {
            pair_kind: self.config.pair_sample_count // len(buckets)
            for pair_kind in buckets
        }
        for pair_kind in tuple(buckets)[: self.config.pair_sample_count % len(buckets)]:
            pair_kind_counts[pair_kind] += 1

        selected_pairs: list[tuple[dict[str, Any], dict[str, Any]]] = []
        for pair_kind, (left_bucket, right_bucket) in buckets.items():
            all_pairs: list[tuple[dict[str, Any], dict[str, Any]]] = []
            seen: set[tuple[str, str]] = set()
            for left in left_bucket:
                for right in right_bucket:
                    if left["entity_id"] == right["entity_id"]:
                        continue
                    key = tuple(sorted((left["entity_id"], right["entity_id"])))
                    if key in seen:
                        continue
                    seen.add(key)
                    all_pairs.append((left, right))

            eligible_exact: list[tuple[dict[str, Any], dict[str, Any]]] = []
            eligible_near_time: list[tuple[dict[str, Any], dict[str, Any]]] = []
            eligible_same_category: list[tuple[dict[str, Any], dict[str, Any]]] = []
            eligible_other: list[tuple[dict[str, Any], dict[str, Any]]] = []
            eligible_all: list[tuple[dict[str, Any], dict[str, Any]]] = []
            ineligible: list[tuple[dict[str, Any], dict[str, Any]]] = []
            for left, right in all_pairs:
                if self._hard_failure_reasons(left, right):
                    ineligible.append((left, right))
                else:
                    pair = (left, right)
                    eligible_all.append(pair)
                    overlap, gap, _ = self.time_features(left, right)
                    if overlap > 0 or gap <= 120:
                        eligible_near_time.append(pair)
                    if left["activity_project"] == right["activity_project"]:
                        eligible_exact.append(pair)
                    elif left["activity_category"] == right["activity_category"]:
                        eligible_same_category.append(pair)
                    else:
                        eligible_other.append(pair)

            for pool in (
                eligible_exact,
                eligible_near_time,
                eligible_same_category,
                eligible_other,
                eligible_all,
                ineligible,
            ):
                self.rng.shuffle(pool)
            required = pair_kind_counts[pair_kind]
            eligible_target = round(required * 0.7)
            eligible_selection: list[tuple[dict[str, Any], dict[str, Any]]] = []
            used: set[tuple[str, str]] = set()

            def add_unique(pool: list[tuple[dict[str, Any], dict[str, Any]]], count: int) -> None:
                for pair in pool:
                    if count <= 0 or len(eligible_selection) >= eligible_target:
                        break
                    key = tuple(sorted((pair[0]["entity_id"], pair[1]["entity_id"])))
                    if key in used:
                        continue
                    eligible_selection.append(pair)
                    used.add(key)
                    count -= 1

            add_unique(eligible_exact, round(eligible_target * 0.25))
            add_unique(eligible_near_time, round(eligible_target * 0.35))
            add_unique(eligible_same_category, round(eligible_target * 0.20))
            add_unique(eligible_other, eligible_target - len(eligible_selection))
            add_unique(eligible_all, eligible_target - len(eligible_selection))

            ineligible_needed = required - len(eligible_selection)
            if ineligible_needed > len(ineligible):
                raise ValueError(f"not enough hard-negative pairs for {pair_kind}")
            selected = [*eligible_selection, *ineligible[:ineligible_needed]]
            if len(selected) != required:
                raise ValueError(f"not enough eligible entity pairs for {pair_kind}")
            self.rng.shuffle(selected)
            selected_pairs.extend(selected)

        self.rng.shuffle(selected_pairs)
        samples = [
            self._pair_record(f"pair-{index + 1:07d}", left, right)
            for index, (left, right) in enumerate(selected_pairs)
        ]
        return samples

    def _build_graph(
        self,
        users: list[dict[str, Any]],
        entities: list[dict[str, Any]],
        pair_samples: list[dict[str, Any]],
    ) -> dict[str, Any]:
        activity_nodes = [
            {
                "activity_id": f"activity-project-{index + 1:03d}",
                "activity_category": self.project_to_category[project],
                "activity_project": project,
            }
            for index, project in enumerate(self.projects)
        ]
        project_id = {node["activity_project"]: node["activity_id"] for node in activity_nodes}
        keywords = sorted({keyword for entity in entities for keyword in entity["keywords"]})
        keyword_id = {keyword: f"keyword-{index + 1:03d}" for index, keyword in enumerate(keywords)}
        edges: list[dict[str, Any]] = []

        for entity in entities:
            entity_type = entity["entity_type"].lower()
            edges.append(
                {
                    "source_type": "user",
                    "source_id": entity["owner_user_id"],
                    "relation": "publishes",
                    "target_type": entity_type,
                    "target_id": entity["entity_id"],
                    "weight": 1.0,
                }
            )
            edges.append(
                {
                    "source_type": entity_type,
                    "source_id": entity["entity_id"],
                    "relation": "in_activity",
                    "target_type": "activity",
                    "target_id": project_id[entity["activity_project"]],
                    "weight": 1.0,
                }
            )
            for keyword in entity["keywords"]:
                edges.append(
                    {
                        "source_type": entity_type,
                        "source_id": entity["entity_id"],
                        "relation": "has_keyword",
                        "target_type": "keyword",
                        "target_id": keyword_id[keyword],
                        "weight": 1.0 / len(entity["keywords"]),
                    }
                )

        for user in users:
            for rank, project in enumerate(user["preferred_activity_projects"]):
                edges.append(
                    {
                        "source_type": "user",
                        "source_id": user["user_id"],
                        "relation": "prefers_activity",
                        "target_type": "activity",
                        "target_id": project_id[project],
                        "weight": round(1.0 / (rank + 1), 6),
                    }
                )

        cooccurrence: Counter[tuple[str, str]] = Counter()
        for entity in entities:
            for left, right in combinations(sorted(entity["keywords"]), 2):
                cooccurrence[(left, right)] += 1
        for (left, right), count in sorted(cooccurrence.items()):
            edges.append(
                {
                    "source_type": "keyword",
                    "source_id": keyword_id[left],
                    "relation": "co_occurs",
                    "target_type": "keyword",
                    "target_id": keyword_id[right],
                    "weight": count,
                }
            )

        entity_by_id = {entity["entity_id"]: entity for entity in entities}
        feedback_seen: set[tuple[str, str, str]] = set()
        for pair in pair_samples:
            left_owner = entity_by_id[pair["left_entity_id"]]["owner_user_id"]
            right_owner = entity_by_id[pair["right_entity_id"]]["owner_user_id"]
            if left_owner == right_owner or not pair["hard_eligible"]:
                continue
            relation = "positive_feedback" if pair["labels"]["accepted"] else "negative_feedback"
            feedback_key = (*sorted((left_owner, right_owner)), relation)
            if feedback_key in feedback_seen:
                continue
            feedback_seen.add(feedback_key)
            edges.append(
                {
                    "source_type": "user",
                    "source_id": left_owner,
                    "relation": relation,
                    "target_type": "user",
                    "target_id": right_owner,
                    "weight": 1.0,
                }
            )

        return {
            "nodes": {
                "users": users,
                "intents": [entity for entity in entities if entity["entity_type"] == "INTENT"],
                "posts": [entity for entity in entities if entity["entity_type"] == "POST"],
                "activities": activity_nodes,
                "keywords": [
                    {"keyword_id": keyword_id[keyword], "text": keyword}
                    for keyword in keywords
                ],
            },
            "edges": edges,
            "blocked_user_pairs": [list(pair) for pair in sorted(self._blocked_pairs)],
        }

    def _generate_scenarios(
        self,
        users: list[dict[str, Any]],
        entities: list[dict[str, Any]],
    ) -> list[dict[str, Any]]:
        users_by_school: dict[str, list[dict[str, Any]]] = defaultdict(list)
        entities_by_school: dict[str, list[dict[str, Any]]] = defaultdict(list)
        for user in users:
            users_by_school[user["school_id"]].append(user)
        for entity in entities:
            entities_by_school[entity["school_id"]].append(entity)

        scenarios: list[dict[str, Any]] = []
        schools = sorted(users_by_school)
        for index in range(self.config.scenario_count):
            scenario_id = f"scenario-{index + 1:04d}"
            school_id = schools[index % len(schools)]
            school_entities = entities_by_school[school_id]
            arrival_events = [
                {
                    "step": self._arrival_by_entity[entity["entity_id"]],
                    "entity_id": entity["entity_id"],
                    "entity_type": entity["entity_type"],
                }
                for entity in school_entities
            ]
            arrival_events.sort(key=lambda event: (event["step"], event["entity_id"]))
            user_ids = {user["user_id"] for user in users_by_school[school_id]}
            scenarios.append(
                {
                    "scenario_id": scenario_id,
                    "school_id": school_id,
                    "start_time": self.start_time.isoformat(),
                    "step_minutes": 30,
                    "episode_steps": 48,
                    "arrival_events": arrival_events,
                    "hidden_user_behavior_ids": sorted(user_ids),
                    "blocked_user_pairs": [
                        list(pair) for pair in sorted(self._blocked_pairs) if pair[0] in user_ids
                    ],
                    "max_posts_per_candidate_group": self.schema["candidateGroup"]["maxPostsPerCandidateGroup"],
                    "ppo_actions": self.schema["ppo"]["actions"],
                    "reward": self.schema["ppo"]["reward"],
                    "split": self._split(scenario_id),
                }
            )
        return scenarios

    @staticmethod
    def _normalized_key(key: str) -> str:
        return "".join(character for character in key.lower() if character.isalnum())

    def _assert_no_forbidden_keys(self, value: Any, path: str) -> None:
        if isinstance(value, dict):
            for key, nested in value.items():
                normalized = self._normalized_key(str(key))
                if normalized in self.FORBIDDEN_MODEL_KEYS:
                    raise ValueError(f"discarded model field found at {path}.{key}")
                self._assert_no_forbidden_keys(nested, f"{path}.{key}")
        elif isinstance(value, list):
            for index, nested in enumerate(value):
                self._assert_no_forbidden_keys(nested, f"{path}[{index}]")

    def validate_dataset(self, dataset: GeneratedDataset) -> None:
        self._assert_no_forbidden_keys(dataset.users, "users")
        self._assert_no_forbidden_keys(dataset.entities, "entities")
        self._assert_no_forbidden_keys(dataset.pair_samples, "pairSamples")
        self._assert_no_forbidden_keys(dataset.graph, "graph")
        for entity in dataset.entities:
            if entity["activity_project"] not in self.project_to_category:
                raise ValueError(f"unknown activity project: {entity['activity_project']}")
            if entity["activity_category"] != self.project_to_category[entity["activity_project"]]:
                raise ValueError("activity category/project mismatch")
            if not 1 <= len(entity["keywords"]) <= 5:
                raise ValueError("each entity must contain 1 to 5 keywords")
            if any("其他" in keyword for keyword in entity["keywords"]):
                raise ValueError("keywords must not recreate an 'other' activity enum")
        if {sample["pair_kind"] for sample in dataset.pair_samples} != {
            "intent_intent",
            "intent_post",
            "post_post",
        }:
            raise ValueError("all three pair kinds must be represented")
        for sample in dataset.pair_samples:
            if len(sample["model_feature_vector"]) != 6:
                raise ValueError("pair model feature vector must match PairCompatibilityHeads")
            if not 0.0 <= sample["features"]["fuzzy_time_score"] <= 1.0:
                raise ValueError("fuzzy time score must be within [0, 1]")
            if sample["features"]["overlap_minutes"] == 0 and sample["hard_failure_reasons"] == ["TIME_CONFLICT"]:
                raise ValueError("time proximity cannot be used as a hard filter")
        if any(scenario["max_posts_per_candidate_group"] != 3 for scenario in dataset.scenarios):
            raise ValueError("scenario post limit must be 3")

