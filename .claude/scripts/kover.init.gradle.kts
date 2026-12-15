// Kover coverage for :core without touching the project's build files.
//
// From the repo root (:core is Kotlin Multiplatform; Kover measures its JVM target, jvmTest):
//   ./gradlew --max-workers=2 -I .claude/scripts/kover.init.gradle.kts :core:koverXmlReport :core:koverLog
// Reports: core/build/reports/kover/report.xml (and html/ via :core:koverHtmlReport).
//
// Used by the /coverage skill. Only :core gets Kover; :engine and :androidApp are untouched. Running it
// changes the :core:jvmTest task inputs (instrumented classes), so the next plain `:core:jvmTest` reruns
// the tests.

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
        // Apply after the Kotlin plugin so Kover sees the JVM target. :core is KMP now; the JVM-only
        // branch stays for an older checkout.
        listOf("org.jetbrains.kotlin.multiplatform", "org.jetbrains.kotlin.jvm").forEach { id ->
            pluginManager.withPlugin(id) {
                apply<kotlinx.kover.gradle.plugin.KoverGradlePlugin>()
                extensions.configure<kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension> {
                    // IntObjMapTest counts allocations on its own Test task; keep the probes out of it.
                    currentProject.instrumentation.disabledForTestTasks.add("jvmAllocationTest")
                }
            }
        }
    }
}
