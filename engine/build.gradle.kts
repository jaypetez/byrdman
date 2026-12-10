import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest

// :engine is the part of the app both phones share (#29): menus and their rules, saves, the grown-up
// check, Full Flight's rules, art as text, touch and key input, frame blending. It has no Android in
// it: :androidApp draws it with Canvas and feeds it touches; the iOS app will do the same with Metal.
// commonMain imports nothing from android.*, java.* or javax.* (NoPlatformImportsTest). Where it needs
// a platform service (ghost files, background work, the clock) it takes a small interface, and
// :androidApp passes the Android one.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    // JvmSynchronized is an optional expectation: a beta feature that works as needed here.
    compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    iosArm64()
    iosSimulatorArm64 {
        // The optimised test binary, as :core runs it: how the app ships, and much faster.
        binaries.test(listOf(NativeBuildType.RELEASE))
        testRuns.named("test") { setExecutionSourceFrom(binaries.getTest(NativeBuildType.RELEASE)) }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":core"))
            api(libs.kotlinx.datetime)
        }
        commonTest {
            // The fake billing store: :androidApp's debug builds compile the same sources (never release).
            kotlin.srcDir("src/fakes/kotlin")
            dependencies {
                implementation(libs.kotlin.test)
            }
        }
    }
}

// The JVM tests read files beside the code (the sources NoPlatformImportsTest scans, the docs and the
// app's assets some art and sound tests compare with): declared, so a change there re-runs them.
tasks.named<Test>("jvmTest") {
    // RendererAllocationTest counts what the renderer allocates (#30). C1 only: it does no escape analysis,
    // so an allocation C2 would have removed still counts (Android's runtime removes few), and
    // C2's occasional deoptimisation garbage does not make the count flaky.
    jvmArgs("-XX:TieredStopAtLevel=1")
    // GoldenFramesTest rewrites its PNGs with -PupdateGoldens (#30).
    if (project.hasProperty("updateGoldens")) systemProperty("updateGoldens", "1")
    inputs.dir("src/commonMain").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(rootProject.file("docs")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(rootProject.file("androidApp/src/main/assets")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(rootProject.file("core/src/commonTest")).withPathSensitivity(PathSensitivity.RELATIVE)
}

// The simulator's log names every test as it passes, so a slow or stuck CI run shows where it is.
tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    testLogging {
        events("passed", "skipped", "failed")
    }
}
