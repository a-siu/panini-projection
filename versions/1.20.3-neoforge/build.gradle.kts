import net.neoforged.gradle.dsl.common.runs.run.Run
import net.neoforged.gradle.common.runtime.tasks.JavaSourceTransformer
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.jvm.tasks.Jar
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.language.jvm.tasks.ProcessResources

plugins {
    java
    kotlin("jvm") version "2.4.21"
    id("net.neoforged.gradle.userdev") version "7.1.39"
}

val modId = providers.gradleProperty("mod_id").get()
val neoVersion = providers.gradleProperty("neo_version").get()

base {
    archivesName.set("panini-1.20.3-neoforge")
}
version = providers.gradleProperty("mod_version").get()
group = providers.gradleProperty("mod_group_id").get()

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(17))
}

kotlin {
    jvmToolchain(17)
}

// NeoGradle 7.1.x resolves JST 2.0.x, which is compiled for Java 21, but defaults
// runtime tools to the project toolchain (Java 17). Run the JST step on Java 21
// while the project's Java/Kotlin compilation remains Java 17.
tasks.withType<JavaSourceTransformer>().configureEach {
    getJavaVersion().set(JavaLanguageVersion.of(21))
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

val runContainer = extensions.getByName("runs") as NamedDomainObjectContainer<Run>
val mainSourceSet = sourceSets.getByName("main")

runContainer.configureEach {
    systemProperties.put("forge.logging.markers", "REGISTRIES")
    systemProperties.put("forge.logging.console.level", "debug")
    modSource(mainSourceSet)
    // NeoGradle 7.1 does not provide the mixin plugin; register the config for dev runs.
    arguments.add("--mixin.config")
    arguments.add("panini.mixins.json")
}

runContainer.create("client") {
    systemProperties.put("forge.enabledGameTestNamespaces", modId)
}

runContainer.create("server") {
    systemProperties.put("forge.enabledGameTestNamespaces", modId)
    arguments.add("--nogui")
}

dependencies {
    implementation("net.neoforged:neoforge:$neoVersion")
    implementation("thedarkcolour:kotlinforforge-neoforge:4.13.0")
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
