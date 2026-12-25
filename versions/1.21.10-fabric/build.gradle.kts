plugins {
    id("net.fabricmc.fabric-loom-remap") version "1.14.3"
    kotlin("jvm") version "2.4.21"
}

val minecraftVersion = "1.21.10"
val loaderVersion = "0.20.1"
val fabricApiVersion = "0.138.4+1.21.10"
val flkVersion = "1.14.2+kotlin.2.4.21"

base { archivesName.set("panini-1.21.10-fabric") }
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

sourceSets {
    main {
        kotlin.srcDir(rootProject.file("../../common/kotlin"))
        java.srcDir(rootProject.file("../../common/java"))
        resources.srcDir(rootProject.file("../../common/resources"))
    }
}
