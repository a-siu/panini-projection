pluginManagement {
    repositories {
        gradlePluginPortal()
        maven {
            name = "Forge"
            setUrl("https://maven.minecraftforge.net/")
        }
        maven {
            name = "Minecraft Libraries"
            setUrl("https://libraries.minecraft.net/")
        }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "panini-1.21.11-forge"
