# Panini Projection for Minecraft (1.18 → 26.4.1)

A Minecraft client mod that replaces Minecraft's rectilinear world projection with a Panini projection, while leaving the hand and HUD/GUI untouched.

- **Core math:** Kotlin (`common/kotlin/dev/panini/math/PaniniMath.kt`) — libpano13 `PaniniGeneral` inverse map with `d = 1.0`, horizontal-preserving fit.
- **Rendering:** fullscreen post-effect warp of the world color target, injected after world rendering and before hand/HUD rendering. HUD and first-person hand are not warped.
- **Loader coverage:** Fabric, Forge, NeoForge. Quilt Loader accepts the Fabric jars through its Fabric compatibility layer where Quilt supports the game version and dependencies; there is no separate Quilt module.
- **Version coverage:** every final Minecraft release from 1.18 through 26.4.1 where each loader publishes artifacts.

## Repository layout

| Path | Purpose |
|---|---|
| `common/kotlin` | Shared `PaniniMath`, `PaniniSettings`, `PlaneData` (Kotlin, no Minecraft imports) |
| `common/test/kotlin` | JUnit 5 math tests (run by root Gradle build) |
| `common/resources` | Shared contract GLSL fragment shader (`assets/panini/shaders/panini.fsh`); version-family post shaders live in the modules |
| `versions/<mc>-<loader>/` | Independent Gradle project per Minecraft version × loader (entrypoint, mixins, shaders/assets, metadata, build script) |
| `docs/` | Research notes, contracts, plan, version matrix, runtime verification notes |
| `.github/workflows/build.yml` | GitHub Actions CI: core tests, 91 target builds, artifact verification |
| `.github/workflows/target.yml` | Manual `workflow_dispatch` build of one target under `versions/<target>` (no artifact upload or verification job) |
| `.github/workflows/runtime-smoke.yml` | Manual `workflow_dispatch` headless client launch for representative targets, uploading runtime evidence |
| `tools/` | Verification scripts (`verify_jars.py` for local `build/libs`, `verify_artifacts.py` for downloaded CI artifacts, `runtime_smoke.py` for headless launch evidence) |

## Version × loader matrix

Counts: **34** Fabric targets, **32** Forge targets, **25** NeoForge targets = **91** version/loader targets.

| MC version | Java target | Fabric | Forge | NeoForge |
|---|---:|---|---|---|
| 1.18, 1.18.1, 1.18.2 | 17 | yes | yes | — |
| 1.19, 1.19.1, 1.19.2 | 17 | yes | yes | — |
| 1.19.3, 1.19.4 | 17 | yes | yes | — |
| 1.20, 1.20.1 | 17 | yes | yes | 1.20.1 (legacy NeoForge fork) |
| 1.20.2, 1.20.3, 1.20.4 | 17 | yes | yes | yes |
| 1.20.5 | 21 | yes | — (Forge never published) | yes (beta line) |
| 1.20.6 | 21 | yes | yes | yes |
| 1.21, 1.21.1 | 21 | yes | yes | yes |
| 1.21.2 | 21 | yes | — (Forge never published) | yes (beta line) |
| 1.21.3, 1.21.4, 1.21.5 | 21 | yes | yes | yes |
| 1.21.6, 1.21.7 | 21 | yes | yes | yes (beta lines) |
| 1.21.8 | 21 | yes | yes | yes |
| 1.21.9 | 21 | yes | yes | yes (beta line) |
| 1.21.10, 1.21.11 | 21 | yes | yes | yes |
| 26.1, 26.1.1 | 25 | yes | yes | yes (beta lines) |
| 26.1.2 | 25 | yes | yes | yes |
| 26.2 | 25 | yes | yes | yes |
| 26.3 | 25 | yes | yes | yes |
| 26.4, 26.4.1 | 25 | yes | yes | yes (beta lines) |

**Quilt:** There is no separate Quilt module; the Fabric jars are the Quilt-compatible artifacts (`fabric.mod.json`, `fabricloader` compatibility). Use the Fabric jar with Fabric Language Kotlin (or a Quilt-compatible equivalent) where Quilt supports the target version; Fabric API is required only for the 1.20.5–1.21.11 Fabric jars (14 targets) and is not required on 1.18–1.20.4 or 26.x. Quilt metadata covers 1.18–1.21.11 with mappings; 26.1–26.3 are partial (no mappings/intermediary) in Quilt metadata, and Quilt has no stable game entry for 26.4/26.4.1, so Fabric jars are not claimed to be Quilt-launchable there.

## Build and CI

The authoritative build runs on **GitHub Actions** (`.github/workflows/build.yml`):

- **Core math tests:** JDK 21 + Gradle 8.14.5, `gradle --no-daemon test`.
- **Build matrix:** one job per `<mc>-<loader>` target (91 jobs, `fail-fast: false`, max 16 parallel), each selecting its runner JDK (17/21/25) and Gradle (8.14.5/9.3.0/9.9.4) and running `gradle --no-daemon build` in `versions/<mc>-<loader>`. The table's "Java target" column is the Minecraft/toolchain Java requirement; e.g. Fabric 1.18–1.20.4 runs Loom on a JDK 21 runner while compiling for Java 17.
- **NeoForge 1.20.2/1.20.3/1.20.5 toolchain:** these three targets use NeoGradle userdev `net.neoforged.gradle.userdev` 7.1.39 on Gradle 9.3.0 because their NeoForge Maven artifacts lack `neoforge-moddev-bundle` Gradle metadata. 1.20.2/1.20.3 compile with a Java 17 project toolchain on a Java 21 runner and run `JavaSourceTransformer` (JST 2.0.11) on Java 21 (JST requires Java 21); 1.20.5 uses Java 21. NeoForge 20.2+ runtime uses Mojmap, so these modules omit `refmap` in `panini.mixins.json` and have no checked-in refmap JSON; NeoGradle 7.1 has no mixin plugin, so their dev runs pass `--mixin.config panini.mixins.json`, and production jars use the `MixinConfigs` manifest attribute. All NeoForge 1.20.2+ modules also register `[[mixins]] config = "panini.mixins.json"` in `META-INF/mods.toml` (1.20.2–1.20.4) or `META-INF/neoforge.mods.toml` (1.20.5+), which MDG 2.0.151 dev runs rely on. NeoForge 1.20.1 uses legacyforge; 1.20.4 and 1.20.6–26.4.1 use MDG 2.0.151.
- **Single target:** `.github/workflows/target.yml` is a manual `workflow_dispatch` job with `target`, `jdk`, and `gradle` inputs; it checks `versions/<target>` exists and runs the same build command without uploading artifacts or running verification.
- **Runtime smoke (separate):** `.github/workflows/runtime-smoke.yml` is a manual `workflow_dispatch` job for representative targets (`1.18-fabric` and the 1.21.5 Fabric/Forge/NeoForge targets); it runs `tools/runtime_smoke.py` under Xvfb/software GL, asserts mod/Mixin launch markers, and uploads the evidence directory. See `docs/runtime-verification.md` for the exact targets, assertions, and limitations (title-screen launch only, no in-world rendered-frame check).
- **Artifacts:** each target job uploads `versions/<mc>-<loader>/build/libs/*.jar` as `panini-<mc>-<loader>`.
- **Verification job:** downloads all artifacts under `artifacts/panini-<target>/` and runs `python3 tools/verify_artifacts.py artifacts`, checking every expected jar exists and contains loader metadata (`fabric.mod.json`, `META-INF/mods.toml`, or `META-INF/neoforge.mods.toml` as appropriate), valid mixin config/classes, refmap JSON where the config references one, `PaniniWarpRuntime`, version-family shader assets (including 1.21.6+ `assets/panini/shaders/post/panini.fsh` and the shared `assets/panini/shaders/panini.fsh`), resource JSON references, and a Kotlin runtime path (KFF metadata or nested JarJar `kotlin-stdlib` with valid `META-INF/jarjar/metadata.json`). It prefers `-all.jar` when a Forge target builds one.

**Verification status:** a complete GitHub Actions matrix run succeeded on commit `3308d539fd` (run 51766250764, attempt 2): all 91 target build jobs succeeded (26.4-fabric hit a transient Maven Central HTTP 429 and passed on rerun), core math tests succeeded, and the `Verify all jars` job succeeded. A single-target `target.yml` build of `1.21.5-forge` (run 51766255252) also succeeded on the same commit. Representative runtime smoke evidence is recorded in `docs/runtime-verification.md`: four targets passed (`1.21.5-fabric` run 51760118861, `1.21.5-neoforge` run 51760121809, and `1.18-fabric` run 51760124709 on commit `1177ffbd`, plus `1.21.5-forge` run 51766252724 on commit `3308d539fd`). Runtime smoke proves title-screen startup, mod discovery, Mixin application, and shader contract checks only; it does not assert in-world rendered-frame output, and it is a representative set of four targets, not all 91. Local build outputs under `versions/*/build/libs` are partial development artifacts, not authoritative; the authoritative status for any run is its GitHub Actions build + verify jobs.

Local builds are possible but should be avoided on constrained hosts; each target is an independent Gradle project and needs the documented JDK/Gradle pair.

## Runtime dependencies and installation

Use the jar for your Minecraft version and loader from the CI artifacts (or copy it into `mods/`):

| Loader | Jar to install | Required runtime mods |
|---|---|---|
| Fabric | `panini-<mc>-fabric-*.jar` | Fabric Language Kotlin (versions pinned in `fabric.mod.json`; 26.x pins `1.14.4+kotlin.2.5.0`); Fabric API only for the 1.20.5–1.21.11 Fabric modules (14 targets; not required on 1.18–1.20.4 or 26.x) |
| Quilt | Fabric jar (no separate Quilt module) | Fabric Language Kotlin or Quilt equivalent (Fabric API only for the 1.20.5–1.21.11 Fabric modules); Quilt mappings exist for 1.18–1.21.11 only (26.x is partial/unsupported for launch tooling) |
| Forge (ForgeGradle 6 JarJar-stdlib targets, 1.18–1.20.4) | `panini-<mc>-forge-*-all.jar` (bundles Kotlin stdlib) | — |
| Forge (KotlinForForge targets, 1.20.6–26.3; no Forge build for 1.21.2) | `panini-<mc>-forge-*.jar` | Kotlin for Forge matching version range in `META-INF/mods.toml` |
| Forge (bundled stdlib via JarJar, 26.4 and 26.4.1) | `panini-<mc>-forge-*.jar` | — (no Kotlin for Forge; `kotlin-stdlib` nested under `META-INF/jarjar/` with `metadata.json`) |
| NeoForge 1.20.1 (legacy fork, JarJar stdlib) | `panini-1.20.1-neoforge-*.jar` (bundled stdlib) | — (metadata `META-INF/mods.toml`) |
| NeoForge 1.20.2–1.20.4 (KFF 4.x) | `panini-<mc>-neoforge-*.jar` | Kotlin for Forge matching version range in `META-INF/mods.toml` |
| NeoForge 1.20.5+ (KFF 5.x/6.x) | `panini-<mc>-neoforge-*.jar` | Kotlin for Forge matching version range in `META-INF/neoforge.mods.toml` |

A client installation is required; the mod only installs on the client side.

Note: `docs/research/*` flags KFF 6.x for Forge 1.21.9+ / 26.x as unverified (KFF 6.6.0 is NeoForge-only per that research). The Forge 1.21.9–26.3 targets currently declare KFF, while 26.4/26.4.1 use bundled JarJar stdlib; those Forge KFF runtime paths are not covered by the four recorded representative runtime smoke runs.

## Math and rendering summary

For output NDC `(x, y)` with `h = x·Hx`, `v = y·Vy`:

```
a = |h| / (d + 1)
k = a²
Δ = 1 + k(1 - d²)
cosφ = (-k·d + √Δ) / (k + 1)
sinv = (d + cosφ) / (d + 1)
φ = atan2(sinv·h, cosφ)
θ = atan(sinv·v)
sourceNdc = ( tan(φ)/(A·tan(F/2)), tan(θ)/(cosφ·tan(F/2)) )
```

`Hx = fit·A·tan(F/2)`, `Vy = fit·tan(F/2)`, `fit = (d+1)·cosφ_in / (d + cosφ_in)`, `cosφ_in = 1/√(1+(A·tan(F/2))²)`. The world is rendered with vanilla perspective and warped by this inverse map into the Panini output; `d = 1` is the default.

See `docs/research/projection-design.md` for derivation and `docs/contracts.md` for the uniform/shader contract.
