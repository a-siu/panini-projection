# Build Toolchain Research: Kotlin Panini Mod for Minecraft 1.18–26.4.1

**Status:** verified against official docs, Maven metadata, and official MDK/template repositories on 2026-12-24/25. Items marked **[UNVERIFIED]** are inferences or not directly exercised by a build.

**Scope:** minimal reliable Gradle architecture for Kotlin mod jars across Fabric, Quilt, Forge, and NeoForge for Minecraft 1.18 through 26.4.1. The research was originally written for 1.18–1.21.11; the current implementation extends the matrix through 26.4.1 (26.x: Java 25, Fabric Loom 1.20.2 + Gradle 9.9.4, ForgeGradle 7 + Gradle 9.3.0, MDG 2.0.151; NeoForge 1.20.2/1.20.3/1.20.5 use NeoGradle userdev 7.1.39 because those Maven artifacts lack `neoforge-moddev-bundle` metadata; see `README.md` and `docs/contracts.md`). The implementation now exists as `versions/<mc>-<loader>/` projects; this document remains the research snapshot.

> **Implementation update (2026-12-25):** all 91 target directories and the matching CI matrix exist. The research notes below retain their original 2026-12-24 verification status; current target choices (ForgeGradle 6 on 1.18–1.20.4, Fabric Loom 1.12.7/1.14.3/1.20.2 bands, KFF/JarJar choices) are documented in `docs/contracts.md` and enforced by `.github/workflows/build.yml`. CI tooling uses Gradle 8.14.5 where this research records 8.14.4 for FG6.

---

## 1. Executive recommendation

**Use independent per-version Gradle builds with shared source directories.** Do not use Stonecutter, Architectury Loom, or MultiLoader as the primary architecture for this matrix.

Why:

- Minecraft 1.18–1.20.4 needs **Java 17 bytecode**; 1.20.5+ needs **Java 21**.
- Forge 1.18.2–1.20.4 needs **ForgeGradle 6** (Gradle 8.x); Forge 1.20.6+ needs **ForgeGradle 7** (Gradle 9.3+).
- Fabric 1.18–1.20.4 can use **Loom 1.12.7** (Gradle 8.14, Java 21 daemon); Fabric 1.21.x uses **Loom 1.14.3** (Gradle 9.2+, Java 21 daemon).
- NeoForge 1.20.1 uses **ModDevGradle legacyforge**; NeoForge 1.20.2, 1.20.3, and 1.20.5 use **NeoGradle userdev 7.1.39** (their Maven artifacts lack `neoforge-moddev-bundle` Gradle metadata); NeoForge 1.20.4 and 1.20.6+ use **ModDevGradle 2.0.151**.
- A single Gradle root cannot cleanly run ForgeGradle 6 (Gradle 8.x) and ForgeGradle 7/Loom 1.14 (Gradle 9.x) at once. Independent builds let each loader/version pin its exact Gradle, plugin, and Java toolchain.
- Kotlin is supported by all four loader toolchains, but **Mixin annotation processing is Java-only in practice**. Keep Mixin classes in Java and Kotlin for math/logic.

Recommended bands:

| Band | Minecraft | Java bytecode | Gradle | Fabric Loom | Forge | NeoForge |
|---|---|---|---|---|---|---|
| A | 1.18.2–1.20.4 | 17 | 8.14.4/8.14.5 | 1.12.7 | ForgeGradle 6.0.54 | MDG legacyforge 2.0.151 (1.20.1); NeoGradle userdev 7.1.39 (1.20.2/1.20.3); MDG 2.0.151 (1.20.4) |
| B | 1.20.5–1.21.11 | 21 | 9.2.1/9.3.0 | 1.14.3 | ForgeGradle 7.0.42 | NeoGradle userdev 7.1.39 (1.20.5); MDG 2.0.151 (1.20.6–1.21.11) |

---

## 2. Version matrix

### 2.1 Gradle and plugin versions

| Component | Version | Requirements / notes | Source |
|---|---|---|---|
| Gradle (Band A) | **8.14.4** for FG6; **8.14.5** for Loom/MDG | FG6 6.0.54 changelog verifies Gradle 8.14.4; NeoForge MDK 1.20.1 uses 8.14.5. Loom 1.12.7 supports Gradle 8.14. | [FG6 changelog](https://github.com/MinecraftForge/ForgeGradle/blob/6.0/changelog.txt), [MDK 1.20.1 wrapper](https://github.com/NeoForgeMDKs/MDK-1.20.1-ModDevGradle/blob/main/gradle/wrapper/gradle-wrapper.properties) |
| Gradle (Band B) | **9.2.1** for NeoForge MDK; **9.3.0** for FG7/Loom | FG7 7.0.42 requires Gradle 9.3.0 minimum; Loom 1.14.3 requires Gradle 9.2+; NeoForge MDK 1.21.1 uses 9.2.1. | [FG7 changelog](https://github.com/MinecraftForge/ForgeGradle/blob/7.0/changelog.txt), [Loom 1.14.3 release](https://github.com/FabricMC/fabric-loom/releases/tag/1.14.3), [MDK 1.21.1 wrapper](https://github.com/NeoForgeMDKs/MDK-1.21.1-ModDevGradle/blob/main/gradle/wrapper/gradle-wrapper.properties) |
| Fabric Loom (Band A) | **1.12.7** | Last Loom supporting Gradle 8.x; requires Java 21 daemon; supports MC 1.18–1.21.11. Plugin id `fabric-loom` (legacy id). | [Loom 1.12.7 release](https://github.com/FabricMC/fabric-loom/releases/tag/1.12.7), [Maven metadata](https://maven.fabricmc.net/net/fabricmc/fabric-loom/maven-metadata.xml) |
| Fabric Loom (Band B) | **1.14.3** | Requires Gradle 9.2+, Java 21 daemon. For obfuscated MC use plugin id `net.fabricmc.fabric-loom-remap`; `fabric-loom` remains a compatibility alias. | [Loom 1.14.3 release](https://github.com/FabricMC/fabric-loom/releases/tag/1.14.3), [Loom 1.14 release notes](https://github.com/FabricMC/fabric-loom/releases/tag/1.14), [Maven metadata](https://maven.fabricmc.net/net/fabricmc/fabric-loom-remap/maven-metadata.xml) |
| Fabric Loom (latest) | 1.20.2 | Requires Gradle 9.9 and Java 25; not needed for 1.18–1.21.11, used for the repo's 26.x targets. | [Loom 1.20.2 release](https://github.com/FabricMC/fabric-loom/releases/tag/1.20.2) |
| ForgeGradle 6 | **6.0.54** | Plugin id `net.minecraftforge.gradle`; requires Gradle 8.1.1+; supports Forge 1.18.2–1.20.4 (repo targets use it for 1.18–1.20.4). | [FG6 docs](https://docs.minecraftforge.net/en/fg-6.x/), [FG6 metadata](https://maven.minecraftforge.net/net/minecraftforge/gradle/ForgeGradle/maven-metadata.xml) |
| ForgeGradle 7 | **7.0.42** | Plugin id `net.minecraftforge.gradle`; requires Gradle 9.3.0+; supports Forge 1.20.6+ (and 1.18.2/1.20.1 via MDKExamples). | [FG7 docs](https://docs.minecraftforge.net/en/fg-7.x/), [FG7 metadata](https://maven.minecraftforge.net/net/minecraftforge/forgegradle/maven-metadata.xml) |
| Forge Renamer | **1.1.8** | Required with FG7 on Forge versions using SRG at runtime (1.18.2, 1.20.1). Plugin id `net.minecraftforge.renamer`. | [Renamer metadata](https://maven.minecraftforge.net/net/minecraftforge/renamer/maven-metadata.xml), [MDK 1.20.1 build.gradle](https://github.com/MinecraftForge/MDK-1.20.1/blob/main/build.gradle) |
| NeoForge ModDevGradle | **2.0.151** | Plugin id `net.neoforged.moddev`; Gradle 8.8+ compatible; MDKs use 8.14.5 (1.20.1) and 9.2.1 (1.20.4/1.21.1). | [MDG README](https://github.com/neoforged/ModDevGradle/blob/main/README.md), [MDG metadata](https://maven.neoforged.net/releases/net/neoforged/moddev/maven-metadata.xml) |
| NeoForge ModDevGradle legacyforge | **2.0.151** | Plugin id `net.neoforged.moddev.legacyforge`; Forge up to 1.20.1 and NeoForge 1.20.1. | [MDG LEGACY.md](https://github.com/neoforged/ModDevGradle/blob/main/LEGACY.md), [legacyforge metadata](https://maven.neoforged.net/releases/net/neoforged/moddev/legacyforge/maven-metadata.xml) |
| NeoGradle (alternative) | **7.1.39** | Plugin id `net.neoforged.gradle.userdev`; MDK 1.21.1 uses 7.1.38; MDG is the recommended path, but the repo uses NeoGradle 7.1.39 for NeoForge 1.20.2, 1.20.3, and 1.20.5 because those Maven artifacts lack `neoforge-moddev-bundle` Gradle metadata. | [NeoGradle metadata](https://maven.neoforged.net/releases/net/neoforged/gradle/userdev/maven-metadata.xml), [MDK 1.21.1 NeoGradle](https://github.com/NeoForgeMDKs/MDK-1.21.1-NeoGradle) |
| Kotlin Gradle plugin | **2.4.21** | Supports Gradle 7.6.3–9.7.0; works with Gradle 8.14.x and 9.2/9.3. | [Kotlin Gradle plugin compatibility](https://kotlinlang.org/docs/gradle-configure-project.html#apply-the-plugin) |
| Foojay toolchain resolver | **1.0.0** | Plugin id `org.gradle.toolchains.foojay-resolver-convention`; enables JDK auto-provisioning. | [Gradle toolchains docs](https://docs.gradle.org/current/userguide/toolchains.html), [Foojay plugin](https://plugins.gradle.org/plugin/org.gradle.toolchains.foojay-resolver-convention) |
| MixinGradle (FG6) | **0.7.38** | Plugin id `org.spongepowered.mixin`; used by FG6 MDK. | [MixinGradle metadata](https://repo.spongepowered.org/repository/maven-public/org/spongepowered/mixin/maven-metadata.xml), [MDK 1.20.1 build.gradle](https://github.com/MinecraftForge/MDK-1.20.1/blob/main/build.gradle) |
| Mixin annotation processor | **0.8.5** (FG6/MDG legacyforge), **0.8.7** (FG7) | Coordinate `org.spongepowered:mixin:<version>:processor`. | [MDG legacyforge docs](https://github.com/neoforged/ModDevGradle/blob/main/LEGACY.md), [FG7 Kotlin example](https://github.com/MinecraftForge/MDKExamples/tree/main/mixins-only/fg7-kotlin) |

### 2.2 Minecraft / loader versions

| MC | Java | Fabric Loader | Fabric API | Yarn | Forge | NeoForge |
|---|---|---|---|---|---|---|
| 1.18.2 | 17 | 0.20.1 | 0.77.0+1.18.2 | 1.18.2+build.4 | 40.3.12 | — |
| 1.19.2 | 17 | 0.20.1 | 0.77.0+1.19.2 | 1.19.2+build.28 | 43.5.2 | — |
| 1.19.4 | 17 | 0.20.1 | 0.77.0+1.19.4 | 1.19.4+build.3 | 45.4.5 | — |
| 1.20.1 | 17 | 0.20.1 | 0.92.6+1.20.1 | 1.20.1+build.10 | 47.4.32 | 1.20.1-47.1.106 (`net.neoforged:forge`) |
| 1.20.2 | 17 | 0.20.1 | 0.92.6+1.20.2 | 1.20.2+build.4 | 48.1.0 | 20.2.93 |
| 1.20.4 | 17 | 0.20.1 | 0.92.6+1.20.4 | 1.20.4+build.3 | 49.2.13 | 20.4.253 |
| 1.20.6 | 21 | 0.20.1 | 0.100.8+1.20.6 | 1.20.6+build.3 | 50.1.0 | 20.6.144 |
| 1.21.1 | 21 | 0.20.1 | 0.116.14+1.21.1 | 1.21.1+build.3 | 52.1.0 | 21.1.268 |
| 1.21.4 | 21 | 0.20.1 | 0.119.4+1.21.4 | 1.21.4+build.8 | 54.1.0 | 21.4.161 |
| 1.21.5 | 21 | 0.20.1 | 0.119.5+1.21.5 | 1.21.5+build.1 | 55.1.0 | 21.5.101 |
| 1.21.8 | 21 | 0.20.1 | 0.116.6+1.21.8 | 1.21.8+build.1 | 58.1.0 | 21.8.57 |
| 1.21.10 | 21 | 0.20.1 | 0.116.7+1.21.10 | 1.21.10+build.1 | 60.1.0 | 21.10.64 |
| 1.21.11 | 21 | 0.20.1 | 0.116.8+1.21.11 | 1.21.11+build.2 | 61.1.5 | 21.11.48 |

Sources: [Fabric loader meta](https://meta.fabricmc.net/v2/versions/loader/1.18.2), [Fabric API metadata](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml), [Yarn metadata](https://maven.fabricmc.net/net/fabricmc/yarn/maven-metadata.xml), [Forge promotions](https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json), [NeoForge metadata](https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml), [NeoForge 1.20.1 metadata](https://maven.neoforged.net/releases/net/neoforged/forge/maven-metadata.xml).

**Mappings:** Use `officialMojangMappings()` for Fabric on all versions. It avoids Yarn/Mojmap divergence with Forge/NeoForge and lets shared Kotlin code compile against the same names. Yarn remains valid but is not recommended for this multi-loader codebase. Loom docs: [Migrating mappings](https://docs.fabricmc.net/develop/porting/mappings/loom).

**Java requirement:** MC 1.18–1.20.4 = Java 17; MC 1.20.5+ = Java 21. Use Gradle toolchains to compile to the correct bytecode while running Gradle on Java 21.

---

## 3. Multi-version strategy comparison

### 3.1 Independent per-version Gradle builds with shared source dirs — **recommended**

Each `versions/<mc>-<loader>/` is its own Gradle build with its own wrapper, `settings.gradle.kts`, `build.gradle.kts`, and `gradle.properties`. Shared Kotlin/Java/resources live in `common/` and are added to each build's `main` source set.

**Pros**
- Exact Gradle/plugin/Java combination per loader and MC version.
- No Stonecutter/Architectury plugin compatibility risk.
- Kotlin works normally; no custom preprocessor.
- CI can build each target independently and cache wrappers.
- Easy to drop a loader/version that breaks.

**Cons**
- More wrapper files and duplicated build config.
- Version-specific API differences still need adapter code or per-version source overlays.

### 3.2 Stonecutter

- Supports Kotlin file handlers (`kt`, `kts`) and versioned comments; multi-loader support exists via split projects.
- Current Stonecutter 0.10 requires **Java 25 and Gradle 9.7**; 0.8 requires Gradle 9.0; 0.7.x is the Gradle 8.x line.
- It cannot span ForgeGradle 6 (Gradle 8.x) and ForgeGradle 7/Loom 1.14 (Gradle 9.x) in one root. Using 0.10 would force Java 25/Gradle 9.7 and exclude FG6.
- **Verdict:** good for same-loader multi-version (e.g. Fabric 1.18–1.21 on one Loom/Gradle), not recommended for this full matrix.

Sources: [Stonecutter docs](https://stonecutter.kikugie.dev/), [Stonecutter 0.10 release](https://github.com/kikugie/stonecutter/releases/tag/0.10), [Stonecutter 0.7.11 release](https://github.com/kikugie/stonecutter/releases/tag/0.7.11).

### 3.3 Architectury Loom

- Plugin id `dev.architectury.loom`; latest metadata 1.17.495.
- Docs state it supports Fabric, Forge, and NeoForge, requires Gradle 8.1+ and Java 17+, and is experimental with limited IDE support.
- Kotlin is not officially documented as a first-class path; the template/API ecosystem is Java-centric.
- **Verdict:** not recommended as the minimal reliable Kotlin path. It may reduce per-loader Gradle config but adds an experimental abstraction layer.

Sources: [Architectury Loom docs](https://docs.architectury.dev/loom/), [Architectury Loom metadata](https://maven.architectury.dev/dev/architectury/architectury-loom/maven-metadata.xml).

### 3.4 MultiLoader template

- `jaredlll08/MultiLoader-Template` demonstrates a common source set with Forge + Fabric; README says no third-party libraries and gives Java 16-era instructions.
- Kotlin is not supported out of the box; NeoForge/1.21 branch coverage is not documented as a single maintained matrix.
- **Verdict:** useful reference for common-source wiring, not a reliable Kotlin 1.18–1.21 multi-loader build.

Sources: [MultiLoader-Template](https://github.com/jaredlll08/MultiLoader-Template).

---

## 4. Recommended directory layout

```text
mc-panini/
├── common/
│   ├── kotlin/com/example/panini/
│   │   ├── PaniniProjection.kt        # pure math, no MC imports
│   │   └── PaniniConfig.kt
│   ├── java/com/example/panini/mixin/
│   │   └── GameRendererMixin.java     # Java Mixin glue
│   ├── resources/
│   │   └── panini.mixins.json
│   └── test/kotlin/com/example/panini/
│       └── PaniniProjectionTest.kt
├── versions/
│   ├── 1.18.2-fabric/
│   │   ├── settings.gradle.kts
│   │   ├── build.gradle.kts
│   │   ├── gradle.properties
│   │   ├── gradle/wrapper/...
│   │   └── src/main/
│   │       ├── kotlin/com/example/panini/fabric/PaniniFabric.kt
│   │       └── resources/fabric.mod.json
│   ├── 1.18.2-forge/
│   │   ├── settings.gradle.kts
│   │   ├── build.gradle.kts
│   │   ├── gradle.properties
│   │   ├── gradle/wrapper/...
│   │   └── src/main/
│   │       ├── java/com/example/panini/forge/PaniniForge.java
│   │       └── resources/META-INF/mods.toml
│   ├── 1.20.1-fabric/
│   ├── 1.20.1-forge/
│   ├── 1.20.1-neoforge/
│   ├── 1.21.1-fabric/
│   ├── 1.21.1-neoforge/
│   ├── 1.21.11-fabric/
│   └── 1.21.11-neoforge/
└── scripts/
    └── build-all.sh
```

Shared source wiring in every `build.gradle.kts`:

```kotlin
sourceSets {
    main {
        kotlin.srcDir(rootProject.file("../../common/kotlin"))
        java.srcDir(rootProject.file("../../common/java"))
        resources.srcDir(rootProject.file("../../common/resources"))
    }
    test {
        kotlin.srcDir(rootProject.file("../../common/test/kotlin"))
    }
}
```

If a version needs a different implementation of a shared class, put the override in that version's `src/main/kotlin` and exclude the shared file from that build. Keep `PaniniProjection.kt` free of Minecraft imports so it compiles unchanged everywhere.

> The implemented repository uses `common/kotlin/dev/panini/math/PaniniMath.kt`, `common/kotlin/dev/panini/PaniniSettings.kt`, `common/test/kotlin/dev/panini/math/PaniniMathTest.kt`, and `common/resources/assets/panini/shaders/panini.fsh`. There is no `common/java` directory: Java mixin/entrypoint classes live under each `versions/<target>/src/main/java`. The example `java.srcDir(.../common/java)` line is harmless when the directory is absent.

---

## 5. Representative `build.gradle.kts` files

### 5.1 1.18.2 Fabric

`versions/1.18.2-fabric/settings.gradle.kts`:

```kotlin
pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/")
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
rootProject.name = "panini-1.18.2-fabric"
```

`versions/1.18.2-fabric/build.gradle.kts`:

```kotlin
plugins {
    id("fabric-loom") version "1.12.7"
    kotlin("jvm") version "2.4.21"
}

val minecraftVersion = "1.18.2"
val loaderVersion = "0.20.1"
val fabricApiVersion = "0.77.0+1.18.2"
val flkVersion = "1.14.2+kotlin.2.4.21"

base { archivesName.set("panini-1.18.2-fabric") }
version = "0.1.0"
group = "com.example.panini"

repositories {
    mavenCentral()
    maven("https://maven.fabricmc.net/")
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:$loaderVersion")
    modImplementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")
    modImplementation("net.fabricmc:fabric-language-kotlin:$flkVersion")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(17))
}

kotlin {
    jvmToolchain(17)
}

loom {
    mixin {
        defaultRefmapName.set("panini.refmap.json")
    }
}

sourceSets {
    main {
        kotlin.srcDir(rootProject.file("../../common/kotlin"))
        java.srcDir(rootProject.file("../../common/java"))
        resources.srcDir(rootProject.file("../../common/resources"))
    }
    test {
        kotlin.srcDir(rootProject.file("../../common/test/kotlin"))
    }
}

tasks.test {
    useJUnitPlatform()
}
```

`fabric.mod.json` must declare `"depends": { "fabricloader": ">=0.20.1", "fabric-language-kotlin": ">=1.14.2+kotlin.2.4.21" }` and the Kotlin entrypoint. FLK is optional only if you bundle Kotlin yourself; for Fabric, depending on FLK is the reliable path.

### 5.2 1.18.2 Forge

`versions/1.18.2-forge/settings.gradle.kts`:

```kotlin
pluginManagement {
    repositories {
        maven("https://maven.minecraftforge.net/")
        maven("https://repo.spongepowered.org/repository/maven-public/")
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
rootProject.name = "panini-1.18.2-forge"
```

`versions/1.18.2-forge/build.gradle.kts`:

```kotlin
import net.minecraftforge.gradle.userdev.jarjar.JarJarProjectExtension

plugins {
    java
    kotlin("jvm") version "2.4.21"
    id("net.minecraftforge.gradle") version "6.0.54"
    id("org.spongepowered.mixin") version "0.7.38"
}

val minecraftVersion = "1.18.2"
val forgeVersion = "40.3.12"

base { archivesName.set("panini-1.18.2-forge") }
version = "0.1.0"
group = "com.example.panini"

repositories {
    mavenCentral()
    maven("https://maven.minecraftforge.net/")
    maven("https://repo.spongepowered.org/repository/maven-public/")
}

dependencies {
    "minecraft"("net.minecraftforge:forge:$minecraftVersion-$forgeVersion")
    annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.4.21")
    add("jarJar", "org.jetbrains.kotlin:kotlin-stdlib:2.4.21")
}

minecraft {
    mappings("official", minecraftVersion)
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(17))
}

kotlin {
    jvmToolchain(17)
}

mixin {
    add(sourceSets.main.get(), "panini.refmap.json")
    config("panini.mixins.json")
}

configure<JarJarProjectExtension> {
    enable()
}

tasks.named<Jar>("jar") {
    manifest {
        attributes("MixinConfigs" to "panini.mixins.json")
    }
}

sourceSets {
    main {
        kotlin.srcDir(rootProject.file("../../common/kotlin"))
        java.srcDir(rootProject.file("../../common/java"))
        resources.srcDir(rootProject.file("../../common/resources"))
    }
    test {
        kotlin.srcDir(rootProject.file("../../common/test/kotlin"))
    }
}
```

Notes:
- FG6's Kotlin DSL is not officially documented; the `configure<JarJarProjectExtension>` + `add("jarJar", ...)` form avoids accessor ambiguity. Groovy `jarJar.enable()` is the canonical documented form: [FG6 Jar-in-Jar docs](https://docs.minecraftforge.net/en/fg-6.x/dependencies/jarinjar/).
- `jarJar` produces the `-all` jar; use that artifact for distribution.
- Do **not** add KotlinForForge 3.x here: KFF 3.12.0 bundles Kotlin 1.8.21 and targets older Gradle/KGP, while FG6 requires Gradle 8.1.1+. Java `@Mod` entrypoint + Kotlin stdlib via JarJar is the reliable 1.18.2 path.

### 5.3 1.20.1 Fabric

Same as 5.1 with:

```kotlin
val minecraftVersion = "1.20.1"
val loaderVersion = "0.20.1"
val fabricApiVersion = "0.92.6+1.20.1"
val flkVersion = "1.14.2+kotlin.2.4.21"
```

Use Loom **1.12.7**, Gradle **8.14.5**, Java toolchain **17**, `officialMojangMappings()`.

### 5.4 1.20.1 Forge

Same as 5.2 with:

```kotlin
val minecraftVersion = "1.20.1"
val forgeVersion = "47.4.32"
```

Use ForgeGradle **6.0.54**, Gradle **8.14.4**, Java toolchain **17**, MixinGradle **0.7.38**, Mixin AP **0.8.5**.

KotlinForForge 4.13.0 is an alternative for 1.20.1 Forge/NeoForge:

```kotlin
repositories {
    maven("https://maven.nekoyuni.dev/") // KFF Maven; verify URL before use
}
dependencies {
    implementation("thedarkcolour:kotlinforforge:4.13.0")
}
```

KFF 4.13.0 bundles Kotlin 2.4.21 and supports Forge/NeoForge 1.19.3–1.20.4. It requires `modLoader="kotlinforforge"` and `loaderVersion="[4.10,)"` in `mods.toml`. If you use KFF, do not also JarJar `kotlin-stdlib`. The Maven repository URL for KFF is **[UNVERIFIED]** here; the coordinate and version are verified from KFF's README.

### 5.5 1.20.1 NeoForge

`versions/1.20.1-neoforge/settings.gradle.kts`:

```kotlin
pluginManagement {
    repositories {
        maven("https://maven.neoforged.net/releases/")
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
rootProject.name = "panini-1.20.1-neoforge"
```

`versions/1.20.1-neoforge/build.gradle.kts`:

```kotlin
plugins {
    java
    kotlin("jvm") version "2.4.21"
    id("net.neoforged.moddev.legacyforge") version "2.0.151"
}

val minecraftVersion = "1.20.1"
val neoForgeVersion = "1.20.1-47.1.106"

base { archivesName.set("panini-1.20.1-neoforge") }
version = "0.1.0"
group = "com.example.panini"

repositories {
    mavenCentral()
}

legacyForge {
    enable {
        this.neoForgeVersion = neoForgeVersion
    }
}

dependencies {
    annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
    implementation("thedarkcolour:kotlinforforge-neoforge:4.13.0")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(17))
}

kotlin {
    jvmToolchain(17)
}

mixin {
    add(sourceSets.main.get(), "panini.refmap.json")
    config("panini.mixins.json")
}

tasks.named<Jar>("jar") {
    manifest {
        attributes("MixinConfigs" to "panini.mixins.json")
    }
}

sourceSets {
    main {
        kotlin.srcDir(rootProject.file("../../common/kotlin"))
        java.srcDir(rootProject.file("../../common/java"))
        resources.srcDir(rootProject.file("../../common/resources"))
    }
    test {
        kotlin.srcDir(rootProject.file("../../common/test/kotlin"))
    }
}
```

Notes:
- NeoForge 1.20.1 artifact is `net.neoforged:forge:1.20.1-47.1.106`; MDG legacyforge selects it via `neoForgeVersion` (not `version`, which selects `net.minecraftforge:forge`).
- Use `META-INF/mods.toml` (not `neoforge.mods.toml`) for 1.20.1.
- KFF 4.13.0 `kotlinforforge-neoforge` provides Kotlin 2.4.21; do not bundle stdlib.
- Gradle **8.14.5**, Java toolchain **17**.

### 5.6 1.21.1 Fabric

`versions/1.21.1-fabric/settings.gradle.kts`:

```kotlin
pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/")
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
rootProject.name = "panini-1.21.1-fabric"
```

`versions/1.21.1-fabric/build.gradle.kts`:

```kotlin
plugins {
    id("net.fabricmc.fabric-loom-remap") version "1.14.3"
    kotlin("jvm") version "2.4.21"
}

val minecraftVersion = "1.21.1"
val loaderVersion = "0.20.1"
val fabricApiVersion = "0.116.14+1.21.1"
val flkVersion = "1.14.2+kotlin.2.4.21"

base { archivesName.set("panini-1.21.1-fabric") }
version = "0.1.0"
group = "com.example.panini"

repositories {
    mavenCentral()
    maven("https://maven.fabricmc.net/")
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:$loaderVersion")
    modImplementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")
    modImplementation("net.fabricmc:fabric-language-kotlin:$flkVersion")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

kotlin {
    jvmToolchain(21)
}

loom {
    mixin {
        defaultRefmapName.set("panini.refmap.json")
    }
}

sourceSets {
    main {
        kotlin.srcDir(rootProject.file("../../common/kotlin"))
        java.srcDir(rootProject.file("../../common/java"))
        resources.srcDir(rootProject.file("../../common/resources"))
    }
    test {
        kotlin.srcDir(rootProject.file("../../common/test/kotlin"))
    }
}
```

Use Gradle **9.3.0** (Loom 1.14.3 requires Gradle 9.2+). For 1.21.11, change `minecraftVersion`, `fabricApiVersion` to `0.116.8+1.21.11`, and archive name.

### 5.7 1.21.1 NeoForge

`versions/1.21.1-neoforge/settings.gradle.kts`:

```kotlin
pluginManagement {
    repositories {
        maven("https://maven.neoforged.net/releases/")
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
rootProject.name = "panini-1.21.1-neoforge"
```

`versions/1.21.1-neoforge/build.gradle.kts`:

```kotlin
plugins {
    java
    kotlin("jvm") version "2.4.21"
    id("net.neoforged.moddev") version "2.0.151"
}

val minecraftVersion = "1.21.1"
val neoForgeVersion = "21.1.268"

base { archivesName.set("panini-1.21.1-neoforge") }
version = "0.1.0"
group = "com.example.panini"

repositories {
    mavenCentral()
}

neoForge {
    version = neoForgeVersion
}

dependencies {
    annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
    implementation("thedarkcolour:kotlinforforge-neoforge:5.13.0")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

kotlin {
    jvmToolchain(21)
}

mixin {
    add(sourceSets.main.get(), "panini.refmap.json")
    config("panini.mixins.json")
}

tasks.named<Jar>("jar") {
    manifest {
        attributes("MixinConfigs" to "panini.mixins.json")
    }
}

sourceSets {
    main {
        kotlin.srcDir(rootProject.file("../../common/kotlin"))
        java.srcDir(rootProject.file("../../common/java"))
        resources.srcDir(rootProject.file("../../common/resources"))
    }
    test {
        kotlin.srcDir(rootProject.file("../../common/test/kotlin"))
    }
}
```

Notes:
- Use Gradle **9.2.1** (NeoForge MDK 1.21.1 wrapper) or 9.3.0; MDG 2.0.151 supports both. 9.2.1 is the verified MDK value.
- Use `META-INF/neoforge.mods.toml` for 1.20.5+.
- KFF 5.13.0 supports NeoForge 1.20.6–1.21.8 and bundles Kotlin 2.4.21. For NeoForge 1.21.9–1.21.11 use KFF **6.4.0** (`thedarkcolour:kotlinforforge-neoforge:6.4.0`, Kotlin 2.4.0, `loaderVersion="[6.0,)"`).
- For NeoForge 1.20.4 use the MDG normal plugin with `neoForge { version = "20.4.253" }`, Java 17, KFF 4.13.0, `META-INF/mods.toml`. For NeoForge 1.20.2/1.20.3/1.20.5 use NeoGradle userdev 7.1.39 instead: Gradle 9.3.0, Java 21 runner with a Java 17 project toolchain and `JavaSourceTransformer` (JST 2.0.11) on Java 21 for 1.20.2/1.20.3 (JST requires Java 21), Java 21 for 1.20.5. NeoForge 20.2+ runtime uses Mojmap, so those three modules omit `refmap` in `panini.mixins.json` and have no checked-in refmap JSON; NeoGradle 7.1 has no mixin plugin, so dev runs pass `--mixin.config panini.mixins.json` and production jars use the `MixinConfigs` manifest attribute.

### 5.8 1.21.11 Forge (optional)

Forge 1.21.11 uses **ForgeGradle 7.0.42**, Gradle **9.3.0**, Java toolchain **21**, Mixin AP **0.8.7**. The official `mixins-only/fg7-kotlin` example is the reference:

```kotlin
plugins {
    java
    kotlin("jvm") version "2.4.21"
    id("net.minecraftforge.gradle") version "7.0.42"
}

val minecraftVersion = "1.21.11"
val forgeVersion = "61.1.5"

repositories {
    minecraft.mavenizer(this)
    maven(fg.forgeMaven)
    maven(fg.minecraftLibsMaven)
    mavenCentral()
}

dependencies {
    implementation(minecraft.dependency("net.minecraftforge:forge:$minecraftVersion-$forgeVersion"))
    annotationProcessor("org.spongepowered:mixin:0.8.7:processor")
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.4.21")
}

minecraft {
    mappings("official", minecraftVersion)
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

kotlin {
    jvmToolchain(21)
}
```

For 1.21.10–1.21.11, KotlinForForge 6.x does **not** implement Forge support (README: "Forge support: Not yet implemented"). Use a Java `@Mod` entrypoint and bundle `kotlin-stdlib` via FG7's `net.minecraftforge.jarjar` plugin or Shadow. The `jarjar-only/fg7-kotlin` MDKExample is the reference. For 1.21.1 Forge, KFF 5.13.0 is available.

FG7's Kotlin DSL is marked experimental in MDKExamples; the Groovy MDK is canonical. The snippet above follows the official `fg7-kotlin` example; verify against the exact MDK tag before production.

---

## 6. Gradle toolchain and Foojay

Add to every `settings.gradle.kts`:

```kotlin
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
```

Then pin compile bytecode in `build.gradle.kts`:

```kotlin
java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(17)) // or 21
}
kotlin {
    jvmToolchain(17) // or 21
}
```

- Foojay auto-downloads a matching JDK from `api.foojay.io` when the requested toolchain is absent. It requires network access and a Gradle version that supports toolchain repositories (Gradle 7.6+; 8.x/9.x fine).
- Offline/air-gapped: install JDK 17 and 21 locally and set `org.gradle.java.home` in `gradle.properties` (or `JAVA_HOME`) to a JDK 21 installation; toolchains will discover local JDKs. `org.gradle.java.home` pins the Gradle daemon JDK, not the compile toolchain.
- Loom 1.11+ requires the Gradle daemon to run on **Java 21**. Compiling with a Java 17 toolchain while the daemon runs on Java 21 is supported and is the intended Band A setup.
- ForgeGradle 6 runs on Gradle 8.14.x with a Java 21 daemon and compiles with a Java 17 toolchain. ForgeGradle 7 requires Gradle 9.3+ and Java 21 toolchain for 1.20.6+.
- Gradle 9.x requires a Java 17+ daemon; Java 21 is safe for all Band B builds.

Sources: [Gradle toolchains](https://docs.gradle.org/current/userguide/toolchains.html), [Foojay resolver](https://plugins.gradle.org/plugin/org.gradle.toolchains.foojay-resolver-convention), [Loom 1.11 release](https://github.com/FabricMC/fabric-loom/releases/tag/1.11).

---

## 7. Kotlin, Mixin, and runtime dependencies

### 7.1 Mixin annotation processing with Kotlin

- Mixin's annotation processor is a **Java** annotation processor. It generates refmaps and validates `@Mixin` targets.
- Fabric Loom 1.12+ disables the legacy Mixin AP by default and uses Tiny Remapper for refmaps. Loom 1.14 removed the legacy AP path. Java Mixins work without kapt.
- ForgeGradle 6 uses MixinGradle + `annotationProcessor("org.spongepowered:mixin:0.8.5:processor")`; ForgeGradle 7 uses `annotationProcessor("org.spongepowered:mixin:0.8.7:processor")`; MDG legacyforge uses `0.8.5:processor`.
- NeoGradle userdev 7.1 has no mixin plugin. For the NeoGradle modules (NeoForge 1.20.2/1.20.3/1.20.5), dev runs pass `--mixin.config panini.mixins.json` and production jars declare `MixinConfigs` in the manifest. Because NeoForge 20.2+ runtime uses Mojmap, those configs omit `refmap` and no refmap JSON is checked in; other NeoForge MDG modules still declare generated/checked-in refmap.
- **Recommended:** write Mixin classes in **Java** (under each module's `src/main/java`; an optional shared `common/java` is also possible), keep Kotlin for math/config/entrypoints. This works identically on Fabric, Forge, and NeoForge and avoids kapt/refmap issues.
- **If Kotlin Mixins are required:** use `kapt` with the Mixin processor (Fabric issue #86 uses `kapt("net.fabricmc:sponge-mixin:0.12.4+mixin.0.8.5")`; Forge/NeoForge use `kapt("org.spongepowered:mixin:0.8.5:processor")`). Expect refmap/annotation quirks with Kotlin `@Shadow` fields, companion objects, and `@Inject` methods. This path is **[UNVERIFIED]** for Kotlin 2.4 + Loom 1.14/FG7 and should be tested per loader.
- Kapt is in maintenance mode; Kotlin 2.x K2 uses the K1 kapt implementation. Prefer Java Mixins to avoid this entirely.

Sources: [Fabric Loom Mixin docs](https://docs.fabricmc.net/develop/loom/), [Fabric issue #86](https://github.com/FabricMC/fabric-language-kotlin/issues/86), [MDG legacyforge docs](https://github.com/neoforged/ModDevGradle/blob/main/LEGACY.md), [FG7 Kotlin example](https://github.com/MinecraftForge/MDKExamples/tree/main/mixins-only/fg7-kotlin).

### 7.2 Kotlin runtime per loader

| Loader | Runtime Kotlin provider | Coordinate | Optional? |
|---|---|---|---|
| Fabric / Quilt | Fabric Language Kotlin | `net.fabricmc:fabric-language-kotlin:1.14.2+kotlin.2.4.21` | Optional only if you bundle `kotlin-stdlib` yourself; FLK is the reliable path. |
| Forge 1.19.3–1.20.4 | KotlinForForge 4 | `thedarkcolour:kotlinforforge:4.13.0` | Optional if you JarJar/Shadow stdlib; KFF provides Kotlin 2.4.21. |
| Forge 1.20.6–1.21.8 | KotlinForForge 5 | `thedarkcolour:kotlinforforge:5.13.0` | Same; KFF 5.13.0 bundles Kotlin 2.4.21. |
| Forge 1.18.2–1.19.2 | None suitable with FG6 | Bundle `org.jetbrains.kotlin:kotlin-stdlib:2.4.21` via FG6 JarJar or Shadow; Java `@Mod` entrypoint. | KFF 3.12.0 bundles Kotlin 1.8.21 and targets older Gradle; not compatible with FG6/Gradle 8. |
| Forge 1.21.9–1.21.11 | None (KFF 6 Forge not implemented per research) | Bundle `kotlin-stdlib:2.4.21` via FG7 JarJar or Shadow; Java `@Mod` entrypoint. | KFF 6.x is NeoForge-only per research; the repo currently declares KFF 6.0.0 for these Forge targets and runtime verification is pending. |
| NeoForge 1.20.1–1.20.4 | KotlinForForge 4 NeoForge | `thedarkcolour:kotlinforforge-neoforge:4.13.0` | Optional if you bundle stdlib; KFF provides Kotlin 2.4.21. |
| NeoForge 1.20.6–1.21.8 | KotlinForForge 5 NeoForge | `thedarkcolour:kotlinforforge-neoforge:5.13.0` | Same; KFF 5.13.0 bundles Kotlin 2.4.21. |
| NeoForge 1.21.9–1.21.11 | KotlinForForge 6 NeoForge | `thedarkcolour:kotlinforforge-neoforge:6.4.0` | KFF 6.4.0 bundles Kotlin 2.4.0; metadata 2.4 is compatible with KGP 2.4.21. |

KFF metadata requirements:
- KFF 4.x: `modLoader="kotlinforforge"`, `loaderVersion="[4.10,)"` in `META-INF/mods.toml` (Forge and NeoForge 1.20.1–1.20.4).
- KFF 5.x: `modLoader="kotlinforforge"`, `loaderVersion="[5.10,)"` in `META-INF/mods.toml` on Forge or `META-INF/neoforge.mods.toml` on NeoForge 1.20.5+.
- KFF 6.x: research metadata uses `loaderVersion="[6.0,)"` (Forge `mods.toml` / NeoForge `neoforge.mods.toml`); this repo's 1.21.9–1.21.11 Forge/NeoForge metadata currently keep `loaderVersion="[5.10,)"` plus a required `kotlinforforge` dependency (`[6.0,)` on Forge, `[6,)` on NeoForge), which accepts KFF 6.x but remains unverified at runtime per the research caution.

Implementation note: the repo uses FG6 JarJar-bundled `kotlin-stdlib` for Forge 1.18–1.20.4, KFF for Forge 1.20.6–26.3 (6.0.0 for 1.21.9–1.21.11, 6.4.0 for 26.1–26.3), and JarJar-bundled `kotlin-stdlib` + `META-INF/jarjar/metadata.json` with `javafml` for Forge 26.4/26.4.1. NeoForge uses KFF on 1.20.2+ and JarJar stdlib on 1.20.1. See `docs/contracts.md`.

Sources: [FLK README](https://github.com/FabricMC/fabric-language-kotlin/blob/master/README.md), [FLK metadata](https://maven.fabricmc.net/net/fabricmc/fabric-language-kotlin/maven-metadata.xml), [KFF README](https://github.com/thedarkcolour/KotlinForForge), [KFF metadata](https://maven.nekoyuni.dev/thedarkcolour/kotlinforforge/maven-metadata.xml), [KFF NeoForge metadata](https://maven.nekoyuni.dev/thedarkcolour/kotlinforforge-neoforge/maven-metadata.xml).

**Shading vs jar-in-jar:** prefer loader-native jar-in-jar (FG6 `jarJar`, FG7 `net.minecraftforge.jarjar`, MDG/NeoForge JarJar) or KFF/FLK. Shading `kotlin-stdlib` into a Forge/NeoForge jar can duplicate `kotlin.*` classes across mods; Forge's JarJar handles version negotiation better. Never bundle `kotlin-stdlib` when FLK/KFF already provides it.

---

## 8. Quilt

- Quilt Loader 0.20.0-beta.9 is listed for 1.18.2–1.21.11 in Quilt meta; Quilt Mappings exist for 1.18.2, 1.20.1, 1.21.1, 1.21.11.
- Quilt Loom plugin id is `org.quiltmc.loom`; latest metadata is 1.14.3. Quilt Loom 1.14.3 is built on the Loom 1.14 line and requires Gradle 9.2+/Java 21; it is **[UNVERIFIED]** for 1.18.2.
- **Recommendation:** build the Fabric jar and let Quilt Loader load it. Fabric API and Fabric Language Kotlin are available on Quilt. Do not add a separate Quilt build unless you need Quilt-specific metadata or mappings.
- If a Quilt-specific build is required, use `org.quiltmc.loom` 1.14.3 with Gradle 9.3.0/Java 21 for 1.21.x, and test 1.18.2 separately; do not assume Quilt Loom 1.14.3 supports 1.18.2.
- 26.x caveat: Quilt game metadata has no mappings/intermediary for 26.x and no stable 26.4/26.4.1 entry, so the repo does not claim Quilt launchability for 26.x Fabric jars.

Sources: [Quilt meta](https://meta.quiltmc.org/v3/versions/loader/1.18.2), [Quilt Loom metadata](https://maven.quiltmc.org/repository/release/org/quiltmc/quilt-loom/maven-metadata.xml).

---

## 9. Unverified / risk list

- **[UNVERIFIED]** ForgeGradle 6.0.54 on Gradle 8.14.5: changelog verifies 8.14.4; 8.14.5 is used by NeoForge MDG MDK. Use 8.14.4 for FG6 builds to stay on the verified value.
- **[UNVERIFIED]** ModDevGradle 2.0.151 on Gradle 9.3.0: MDK 1.21.1 uses 9.2.1; 9.3.0 is required by FG7 and likely works, but 9.2.1 is the verified MDG value.
- **[UNVERIFIED]** Loom 1.14.3 on Gradle 9.3.0: Loom 1.14 requires Gradle 9.2+; 9.3.0 is within the 9.x line but the release notes verify 9.2.
- **[UNVERIFIED]** Forge 1.20.2 MDK: the `MDK-1.20.2` branch returned 404; Forge 1.20.2 version is from promotions. Use FG6 6.0.54 and test.
- **[UNVERIFIED]** Forge 1.21.4/1.21.5/1.21.8/1.21.10 MDK branches were not individually fetched; FG7 7.0.42 is verified for 1.20.6, 1.21.1, and 1.21.11.
- **[UNVERIFIED]** KFF Maven repository URL (`https://maven.nekoyuni.dev/`) and KFF 6.4.0 Maven availability: KFF metadata tail showed 6.4.0; Modrinth lists 6.6.0 for newer MC. Verify the repository URL in KFF's README before use.
- **[UNVERIFIED]** Kotlin Mixins via kapt on Kotlin 2.4 + Loom 1.14/FG7: not tested; Java Mixins are the recommended path.
- **[UNVERIFIED]** Quilt Loom 1.14.3 on MC 1.18.2: not tested; use Fabric Loom 1.12.7 for 1.18.2 Quilt compatibility.
- **[UNVERIFIED]** Exact `mixin { ... }` DSL availability in MDG legacyforge/normal Kotlin DSL: MDG docs show Groovy; the `mixin` extension is provided by MDG's Mixin support, but verify the accessor in the target MDG version. If unavailable, configure the Mixin AP and refmap via `tasks.named<Jar>`/`annotationProcessor` manually.

---

## 10. Citations

**Fabric**
- https://docs.fabricmc.net/develop/getting-started/creating-a-project
- https://docs.fabricmc.net/develop/loom/
- https://docs.fabricmc.net/develop/loom/fabric-api
- https://docs.fabricmc.net/develop/porting/mappings/loom
- https://maven.fabricmc.net/net/fabricmc/fabric-loom/maven-metadata.xml
- https://maven.fabricmc.net/net/fabricmc/fabric-loom-remap/maven-metadata.xml
- https://maven.fabricmc.net/fabric-loom/fabric-loom.gradle.plugin/maven-metadata.xml
- https://maven.fabricmc.net/net/fabricmc/fabric-loader/maven-metadata.xml
- https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml
- https://maven.fabricmc.net/net/fabricmc/yarn/maven-metadata.xml
- https://maven.fabricmc.net/net/fabricmc/fabric-language-kotlin/maven-metadata.xml
- https://maven.fabricmc.net/net/fabricmc/sponge-mixin/maven-metadata.xml
- https://meta.fabricmc.net/v2/versions/loader/1.18.2
- https://meta.fabricmc.net/v2/versions/loader/1.20.1
- https://meta.fabricmc.net/v2/versions/loader/1.21.1
- https://meta.fabricmc.net/v2/versions/loader/1.21.11
- https://github.com/FabricMC/fabric-loom/releases/tag/1.11
- https://github.com/FabricMC/fabric-loom/releases/tag/1.12.7
- https://github.com/FabricMC/fabric-loom/releases/tag/1.14
- https://github.com/FabricMC/fabric-loom/releases/tag/1.14.3
- https://github.com/FabricMC/fabric-loom/releases/tag/1.20.2
- https://github.com/FabricMC/fabric-example-mod
- https://github.com/FabricMC/fabric-language-kotlin
- https://github.com/FabricMC/fabric-language-kotlin/blob/master/README.md
- https://github.com/FabricMC/fabric-language-kotlin/issues/86

**Forge**
- https://docs.minecraftforge.net/en/fg-6.x/
- https://docs.minecraftforge.net/en/fg-6.x/dependencies/jarinjar/
- https://docs.minecraftforge.net/en/fg-6.x/porting/5.x_to_6.0
- https://docs.minecraftforge.net/en/fg-7.x/
- https://docs.minecraftforge.net/en/fg-7.x/dependencies/
- https://docs.minecraftforge.net/en/fg-7.x/configuration/
- https://docs.minecraftforge.net/en/latest/legacy
- https://maven.minecraftforge.net/net/minecraftforge/gradle/ForgeGradle/maven-metadata.xml
- https://maven.minecraftforge.net/net/minecraftforge/forgegradle/maven-metadata.xml
- https://maven.minecraftforge.net/net/minecraftforge/renamer/maven-metadata.xml
- https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml
- https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json
- https://github.com/MinecraftForge/ForgeGradle/blob/6.0/changelog.txt
- https://github.com/MinecraftForge/ForgeGradle/blob/7.0/changelog.txt
- https://github.com/MinecraftForge/MDK-1.18.2
- https://github.com/MinecraftForge/MDK-1.20.1
- https://github.com/MinecraftForge/MDK-1.20.4
- https://github.com/MinecraftForge/MDK-1.20.x
- https://github.com/MinecraftForge/MDK-1.21.1
- https://github.com/MinecraftForge/MDK-1.21.11
- https://github.com/MinecraftForge/MDKExamples
- https://github.com/MinecraftForge/MDKExamples/tree/main/mixins-only/fg7-kotlin
- https://github.com/MinecraftForge/MDKExamples/tree/main/jarjar-only/fg7-kotlin
- https://repo.spongepowered.org/repository/maven-public/org/spongepowered/mixin/maven-metadata.xml

**NeoForge**
- https://docs.neoforged.net/docs/gettingstarted/
- https://docs.neoforged.net/docs/1.21.1/gettingstarted/
- https://github.com/neoforged/ModDevGradle
- https://github.com/neoforged/ModDevGradle/blob/main/README.md
- https://github.com/neoforged/ModDevGradle/blob/main/LEGACY.md
- https://maven.neoforged.net/releases/net/neoforged/moddev/maven-metadata.xml
- https://maven.neoforged.net/releases/net/neoforged/moddev/legacyforge/maven-metadata.xml
- https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml
- https://maven.neoforged.net/releases/net/neoforged/forge/maven-metadata.xml
- https://maven.neoforged.net/releases/net/neoforged/gradle/userdev/maven-metadata.xml
- https://github.com/NeoForgeMDKs/MDK-1.20.1-ModDevGradle
- https://github.com/NeoForgeMDKs/MDK-1.20.4-ModDevGradle
- https://github.com/NeoForgeMDKs/MDK-1.20.6-ModDevGradle
- https://github.com/NeoForgeMDKs/MDK-1.21.1-ModDevGradle
- https://github.com/NeoForgeMDKs/MDK-1.21.11-ModDevGradle
- https://github.com/NeoForgeMDKs/MDK-1.21.1-NeoGradle

**Kotlin / Gradle / Mixin / Quilt**
- https://kotlinlang.org/docs/gradle-configure-project.html
- https://docs.gradle.org/current/userguide/toolchains.html
- https://plugins.gradle.org/plugin/org.gradle.toolchains.foojay-resolver-convention
- https://github.com/thedarkcolour/KotlinForForge
- https://maven.nekoyuni.dev/thedarkcolour/kotlinforforge/maven-metadata.xml
- https://maven.nekoyuni.dev/thedarkcolour/kotlinforforge-neoforge/maven-metadata.xml
- https://stonecutter.kikugie.dev/
- https://github.com/kikugie/stonecutter/releases/tag/0.10
- https://github.com/kikugie/stonecutter/releases/tag/0.7.11
- https://docs.architectury.dev/loom/
- https://maven.architectury.dev/dev/architectury/architectury-loom/maven-metadata.xml
- https://github.com/jaredlll08/MultiLoader-Template
- https://meta.quiltmc.org/v3/versions/loader/1.18.2
- https://maven.quiltmc.org/repository/release/org/quiltmc/quilt-loom/maven-metadata.xml
