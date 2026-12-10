import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
}

// ./gradlew :core:run --args="--seed 7 --ticks 3000 --watch"
application {
    mainClass.set("com.jaypetez.byrdman.core.CliKt")
}

tasks.named<JavaExec>("run") {
    standardInput = System.`in`
}

// Some tests read files, not just classes: LineEndingsTest scans the game's folders, DifficultyCurveTest
// reads docs/research/DIFFICULTY.md, and others read level text and docs. Declared as inputs, so a
// docs-only or store-only change re-runs them instead of coming back UP-TO-DATE or FROM-CACHE.
tasks.withType<Test>().configureEach {
    listOf("docs", "store", "scripts", "gradle").forEach { dir ->
        inputs.dir(rootProject.file(dir)).withPathSensitivity(PathSensitivity.RELATIVE)
    }
    inputs.files(rootProject.files("settings.gradle.kts", "build.gradle.kts", "gradle.properties"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
