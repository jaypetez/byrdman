// Kover coverage for :core without touching the project's build files.
//
// From the repo root:
//   ./gradlew -I ../.claude/scripts/kover.init.gradle.kts :core:koverXmlReport :core:koverLog
// Reports: core/build/reports/kover/report.xml (and html/ via :core:koverHtmlReport).
//
// Used by the /coverage skill. Only :core gets Kover; :androidApp is untouched. Running it changes the
// :core:test task inputs (instrumented classes), so the next plain `:core:test` reruns the tests.

initscript {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
    dependencies {
        classpath("org.jetbrains.kotlinx:kover-gradle-plugin:0.9.11")
    }
}

allprojects {
    if (path == ":core") {
        // Apply after the Kotlin plugin so Kover sees the JVM target.
        pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
            apply<kotlinx.kover.gradle.plugin.KoverGradlePlugin>()
        }
    }
}
