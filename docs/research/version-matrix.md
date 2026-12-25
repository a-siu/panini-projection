# Minecraft × mod loader support matrix (1.18 → 26.4.1)

Metadata fetched live with `curl` on **2026-12-24**. Only final releases are included (snapshots/pre-releases excluded). Mojang's manifest reports `latest.release = 26.4.1` and exactly **34 releases** from 1.18 onward; Fabric's stable game list contains all 34.

## Matrix

Abbreviations: **Fl** = Fabric loader `net.fabricmc:fabric-loader` (always `0.20.1` below); **Yarn** = `net.fabricmc:yarn:<value>`; **API** = `net.fabricmc.fabric-api:fabric-api:<value>`. Forge values are suffixes of `net.minecraftforge:forge:<MC>-<suffix>`. NeoForge values are versions of `net.neoforged:neoforge`. “Fabric jar OK” under Quilt means Quilt loader provides `fabricloader` and accepts Fabric `fabric.mod.json` mods (see Quilt notes).

| MC | Java | Fabric (Fl; Yarn; API) | Quilt | Forge (`<MC>-<build>`) | NeoForge |
|---|---|---|---|---|---|
| 1.18 | 17 | 0.20.1; 1.18+build.1; 0.44.0+1.18 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 38.0.0–38.0.17 | none |
| 1.18.1 | 17 | 0.20.1; 1.18.1+build.22; 0.46.6+1.18 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 39.0.0–39.1.2 | none |
| 1.18.2 | 17 | 0.20.1; 1.18.2+build.4; 0.77.0+1.18.2 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 40.0.0–40.3.12 | none |
| 1.19 | 17 | 0.20.1; 1.19+build.4; 0.58.0+1.19 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 41.0.1–41.1.0 | none |
| 1.19.1 | 17 | 0.20.1; 1.19.1+build.6; 0.58.5+1.19.1 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 42.0.0–42.0.9 | none |
| 1.19.2 | 17 | 0.20.1; 1.19.2+build.28; 0.77.0+1.19.2 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 43.0.0–43.5.2 | none |
| 1.19.3 | 17 | 0.20.1; 1.19.3+build.5; 0.76.1+1.19.3 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 44.0.0–44.1.23 | none |
| 1.19.4 | 17 | 0.20.1; 1.19.4+build.2; 0.87.2+1.19.4 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 45.0.0–45.4.5 | none |
| 1.20 | 17 | 0.20.1; 1.20+build.1; 0.83.0+1.20 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 46.0.1–46.0.14 | none |
| 1.20.1 | 17 | 0.20.1; 1.20.1+build.10; 0.92.13+1.20.1 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 47.0.0–47.4.32 | legacy `net.neoforged:forge` 1.20.1-47.1.7 – 1.20.1-47.1.106 (Fork; no `neoforge` artifact) |
| 1.20.2 | 17 | 0.20.1; 1.20.2+build.4; 0.91.6+1.20.2 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 48.0.0–48.1.0 | 20.2.3-beta – 20.2.93 (stable 20.2.86, 20.2.88–20.2.93; 20.2.87 absent) |
| 1.20.3 | 17 | 0.20.1; 1.20.3+build.1; 0.91.1+1.20.3 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 49.0.1–49.0.2 | 20.3.1-beta – 20.3.8-beta (beta only) |
| 1.20.4 | 17 | 0.20.1; 1.20.4+build.3; 0.97.3+1.20.4 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 49.0.3–49.2.13 | 20.4.0-beta – 20.4.253 (stable 20.4.167–20.4.253; 84 stable) |
| 1.20.5 | 21 | 0.20.1; 1.20.5+build.1; 0.97.8+1.20.5 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | **none** | 20.5.0-beta – 20.5.21-beta (beta only) |
| 1.20.6 | 21 | 0.20.1; 1.20.6+build.3; 0.100.8+1.20.6 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 50.0.0–50.2.17 | 20.6.115–20.6.144 stable (26 stable; earlier beta) |
| 1.21 | 21 | 0.20.1; 1.21+build.9; 0.102.0+1.21 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 51.0.0–51.0.33 | 21.0.143–21.0.167 stable (23 stable; earlier beta) |
| 1.21.1 | 21 | 0.20.1; 1.21.1+build.3; 0.116.19+1.21.1 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 52.0.0–52.1.22 | 21.1.1–21.1.268 (263, all stable) |
| 1.21.2 | 21 | 0.20.1; 1.21.2+build.1; 0.106.1+1.21.2 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | **none** | 21.2.0-beta – 21.2.1-beta (beta only) |
| 1.21.3 | 21 | 0.20.1; 1.21.3+build.2; 0.114.1+1.21.3 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 53.0.0–53.1.16 | 21.3.56–21.3.100 stable (43 stable; earlier beta) |
| 1.21.4 | 21 | 0.20.1; 1.21.4+build.8; 0.119.4+1.21.4 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 54.0.0–54.1.22 | 21.4.121–21.4.161 stable (39 stable; earlier beta) |
| 1.21.5 | 21 | 0.20.1; 1.21.5+build.1; 0.128.2+1.21.5 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 55.0.0–55.1.18 | 21.5.74–21.5.101 stable (26 stable; earlier beta) |
| 1.21.6 | 21 | 0.20.1; 1.21.6+build.1; 0.128.2+1.21.6 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 56.0.0–56.0.9 | 21.6.0-beta – 21.6.20-beta (beta only) |
| 1.21.7 | 21 | 0.20.1; 1.21.7+build.8; 0.129.0+1.21.7 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 57.0.0–57.0.3 | 21.7.0-beta – 21.7.25-beta (beta only) |
| 1.21.8 | 21 | 0.20.1; 1.21.8+build.1; 0.136.1+1.21.8 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 58.0.0–58.1.26 | 21.8.9–21.8.57 stable (47 stable; earlier beta) |
| 1.21.9 | 21 | 0.20.1; 1.21.9+build.1; 0.134.1+1.21.9 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 59.0.0–59.0.5 | 21.9.0-beta – 21.9.16-beta (beta only) |
| 1.21.10 | 21 | 0.20.1; 1.21.10+build.3; 0.138.4+1.21.10 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 60.0.0–60.1.18 | 21.10.63–21.10.64 stable (2 stable; earlier beta) |
| 1.21.11 | 21 | 0.20.1; 1.21.11+build.6; 0.141.7+1.21.11 | Yes (loader 0.20.0-beta.9; mappings OK; Fabric jar OK) | 61.0.0–61.2.6 | 21.11.42, 21.11.44, 21.11.45, 21.11.48 stable (4 stable; earlier beta) |
| 26.1 | 25 | 0.20.1; **no Yarn**; 0.145.1+26.1 | Partial (loader 0.20.0-beta.9; game stable; mappings null) | 62.0.0–62.0.9 | 26.1.0.0-alpha.1+snapshot-1 – 26.1.0.19-beta (beta only) |
| 26.1.1 | 25 | 0.20.1; **no Yarn**; 0.145.4+26.1.1 | Partial (loader 0.20.0-beta.9; game stable; mappings null) | 63.0.0–63.0.2 | 26.1.1.0-beta – 26.1.1.15-beta (beta only) |
| 26.1.2 | 25 | 0.20.1; **no Yarn**; 0.155.5+26.1.2 | Partial (loader 0.20.0-beta.9; game stable; mappings null) | 64.0.0–64.1.8 | 26.1.2.71–26.1.2.130 stable (58 stable; earlier beta) |
| 26.2 | 25 | 0.20.1; **no Yarn**; 0.161.2+26.2 | Partial (loader 0.20.0-beta.9; game stable; mappings null) | 65.0.0–65.1.10 | 26.2.0.57–26.2.0.95 stable (37 stable; earlier beta) |
| 26.3 | 25 | 0.20.1; **no Yarn**; 0.170.0+26.3 | Partial (loader 0.20.0-beta.9; game stable; mappings null) | 66.0.0–66.1.13 | 26.3.0.76–26.3.0.119 (41 stable; earlier beta) |
| 26.4 | 25 | 0.20.1; **no Yarn**; 0.169.4+26.4 | No stable game entry (loader endpoint only; mappings null) | 67.0.0–67.0.8 | 26.4.0.0-beta – 26.4.0.34-beta (beta only) |
| 26.4.1 | 25 | 0.20.1; **no Yarn**; 0.170.1+26.4.1 | No stable game entry (loader endpoint only; mappings null) | 68.0.0–68.0.2 | 26.4.1.0-beta – 26.4.1.5-beta (beta only; metadata latest) |

## Key findings and gaps

- **Java cutoff:** Mojang per-version JSONs report `javaVersion.majorVersion = 17` for 1.18 through **1.20.4**, then **21** starting exactly at **1.20.5** through **1.21.11**. Starting at **26.1**, the requirement is **25** (`java-runtime-epsilon`). Verified per-version JSONs: `https://piston-meta.mojang.com/v1/packages/3a2363d905815b524c8853f60d7b38cb264309c6/1.20.4.json` (17); `https://piston-meta.mojang.com/v1/packages/c97aaef69318304215368fb33bc997d1c699df8c/1.20.5.json` (21); `https://piston-meta.mojang.com/v1/packages/4607379d733dc2fdf463c113091332f5549dde54/26.1.json` (25); `https://piston-meta.mojang.com/v1/packages/2e78ccd27d8b41f8450ba452a9d47689ee544578/26.4.1.json` (25). All 34 versions were checked via the manifest entries; 1.18–1.20.4 are 17 and 1.20.5–1.21.11 are 21.
- **Forge gaps:** `net.minecraftforge:forge` has **no** versions for **1.20.5** or **1.21.2** (`maven-metadata.xml` has 0 matching entries; `index_1.20.5.html` and `index_1.21.2.html` return HTTP 404). 1.20.3 has only `49.0.1`/`49.0.2`; 1.21.7 has only 4 builds; overall latest is `26.4.1-68.0.2`.
- **NeoForge gaps:** `net.neoforged:neoforge` starts at MC **1.20.2**. For **1.20.1**, NeoForged publishes only the legacy fork `net.neoforged:forge` (`1.20.1-47.1.7` … `1.20.1-47.1.106`). NeoForge has **beta-only** lines for 1.20.3, 1.20.5, 1.21.2, 1.21.6, 1.21.7, 1.21.9, 26.1, 26.1.1, 26.4, and 26.4.1; metadata's `<latest>`/`<release>` currently point to `26.4.1.5-beta`.
- **Quilt gaps:** Quilt game metadata has stable entries for 1.18–1.21.11 and 26.1/26.1.1/26.1.2/26.2/26.3, but **no stable 26.4 or 26.4.1** (only `26.4-pre-1` and snapshots). Quilt loader metadata has 313 entries; per-game `/loader/<mc>` starts with `0.20.0-beta.9` and also lists `0.31.0-beta.9`, while the top-level loader metadata latest is `0.31.0-beta.9`. For every version 1.18–1.21.11 it supplies `hashed` and `intermediary`; for all 26.x versions both are `null` (partial/unsupported for launch tooling).
- **Quilt Fabric jar compatibility:** Quilt Loader 0.20.0-beta.9 `quilt.mod.json` declares `provides: [{id: "fabricloader", version: "0.14.21"}]`; 0.31.0-beta.9 declares `fabricloader` `0.19.5`. Its README includes Fabric API compatibility classes, so Fabric mod jars (`fabric.mod.json`) are generally accepted by Quilt. For 26.x this cannot be relied on because Quilt mappings are absent.
- **Fabric 26.x gaps:** Fabric API versions exist for 26.1 through 26.4.1 and Fabric loader 0.20.1 supports every 26.x release, but **Yarn has zero builds for all 26.x** (`/v2/versions/yarn/26.4.1` empty; latest Yarn overall `1.21.11+build.6`) and Fabric `intermediary` resolves to `0.0.0` for 26.x (`/v2/versions/intermediary/26.4.1` returns only `0.0.0`). Use Mojang mappings for 26.x development rather than Yarn.
- **Fabric API 1.18/1.18.1:** Maven metadata contains **no `+1.18.1` suffix** at all. Modrinth marks `0.46.6+1.18` as game version `1.18.1` only, while `0.44.0+1.18` is marked for both `1.18` and `1.18.1`. Both artifacts exist on Maven.
- **Fabric API recent versions:** latest overall is `0.170.1+26.4.1` (`lastUpdated 20261222142643`). Note 1.21.9's latest (`0.134.1`) is numerically lower than 1.21.8's (`0.136.1`) because they are separate game branches; table values are per-MC maxima.

## Loader Maven / Gradle hints (from live metadata)

| Loader | Coordinates / plugin | Live metadata values |
|---|---|---|
| Fabric | `net.fabricmc:fabric-loader`; `net.fabricmc:yarn`; `net.fabricmc.fabric-api:fabric-api`; Loom `net.fabricmc:fabric-loom` / plugin marker `fabric-loom:fabric-loom.gradle.plugin` | loader `0.20.1`; Yarn `1.21.11+build.6`; Fabric API `0.170.1+26.4.1`; Loom release `1.20.2` (latest marker `1.20-SNAPSHOT`) |
| Quilt | `org.quiltmc:quilt-loader`; Loom `org.quiltmc:loom` / marker `org.quiltmc.loom:org.quiltmc.loom.gradle.plugin`; Fabric API port `org.quiltmc:quilted-fabric-api:quilted-fabric-api` | loader `0.31.0-beta.9`; Loom `1.15.1`; quilted-fabric-api `7.7.0+0.92.2-1.20.1` |
| Forge | `net.minecraftforge:forge`; ForgeGradle `net.minecraftforge.gradle:ForgeGradle`; plugin marker `net.minecraftforge.gradle:net.minecraftforge.gradle.gradle.plugin` | forge `26.4.1-68.0.2`; ForgeGradle `6.0.54`; plugin marker `7.0.42` |
| NeoForge | `net.neoforged:neoforge`; `net.neoforged:moddevgradle`/`moddev-gradle`; `net.neoforged:NeoGradle`; legacy 1.20.1 `net.neoforged:forge` | neoforge `26.4.1.5-beta`; ModDevGradle `2.0.151`; NeoGradle `6.0.21` (stale, `lastUpdated 20240118`); legacy forge `1.20.1-47.1.106` |

## Exact metadata URLs and values

- `https://piston-meta.mojang.com/mc/game/version_manifest_v2.json` → `latest.release = 26.4.1`; 34 release entries from 1.18 through 26.4.1.
- Per-version Java metadata (fetched via manifest URLs): `https://piston-meta.mojang.com/v1/packages/3a2363d905815b524c8853f60d7b38cb264309c6/1.20.4.json` → `javaVersion.majorVersion: 17`; `https://piston-meta.mojang.com/v1/packages/c97aaef69318304215368fb33bc997d1c699df8c/1.20.5.json` → `21`; `https://piston-meta.mojang.com/v1/packages/4607379d733dc2fdf463c113091332f5549dde54/26.1.json` → `25`; `https://piston-meta.mojang.com/v1/packages/2e78ccd27d8b41f8450ba452a9d47689ee544578/26.4.1.json` → `25`.
- `https://meta.fabricmc.net/v2/versions/game` → 50 stable entries; 34 from 1.18 onward, newest `26.4.1`.
- `https://meta.fabricmc.net/v2/versions/loader` → latest/stable `0.20.1`; `https://meta.fabricmc.net/v2/versions/loader/<mc>` returns `net.fabricmc:fabric-loader:0.20.1` for all 34 versions (e.g. `https://meta.fabricmc.net/v2/versions/loader/26.4.1`).
- `https://meta.fabricmc.net/v2/versions/yarn` → latest overall `1.21.11+build.6`; 0 entries with game prefix `26.`.
- `https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml` → `<latest>0.170.1+26.4.1</latest>`, `<release>0.170.1+26.4.1</release>`, `<lastUpdated>20261222142643</lastUpdated>`.
- `https://api.modrinth.com/v2/project/fabric-api/version?game_versions=%5B%221.18.1%22%5D&loaders=%5B%22fabric%22%5D` → top `0.46.6+1.18` (`game_versions: ["1.18.1"]`); `game_versions=["1.18"]` → `0.44.0+1.18` (`["1.18","1.18.1"]`).
- `https://meta.quiltmc.org/v3/versions/game` → 44 stable entries; 32 from 1.18 onward; `26.4` and `26.4.1` absent from stable entries.
- `https://meta.quiltmc.org/v3/versions/loader` → 313 entries, latest `0.31.0-beta.9`; `https://meta.quiltmc.org/v3/versions/loader/<mc>` returns 200 for all 34 with first loader `0.20.0-beta.9`; 404 for non-existent versions.
- `https://maven.quiltmc.org/repository/release/org/quiltmc/quilt-loader/maven-metadata.xml` → `<latest>0.31.0-beta.9</latest>`, `<release>0.31.0-beta.9</release>`.
- Quilt Fabric compatibility evidence: `https://maven.quiltmc.org/repository/release/org/quiltmc/quilt-loader/0.20.0-beta.9/quilt-loader-0.20.0-beta.9.jar` and `.../0.31.0-beta.9/quilt-loader-0.31.0-beta.9.jar` (`quilt.mod.json` `provides`).
- `https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml` → `<latest>26.4.1-68.0.2</latest>`, `<release>26.4.1-68.0.2</release>`; zero `<version>` entries for `1.20.5` or `1.21.2`.
- `https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml` → `<latest>26.4.1.5-beta</latest>`, `<release>26.4.1.5-beta</release>`; earliest group is `20.2`.
- `https://maven.neoforged.net/releases/net/neoforged/forge/maven-metadata.xml` → `<latest>1.20.1-47.1.106</latest>`, `<release>1.20.1-47.1.106</release>`; 63 versions `1.20.1-47.1.7` … `1.20.1-47.1.106`.
- NeoForge MC mapping evidence via `.module` `neoform` dependencies: `https://maven.neoforged.net/releases/net/neoforged/neoforge/21.11.48/neoforge-21.11.48.module` → `1.21.11-20251209.172050`; `.../26.3.0.119/neoforge-26.3.0.119.module` → `26.3-1`; `.../26.4.1.5-beta/neoforge-26.4.1.5-beta.module` → `26.4.1-1`.
- Gradle plugins: `https://maven.fabricmc.net/net/fabricmc/fabric-loom/maven-metadata.xml` → release `1.20.2`; `https://maven.quiltmc.org/repository/release/org/quiltmc/loom/maven-metadata.xml` → `1.15.1`; `https://maven.minecraftforge.net/net/minecraftforge/gradle/ForgeGradle/maven-metadata.xml` → `6.0.54`; `https://maven.neoforged.net/releases/net/neoforged/moddev-gradle/maven-metadata.xml` → `2.0.151`.
