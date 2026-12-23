# Open-source licences page (#137)

Researched 2026-12-02 for launch batch 10. Decision: a hand-written, text-only page in the game
(`androidApp/src/main/assets/licences.txt`, drawn by `GameRenderer.drawLicences`), reached from
Settings > ABOUT > OPEN-SOURCE LICENCES and from the credits flight's results. No oss-licenses
plugin or SDK (owner decision on #137: it would change the release SDK pin that the Data safety
answer was read from).

## What ships

The complete set is the release SDK pin in `androidApp/build.gradle.kts` (`checkReleasePermissions`:
`expectedRuntimeGroups` and `expectedRuntimeModules`; owner decision for this batch). `LicencesTest`
fails if a pinned group or module has no `LIBRARY` line on the page, or the page lists one that
isn't pinned. Checked against `./gradlew :androidApp:dependencies --configuration releaseRuntimeClasspath`
on 2026-12-02 (origin/main 7f0aaef): every resolved module falls in a pinned group or module.

| Library | Licence | Source |
|---|---|---|
| AndroidX (activity, annotation, arch core, collection, core, customview, fragment, lifecycle, loader, savedstate, tracing, versionedparcelable, viewpager) | Apache-2.0 | each POM's `<license>` (e.g. `androidx.core:core:1.8.0`) |
| `org.jetbrains.kotlin:kotlin-stdlib` 2.4.21 | Apache-2.0 | POM |
| `org.jetbrains:annotations` 13.0 | Apache-2.0 | JetBrains/java-annotations |
| `com.android.billingclient:billing` 8.3.0 | Android Software Development Kit License | POM |
| `com.google.android.gms:play-services-*` (base, basement, location, places-placereport, tasks) | Android Software Development Kit License | POMs |
| `com.google.android.datatransport:transport-*` 3.0.0 / 3.1.8 | Apache-2.0 | POMs |
| `com.google.firebase:firebase-encoders*` | Apache-2.0 | POMs |
| `javax.inject:javax.inject` 1 | Apache-2.0 | JSR-330 |
| `org.jetbrains.kotlinx:kotlinx-datetime` 0.9.0 (0.8.0 until #170) and its `-jvm` artifact (added by R3, #29, for `:engine`'s dates) | Apache-2.0, plus 3-clause BSD for its ThreeTen-BP-derived date calculations | POM; upstream `license/README.md` at v0.8.0 lists `core/common/src/internal/dateCalculations.kt` as ThreeTen-BP's (BSD-3), and the `-jvm` jar holds it (`kotlinx/datetime/internal/DateCalculationsKt.class`, checked 2026-12-10). Re-checked at v0.9.0 (#170, 2026-12-22): `license/README.md` adds only `tzdata-compiler` (public-domain tz data), a build tool behind the separate `kotlinx-datetime-zoneinfo` artifact, which we don't use; the `-jvm` POM still depends only on `kotlin-stdlib`. The page's entry points to the same BSD notice the stdlib's carries. The iOS build will also ship `core/commonKotlin` (BSD-3 too) |

## Open-source parts inside Google's libraries

The billing and Play services AARs each carry `third_party_licenses.json` and
`third_party_licenses.txt` (what the oss-licenses plugin would read). Without the plugin these
files never reach the APK, so the page reproduces them: 75 named parts. Entries are classified by
their whole text, not by the first licence in it (PR #250 review): a part is only named when its
notice is the Apache License 2.0 alone (the standard text, about 9 to 11.4 KB, at most a short
copyright notice or title before it, and no other licence in it); the Apache text is given once at
the end. Every other notice is given in full, each distinct text once: MIT, BSD-style, zlib, ICU,
the SGI STL exception, the UTF-8 library notice, the Android SDK License (the Android SDK
Platforms entry), and the long Kotlin (two versions, about 105 and 112 KB) and J2ObjC (81 KB)
notices, which start with Apache-2.0 but go on to LGPL-2.1 (trove4j), NPL/MPL (Rhino), MIT, BSD
(ASM), Boost, EPL-1.0, ICU, Apple and Sun notices. That makes the page about 370 KB, so its outer
page buttons jump by max(10, pages / 20) (`Licences.jump`).

**What of Kotlin and J2ObjC ships (#270, 2026-12-03).** A late review of #250 pointed out that the
page names those two parts "Apache License 2.0" while their notices also carry BSD, MIT, GPL and
MPL/NPL texts. Most of those texts cover parts of the Kotlin and J2ObjC projects (the compiler's
bundled trove4j, Rhino, ASM and the like, and J2ObjC's translator and runtime) that never reach this
APK. But the Kotlin standard library itself is not Apache alone: Kotlin's `license/README.md`
(github.com/JetBrains/kotlin, read 2026-12-03) lists `libraries/stdlib/src/kotlin/time` as derived
from ThreeTen-BP under the 3-clause BSD licence (`license/third_party/threetenbp_license.txt`) and
`libraries/stdlib/jvm/src/kotlin/util/MathJVM.kt` as derived from Boost's special math functions
under the Boost Software License 1.0. R8 is off for 1.0 (#262), so the whole stdlib ships. No J2ObjC
code ships: the release runtime classpath (`./gradlew :androidApp:dependencies --configuration
releaseRuntimeClasspath`, run 2026-12-03, and the release SDK pins `checkReleaseManifest` enforces)
has no J2ObjC module, nor Guava, whose POM is what names j2objc-annotations. Decision: keep the full notices (they cost
nothing and over-attribution is harmless); the page's intro, the line written by `gen_licences.py`,
says that only the Kotlin standard library ships, under Apache 2.0 with some code under ThreeTen-BP's
BSD licence and Boost 1.0, and that no J2ObjC code ships; the stdlib's entry in the hand-written head
carries the ThreeTen-BP notice word for word (Boost's licence is already in full in Kotlin's notice).
`LicencesTest` pins the sentence in the page and the generator, the ThreeTen-BP notice in the
stdlib's entry, and that no J2ObjC module is pinned.

`LicencesTest` reads the same AARs from the Gradle cache and fails if any notice that isn't Apache
alone is missing from the page (it uses the same rule as the generator).

The section was extracted from the AARs in the Gradle cache (billing 8.3.0, play-services-base
18.5.0, basement 18.9.0, location 19.0.0, places-placereport 17.0.0, tasks 18.2.0, the versions
the release build resolves). **When the billing library or Play services change version, extract
it again** with `scripts/licences/gen_licences.py` (it reads each AAR's `third_party_licenses.json` offsets into its `.txt` and keeps the page's hand-written head); `LicencesTest` fails until the page matches the AARs.

Sources: the POMs and AARs above; Apache-2.0 §4 (redistribution notices); Google's guide
"Include open source notices" (developers.google.com/android/guides/opensource).

## Kids compliance

Text only: web addresses are plain text, nothing on the page is tappable, so it needs no grown-up
check. The privacy policy, which is a link out, sits behind the check (#138).
