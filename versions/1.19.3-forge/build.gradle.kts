import net.minecraftforge.gradle.userdev.jarjar.JarJarProjectExtension

plugins {
    java
    kotlin("jvm") version "2.4.21"
    id("net.minecraftforge.gradle") version "6.0.54"
    id("org.spongepowered.mixin") version "0.7.38"
}

val minecraftVersion = "1.19.3"
val forgeVersion = "44.1.23"
val modVersion = "0.1.0"
val kotlinVersion = "2.4.21"

base {
    archivesName.set("panini-1.19.3-forge")
}
version = modVersion
group = "dev.panini"

repositories {
    mavenCentral()
    maven("https://maven.minecraftforge.net/")
    maven("https://repo.spongepowered.org/repository/maven-public/")
}

dependencies {
    "minecraft"("net.minecraftforge:forge:$minecraftVersion-$forgeVersion")
    annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
    implementation("org.jetbrains.kotlin:kotlin-stdlib:$kotlinVersion")
    add("jarJar", "org.jetbrains.kotlin:kotlin-stdlib:[$kotlinVersion,2.4.22)")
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

tasks.withType<Jar>().configureEach {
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
}
