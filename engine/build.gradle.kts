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
    // The iOS app (#33, iosApp/) links :engine as one static framework, ByrdmanEngine: the shell calls
    // it once a frame and reads the frame's triangles through pointers (src/iosMain, IosGame).
    iosArm64 {
        binaries.framework { baseName = "ByrdmanEngine"; isStatic = true }
    }
    iosSimulatorArm64 {
        // The optimised test binary, as :core runs it: how the app ships, and much faster.
        binaries.test(listOf(NativeBuildType.RELEASE))
        testRuns.named("test") { setExecutionSourceFrom(binaries.getTest(NativeBuildType.RELEASE)) }
        binaries.framework { baseName = "ByrdmanEngine"; isStatic = true }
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

// The JVM tests read files, not just classes: engine's sources (NoPlatformImportsTest, BirdsShopSourceTest, IosNoNetworkTest,
// FinaleFilesTest), the app's sources and licences asset (FinaleFilesTest) and docs/CREDITS.md. Declared,
// so a change there re-runs them instead of coming back UP-TO-DATE or FROM-CACHE (an edit only in the
// app's sources must still re-run FinaleFilesTest's comment check).
tasks.named<Test>("jvmTest") {
    // RendererAllocationTest counts what the renderer allocates (#30). C1 only: it does no escape analysis,
    // so an allocation C2 would have removed still counts (Android's runtime removes few), and
    // C2's occasional deoptimisation garbage does not make the count flaky.
    jvmArgs("-XX:TieredStopAtLevel=1")
    // GoldenFramesTest rewrites its PNGs with -PupdateGoldens (#30).
    if (project.hasProperty("updateGoldens")) systemProperty("updateGoldens", "1")
    // ...in this directory, named here so a test never guesses it from the working directory.
    systemProperty("goldenDir", file("src/jvmTest/resources/golden").absolutePath)
    // StoreShotsTest writes the App Store screenshots here with -PstoreShots (#38), and checks the committed ones.
    // They aren't a declared output, so the test always runs then: up to date or from the cache writes no pictures.
    if (project.hasProperty("storeShots")) {
        systemProperty("storeShots", layout.buildDirectory.dir("store-shots").get().asFile.absolutePath)
        outputs.upToDateWhen { false }
        outputs.cacheIf { false }
    }
    inputs.files(rootProject.fileTree("store/screenshots/ios"), rootProject.file("store/listing.md")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("src/commonMain").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(rootProject.file("docs")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(rootProject.file("androidApp/src/main/kotlin")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(rootProject.file("androidApp/src/main/assets")).withPathSensitivity(PathSensitivity.RELATIVE)
    // The string tables and the languages they come in: AndroidStringsTest, PseudoLocaleTest (#177).
    inputs.files(rootProject.fileTree("androidApp/src") { include("*/res/values*/**") }).withPathSensitivity(PathSensitivity.RELATIVE)
    // IosNoNetworkTest reads the iOS sources (#35): the Swift shell (with its Info.plist and privacy
    // manifest, #179), engine's iosMain, and the project's project.yml (no packages or entitlements, #179).
    inputs.dir(rootProject.file("iosApp/Byrdman")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(rootProject.file("iosApp/project.yml")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("src/iosMain").withPathSensitivity(PathSensitivity.RELATIVE)
}

// The simulator's log names every test as it passes, so a slow or stuck CI run shows where it is.
tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    testLogging {
        events("passed", "skipped", "failed")
    }
}
