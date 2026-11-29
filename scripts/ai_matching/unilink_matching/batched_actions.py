"""Batch PPO action statistics without expanding the concrete action distribution."""

from __future__ import annotations

from dataclasses import fields

import torch
from torch import Tensor

from .models import PolicyOutput
from .online_simulator import ConcreteActionDistribution, PolicyObservation


_AUXILIARY = {"compatibility_logits", "compatibility_targets", "position_logits", "position_targets"}
_MASKS = (
    "type_mask", "wait_mask", "create_entity_mask",
    "edit_group_mask", "edit_operation_mask", "edit_entity_mask", "show_group_mask", "show_user_mask",
)


def decode_on_cpu(output: PolicyOutput) -> PolicyOutput:
    """Copy the actor heads and value in one transfer for CPU simulator decisions."""
    tensors = {
        field.name: getattr(output, field.name)
        for field in fields(output) if field.name not in _AUXILIARY
        and getattr(output, field.name) is not None
    }
    if not output.value.is_cuda:
        return PolicyOutput(**{name: value.float() for name, value in tensors.items()})
    values = torch.cat([value.detach().float().reshape(-1) for value in tensors.values()]).cpu()
    pieces = values.split([value.numel() for value in tensors.values()])
    return PolicyOutput(**{
        name: piece.reshape(value.shape) for (name, value), piece in zip(tensors.items(), pieces)
    })


def slice_actor(output: PolicyOutput, index: int) -> PolicyOutput:
    return PolicyOutput(**{
        field.name: value[index:index + 1]
        for field in fields(output) if field.name not in _AUXILIARY
        and (value := getattr(output, field.name)) is not None
    })


def _statistics(logits: Tensor, mask: Tensor) -> tuple[Tensor, Tensor, Tensor]:
    """Return finite log-probabilities, probabilities and per-row entropy."""
    valid = mask.any(dim=-1, keepdim=True)
    safe = torch.cat((mask[..., :1] | ~valid, mask[..., 1:]), dim=-1)
    masked = logits.float().masked_fill(~safe, torch.finfo(torch.float32).min)
    logs = torch.log_softmax(masked, dim=-1)
    probabilities = logs.exp() * mask
    return logs, probabilities, -(probabilities * logs).sum(dim=-1)


def evaluate_factorized_batch(
    output: PolicyOutput, observations: list[PolicyObservation], action_indices: list[int]
) -> tuple[Tensor, Tensor]:
    """Compute the selected path log probability and exact joint entropy for each sample."""
    device = output.value.device
    if not observations or len(observations) != len(action_indices):
        raise ValueError("each observation requires one selected action")
    masks = []
    choices = []
    for index, (observation, action_index) in enumerate(zip(observations, action_indices)):
        distribution = ConcreteActionDistribution(slice_actor(output, index), observation, mask_device="cpu")
        masks.append(tuple(getattr(distribution, name) for name in _MASKS))
        action = observation.actions[action_index]
        choices.append((action.action_type, action.wait_duration_index or 0, action.group_index or 0,
                        action.operation_index or 0, action.entity_index or 0, action.user_index or 0))
    widths = [mask.numel() for mask in masks[0]]
    packed = torch.stack([torch.cat([mask.flatten() for mask in sample]) for sample in masks]).to(device)
    mt, mw, mc, me, mo, mx, ms, mu = (
        part.reshape(len(masks), *mask.shape)
        for part, mask in zip(packed.split(widths, dim=1), masks[0])
    )
    action_type, wait, group, operation, entity, user = torch.tensor(choices, device=device).unbind(dim=1)
    row = torch.arange(len(masks), device=device)

    t_log, t_prob, t_entropy = _statistics(output.action_type_logits, mt)
    w_log, _, w_entropy = _statistics(output.wait_duration_logits, mw)
    c_log, _, c_entropy = _statistics(output.entity_pointer_logits, mc)
    e_log, e_prob, e_entropy = _statistics(output.group_pointer_logits, me)
    o_logits = output.group_operation_logits
    if o_logits is None:
        o_logits = output.operation_logits[:, None, :].expand_as(mo)
    o_log, o_prob, o_entropy = _statistics(o_logits, mo)
    x_logits = output.edit_entity_logits
    if x_logits is None:
        x_logits = output.entity_pointer_logits[:, None, None, :].expand_as(mx)
    x_log, _, x_entropy = _statistics(x_logits, mx)
    s_log, s_prob, s_entropy = _statistics(output.group_pointer_logits, ms)
    u_logits = output.show_user_logits
    if u_logits is None:
        u_logits = output.user_pointer_logits[:, None, :].expand_as(mu)
    u_log, _, u_entropy = _statistics(u_logits, mu)

    edit = e_log[row, group] + o_log[row, group, operation] + x_log[row, group, operation, entity]
    show = s_log[row, group] + u_log[row, group, user]
    branches = torch.stack((w_log[row, wait], c_log[row, entity], edit, show), dim=1)
    selected = t_log[row, action_type] + branches[row, action_type]
    edit_entropy = e_entropy + (e_prob * (o_entropy + (o_prob * x_entropy).sum(-1))).sum(-1)
    show_entropy = s_entropy + (s_prob * u_entropy).sum(-1)
    entropy = t_entropy + (t_prob * torch.stack((w_entropy, c_entropy, edit_entropy, show_entropy), dim=1)).sum(-1)
    return selected, entropy
