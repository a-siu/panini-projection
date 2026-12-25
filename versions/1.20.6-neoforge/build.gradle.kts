import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.jvm.tasks.Jar
import org.gradle.language.jvm.tasks.ProcessResources

plugins {
    java
    kotlin("jvm") version "2.4.21"
    id("net.neoforged.moddev") version "2.0.151"
}

val modId = providers.gradleProperty("mod_id").get()

base {
    archivesName.set("panini-1.20.6-neoforge")
}
version = providers.gradleProperty("mod_version").get()
group = providers.gradleProperty("mod_group_id").get()

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

kotlin {
    jvmToolchain(21)
}

repositories {
    mavenCentral()
    maven("https://maven.neoforged.net/releases/")
    maven("https://repo.spongepowered.org/repository/maven-public/")
    maven("https://thedarkcolour.github.io/KotlinForForge/") {
        content {
            includeGroup("thedarkcolour")
        }
    }
}

sourceSets {
    main {
        java.srcDir(rootProject.file("../../common/java"))
        kotlin.srcDir(rootProject.file("../../common/kotlin"))
        resources.srcDir(rootProject.file("../../common/resources"))
    }
}

neoForge {
    version = providers.gradleProperty("neo_version").get()

    runs {
        register("client") {
            client()
        }
        register("server") {
            server()
        }
    }

    mods {
        register(modId) {
            sourceSet(sourceSets.main.get())
        }
    }
}

dependencies {
    implementation("thedarkcolour:kotlinforforge-neoforge:5.13.0")
    annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

// The shared contract shader lives at assets/panini/shaders/panini.fsh.
// PostChain/EffectInstance loads program shaders from assets/panini/shaders/program/,
// so copy the same source into that location at resource-processing time.
tasks.named<ProcessResources>("processResources") {
    from(rootProject.file("../../common/resources/assets/panini/shaders/panini.fsh")) {
        into("assets/panini/shaders/program")
    }
}

tasks.named<Jar>("jar") {
    manifest {
        attributes(mapOf("MixinConfigs" to "panini.mixins.json"))
    }
}
