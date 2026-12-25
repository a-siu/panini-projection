# Runtime verification (representative targets)

The manual `runtime-smoke` workflow launches an actual Minecraft development
client headlessly for representative loader/version targets and verifies the
captured runtime logs. It is intentionally separate from the 91-target build
matrix in `.github/workflows/build.yml` and the single-target build workflow in
`.github/workflows/target.yml`.

## Representative targets

| Target | Loader | JDK | Gradle | `runClient` evidence |
|---|---|---:|---:|---|
| `1.21.5-fabric` | Fabric Loom 1.14.3 | 21 | 9.3.0 | Fabric mod list (`panini`), Mixin application for `GameRendererMixin`/`ShaderManagerMixin` |
| `1.21.5-forge` | ForgeGradle 7.0.42 | 21 | 9.3.0 | Kotlin for Forge `Creating KotlinModContainer instance for dev.panini.forge.PaniniForgeMod` marker, fresh exported `GameRenderer.class` under `run/.mixin.out/class` |
| `1.21.5-neoforge` | ModDevGradle 2.0.151 | 21 | 9.3.0 | `Panini Projection loaded for NeoForge 1.21.5`, Mixin application for `GameRendererMixin`/`ShaderManagerMixin` |
| `1.18-fabric` | Fabric Loom 1.12.7 (Java 17 toolchain) | 21 | 8.14.5 | `Panini post-process warp initialized (1.18)`, Mixin application for `GameRendererMixin` |

The `1.20.1-forge` module's `build.gradle.kts` has no explicit client run or
working-directory configuration to validate statically, so it was not selected
for this representative set without checking/changing module sources.
`1.18-fabric` covers the older Java 17 generation.

## Verified results

Recorded manual `runtime-smoke` runs, all completed successfully:

| Target | Commit | Run | Evidence artifact | Observed markers/checks |
|---|---|---|---|---|
| `1.21.5-fabric` | `1177ffbd530dcfac5a93e4d5ca6af22377545d64` | 51760118861 | `runtime-evidence-1.21.5-fabric-51760118861-1` | all checks PASS; Fabric mod list includes `panini`; fresh `GameRenderer.class` Mixin export; no Mixin/Panini/crash errors |
| `1.21.5-neoforge` | `1177ffbd530dcfac5a93e4d5ca6af22377545d64` | 51760121809 | `runtime-evidence-1.21.5-neoforge-51760121809-1` | all checks PASS; `Panini Projection loaded for NeoForge 1.21.5`; fresh `GameRenderer.class` Mixin export |
| `1.18-fabric` | `1177ffbd530dcfac5a93e4d5ca6af22377545d64` | 51760124709 | `runtime-evidence-1.18-fabric-51760124709-1` | all checks PASS; `Panini post-process warp initialized (1.18)`; fresh `GameRenderer.class` Mixin export |
| `1.21.5-forge` | `3308d539fd8a6db0cbf32730e038cfb6f4a57f73` | 51766252724 | `runtime-evidence-1.21.5-forge-51766252724-1` | all checks PASS; Kotlin for Forge `Creating KotlinModContainer instance for dev.panini.forge.PaniniForgeMod`; fresh `GameRenderer.class` Mixin export; no Mixin/Panini/crash errors |

These are title-screen startup checks only (no in-world rendered-frame assertion; see
Limitations and risks) and cover four representative targets, not the full 91-target
matrix. The Fabric and NeoForge runs are on `1177ffbd`; later commits `f5b0a92`/`3308d53`
changed only Forge modules, and the `1.21.5-forge` run is on the final code commit
`3308d53` (after ForgeGradle source-set unification and `processResources` before
`compileJava` ordering).

## How to run

The workflow is `workflow_dispatch`-only, uses `ubuntu-latest`, requests only
`contents: read`, and requires no secrets.

From the repository root, with the GitHub CLI authenticated:

```bash
gh workflow run runtime-smoke.yml -f target=1.21.5-fabric -f jdk=21 -f gradle=9.3.0
gh workflow run runtime-smoke.yml -f target=1.21.5-forge -f jdk=21 -f gradle=9.3.0
gh workflow run runtime-smoke.yml -f target=1.21.5-neoforge -f jdk=21 -f gradle=9.3.0
gh workflow run runtime-smoke.yml -f target=1.18-fabric -f jdk=21 -f gradle=8.14.5
```

Watch or inspect the run:

```bash
gh run list --workflow=runtime-smoke.yml
gh run watch <run-id>
```

The evidence artifact is named
`runtime-evidence-<target>-<run-id>-<run-attempt>`; for example:

```bash
gh run download <run-id> \
  -n runtime-evidence-1.21.5-fabric-<run-id>-1 \
  -D runtime-evidence
```

The workflow installs Xvfb, Mesa software GL (`llvmpipe`), and
`glslang-tools`, then runs:

```bash
xvfb-run -a -s "-screen 0 1280x720x24 +extension GLX +render -noreset" \
  python3 tools/runtime_smoke.py --target <target> --jdk <jdk> --gradle <gradle> \
    --evidence-dir runtime-evidence/<target> --timeout 1500
```

For local reproduction on a Linux host, install the same X11/Mesa/GLSL
packages, put a matching JDK and Gradle on `PATH`, and run the same
`xvfb-run` command. `tools/runtime_smoke.py` refuses mismatched target/JDK/
Gradle combinations rather than launching with an unverified toolchain.

## What the run does and asserts

`tools/runtime_smoke.py`:

1. Validates the target profile and starts
   `gradle --no-daemon --console=plain runClient` in `versions/<target>` with
   `JAVA_TOOL_OPTIONS=-Dmixin.debug.verbose=true -Dmixin.debug.export=true`,
   software-GL environment defaults, and a process-group kill on completion or
   timeout.
2. Monitors `run/logs/latest.log` (and `debug.log`/stdout where present) until
   the client reaches the title-screen resource-load stage, identified by
   `Sound engine started` or the block texture-atlas creation line. It keeps
   the client alive for a 10-second settle period, then stops it.
3. Requires concrete evidence in the launch logs:
   - the startup marker above and a client that remained alive during settle;
   - a target-specific mod-loaded marker from the table above (Fabric loader
     mod list, Kotlin for Forge container/discovery lines, or the NeoForge/
     Fabric entrypoint log line);
   - Mixin application without errors: either a fresh exported transformed
     `GameRenderer.class` under `run/.mixin.out/class`, or a verbose
     `Mixing ... panini ... GameRenderer` log line, plus no Mixin/Panini/crash
     error markers;
   - no fatal startup/Mixin/shader errors.
4. Runs supplemental contract checks that do not substitute for the launch:
   compiles the target fragment/vertex shaders with `glslangValidator`,
   checks the Panini uniform names in the warp fragment shader, checks the
   1.21.5 post-effect JSON has both warp/copy passes and all Panini uniforms,
   and checks the Mixin config and mod metadata.

The script writes `summary.json`, `verification.txt`, the captured
`client-logs/` and `gradle-runClient.log`, `shader-compile.log`,
`mixin-export-files.txt`, `environment.txt`, and `glxinfo.txt` into
`runtime-evidence/<target>/`. The workflow uploads that directory with
`if: always()`, so failure and timeout diagnostics are retained.

### Evidence meaning

| Evidence | What it proves |
|---|---|
| Xvfb + Mesa `runClient` log reaches resource-load/title-screen marker and stays alive | The selected dev client actually launched on a headless X display with software OpenGL; this is not a static build/classpath check. |
| Mod-loaded log marker | The selected loader discovered/loaded the `panini` mod (or its Fabric/KFF/NeoForge entrypoint ran). |
| Mixin export/log + no Mixin errors | The Panini Mixin config was applied to the loaded `GameRenderer` class without an injection/config failure. The target classes load during client startup. |
| `glslangValidator` shader compile + contract checks | Target shader assets parse/compile and the Panini uniform/post-effect contract is present. This is compile-time GLSL validation, not GPU frame execution. |

## Limitations and risks

- **No world-frame rendering assertion.** The client stops at the title/main
  menu; it does not enter a world. Therefore the world-only
  `GameRenderer.renderLevel` hook and `PaniniWarpRuntime` warp execution are
  not exercised and no rendered-frame/image comparison is produced. Mixin
  injection resolution is exercised by classloading with
  `defaultRequire` configured, but render-output correctness remains a
  manual/in-world verification task (or requires a future versioned
  quick-play/world fixture, which is intentionally out of scope here).
- **Software GL only.** `LIBGL_ALWAYS_SOFTWARE=1`/`llvmpipe` and null OpenAL
  (`ALSOFT_DRIVERS=null`) avoid needing GPU or audio hardware; actual GPU
  driver and audio behavior are not covered.
- **Loader log formats can change.** The 1.21.5 Fabric and Forge modules do
  not have a dedicated Panini INFO mod-loaded line in their existing source,
  so the verifier accepts loader/KFF lines plus Mixin application evidence.
  If a loader changes those log lines, inspect the uploaded `latest.log`/
  `debug.log` and adjust the profile patterns; do not turn the launch into a
  fake/static pass. Adding explicit source log lines would require changing
  module sources outside this workflow's scope.
- **Cold dependency/assets downloads** can make the first run slower than
  later cached runs. The launch is bounded by the script's 25-minute timeout
  and the workflow job's 40-minute timeout.
- **Representative set, not the full 91-target matrix.** 26.x/Java 25,
  NeoForge legacy/JarJar, and Forge 1.20.1 runtime paths remain unverified by
  this smoke workflow.
