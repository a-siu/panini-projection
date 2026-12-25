# Implementation plan — Panini Projection mod

## Goal recap
Kotlin Minecraft client mod that replaces rectilinear world FOV projection with Panini
projection. Support every final Minecraft release since 1.18 (34 releases: 1.18 through
26.4.1) on every loader that supports that release: **Fabric, Quilt (via Fabric jar
compatibility; no separate Quilt module), Forge, NeoForge**.

## Design decisions (from docs/research/*.md)
- **Panini math** (libpano13 `PaniniGeneral`, parameter `d`, default 1):
  - Forward: `h = (d+1)*sin(phi)/(d+cos(phi))`, `v = (d+1)*tan(theta)/(d+cos(phi))`.
  - Inverse: `k=(|h|/(d+1))^2`, `Δ=1+k(1-d^2)`, `cosφ=(-k*d+sqrt(Δ))/(k+1)`,
    `Sinv=(d+cosφ)/(d+1)`, `φ=atan2(Sinv*h, cosφ)`, `θ=atan(Sinv*v)`.
- **Rendering strategy**: fullscreen post-process warp of the world color buffer
  (strategy (a) in projection-design.md). Default mode is horizontal-preserving
  ("fit"): source world projection unchanged (vanilla perspective); output Panini
  plane extents `Hx=fitIn*A*ty`, `Vy=fitIn*ty` with `fitIn=(d+1)*cosφin/(d+cosφin)`,
  `cosφin=1/sqrt(1+(A*ty)^2)`, `ty=tan(FOVy/2)`. HUD/hand are rendered after the warp
  and stay untouched. Optional widened/vertical-preserving mode is deferred? No —
  keep scope to the requested requirement: Panini projection scaling. Default fit mode
  is a complete Panini projection; vertical-preserving can be added as config later.
- **Warp insertion point**: after the world renderer returns, before hand/HUD.
  - 1.18–1.21.5: `GameRenderer.renderLevel`/Yarn `renderWorld` after
    `LevelRenderer.renderLevel`/`WorldRenderer.render` call (or at LevelRenderer render
    return).
  - 1.21.6–1.21.11: same `renderLevel(DeltaTracker)` flow (UBO projections, FrameGraph
    world render returns fully composited).
  - 26.x: new `GameRenderer.render3dHud`/`LevelRenderer.render` flow — per-family mixin.
- **Implementation split**: Kotlin for math/config/renderer logic; tiny **Java Mixin**
  classes in each module (one `GameRendererMixin`/`LevelRendererMixin` per version family,
  plus `ShaderManagerMixin` where shader reload needs a hook) for refmap reliability.
  The shared contract GLSL fragment shader (`assets/panini/shaders/panini.fsh`) and the
  version-family shaders under `assets/panini/shaders/post/` under `versions/<target>/`
  sample the main world color texture with inverse Panini UV mapping.
- **Loaders**:
  - Fabric: Loom + official Mojang mappings (avoids Yarn/Mojmap divergence);
    Fabric Language Kotlin as runtime dependency. Loom statically remaps mixins; Fabric
    mixin configs do not declare a refmap.
  - Quilt: Quilt Loader accepts Fabric mod jars (`fabric.mod.json`, provides
    `fabricloader`); ship Fabric jars as Quilt-compatible. No separate Quilt build.
  - Forge: ForgeGradle 6 (1.18–1.20.4, Gradle 8.14.5 in CI/tooling, Java 17 toolchain)
    builds `-all.jar` with JarJar-bundled `kotlin-stdlib`; ForgeGradle 7 (1.20.6–26.4.1,
    Gradle 9.3.0) uses Java 21 toolchain on 1.20.6–1.21.11 (KFF) and Java 25 on 26.x
    (KFF on 26.1–26.3, JarJar-bundled stdlib + `META-INF/jarjar/metadata.json` on
    26.4/26.4.1). Forge never published 1.20.5/1.21.2.
  - NeoForge: MDG legacyforge for 1.20.1 (JarJar stdlib, `META-INF/mods.toml`);
    NeoGradle userdev 7.1.39 for 1.20.2, 1.20.3, and 1.20.5 (Gradle 9.3.0; Java 21
    runner with Java 17 project toolchain and JavaSourceTransformer JST 2.0.11 on Java 21
    for 1.20.2/1.20.3; Java 21 for 1.20.5; Mojmap runtime so mixin configs omit refmap;
    production jars use the `MixinConfigs` manifest attribute and these NeoGradle 7.1
    modules' dev runs pass `--mixin.config panini.mixins.json` because NeoGradle 7.1 has
    no mixin plugin); MDG 2.0.151 for 1.20.4 and 1.20.6–26.4.1 with KFF NeoForge;
    toolchains Java 17 (1.20.4), Java 21 (1.20.6–1.21.11), Java 25 (26.x). All NeoForge
    1.20.2+ modules register `[[mixins]] config = "panini.mixins.json"` in
    `META-INF/mods.toml`/`META-INF/neoforge.mods.toml` (`neoforge.mods.toml` from
    1.20.5), which MDG 2.0.151 dev runs rely on.
  - 26.x requires Java 25 (JDK installed at `~/.jdks/temurin-25`); Fabric 26.x has no
    Yarn → targets use native Mojang names with Fabric Loom 1.20.2
    (`net.fabricmc.fabric-loom`) / Gradle 9.9.4; Quilt mappings are absent for 26.x.

## Toolchain
- JDK 17: `~/.jdks/temurin-17`, JDK 21: `~/.jdks/temurin-21`, JDK 25: `~/.jdks/temurin-25`.
- Gradle distributions: `tools/gradle/gradle-8.14.5`, `gradle-9.3.0`, `gradle-9.9.4`.
- Target layout: independent `versions/<mc>-<loader>/` Gradle builds, shared sources in
  `common/kotlin`, `common/test/kotlin`, and `common/resources` (shared contract shader);
  Java mixins/entrypoints and version-family shaders/resources live in each target
  module (there is no `common/java` directory).

## Work phases
1. **Done:** core shared library is `dev.panini.math.PaniniMath` (`PaniniMath.kt`,
   including `forward`), `PaniniSettings`/`PlaneData` (`PaniniSettings.kt`), the shared
   GLSL fragment shader, and JUnit 5 math tests under `common/test/kotlin`.
2. **Implemented / CI-verified:** Fabric, Forge, and NeoForge target modules exist for
   each version family with loader entrypoints, Java mixins, metadata, shaders, and build
   scripts. The full 91-target GitHub Actions matrix run 51766250764 (attempt 2, commit
   `3308d53`) completed successfully: all 91 target builds, core math tests, and
   `Verify all jars` passed (26.4-fabric initially failed on a transient Maven Central HTTP
   429 and passed on rerun). A single-target build of `1.21.5-forge` (run 51766255252) also
   succeeded on `3308d53`.
3. **Targets defined and matrix verified:** all 91 `versions/<mc>-<loader>/` directories
   and the matching `.github/workflows/build.yml` matrix (plus manual
   `.github/workflows/target.yml`) exist; every target passed a CI build and artifact
   verification in run 51766250764 attempt 2.
4. **Runtime tooling/docs done; representative evidence recorded:** README, contracts,
   research notes, static verification scripts, and the manual headless smoke workflow
   (`tools/runtime_smoke.py` + `.github/workflows/runtime-smoke.yml` +
   `docs/runtime-verification.md`) are present. Four representative runtime smoke runs
   passed (`1.21.5-fabric`, `1.21.5-neoforge`, `1.18-fabric` on commit `1177ffb`;
   `1.21.5-forge` on commit `3308d53`), recorded in `docs/runtime-verification.md`. They
   verify title-screen startup only, not in-world rendered-frame output; in-world
   rendering verification remains manual per the smoke workflow's limitations.

## Version families (unified Mojang mappings)
- A: 1.18, 1.18.1, 1.18.2, 1.19, 1.19.1, 1.19.2 (Java 17, Matrix4f/PoseStack)
- B: 1.19.3, 1.19.4, 1.20, 1.20.1, 1.20.2, 1.20.3, 1.20.4 (Java 17, JOML)
- C: 1.20.5, 1.20.6, 1.21, 1.21.1, 1.21.2, 1.21.3, 1.21.4, 1.21.5 (Java 21)
- D: 1.21.6, 1.21.7, 1.21.8, 1.21.9, 1.21.10, 1.21.11 (Java 21)
- E: 26.1, 26.1.1, 26.1.2, 26.2, 26.3, 26.4, 26.4.1 (Java 25)

Loader availability from `docs/research/version-matrix.md`:
- Fabric: all versions.
- Forge: all except 1.20.5 and 1.21.2.
- NeoForge: 1.20.1 legacy fork, and 1.20.2+ (some beta-only lines: 1.20.3, 1.20.5,
  1.21.2, 1.21.6, 1.21.7, 1.21.9, 26.1, 26.1.1, 26.4, 26.4.1).
- Quilt: Fabric jar compatibility for 1.18–1.21.11; 26.x Quilt has missing mappings
  (partial for 26.1–26.3) and no stable game entry for 26.4+.
