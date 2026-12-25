#!/usr/bin/env python3
"""Inventory + structural checks for Panini version/loader jar artifacts."""
from __future__ import annotations

import json
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MC_VERSIONS = [
    "1.18", "1.18.1", "1.18.2", "1.19", "1.19.1", "1.19.2",
    "1.19.3", "1.19.4", "1.20", "1.20.1", "1.20.2", "1.20.3", "1.20.4",
    "1.20.5", "1.20.6", "1.21", "1.21.1", "1.21.2", "1.21.3", "1.21.4",
    "1.21.5", "1.21.6", "1.21.7", "1.21.8", "1.21.9", "1.21.10", "1.21.11",
    "26.1", "26.1.1", "26.1.2", "26.2", "26.3", "26.4", "26.4.1",
]
FORGE = [v for v in MC_VERSIONS if v not in {"1.20.5", "1.21.2"}]
NEOFORGE = [
    "1.20.1", "1.20.2", "1.20.3", "1.20.4", "1.20.5", "1.20.6",
    "1.21", "1.21.1", "1.21.2", "1.21.3", "1.21.4", "1.21.5",
    "1.21.6", "1.21.7", "1.21.8", "1.21.9", "1.21.10", "1.21.11",
    "26.1", "26.1.1", "26.1.2", "26.2", "26.3", "26.4", "26.4.1",
]
EXPECTED = [("fabric", v) for v in MC_VERSIONS] + [("forge", v) for v in FORGE] + [("neoforge", v) for v in NEOFORGE]


def pick_jar(libs: Path) -> Path | None:
    jars = sorted(libs.glob("*.jar"))
    if not jars:
        return None
    all_jars = [j for j in jars if j.name.endswith("-all.jar")]
    if all_jars:
        return all_jars[0]
    # Prefer the main (non-dev/sources) artifact.
    main = [j for j in jars if "-dev" not in j.name and "-sources" not in j.name]
    return (main or jars)[0]


def inspect_jar(loader: str, mc: str, jar: Path) -> list[str]:
    errs: list[str] = []
    with zipfile.ZipFile(jar) as z:
        names = set(z.namelist())
        mixin_classes: list[str] = []
        if "panini.mixins.json" in names:
            try:
                mixin_cfg = json.loads(z.read("panini.mixins.json"))
                pkg = str(mixin_cfg.get("package", "")).replace(".", "/")
                for key in ("mixins", "client", "server"):
                    mixin_classes.extend(f"{pkg}/{c}.class" for c in mixin_cfg.get(key, []))
            except Exception as exc:
                errs.append(f"invalid panini.mixins.json: {exc}")
        if not mixin_classes:
            errs.append("panini.mixins.json declares no mixin classes")
        else:
            missing_mixins = [c for c in mixin_classes if c not in names]
            if missing_mixins:
                errs.append(f"mixin class(es) not packaged: {', '.join(missing_mixins)}")
        if loader == "fabric":
            need = ["fabric.mod.json", "panini.mixins.json", "assets/panini/shaders/panini.fsh"]
            for n in need:
                if n not in names:
                    errs.append(f"missing {n}")
            if "fabric.mod.json" in names:
                meta = json.loads(z.read("fabric.mod.json"))
                dep = str(meta.get("depends", {}).get("minecraft", ""))
                if mc not in dep and "26.4.1" not in dep:
                    errs.append(f"minecraft dep {dep!r} not pinned to {mc!r}")
        else:
            meta_name = "META-INF/neoforge.mods.toml" if loader == "neoforge" and "META-INF/neoforge.mods.toml" in names else "META-INF/mods.toml"
            if meta_name not in names:
                errs.append("missing mods.toml")
            if "panini.mixins.json" not in names:
                errs.append("missing panini.mixins.json")
            if not any("/PaniniWarpRuntime.class" in n for n in names):
                errs.append("missing PaniniWarpRuntime.class")
            if loader == "forge" or loader == "neoforge":
                if not any(n.startswith("assets/") and "panini" in n and n.endswith(".fsh") for n in names):
                    errs.append("missing panini fragment shader asset")
            if loader == "forge":
                manifest = z.read("META-INF/MANIFEST.MF").decode("utf-8", "replace") if "META-INF/MANIFEST.MF" in names else ""
                if "MixinConfigs" not in manifest:
                    errs.append("manifest lacks MixinConfigs")
            # Kotlin runtime: either bundled jarJar metadata nested stdlib or KFF loader.
            meta_toml = z.read(meta_name).decode("utf-8", "replace") if meta_name in names else ""
            has_kff = "kotlinforforge" in meta_toml
            has_jarjar = any(n.startswith("META-INF/jarjar/") and "kotlin-stdlib" in n for n in names)
            if not (has_kff or has_jarjar):
                errs.append("no Kotlin runtime path (KFF or jarJar stdlib)")
    return errs


def main() -> int:
    built = 0
    missing = []
    bad = []
    for loader, mc in EXPECTED:
        tdir = ROOT / "versions" / f"{mc}-{loader}"
        libs = tdir / "build" / "libs"
        jar = pick_jar(libs) if libs.is_dir() else None
        if jar is None:
            missing.append(f"{mc}-{loader}")
            continue
        built += 1
        errs = inspect_jar(loader, mc, jar)
        if errs:
            bad.append((f"{mc}-{loader}", jar.name, errs))
    print(f"built {built}/{len(EXPECTED)}; missing {len(missing)}")
    if missing:
        print("MISSING:", " ".join(missing))
    if bad:
        print(f"ISSUES ({len(bad)}):")
        for name, jar, errs in bad:
            print(f"  {name} [{jar}]: {'; '.join(errs)}")
    return 1 if missing or bad else 0


if __name__ == "__main__":
    sys.exit(main())
