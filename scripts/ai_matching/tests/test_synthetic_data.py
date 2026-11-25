from __future__ import annotations

import json
import tempfile
import unittest
from pathlib import Path

from unilink_matching.synthetic_data import (
    GeneratorConfig,
    SyntheticDataGenerator,
    load_default_schema,
)


class SyntheticDataTest(unittest.TestCase):
    @staticmethod
    def config(seed: int = 17) -> GeneratorConfig:
        return GeneratorConfig(
            seed=seed,
            school_count=2,
            user_count=60,
            entity_count=120,
            pair_sample_count=300,
            scenario_count=6,
        )

    def test_final_catalog_has_no_other_option(self) -> None:
        schema = load_default_schema()
        self.assertEqual(len(schema["activityCatalog"]), 6)
        projects = [project for values in schema["activityCatalog"].values() for project in values]
        self.assertEqual(len(projects), 43)
        self.assertFalse(any("其他" in value for value in [*schema["activityCatalog"], *projects]))

    def test_generation_is_deterministic(self) -> None:
        first = SyntheticDataGenerator(self.config()).generate()
        second = SyntheticDataGenerator(self.config()).generate()
        different = SyntheticDataGenerator(self.config(seed=18)).generate()
        self.assertEqual(first.metadata["datasetFingerprint"], second.metadata["datasetFingerprint"])
        self.assertNotEqual(first.metadata["datasetFingerprint"], different.metadata["datasetFingerprint"])

    def test_generated_data_matches_final_field_constraints(self) -> None:
        generator = SyntheticDataGenerator(self.config())
        dataset = generator.generate()
        generator.validate_dataset(dataset)
        self.assertEqual({sample["pair_kind"] for sample in dataset.pair_samples}, {
            "intent_intent", "intent_post", "post_post"
        })
        self.assertTrue(all(1 <= len(entity["keywords"]) <= 5 for entity in dataset.entities))
        self.assertTrue(all(scenario["max_posts_per_candidate_group"] == 3 for scenario in dataset.scenarios))
        self.assertTrue(any(len({entity["owner_user_id"] for entity in dataset.entities}) < len(dataset.entities) for _ in [0]))
        eligible = [sample for sample in dataset.pair_samples if sample["hard_eligible"]]
        self.assertGreaterEqual(len(eligible) / len(dataset.pair_samples), 0.65)
        self.assertLessEqual(len(eligible) / len(dataset.pair_samples), 0.75)
        nearby = [
            sample
            for sample in eligible
            if sample["features"]["overlap_minutes"] > 0
            or sample["features"]["nearest_gap_minutes"] <= 120
        ]
        self.assertGreater(len(nearby), 0)

    def test_simulator_hidden_fields_do_not_leak_into_model_records(self) -> None:
        dataset = SyntheticDataGenerator(self.config()).generate()
        visible_text = json.dumps(
            {"users": dataset.users, "entities": dataset.entities, "pairs": dataset.pair_samples},
            ensure_ascii=False,
        )
        self.assertNotIn("base_acceptance_probability", visible_text)
        self.assertNotIn("post_owner_merge_acceptance_probability", visible_text)
        self.assertIn("base_acceptance_probability", json.dumps(dataset.simulator_hidden))

    def test_nearby_non_overlapping_time_windows_keep_positive_soft_score(self) -> None:
        left = {"time_windows": [["2026-12-01T10:00:00+08:00", "2026-12-01T11:00:00+08:00"]]}
        nearby = {"time_windows": [["2026-12-01T11:30:00+08:00", "2026-12-01T12:30:00+08:00"]]}
        far = {"time_windows": [["2026-12-01T18:00:00+08:00", "2026-12-01T19:00:00+08:00"]]}
        overlap, nearby_gap, nearby_score = SyntheticDataGenerator.time_features(left, nearby)
        _, far_gap, far_score = SyntheticDataGenerator.time_features(left, far)
        self.assertEqual(overlap, 0)
        self.assertEqual(nearby_gap, 30)
        self.assertGreater(far_gap, nearby_gap)
        self.assertGreater(nearby_score, far_score)
        self.assertGreater(nearby_score, 0.0)

    def test_writer_creates_training_and_simulator_files(self) -> None:
        dataset = SyntheticDataGenerator(self.config()).generate()
        with tempfile.TemporaryDirectory() as directory:
            output = Path(directory)
            dataset.write(output)
            expected = {
                "metadata.json",
                "users.jsonl",
                "entities.jsonl",
                "pair_samples.jsonl",
                "graph.json",
                "simulator_hidden.jsonl",
                "ppo_scenarios.jsonl",
            }
            self.assertEqual({path.name for path in output.iterdir()}, expected)
            metadata = json.loads((output / "metadata.json").read_text(encoding="utf-8"))
            self.assertEqual(metadata["counts"]["pairSamples"], 300)
            with self.assertRaises(FileExistsError):
                dataset.write(output)


if __name__ == "__main__":
    unittest.main()
