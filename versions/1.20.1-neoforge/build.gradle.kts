import org.gradle.jvm.tasks.Jar

plugins {
    java
    kotlin("jvm") version "2.4.21"
    id("net.neoforged.moddev.legacyforge") version "2.0.151"
}

val minecraftVersion = "1.20.1"
val neoForgeArtifactVersion = "1.20.1-47.1.106"
val kotlinVersion = "2.4.21"

base {
    archivesName.set("panini-1.20.1-neoforge")
}
version = "0.1.0"
group = "dev.panini"

repositories {
    mavenCentral()
    maven("https://repo.spongepowered.org/repository/maven-public/")
}

legacyForge {
    enable {
        // net.neoforged:forge:1.20.1-47.1.106 (NeoForge 1.20.1 legacy fork).
        // Qualified name avoids shadowing by the settings property of the same name.
        this.neoForgeVersion = neoForgeArtifactVersion
    }

    mods {
        create("panini") {
            sourceSet(sourceSets.main.get())
        }
    }
}

dependencies {
    annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
    compileOnly("org.spongepowered:mixin:0.8.5")

    // Java @Mod entrypoint, Kotlin implementation; nest the stdlib via JarJar.
    implementation("org.jetbrains.kotlin:kotlin-stdlib:$kotlinVersion")
    add("jarJar", "org.jetbrains.kotlin:kotlin-stdlib:[$kotlinVersion,2.4.22)")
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

sourceSets {
    main {
        kotlin.srcDir(rootProject.file("../../common/kotlin"))
        java.srcDir(rootProject.file("../../common/java"))
        resources.srcDir(rootProject.file("../../common/resources"))
    }
}

tasks.named<Jar>("jar") {
    manifest {
        attributes("MixinConfigs" to "panini.mixins.json")
    }
}
