"""Online competition and research recruitment using the shared candidate and PPO engine."""

from __future__ import annotations

import math
import random
from dataclasses import dataclass
from itertools import combinations

import torch

from .environment import Entity, EntityKind, GroupStatus
from .online_model import PositionPairs
from .online_simulator import OnlineMatchingSimulator, PendingResponse, SimulatedUser
from .synthetic_data import load_default_schema
from .team_domain import (
    COLLABORATION, GOALS, OUTPUTS, RESOURCES, ROLE_SKILLS, STAGES, TEAM_NODE_TYPES, TEAM_RELATIONS,
    Position, TeamEntity, TeamSimulatorConfig, position_coverage, position_eligible,
    position_features, position_score, same_target, subject_similarity, team_catalog,
)


@dataclass
class Application:
    intent_id: str
    post_id: str
    position: Position
    due_step: int
    invite_expires_step: int | None = None


class TeamMatchingSimulator(OnlineMatchingSimulator):
    graph_node_types = TEAM_NODE_TYPES
    graph_relations = TEAM_RELATIONS

    def __init__(self, config: TeamSimulatorConfig, schema=None) -> None:
        if config.embedding_dim < 128:
            raise ValueError("team observations require at least 128 features")
        if not 0.0 <= config.dual_entry_probability <= 1.0:
            raise ValueError("dual_entry_probability is outside [0,1]")
        if schema is None:
            schema = load_default_schema()
            schema["activityCatalog"] = {}
            for topic in team_catalog():
                schema["activityCatalog"].setdefault(topic.category, []).append(topic.id)
            schema["keywordPools"] = {}
            schema["ppo"]["waitMinutes"] = [30, 720, 1440]
            schema["ppo"]["softConstraintThresholds"].update(longWaitMinutes=720, penaltyUnitMinutes=720)
            schema["ppo"]["reward"].update(
                waitCostPerMinute=-0.00005, firstFormalSelection=1.0,
                applicationSubmitted=0.06, invitationIssued=0.12, seatFilled=0.35,
                duplicateExposurePenalty=-0.12,
            )
            if config.dense_training:
                schema["ppo"]["potentialDiscount"] = 0.99
                schema["ppo"]["reward"].update(
                    firstFormalSelection=0.0, applicationSubmitted=0.10, invitationIssued=0.25,
                    seatFilled=3.0, formalGroupEstablished=0.0, duplicateExposurePenalty=-0.05,
                    actionableLongWaitPenaltyPer30Minutes=-0.05,
                    candidateGroupQuantityPotential=0.05, candidateGroupCoveragePotential=0.10,
                    candidateGroupDiversityPotential=0.05,
                )
        if any(minutes % config.base_step_minutes for minutes in schema["ppo"]["waitMinutes"]):
            raise ValueError("the team clock must divide all three wait durations")
        super().__init__(config, schema)
        self.topics = {topic.id: topic for topic in team_catalog()}
        self.applications: dict[tuple[str, str], Application] = {}
        self.memberships: dict[str, set[tuple[str, int | None]]] = {}
        self.exposures: dict[tuple[str, frozenset[str]], int] = {}
        self.fast_feedback = False
        self.effective_show_budget: int | None = None

    def fork(self, config, *, for_evaluation=False):
        environment = super().fork(config, for_evaluation=for_evaluation)
        environment.fast_feedback = self.fast_feedback and not for_evaluation
        return environment

    def reset(self, seed: int | None = None):
        self.applications.clear()
        self.memberships.clear()
        self.exposures.clear()
        self.closed_applications: set[tuple[str, str]] = set()
        self.first_joined_users: set[str] = set()
        self.coverage_cache: dict[tuple[str, ...], tuple[int, int, int]] = {}
        self.position_cache: dict[tuple[str, str], tuple[Position, ...]] = {}
        self.score_cache: dict[tuple[str, str], float] = {}
        self.position_exposures: dict[tuple[str, str, int], int] = {}
        self.population_ticks = 0
        self.population_sum = 0
        self.dense_ticks = 0
        episode_seed = seed if seed is not None else self.config.seed + (self.episode_index + 1) * 1009
        selector = random.Random(episode_seed ^ 0x44A153)
        self.response_rng = random.Random(episode_seed ^ 0x32372B)
        # Sample a cohort per episode to keep the market dense while keeping every catalog item reachable.
        self.cohort = tuple(selector.sample(list(self.topics), 4))
        return super().reset(seed)

    def _ticks(self, hours: float) -> int:
        return max(1, math.ceil(hours * 60 / self.config.base_step_minutes))

    def _arrival_multiplier(self) -> float:
        typical = super()._arrival_multiplier()
        if self.config.dense_training and self.active_user_count < 112:
            replenishment_per_hour = min(4.0, 2.0 + (112 - self.active_user_count) / 8)
            return max(typical, replenishment_per_hour / self.arrival_rate_per_hour)
        return typical

    def _focus_entity(self):
        if not self.config.dense_training:
            return super()._focus_entity()
        by_owner = {}
        for entity_id, entity in self.entities.items():
            if self._is_entity_selectable(entity_id):
                by_owner.setdefault(entity.owner_user_id, entity)
        eligible = list(by_owner.values())
        return eligible[self.current_step % len(eligible)] if eligible else None

    def _arrive_user(self) -> None:
        if self.active_user_count >= self.config.maximum_active_users:
            return
        self.user_counter += 1
        user = SimulatedUser(
            user_id=f"team-user-{self.user_counter:06d}",
            arrival_step=self.current_step,
            preferred_projects=(self.rng.choice(self.cohort),),
            patience_steps=self._ticks(self.rng.uniform(48, 192)),
            base_acceptance_probability=self.rng.betavariate(5, 2),
            ignore_probability=self.rng.betavariate(1.5, 9),
            response_delay_steps=self._ticks(self.rng.uniform(*(0.5, 3) if self.fast_feedback else (1, 12))),
            exit_probability_per_hour=self.rng.betavariate(1.2, 48) / 24,
            merge_acceptance_probability=0,
        )
        self.users[user.user_id] = user
        self._create_entity_for_user(user)
        if (self.entities[user.entity_ids[0]].entity_type == "POST"
                and self.rng.random() < self.config.dual_entry_probability):
            self._create_entity_for_user(user, force_intent=True)
        self.metrics.increment("arrivals")

    def _create_entity_for_user(self, user: SimulatedUser, *, force_intent: bool = False) -> None:
        self.entity_counter += 1
        is_post = not force_intent and self.rng.random() < 0.34
        entity_id = f"team-{'post' if is_post else 'intent'}-{self.entity_counter:06d}"
        topic = self.topics[user.preferred_projects[0]]
        is_research = topic.task == "research"
        scope = "exact" if is_post else self.rng.choices(("exact", "category", "open"), (48, 38, 14))[0]
        project_id = (
            f"lab-{topic.id}-{self.rng.choices((1, 2), (8, 2))[0]}"
            if is_research and scope == "exact" else None
        )
        track = self.rng.choice(topic.tracks) if topic.tracks and (is_post or self.rng.random() < 0.55) else None
        roles = tuple(self.rng.sample(list(ROLE_SKILLS), self.rng.randint(1, 3)))
        skills = tuple(sorted({self.rng.choice(ROLE_SKILLS[role]) for role in roles} |
                              {ROLE_SKILLS[roles[0]][0]}))
        deadline = self.current_step + self._ticks(self.rng.uniform(12, 120)) if is_post else 10**9
        hours = self.rng.choice((4, 6, 8, 12, 16, None))
        weeks = self.rng.choice((4, 6, 8, 12, 16, None))
        start_week = self.rng.choice((0, 0, 1, 2, None))
        positions = tuple(
            Position(f"{entity_id}-gap-{i}", role, ROLE_SKILLS[role][:1], ROLE_SKILLS[role][1:],
                     self.rng.choice((1, 1, 2)), self.rng.choice((hours, hours, 6, 12)),
                     self.rng.choice((weeks, weeks, 4, 8)), start_week, deadline,
                     has_strict_hours=self.rng.random() < 0.12)
            for i, role in enumerate(self.rng.sample(list(ROLE_SKILLS), self.rng.randint(1, 3)), 1)
        ) if is_post else ()
        secondary = tuple(t.id for t in self.topics.values() if t.task == "research" and t.id != topic.id)
        entity = TeamEntity(
            entity_id=entity_id, entity_type="POST" if is_post else "INTENT", owner_user_id=user.user_id,
            activity_category=topic.category, activity_project=topic.id, keywords=(),
            window_start_step=0, window_end_step=0, deadline_step=deadline,
            minimum_people=2, maximum_people=self.config.maximum_group_entities,
            organizer_willingness=is_post or self.rng.random() < 0.28, current_member_ids=(user.user_id,),
            topic=topic, edition=self.rng.choices((1, 2, None), (85, 6, 9))[0] if not is_research else None,
            track=track, scope=scope, project_id=project_id,
            secondary_direction=self.rng.choice(secondary) if is_research and self.rng.random() < 0.25 else None,
            participation=(self.rng.choice(("existing", "explore", "either")) if is_research and not is_post else "either"),
            roles=roles if not is_post else (), preferred_roles=roles[:1] if not is_post else (),
            skills=skills if not is_post else (), weekly_hours=hours, duration_weeks=weeks, start_week=start_week,
            collaboration=self.rng.choice(COLLABORATION), goal=self.rng.choice(GOALS),
            research_stage=self.rng.choice(STAGES) if is_research else None,
            outputs=tuple(self.rng.sample(OUTPUTS, 2)) if is_research else (),
            resources=tuple(self.rng.sample(RESOURCES, self.rng.randint(0, 2))) if is_research else (),
            positions=positions,
        )
        self.entities[entity_id] = entity
        user.entity_ids.append(entity_id)
        self.core.register_entity(Entity(
            entity_id, user.user_id, self.config.school_id, EntityKind(entity.entity_type)
        ))

    def _is_entity_selectable(self, entity_id: str) -> bool:
        if not super()._is_entity_selectable(entity_id):
            return False
        entity = self.entities[entity_id]
        return entity.entity_type == "INTENT" or any(
            p.available > 0 and p.deadline_step > self.current_step for p in entity.positions
        )

    @staticmethod
    def _commitment_key(post: TeamEntity) -> tuple[str, int | None]:
        return (post.project_id or post.topic.id, post.edition)

    def _eligible_positions(self, intent: TeamEntity, post: TeamEntity) -> list[Position]:
        if (intent.owner_user_id == post.owner_user_id or intent.participation == "explore"
                or not intent.active or not post.active or not same_target(intent, post)
                or tuple(sorted((intent.owner_user_id, post.owner_user_id))) in self.blocked_pairs
                or self._commitment_key(post) in self.memberships.get(intent.owner_user_id, set())):
            return []
        return [p for p in post.positions if position_eligible(intent, p, self.current_step)]

    def _candidate_positions(self, intent: TeamEntity, post: TeamEntity) -> tuple[Position, ...]:
        if not self.config.dense_training:
            return tuple(self._eligible_positions(intent, post))
        key = (intent.entity_id, post.entity_id)
        if key not in self.position_cache:
            self.position_cache[key] = tuple(self._eligible_positions(intent, post))
        return self.position_cache[key]

    def _can_add(self, group_id: str, entity_id: str) -> bool:
        if not super()._can_add(group_id, entity_id):
            return False
        incoming = self.entities[entity_id]
        group = self.core.groups[group_id]
        if len(group.entity_ids) >= self.config.maximum_group_entities:
            return False
        return all(
            self.entities[item].owner_user_id != incoming.owner_user_id
            and same_target(self.entities[item], incoming)
            for item in group.entity_ids
        )

    def _coverage(self, entity_ids) -> tuple[int, int, int]:
        # Each post is a separate alternative. Take the best coverage of one destination.
        key = tuple(sorted(entity_ids))
        if key in self.coverage_cache:
            return self.coverage_cache[key]
        entities = [self.entities[item] for item in key if self._is_entity_selectable(item)]
        intents = [item for item in entities if item.entity_type == "INTENT"]
        alternatives = []
        for post in (item for item in entities if item.entity_type == "POST"):
            capacities = {p.id:p.available for p in post.positions if p.available > 0 and p.deadline_step > self.current_step}
            options = {
                intent.owner_user_id: tuple(p.id for p in self._candidate_positions(intent, post)
                    if position_score(position_features(intent, p)) >= 0.48)
                for intent in intents
            }
            alternatives.append((position_coverage(options, capacities), sum(capacities.values()),
                                 sum(len(edges) for edges in options.values())))
        result = max(alternatives, key=lambda x: (x[0], x[0] / max(1, x[1]), x[2]), default=(0, 0, 0))
        self.coverage_cache[key] = result
        return result

    def _viable_group(self, entity_ids: frozenset[str]) -> bool:
        members = [self.entities[key] for key in entity_ids]
        if any(member.entity_type == "POST" for member in members):
            return self._coverage(entity_ids)[0] > 0
        return (all(member.participation != "existing" for member in members)
                and any(member.organizer_willingness for member in members)
                and any(self._entity_compatibility(a,b) >= 0.5 for a,b in combinations(members,2)))

    def _has_actionable_demand(self) -> bool:
        active = [item for item in self.entities.values() if self._is_entity_selectable(item.entity_id)]
        return any(self._entity_compatibility(a,b) >= 0.5 and self._viable_group(frozenset((a.entity_id,b.entity_id)))
                   for a,b in combinations(active,2))

    def _has_wait_opportunity(self, potential) -> bool:
        if not self.config.dense_training:
            return super()._has_wait_opportunity(potential)
        observation = self.last_observation
        if self.effective_show_limit_reached():
            return False
        if any(action.action_type == 3 and self._new_opportunities(action.group_id, action.user_id)
               for action in observation.actions):
            return True
        if potential.viable_group_count:
            return False
        candidates = [self.entities[entity_id] for entity_id in observation.entity_ids if entity_id is not None]
        posts = [entity for entity in candidates if entity.entity_type == "POST"]
        return any(
            (intent.owner_user_id, post.entity_id) not in self.applications
            and (intent.owner_user_id, post.entity_id) not in self.closed_applications
            and self._entity_compatibility(intent, post) >= 0.50
            for intent in candidates if intent.entity_type == "INTENT"
            for post in posts
        )

    def _pair_features(self, left: TeamEntity, right: TeamEntity) -> list[float]:
        target = subject_similarity(left, right)
        options = []
        if left.entity_type != right.entity_type:
            intent, post = (left,right) if left.entity_type == "INTENT" else (right,left)
            options = [position_features(intent,p) for p in self._candidate_positions(intent,post)]
        if options:
            direct, related, bonus, role, willing, hours, period, _ = max(options, key=position_score)
            return [target, direct + 0.40 * related, max(role, 0.6*willing), hours, period, bonus]
        if left.entity_type == right.entity_type == "INTENT":
            union = len(set(left.roles) | set(right.roles))
            complement = 1 - len(set(left.roles) & set(right.roles)) / max(1, union)
            return [target, complement, float(left.organizer_willingness or right.organizer_willingness),
                    float(left.collaboration == right.collaboration or "either" in (left.collaboration,right.collaboration)),
                    float(left.goal == right.goal), float(bool(set(left.resources) & set(right.resources)))]
        return [target, 0, 0, 0, 0, 0]

    def _entity_compatibility(self, left: TeamEntity, right: TeamEntity) -> float:
        if not self.config.dense_training:
            return self._uncached_compatibility(left, right)
        key = tuple(sorted((left.entity_id, right.entity_id)))
        if key not in self.score_cache:
            self.score_cache[key] = self._uncached_compatibility(left, right)
        return self.score_cache[key]

    def _uncached_compatibility(self, left: TeamEntity, right: TeamEntity) -> float:
        if (left.owner_user_id == right.owner_user_id or not same_target(left,right)
                or tuple(sorted((left.owner_user_id,right.owner_user_id))) in self.blocked_pairs):
            return 0.0
        if left.entity_type == right.entity_type == "POST":
            return 0.0  # Two posts are alternative destinations, not a learned merge pair.
        if left.entity_type != right.entity_type:
            intent, post = (left,right) if left.entity_type == "INTENT" else (right,left)
            return max((0.18 * subject_similarity(intent,post) + 0.82 * position_score(position_features(intent,p))
                        for p in self._candidate_positions(intent,post)), default=0.0)
        if "existing" in (left.participation,right.participation):
            return 0.0
        return sum(a*b for a,b in zip(self._pair_features(left,right), (0.36,0.24,0.18,0.1,0.08,0.04)))

    def effective_show_limit_reached(self) -> bool:
        return (self.effective_show_budget is not None
                and self.metrics.values.get("effectiveShows", 0) >= self.effective_show_budget)

    def _can_expose(self, group_id: str, user_id: str) -> bool:
        if self.effective_show_limit_reached():
            return False
        signature = frozenset(self.core.groups[group_id].entity_ids)
        members = [self.entities[entity_id] for entity_id in sorted(signature)]
        intents = [item for item in members if item.entity_type == "INTENT"]
        posts = [item for item in members if item.entity_type == "POST"]
        if posts:
            eligible = any(
                user_id in (intent.owner_user_id,post.owner_user_id)
                and self._is_entity_selectable(intent.entity_id)
                and self._is_entity_selectable(post.entity_id)
                and self._candidate_positions(intent,post)
                for intent in intents for post in posts
            )
        else:
            eligible = (len(intents) >= 2 and all(item.participation != "existing" for item in intents)
                        and any(item.organizer_willingness for item in intents))
        if not eligible:
            return False
        last_seen = self.exposures.get((user_id, signature))
        return last_seen is None or self.current_step - last_seen >= self.config.repeat_show_cooldown_steps

    def _exposure_positions(self, group_id: str, user_id: str):
        group = self.core.groups[group_id]
        intents = [self.entities[key] for key in group.entity_ids
                   if self.entities[key].owner_user_id == user_id and self.entities[key].entity_type == "INTENT"
                   and self._is_entity_selectable(key)]
        posts = [self.entities[key] for key in self.core.group_post_ids(group_id)
                 if (user_id,key) not in self.applications and (user_id,key) not in self.closed_applications]
        return [(intent,post,p) for intent in intents for post in posts
                for p in self._candidate_positions(intent,post)]

    def _new_opportunities(self, group_id: str, user_id: str):
        fresh = []
        for intent, post, position in self._exposure_positions(group_id, user_id):
            key = (user_id, position.id, position.available)
            seen = self.position_exposures.get(key)
            if seen is None or self.current_step - seen >= self.config.repeat_show_cooldown_steps:
                fresh.append((intent, post, position))
        return fresh

    def _on_show(self, group_id, user):
        if not self.config.dense_training:
            return super()._on_show(group_id,user)
        signature = frozenset(self.core.groups[group_id].entity_ids)
        self.exposures[user.user_id, signature] = self.current_step
        fresh = self._new_opportunities(group_id, user.user_id)
        if not fresh:
            if self._exposure_positions(group_id, user.user_id):
                self.metrics.increment("duplicateExposures")
                return None, self.schema["ppo"]["reward"]["duplicateExposurePenalty"] - self.core.SHOW_COST
            self.metrics.increment("nonApplicantShows")
            return None, 0.0
        for _, _, p in fresh:
            self.position_exposures[user.user_id, p.id, p.available] = self.current_step
        self.metrics.increment("effectiveShows")
        return PendingResponse(
            self.current_step + user.response_delay_steps, group_id, user.user_id,
            tuple((intent.entity_id, post.entity_id, p.id) for intent,post,p in fresh),
        ), -0.005 - self.core.SHOW_COST

    def _entity_embedding(self, entity: TeamEntity):
        vector = torch.zeros(self.config.embedding_dim)
        vector[self._stable_bucket("category:" + entity.activity_category, 16)] = 1
        vector[16 + self._stable_bucket("project:" + entity.activity_project, 32)] = 1
        for skill in entity.skills:
            vector[64 + self._stable_bucket(skill, 16)] = 1
        for offset, roles in ((48, entity.roles), (56, entity.preferred_roles)):
            for role in roles:
                vector[offset + list(ROLE_SKILLS).index(role)] = 1
        vector[80:96] = torch.tensor([
            entity.topic.task == "research", entity.entity_type == "POST", entity.scope == "exact",
            entity.scope == "open", entity.organizer_willingness, (entity.weekly_hours or 0)/40,
            entity.weekly_hours is not None, (entity.duration_weeks or 0)/24,
            entity.duration_weeks is not None, (entity.start_week or 0)/12, entity.start_week is not None,
            entity.participation == "existing", entity.participation == "explore", entity.edition is not None,
            entity.track is not None, self._is_entity_selectable(entity.entity_id),
        ])
        for offset, values, selected in (
            (96, COLLABORATION, (entity.collaboration,)), (100, GOALS, (entity.goal,)),
            (104, STAGES, (entity.research_stage,)), (109, OUTPUTS, entity.outputs),
            (115, RESOURCES, entity.resources),
        ):
            for value in selected:
                if value in values:
                    vector[offset + values.index(value)] = 1
        if entity.secondary_direction:
            vector[121 + self._stable_bucket(entity.secondary_direction, 4)] = 1
        if entity.entity_type == "POST":
            vector[125:128] = torch.tensor([
                min(1.0, max(0, entity.deadline_step-self.current_step)/240),
                min(1.0, sum(p.available for p in entity.positions)/10),
                min(1.0, sum(p.reserved for p in entity.positions)/10),
            ])
        return vector

    def _position_embedding(self, position: Position):
        vector = torch.zeros(self.config.embedding_dim)
        vector[list(ROLE_SKILLS).index(position.role)] = 1
        vector[80:92] = torch.tensor([
            (position.weekly_hours or 0)/40, position.weekly_hours is not None,
            (position.duration_weeks or 0)/24, position.duration_weeks is not None,
            (position.start_week or 0)/12, position.start_week is not None,
            position.seats/10, position.filled/10, position.reserved/10, position.available/10,
            min(1.0,max(0,position.deadline_step-self.current_step)/240),
            position.has_strict_hours,
        ])
        return vector

    def _extend_graph(self, node_features, relation_edges, user_indexes, entity_indexes, activity_indexes):
        skill_nodes = {}
        track_nodes = {}
        posts = []
        intents = []

        def connect(source, source_index, relation, target, target_index, reverse):
            for edge,a,b in (((source,relation,target),source_index,target_index),
                             ((target,reverse,source),target_index,source_index)):
                relation_edges[edge][0].append(a)
                relation_edges[edge][1].append(b)

        def tag_node(nodes, kind, key):
            if key not in nodes:
                nodes[key] = len(node_features[kind])
                v = torch.zeros(self.config.embedding_dim)
                v[self._stable_bucket(str(key), 80)] = 1
                node_features[kind].append(v)
            return nodes[key]

        for entity_id, (type_id, index) in entity_indexes.items():
            entity = self.entities[entity_id]
            node_type = "post" if type_id == 1 else "intent"
            if entity.track is not None:
                key = (entity.topic.id, entity.track)
                first_seen = key not in track_nodes
                track_node = tag_node(track_nodes, "track",key)
                if first_seen:
                    connect("activity",activity_indexes[entity.topic.id],"has_track","track",track_node,"in_activity")
                connect(node_type,index,"selects_track","track",track_node,"selected_by_"+node_type)
            if entity.secondary_direction:
                if entity.secondary_direction not in activity_indexes:
                    topic = self.topics[entity.secondary_direction]
                    activity_indexes[topic.id] = len(node_features["activity"])
                    v = torch.zeros(self.config.embedding_dim)
                    v[self._stable_bucket("category:"+topic.category,16)] = 1
                    v[16+self._stable_bucket("project:"+topic.id,32)] = 1
                    node_features["activity"].append(v)
                connect(node_type,index,"in_activity","activity",
                        activity_indexes[entity.secondary_direction],"describes")
            if node_type == "intent":
                intents.append((entity,index))
                for skill in entity.skills:
                    connect("user",user_indexes[entity.owner_user_id],"offers_skill","skill",
                            tag_node(skill_nodes,"skill",skill),"offered_by")
            else:
                position_indices = {}
                for position in entity.positions:
                    pos_index = len(node_features["position"])
                    node_features["position"].append(self._position_embedding(position))
                    position_indices[position.id] = pos_index
                    connect("post",index,"has_position","position",pos_index,"in_post")
                    for skill in sorted(set(position.required_skills + position.bonus_skills)):
                        connect("position",pos_index,"needs_skill","skill",
                                tag_node(skill_nodes,"skill",skill),"needed_by")
                posts.append((entity, position_indices))
        # Stable iteration also keeps seeded evaluations identical across worker processes.
        intent_indices, pos_indices, features, targets, keys = [], [], [], [], []
        for intent,intent_index in intents:
            if not self._is_entity_selectable(intent.entity_id):
                continue
            for post, position_indices in posts:
                if not self._is_entity_selectable(post.entity_id):
                    continue
                for position in self._candidate_positions(intent,post):
                    pair = position_features(intent,position)
                    intent_indices.append(intent_index)
                    pos_indices.append(position_indices[position.id])
                    features.append(pair)
                    targets.append(position_score(pair))
                    keys.append((intent.entity_id,position.id))
        return PositionPairs(torch.tensor(intent_indices,dtype=torch.long),
                             torch.tensor(pos_indices,dtype=torch.long),
                             torch.tensor(features,dtype=torch.float32).reshape(-1,8),
                             torch.tensor(targets,dtype=torch.float32),tuple(keys))

    def _build_graph_input(self, focus, entity_ids, group_ids, user_ids):
        observation = super()._build_graph_input(focus,entity_ids,group_ids,user_ids)
        for index,group_id in enumerate(group_ids):
            filled, seats, pairs = self._coverage(self.core.groups[group_id].entity_ids)
            observation.group_scalar_features[index, 5:8] = torch.tensor([
                filled/max(1,seats), min(1.0,filled/10), min(1.0,pairs/20),
            ])
        available = sum(p.available for item in self.entities.values()
                        if self._is_entity_selectable(item.entity_id) for p in item.positions
                        if p.deadline_step > self.current_step)
        active_intents = sum(item.entity_type == "INTENT" and self._is_entity_selectable(item.entity_id)
                             for item in self.entities.values())
        observation.policy_scalar_features[0,4] = min(1.0,available/max(1,active_intents))
        day = 2*math.pi*self.current_step*self.config.base_step_minutes/1440
        observation.policy_scalar_features[0,6:10] = torch.tensor([
            math.sin(day), math.cos(day), min(1.0,len(self.applications)/20),
            min(1.0,sum(app.invite_expires_step is not None for app in self.applications.values())/20),
        ])
        return observation

    def step(self, action):
        if action.action_type in (1,2):
            self.coverage_cache.clear()
        if (not self.config.dense_training and action.action_type == 3
                and self.last_observation is not None and action in self.last_observation.actions):
            signature = frozenset(self.core.groups[action.group_id].entity_ids)
            duplicate = any(
                user == action.user_id and past != signature
                and self.current_step - when < self.config.repeat_show_cooldown_steps
                and len(past & signature) / len(past | signature) >= 0.66
                for (user,past),when in self.exposures.items()
            )
            self.exposures[action.user_id, signature] = self.current_step
            if duplicate:
                self.metrics.increment("duplicateExposures")
                observation,reward,done,info = super().step(action)
                return observation,reward + self.schema["ppo"]["reward"]["duplicateExposurePenalty"],done,info
        return super().step(action)

    def _episode_minutes(self, operation_minutes: int) -> int:
        return min(operation_minutes, (self.config.episode_steps-self.current_step)*self.config.base_step_minutes)

    def _process_response(self, response: PendingResponse) -> float:
        group = self.core.groups.get(response.group_id)
        user = self.users[response.user_id]
        if not user.active or (response.positions is None and (group is None or group.status != GroupStatus.ACTIVE)):
            self.metrics.increment("invalidatedResponses")
            return self.schema["ppo"]["reward"]["candidateInvalidationPenalty"]
        if self.response_rng.random() < user.ignore_probability:
            return 0.0
        if response.positions is None:
            eligible = self._exposure_positions(response.group_id, user.user_id)
        else:
            eligible = []
            for intent_id, post_id, position_id in response.positions:
                key = (user.user_id,post_id)
                if key in self.applications or key in self.closed_applications:
                    continue
                intent, post = self.entities[intent_id], self.entities[post_id]
                eligible.extend((intent,post,p) for p in self._eligible_positions(intent,post)
                                if p.id == position_id)
            if not eligible:
                self.metrics.increment("invalidatedResponses")
                return self.schema["ppo"]["reward"]["candidateInvalidationPenalty"]
        options = [(position_score(position_features(intent,p)),intent,post,p) for intent,post,p in eligible]
        if not options:
            return 0.0  # Intent-only groups are suggestions, pending the formal new-team decision.
        score,intent,post,position = max(options,key=lambda option:option[0])
        if self.response_rng.random() >= user.base_acceptance_probability * (0.25 + 0.75*score):
            return 0.0
        key = (user.user_id, post.entity_id)
        review_hours = self.response_rng.uniform(*(1, 6) if self.fast_feedback else (2, 20))
        self.applications[key] = Application(
            intent.entity_id,post.entity_id,position,self.current_step+self._ticks(review_hours)
        )
        self.metrics.increment("applications")
        return self.schema["ppo"]["reward"]["applicationSubmitted"]

    def _close(self, key, reason: str) -> None:
        app = self.applications.pop(key)
        if app.invite_expires_step is not None:
            app.position.reserved -= 1
        self.closed_applications.add(key)
        self.metrics.increment(reason)

    def _expire_and_depart(self) -> float:
        self.coverage_cache.clear()
        self.position_cache.clear()
        self.score_cache.clear()
        active_members = {key for key in self.first_joined_users if self.users[key].active}
        reward = super()._expire_and_depart()
        self.metrics.increment("postSelectionExits", sum(not self.users[key].active for key in active_members))
        rewards = self.schema["ppo"]["reward"]
        for key,app in list(self.applications.items()):
            user_id,post_id = key
            intent,post = self.entities[app.intent_id],self.entities[post_id]
            owner_active = self.users[post.owner_user_id].active
            commitment = self._commitment_key(post)
            if not intent.active or not owner_active or commitment in self.memberships.get(user_id,set()):
                self._close(key,"closedApplications")
                continue
            if app.invite_expires_step is not None and self.current_step >= app.invite_expires_step:
                self._close(key,"expiredInvitations")
                continue
            if self.current_step < app.due_step:
                continue
            position = app.position
            score = position_score(position_features(intent,position))
            if app.invite_expires_step is None:
                if not post.active or not position_eligible(intent,position,self.current_step):
                    self._close(key,"closedApplications")
                elif self.response_rng.random() >= 0.18 + 0.75*score:
                    self._close(key,"rejectedApplications")
                else:
                    position.reserved += 1
                    app.invite_expires_step = self.current_step + self._ticks(48)
                    confirm_hours = self.response_rng.uniform(*(2, 12) if self.fast_feedback else (2, 60))
                    app.due_step = self.current_step + self._ticks(confirm_hours)
                    self.metrics.increment("invitations")
                    reward += rewards["invitationIssued"]
            elif self.response_rng.random() >= self.users[user_id].base_acceptance_probability:
                self._close(key,"declinedInvitations")
            else:
                position.filled += 1
                self._close(key,"acceptedInvitations")
                self.memberships.setdefault(user_id,set()).add(commitment)
                for entity_id in self.users[user_id].entity_ids:
                    entity = self.entities[entity_id]
                    if entity.entity_type == "INTENT" and (entity_id == app.intent_id or
                            (entity.scope == "exact" and same_target(entity,post))):
                        entity.active = self.core.entities[entity_id].active = False
                self.metrics.increment("filledPositions")
                if user_id not in self.first_joined_users:
                    self.first_joined_users.add(user_id)
                    self.metrics.increment("formalSelections")
                    reward += rewards["firstFormalSelection"]
                reward += rewards["seatFilled"]
                if all(p.filled >= p.seats for p in post.positions):
                    self.metrics.increment("formalGroups")
                    reward += rewards["formalGroupEstablished"]
        for key,app in list(self.applications.items()):
            if not self.entities[app.intent_id].active:
                self._close(key,"closedApplications")
        self.core.cleanup_invalid_entities()
        count = self.active_user_count
        self.population_ticks += 1
        self.population_sum += count
        self.dense_ticks += count >= 112
        return reward
