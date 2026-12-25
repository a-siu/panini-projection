# Shared contracts — Panini Projection mod

## Package layout
- `common/kotlin/dev/panini/math/PaniniMath.kt` — pure Kotlin/JVM math, no Minecraft imports.
- `common/kotlin/dev/panini/PaniniSettings.kt` — `PaniniSettings` config defaults (`d = 1.0`, `enabled = true`) and the `PlaneData` shader-input snapshot.
- `common/resources/assets/panini/shaders/panini.fsh` — shared contract fragment shader packaged by every module.
- `common/test/kotlin/dev/panini/math/PaniniMathTest.kt` — JUnit 5 math tests used by the root Gradle build.
- Each version module under `versions/<mc>-<loader>/` holds loader entrypoints, Java mixins,
  resources/metadata, and `build.gradle.kts` + `settings.gradle.kts` + `gradle.properties`.
- Shared common sources are wired in via `sourceSets.main` `srcDir(...)` relative paths. There is no
  `common/java` directory in this repository; Java mixin/entrypoint classes are module-local.

## Math contract (`dev.panini.math.PaniniMath`, Kotlin object, @JvmStatic)
```kotlin
object PaniniMath {
    /** Default Panini d parameter. */
    const val DEFAULT_D = 1.0

    /** Fit-scale for horizontal-preserving Panini from d, aspect A, tan(vertical FOV/2). */
    @JvmStatic fun fitScale(d: Double, aspect: Double, tanHalfFovY: Double): Double {
        val tx = aspect * tanHalfFovY
        val cosPhiIn = 1.0 / sqrt(1.0 + tx * tx)
        return (d + 1.0) * cosPhiIn / (d + cosPhiIn)
    }

    /** Panini plane half-extents (hx right, vy up) for horizontal-preserving mode. */
    @JvmStatic fun planeExtents(d: Double, aspect: Double, fovYRadians: Double): DoubleArray {
        val ty = tan(fovYRadians / 2.0)
        val f = fitScale(d, aspect, ty)
        return doubleArrayOf(f * aspect * ty, f * ty)
    }

    /** Output ndc -> source perspective ndc (returned as [srcNdcX, srcNdcY]); inverse Panini map. */
    @JvmStatic fun inverse(ndcX: Double, ndcY: Double, d: Double, hx: Double, vy: Double,
                           aspect: Double, srcTanHalfFovY: Double): DoubleArray {
        val h = ndcX * hx
        val v = ndcY * vy
        val a = abs(h) / (d + 1.0)
        val k = a * a
        val delta = 1.0 + k * (1.0 - d * d)
        val cphi = (-k * d + sqrt(max(delta, 0.0))) / (k + 1.0)
        val sinv = (d + cphi) / (d + 1.0)
        val phi = atan2(sinv * h, cphi)
        val theta = atan(sinv * v)
        val srcX = tan(phi) / (aspect * srcTanHalfFovY)
        val srcY = tan(theta) / (cphi * srcTanHalfFovY)
        return doubleArrayOf(srcX, srcY)
    }

    /** Forward Panini map: plane [h, v] from azimuth phi and elevation theta (used by tests). */
    @JvmStatic fun forward(phi: Double, theta: Double, d: Double): DoubleArray
}
```
`PaniniSettings` clamps `d` to `0.0..1.0` (non-finite falls back to `DEFAULT_D`) and exposes
`planeData(aspect, worldFovRadians)` returning `PlaneData(d, hx, vy, aspect, srcTanHalfFovY,
verticalCompression)`. Note: in shaders the y convention must match texCoords; the shader has
`PANINI_FLIP_QUAD_Y` / `PANINI_FLIP_SOURCE_Y` switches (default 0 for Minecraft's bottom-left
texture origin).

## Shader uniform contract (fullscreen Panini inverse pass)
Fragment shader inputs:
- `sampler2D DiffuseSampler` (or version equivalent source color texture)
- `uniform float PaniniD;` (d)
- `uniform float PaniniHx;`
- `uniform float PaniniVy;`
- `uniform float PaniniAspect;`
- `uniform float PaniniSrcTanHalfFovY;` (source perspective t_s = tan(F_src/2))
Core fragment computation for output pixel with texture/NDC coordinates `ndc` (x right, y up):
```
h = ndc.x * PaniniHx; v = ndc.y * PaniniVy;
a = abs(h) / (PaniniD + 1.0); k = a*a;
delta = 1.0 + k*(1.0 - PaniniD*PaniniD);
cphi = (-k*PaniniD + sqrt(delta)) / (k + 1.0);
sinv = (PaniniD + cphi) / (PaniniD + 1.0);
phi = atan(sinv*h, cphi);
theta = atan(sinv*v);
srcX = tan(phi) / (PaniniAspect * PaniniSrcTanHalfFovY);
srcY = tan(theta) / (cphi * PaniniSrcTanHalfFovY);
sourceUv = vec2(srcX*0.5 + 0.5, srcY*0.5 + 0.5)  // adjust y convention to target texture
color = texture(DiffuseSampler, clamp(sourceUv, 0.0, 1.0));
```
Default horizontal-preserving mode: source perspective FOV is unchanged from vanilla
(`PaniniSrcTanHalfFovY = tan(FovY/2)`), `PaniniHx`/`PaniniVy` from `planeExtents`.

### Shader asset locations by version family
| MC family | Loader path | Resources used |
|---|---|---|
| 1.18–1.20.4 | Fabric | `assets/minecraft/shaders/program/panini.{json,vsh,fsh}` |
| 1.18–1.20.4 | Forge | shared `assets/panini/shaders/panini.fsh` loaded directly |
| 1.20.1–1.20.4 | NeoForge | `assets/panini/shaders/post/panini.json` + `assets/panini/shaders/program/panini.{json,vsh,fsh}` (common `panini.fsh` copied into `program/` at resource processing) |
| 1.20.5–1.21.1 | Fabric | `panini:shaders/post/panini.json` + `assets/minecraft/shaders/program/panini_{warp,copy}.{json,vsh,fsh}` |
| 1.20.6–1.21.1 | Forge | `panini:shaders/post/panini.json` + `assets/minecraft/shaders/program/` (`panini_warp` on 1.20.6, `panini` on 1.21/1.21.1, plus `panini_copy`) |
| 1.20.5–1.21.1 | NeoForge | `panini:shaders/post/panini.json` + `assets/panini/shaders/program/panini.{json,vsh,fsh}` |
| 1.21.2–1.21.4 | all | `assets/panini/post_effect/panini.json` + `assets/panini/shaders/post/panini_{warp,copy}.{json,vsh,fsh}` |
| 1.21.5 | all | `assets/panini/post_effect/panini.json` + `assets/panini/shaders/post/panini_{warp,copy}.fsh` (vanilla `minecraft:post/blit` vertex) |
| 1.21.6–26.4.1 | all | 1.21.6+ RenderPipeline shader `assets/panini/shaders/post/panini.fsh` (1.21.6–1.21.8 vertex `minecraft:core/blit_screen`; 1.21.9–1.21.11 `minecraft:core/screenquad`; 26.1–26.3 `minecraft:core/screenquad`; 26.4–26.4.1 `minecraft:core/screentriangle`) |

The 1.21.6+ fragment shader uses a `std140` uniform block named `PaniniConfig` containing the same
five scalar fields (`PaniniD`, `PaniniHx`, `PaniniVy`, `PaniniAspect`, `PaniniSrcTanHalfFovY`) and
the `DiffuseSampler` sampler; the older family shaders use individual `uniform float` declarations.

## Version family groups (Mojang official names)
- A: 1.18, 1.18.1, 1.18.2, 1.19, 1.19.1, 1.19.2 (Java 17)
- B: 1.19.3, 1.19.4, 1.20, 1.20.1, 1.20.2, 1.20.3, 1.20.4 (Java 17)
- C: 1.20.5, 1.20.6, 1.21, 1.21.1, 1.21.2, 1.21.3, 1.21.4, 1.21.5 (Java 21)
- D: 1.21.6, 1.21.7, 1.21.8, 1.21.9, 1.21.10, 1.21.11 (Java 21)
- E: 26.1, 26.1.1, 26.1.2, 26.2, 26.3, 26.4, 26.4.1 (Java 25)

## Loader tooling
- JDK homes: `~/.jdks/temurin-17`, `~/.jdks/temurin-21`, `~/.jdks/temurin-25`.
- Gradle: `tools/gradle/gradle-8.14.5/bin/gradle`, `tools/gradle/gradle-9.3.0/bin/gradle`,
  `tools/gradle/gradle-9.9.4/bin/gradle` (set `JAVA_HOME` to a 21 or 25 JDK for daemon).
- Fabric (1.18–1.20.4): Loom `1.12.7`, plugin id `fabric-loom`, Gradle 8.14.5, officialMojangMappings, Java 17.
- Fabric (1.20.5–1.21.11): Loom `1.14.3`, plugin id `net.fabricmc.fabric-loom-remap`, Gradle 9.3.0, officialMojangMappings, Java 21.
- Fabric (26.x): Loom `1.20.2`, plugin id `net.fabricmc.fabric-loom`, Gradle 9.9.4, Java 25, no mappings layer (native Mojang names).
- Quilt: ship the Fabric jar; no separate Quilt module (Fabric mod compatibility via Quilt Loader); Quilt mappings/launch support is only claimed for 1.18–1.21.11, not 26.x.
- Forge (1.18–1.20.4): ForgeGradle `6.0.54` + MixinGradle `0.7.38`, Gradle 8.14.5 in CI/tooling, Java 17; JarJar-bundled `kotlin-stdlib`.
- Forge (1.20.6–26.4.1): ForgeGradle `7.0.42`, Gradle 9.3.0; Java 21 for 1.20.6–1.21.11, Java 25 for 26.x; KFF for 1.20.6–26.3, JarJar-bundled stdlib + `META-INF/jarjar/metadata.json` for 26.4/26.4.1.
- NeoForge 1.20.1: MDG `net.neoforged.moddev.legacyforge` `2.0.151`, Gradle 8.14.5, Java 17, artifact `net.neoforged:forge:1.20.1-47.1.106`.
- NeoForge 1.20.2, 1.20.3, 1.20.5: NeoGradle userdev `net.neoforged.gradle.userdev` `7.1.39`, Gradle 9.3.0, because the NeoForge 20.2.93/20.3.8-beta/20.5.21-beta Maven artifacts lack `neoforge-moddev-bundle` Gradle metadata. 1.20.2/1.20.3 compile with a Java 17 project toolchain on a Java 21 runner and run `JavaSourceTransformer` (JST 2.0.11) on Java 21 because JST requires Java 21; 1.20.5 uses Java 21. NeoForge 20.2+ runtime uses Mojmap, so these three modules omit `refmap` in `panini.mixins.json` and have no checked-in refmap JSON. NeoGradle 7.1 has no mixin plugin, so these three modules' dev runs pass `--mixin.config panini.mixins.json`; production jars use the `MixinConfigs` manifest attribute. All NeoForge 1.20.2+ modules also register `[[mixins]] config = "panini.mixins.json"` in `META-INF/mods.toml` (1.20.2–1.20.4) or `META-INF/neoforge.mods.toml` (1.20.5+), which MDG 2.0.151 dev runs rely on.
- NeoForge 1.20.4, 1.20.6–26.4.1: MDG `net.neoforged.moddev` `2.0.151`, Gradle 9.3.0; toolchains Java 17 for 1.20.4, Java 21 for 1.20.6–1.21.11, Java 25 for 26.x; KFF 4.x/5.x/6.x. Metadata uses `META-INF/mods.toml` through 1.20.4 and `META-INF/neoforge.mods.toml` from 1.20.5.
- Kotlin: KGP `2.4.21` and FLK `1.14.2+kotlin.2.4.21` through 1.21.11; Fabric 26.x uses KGP `2.5.0` and FLK `1.14.4+kotlin.2.5.0`; Forge/NeoForge 26.x use KGP `2.4.21`. Mixin classes are Java, implementation is Kotlin.
- Mixin refmaps: Fabric Loom statically remaps mixins and Fabric configs do not declare a refmap; Forge builds generate `panini.refmap.json` via the Mixin annotation processor; NeoForge 1.20.1, 1.20.4, and 1.20.6–1.21.11 package a refmap (generated on 1.20.1, checked-in placeholder on 1.20.4 and 1.20.6+); NeoForge 1.20.2/1.20.3/1.20.5 (NeoGradle, Mojmap runtime) and NeoForge 26.x configs omit refmap and have no checked-in refmap JSON. `tools/verify_jars.py` validates refmap JSON whenever a config references one.

## Runtime dependency policy
- Fabric: depend on `net.fabricmc:fabric-language-kotlin` (`fabric.mod.json` depends) and include the Kotlin entrypoint via FLK. Fabric API is required only by the 1.20.5–1.21.11 Fabric modules (14 targets, the ones that import `net.fabricmc.fabric.*`); 1.18–1.20.4 and 26.x Fabric modules do not depend on it.
- Forge/NeoForge: use Java `@Mod` entrypoint; either KotlinForForge (`modLoader="kotlinforforge"`) or JarJar `kotlin-stdlib` with `META-INF/jarjar/metadata.json` referencing the nested stdlib jar. Forge 1.18–1.20.4 and NeoForge 1.20.1 use JarJar stdlib; Forge 1.20.6–26.3 and NeoForge 1.20.2+ use KFF; Forge 26.4/26.4.1 use bundled JarJar stdlib with `javafml`.
