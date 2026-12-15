import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

plugins {
    alias(libs.plugins.android.application)
}

// checkReleaseHasNoFakeStore scans :engine's compiled classes too (#29), so its tasks must exist first.
evaluationDependsOn(":engine")

// Upload key for Google Play (PUBLISHING.md, "Signing"). Read from ~/.gradle/gradle.properties
// or environment variables, never from the repo. Without them, a release APK stays unsigned so CI
// and other machines still build, but an AAB (bundleRelease) fails (#262). A blank value counts as
// unset, so `-PBYRDMAN_UPLOAD_STORE_FILE=` turns the key off for one build.
fun uploadKeySetting(name: String): String? =
    providers.gradleProperty(name).orElse(providers.environmentVariable(name)).orNull?.takeIf { it.isNotBlank() }

val uploadStoreFile = uploadKeySetting("BYRDMAN_UPLOAD_STORE_FILE")

// The version (PUBLISHING.md, "Versions"; #143). versionName is MAJOR.MINOR.PATCH, and versionCode
// is derived from it so the two can't drift:
//   versionCode = MAJOR * 1_000_000 + MINOR * 10_000 + PATCH * 100 + UPLOAD
// UPLOAD (0-99) counts the uploads of one versionName: raise it for every re-upload of the same
// version (a closed-test fix, say), and set it back to 0 when versionName changes. Every Play
// upload, to any track, needs a versionCode higher than all earlier ones; this formula only goes up
// as long as versions only go up. 1.0.0, first upload = 1000000.
val appVersionName = "1.0.1"
val appVersionUpload = 0

fun versionCodeOf(name: String, upload: Int): Int {
    val parts = Regex("""(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)""").matchEntire(name)?.groupValues?.drop(1)?.map { it.toInt() }
        ?: throw GradleException("versionName \"$name\" is not MAJOR.MINOR.PATCH")
    val (major, minor, patch) = parts
    if (major !in 1..2099 || minor !in 0..99 || patch !in 0..99 || upload !in 0..99) {
        throw GradleException("versionName $name / upload $upload is outside the versionCode policy (PUBLISHING.md, Versions)")
    }
    return major * 1_000_000 + minor * 10_000 + patch * 100 + upload
}

android {
    namespace = "com.jaypetez.byrdman"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.jaypetez.byrdman"
        minSdk = 26
        targetSdk = 36
        versionCode = versionCodeOf(appVersionName, appVersionUpload)
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // The Play licence key (Play Console > Monetization setup), base64, to check purchase
        // signatures on the phone. Kept out of the repo like the upload key; without it purchases
        // are not signature-checked (logged). See PUBLISHING.md, "Full Flight".
        val licenceKey = uploadKeySetting("BYRDMAN_PLAY_LICENSE_KEY") ?: ""
        buildConfigField("String", "PLAY_LICENSE_KEY", "\"$licenceKey\"")
    }

    signingConfigs {
        if (uploadStoreFile != null) {
            create("upload") {
                storeFile = file(uploadStoreFile)
                storePassword = uploadKeySetting("BYRDMAN_UPLOAD_STORE_PASSWORD")
                keyAlias = uploadKeySetting("BYRDMAN_UPLOAD_KEY_ALIAS") ?: "upload"
                keyPassword = uploadKeySetting("BYRDMAN_UPLOAD_KEY_PASSWORD")
                    ?: uploadKeySetting("BYRDMAN_UPLOAD_STORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (uploadStoreFile != null) {
                signingConfig = signingConfigs.getByName("upload")
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    // The fake billing store (FakeStore, FakeStoreRows) is pure Kotlin, so it lives with :engine
    // (engine/src/fakes), whose common tests use it too. Debug builds compile it in; release builds
    // never do (checkReleaseHasNoFakeStore).
    sourceSets {
        getByName("debug").kotlin.srcDir("../engine/src/fakes/kotlin")
    }

    androidResources {
        // SoundPool and MediaPlayer open audio straight from the APK: it must stay uncompressed.
        noCompress += "ogg"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core"))
    // What the app shares with iOS (#29): menus, saves, art, input. No Android in it.
    implementation(project(":engine"))
    // Full Flight (batch 35). Brings the com.android.vending.BILLING permission and its own R8 rules.
    implementation(libs.play.billing)

    testImplementation(libs.junit)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
}

// The fake billing store lives only in engine/src/fakes, compiled into debug builds and :engine's
// tests. This fails any release build (APK or bundle) whose compiled classes contain one, so a release
// can never ship it. It scans what a release compiles of ours: this module's release classes and
// :engine's JVM classes (the billing rules moved there, #29). It also fails if it stops seeing either
// (a class it knows from each must be among them), so a renamed task can't leave it checking nothing.
val checkReleaseHasNoFakeStore by tasks.registering {
    description = "Fails if a fake billing store class is compiled into the release build."
    group = "verification"
    val compiled = files(tasks.named("compileReleaseKotlin"), project(":engine").tasks.named("compileKotlinJvm"))
    inputs.files(compiled)
    doLast {
        val all = compiled.asFileTree.files
        val sentinels = listOf("com/jaypetez/byrdman/MainActivity.class", "com/jaypetez/byrdman/billing/FullFlight.class")
        val unseen = sentinels.filter { s -> all.none { it.invariantSeparatorsPath.endsWith(s) } }
        if (unseen.isNotEmpty()) throw GradleException("checkReleaseHasNoFakeStore no longer sees $unseen: it would check nothing there (#29)")
        val fakes = compiled.asFileTree.matching { include("**/*Fake*.class") }.files
        if (fakes.isNotEmpty()) throw GradleException("Release build contains fake store classes: ${fakes.map { it.name }}")
        logger.lifecycle("Release classes: no fake store (${all.size} files checked, :androidApp's and :engine's).")
    }
}
tasks.matching { it.name == "assembleRelease" || it.name == "bundleRelease" }.configureEach {
    dependsOn(checkReleaseHasNoFakeStore)
}

// #262: a release build that is signed, or is an AAB for Play, must be complete, never quietly
// missing a key. Worked out when the build is configured (plain values: configuration-cache safe).
//  - Signed (the upload key is set up) but no BYRDMAN_PLAY_LICENSE_KEY: purchases would not be
//    signature-checked on the phone. Fails, unless BYRDMAN_RELEASE_SMOKE=true marks a throwaway-key
//    smoke APK (/android-verify's "release smoke (throwaway key)"); that flag never excuses an AAB.
//  - bundleRelease without the upload key: an unsigned AAB Play would refuse. Fails.
//  - A licence key that is set but doesn't parse (a placeholder, a truncated paste): every purchase
//    would fail its signature check, so Full Flight never unlocks and Play refunds it. Fails any
//    release APK or AAB. Parsed as PurchaseSignature.verify does (base64 X.509 RSA public key).
val releaseSigned = uploadStoreFile != null
val playLicenceKey = uploadKeySetting("BYRDMAN_PLAY_LICENSE_KEY")
val licenceKeySet = playLicenceKey != null
// Why the key would not parse on the phone, or null. Names only the exception's type, never the key.
val licenceKeyProblem: String? = playLicenceKey?.let { key ->
    try {
        KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(key.trim())))
        null
    } catch (e: Exception) {
        "BYRDMAN_PLAY_LICENSE_KEY is set but is not a Play licence key (${e.javaClass.simpleName}): it must be the " +
            "base64 RSA public key from Play Console > Monetize > Monetization setup > Licensing, pasted whole " +
            "(PUBLISHING.md, Full Flight, step 6). With it, every purchase would fail its signature check."
    }
}
val releaseSmoke = uploadKeySetting("BYRDMAN_RELEASE_SMOKE") == "true"
val checkReleaseLicenceKey by tasks.registering {
    description = "Fails a signed release APK built without the Play licence key, or any release with one that doesn't parse (#262)."
    group = "verification"
    val fail = releaseSigned && !licenceKeySet && !releaseSmoke
    val problem = licenceKeyProblem
    doLast {
        if (problem != null) throw GradleException(problem)
        if (fail) {
            throw GradleException(
                "Signed release without BYRDMAN_PLAY_LICENSE_KEY: purchases would not be signature-checked. " +
                    "Add it to ~/.gradle/gradle.properties (PUBLISHING.md, Full Flight, step 6). A throwaway-key " +
                    "smoke APK passes -PBYRDMAN_RELEASE_SMOKE=true instead (/android-verify).",
            )
        }
    }
}
val checkBundleKeys by tasks.registering {
    description = "Fails bundleRelease without the upload key or the Play licence key (#262)."
    group = "verification"
    val missing = listOfNotNull(
        "the upload key (BYRDMAN_UPLOAD_STORE_FILE and its passwords; PUBLISHING.md, Release signing in Gradle)".takeIf { !releaseSigned },
        "BYRDMAN_PLAY_LICENSE_KEY (PUBLISHING.md, Full Flight, step 6)".takeIf { !licenceKeySet },
    )
    val problem = licenceKeyProblem
    doLast {
        if (problem != null) throw GradleException(problem)
        if (missing.isNotEmpty())throw GradleException("bundleRelease needs " + missing.joinToString(" and ") + ": an AAB for Play always has both (#262).")
    }
}
// On the packaging tasks themselves, so the check runs before any APK or AAB is written.
tasks.matching { it.name in setOf("packageRelease", "assembleRelease") }.configureEach {
    dependsOn(checkReleaseLicenceKey)
}
tasks.matching { it.name in setOf("packageReleaseBundle", "signReleaseBundle", "bundleRelease") }.configureEach {
    dependsOn(checkBundleKeys)
}

// FinaleTest reads files, not just classes: CREDITS.md (the credits roll must match it) and the app's
// sources (no comment may keep the gold Byrdman's old feather rule). Declared as inputs, so a change
// to either re-runs the JVM tests instead of leaving them UP-TO-DATE.
tasks.withType<Test>().configureEach {
    inputs.file(rootProject.file("docs/CREDITS.md")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("src/main/kotlin").withPathSensitivity(PathSensitivity.RELATIVE)
    // PlatformResourcesTest reads the manifest and the launcher icon's resources (#136, #166).
    inputs.dir("src/main/res").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file("src/main/AndroidManifest.xml").withPathSensitivity(PathSensitivity.RELATIVE)
    // NoNetworkTest scans the release sources and core's and engine's too (#266, #29): a change there re-runs it.
    // FinaleFilesTest and BirdsShopFilesTest read engine's sources too.
    inputs.dir("src/release").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("../core/src/commonMain").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("../core/src/jvmMain").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("../engine/src/commonMain").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("../engine/src/jvmMain").withPathSensitivity(PathSensitivity.RELATIVE)
    // ReleaseStoreTest checks the fake store's folder.
    inputs.dir("../engine/src/fakes").withPathSensitivity(PathSensitivity.RELATIVE)
    // BossLooksFilesTest reads core's BossFairnessTest for the crab's HUD row.
    inputs.file("../core/src/commonTest/kotlin/com/jaypetez/byrdman/core/BossFairnessTest.kt").withPathSensitivity(PathSensitivity.RELATIVE)
    // ...and the build scripts for web addresses, and settings.gradle.kts for its module list.
    inputs.files("build.gradle.kts", "../core/build.gradle.kts", "../engine/build.gradle.kts", "../build.gradle.kts", "../settings.gradle.kts")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    // StoreListingTest reads the store listing (#141) and StoreDescriptionTest the Full Flight
    // description in PUBLISHING.md and its walkthrough: a text-only edit re-runs them.
    inputs.files(
        rootProject.file("store/listing.md"),
        rootProject.file("docs/PUBLISHING.md"),
        rootProject.file(".claude/skills/play-console/walkthroughs/03-in-app-products.md"),
    ).withPathSensitivity(PathSensitivity.RELATIVE)
    // StoreGraphicsTest checks the Play graphics and their generator (#141): a PR that changes only a
    // PNG must re-run it, not come back UP-TO-DATE or FROM-CACHE. It also reads the title font's
    // credit in CREDITS.md, and StoreListingTest the screenshots.
    inputs.dir(rootProject.file("store/graphics")).withPathSensitivity(PathSensitivity.RELATIVE)
    // ...and the iOS app icon it draws too (#103).
    inputs.dir(rootProject.file("iosApp/Byrdman/Assets.xcassets")).withPathSensitivity(PathSensitivity.RELATIVE)
    // ...and the iOS launch screen, which Info.plist names (#101).
    inputs.file(rootProject.file("iosApp/Byrdman/Info.plist")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(rootProject.file("store/screenshots")).withPathSensitivity(PathSensitivity.RELATIVE)
    // AudioAssetsTest reads docs/research/AUDIO-LICENCES.md and LicencesTest the licence generator.
    inputs.dir(rootProject.file("docs/research")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(rootProject.file("scripts/licences")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(rootProject.file("docs/CREDITS.md")).withPathSensitivity(PathSensitivity.RELATIVE)
}

// The release build's permissions and SDKs are what the Data safety form and the kids (Families)
// declarations promise (PUBLISHING.md, "Before the store listing"; research/DATA-SAFETY.md). A Play
// Billing bump could quietly add a permission or another SDK: billing 8.3.0 already pulls
// play-services-location, though without a location permission (#124). This pins both. It reads only
// the release merged manifest (processReleaseManifest) and the release runtime classpath: no release
// compile or APK. CI runs it; assembleRelease and bundleRelease depend on it.
abstract class CheckReleasePermissions : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    @get:Input
    abstract val applicationId: Property<String>

    @get:Input
    abstract val expectedPermissions: SetProperty<String>

    /** Every release runtime component, as `group:module:version`. */
    @get:Input
    abstract val runtimeComponents: SetProperty<String>

    /** Groups pinned as a whole (AndroidX, Kotlin): new modules and bumps in them pass. */
    @get:Input
    abstract val expectedRuntimeGroups: SetProperty<String>

    /** Every other component, pinned as `group:module`: a new Google SDK fails even in a known group. */
    @get:Input
    abstract val expectedRuntimeModules: SetProperty<String>

    /** `group:module` to the exact version the Data safety answer was derived from. */
    @get:Input
    abstract val exactVersions: MapProperty<String, String>

    @TaskAction
    fun check() {
        val androidNs = "http://schemas.android.com/apk/res/android"
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val doc = factory.newDocumentBuilder().parse(mergedManifest.get().asFile)
        fun elements(tag: String) = doc.getElementsByTagName(tag).let { nodes ->
            (0 until nodes.length).map { nodes.item(it) as org.w3c.dom.Element }
        }
        // A signature permission the app defines under its own id (androidx.core 1.9+ merges
        // <applicationId>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION) is only usable by our own
        // signature: no data or device access, so not a Data safety matter. <permission>
        // definitions grant nothing by themselves, so only the requests are pinned.
        val appInternal = elements("permission").filter {
            it.getAttributeNS(androidNs, "name").startsWith("${applicationId.get()}.") &&
                it.getAttributeNS(androidNs, "protectionLevel").split('|').contains("signature")
        }.map { it.getAttributeNS(androidNs, "name") }.toSet()
        val found = (elements("uses-permission") + elements("uses-permission-sdk-23"))
            .map { it.getAttributeNS(androidNs, "name") }
            .filterNot { it in appInternal }
            .toSortedSet()
        val problems = mutableListOf<String>()
        // The second lock, for when someone edits expectedPermissions: nothing a kids game needs, and
        // all restricted by Families or needing a Play declaration (location, ad and device ids,
        // accounts, camera and mic, contacts, media, SMS and calls, package visibility, overlays).
        val forbidden = Regex(
            "LOCATION|AD_ID|ADSERVICES|PHONE|BLUETOOTH|NEARBY_WIFI|WIFI_STATE|CAMERA|RECORD_AUDIO|CONTACTS|" +
                "ACCOUNTS|STORAGE|READ_MEDIA|QUERY_ALL_PACKAGES|SMS|CALL_LOG|CALENDAR|BODY_SENSORS|" +
                "ACTIVITY_RECOGNITION|USAGE_STATS|INSTALL_PACKAGES|SYSTEM_ALERT_WINDOW|POST_NOTIFICATIONS",
        )
        found.filter { forbidden.containsMatchIn(it) }.forEach { problems += "forbidden permission: $it" }
        // #136: large screens (Android 16, target 36) keep a game's landscape lock only when it says it is one.
        val category = elements("application").singleOrNull()?.getAttributeNS(androidNs, "appCategory")
        if (category != "game") problems += "<application> must declare android:appCategory=\"game\" (found \"${category.orEmpty()}\"): without it Android 16 tablets ignore sensorLandscape (#136)"
        val expected = expectedPermissions.get()
        (found - expected).forEach { problems += "unexpected permission: $it" }
        (expected - found).forEach { problems += "missing permission: $it" }

        val versions = runtimeComponents.get().associate { it.substringBeforeLast(':') to it.substringAfterLast(':') }
        val wholeGroups = expectedRuntimeGroups.get()
        val (grouped, modules) = versions.keys.partition { it.substringBefore(':') in wholeGroups }
        val groups = grouped.map { it.substringBefore(':') }.toSet()
        (wholeGroups - groups).forEach { problems += "missing release SDK group: $it" }
        val expectedModules = expectedRuntimeModules.get()
        (modules.toSet() - expectedModules).forEach { problems += "unexpected release SDK module: $it" }
        (expectedModules - modules.toSet()).forEach { problems += "missing release SDK module: $it" }
        exactVersions.get().forEach { (module, version) ->
            val actual = versions[module]
            if (actual != null && actual != version) {
                problems += "$module is $actual, pinned at $version: re-read research/DATA-SAFETY.md " +
                    "(endpoint, upload fields) and update it before changing this pin"
            }
        }
        if (problems.isNotEmpty()) {
            val removeHint = problems.any { it.startsWith("forbidden permission") || it.startsWith("unexpected release SDK") }
            throw GradleException(
                "Release manifest/SDK set changed (PUBLISHING.md, Data safety):\n  " + problems.joinToString("\n  ") +
                    "\nRevise the Data safety form and Families declarations first (docs/PUBLISHING.md, " +
                    "Before the store listing; research/DATA-SAFETY.md), then update the lists and version pins in " +
                    "androidApp/build.gradle.kts in the same PR." +
                    if (removeHint) " A forbidden permission or SDK should be removed, not allowed." else "",
            )
        }
        logger.lifecycle(
            "Release permissions pinned: $found; ${groups.size} SDK groups and ${modules.size} SDK modules pinned.",
        )
    }
}

val checkReleasePermissions = tasks.register<CheckReleasePermissions>("checkReleasePermissions") {
    description = "Fails if the release merged manifest's permissions or the release SDKs change."
    group = "verification"
    expectedPermissions.set(
        setOf(
            "android.permission.VIBRATE",
            "com.android.vending.BILLING",
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
        ),
    )
    runtimeComponents.set(
        configurations.named("releaseRuntimeClasspath").map { config ->
            config.incoming.resolutionResult.allComponents
                .mapNotNull { it.id as? org.gradle.api.artifacts.component.ModuleComponentIdentifier }
                .map { "${it.group}:${it.module}:${it.version}" }
                .toSet()
        },
    )
    expectedRuntimeGroups.set(
        setOf(
            "org.jetbrains", "org.jetbrains.kotlin",
            "androidx.activity", "androidx.annotation", "androidx.arch.core", "androidx.collection",
            "androidx.core", "androidx.customview", "androidx.fragment", "androidx.lifecycle",
            "androidx.loader", "androidx.savedstate", "androidx.tracing", "androidx.versionedparcelable",
            "androidx.viewpager",
        ),
    )
    expectedRuntimeModules.set(
        setOf(
            "com.android.billingclient:billing",
            "com.google.android.datatransport:transport-api",
            "com.google.android.datatransport:transport-backend-cct",
            "com.google.android.datatransport:transport-runtime",
            "com.google.android.gms:play-services-base",
            "com.google.android.gms:play-services-basement",
            "com.google.android.gms:play-services-location",
            "com.google.android.gms:play-services-places-placereport",
            "com.google.android.gms:play-services-tasks",
            "com.google.firebase:firebase-encoders",
            "com.google.firebase:firebase-encoders-json",
            "com.google.firebase:firebase-encoders-proto",
            "javax.inject:javax.inject",
            // Dates in :engine (#29): JetBrains' pure date library (no network, no data, no Android API).
            "org.jetbrains.kotlinx:kotlinx-datetime",
            "org.jetbrains.kotlinx:kotlinx-datetime-jvm",
        ),
    )
    // The Diagnostics-only Data safety answer was read from these versions (research/DATA-SAFETY.md).
    exactVersions.set(
        mapOf(
            "com.android.billingclient:billing" to "8.3.0",
            "com.google.android.datatransport:transport-api" to "3.0.0",
            "com.google.android.datatransport:transport-backend-cct" to "3.1.8",
            "com.google.android.datatransport:transport-runtime" to "3.1.8",
        ),
    )
}
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        checkReleasePermissions.configure {
            mergedManifest.set(variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.MERGED_MANIFEST))
            applicationId.set(variant.applicationId)
        }
    }
}
tasks.matching { it.name == "assembleRelease" || it.name == "bundleRelease" }.configureEach {
    dependsOn(checkReleasePermissions)
}
