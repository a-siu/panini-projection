# Shared contracts — Panini Projection mod

## Package layout
- `common/kotlin/dev/panini/math/PaniniMath.kt` — pure Kotlin/JVM math, no Minecraft imports.
- `common/kotlin/dev/panini/PaniniSettings.kt` — config defaults (`d = 1.0`, `enabled = true`).
- Each version module under `versions/<mc>-<loader>/` holds loader entrypoints, Java mixins,
  resources/metadata, and `build.gradle.kts` + `settings.gradle.kts` + `gradle.properties`.
- Shared common sources are wired in via `sourceSets.main` `srcDir(...)` relative paths.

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
}
```
Note: in shader the y convention must match tick; caller handles UV flip.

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
- Fabric (26.x): Loom `1.20.2`, Gradle 9.9.4, Java 25 (verify plugin id & unobfuscated mappings).
- Quilt: ship the Fabric jar; no separate Quilt module (Fabric mod compatibility via Quilt Loader).
- Forge 1.18.2–1.20.4: ForgeGradle `6.0.54`, Gradle 8.14.4, Java 17.
- Forge 1.20.6–1.21.11: ForgeGradle `7.0.42`, Gradle 9.3.0, Java 21 (plus renamer 1.1.8).
- NeoForge 1.20.1: MDG `net.neoforged.moddev.legacyforge` `2.0.151`, Gradle 8.14.5, Java 17, artifact `net.neoforged:forge:1.20.1-47.1.106`.
- NeoForge 1.20.2–1.21.11: MDG `net.neoforged.moddev` `2.0.151`, Gradle 9.3.0, Java 17 for 1.20.2–1.20.4, Java 21 for 1.20.6+.
- Kotlin: KGP `2.4.21`; Fabric Language Kotlin `1.14.2+kotlin.2.4.21`; Java mixin classes, Kotlin implementation.

## Runtime dependency policy
- Fabric: depend on `net.fabricmc:fabric-language-kotlin` (`fabric.mod.json` depends) and include the Kotlin entrypoint via FLK.
- Forge/NeoForge: use Java `@Mod` entrypoint; either KotlinForForge (`modLoader="kotlinforforge"`) or JarJar `kotlin-stdlib`. Prefer KFF 4.x/5.x/6.x where verified; otherwise JarJar stdlib.
