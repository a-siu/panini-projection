# Implementation plan — Panini Projection mod

## Goal recap
Kotlin Minecraft client mod that replaces rectilinear world FOV projection with Panini
projection. Support every final Minecraft release since 1.18 (34 releases: 1.18 through
26.4.1) on every loader that supports that release: **Fabric, Quilt (via Fabric jar
compatibility), Forge, NeoForge**.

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
  classes per version family for refmap reliability. GLSL fullscreen warp shader
  (`assets/panini/shaders/...`) samples main world color texture with inverse Panini
  UV mapping.
- **Loaders**:
  - Fabric: Loom + official Mojang mappings (avoids Yarn/Mojmap divergence);
    Fabric Language Kotlin as runtime dependency; or bundle stdlib with Java entrypoint.
  - Quilt: Quilt Loader accepts Fabric mod jars (`fabric.mod.json`, provides
    `fabricloader`); ship Fabric jars as Quilt-compatible. No separate Quilt build.
  - Forge: ForgeGradle 6 (1.18.2–1.20.4, Gradle 8.14.4, Java 17) / ForgeGradle 7
    (1.20.6–1.21.x, Gradle 9.3.0, Java 21); Java `@Mod` entry + Kotlin stdlib via JarJar
    / KFF where supported.
  - NeoForge: MDG legacyforge for 1.20.1; MDG 2.0.151 for 1.20.2+; KFF NeoForge for
    Kotlin runtime where supported.
  - 26.x requires Java 25 (JDK installed at `~/.jdks/temurin-25`); Fabric 26.x has no
    Yarn → use official Mojang mappings (Loom supports on 26.x via fabric-loom 1.20.2 /
    Gradle 9.9.4 if required).

## Toolchain
- JDK 17: `~/.jdks/temurin-17`, JDK 21: `~/.jdks/temurin-21`, JDK 25: `~/.jdks/temurin-25`.
- Gradle distributions: `tools/gradle/gradle-8.14.5`, `gradle-9.3.0`, `gradle-9.9.4`.
- Target layout: independent `versions/<mc>-<loader>/` Gradle builds, shared sources in
  `common/kotlin`, `common/java` (family-specific dirs), `common/resources` (family
  shaders), plus small loader entrypoints + metadata in each target.

## Work phases
1. Core shared library: `common/kotlin/dev/panini/PaniniProjection.kt` (+ tests),
   `PaniniConfig.kt`, GLSL warp shader, style conventions.
2. Reference targets per version family: Fabric, Forge, NeoForge implementations of the
   warp + build scripts, verified builds for a representative release in each family.
3. Fan out to every (version × loader) target on the matrix; build each to a jar.
4. Runtime verification evidence (client launch / headless equivalent), docs + matrix.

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
- Quilt: Fabric jar compatibility for 1.18–1.23.11; 26.x Quilt has no mappings/stable game entries for 26.4+.
