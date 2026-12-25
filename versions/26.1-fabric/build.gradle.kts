plugins {
    id("net.fabricmc.fabric-loom") version "1.20.2"
    id("org.jetbrains.kotlin.jvm") version "2.5.0"
}

val modVersion = providers.gradleProperty("mod_version").get()
val mavenGroup = providers.gradleProperty("maven_group").get()
val archivesBaseName = providers.gradleProperty("archives_base_name").get()
val minecraftVersion = providers.gradleProperty("minecraft_version").get()
val loaderVersion = providers.gradleProperty("fabric_loader_version").get()
val fabricApiVersion = providers.gradleProperty("fabric_api_version").get()
val flkVersion = providers.gradleProperty("fabric_language_kotlin_version").get()

version = modVersion
group = mavenGroup

base {
    archivesName.set(archivesBaseName)
}

repositories {
    mavenCentral()
    maven("https://maven.fabricmc.net/")
}

sourceSets {
    main {
        resources.srcDir("../../common/resources")
    }
}

kotlin {
    jvmToolchain(25)
    sourceSets {
        main {
            kotlin.srcDir("../../common/kotlin")
        }
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

dependencies {
    // 26.4.1 is unobfuscated; net.fabricmc.fabric-loom (no-remap) needs no mappings dependency.
    minecraft("com.mojang:minecraft:$minecraftVersion")
    implementation("net.fabricmc:fabric-loader:$loaderVersion")
    implementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")
    implementation("net.fabricmc:fabric-language-kotlin:$flkVersion")
}

tasks.processResources {
    inputs.property("version", project.version)
    filesMatching("fabric.mod.json") {
        expand("version" to project.version)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(25)
    options.encoding = "UTF-8"
}
