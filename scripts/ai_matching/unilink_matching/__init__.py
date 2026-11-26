"""UniLink 智能成局算法原型。"""

from .environment import CandidateGroupEnvironment, Entity, EntityKind
from .models import (
    CandidateGroupEncoder,
    HeterogeneousGraphTransformer,
    MaskedHierarchicalActorCritic,
    PairCompatibilityHeads,
    UniLinkMatchingModel,
)
from .online_simulator import (
    ConcreteActionDistribution,
    OnlineMatchingSimulator,
    OnlineSimulatorConfig,
    PolicyObservation,
    SimAction,
)
from .online_model import OnlineGraphMatchingPolicy
from .online_training import OnlinePpoTrainer, OnlineTrainerConfig
from .training_logging import TrainingRunLogger, default_train_id, unique_train_id, validate_train_id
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
    "ConcreteActionDistribution",
    "OnlineMatchingSimulator",
    "OnlineGraphMatchingPolicy",
    "OnlinePpoTrainer",
    "OnlineSimulatorConfig",
    "OnlineTrainerConfig",
    "PairCompatibilityHeads",
    "PolicyDecision",
    "PolicyObservation",
    "SimAction",
    "SyntheticDataGenerator",
    "TrainingRunLogger",
    "UniLinkMatchingModel",
    "clipped_ppo_loss",
    "generalized_advantage_estimate",
    "sample_action",
    "default_train_id",
    "unique_train_id",
    "validate_train_id",
]

