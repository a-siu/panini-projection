# Panini Projection for Minecraft (1.18 → 26.4.1)

A Minecraft client mod that replaces Minecraft's rectilinear world projection with a Panini projection, while leaving the hand and HUD/GUI untouched.

- **Core math:** Kotlin (`common/kotlin/dev/panini/math/PaniniMath.kt`) — libpano13 `PaniniGeneral` inverse map with `d = 1.0`, horizontal-preserving fit.
- **Rendering:** fullscreen post-effect warp of the world color target, injected after world rendering and before hand/HUD rendering. HUD and first-person hand are not warped.
- **Loader coverage:** Fabric, Forge, NeoForge (Quilt Loader is intended to accept the Fabric jars via its Fabric compatibility layer where Quilt supports the game version/dependencies).
- **Version coverage:** every final Minecraft release from 1.18 through 26.4.1 where each loader publishes artifacts.

## Repository layout

| Path | Purpose |
|---|---|
| `common/kotlin` | Shared `PaniniMath`, `PaniniSettings`, `PlaneData` (Kotlin, no Minecraft imports) |
| `common/test/kotlin` | JUnit 5 math tests (run by root Gradle build) |
| `common/resources` | Shared GLSL Panini fragment shader (`assets/panini/shaders/panini.fsh`) |
| `versions/<mc>-<loader>/` | Independent Gradle project per Minecraft version × loader (entrypoint, mixins, shaders/assets, metadata, build script) |
| `docs/` | Research notes, contracts, plan, version matrix |
| `.github/workflows/build.yml` | GitHub Actions CI: core tests, 91 target builds, artifact verification |
| `tools/` | Static jar/artifact verification scripts used by CI |

## Version × loader matrix

Counts: **34** Fabric targets, **32** Forge targets, **25** NeoForge targets = **91** version/loader targets.

| MC version | Java | Fabric | Forge | NeoForge |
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

**Quilt:** Quilt Loader accepts Fabric mod jars (`fabric.mod.json`, `fabricloader` compatibility). Use the Fabric jar with Fabric API and Fabric Language Kotlin (or Quilt-compatible equivalents) where Quilt supports the target version; Quilt itself has no stable entries for 26.4/26.4.1.

## Build and CI

The authoritative build runs on **GitHub Actions** (`.github/workflows/build.yml`):

- **Core math tests:** JDK 21 + Gradle 8.14.5, `gradle test`.
- **Build matrix:** one job per `<mc>-<loader>` target (91 jobs, `fail-fast: false`, max 16 parallel), each selecting the correct JDK (17/21/25) and Gradle (8.14.5/9.3.0/9.9.4) and running `gradle --no-daemon build` in `versions/<mc>-<loader>`.
- **Artifacts:** each target job uploads `versions/<mc>-<loader>/build/libs/*.jar` as `panini-<mc>-<loader>`.
- **Verification job:** downloads all artifacts and runs `python3 tools/verify_artifacts.py artifacts`, checking every expected jar exists and contains mod metadata, mixin config/classes, runtime classes, shader assets, and a Kotlin runtime path (KFF or bundled JarJar stdlib).

A single target can be dispatched manually from the Actions tab (`workflow_dispatch` input `target`, e.g. `1.21.1-fabric`).

Local builds are possible but should be avoided on constrained hosts; each target is an independent Gradle project and needs the documented JDK/Gradle pair.

## Runtime dependencies and installation

Use the jar for your Minecraft version and loader from the CI artifacts (or copy it into `mods/`):

| Loader | Jar to install | Required runtime mods |
|---|---|---|
| Fabric | `panini-<mc>-fabric-*.jar` | Fabric API + Fabric Language Kotlin (versions pinned in `fabric.mod.json`) |
| Quilt | Fabric jar | Fabric API + Fabric Language Kotlin or Quilt equivalents |
| Forge (JarJar-stdlib targets, 1.18–1.20.4) | `panini-<mc>-forge-*-all.jar` (bundles Kotlin stdlib) | — |
| Forge (KotlinForForge targets, 1.20.6–26.3) | `panini-<mc>-forge-*.jar` | Kotlin for Forge matching version range in `META-INF/mods.toml` |
| Forge (bundled stdlib via JarJar, 26.4 and 26.4.1) | `panini-<mc>-forge-*.jar` | — (no Kotlin for Forge; stdlib is nested in the jar) |
| NeoForge 1.20.1 (legacy JarJar) | `panini-1.20.1-neoforge-*.jar` (bundled stdlib) | — |
| NeoForge 1.20.2+ | `panini-<mc>-neoforge-*.jar` | Kotlin for Forge matching version range in `META-INF/neoforge.mods.toml` |

A client installation is required; the mod only installs on the client side.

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
