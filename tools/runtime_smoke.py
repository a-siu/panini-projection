#!/usr/bin/env python3
"""Launch a Panini dev client headless and verify launch logs.

Runs gradle runClient under Xvfb and verifies launch logs plus optional shader and Mixin checks.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import signal
import subprocess
import sys
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_TIMEOUT = 1500
POLL_SECONDS = 0.75
SETTLE_SECONDS = 10.0
JAVA_TOOL_PROPS = ("-Dmixin.debug.verbose=true", "-Dmixin.debug.export=true")

STARTUP_RE = re.compile(
    r"Sound engine started|Created:\s+\d+x\d+x\d+\s+.*textures/atlas/blocks\.png-atlas",
    re.IGNORECASE,
)

MIXIN_OR_PANINI_ERROR_PATTERNS = [
    re.compile(pattern, re.IGNORECASE)
    for pattern in (
        r"Mixin apply failed",
        r"MixinTransformerError",
        r"InvalidMixinException",
        r"InjectionError",
        r"Critical injection failure",
        r"Error loading mixin",
        r"Failed to load mixin",
        r"Mixin config .* failed",
        r"Mixin config .* will not be applied",
        r"Error encountered whilst initialising mixin config",
        r"Error encountered during mixin config postInit step",
        r"org\.spongepowered\.asm\.mixin\.transformer\.throwables",
        r"Failed to load Panini post chain",
        r"Panini warp pass failed",
        r"Panini shader (?:compile|link) failed",
        r"Failed to initialize Panini post-processing passes",
        r"Failed to compile Panini shader",
    )
]

CRASH_PATTERNS = [
    re.compile(pattern, re.IGNORECASE)
    for pattern in (
        r"Crash report",
        r"FATAL ERROR",
        r'Exception in thread "main"',
        r"ModLoadingException",
    )
]

PROFILES: dict[str, dict[str, Any]] = {
    "1.18-fabric": {
        "loader": "fabric",
        "jdk": "21",
        "gradle": "8.14.5",
        "mod_loaded": [
            r"Panini post-process warp initialized \(1\.18\)",
            r"(?is)Loading\s+\d+\s+mods:.*?\bpanini\b",
        ],
        "mixin_log": r"Mixing\s+.*?panini.*?GameRenderer|Mixing\s+.*?GameRenderer.*?panini",
        "mixin_export_required": [
            "net/minecraft/client/renderer/GameRenderer.class",
        ],
        "mixin_config": "src/main/resources/panini.mixins.json",
        "expected_mixins": ["GameRendererMixin"],
        "mod_metadata": ("fabric", "src/main/resources/fabric.mod.json"),
        "shaders": [
            ("src/main/resources/assets/minecraft/shaders/program/panini.fsh", "frag"),
            ("src/main/resources/assets/minecraft/shaders/program/panini.vsh", "vert"),
        ],
        "post_effect": None,
    },
    "1.21.5-fabric": {
        "loader": "fabric",
        "jdk": "21",
        "gradle": "9.3.0",
        "mod_loaded": [
            r"(?is)Loading\s+\d+\s+mods:.*?\bpanini\b",
            r"(?m)^\s*[-*]\s+panini\s+0\.1\.0\b",
        ],
        "mixin_log": r"Mixing\s+.*?panini.*?(?:GameRenderer|ShaderManager)|Mixing\s+.*?(?:GameRenderer|ShaderManager).*?panini",
        "mixin_export_required": [
            "net/minecraft/client/renderer/GameRenderer.class",
        ],
        "mixin_export_optional": [
            "net/minecraft/client/renderer/ShaderManager.class",
        ],
        "mixin_config": "src/main/resources/panini.mixins.json",
        "expected_mixins": ["GameRendererMixin", "ShaderManagerMixin"],
        "mod_metadata": ("fabric", "src/main/resources/fabric.mod.json"),
        "shaders": [
            ("src/main/resources/assets/panini/shaders/post/panini_warp.fsh", "frag"),
            ("src/main/resources/assets/panini/shaders/post/panini_copy.fsh", "frag"),
        ],
        "post_effect": "src/main/resources/assets/panini/post_effect/panini.json",
    },
    "1.21.5-forge": {
        "loader": "forge",
        "jdk": "21",
        "gradle": "9.3.0",
        "mod_loaded": [
            r"(?i)KotlinModContainer[^\r\n]*panini",
            r"(?i)panini[^\r\n]*KotlinModContainer",
            r"(?i)Loaded modclass[^\r\n]*panini",
            r"(?i)Loaded mod instance[^\r\n]*panini",
            r"(?i)Found mod file[^\r\n]*panini",
            r"(?i)Mod ID:\s*'?panini'?",
            r"(?m)^\s*[-*]\s+panini\s+0\.1\.0\b",
        ],
        "mixin_log": r"Mixing\s+.*?panini.*?GameRenderer|Mixing\s+.*?GameRenderer.*?panini",
        "mixin_export_required": [
            "net/minecraft/client/renderer/GameRenderer.class",
        ],
        "mixin_config": "src/main/resources/panini.mixins.json",
        "expected_mixins": ["GameRendererMixin"],
        "mod_metadata": ("forge", "src/main/resources/META-INF/mods.toml"),
        "shaders": [
            ("src/main/resources/assets/panini/shaders/post/panini_warp.fsh", "frag"),
            ("src/main/resources/assets/panini/shaders/post/panini_copy.fsh", "frag"),
        ],
        "post_effect": "src/main/resources/assets/panini/post_effect/panini.json",
    },
    "1.21.5-neoforge": {
        "loader": "neoforge",
        "jdk": "21",
        "gradle": "9.3.0",
        "mod_loaded": [
            r"Panini Projection loaded for NeoForge 1\.21\.5",
            r"(?i)KotlinModContainer[^\r\n]*panini",
            r"(?i)Loaded modclass[^\r\n]*panini",
            r"(?i)Found mod file[^\r\n]*panini",
        ],
        "mixin_log": r"Mixing\s+.*?panini.*?(?:GameRenderer|ShaderManager)|Mixing\s+.*?(?:GameRenderer|ShaderManager).*?panini",
        "mixin_export_required": [
            "net/minecraft/client/renderer/GameRenderer.class",
        ],
        "mixin_export_optional": [
            "net/minecraft/client/renderer/ShaderManager.class",
        ],
        "mixin_config": "src/main/resources/panini.mixins.json",
        "expected_mixins": ["GameRendererMixin", "ShaderManagerMixin"],
        "mod_metadata": ("neoforge", "src/main/resources/META-INF/neoforge.mods.toml"),
        "shaders": [
            ("src/main/resources/assets/panini/shaders/post/panini_warp.fsh", "frag"),
            ("src/main/resources/assets/panini/shaders/post/panini_copy.fsh", "frag"),
        ],
        "post_effect": "src/main/resources/assets/panini/post_effect/panini.json",
    },
}

POST_EFFECT_UNIFORMS = {
    "PaniniD",
    "PaniniHx",
    "PaniniVy",
    "PaniniAspect",
    "PaniniSrcTanHalfFovY",
}


def utc_now() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def compile_patterns(patterns: list[str]) -> list[re.Pattern[str]]:
    return [re.compile(pattern, re.MULTILINE) for pattern in patterns]


def matched_excerpt(pattern: re.Pattern[str], text: str, limit: int = 220) -> str | None:
    match = pattern.search(text)
    if match is None:
        return None
    excerpt = matched_excerpt_from_match(text, match)
    return excerpt[:limit]


def matched_excerpt_from_match(text: str, match: re.Match[str]) -> str:
    start = text.rfind("\n", 0, match.start()) + 1
    end = text.find("\n", match.end())
    if end == -1:
        end = len(text)
    line = text[start:end].strip()
    return line or match.group(0).strip()


def find_matches(patterns: list[re.Pattern[str]], text: str) -> list[str]:
    hits: list[str] = []
    for pattern in patterns:
        match = pattern.search(text)
        if match is not None:
            hits.append(matched_excerpt_from_match(text, match)[:220])
    return hits


class FileTail:
    """Read only bytes written to a log file after the launch began."""

    def __init__(self, path: Path, launch_started_wall: float) -> None:
        self.path = path
        self.offset = 0
        self.identity: tuple[int, int] | None = None
        self.text = ""
        try:
            stat = path.stat()
        except OSError:
            return
        self.identity = (stat.st_dev, stat.st_ino)
        # A file that existed before this launch must contribute only its
        # appended tail. A file created after launch starts at byte 0.
        if stat.st_mtime < launch_started_wall - 2.0:
            self.offset = stat.st_size

    def read_new(self) -> str:
        try:
            stat = self.path.stat()
        except OSError:
            return ""
        identity = (stat.st_dev, stat.st_ino)
        if self.identity is not None and identity != self.identity:
            self.offset = 0
        elif stat.st_size < self.offset:
            # The game or Gradle truncated/rewrote the file in place.
            self.offset = 0
        self.identity = identity
        if stat.st_size <= self.offset:
            return ""
        try:
            with self.path.open("rb") as handle:
                handle.seek(self.offset)
                data = handle.read(stat.st_size - self.offset)
        except OSError:
            return ""
        self.offset += len(data)
        chunk = data.decode("utf-8", errors="replace")
        self.text += chunk
        return chunk


def fixed_log_paths(module_dir: Path) -> list[Path]:
    candidates = [
        module_dir / "run" / "logs" / "latest.log",
        module_dir / "run" / "logs" / "debug.log",
        module_dir / "runs" / "client" / "logs" / "latest.log",
        module_dir / "runs" / "client" / "logs" / "debug.log",
        module_dir / "build" / "run" / "logs" / "latest.log",
        module_dir / "build" / "run" / "logs" / "debug.log",
    ]
    return [path for path in candidates if path.is_file()]


def discover_log_files(module_dir: Path) -> list[Path]:
    found = set(fixed_log_paths(module_dir))
    if found:
        return sorted(found)
    # Fallback for a loader/plugin whose default run directory differs.
    for current, dirs, files in os.walk(module_dir):
        dirs[:] = [
            name
            for name in dirs
            if name not in {".gradle", ".git", ".kotlin", "build", "loom-cache"}
        ]
        if Path(current).name == "logs":
            for name in files:
                if name.endswith(".log"):
                    found.add(Path(current) / name)
    return sorted(found)


def discover_mixin_roots(module_dir: Path) -> list[Path]:
    candidates = [
        module_dir / "run" / ".mixin.out",
        module_dir / "runs" / "client" / ".mixin.out",
        module_dir / "build" / "run" / ".mixin.out",
        module_dir / ".mixin.out",
    ]
    found = {path for path in candidates if path.is_dir()}
    for current, dirs, _files in os.walk(module_dir):
        dirs[:] = [
            name
            for name in dirs
            if name not in {".gradle", ".git", ".kotlin", "build", "loom-cache"}
        ]
        if ".mixin.out" in dirs:
            found.add(Path(current) / ".mixin.out")
            dirs.remove(".mixin.out")
    return sorted(found)


def find_fresh_mixin_exports(
    module_dir: Path, relative_class: str, launch_started_wall: float
) -> list[Path]:
    fresh: list[Path] = []
    for mixin_root in discover_mixin_roots(module_dir):
        candidate = mixin_root / "class" / Path(relative_class)
        try:
            stat = candidate.stat()
        except OSError:
            continue
        if stat.st_size > 0 and stat.st_mtime >= launch_started_wall - 2.0:
            fresh.append(candidate)
    return fresh


def write_mixin_manifest(module_dir: Path, launch_started_wall: float, destination: Path) -> None:
    lines: list[str] = []
    for mixin_root in discover_mixin_roots(module_dir):
        class_root = mixin_root / "class"
        if not class_root.is_dir():
            continue
        for current, _dirs, files in os.walk(class_root):
            for name in sorted(files):
                path = Path(current) / name
                try:
                    stat = path.stat()
                except OSError:
                    continue
                rel = path.relative_to(class_root).as_posix()
                fresh = "fresh" if stat.st_mtime >= launch_started_wall - 2.0 else "stale"
                lines.append(
                    f"{rel}\t{stat.st_size}\t{stat.st_mtime:.3f}\t{fresh}\t"
                    f"{mixin_root.relative_to(module_dir).as_posix()}"
                )
    destination.write_text("\n".join(lines) + ("\n" if lines else ""), encoding="utf-8")


def run_command_capture(command: list[str], cwd: Path | None = None) -> tuple[int, str]:
    try:
        completed = subprocess.run(
            command,
            cwd=str(cwd) if cwd is not None else None,
            stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT,
            text=True,
            timeout=30,
            check=False,
        )
        return completed.returncode, completed.stdout
    except (OSError, subprocess.SubprocessError) as exc:
        return 127, str(exc)


def terminate_process_group(process: subprocess.Popen[Any]) -> None:
    if process.poll() is not None:
        return
    try:
        os.killpg(os.getpgid(process.pid), signal.SIGTERM)
    except (ProcessLookupError, PermissionError, OSError):
        pass
    try:
        process.wait(timeout=12)
        return
    except subprocess.TimeoutExpired:
        pass
    try:
        os.killpg(os.getpgid(process.pid), signal.SIGKILL)
    except (ProcessLookupError, PermissionError, OSError):
        pass
    try:
        process.wait(timeout=10)
    except subprocess.TimeoutExpired:
        pass


def add_check(checks: list[dict[str, Any]], name: str, passed: bool, detail: str) -> None:
    checks.append({"name": name, "passed": bool(passed), "detail": detail})


def add_contract(
    contract: list[dict[str, Any]], name: str, status: str, detail: str
) -> None:
    contract.append({"name": name, "status": status, "detail": detail})


def check_mixin_config(profile: dict[str, Any], module_dir: Path, contract: list[dict[str, Any]]) -> None:
    path = module_dir / profile["mixin_config"]
    if not path.is_file():
        add_contract(contract, "mixin_config", "FAIL", f"missing {path.relative_to(module_dir)}")
        return
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        add_contract(contract, "mixin_config", "FAIL", f"cannot parse {path.name}: {exc}")
        return
    client_mixins = set(data.get("client", []))
    expected = set(profile["expected_mixins"])
    if data.get("required") is not True:
        add_contract(contract, "mixin_config", "FAIL", f"{path.name} is not required=true")
    elif not expected.issubset(client_mixins):
        missing = sorted(expected - client_mixins)
        add_contract(contract, "mixin_config", "FAIL", f"missing client mixins: {missing}")
    else:
        add_contract(
            contract,
            "mixin_config",
            "PASS",
            f"{path.name} requires {sorted(expected)}",
        )


def check_mod_metadata(profile: dict[str, Any], module_dir: Path, contract: list[dict[str, Any]]) -> None:
    kind, relative = profile["mod_metadata"]
    path = module_dir / relative
    if not path.is_file():
        add_contract(contract, "mod_metadata", "FAIL", f"missing {relative}")
        return
    try:
        text = path.read_text(encoding="utf-8")
    except OSError as exc:
        add_contract(contract, "mod_metadata", "FAIL", f"cannot read {relative}: {exc}")
        return
    if kind == "fabric":
        try:
            data = json.loads(text)
        except json.JSONDecodeError as exc:
            add_contract(contract, "mod_metadata", "FAIL", f"{relative}: {exc}")
            return
        ok = data.get("id") == "panini" and data.get("environment") == "client"
        detail = f"id={data.get('id')!r}, environment={data.get('environment')!r}"
    else:
        ok = bool(re.search(r'modId\s*=\s*"panini"', text)) and bool(
            re.search(r'modLoader\s*=\s*"kotlinforforge"', text)
        )
        detail = 'modId="panini", modLoader="kotlinforforge"'
    add_contract(contract, "mod_metadata", "PASS" if ok else "FAIL", detail)


def check_post_effect(profile: dict[str, Any], module_dir: Path, contract: list[dict[str, Any]]) -> None:
    relative = profile.get("post_effect")
    if not relative:
        return
    path = module_dir / relative
    if not path.is_file():
        add_contract(contract, "post_effect", "FAIL", f"missing {relative}")
        return
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        add_contract(contract, "post_effect", "FAIL", f"cannot parse {relative}: {exc}")
        return
    passes = data.get("passes", [])
    fragment_shaders = {entry.get("fragment_shader") for entry in passes if isinstance(entry, dict)}
    uniform_names = {
        uniform.get("name")
        for entry in passes
        if isinstance(entry, dict)
        for uniform in entry.get("uniforms", [])
        if isinstance(uniform, dict)
    }
    required_shaders = {"panini:post/panini_warp", "panini:post/panini_copy"}
    missing_shaders = sorted(required_shaders - fragment_shaders)
    missing_uniforms = sorted(POST_EFFECT_UNIFORMS - uniform_names)
    if missing_shaders or missing_uniforms:
        add_contract(
            contract,
            "post_effect",
            "FAIL",
            f"missing fragment shaders={missing_shaders}, uniforms={missing_uniforms}",
        )
    else:
        add_contract(
            contract,
            "post_effect",
            "PASS",
            "post_effect/panini.json has warp+copy passes and all Panini uniforms",
        )


def check_shaders(
    profile: dict[str, Any], module_dir: Path, evidence_dir: Path, contract: list[dict[str, Any]]
) -> None:
    validator = shutil.which("glslangValidator")
    log_lines: list[str] = []
    for relative, stage in profile["shaders"]:
        path = module_dir / relative
        if not path.is_file():
            add_contract(contract, f"shader:{relative}", "FAIL", "missing shader file")
            continue
        source = path.read_text(encoding="utf-8", errors="replace")
        checks_uniforms = stage == "frag" and path.name in {"panini.fsh", "panini_warp.fsh"}
        missing_uniforms = [
            name
            for name in sorted(POST_EFFECT_UNIFORMS)
            if checks_uniforms and name not in source
        ]
        if missing_uniforms:
            add_contract(
                contract,
                f"shader:{relative}",
                "FAIL",
                f"missing uniform names in fragment shader: {missing_uniforms}",
            )
            continue
        if validator is None:
            add_contract(
                contract,
                f"shader:{relative}",
                "SKIP",
                "glslangValidator not found; syntax compile not run",
            )
            continue
        command = [validator, "-S", stage, str(path)]
        code, output = run_command_capture(command, module_dir)
        log_lines.append(f"$ {' '.join(command)}\n{output}")
        if code == 0:
            add_contract(contract, f"shader:{relative}", "PASS", f"glslangValidator -S {stage} compiled")
        else:
            add_contract(
                contract,
                f"shader:{relative}",
                "FAIL",
                f"glslangValidator -S {stage} exited {code}: {output.strip()[:300]}",
            )
    (evidence_dir / "shader-compile.log").write_text(
        "\n\n".join(log_lines) + ("\n" if log_lines else ""), encoding="utf-8"
    )


def collect_client_logs(module_dir: Path, evidence_dir: Path, launch_started_wall: float) -> list[str]:
    copied: list[str] = []
    for source in discover_log_files(module_dir):
        try:
            stat = source.stat()
        except OSError:
            continue
        if stat.st_mtime < launch_started_wall - 2.0:
            continue
        relative = source.relative_to(module_dir)
        destination = evidence_dir / "client-logs" / relative
        destination.parent.mkdir(parents=True, exist_ok=True)
        try:
            shutil.copy2(source, destination)
            copied.append(relative.as_posix())
        except OSError as exc:
            copied.append(f"COPY FAILED {relative}: {exc}")
    return copied


def write_environment(evidence_dir: Path, args: argparse.Namespace, command: list[str]) -> None:
    java_code, java_version = run_command_capture(["java", "-version"])
    glx_code, glx_output = run_command_capture(["glxinfo", "-B"])
    details = [
        f"target: {args.target}",
        f"module: versions/{args.target}",
        f"jdk: {args.jdk}",
        f"gradle: {args.gradle}",
        f"command: {' '.join(command)}",
        f"display: {os.environ.get('DISPLAY', '<unset>')}",
        f"LIBGL_ALWAYS_SOFTWARE: {os.environ.get('LIBGL_ALWAYS_SOFTWARE', '<unset>')}",
        f"GALLIUM_DRIVER: {os.environ.get('GALLIUM_DRIVER', '<unset>')}",
        f"ALSOFT_DRIVERS: {os.environ.get('ALSOFT_DRIVERS', '<unset>')}",
        f"java -version (exit {java_code}):\n{java_version.strip()}",
        f"glxinfo -B (exit {glx_code}):\n{glx_output.strip()}",
    ]
    (evidence_dir / "environment.txt").write_text("\n\n".join(details) + "\n", encoding="utf-8")
    (evidence_dir / "glxinfo.txt").write_text(glx_output, encoding="utf-8")


def parse_args(argv: list[str]) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--target", required=True, help="Representative target under versions/")
    parser.add_argument("--jdk", required=True, help="JDK major version (for profile validation)")
    parser.add_argument("--gradle", required=True, help="Gradle version (for profile validation)")
    parser.add_argument(
        "--evidence-dir",
        default=None,
        help="Directory for logs and verification output (default: runtime-evidence/<target>)",
    )
    parser.add_argument(
        "--timeout",
        type=int,
        default=DEFAULT_TIMEOUT,
        help=f"Wall-clock launch timeout in seconds (default: {DEFAULT_TIMEOUT})",
    )
    parser.add_argument(
        "--settle",
        type=float,
        default=SETTLE_SECONDS,
        help=f"Seconds to keep the client alive after startup marker (default: {SETTLE_SECONDS})",
    )
    return parser.parse_args(argv)


def main(argv: list[str]) -> int:
    args = parse_args(argv)
    evidence_dir = (
        Path(args.evidence_dir)
        if args.evidence_dir
        else ROOT / "runtime-evidence" / args.target
    )
    if not evidence_dir.is_absolute():
        evidence_dir = (Path.cwd() / evidence_dir).resolve()
    evidence_dir.mkdir(parents=True, exist_ok=True)

    summary: dict[str, Any] = {
        "started_at": utc_now(),
        "target": args.target,
        "jdk": args.jdk,
        "gradle": args.gradle,
        "error": None,
        "launch": {},
        "checks": [],
        "contract": [],
    }
    process: subprocess.Popen[bytes] | None = None
    gradle_handle: Any = None
    launch_started_wall = time.time()
    gradle_text = ""
    client_text = ""
    stopped_by_harness = False
    timed_out = False
    ready_at: float | None = None
    settled_alive = False
    timeout = max(1, args.timeout)
    settle = max(0.0, args.settle)

    try:
        if os.name != "posix":
            raise RuntimeError("runtime_smoke.py expects Linux/POSIX and an Xvfb display")
        if not os.environ.get("DISPLAY"):
            raise RuntimeError("DISPLAY is unset; run under xvfb-run (see docs/runtime-verification.md)")
        profile = PROFILES.get(args.target)
        if profile is None:
            raise RuntimeError(
                f"unsupported target {args.target!r}; supported: {', '.join(sorted(PROFILES))}"
            )
        if args.jdk != profile["jdk"] or args.gradle != profile["gradle"]:
            raise RuntimeError(
                f"{args.target} expects jdk={profile['jdk']} and gradle={profile['gradle']}; "
                f"got jdk={args.jdk}, gradle={args.gradle}"
            )
        module_dir = ROOT / "versions" / args.target
        if not (module_dir / "build.gradle.kts").is_file():
            raise RuntimeError(f"missing module build file: {module_dir / 'build.gradle.kts'}")
        gradle = shutil.which("gradle")
        if gradle is None:
            raise RuntimeError("gradle not found on PATH; run actions/setup-gradle or install Gradle")

        command = [gradle, "--no-daemon", "--console=plain", "runClient"]
        summary["module"] = module_dir.relative_to(ROOT).as_posix()
        summary["launch"]["command"] = command
        summary["launch"]["timeout_seconds"] = timeout
        summary["launch"]["settle_seconds"] = settle
        summary["launch"]["scope"] = (
            "headless dev client startup to title-screen resource-load stage; "
            "world-frame warp execution is not exercised"
        )
        summary["launch"]["render_warp_execution"] = "not asserted (no world entered)"

        env = os.environ.copy()
        props = env.get("JAVA_TOOL_OPTIONS", "").strip()
        for prop in JAVA_TOOL_PROPS:
            if prop not in props:
                props = f"{props} {prop}".strip()
        env["JAVA_TOOL_OPTIONS"] = props
        env.setdefault("LIBGL_ALWAYS_SOFTWARE", "1")
        env.setdefault("GALLIUM_DRIVER", "llvmpipe")
        env.setdefault("ALSOFT_DRIVERS", "null")

        gradle_log_path = evidence_dir / "gradle-runClient.log"
        gradle_handle = gradle_log_path.open("w", encoding="utf-8", buffering=1)
        launch_started_wall = time.time()
        tails: dict[Path, FileTail] = {
            path: FileTail(path, launch_started_wall) for path in fixed_log_paths(module_dir)
        }
        gradle_tail = FileTail(gradle_log_path, launch_started_wall)
        print(f"[runtime-smoke] launching: {' '.join(command)} (cwd={module_dir})", flush=True)
        process = subprocess.Popen(
            command,
            cwd=str(module_dir),
            stdout=gradle_handle,
            stderr=subprocess.STDOUT,
            env=env,
            start_new_session=True,
        )
        summary["launch"]["pid"] = process.pid

        loop_started = time.monotonic()
        last_progress = loop_started
        ready_monotonic: float | None = None

        def poll_logs() -> str:
            nonlocal gradle_text, client_text
            new_gradle = gradle_tail.read_new()
            if new_gradle:
                gradle_text += new_gradle
            for path in discover_log_files(module_dir):
                tail = tails.get(path)
                if tail is None:
                    tail = FileTail(path, launch_started_wall)
                    tails[path] = tail
                chunk = tail.read_new()
                if chunk:
                    client_text += chunk
            return client_text + "\n" + gradle_text

        while True:
            combined = poll_logs()
            now = time.monotonic()
            if ready_monotonic is None and STARTUP_RE.search(combined):
                ready_monotonic = now
                ready_at = launch_started_wall + (now - loop_started)
                summary["launch"]["startup_marker"] = matched_excerpt(
                    STARTUP_RE, combined
                )
                print(
                    f"[runtime-smoke] startup marker seen after {now - loop_started:.1f}s; "
                    f"settling for {settle:.1f}s",
                    flush=True,
                )
            if ready_monotonic is not None and now - ready_monotonic >= settle:
                if process.poll() is None:
                    settled_alive = True
                break
            code = process.poll()
            if code is not None:
                summary["launch"]["exit_code"] = code
                break
            if now - loop_started >= timeout:
                timed_out = True
                break
            if now - last_progress >= 30.0:
                print(
                    f"[runtime-smoke] waiting: elapsed={now - loop_started:.0f}s, "
                    f"ready={'yes' if ready_monotonic is not None else 'no'}, "
                    f"client_log_bytes={len(client_text)}",
                    flush=True,
                )
                last_progress = now
            time.sleep(POLL_SECONDS)

        if ready_monotonic is not None and process.poll() is None:
            stopped_by_harness = True
            terminate_process_group(process)
        elif timed_out and process.poll() is None:
            terminate_process_group(process)
        elif process.poll() is not None:
            summary["launch"]["exit_code"] = process.returncode

        # Drain any bytes written while the process was shutting down.
        combined = poll_logs()
        summary["launch"].update(
            {
                "timed_out": timed_out,
                "ready": ready_monotonic is not None,
                "ready_at": utc_now() if ready_at is not None else None,
                "settled_alive": settled_alive,
                "stopped_by_harness": stopped_by_harness,
                "exit_code": process.poll(),
            }
        )

        checks: list[dict[str, Any]] = []
        startup_excerpt = matched_excerpt(STARTUP_RE, combined)
        add_check(
            checks,
            "client_reached_title_screen_stage",
            startup_excerpt is not None,
            f"marker: {startup_excerpt}"
            if startup_excerpt
            else "no 'Sound engine started' or texture-atlas startup marker found",
        )
        add_check(
            checks,
            "client_stayed_alive_for_settle",
            settled_alive,
            f"client remained running for {settle:.1f}s after startup marker"
            if settled_alive
            else f"client did not remain alive for {settle:.1f}s after startup marker "
            f"(timed_out={timed_out}, exit_code={process.poll()})",
        )

        mod_patterns = compile_patterns(profile["mod_loaded"])
        mod_hits = find_matches(mod_patterns, combined)
        add_check(
            checks,
            "mod_loaded_evidence",
            bool(mod_hits),
            f"matched: {mod_hits[0]}" if mod_hits else "no mod-loaded marker matched",
        )

        error_hits = find_matches(MIXIN_OR_PANINI_ERROR_PATTERNS + CRASH_PATTERNS, combined)
        add_check(
            checks,
            "no_mixin_panini_or_crash_errors",
            not error_hits,
            f"error markers: {error_hits[:3]}" if error_hits else "none found",
        )

        required_exports: list[str] = []
        for relative in profile["mixin_export_required"]:
            if find_fresh_mixin_exports(module_dir, relative, launch_started_wall):
                required_exports.append(relative)
        mixin_log_pattern = re.compile(profile["mixin_log"], re.MULTILINE | re.IGNORECASE)
        mixin_log_hit = matched_excerpt(mixin_log_pattern, combined)
        add_check(
            checks,
            "mixin_applied",
            bool(required_exports) or mixin_log_hit is not None,
            (
                f"fresh Mixin export: {required_exports}"
                if required_exports
                else f"verbose Mixin marker: {mixin_log_hit}"
                if mixin_log_hit
                else "no fresh Mixin target export and no verbose 'Mixing ...' marker"
            ),
        )
        summary["checks"] = checks

        contract: list[dict[str, Any]] = []
        check_mixin_config(profile, module_dir, contract)
        check_mod_metadata(profile, module_dir, contract)
        check_post_effect(profile, module_dir, contract)
        check_shaders(profile, module_dir, evidence_dir, contract)
        summary["contract"] = contract

    except Exception as exc:  # noqa: BLE001 - report every failure in evidence
        summary["error"] = f"{type(exc).__name__}: {exc}"
    finally:
        if process is not None:
            terminate_process_group(process)
        if gradle_handle is not None:
            try:
                gradle_handle.flush()
                gradle_handle.close()
            except OSError:
                pass
        try:
            module_dir = ROOT / "versions" / args.target
            if module_dir.is_dir():
                copied = collect_client_logs(module_dir, evidence_dir, launch_started_wall)
                summary["evidence"] = {
                    "client_logs": copied,
                    "gradle_log": "gradle-runClient.log",
                    "shader_compile_log": "shader-compile.log",
                    "mixin_export_manifest": "mixin-export-files.txt",
                }
                write_mixin_manifest(
                    module_dir, launch_started_wall, evidence_dir / "mixin-export-files.txt"
                )
            write_environment(evidence_dir, args, summary.get("launch", {}).get("command", []))
        except Exception as exc:  # noqa: BLE001 - keep original failure visible
            summary["cleanup_error"] = f"{type(exc).__name__}: {exc}"

        summary["finished_at"] = utc_now()
        checks = summary.get("checks", [])
        contract = summary.get("contract", [])
        checks_ok = bool(checks) and all(check["passed"] for check in checks)
        contract_ok = all(entry["status"] != "FAIL" for entry in contract)
        passed = summary.get("error") is None and checks_ok and contract_ok
        summary["passed"] = passed

        (evidence_dir / "summary.json").write_text(
            json.dumps(summary, indent=2, sort_keys=False) + "\n", encoding="utf-8"
        )
        lines = [
            f"Panini runtime smoke: {'PASS' if passed else 'FAIL'}",
            f"target: {args.target} (expected jdk={args.jdk}, gradle={args.gradle})",
        ]
        if summary.get("error"):
            lines.append(f"ERROR: {summary['error']}")
        if summary.get("cleanup_error"):
            lines.append(f"CLEANUP ERROR: {summary['cleanup_error']}")
        for check in checks:
            lines.append(
                f"  [{'PASS' if check['passed'] else 'FAIL'}] {check['name']}: {check['detail']}"
            )
        for entry in contract:
            lines.append(f"  [{entry['status']}] {entry['name']}: {entry['detail']}")
        lines.append(
            "Scope: title-screen startup only; a world-frame Panini warp/render pass was not executed."
        )
        verification = "\n".join(lines) + "\n"
        (evidence_dir / "verification.txt").write_text(verification, encoding="utf-8")
        print(verification, flush=True)
        return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
