# Local JDK setup (Windows x64)

Minecraft 1.18–1.20.4 mods require Java 17; 1.20.5–1.21.x require Java 21;
Minecraft 26.1+ requires Java 25. All JDKs are
installed user-locally from Eclipse Temurin (Adoptium API, latest GA, hotspot, x64):

- `JAVA_HOME_17` = `C:\Users\Andrew Siu\.jdks\temurin-17` (Temurin 17.0.21.1+2)
- `JAVA_HOME_21` = `C:\Users\Andrew Siu\.jdks\temurin-21` (Temurin 21.0.13.1+2 LTS)
- `JAVA_HOME_25` = `C:\Users\Andrew Siu\.jdks\temurin-25` (Temurin 25.0.5.1+2 LTS)

## Verification

```
> "%JAVA_HOME_17%\bin\java.exe" -version
openjdk version "17.0.21.1" 2026-11-17
OpenJDK Runtime Environment Temurin-17.0.21.1+2 (build 17.0.21.1+2)
OpenJDK 64-Bit Server VM Temurin-17.0.21.1+2 (build 17.0.21.1+2, mixed mode, sharing)

> "%JAVA_HOME_17%\bin\javac.exe" -version
javac 17.0.21.1

> "%JAVA_HOME_21%\bin\java.exe" -version
openjdk version "21.0.13.1" 2026-11-17 LTS
OpenJDK Runtime Environment Temurin-21.0.13.1+2 (build 21.0.13.1+2-LTS)
OpenJDK 64-Bit Server VM Temurin-21.0.13.1+2 (build 21.0.13.1+2-LTS, mixed mode, sharing)

> "%JAVA_HOME_21%\bin\javac.exe" -version
javac 21.0.13.1

> "%JAVA_HOME_25%\bin\java.exe" -version
openjdk version "25.0.5.1" 2026-11-17 LTS
OpenJDK Runtime Environment Temurin-25.0.5.1+2 (build 25.0.5.1+2-LTS)
OpenJDK 64-Bit Server VM Temurin-25.0.5.1+2 (build 25.0.5.1+2-LTS, mixed mode, sharing)

> "%JAVA_HOME_25%\bin\javac.exe" -version
javac 25.0.5.1
```

## Using with Gradle

Gradle is not installed yet, and Java is not on the global `PATH`. Launch Gradle
with an explicit `JAVA_HOME`:

- Java 17 targets (1.18–1.20.4): set `JAVA_HOME=C:\Users\Andrew Siu\.jdks\temurin-17`
  (the Gradle wrapper needs a JDK on `JAVA_HOME`, or `org.gradle.java.home` in
  `gradle.properties`).
- Java 21 targets (1.20.5+): set `JAVA_HOME=C:\Users\Andrew Siu\.jdks\temurin-21`.
- Java 25 targets (26.1+): set `JAVA_HOME=C:\Users\Andrew Siu\.jdks\temurin-25`.

Example (Git Bash):
```sh
JAVA_HOME="C:/Users/Andrew Siu/.jdks/temurin-21" ./gradlew build
```
