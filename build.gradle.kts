plugins {
    kotlin("jvm") version "2.4.21"
    java
}

group = "dev.panini"
version = "0.1.0"

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

kotlin {
    jvmToolchain(21)
}

sourceSets {
    main {
        kotlin.srcDir("common/kotlin")
    }
    test {
        kotlin.srcDir("common/test/kotlin")
    }
}

tasks.test {
    useJUnitPlatform()
}
