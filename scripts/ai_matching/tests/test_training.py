from __future__ import annotations

import unittest

import torch

from unilink_matching.training import clipped_ppo_loss, generalized_advantage_estimate


class TrainingTest(unittest.TestCase):
    def test_gae_stops_bootstrap_at_terminal_transition(self) -> None:
        rewards = torch.tensor([[1.0], [2.0]])
        values = torch.zeros_like(rewards)
        dones = torch.tensor([[False], [True]])
        advantages, returns = generalized_advantage_estimate(
            rewards, values, dones, torch.tensor([10.0]), gamma=1.0, gae_lambda=1.0
        )
        self.assertTrue(torch.allclose(advantages[:, 0], torch.tensor([3.0, 2.0])))
        self.assertTrue(torch.allclose(returns, advantages))

    def test_clipped_loss_is_finite_and_backpropagates(self) -> None:
        new_log_probability = torch.tensor([-0.2, -0.8, -1.0], requires_grad=True)
        old_log_probability = torch.tensor([-0.3, -0.7, -1.1])
        predicted_values = torch.tensor([0.2, 0.1, -0.1], requires_grad=True)
        loss = clipped_ppo_loss(
            new_log_probability,
            old_log_probability,
            torch.tensor([1.0, -0.5, 0.2]),
            predicted_values,
            torch.tensor([0.8, 0.0, -0.2]),
            torch.tensor([1.2, 0.9, 1.0]),
        )
        self.assertTrue(torch.isfinite(loss.total))
        loss.total.backward()
        self.assertIsNotNone(new_log_probability.grad)
        self.assertIsNotNone(predicted_values.grad)


if __name__ == "__main__":
    unittest.main()

