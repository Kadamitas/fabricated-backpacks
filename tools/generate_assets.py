#!/usr/bin/env python3
"""Build or verify the resources owned by Fabricated Backpacks."""
import argparse
import sys

from asset_pipeline.catalog import ROOT
from asset_pipeline.resources import MANIFEST, generate


def sync(outputs: dict[str, bytes], check: bool) -> list[str]:
    changed = []
    # A failed generation leaves the old manifest in place so the audit can flag drift.
    for name in sorted(outputs, key=lambda name: (name == MANIFEST, name)):
        path = ROOT / name
        if path.is_file() and path.read_bytes() == outputs[name]:
            continue
        changed.append(name)
        if not check:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(outputs[name])
    return changed


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="list differences without writing resources")
    parser.add_argument("--review", action="store_true", help="also render offline review sheets")
    args = parser.parse_args()
    pack = generate()
    changed = sync(pack.outputs, args.check)
    if args.check and changed:
        print("Stale or missing resources", *changed, sep="\n", file=sys.stderr)
        return 1
    print(f"{len(pack.outputs)} resources verified, {len(changed)} updated")
    if args.review:
        from asset_pipeline.review import review_images
        print("Review sheets in", review_images(pack.rasters, pack.models))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
