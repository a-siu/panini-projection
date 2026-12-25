#!/usr/bin/env python3
"""Verify downloaded GitHub Actions artifacts contain a valid jar for every target."""
from __future__ import annotations

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import verify_jars as v


def main() -> int:
    root = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("artifacts")
    missing = []
    bad = []
    checked = 0
    for loader, mc in v.EXPECTED:
        name = f"{mc}-{loader}"
        adir = root / f"panini-{name}"
        jars = sorted(adir.glob("*.jar")) if adir.is_dir() else []
        if not jars:
            missing.append(name)
            continue
        jars_sorted = sorted(jars, key=lambda j: (not j.name.endswith("-all.jar"), j.name))
        jar = jars_sorted[0]
        checked += 1
        errs = v.inspect_jar(loader, mc, jar)
        if errs:
            bad.append((name, jar.name, errs))
    print(f"verified {checked}/{len(v.EXPECTED)}; missing {len(missing)}; issues {len(bad)}")
    if missing:
        print("MISSING:", " ".join(missing))
    for name, jar, errs in bad:
        print(f"ISSUE {name} [{jar}]: {'; '.join(errs)}")
    return 1 if missing or bad else 0


if __name__ == "__main__":
    sys.exit(main())
