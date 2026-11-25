from __future__ import annotations

import io
import tempfile
import unittest
from contextlib import redirect_stdout
from datetime import datetime, timezone
from pathlib import Path

from unilink_matching.training_logging import (
    TrainingRunLogger,
    default_train_id,
    unique_train_id,
    validate_train_id,
)


class TrainingLoggingTest(unittest.TestCase):
    @staticmethod
    def record(update: int, reward: float) -> dict:
        return {
            "update": update,
            "rolloutReward": reward,
            "actionCounts": {
                "WAIT": 3,
                "CREATE_GROUP": 2,
                "EDIT_GROUP": 1,
                "SHOW_GROUP": 2,
            },
            "eventCounts": {
                "formalSelections": update,
                "formalGroups": update // 2,
                "postMerges": 0,
            },
            "environment": {"activeUsers": 12 + update, "activeCandidateGroups": 3},
            "loss": 0.1 / update,
            "entropy": 2.5,
            "approximateKl": 0.003,
        }

    def test_terminal_output_exactly_matches_train_log(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            stdout = io.StringIO()
            run_root = Path(directory)
            with redirect_stdout(stdout):
                with TrainingRunLogger(
                    run_root,
                    "baseline-001",
                    total_updates=3,
                    log_every=2,
                ) as logger:
                    checkpoint = logger.checkpoint_path
                    logger.start(
                        {
                            "updates": 3,
                            "rolloutSteps": 8,
                            "epochs": 1,
                            "minibatchSize": 8,
                            "learningRate": 0.0003,
                            "episodeSteps": 64,
                            "device": "cpu",
                            "seed": 23,
                        },
                        checkpoint,
                    )
                    history = [self.record(1, -0.5), self.record(2, 0.2), self.record(3, 0.8)]
                    for record in history:
                        logger.update(record, elapsed_seconds=record["update"] * 2.0)
                    logger.finish(history, elapsed_seconds=6.0, checkpoint_path=checkpoint)
            file_text = (run_root / "baseline-001" / "train.log").read_text(encoding="utf-8")
            self.assertEqual(stdout.getvalue(), file_text)
            self.assertIn("[0001/0003]", file_text)
            self.assertIn("[0002/0003]", file_text)
            self.assertIn("[0003/0003]", file_text)
            self.assertIn("events(S/G/M)", file_text)

    def test_train_id_is_safe_and_auto_id_is_unique(self) -> None:
        fixed_time = datetime(2026, 11, 25, 9, 30, tzinfo=timezone.utc)
        self.assertEqual(default_train_id(23, fixed_time), "train-20261125-173000-s23")
        self.assertEqual(validate_train_id("ppo-baseline_01"), "ppo-baseline_01")
        with self.assertRaises(ValueError):
            validate_train_id("../escape")
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            first = unique_train_id(root, 23, fixed_time)
            (root / first).mkdir()
            second = unique_train_id(root, 23, fixed_time)
            self.assertEqual(second, first + "-02")


if __name__ == "__main__":
    unittest.main()
