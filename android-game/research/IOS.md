# Byrdman on iOS without a Mac (2026-12-05)

Research for bringing Byrdman to iPhone. The owner has no Mac, and the Android launch comes
first (the closed test is running now). Prices and limits were checked on the web on
2026-12-04/05; the sources are linked where each fact is used and listed again at the end.
Not legal advice.

## Summary

- **It can be done without buying a Mac.** Kotlin Multiplatform (KMP) can compile the game for
  iPhone, but only on a macOS machine. Codemagic rents one for free: 500 Mac minutes a month,
  and its builds can sign the app and upload it to TestFlight using an App Store Connect API
  key. The owner tests on a real iPhone through TestFlight. There is no iOS simulator without a
  Mac, but the cloud Mac can run the tests on one.
- **The game rules come across almost untouched.** `:core` (7,649 lines) has **10 small
  JVM-only fixes** (listed below: 9 one-line swaps and one small `expect`), plus moving the
  command-line tool into JVM-only code. Some of them
  must print exactly what the JVM printed, because save text and ghost stamps depend on it. Of `:app`'s 107 files, **88 already use
  no Android API**: the menus, the rules for Full Flight and the grown-up check, the save
  encoding, and the pixel art (it is stored as text). Only **19 files** touch Android.
- **Recommendation: KMP plus Compose Multiplatform on iOS, with the drawing code behind a small
  `Gfx` interface.** Android keeps its current `SurfaceView` and Canvas and gets an
  `AndroidGfx` that passes each call through to its Canvas. iOS gets a `SkiaGfx` over Compose's
  Skia canvas, whose API looks almost the same as Android's. The ~7,900 lines of drawing code
  (`GameRenderer`, the nine `*Painter`s, `BackdropRenderer`) are **moved and mechanically
  re-pointed** at `Gfx` (about 350 draw calls), **not redrawn**. The parts written new for iOS
  are the shell (window, frame loop, touch), StoreKit, audio and haptics: roughly 1,500–2,500
  lines.
- **Cost: $99 a year** (Apple Developer Program) is the only required cost. Codemagic's free
  tier should cover the builds. A used M1 Mac mini (about $250–330) is optional, for when the
  cloud minutes run short or Xcode debugging is needed.
- **Order: after the Android launch.** Phase 0 makes `:core` compile for iOS and run its tests
  on Codemagic, which proves the port is possible. It needs no Apple account and changes
  nothing on Android. Then: shared logic, the `Gfx` interface, the iOS shell, StoreKit, audio,
  and a TestFlight closed test. That is **8 batches**, and only the last four need the owner's
  Apple account and an iPhone.

---

## 1. Code inventory (from the repo, `origin/main` 9d95058)

### 1.1 `:core`: portable to Kotlin/Native, with 10 small fixes

`:core` is 23 source files (7,649 lines) and 41 test files (14,266 lines). It imports nothing
from Android. The JVM-only API uses found by the search below are listed here. None are deep:
each has a direct common-Kotlin replacement. The iOS-0 compile is the final check on this
list, because a grep can miss JVM-only Kotlin calls (it missed rows 9 and 10 at first).

**Keep the text identical.** `Game.fingerprint()` (`Game.kt:2651-2700`) prints `taken`,
`defeated`, `paidRides` and the sorted maps into a string that is hashed into ghost stamps
(`ui/Ghosts.kt` `stampOf`) and golden-hash tests, and `Remix.stamp` is stored with remix bests.
A replacement that prints differently would invalidate every saved ghost and remix best **on
Android too**. So rows 1, 3, 8 and 10 must print exactly what the JVM printed. iOS-0 proves it by running
the golden-hash tests on both platforms, which means giving them a common SHA-256 helper first
(see Tests, below).

| # | Where | JVM-only API | Common-Kotlin replacement |
|---|---|---|---|
| 1 | `Game.kt:3`, `:443`, `:450`; also `.stream().toArray()` at `:2540`, `.or()` at `:2626`, `:2631`, and `toString()` in `fingerprint()` at `:2657`, `:2659` | `java.util.BitSet` (`defeated`, `taken`) | a small `Bits` class in `:core` with `set`/`get`/`clear`/`or`, an ascending `toList()`, and a `toString()` that prints BitSet's `{1, 5, 9}` (`{}` when empty). Not a bare `BooleanArray`: it prints `[Z@…`, which changes every run |
| 2 | `Content.kt:343` | `Content::class.java.classLoader.getResourceAsStream(path)` loads `levels/*.txt` | an `expect fun readLevelText(path)`, or a Gradle task that turns the 221 KB of level text into a generated Kotlin source |
| 3 | `Content.kt:227`; `Game.kt:2658`, `:2660`, `:2668`, `:2684` | `toSortedMap()` (JVM-only extension) | a map, not a list: `entries.sortedBy { it.key }.associate { it.key to it.value }` (a `LinkedHashMap` keeps the order and prints `{k=v, …}` like before). A bare `entries.sortedBy { … }` would print `[k=v]` and change the fingerprint |
| 4 | `Motion.kt` (14 calls, e.g. `:65`, `:85`, `:687`, `:762`), `Remix.kt:78`, `StageBackdrop.kt:59`, `StageLook.kt:70` | `Math.floorMod` | Kotlin's `mod` (same result for a positive divisor) |
| 5 | `Feathers.kt:28` | `Integer.bitCount` | `Int.countOneBits()` |
| 6 | `IntIntMap.kt:46-47` | `System.arraycopy` | `copyInto` |
| 7 | `TargetTimes.kt:18` | `Math.ceil` | `kotlin.math.ceil` |
| 8 | `TargetTimes.kt:33`, `Remix.kt:103`, `AsciiRenderer.kt:130` | `String.format` (`"%d:%02d"`, `"%08x"`, `"%.0f"`) | `padStart`. For the stamp, **`h.toUInt().toString(16).padStart(8, '0')`**: `h` is a negative `Int` about half the time, and plain `toString(16)` would print `-5d…` instead of the two's-complement hex. `roundToInt()` for the debug line (it differs from `%.0f` only at negative halves) |
| 9 | `AsciiRenderer.kt:131` | `String(CharArray)`: deprecated at error level on Kotlin/Native (checked with `kotlinc-native` 2.4.20) | `concatToString()` |
| 10 | `Game.kt:352` (`paidRides`), printed by `fingerprint()` at `:2690` | `sortedSetOf<Float>()` (a `java.util.TreeSet`; `kotlinc-native` 2.4.20: "unresolved reference") | a set kept sorted by hand (or a sorted `MutableList` without duplicates) that prints like TreeSet's `[a, b]` in ascending order. A plain set would print in insertion order and change the stamps |
| 11 | `Cli.kt:29`, `:54` | `System.err`, `Thread.sleep` | not a swap: `Cli.kt` moves to `jvmMain` and stays JVM-only |

Search used:
`grep -rnE 'String\.format|\.format\(|synchronized|@Volatile|System\.|Thread|java\.|::class\.java|Math\.|Integer\.|toSortedMap|sortedSetOf|sortedMapOf|TreeSet|TreeMap|BitSet|\bString\(' core/src/main`.
That makes 9 swaps (rows 1 and 3–10), one small `expect` (row 2) and one file move (row 11).
The "10 small fixes" above are the swaps and the `expect`. `by lazy` (`Content.kt:78` and
others) needs no change. It is common Kotlin, and it is thread-safe on every platform because
its default mode is `LazyThreadSafetyMode.SYNCHRONIZED`.
There is no `synchronized`, no `@Volatile`, no reflection, no wall-clock time and no
`java.util.Random` (`Rng` is our own SplitMix64). `HashMap`/`HashSet` exist (`Game.kt:410-447`,
`Content.kt:217`, `:243`), but every place their order could matter sorts first (`toSortedMap`,
`sortedBy`), so their iteration order is never relied on.

**Tests.** 18 of the 41 test files use something JVM-only. That is mostly `java.io.File`
(`LineEndingsTest`, `DifficultyCurveTest`, `FeatherPlacementTest`), `java.security.MessageDigest`
(the golden hashes in `PowerUpsTest`, `StageBackdropTest`, `StageLookTest`), `java.time`
(`DailyTest`) and `"%.1f".format`. The tests use `kotlin.test` (no file imports `org.junit`), so
the other 23 files move to `commonTest` as they are. **iOS-0 also writes a common SHA-256 helper**
(about 60 lines) so the three golden-hash files move to `commonTest` too (reading level files through the row-2 loader): they are what proves
the fingerprint text and the `sin`/`cos` results are the same on iOS. The remaining 15 (files,
`java.time`, generators) stay in `jvmTest`.

**One real risk: `sin`/`cos`.** `Motion.kt` places pendulums, gears, maces, bosses and more
with `kotlin.math.sin`/`cos` (e.g. `Motion.kt:20`, `:55`, `:71`, `:1022`). On the JVM these call
`Math.sin`. On iOS they call the system maths library. The two may differ in the last bit, so a
hitbox could be a hair off and a replay or golden hash could change. Phase 0 runs the golden-hash
and determinism tests on the iOS simulator to find out. If they differ, the fix is a small
table- or polynomial-based `sin`/`cos` in `:core`, used on both platforms (that would change
Android's numbers once too, so the target times and golden hashes would be regenerated together).

### 1.2 `:app`: 107 files, 26,231 lines; 19 touch Android

| Area | Files (lines) | Android API in use | Ports as |
|---|---|---|---|
| Drawing | `GameRenderer.kt` (4,914), `BackdropRenderer.kt` (137), 9 painters (2,874 lines): `ClockPainter` 514, `EndingPainter` 380, `GimmickPainter` 547, `MoonPainter` 265, `NightPainter` 263, `ReefPainter` 311, `RidePainter` 181, `SkyPainter` 223, `VolcanoPainter` 190 | `Canvas`, `Paint`, `Path`, `RectF`, `Bitmap`, `BitmapFactory`, `LinearGradient`/`RadialGradient`, `PorterDuff*`, `LightingColorFilter`, `Matrix` | moved and re-pointed at `Gfx` (§2) |
| Pixel art | `art/` 25 files (6,046) | **none**: sprites are strings, palettes are ARGB ints | shared, with small swaps. `java.lang.Math` calls (`floorMod` on 20 lines, mostly in `BackdropArt.kt`; `pow`/`sqrt`/`cbrt` in `ByrdmanSprites.kt:194-205`, `:268`, `BackdropArt.kt:81` and `EventDecor.kt`; `sin`/`cos`/`PI` in `ReefSprites`, `StarArt` and `FeatherArt`) become `mod` and `kotlin.math`, which has `cbrt`. `String(CharArray)` (8 lines, e.g. `ClockSprites.kt:70`, `NightSprites.kt:70`) becomes `concatToString()`. `pow`/`cbrt` may round a colour a hair differently on iOS, and an art golden test would show it |
| Menus and rules | `ui/` 50 files (8,519) | **none** (`Menu`, `ParentGate`, `FullFlightRules`, `Progress`, `Settings`, `Ghosts`, …) | shared, but with more JVM-only spots than `:core` (iOS-1's work). **`java.time`** is used in 5 files (`BonusRecord`, `DailyRecord`, `Events`, `Ghosts`, `Menu`), including `DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)` (`DailyRecord.kt:226`) and `MonthDay`/`TextStyle` (`Events.kt`). `kotlinx-datetime` has neither, so the day and month names are written by hand. Also: `TreeMap`/`TreeSet` (`BonusRecord.kt`, `Events.kt:202`), `sortedSetOf` (`Progress.kt:86-87`, the `_iron` and `_timeStars` sets the save encoder writes at `:222`; `Birds.kt:22`; `Events.kt:203`) and `sortedMapOf` (`RemixRecord.kt:49`, remix bests), all JVM-only; `toSortedMap()` (`Progress.kt:221`, **the save encoder**; `FeatherRecord.kt:157`; `GoalsLayout.kt:169`); `java.lang.Long.toHexString`/`parseUnsignedLong` (`Ghosts.kt:44`, `:71`), `Long.bitCount` (`Goals.kt:228`) and `Integer.toHexString` (`FeatherRecord.kt:218`); `String.format` (`Ghosts.kt:221`, `RemixRecord.kt:99`); `Math.abs`/`round`/`pow` (`ButtonText`, `HudLayout`, `Cues`, `TextFit`); `@Volatile` (`Menu.kt`, `Ghosts.kt`); `java.io.File` and an `Executor` (`Ghosts.kt:11-14`); and `System.nanoTime()` for remix seeds (`Menu.kt:755`). As in §1.1, the save and stamp text (`Progress` with its sorted sets, `Birds`, `Events`, `RemixRecord`, `Ghosts`, `FeatherRecord`) must stay byte-identical, and unsigned hex needs `toUInt()`/`toULong()` |
| Input | `TouchInput.kt` (211), `KeyRouter.kt`, `MenuTaps.kt`, `FrameBlend.kt` (no Android); `GameView.kt` (1,097: `SurfaceView`, `MotionEvent`, a game-loop `Thread`, `SystemClock`); `GameKeys.kt` (`KeyEvent`) | `MotionEvent`, `SurfaceHolder.lockCanvas` | the logic is shared. iOS gets its own pointer events and frame clock (§2) |
| Audio | `audio/AudioPlayer.kt` (468: `SoundPool` for effects, two `MediaPlayer`s for gapless crossfaded music, audio focus); `SoundMap.kt`, `FocusKeeper.kt` (no Android) | `SoundPool`, `MediaPlayer`, `AudioManager` | rewritten for iOS with `AVAudioEngine`. The 43 `.ogg` files (18 MB) need converting: **iOS can't decode Ogg Vorbis** ([Apple forums](https://developer.apple.com/forums/thread/668439)), so a build step makes AAC/CAF copies |
| Haptics | `feel/Haptics.kt` (98) | `Vibrator`, `VibrationEffect` | rewritten with `UIImpactFeedbackGenerator` (small) |
| Saves | `MainActivity.kt:75`, `:93`, `:101`, `:145`, `:354` (`getSharedPreferences`); `billing/PrefsKeyValue.kt` (17); `res/xml/backup_rules.xml`, `data_extraction_rules.xml` | `SharedPreferences` | the **save text format is already Android-free** (`Progress.encode/decode`, `Settings`, `ParentGate.encode`), apart from the swaps in the row above. iOS stores the main save (the strings in `byrdman.xml`) in `NSUserDefaults`, which iCloud and device backups include. Android keeps `full_flight.xml`, `supporter_pack.xml` and `grown_up_check.xml` **out of backup** (`backup_rules.xml`), and `NSUserDefaults` can't leave out single keys. So on iOS the unlock cache and the grown-up check's state (misses, wake time and pending question; `MainActivity.kt:141-156`) go in their own files marked `isExcludedFromBackup`, and the unlock is still re-checked with StoreKit. The lockout needs a clock that keeps counting while the phone sleeps, like Android's `elapsedRealtime`: use `mach_continuous_time`, not `systemUptime`. `KeyValue` (`billing/Store.kt:58`) is already the right interface |
| Billing | `billing/` 8 files (801): `PlayStore.kt` (194, Play Billing) and `PurchaseSignature.kt` (`java.security`) are Android-only. `Store`, `OneTimeProduct`, `FullFlight`, `StoreRouter`, `SupporterPack` are pure | Play Billing 8.3.0 | iOS adds a `StoreKitStore` that implements `Store` (§4) |
| Lifecycle | `MainActivity.kt` (440), `SafeInsets.kt` (37) | `Activity`, `WindowInsets`, `Handler`, intents (privacy link at `MainActivity.kt:183`) | rewritten as the iOS shell (§5, batch iOS-4) |
| Assets and fonts | `assets/kenney/*.png` (3 sprite sheets, 14 KB), `assets/licences.txt`, `assets/audio/` | `AssetManager` (`GameRenderer.kt:4910`) | bundled into the iOS app. **No custom fonts** (no `Typeface` use), so text is drawn in the system font: Roboto on Android, San Francisco on iOS. `ui/TextFit.kt` already measures text before fitting it, so labels re-fit, but every screen needs a visual check |

Counts (from `grep -rlE '^import (android|androidx|com\.android)'` over `app/src/main`): 19 files
import Android and 88 don't. Draw-call counts over the renderer and painters: `drawRect` 95,
`drawCircle` 75, `drawLine` 45, `drawRoundRect` 43, `drawBitmap` 35, `drawText` 25, `drawPath`
15, `drawOval` 9, `drawArc` 4, plus `Paint(` 60, `Path(` 26, `Bitmap.createBitmap` 20, shaders 25,
colour filters/xfermodes 18, `measureText` 29, `save`/`restore` 25/27.

`:app`'s JVM tests: 91 files, of which only 2 import Android. Most test the pure `ui/` and
`billing/` logic, so they move with it and run on both platforms.

---

## 2. Approach options

### A. KMP + Compose Multiplatform on iOS, behind a `Gfx` interface (recommended)

- Turn `:core` into a KMP module (`jvm()` for Android and the CLI, plus `iosArm64()` and
  `iosSimulatorArm64()`). Add a shared module (call it `:game`) for the pure `ui/`, `art/` and
  billing logic and for the renderer.
- Define a small `Gfx` interface for what the renderer actually uses: rectangles, round rects,
  circles, ovals, arcs, lines, paths, images from ARGB pixels, text with measuring,
  save/restore/translate/scale/rotate/clip, linear and radial gradients, and a tint filter. That
  is about 25 methods.
- **Android:** `AndroidGfx` wraps the existing `android.graphics.Canvas`. `GameView`, its
  `SurfaceView` and its loop thread stay exactly as they are, so Android behaviour doesn't change.
- **iOS:** Compose Multiplatform hosts one full-screen `Canvas`. On iOS,
  `drawIntoCanvas { it.nativeCanvas }` gives a Skia canvas (`org.jetbrains.skia.Canvas`) whose
  calls (`drawRect`, `drawRRect`, `drawCircle`, `drawPath`, `drawImageRect`, `Paint`,
  `Shader.makeLinearGradient`) map almost one for one onto Android's. `SkiaGfx` implements `Gfx`
  over it. Compose also gives the frame clock (`withFrameNanos`), pointer input and safe-area
  insets.
- **How much moves versus is rewritten:**
  - **Moves as is:** `:core`, `art/`, `ui/`, the pure billing, input and blend logic. That is
    about 16,000 of `:app`'s 26,231 lines plus all of `:core`.
  - **Moves with mechanical edits:** `GameRenderer` plus the painters and `BackdropRenderer`
    (~7,900 lines). Each `canvas.drawX(…, paint)` becomes `g.drawX(…, style)`. The drawing logic,
    coordinates and colours don't change. About 350 call sites.
  - **New for iOS:** the shell, `SkiaGfx`, StoreKit, audio, haptics and saves. Roughly
    1,500–2,500 lines of Kotlin, plus a few hundred lines of Swift (StoreKit 2 is a Swift-only
    API; see §4).
- Why: one renderer, so a new world or boss is drawn once and appears on both phones. Compose
  for iOS has been **Stable since 1.8.0 (May 2025)**
  ([JetBrains](https://blog.jetbrains.com/kotlin/2025/05/compose-multiplatform-1-8-0-released-compose-multiplatform-for-ios-is-stable-and-production-ready/)).
  The current release is **1.13.0**, it supports iOS 14 and later
  ([compatibility page](https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html)),
  and Kotlin's current stable release is **2.5.0** (2026-12-02;
  [releases](https://kotlinlang.org/docs/releases.html)). The repo is on Kotlin 2.4.21.

### B. KMP `:core` (and `ui/`) plus a native SwiftUI/SpriteKit shell

- The shared Kotlin is exported as an iOS framework, and Swift draws everything.
- **Rejected:** the ~7,900 lines of drawing code would be rewritten in Swift, a language the
  repo doesn't use, and kept in step with the Kotlin renderer by hand after every content
  batch. SpriteKit is built for sprite nodes, but this renderer draws its art procedurally each
  frame. Its only gain over A is a slightly more native feel, which a full-screen game doesn't
  need.

### C. Other engines (ruled out)

- **Unity, Godot, Flutter:** a full rewrite in C#, GDScript or Dart, which throws away the
  tested Kotlin sim and its 14,000 lines of `:core` tests. Exporting to iOS still needs a Mac (Xcode).
- **libGDX (iOS via RoboVM/MobiVM):** keeps JVM Kotlin, but the renderer would still be
  rewritten against libGDX's API. Its iOS backend is a community-kept fork, and building still
  needs a Mac ([libGDX on iOS guide](https://medium.com/p/deploying-your-libgdx-game-to-ios-in-2019-8d3796410d82),
  [MobiVM](https://github.com/MobiVM/robovm/wiki)).
- **KorGE** (a Kotlin multiplatform game engine): also a renderer rewrite against its own scene
  API, with a much smaller community than Compose.

---

## 3. Building without a Mac

The hard limit: **Kotlin/Native can build final iOS apps, and run iOS tests, only on a macOS
host.** The official target-support page says "Building final binaries for Apple targets on
Linux and Windows is also not possible", and that `iosArm64` tests run "only on the macOS ARM64
host" ([Kotlin/Native target support](https://kotlinlang.org/docs/native-target-support.html)).
Windows **can** compile Apple-target libraries (`.klib`) when there is no cinterop, so the
self-hosted Windows runner can catch "this code isn't common Kotlin" errors early, but it can't
produce the app or run its tests.

| Option | What you get (checked 2026-12-04/05) | Fits Byrdman? |
|---|---|---|
| **Codemagic free tier** | **500 macOS M2 minutes a month**, 1 build at a time; then $0.095/min pay-as-you-go ([pricing](https://codemagic.io/pricing/)). Automatic iOS signing with an App Store Connect API key: it fetches profiles and can create certificates ([signing docs](https://docs.codemagic.io/yaml-code-signing/signing-ios/)). Uploads to App Store Connect and `submit_to_testflight: true` ([publishing docs](https://docs.codemagic.io/yaml-publishing/app-store-connect/)). Post-processing (the TestFlight hand-off) uses no build minutes. | **Yes: the recommended builder.** At a guessed 15–25 minutes a build, that is 20–30 iOS builds a month for free |
| **GitHub Actions macOS runners** | Billed per minute: **$0.062/min** for the standard 3–4 core macOS runner, against $0.006 for Linux and $0.010 for Windows, so about 10× Linux ([runner pricing](https://docs.github.com/en/billing/reference/actions-runner-pricing)). GitHub Free includes **$12 a month** of compute for private repos, and macOS minutes draw it down at the macOS rate, which is about 194 macOS minutes. Standard runners are free in **public** repos ([Actions billing](https://docs.github.com/en/billing/concepts/product-billing/github-actions)). `jaypetez/byrdman` is private. | **No, as the main route.** The allowance already ran out once, and macOS burns it 10× faster |
| **Bitrise Hobby (free)** | 500 build minutes a month on Linux or macOS (M2 Pro Medium); 1 private app; 90-minute build limit; a credit card is needed to verify. Starter is $89/month billed yearly ([pricing](https://bitrise.io/pricing)) | A workable backup to Codemagic. Its KMP/Gradle support is less turnkey |
| **MacinCloud** | A remote Mac desktop. Third-party listings (the official page didn't load) give pay-as-you-go from about $1/hour, managed plans from ~$25–29/month and dedicated Macs from ~$49–125/month ([listing, Oct 2026](https://freedom251.com/apps/macincloud/); [GreenMini comparison, Jun 2026](https://www.greenmini.nl/compare/macincloud-alternative/); [plan help](https://macincloud.freshdesk.com/support/solutions/articles/8000044699-macincloud-s-managed-server-plan)). Only dedicated plans give admin rights. Trustpilot has billing complaints | Only for one-off Xcode work (e.g. a StoreKit problem CI can't explain) |
| **AWS EC2 Mac** | Dedicated hosts (M1 `mac2.metal`, M2, M4 and more) with a **24-hour minimum allocation** because of Apple's macOS licence ([AWS](https://aws.amazon.com/ec2/instance-types/mac/)). `mac2.metal` is about **$0.65/hour**, so at least ~$15.60 per use ([runs-on listing](https://go.runs-on.com/instances/ec2/mac2)) | No: costly for a hobby project, and it needs AWS skills |
| **Used M1 Mac mini (8 GB/256 GB)** | About **$240–330** used: eBay sold listings around $240–250, a dealer at $330 ([eBay](https://www.ebay.com/itm/156955506180), [dealer](https://ubbcentral.com/store/item/USED-Apple-Mac-mini-M1-8GB-RAM-256GB-SSD-A2348_145760632181.html)). It runs current macOS, so current Xcode, and could also be a self-hosted runner | Optional, later: buy it if Codemagic minutes or debugging become the bottleneck |

**Signing and uploading from CI.** The owner creates one **App Store Connect API key** (App
Manager role) in App Store Connect. Codemagic then signs and uploads the build automatically. The
alternative is **fastlane match**, which keeps the certificates encrypted in a private git repo
and also accepts an API key (`api_key_path`), but it installs into the macOS Keychain, so it too
runs only on the cloud Mac ([fastlane match](https://docs.fastlane.tools/actions/match/)).
Codemagic's built-in signing is simpler, so use it.

**SDK rule.** Since **2026-04-28**, App Store Connect accepts only builds made with **Xcode 26
or later and the iOS 26 SDK** ([Apple](https://developer.apple.com/news/upcoming-requirements/?id=04282026a)).
Cloud Macs track this. A bought Mac must be able to run the current Xcode (an M1 can).

---

## 4. Apple requirements, mapped to what Byrdman already has

| Requirement | What Apple says | Byrdman today | Work for iOS |
|---|---|---|---|
| **Developer Program** | **$99 a year** (or local price) to put apps on TestFlight and the App Store ([enrollment](https://developer.apple.com/support/enrollment/)) | none | the owner enrols |
| **Testing on a real device** | TestFlight: up to 100 internal and 10,000 external testers. The first external build goes through beta review. Builds expire after **90 days**. Testers install with the TestFlight app ([TestFlight overview](https://developer.apple.com/help/app-store-connect/test-a-beta-version/testflight-overview)). With no Mac, there is no simulator and no cable install: **TestFlight is the only way to play it** | Play closed test running | the owner needs an iPhone. CI runs the simulator tests |
| **Kids Category: 1.3** | "These apps must not include links out of the app, purchasing opportunities, or other distractions to kids unless reserved for a designated area behind a parental gate." It "may not send personally identifiable information or device information to third parties", and "should not include third-party analytics or third-party advertising" ([guidelines](https://developer.apple.com/app-store/review/guidelines/)). Age bands: 5 and under, 6–8, 9–11 ([kids apps](https://developer.apple.com/app-store/kids-apps/)) | `ParentGate` guards **the BUY tap** (`FULL_FLIGHT`, `SUPPORTER`; `Menu.kt:1331`, `:1349`), **erasing progress** and **the only link out** (the privacy policy) (`ui/ParentGate.kt`). No ads, no analytics, no network of our own (`NoNetworkTest`). **But the offer screens themselves are not gated:** the paywall (offer, price, BUY) opens **on its own** after the World 2 boss (`Menu.kt:1565-1570`, through the Glimpse screen), and with one tap from locked world cards (`:1387`), Settings › Full Flight (`:1388`), REMIX (`:1486`) and the Support screen (`:1389`). Play doesn't require a gate at all, so this was never designed against Apple's stricter wording | **Work for a Kids Category listing (iOS-5):** put the paywall and Support screens behind the gate, so the gate comes *before* any price is shown, and don't open the paywall by itself on iOS. A locked card can show "Ask a grown-up" and go to the gate first. **Review risk:** the gate asks times tables up to 9×9 and sums of two-digit numbers (`ParentGate.kt:47-58`), which many 9–11 year olds can answer. Apple asks for "adult-level tasks" but sets no difficulty bar, and arithmetic gates are common in approved Kids apps, so this is a risk, not a known rejection. Fallback if review objects: harder questions on iOS (e.g. three-digit sums, or numbers written as words) |
| **Kids: 5.1.4** | Apps for kids "should not include third-party analytics or third-party advertising". Kids Category apps need a privacy policy. Kids terms ("For Kids") in the listing are reserved for the Kids Category (2.3.8) | privacy policy exists (Play listing) | same policy URL. Its text needs an iOS paragraph (StoreKit instead of Play Billing) |
| **Privacy nutrition label** | Declare data **you or third-party code** collect. "You are not responsible for disclosing data collected by Apple" ([app privacy details](https://developer.apple.com/app-store/app-privacy-details/)) | Play Data safety: "No" (owner, 2026-12-04), with the open question about Play Billing's diagnostics (`research/DATA-SAFETY.md`) | **"Data Not Collected"** fits more cleanly than on Android: iOS has no Play Billing Library, and StoreKit is Apple's own. The iOS build must add no SDK that sends anything |
| **Privacy manifest (`PrivacyInfo.xcprivacy`)** | "Starting May 1, 2024, apps that don't describe their use of required reason API in their privacy manifest file aren't accepted by App Store Connect." `UserDefaults` needs reason `CA92.1`, and boot-time clocks (`systemUptime`, `mach_absolute_time`) need `35F9.1` ([Apple](https://developer.apple.com/documentation/bundleresources/describing-use-of-required-reason-api)) | Android has no equivalent | **iOS-3/iOS-4:** ship a manifest that declares `UserDefaults` (saves), the boot-time clock (the grown-up check's lockout) and file timestamps (`NSPrivacyAccessedAPICategoryFileTimestamp`, reason C617.1: `Ghosts.kt:153` prunes old daily ghosts by modification time; or the iOS ghost store orders by the date in the key instead), with no tracking and no collected data types. The final list comes from what the built app and its libraries actually call: App Store Connect's upload warnings name any that are missing. Ship it whatever the clock design: the Kotlin/Native runtime or Compose may call these APIs too. Without it, the first TestFlight upload is refused |
| **Export compliance and EU trader status** | Every build answers the encryption question. Setting `ITSAppUsesNonExemptEncryption` to `NO` in `Info.plist` answers it for good ([Apple](https://developer.apple.com/documentation/bundleresources/information-property-list/itsappusesnonexemptencryption)). Selling in the EU needs a Digital Services Act trader declaration in App Store Connect ([Apple](https://developer.apple.com/help/app-store-connect/manage-compliance-information/manage-european-union-digital-services-act-trader-requirements)) | Play has its own versions, already done | `ITSAppUsesNonExemptEncryption = NO` in iOS-4 (the app uses only Apple's HTTPS, inside StoreKit). The owner fills in the DSA trader form in iOS-7. As an individual trader, the owner's contact details are shown in the EU store |
| **StoreKit 2, a non-consumable, and Restore** | 3.1.1: "you should make sure you have a restore mechanism for any restorable in-app purchases" ([guidelines](https://developer.apple.com/app-store/review/guidelines/)). StoreKit 2: `Product.purchase()`, `Transaction.currentEntitlements` (what the player owns) and `AppStore.sync()` (the Restore button) | Full Flight is a one-time product behind the `Store` interface. A **RESTORE** button already exists on the paywall and in Settings (`ui/FullFlightRules.kt:154`, issue #218). The unlock is re-checked with the store on every resume | `StoreKitStore` implements `Store`. StoreKit 2 is Swift-only (async/await), so a ~150-line Swift class does the store work and Kotlin calls it through an interface. Play's acknowledge step becomes `transaction.finish()`. "Ask to Buy" (a parent approves later) maps to the existing "pending" answer |
| **Age rating questionnaire** | New tiers 4+, 9+, 13+, 16+ and 18+, and a new set of required questions (in-app controls, capabilities, violence and more); answers were due by 2026-01-31 for existing apps ([Apple](https://developer.apple.com/news/?id=ks775ehf), [requirement](https://developer.apple.com/support/upcoming-requirements/requirement-20260131a)) | IARC on Play: cartoon violence Yes, digital purchases Yes (`PUBLISHING.md`) | answer the same way in App Store Connect. Expect **4+ or 9+** for cartoon violence |
| **Small Business Program** | 15% commission instead of 30% for developers under $1M a year; you apply ([Apple](https://developer.apple.com/app-store/small-business-program/)) | Play's 15% tier | the owner applies once enrolled |

**The gap to decide: the age range and the category.** Play declares a mixed audience: ages
6–8, 9–12, 13–15 and 16–17 (`PUBLISHING.md`). Apple's Kids Category has one band, picked once:
5 and under, 6–8, or 9–11. So no choice "matches" Play. The options are:

- **Kids Category, 9–11:** the listing can say it is for kids. The Kids rules (1.3: every
  purchase opportunity and link behind the gate; no third-party analytics or ads) then apply to
  **every later update, even if the category is dropped**. That's a one-way door. Byrdman meets
  the ads, analytics and link rules already, but the offer screens need the iOS-5 work in the
  1.3 row above.
- **Kids Category, 6–8:** the same rules, aimed at Play's youngest group. It undersells the
  game's later worlds, and the gate questions are a better fit for the age.
- **General Games listing:** no Kids rules beyond the law, and no "for kids" wording in the
  name, subtitle, screenshots or description (2.3.8). Least work, but parents searching the
  Kids section won't find it.

Decision 3 below.

---

## 5. Phased plan, as batches

Each batch is one `/batch-pr` PR. The sizes are rough: S is under a day of agent work, M is 1–2
days, L is 3–5 days. The Android build and its tests stay green after every batch. CI adds one
Codemagic workflow for the iOS side, triggered only by iOS-related paths so its minutes last.

| Batch | What | Size | Needs the owner |
|---|---|---|---|
| **iOS-0: prove `:core` ports** | Make `:core` a KMP module (`jvm` + `iosArm64` + `iosSimulatorArm64`). Fix the 10 spots in §1.1, keeping the printed text identical. Write a common SHA-256 test helper, and move 26 test files (the 23 plus the three golden-hash files) to `commonTest`. Add a Codemagic workflow that runs `:core:iosSimulatorArm64Test` (no signing needed). Add a Windows-runner check that compiles the iOS `.klib`. **Pass mark:** every `commonTest` test passes on both the JVM and the iOS simulator (the golden hashes included, with the same expected values), and the JVM-only rest still passes on the JVM | M | a free Codemagic account linked to GitHub (one click). **No Apple account** |
| iOS-1: shared game logic | New KMP module `:game` with `ui/`, `art/`, the pure billing logic, `TouchInput`, `KeyRouter`, `MenuTaps`, `FrameBlend` and `LaunchRequest`. `java.time` becomes `kotlinx-datetime`. `Ghosts`' file I/O goes behind an interface. `:app` depends on `:game`. Most of the 89 Android-free JVM test files move to `commonTest` | M–L | none |
| iOS-2: the `Gfx` interface | Write `Gfx`, port `GameRenderer`, the painters and `BackdropRenderer` to it, and add `AndroidGfx`. **Android must look identical**: compare device screenshots before and after on a `google_apis` AVD (the `aosp_atd` AVDs draw black). Probably split into 2a (interface and `GameRenderer`) and 2b (the painters) | L (×2) | none |
| iOS-3: iOS shell (simulator) | The Compose Multiplatform iOS app: `SkiaGfx`, the frame loop on `withFrameNanos` with the sim's fixed step, touch, safe area, pausing on background, saves in `NSUserDefaults` (the unlock cache and the gate state in files kept out of backup, §1.2), the gate clock on `mach_continuous_time`, the privacy manifest (§4), the Kenney PNGs. Codemagic builds it for the simulator and saves screenshots from it, so the owner can review the look without a Mac | L | none yet |
| iOS-4: first TestFlight build | Signing through the App Store Connect API key, a bundle ID, an app record, `ITSAppUsesNonExemptEncryption = NO` and an internal TestFlight group. The game is playable with no store and no sound | S–M | **Apple Developer Program ($99)**, the API key, an **iPhone** |
| iOS-5: StoreKit 2 | `StoreKitStore` (the Swift bridge), Full Flight product, Restore through `AppStore.sync()`, "Ask to Buy" handled as pending, tested in the App Store sandbox through TestFlight. If decision 3 is a Kids Category: the gate moves in front of the paywall and Support screens on iOS, and the boss paywall stops opening by itself (§4, 1.3 row) | M–L | Paid Apps agreement, tax and banking in App Store Connect, creating the product, a sandbox tester |
| iOS-6: audio and haptics | Convert the 43 `.ogg` files to AAC/CAF at build time. Effects and music on `AVAudioEngine`, keeping the gapless loops (#158), the crossfades and the silent switch (ambient session). Haptics on `UIImpactFeedbackGenerator` | M | a listening check on the iPhone |
| iOS-7: store listing and closed test | Privacy label "Data Not Collected", the age rating questions, the Kids Category decision, the EU DSA trader form, the privacy-policy iOS paragraph (privacy and legal review), screenshots, and an external TestFlight group (beta review). The `/kids-compliance` reviewers run on it | S–M | **all the App Store Connect forms**, testers |

The App Store submission comes after the closed test, the same way Play's production access
follows its closed test.

---

## 6. Costs

| Item | One-time | Yearly | Notes |
|---|---|---|---|
| Apple Developer Program | – | **$99** | required for TestFlight and the store |
| Codemagic | – | **$0** | free 500 macOS minutes a month. If exceeded, $0.095/min (100 extra minutes = $9.50) |
| GitHub Actions | – | $0 | the iOS builds don't run there. The Windows runner keeps doing Android |
| iPhone for testing | $0 if the owner has one; a used one is roughly $100–200 (estimate, not checked) | – | any iPhone that runs iOS 26 |
| Used M1 Mac mini (optional) | ~$250–330 | – | only if the cloud becomes the bottleneck |
| Apple's commission | – | 15% of sales | Small Business Program |
| **Minimum total** | **$0** | **$99** | |
| With an optional Mac | ~$250–330 | $99 | |

---

## 7. Risks

- **Renderer speed on Skia/iOS.** The renderer draws procedurally every frame (≈350 call
  sites, gradients, colour filters, paths). Skia on Metal is fast, but Compose on iOS adds a
  layer, and iPhones with ProMotion run at 120 Hz. *Mitigation:* iOS-3 includes a frame-time
  readout on the busiest stages (bosses, Night city, Reef). Keep the cached backdrops
  (`art/BackdropCache.kt`) and sprite bitmaps, and cap the frame rate at 60 if needed.
- **How mature Kotlin/Native and Compose are.** Both are stable: Compose for iOS since 1.8.0
  (May 2025), and the current versions are Compose Multiplatform 1.13.0 and Kotlin 2.5.0
  (checked 2026-12-05; links in §2). The weak spots are tooling: there is no debugger without
  a Mac, iOS build errors only show up in cloud logs, and every Kotlin upgrade now also has to
  pass the iOS build. *Mitigation:* pin versions in `libs.versions.toml`, upgrade Kotlin and
  Compose together, and let Dependabot's bumps run the iOS workflow.
- **Floating-point drift** (`sin`/`cos`, §1.1). This could change hitboxes or golden hashes on
  iOS. iOS-0 finds out before anything else is built.
- **One save format on two platforms.** The save strings (`Progress`, `Settings`, the resume
  point, ghosts) are encoded by shared code, so the format can't drift between platforms. But
  a version bump now has to migrate on both. Saves don't move between an Android phone and an
  iPhone (there is no account or cloud sync), so there is no cross-device compatibility to keep.
  *Rule:* the migration tests live in `commonTest`, so they run on both platforms. Like Android,
  the iOS unlock cache must not be trusted on its own: it is re-checked with StoreKit on launch.
- **Keeping both platforms' tests green.** Every content batch would now need an iOS run too.
  *Mitigation:* run the iOS workflow only when `:core`/`:game`/iOS paths change, and run it on
  merges to main. If the free minutes run out, the cost is about $10 per 100 minutes. Keep the
  Android gates as they are.
- **Audio.** Ogg doesn't play on iOS, and AAC adds silence at the start of each file
  ("encoder priming") that can break seamless loops. *Mitigation:* use CAF or PCM for the music
  loops, or decode into `AVAudioPCMBuffer`s.
- **Text looks different** (Roboto versus San Francisco). *Mitigation:* the iOS-3 screenshot
  review, and `TextFit`. If needed, ship one free-licensed font on both platforms.
- **Kids Category review.** Apple may judge the ungated offer screens or the arithmetic gate
  too weak for a Kids app (§4, 1.3 row). *Mitigation:* the iOS-5 gate changes, and a harder
  iOS-only gate question kept ready as a fallback.
- **Owner time.** The Apple forms (agreements, tax, IAP setup, privacy label, age rating,
  EU trader status) take an afternoon or two, much like Play Console.

---

## 8. Decisions for the owner

1. **When to start?** *Recommended:* after the Android production launch is stable. Phase 0
   (iOS-0) can run any time, though: it needs no Apple account, changes nothing players see,
   and settles whether the port works.
2. **Which builder?** *Recommended:* Codemagic's free tier, with the App Store Connect API key
   for signing and TestFlight. No Mac for now. Revisit a used M1 Mac mini only if the minutes or
   debugging become the bottleneck.
3. **Kids Category on iOS, and which band?** Play's audience (6–8 up to 16–17) has no exact
   match on Apple (§4). *Recommended:* **Kids Category, ages 9–11**, so the listing can say it
   is for kids, **provided the owner accepts the iOS-5 gate work**: the grown-up check comes
   before any price is shown, and the paywall never opens by itself. Byrdman already meets the
   no-ads, no-analytics and link rules. The Kids rules then hold for every later update, a
   one-way door that matches how the game is built anyway. If the owner doesn't want that
   work or that commitment, list it under **Games** instead, without "for kids" wording.
4. **Same price?** *Recommended:* **yes, $4.99 Full Flight** as a non-consumable, Worlds 1–2
   free, the same as `research/MONETIZATION.md`. Keep the Supporter Pack off on iOS too.
5. **Rendering approach?** *Recommended:* **option A** (KMP + Compose on iOS behind `Gfx`, with
   Android's `SurfaceView` untouched), not a Swift rewrite.
6. **Does the owner have an iPhone?** *Recommended:* if not, a used iPhone that runs iOS 26 is
   enough. It's needed from iOS-4.

---

## Sources

- Kotlin/Native target support (macOS host needed for Apple binaries and tests): https://kotlinlang.org/docs/native-target-support.html
- Kotlin releases (2.5.0, 2026-12-02): https://kotlinlang.org/docs/releases.html
- Compose Multiplatform compatibility (1.13.0, iOS 14+): https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html
- Compose for iOS Stable (1.8.0): https://blog.jetbrains.com/kotlin/2025/05/compose-multiplatform-1-8-0-released-compose-multiplatform-for-ios-is-stable-and-production-ready/
- Codemagic pricing: https://codemagic.io/pricing/ · iOS signing: https://docs.codemagic.io/yaml-code-signing/signing-ios/ · App Store Connect publishing: https://docs.codemagic.io/yaml-publishing/app-store-connect/
- GitHub Actions runner pricing: https://docs.github.com/en/billing/reference/actions-runner-pricing · Actions billing: https://docs.github.com/en/billing/concepts/product-billing/github-actions
- Bitrise pricing: https://bitrise.io/pricing
- MacinCloud (third-party listings; official page didn't load): https://freedom251.com/apps/macincloud/ · https://www.greenmini.nl/compare/macincloud-alternative/ · https://macincloud.freshdesk.com/support/solutions/articles/8000044699-macincloud-s-managed-server-plan
- AWS EC2 Mac: https://aws.amazon.com/ec2/instance-types/mac/ · price listing: https://go.runs-on.com/instances/ec2/mac2
- Used M1 Mac mini: https://www.ebay.com/itm/156955506180 · https://ubbcentral.com/store/item/USED-Apple-Mac-mini-M1-8GB-RAM-256GB-SSD-A2348_145760632181.html
- fastlane match: https://docs.fastlane.tools/actions/match/
- Apple SDK minimum (Xcode 26, 2026-04-28): https://developer.apple.com/news/upcoming-requirements/?id=04282026a
- Apple Developer Program enrollment ($99): https://developer.apple.com/support/enrollment/
- TestFlight overview: https://developer.apple.com/help/app-store-connect/test-a-beta-version/testflight-overview
- App Review Guidelines (1.3, 3.1.1, 5.1.4, 2.3.8): https://developer.apple.com/app-store/review/guidelines/
- Kids apps (parental gates, age bands): https://developer.apple.com/app-store/kids-apps/
- App privacy details: https://developer.apple.com/app-store/app-privacy-details/
- Age ratings update: https://developer.apple.com/news/?id=ks775ehf · https://developer.apple.com/support/upcoming-requirements/requirement-20260131a
- Small Business Program: https://developer.apple.com/app-store/small-business-program/
- Required-reason APIs and the privacy manifest: https://developer.apple.com/documentation/bundleresources/describing-use-of-required-reason-api
- Export compliance key: https://developer.apple.com/documentation/bundleresources/information-property-list/itsappusesnonexemptencryption
- EU Digital Services Act trader requirements: https://developer.apple.com/help/app-store-connect/manage-compliance-information/manage-european-union-digital-services-act-trader-requirements
- Ogg Vorbis not supported on Apple platforms: https://developer.apple.com/forums/thread/668439
- libGDX iOS: https://medium.com/p/deploying-your-libgdx-game-to-ios-in-2019-8d3796410d82 · https://github.com/MobiVM/robovm/wiki

## Decision

None yet: this is research for the owner. The decisions are §8. Until the owner answers, the
working recommendation is option A, Codemagic, and Phase 0 after the Android launch.
