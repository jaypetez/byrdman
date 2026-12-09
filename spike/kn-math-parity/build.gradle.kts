import org.gradle.api.tasks.testing.AbstractTestTask
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    kotlin("multiplatform") version "2.5.0"
}

kotlin {
    jvmToolchain(21)
    jvm()
    iosSimulatorArm64()
    macosArm64()

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// The results are printed to stdout with a PARITY| prefix; CI greps them out of the Gradle log.
tasks.withType<AbstractTestTask>().configureEach {
    testLogging {
        showStandardStreams = true
        exceptionFormat = TestExceptionFormat.FULL
    }
    outputs.upToDateWhen { false }
}
