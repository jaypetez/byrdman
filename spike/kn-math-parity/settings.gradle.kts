// Throwaway spike for issue #28 (R2): are kotlin.math and Float/Double toString bit-identical on
// Kotlin/Native (iOS simulator, macOS arm64) and the JVM? Not part of the game build.
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "kn-math-parity"
