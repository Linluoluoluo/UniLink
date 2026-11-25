"""生成 UniLink 智能成局训练数据。"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

from unilink_matching.synthetic_data import GeneratorConfig, SyntheticDataGenerator


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Generate deterministic UniLink matching data")
    parser.add_argument("--output", type=Path, default=Path("generated/default"))
    parser.add_argument("--seed", type=int, default=20261125)
    parser.add_argument("--schools", type=int, default=3)
    parser.add_argument("--users", type=int, default=120)
    parser.add_argument("--entities", type=int, default=240)
    parser.add_argument("--pairs", type=int, default=1200)
    parser.add_argument("--scenarios", type=int, default=24)
    parser.add_argument("--overwrite", action="store_true")
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    config = GeneratorConfig(
        seed=args.seed,
        school_count=args.schools,
        user_count=args.users,
        entity_count=args.entities,
        pair_sample_count=args.pairs,
        scenario_count=args.scenarios,
    )
    dataset = SyntheticDataGenerator(config).generate()
    dataset.write(args.output, overwrite=args.overwrite)
    print(
        json.dumps(
            {
                "output": str(args.output.resolve()),
                "fingerprint": dataset.metadata["datasetFingerprint"],
                "counts": dataset.metadata["counts"],
            },
            ensure_ascii=False,
            indent=2,
        )
    )


if __name__ == "__main__":
    main()
