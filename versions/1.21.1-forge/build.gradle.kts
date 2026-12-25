plugins {
    java
    kotlin("jvm") version "2.4.21"
    id("net.minecraftforge.gradle") version "7.0.42"
}

val minecraftVersion: String by project
val forgeVersion: String by project
val modId: String by project
val kffVersion: String by project

group = "dev.panini"
version = "0.1.0"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

kotlin {
    jvmToolchain(21)
}

base {
    archivesName.set("panini-$minecraftVersion-forge")
}

repositories {
    minecraft.mavenizer(this)
    maven(fg.forgeMaven)
    maven(fg.minecraftLibsMaven)
    maven {
        name = "Kotlin for Forge"
        setUrl("https://thedarkcolour.github.io/KotlinForForge/")
        content {
            includeGroup("thedarkcolour")
        }
    }
    maven {
        name = "SpongePowered"
        setUrl("https://repo.spongepowered.org/repository/maven-public/")
    }
    mavenCentral()
}

dependencies {
    implementation(minecraft.dependency("net.minecraftforge:forge:$minecraftVersion-$forgeVersion"))
    annotationProcessor("org.spongepowered:mixin:0.8.7:processor")

    implementation("thedarkcolour:kotlinforforge:$kffVersion")
    implementation("thedarkcolour:kfflang:$kffVersion")
    implementation("thedarkcolour:kfflib:$kffVersion")
    implementation("thedarkcolour:kffmod:$kffVersion")
}

sourceSets {
    main {
        val unifiedDir = layout.buildDirectory.dir("sourceSets/main")
        output.setResourcesDir(unifiedDir)
        java.destinationDirectory.set(unifiedDir)
        kotlin.destinationDirectory.set(unifiedDir)
        kotlin.srcDir(rootProject.file("../../common/kotlin"))
        java.srcDir(rootProject.file("../../common/java"))
        resources.srcDir(rootProject.file("../../common/resources"))
    }
}

minecraft {
    mappings("official", minecraftVersion)
    runs {
        configureEach {
            workingDir.convention(layout.projectDirectory.dir("run"))
            args("--mixin.config=$modId.mixins.json")
        }
        register("client") {
            systemProperty("forge.enabledGameTestNamespaces", modId)
        }
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    val refmap = destinationDirectory.file("$modId.refmap.json").get().asFile
    options.compilerArgs.add("-AoutRefMapFile=${refmap.absolutePath}")
}

tasks.named<JavaCompile>("compileJava") {
    dependsOn(tasks.named("processResources"))
}

tasks.processResources {
    from(rootProject.file("../../common/resources/assets/panini/shaders/panini.fsh")) {
        into("assets/minecraft/shaders/program")
    }
}

tasks.named<Jar>("jar") {
    manifest {
        attributes["MixinConfigs"] = "$modId.mixins.json"
    }
}
