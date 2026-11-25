"""UniLink 智能成局算法原型。"""

from .environment import CandidateGroupEnvironment, Entity, EntityKind
from .models import (
    CandidateGroupEncoder,
    HeterogeneousGraphTransformer,
    MaskedHierarchicalActorCritic,
    PairCompatibilityHeads,
    UniLinkMatchingModel,
)
from .policy import HierarchicalAction, PolicyDecision, sample_action
from .synthetic_data import GeneratedDataset, GeneratorConfig, SyntheticDataGenerator
from .training import clipped_ppo_loss, generalized_advantage_estimate

__all__ = [
    "CandidateGroupEncoder",
    "CandidateGroupEnvironment",
    "Entity",
    "EntityKind",
    "HeterogeneousGraphTransformer",
    "GeneratedDataset",
    "GeneratorConfig",
    "HierarchicalAction",
    "MaskedHierarchicalActorCritic",
    "PairCompatibilityHeads",
    "PolicyDecision",
    "SyntheticDataGenerator",
    "UniLinkMatchingModel",
    "clipped_ppo_loss",
    "generalized_advantage_estimate",
    "sample_action",
]

