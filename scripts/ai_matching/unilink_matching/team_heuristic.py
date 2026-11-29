"""Public-field rule policy for dense recruitment experiments."""

from .online_simulator import PolicyObservation, SimAction
from .team_domain import position_features, position_score
from .team_simulator import TeamMatchingSimulator


def select_recruitment_action(environment: TeamMatchingSimulator, observation: PolicyObservation) -> SimAction:
    def match_score(left_id: str, right_id: str) -> float:
        left, right = environment.entities[left_id], environment.entities[right_id]
        if left.entity_type == right.entity_type:
            return 0.0
        intent, post = (left, right) if left.entity_type == "INTENT" else (right, left)
        if (intent.owner_user_id, post.entity_id) in environment.applications:
            return 0.0
        if (intent.owner_user_id, post.entity_id) in environment.closed_applications:
            return 0.0
        return max((position_score(position_features(intent, position))
                    for position in environment._candidate_positions(intent, post)), default=0.0)

    def priority(action: SimAction) -> float:
        if action.action_type == 3:
            options = environment._new_opportunities(action.group_id, action.user_id)
            return 3.0 + max(position_score(position_features(intent, position))
                             for intent, _, position in options) if options else -1
        if action.action_type == 2 and action.operation_index == 0:
            group = environment.core.groups[action.group_id]
            score = max(match_score(action.entity_id, key) for key in group.entity_ids)
            return 2.0 + score if score >= 0.50 else -1
        if action.action_type == 1:
            score = max(match_score(action.entity_id, key)
                        for key in observation.entity_ids if key is not None)
            return 1.0 + score if score >= 0.50 else -1
        return -1

    waits = [action for action in observation.actions if action.action_type == 0]
    if environment.effective_show_limit_reached():
        return waits[-1]
    for kind in (3, 2, 1):
        actions = [action for action in observation.actions if action.action_type == kind]
        if actions:
            best = max(actions, key=priority)
            if priority(best) > 0:
                return best
    return waits[0]
