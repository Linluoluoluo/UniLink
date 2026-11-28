from __future__ import annotations

import unittest

from benchmark_action_distribution import build_actions, build_graph_input


class StressBenchmarkTest(unittest.TestCase):
    def test_active_demand_tiers_have_expected_worst_case_action_counts(self) -> None:
        expected = {32: 915, 64: 1587, 128: 2931}
        for active_demands, action_count in expected.items():
            with self.subTest(active_demands=active_demands):
                self.assertEqual(len(build_actions(10, active_demands, 24)), action_count)

    def test_full_graph_input_scales_to_128_active_demands(self) -> None:
        graph_input = build_graph_input(groups=10, entities=128, users=24, dimension=128)
        graph_input.graph.validate()
        self.assertEqual(graph_input.candidate_entity_indices.shape, (128,))
        self.assertEqual(graph_input.group_entity_indices.shape, (10, 10))
        self.assertEqual(graph_input.candidate_user_indices.shape, (24,))


if __name__ == "__main__":
    unittest.main()
