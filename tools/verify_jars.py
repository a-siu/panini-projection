#!/usr/bin/env python3
"""Inventory + structural checks for Panini version/loader jar artifacts."""
from __future__ import annotations

import json
import re
import sys
import zipfile
from pathlib import Path

try:
    import tomllib
except ModuleNotFoundError:  # pragma: no cover - Python 3.11+ is required in CI
    tomllib = None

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

_PROGRAM_JSON = re.compile(r"^assets/([^/]+)/shaders/program/(.+)\.json$")
_POST_JSON = re.compile(r"^assets/([^/]+)/shaders/post/(.+)\.json$")
_POST_EFFECT_JSON = re.compile(r"^assets/([^/]+)/post_effect/(.+)\.json$")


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


def _mc_tuple(mc: str) -> tuple[int, ...]:
    return tuple(int(part) for part in mc.split("."))


def _shader_family(mc: str) -> str:
    """Group MC releases by their in-game post-processing resource layout."""
    key = _mc_tuple(mc)
    if key <= (1, 20, 4):
        return "legacy"
    if key <= (1, 21, 1):
        return "postchain"
    if key <= (1, 21, 4):
        return "posteffect_json"
    if key == (1, 21, 5):
        return "posteffect_fsh"
    return "pipeline"


def _program_assets(namespace: str, name: str) -> set[str]:
    return {
        f"assets/{namespace}/shaders/program/{name}.json",
        f"assets/{namespace}/shaders/program/{name}.vsh",
        f"assets/{namespace}/shaders/program/{name}.fsh",
    }


def _required_assets(loader: str, mc: str) -> set[str]:
    family = _shader_family(mc)
    # Every module includes common/resources, including the shared contract shader.
    required = {"assets/panini/shaders/panini.fsh"}
    if family == "legacy":
        if loader == "fabric":
            required |= _program_assets("minecraft", "panini")
        elif loader == "neoforge":
            required.add("assets/panini/shaders/post/panini.json")
            required |= _program_assets("panini", "panini")
        # Forge legacy targets load the shared assets/panini/shaders/panini.fsh directly.
    elif family == "postchain":
        required.add("assets/panini/shaders/post/panini.json")
        if loader == "fabric":
            required |= _program_assets("minecraft", "panini_warp")
            required |= _program_assets("minecraft", "panini_copy")
        elif loader == "neoforge":
            required |= _program_assets("panini", "panini")
        elif loader == "forge":
            if _mc_tuple(mc) == (1, 20, 6):
                required |= _program_assets("minecraft", "panini_warp")
            else:
                required |= _program_assets("minecraft", "panini")
            required |= _program_assets("minecraft", "panini_copy")
    elif family == "posteffect_json":
        required.add("assets/panini/post_effect/panini.json")
        for name in ("panini_warp", "panini_copy"):
            for ext in ("json", "vsh", "fsh"):
                required.add(f"assets/panini/shaders/post/{name}.{ext}")
    elif family == "posteffect_fsh":
        required.add("assets/panini/post_effect/panini.json")
        required.add("assets/panini/shaders/post/panini_warp.fsh")
        required.add("assets/panini/shaders/post/panini_copy.fsh")
    else:  # 1.21.6+ RenderPipeline / Identifier shaders
        required.add("assets/panini/shaders/post/panini.fsh")
    return required


def _metadata_name(loader: str, mc: str) -> str:
    if loader == "fabric":
        return "fabric.mod.json"
    if loader == "forge":
        return "META-INF/mods.toml"
    if _mc_tuple(mc) <= (1, 20, 4):
        return "META-INF/mods.toml"
    return "META-INF/neoforge.mods.toml"


def _split_id(value: str, default_ns: str) -> tuple[str, str]:
    if ":" in value:
        ns, path = value.split(":", 1)
        return ns, path
    return default_ns, value


def _check_resource_json(z: zipfile.ZipFile, names: set[str], errs: list[str]) -> None:
    """Parse shader/post-effect JSON resources and check their asset references."""
    for n in sorted(names):
        if not (n.startswith("assets/") and n.endswith(".json")):
            continue
        try:
            data = json.loads(z.read(n))
        except Exception as exc:
            errs.append(f"invalid JSON resource {n}: {exc}")
            continue
        if not isinstance(data, dict):
            continue

        match = _PROGRAM_JSON.match(n)
        if match:
            ns = match.group(1)
            for key, ext in (("vertex", ".vsh"), ("fragment", ".fsh")):
                value = data.get(key)
                if not isinstance(value, str) or not value:
                    continue
                rns, rpath = _split_id(value, ns)
                required = f"assets/{rns}/shaders/program/{rpath}{ext}"
                if required not in names:
                    errs.append(f"{n} {key} {value!r} references missing {required}")
            continue

        match = _POST_JSON.match(n)
        if match:
            ns = match.group(1)
            passes = data.get("passes")
            if isinstance(passes, list):
                for pass_cfg in passes:
                    if not isinstance(pass_cfg, dict):
                        continue
                    name = pass_cfg.get("name")
                    if not isinstance(name, str) or not name:
                        continue
                    rns, rpath = _split_id(name, "minecraft")
                    if rns == "minecraft" and rpath == "blit":
                        continue  # vanilla shader program
                    required = f"assets/{rns}/shaders/program/{rpath}.json"
                    if required not in names:
                        errs.append(f"{n} pass {name!r} references missing {required}")
            elif "vertex" in data or "fragment" in data:
                for key, ext in (("vertex", ".vsh"), ("fragment", ".fsh")):
                    value = data.get(key)
                    if not isinstance(value, str) or not value:
                        continue
                    rns, rpath = _split_id(value, ns)
                    required = f"assets/{rns}/shaders/{rpath}{ext}"
                    if required not in names:
                        errs.append(f"{n} {key} {value!r} references missing {required}")
            continue

        match = _POST_EFFECT_JSON.match(n)
        if match:
            ns = match.group(1)
            passes = data.get("passes")
            if not isinstance(passes, list):
                continue
            for pass_cfg in passes:
                if not isinstance(pass_cfg, dict):
                    continue
                program = pass_cfg.get("program")
                if isinstance(program, str) and program:
                    rns, rpath = _split_id(program, ns)
                    required = f"assets/{rns}/shaders/{rpath}.json"
                    if required not in names:
                        errs.append(f"{n} program {program!r} references missing {required}")
                for key, ext in (("vertex_shader", ".vsh"), ("fragment_shader", ".fsh")):
                    value = pass_cfg.get(key)
                    if not isinstance(value, str) or not value:
                        continue
                    rns, rpath = _split_id(value, ns)
                    if rns == "minecraft":
                        continue  # vanilla shaders such as minecraft:post/blit
                    required = f"assets/{rns}/shaders/{rpath}{ext}"
                    if required not in names:
                        errs.append(f"{n} {key} {value!r} references missing {required}")


def _check_jarjar(z: zipfile.ZipFile, names: set[str], errs: list[str]) -> None:
    meta_path = "META-INF/jarjar/metadata.json"
    if meta_path not in names:
        errs.append("JarJar nested jars present but META-INF/jarjar/metadata.json is missing")
        return
    try:
        meta = json.loads(z.read(meta_path))
        entries = meta.get("jars")
        if not isinstance(entries, list):
            raise ValueError("'jars' is not a list")
    except Exception as exc:
        errs.append(f"invalid {meta_path}: {exc}")
        return
    found_stdlib = False
    for entry in entries:
        if not isinstance(entry, dict):
            errs.append(f"{meta_path} entry is not an object")
            continue
        path = entry.get("path")
        identifier = entry.get("identifier")
        if not isinstance(path, str) or not path:
            errs.append(f"{meta_path} entry has no path")
            continue
        if not path.startswith("META-INF/jarjar/"):
            errs.append(f"{meta_path} entry path is outside META-INF/jarjar/: {path}")
        if path not in names:
            errs.append(f"{meta_path} references missing nested jar {path}")
        artifact = identifier.get("artifact") if isinstance(identifier, dict) else None
        if artifact == "kotlin-stdlib" or "kotlin-stdlib" in path:
            found_stdlib = True
    if not found_stdlib:
        errs.append(f"{meta_path} declares no kotlin-stdlib runtime")


def inspect_jar(loader: str, mc: str, jar: Path) -> list[str]:
    errs: list[str] = []
    with zipfile.ZipFile(jar) as z:
        names = set(z.namelist())

        mixin_classes: list[str] = []
        if "panini.mixins.json" not in names:
            errs.append("missing panini.mixins.json")
        else:
            try:
                mixin_cfg = json.loads(z.read("panini.mixins.json"))
                if not isinstance(mixin_cfg, dict):
                    raise ValueError("root is not an object")
                pkg = str(mixin_cfg.get("package", "")).replace(".", "/")
                if not pkg:
                    errs.append("panini.mixins.json has no package")
                for key in ("mixins", "client", "server"):
                    entries = mixin_cfg.get(key, [])
                    if not isinstance(entries, list):
                        errs.append(f"panini.mixins.json {key} is not a list")
                        continue
                    mixin_classes.extend(f"{pkg}/{c}.class" for c in entries)
                refmap = mixin_cfg.get("refmap")
                if refmap:
                    if refmap not in names:
                        errs.append(f"mixin refmap missing: {refmap}")
                    else:
                        try:
                            refmap_cfg = json.loads(z.read(refmap))
                            if not isinstance(refmap_cfg, dict) or not isinstance(refmap_cfg.get("mappings"), dict):
                                raise ValueError("missing mappings object")
                        except Exception as exc:
                            errs.append(f"invalid {refmap}: {exc}")
            except Exception as exc:
                errs.append(f"invalid panini.mixins.json: {exc}")
        if not mixin_classes:
            errs.append("panini.mixins.json declares no mixin classes")
        else:
            missing_mixins = [c for c in mixin_classes if c not in names]
            if missing_mixins:
                errs.append(f"mixin class(es) not packaged: {', '.join(missing_mixins)}")

        for asset in sorted(_required_assets(loader, mc)):
            if asset not in names:
                errs.append(f"missing {asset}")

        if not any(n.endswith("/PaniniWarpRuntime.class") for n in names):
            errs.append("missing PaniniWarpRuntime.class")

        if loader == "fabric":
            if "fabric.mod.json" not in names:
                errs.append("missing fabric.mod.json")
            else:
                try:
                    meta = json.loads(z.read("fabric.mod.json"))
                    if not isinstance(meta, dict):
                        raise ValueError("root is not an object")
                    if meta.get("id") != "panini":
                        errs.append(f"fabric.mod.json id is {meta.get('id')!r}, expected 'panini'")
                    if meta.get("environment") != "client":
                        errs.append(f"fabric.mod.json environment is {meta.get('environment')!r}, expected 'client'")
                    depends = meta.get("depends", {})
                    if not isinstance(depends, dict):
                        errs.append("fabric.mod.json depends is not an object")
                        depends = {}
                    dep = str(depends.get("minecraft", ""))
                    if dep.strip() not in (mc, f"~{mc}"):
                        errs.append(f"minecraft dep {dep!r} not pinned to {mc!r}")
                    if not depends.get("fabric-language-kotlin"):
                        errs.append("fabric.mod.json lacks fabric-language-kotlin dependency")
                    entrypoints = meta.get("entrypoints", {})
                    client_eps = entrypoints.get("client", []) if isinstance(entrypoints, dict) else []
                    if not isinstance(client_eps, list) or not client_eps:
                        errs.append("fabric.mod.json declares no client entrypoint")
                    else:
                        for entrypoint in client_eps:
                            cls = None
                            if isinstance(entrypoint, str):
                                cls = entrypoint
                            elif isinstance(entrypoint, dict):
                                cls = entrypoint.get("value") or entrypoint.get("class")
                            if isinstance(cls, str) and cls:
                                if f"{cls.replace('.', '/')}.class" not in names:
                                    errs.append(f"client entrypoint class not packaged: {cls}")
                    mixins = meta.get("mixins", [])
                    configs = []
                    if isinstance(mixins, list):
                        for item in mixins:
                            if isinstance(item, str):
                                configs.append(item)
                            elif isinstance(item, dict) and item.get("config"):
                                configs.append(str(item["config"]))
                    if "panini.mixins.json" not in configs:
                        errs.append("fabric.mod.json does not reference panini.mixins.json")
                except Exception as exc:
                    errs.append(f"invalid fabric.mod.json: {exc}")
        else:
            meta_name = _metadata_name(loader, mc)
            meta_toml = ""
            if meta_name not in names:
                errs.append(f"missing {meta_name}")
            else:
                meta_toml = z.read(meta_name).decode("utf-8", "replace")
                if tomllib is not None:
                    try:
                        meta = tomllib.loads(meta_toml)
                    except Exception as exc:
                        errs.append(f"invalid {meta_name}: {exc}")
                    else:
                        mods = meta.get("mods", [])
                        if not any(isinstance(m, dict) and m.get("modId") == "panini" for m in mods):
                            errs.append(f"{meta_name} does not declare modId panini")
                        deps_root = meta.get("dependencies", {})
                        deps = deps_root.get("panini", []) if isinstance(deps_root, dict) else []
                        if not isinstance(deps, list):
                            deps = []

                        def ranges(mod_id: str) -> list[str]:
                            return [
                                str(d.get("versionRange", ""))
                                for d in deps
                                if isinstance(d, dict) and d.get("modId") == mod_id
                            ]

                        mc_ranges = ranges("minecraft")
                        if not mc_ranges:
                            errs.append(f"{meta_name} lacks a minecraft dependency")
                        elif not any(mc in r for r in mc_ranges):
                            errs.append(f"minecraft dependency {mc_ranges} not pinned to {mc!r}")
                        loader_mod = "forge" if loader == "forge" or _mc_tuple(mc) <= (1, 20, 1) else "neoforge"
                        if not ranges(loader_mod):
                            errs.append(f"{meta_name} lacks a {loader_mod} dependency")

            manifest = ""
            if "META-INF/MANIFEST.MF" in names:
                manifest = z.read("META-INF/MANIFEST.MF").decode("utf-8", "replace")
            if "MixinConfigs" not in manifest:
                errs.append("manifest lacks MixinConfigs")

            has_kff = "kotlinforforge" in meta_toml
            has_jarjar = (
                "META-INF/jarjar/metadata.json" in names
                or any(n.startswith("META-INF/jarjar/") and n.endswith(".jar") for n in names)
            )
            if has_kff:
                pass
            elif has_jarjar:
                _check_jarjar(z, names, errs)
            else:
                errs.append("no Kotlin runtime path (KFF or jarJar stdlib)")

        _check_resource_json(z, names, errs)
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
