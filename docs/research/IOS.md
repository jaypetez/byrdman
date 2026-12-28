# Byrdman on iOS and iPadOS (2026-12-05, revised 2026-12-09)

Research for bringing Byrdman to iPhone and iPad, and the decisions the owner took from it. The
first version (2026-12-05) recommended Compose Multiplatform and Codemagic. The owner settled the
plan on 2026-12-09 in a grilling session (issue #25) and chose differently: a shared Kotlin engine
that writes a **draw list**, drawn on iOS by **Swift + Metal**, built on **GitHub's macOS
runners**, with **iPad** in scope. This revision records those 17 decisions with their sources.
The owner has no Mac. Prices and limits were checked on the web on 2026-12-04/05 and the new
sources on 2026-12-09; each is linked where it is used and listed at the end. Not legal advice.

## Summary

- **Architecture.** Gameplay, menus, rules, art and the renderer's logic become one shared Kotlin
  engine (`core/` and `engine/`). Each frame the engine writes a pre-allocated draw list. iOS
  draws it with Swift + Metal; Android replays it on its existing Canvas, so Android looks the
  same (#30 must produce pixel-identical screenshots). The thin native shells (window, frame
  clock, input, store, audio, haptics) are Swift on iOS and the current Kotlin on Android.
- **Why not Compose Multiplatform.** Compose draws through Skia, which compiles GPU shaders at run
  time; that is the stutter Flutter built Impeller to remove (§2.3). Compose also owns the frame
  clock, and a 120 Hz action game needs its own frame pacing.
- **The game rules come across almost untouched.** `:core` needs 9 one-line swaps, one small
  `expect` and one file move (§1.1). Of `:app`'s 107 files, 88 use no Android API (§1.2).
- **Building without a Mac.** The repo has been public since 2026-12-09, and standard
  GitHub-hosted runners, macOS included, are free and unlimited for public repos. CI builds and
  tests iOS on them. TestFlight uploads run from a protected `testflight` environment: main
  only, owner approval. The owner tests on their iPhone through TestFlight.
- **Cost: $99 a year** (Apple Developer Program), from the first TestFlight batch (#34). CI is
  free. No Mac is needed.
- **Order:** #2 → Dependabot (Kotlin 2.5.0) → #26 → R1–R4 (#27–#30) → shared changes (#31, #32)
  → iOS batches (#33–#38). Android 1.0.1 (#24) ships from the current main before R1.

---

## Decisions (owner, 2026-12-09, issue #25)

| # | Decision | Choice | Where / sources |
|---|---|---|---|
| 1 | Renderer | The shared engine writes a **draw list** each frame (pre-allocated: atlas sprite, rect, circle, gradient, line, text). **iOS draws it with Swift + Metal** (shaders compiled at build time, sprites batched, our own frame pacing). **Android replays it on its Canvas**, unchanged. Compose Multiplatform / Skia rejected | §2, §3; #30, #33; [Impeller FAQ](https://github.com/flutter/flutter/blob/master/docs/engine/impeller/docs/faq.md), [Impeller](https://docs.flutter.dev/perf/impeller) |
| 2 | Text | One free-licensed **bitmap pixel font** in the atlas, on **both** platforms | §1.2 (Assets row); #31 |
| 3 | iOS language | **Swift** for the shell, Metal, StoreKit 2, audio and controllers. Swift calls Kotlin once per frame | §2.1, §3; #33 |
| 4 | Layout | The Gradle build moves to the repo root: `core/`, `engine/`, `androidApp/` (was `:app`), `iosApp/`, `docs/`. Package name, application id and save data unchanged | #27 |
| 5 | Timing | R1–R3 now (no behaviour change). R4 merges only with identical Android screenshots, never in a release week. Android 1.0.1 (#24) is uploaded from the current main before R1 | §7 |
| 6 | iOS CI | Free GitHub-hosted **macOS runners**. TestFlight uploads from a protected `testflight` environment (main only, owner approval). Fork PRs never see its secrets | §6; #34 |
| 7 | App Store | **Kids Category, ages 9–11** | §5; #38 |
| 8 | Grown-up check | The check comes **before any price is shown** and the paywall **never opens by itself**, on **both** platforms (Android in a normal update) | §5 (1.3 row); #32 |
| 9 | Price | As on Android: Worlds 1–2, 3-1 and seasonal events free; **$4.99 one-time Full Flight**; Supporter Pack off; Small Business Program | §5; `research/MONETIZATION.md`; #35 |
| 10 | Device | The owner has an iPhone (iOS 26) and enrols in the Developer Program ($99/yr) at the first TestFlight batch | §5, §8; #34 |
| 11 | OSS hygiene | SECURITY.md, Code of Conduct, issue and PR templates, sign-off check, topics, badge, stale notes | #26 |
| 12 | Old repo name | Reworded in the two skill files; history left alone | #26 |
| 13 | Order | #2 → Dependabot (Kotlin 2.5.0) → #26 → R1 → R2 → R3 → R4 → iOS batches | §7 |
| 14 | iPad windows | Resizable windows (iPadOS 26 deprecates the full-screen opt-out). **4:3 to 21:9 fills natively**; taller windows show the 4:3 game with themed bars; a minimum window size; pause on focus loss; re-layout mid-run | §4.3; #33; [TN3192](https://developer.apple.com/documentation/technotes/tn3192-migrating-your-app-from-the-deprecated-uirequiresfullscreen-key) |
| 15 | Controllers | GameController (pads and hardware keyboards) feeds the **same shared key routing as Android**. Touch buttons hide while a controller is in use; a trackpad click is a tap | §2.1; #37; [Game Controller](https://developer.apple.com/documentation/gamecontroller) |
| 16 | iPhone + iPad | **One universal app**: Full Flight bought on one unlocks the other. Saves stay **per device**; iCloud sync parked | §4.3; #35, #39 |
| 17 | iPad testing | No owner iPad: iPad **simulators in CI** (layout, screenshots, frame times) plus iPad owners in the external TestFlight test. No iOS release until **at least one tester has played on a real iPad** | §4.3; #33, #38 |

Standing constraints, unchanged: kids' audience, no ads, no analytics, no network of our own,
one-time purchase only.

---

## 1. Code inventory (from the repo at `9d95058`)

Counted on 2026-12-05 at `9d95058` in the owner's earlier private project, before the code was
open-sourced here (`dbf2541`). The code is the same, but line numbers have drifted since (e.g.
`Game.fingerprint()` is now at `Game.kt:2674`, `paidRides` at `:375`). It is still the porting
to-do list; R2 (#28) and R3 (#29) re-run the searches before they start.

### 1.1 `:core`: portable to Kotlin/Native, with 10 small fixes

**Done in R2 (#28).** `:core` is Kotlin Multiplatform (jvm, iosArm64, iosSimulatorArm64): the game in
`commonMain`, `Cli.kt` in `jvmMain`. Rows 1 and 3-10 are swapped as below (`Bits`, `SortedFloats`,
`sortedText()`, `floorMod`, `countOneBits`, `copyInto`, `kotlin.math.ceil`, `padStart` and
`toUInt().toString(16)`, `concatToString`); row 2 became generated code (`generateLevelText` compiles
`core/levels/*.txt` into `LevelText`, so iOS needs no bundle or resource loading); row 11 moved. The
iOS compile found one more kind of difference this table missed: **`Float.toString` itself differs**
(a tie between two shortest decimals), so every Float in the fingerprint prints through `Float.text`.
And the sin/cos drift of §3.2 was real: the sim uses `DetMath` ([KN-MATH.md](KN-MATH.md)). The
portable tests are in `commonTest` (test names lost their `,()#`, which Kotlin/Native rejects), with a
common SHA-256 (`Sha256`), `JavaRandom` and `parMap`; the file, `java.time` and generator tests and the
every-pair remix seam check stay in `jvmTest`, and 22 exhaustive content sweeps are `@JvmOnly` (skipped
on iOS, where `parMap` has one thread). CI's `core-ios` job runs `commonTest` on the simulator from the
optimised test binary: 586 tests (564 run, 22 skipped) in about 27 minutes.

`:core` is 23 source files (7,649 lines) and 41 test files (14,266 lines). It imports nothing
from Android. The JVM-only API uses found by the search below are listed here. None are deep:
each has a direct common-Kotlin replacement. R2's iOS compile is the final check on this list,
because a grep can miss JVM-only Kotlin calls (it missed rows 9 and 10 at first).

**Keep the text identical.** `Game.fingerprint()` prints `taken`, `defeated`, `paidRides` and the
sorted maps into a string that is hashed into ghost stamps (`ui/Ghosts.kt` `stampOf`) and
golden-hash tests, and `Remix.stamp` is stored with remix bests. A replacement that prints
differently would invalidate every saved ghost and remix best **on Android too**. So rows 1, 3,
8 and 10 must print exactly what the JVM printed (§3.2).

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
`by lazy` (`Content.kt:78` and others) needs no change: it is common Kotlin and thread-safe by
default (`LazyThreadSafetyMode.SYNCHRONIZED`). There is no `synchronized`, no `@Volatile`, no
reflection, no wall-clock time and no `java.util.Random` (`Rng` is our own SplitMix64).
`HashMap`/`HashSet` exist (`Game.kt:410-447`, `Content.kt:217`, `:243`), but every place their
order could matter sorts first, so their iteration order is never relied on.

**Tests.** 18 of the 41 test files use something JVM-only: mostly `java.io.File`
(`LineEndingsTest`, `DifficultyCurveTest`, `FeatherPlacementTest`), `java.security.MessageDigest`
(the golden hashes in `PowerUpsTest`, `StageBackdropTest`, `StageLookTest`), `java.time`
(`DailyTest`) and `"%.1f".format`. The tests use `kotlin.test` (no file imports `org.junit`), so
the other 23 files move to `commonTest` as they are. **R2 also writes a common SHA-256 helper**
(about 60 lines) so the three golden-hash files move to `commonTest` too (reading level files
through the row-2 loader). The remaining 15 (files, `java.time`, generators) stay in `jvmTest`.

### 1.2 `:app`: 107 files, 26,231 lines; 19 touch Android

After R1 (#27) `:app` is `androidApp/`; R3 (#29) moves the Android-free parts into `engine/`.

**Done in R3 (#29).** `:engine` is Kotlin Multiplatform (jvm, iosArm64, iosSimulatorArm64) on top of
`:core`: the 87 Android-free files (`ui/`, `art/`, the pure billing, `TouchInput`, `KeyRouter`, `MenuTaps`,
`FrameBlend`, `LaunchRequest`, `audio/SoundMap` and `FocusKeeper`) are in its `commonMain`, which imports
nothing from `android.*`, `java.*` or `javax.*` (`NoPlatformImportsTest`). The swaps: `java.time` became
`kotlinx-datetime` 0.8.0, with the day and month names written out in `ui/Dates.kt` (a `MonthDay` of our
own; `DatesJvmTest` checks every day 2026-9999 against `java.time`); `TreeMap`/`TreeSet`/`sortedSetOf`/
`sortedMapOf`/`toSortedMap` became `ui/Sorted.kt`'s `SortedSet`/`SortedMap`, which iterate and print as
before (`SortedJvmTest`); hex through `toUInt()`/`toULong()`; `String.format` through `padStart`;
`Math.*` through `kotlin.math` and `mod` (art and layout only: nothing there reaches a save or a stamp,
so it keeps the platform's `pow`/`sin`/`cos`); `@Volatile` from `kotlin.concurrent`; `@Synchronized` as
an optional expectation (`JvmSynchronized`: a lock on the JVM, nothing on iOS). The platform services are
interfaces the app implements: `GhostDir` (Android: `FileGhostDir`), `JobQueue` (the ghost thread),
`KeyValue` (already there), `KeyRouter`'s key map (`GameKeys`), and `Menu`'s two clocks. `SaveGoldenTest`
and `BillingPrefsGoldenTest`, captured before the move (#47), pass unchanged on the JVM and the iOS
simulator. The fake store moved to `engine/src/fakes`, compiled into the common tests and Android's debug
build only.

| Area | Files (lines) | Android API in use | Ports as |
|---|---|---|---|
| Drawing | `GameRenderer.kt` (4,914), `BackdropRenderer.kt` (137), 9 painters (2,874 lines): `ClockPainter` 514, `EndingPainter` 380, `GimmickPainter` 547, `MoonPainter` 265, `NightPainter` 263, `ReefPainter` 311, `RidePainter` 181, `SkyPainter` 223, `VolcanoPainter` 190 | `Canvas`, `Paint`, `Path`, `RectF`, `Bitmap`, `BitmapFactory`, `LinearGradient`/`RadialGradient`, `PorterDuff*`, `LightingColorFilter`, `Matrix` | moved into `engine/` and re-pointed to write draw-list commands instead of Canvas calls (#30, §2). The drawing logic, coordinates and colours don't change |
| Pixel art | `art/` 25 files (6,046) | **none**: sprites are strings, palettes are ARGB ints | shared, with small swaps. `java.lang.Math` calls (`floorMod` on 20 lines, mostly in `BackdropArt.kt`; `pow`/`sqrt`/`cbrt` in `ByrdmanSprites.kt:194-205`, `:268`, `BackdropArt.kt:81` and `EventDecor.kt`; `sin`/`cos`/`PI` in `ReefSprites`, `StarArt` and `FeatherArt`) become `mod` and `kotlin.math`, which has `cbrt`. `String(CharArray)` (8 lines, e.g. `ClockSprites.kt:70`, `NightSprites.kt:70`) becomes `concatToString()`. `pow`/`cbrt` may round a colour a hair differently on iOS, and an art golden test would show it |
| Menus and rules | `ui/` 50 files (8,519) | **none** (`Menu`, `ParentGate`, `FullFlightRules`, `Progress`, `Settings`, `Ghosts`, …) | shared (R3, #29), with more JVM-only spots than `:core`. **`java.time`** is used in 5 files (`BonusRecord`, `DailyRecord`, `Events`, `Ghosts`, `Menu`), including `DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)` (`DailyRecord.kt:226`) and `MonthDay`/`TextStyle` (`Events.kt`). `kotlinx-datetime` has neither, so the day and month names are written by hand. Also: `TreeMap`/`TreeSet` (`BonusRecord.kt`, `Events.kt:202`), `sortedSetOf` (`Progress.kt:86-87`, the `_iron` and `_timeStars` sets the save encoder writes at `:222`; `Birds.kt:22`; `Events.kt:203`) and `sortedMapOf` (`RemixRecord.kt:49`), all JVM-only; `toSortedMap()` (`Progress.kt:221`, **the save encoder**; `FeatherRecord.kt:157`; `GoalsLayout.kt:169`); `java.lang.Long.toHexString`/`parseUnsignedLong` (`Ghosts.kt:44`, `:71`), `Long.bitCount` (`Goals.kt:228`) and `Integer.toHexString` (`FeatherRecord.kt:218`); `String.format` (`Ghosts.kt:221`, `RemixRecord.kt:99`); `Math.abs`/`round`/`pow` (`ButtonText`, `HudLayout`, `Cues`, `TextFit`); `@Volatile` (`Menu.kt`, `Ghosts.kt`); `java.io.File` and an `Executor` (`Ghosts.kt:11-14`); and `System.nanoTime()` for remix seeds (`Menu.kt:755`). The save and stamp text must stay byte-identical (§3.2) |
| Input | `TouchInput.kt` (211), `KeyRouter.kt`, `MenuTaps.kt`, `FrameBlend.kt` (no Android); `GameView.kt` (1,097: `SurfaceView`, `MotionEvent`, a game-loop `Thread`, `SystemClock`); `GameKeys.kt` (`KeyEvent`) | `MotionEvent`, `SurfaceHolder.lockCanvas` | the logic is shared. iOS feeds touches, GameController pads and hardware keyboards into the same `KeyRouter` (decision 15, #37) and runs its own frame clock (§3.1) |
| Audio | `audio/AudioPlayer.kt` (468: `SoundPool` for effects, two `MediaPlayer`s for gapless crossfaded music, audio focus); `SoundMap.kt`, `FocusKeeper.kt` (no Android) | `SoundPool`, `MediaPlayer`, `AudioManager` | rewritten in Swift with `AVAudioEngine` (#36). The 43 `.ogg` files (18 MB) need converting: **iOS can't decode Ogg Vorbis** ([Apple forums](https://developer.apple.com/forums/thread/668439)), so a build step makes CAF/AAC copies |
| Haptics | `feel/Haptics.kt` (98) | `Vibrator`, `VibrationEffect` | `UIImpactFeedbackGenerator` (#36) |
| Saves | `MainActivity.kt:75`, `:93`, `:101`, `:145`, `:354` (`getSharedPreferences`); `billing/PrefsKeyValue.kt` (17); `res/xml/backup_rules.xml`, `data_extraction_rules.xml` | `SharedPreferences` | the **save text format is already Android-free** (`Progress.encode/decode`, `Settings`, `ParentGate.encode`), apart from the swaps above. iOS stores the main save in `NSUserDefaults`, which iCloud and device backups include. Android keeps `full_flight.xml`, `supporter_pack.xml` and `grown_up_check.xml` **out of backup**, and `NSUserDefaults` can't leave out single keys, so on iOS the unlock cache and the grown-up check's state go in their own files marked `isExcludedFromBackup`, and the unlock is still re-checked with StoreKit. The lockout clock must keep counting while the phone sleeps, like Android's `elapsedRealtime`: use `mach_continuous_time`, not `systemUptime`. `KeyValue` (`billing/Store.kt:58`) is already the right interface. Saves stay per device (decision 16) |
| Billing | `billing/` 8 files (801): `PlayStore.kt` (194, Play Billing) and `PurchaseSignature.kt` (`java.security`) are Android-only. `Store`, `OneTimeProduct`, `FullFlight`, `StoreRouter`, `SupporterPack` are pure | Play Billing 8.3.0 | iOS adds a Swift StoreKit 2 store behind `Store` (§5, #35) |
| Lifecycle | `MainActivity.kt` (440), `SafeInsets.kt` (37) | `Activity`, `WindowInsets`, `Handler`, intents (privacy link at `MainActivity.kt:183`) | rewritten as the Swift iOS shell (#33) |
| Assets and fonts | `assets/kenney/*.png` (3 sprite sheets, 14 KB), `assets/licences.txt`, `assets/audio/` | `AssetManager` (`GameRenderer.kt:4910`) | bundled into the iOS app. Text is drawn in the system font today (Roboto on Android). Decision 2 replaces it with one free-licensed bitmap pixel font baked into the atlas on both platforms (#31), so text looks the same everywhere and the Metal backend needs no text engine |

Counts (from `grep -rlE '^import (android|androidx|com\.android)'` over `app/src/main`, now `androidApp/src/main`): 19 files
import Android and 88 don't. Draw-call counts over the renderer and painters: `drawRect` 95,
`drawCircle` 75, `drawLine` 45, `drawRoundRect` 43, `drawBitmap` 35, `drawText` 25, `drawPath`
15, `drawOval` 9, `drawArc` 4, plus `Paint(` 60, `Path(` 26, `Bitmap.createBitmap` 20, shaders 25,
colour filters/xfermodes 18, `measureText` 29, `save`/`restore` 25/27. These set the draw list's
command set (#30). `:app`'s JVM tests: 91 files, only 2 import Android.

---

## 2. Architecture: shared engine, draw list, native backends

### 2.1 The chosen design (decisions 1–4)

- **Modules (#27–#29).** `core/` (the sim, Kotlin Multiplatform: `jvm()`, `iosArm64()`,
  `iosSimulatorArm64()`), `engine/` (menus, rules, art, input routing and the renderer's logic,
  also KMP), `androidApp/` and `iosApp/` (thin shells).
- **Draw list (#30).** Each frame the engine fills one pre-allocated buffer of commands: atlas
  sprite, rect, circle, gradient, line, text (as pixel-font sprites). It is a flat array of
  numbers, not objects, so writing it allocates nothing (§3.1). The ~350 Canvas call sites become
  writes to this buffer; coordinates and colours don't change.
- **Android backend (#30).** Replays the buffer on the existing `SurfaceView` Canvas. `GameView`
  and its loop thread stay. #30 merges only with pixel-identical screenshots on a `google_apis`
  AVD (the `aosp_atd` AVDs draw black) and zero per-frame allocation.
- **iOS backend (#33).** Swift + Metal: a `CAMetalLayer`/`MTKView`, shaders in the app's Metal
  library, the atlas as one texture. The Swift shell owns the frame loop and calls Kotlin **once
  per frame** (step the game, get the draw buffer), then encodes the buffer into Metal draws.
- **Input (#37).** Touches, GameController pads and hardware keyboards
  ([Game Controller](https://developer.apple.com/documentation/gamecontroller): controllers
  "include third-party products, such as the DualShock 4, DualSense, and Xbox, as well as the
  mouse, keyboard") go through the same shared key routing as Android. Touch buttons hide while
  a controller is used; a trackpad click is a tap.
- **Why this over a Swift rewrite:** the game is still drawn once, in Kotlin, so a new world or
  boss appears on both platforms. Only the ~6 primitive types are implemented twice.

### 2.1a The draw list as built (#30)

- **Where.** `engine/src/commonMain/.../draw/`: `DrawList` (the buffer), `Canvas` (what the
  renderer draws on; each call writes a command), `Paint`, `Bitmap` and the small graphics
  vocabulary (`Graphics.kt`: colours, rectangles, `Path`, gradients, colour filters, blend modes).
  `GameRenderer`, `BackdropRenderer` and the nine painters moved into `engine/` with only their
  imports changed, so the drawing logic, coordinates and colours are exactly what they were.
- **The buffer.** An op code per command in an `IntArray`; its numbers in a `FloatArray` and an
  `IntArray` (each op has a fixed count: `DrawList.floatsOf`/`intsOf`); text copied into a
  `CharArray`; path verbs and points in their own arrays; paint state copied into a paint table
  once per change, not per draw. Pictures, gradients, filters and paints are named by an index
  into a refs table. `reset` rewinds the counts; the arrays only grow past the busiest frame yet.
- **Sprites.** A `Bitmap` is a picture made once (art pixels, a shipped sheet, or a region of
  either: a sheet cell keeps its parent and offset) with an atlas id; a sprite command is that
  picture, a source rectangle, a destination rectangle (the transform) and a paint (its tint:
  `LightingColorFilter`, `PorterDuffColorFilter` SRC_IN, `ColorMatrixColorFilter`).
- **Paths.** Kept as verbs (move, line, close, circle, oval, arc, rect) rather than pre-rendered
  or triangulated, because Android must draw them exactly as Skia did; nearly all are convex
  polygons a backend can fan into triangles. The ring HUD's magnet icon is a boolean op
  (`Path.op`), recorded as verbs too (`PATH_OP_BEGIN`/`END`): #33 renders it into the atlas.
- **Text.** A command with the characters, measured through `DrawPlatform.text` (Android's own
  fonts on Android); #31 replaces it with the pixel font.
- **Android.** `AndroidCanvasBackend` replays each command as the very `Canvas` call the
  renderer made before, with an `android.graphics.Paint` per renderer paint set to the same
  state (flags the renderer never set keep Android's defaults). 92 of 92 screens (title, menus,
  paywall, a stage of each world, two bosses, three ending panels at 16:9, 20:9, 16:10 and 4:3)
  are pixel-identical on `byrdman_render` (`ParityShotsTest`).
- **Zero allocation.** `RendererAllocationTest` (JVM, C1 only so escape analysis cannot hide a
  per-frame allocation) plays six busy stages and counts 0 bytes a frame after warm-up; the first
  draw-list version failed it at 336 B a frame. What it took: HUD numbers from a prebuilt table or
  written into a reused `CharArray`, particles in parallel arrays, indexed loops instead of
  iterators, the boss's box filled into a `MutableBox`, and the sim's rocks, dives and rolls keyed
  by unboxed ids (#23).
- **Reference backend.** `ReferenceBackend` (engine `jvmTest`) draws the list with Java2D into a
  `BufferedImage`; its golden frames (`engine/src/jvmTest/resources/golden/`) are what #33's
  simulator frames are compared against. It draws text as a box per character until #31.

### 2.2 Options considered and rejected

- **Compose Multiplatform on iOS behind a `Gfx` interface** (the 2026-12-05 recommendation).
  Compose for iOS is stable since 1.8.0 (May 2025)
  ([JetBrains](https://blog.jetbrains.com/kotlin/2025/05/compose-multiplatform-1-8-0-released-compose-multiplatform-for-ios-is-stable-and-production-ready/));
  the current release is 1.13.0, iOS 14 and later
  ([compatibility](https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html)).
  Rejected for two reasons. (1) It draws through Skia, which compiles shaders just in time: the
  Flutter team writes that Skia apps "were susceptible to the problem of jank … due to shader
  compilation" and that Impeller "would never have materialized if it weren't for the issue of
  shader compilation jank" ([Impeller FAQ](https://github.com/flutter/flutter/blob/master/docs/engine/impeller/docs/faq.md)).
  Impeller's fix is the one we copy: it "compiles all shaders and reflection offline at build
  time" and is now the only renderer Flutter supports on iOS
  ([Impeller](https://docs.flutter.dev/perf/impeller)). (2) Compose drives frames from its own
  clock (`withFrameNanos`), which takes frame pacing out of our hands.
- **Native SwiftUI/SpriteKit, Swift draws everything.** The ~7,900 lines of drawing code would be
  rewritten in Swift and kept in step by hand after every content batch. SpriteKit is built for
  sprite nodes; this renderer draws its art procedurally each frame.
- **Unity, Godot, Flutter:** a full rewrite in C#, GDScript or Dart, throwing away the tested
  Kotlin sim and its 14,000 lines of tests.
- **libGDX (iOS via RoboVM/MobiVM):** keeps JVM Kotlin, but the renderer is still rewritten
  against libGDX's API, and its iOS backend is a community-kept fork
  ([libGDX on iOS guide](https://medium.com/p/deploying-your-libgdx-game-to-ios-in-2019-8d3796410d82),
  [MobiVM](https://github.com/MobiVM/robovm/wiki)).
- **KorGE:** also a renderer rewrite against its own scene API, with a small community.

---

## 3. Engine rules for R2–R4 and the iOS batches

### 3.1 Performance rules

- **Our own frame pacing.** The iOS renderer runs off `CADisplayLink`, stepping the sim with its
  fixed step and blending (`FrameBlend`) as on Android. ProMotion displays run up to 120 Hz, but
  an iPhone app gets nothing above 60 Hz unless `CADisableMinimumFrameDurationOnPhone` is `true`
  in Info.plist ("If you don't enable this support, Core Animation won't access higher frame
  rates (above 60Hz)"; iPad Pro needs no key). The app may only hint a rate: the system lowers it
  in Low Power Mode or when hot, so the loop must take whatever interval it gets
  ([ProMotion displays](https://developer.apple.com/documentation/quartzcore/optimizing-iphone-and-ipad-apps-to-support-promotion-displays)).
- **Shaders compiled at build time** into the app's Metal library, and every pipeline state built
  at launch, never mid-run (the Impeller lesson, §2.2).
- **Few draw calls.** Atlas sprites go out as instanced quads from one texture, a handful of draw
  calls a frame, not one per sprite. Backdrops stay cached (`art/BackdropCache.kt`).
- **Allocate nothing per frame.** Kotlin/Native's GC "currently functions as a concurrent mark
  and sweep (CMS) collector that does not separate the heap into generations", started "based on
  the memory pressure heuristics or by a timer"
  ([Kotlin/Native memory manager](https://kotlinlang.org/docs/native-memory-manager.html)). So the
  per-frame path allocates nothing: the draw buffer is allocated once, no boxing (no `List<Float>`,
  no nullable numbers), no lambdas or iterators created per frame. #30's "zero per-frame allocation"
  check holds this on Android too.
- **Measure GC cost** by building once with `kotlin.native.binary.gc=noop` (no collection; memory
  only grows, so test runs only) and comparing frame times with the normal build. The same page
  documents GC logs (`-Xruntime-logs=gc=info`) and GC pauses as Instruments signposts
  (`kotlin.native.binary.enableSafepointSignposts=true`).
- **Only time release builds.** Debug Kotlin/Native and debug Metal validation are much slower and
  say nothing about the shipped game.
- **One Swift→Kotlin call per frame** (step + get the draw buffer). The buffer lives in memory the
  engine owns, so Swift reads it in place instead of copying.

### 3.2 Determinism and parity (R2, #28)

- **Byte-identical text on JVM and Native.** The fingerprint, the ghost and remix stamps and the
  save text must print exactly what the JVM prints today: BitSet as `{1, 5, 9}` (`{}` when empty),
  sorted maps as `{k=v, …}`, sorted sets as `[a, b]`, and unsigned hex through `toUInt()` /
  `toULong()` with `padStart`. A change here breaks every saved ghost and remix best on Android
  too (§1.1 rows 1, 3, 8, 10; §1.2 Menus row).
- **`sin`/`cos` may differ.** `Motion.kt` places pendulums, gears, maces and bosses with
  `kotlin.math.sin`/`cos` (e.g. `Motion.kt:20`, `:55`, `:71`, `:1022`). On the JVM these call
  `Math.sin`; on iOS, the system maths library. They may differ in the last bit, which could move
  a hitbox by a hair or change a golden hash. The golden-hash and determinism tests run in
  `commonTest`, on the iOS simulator in CI, with the same expected values, to catch it. If they
  differ, the fix is a small table- or polynomial-based `sin`/`cos` in `:core` used on both
  platforms (changing Android's numbers once, with target times and golden hashes regenerated
  together).
- **Migration tests in `commonTest`**, so a save-version bump is tested on both platforms.
- **Outcome (R2):** `kotlin.math` sin/cos did differ (between JVMs too), and so did `Float.toString`.
  The fix (`DetMath`, `Float.text`) changed no JVM golden hash, target time or saved stamp, so no
  regeneration and no migration were needed ([KN-MATH.md](KN-MATH.md)).

---

## 4. iPhone and iPad screens

### 4.1 iPhone

Landscape only, edge to edge, with the safe area handled like Android (DESIGN.md "Platform
screens", #135). Pause on background and on focus loss.

### 4.2 Android's tablet support today

DESIGN.md "Platform screens" (Tablets #136, HUD size #195, look-ahead #187): landscape locked,
layout tests at 1280x800, 2560x1600 and 2208x1840, the title narrowed on near-square screens
(`ui/TitleLayout`), and a view 15 tiles high on every screen. iPad reuses that shared layout code.

### 4.3 iPad (decisions 14, 16, 17)

- **Resizable windows.** Since iPadOS 26, `UIRequiresFullScreen` and its compatibility mode "are
  deprecated and will be ignored in a future release"; from the iOS 27 / iPadOS 27 SDK the key "no
  longer opts your app out of resizing on either platform" (the system then resizes the scene
  discretely), and a launch screen becomes required for App Store submission
  ([TN3192](https://developer.apple.com/documentation/technotes/tn3192-migrating-your-app-from-the-deprecated-uirequiresfullscreen-key)).
  So Byrdman supports resizing from the start rather than opting out.
- **Aspect ratios.** 4:3 to 21:9 fills natively (the view stays 15 tiles high, width varies, as on
  Android). Taller windows show the 4:3 game with themed bars.
- **Minimum window size** through the scene's `sizeRestrictions` (`UISceneSizeRestrictions`,
  TN3192), set so the HUD and menus still fit their minimum text size.
- **Pause on focus loss**, and a resize **re-lays out mid-run** (the menus already lay out from
  `(w, h)`; the run keeps going under the pause). TN3192 suggests `isInteractivelyResizing` to
  re-lay out only when a drag ends.
- **Window controls (#157, 2026-12-22).** In a resizable window, iPadOS 26 puts the close, minimise
  and full-screen buttons over the window's top-leading corner, inside the plain safe area, where
  BACK and GOALS sit. UIKit (iOS/iPadOS 26.0+) doesn't report their rectangle, only safe areas adapted
  round it: `edgeInsets(for: .safeArea(cornerAdaptation: .horizontal))` (beside them) and
  `.vertical` (below them), on `UIView.LayoutRegion`. The shell takes the corner those two leave out
  of `safeAreaInsets` (`WindowControlsArea.swift`) and the engine lowers the menus' and the HUD's safe
  top below it while it reaches into the game's band (`WindowControls.kt`), as UIKit itself does for
  apps not built for iPadOS 26 (WWDC25 session 208). UIKit steps round the screen's rounded corners the
  same way: CI's full-screen simulators report 18 pt below with nothing at the sides (iPhone) and
  9.5 pt below and at both sides (iPads). So only a corner that steps in at least 20 pt further than the
  other side counts as controls. **Decision (owner):** fix it without a device,
  tested with stand-in insets (CI's simulators run full screen); #157 stays open for a check on a
  real iPad in Windowed Apps mode.
- **One universal app.** Full Flight bought on iPhone unlocks iPad and back (StoreKit
  entitlements follow the Apple Account). Saves stay per device; iCloud sync is parked (#39).
- **Testing without an iPad.** iPad simulators in CI for layout, screenshots and frame times
  (#33), plus iPad owners in the external TestFlight test (#38). **No iOS release until at least
  one tester has played on a real iPad.**

---

## 5. Apple requirements, mapped to what Byrdman already has

| Requirement | What Apple says | Byrdman today | Work for iOS |
|---|---|---|---|
| **Developer Program** | **$99 a year** (or local price) to put apps on TestFlight and the App Store ([enrollment](https://developer.apple.com/support/enrollment/)) | none | the owner enrols at #34 (decision 10) |
| **Testing on a real device** | TestFlight: up to 100 internal and 10,000 external testers. The first external build goes through beta review. Builds expire after **90 days** ([TestFlight overview](https://developer.apple.com/help/app-store-connect/test-a-beta-version/testflight-overview)). With no Mac there is no cable install: **TestFlight is the only way onto a device** | Play closed test running | the owner's iPhone (iOS 26) through internal TestFlight (#34); iPad testers in the external test (#38). CI runs the simulators |
| **Kids Category: 1.3** | "These apps must not include links out of the app, purchasing opportunities, or other distractions to kids unless reserved for a designated area behind a parental gate." No PII or device information to third parties, no third-party analytics or advertising ([guidelines](https://developer.apple.com/app-store/review/guidelines/)). Age bands: 5 and under, 6–8, 9–11 ([kids apps](https://developer.apple.com/app-store/kids-apps/)) | `ParentGate` guards the BUY tap, erasing progress and the only link out (the privacy policy). No ads, no analytics, no network of our own (`NoNetworkTest`). But the paywall (offer, price, BUY) opens **on its own** once after the World 2 boss (`Menu.kt` `bossPaywall`, via the Glimpse screen), and with one tap from locked world cards, Settings › Full Flight, REMIX and the Support screen. **Fixed in #32 (2026-12-10):** every way in opens the check first, the glimpse waits for its ASK A GROWN-UP button, RESTORE is behind the check too, and no screen before the check names a price or the product (`NoPriceBeforeGateTest`) | **Decided: Kids Category, 9–11 (decision 7).** #32 puts the grown-up check **before any price is shown** and stops the paywall opening by itself, **on both platforms** (decision 8; Android gets it in a normal update). A locked card says "Ask a grown-up" and goes to the check first. **Review risk:** the check asks times tables up to 9×9 and two-digit sums (`ParentGate.kt`), which many 9–11 year olds can answer. Apple asks for "adult-level tasks" but sets no bar, and arithmetic gates are common in approved Kids apps. Fallback if review objects: harder questions (three-digit sums, or numbers written as words), built in #32 as `ParentGate.Questions.HARD` behind `ParentGate.IOS_QUESTIONS` (off) |
| **Kids: 5.1.4, 2.3.8** | Kids apps should not include third-party analytics or advertising and need a privacy policy. "For Kids" wording is reserved for the Kids Category | privacy policy exists (Play listing) | same policy URL, with an iOS paragraph (StoreKit instead of Play Billing), reviewed by `/kids-compliance` in #38. The Kids rules hold for every later update, even if the category is dropped: a one-way door that matches how the game is built |
| **Privacy nutrition label** | Declare data **you or third-party code** collect. "You are not responsible for disclosing data collected by Apple" ([app privacy details](https://developer.apple.com/app-store/app-privacy-details/)) | Play Data safety: "No" (`research/DATA-SAFETY.md`) | **"Data Not Collected"**. StoreKit is Apple's own. The iOS build adds no SDK that sends anything |
| **Privacy manifest (`PrivacyInfo.xcprivacy`)** | Apps that don't describe their use of required-reason APIs aren't accepted. `UserDefaults` needs `CA92.1`, boot-time clocks `35F9.1` ([Apple](https://developer.apple.com/documentation/bundleresources/describing-use-of-required-reason-api)) | Android has no equivalent | #33/#34: declare `UserDefaults` (saves), the boot-time clock (the grown-up check's lockout) and file timestamps (`C617.1`: `Ghosts.kt` prunes old daily ghosts by modification time; or order by the date in the key instead; **decided in #110, 2026-12-15:** neither, `IosGhosts.kt` keeps its own list of the order they were saved in, so file timestamps stay undeclared and `IosNoNetworkTest` keeps them unused); no tracking, no collected data. The final list comes from what the built app calls: App Store Connect's upload warnings name any that are missing. The Kotlin/Native runtime may call these APIs too |
| **Export compliance and EU trader status** | `ITSAppUsesNonExemptEncryption = NO` in Info.plist answers the encryption question for good ([Apple](https://developer.apple.com/documentation/bundleresources/information-property-list/itsappusesnonexemptencryption)). Selling in the EU needs a Digital Services Act trader declaration ([Apple](https://developer.apple.com/help/app-store-connect/manage-compliance-information/manage-european-union-digital-services-act-trader-requirements)) | Play's versions done | the key in #34; the owner fills in the DSA trader form in #38. As an individual trader, the owner's contact details are shown in the EU store |
| **StoreKit 2, a non-consumable, and Restore** | 3.1.1: "you should make sure you have a restore mechanism for any restorable in-app purchases" ([guidelines](https://developer.apple.com/app-store/review/guidelines/)). StoreKit 2: `Product.purchase()`, `Transaction.currentEntitlements`, `AppStore.sync()` | Full Flight behind the `Store` interface; RESTORE on the paywall and in Settings (`ui/FullFlightRules.kt`); re-checked on every resume | #35: a Swift StoreKit 2 class (Swift-only, async/await) behind `Store`. Play's acknowledge becomes `transaction.finish()`. "Ask to Buy" maps to the existing pending state. One universal purchase covers iPhone and iPad (decision 16) |
| **Price** | – | $4.99 Full Flight; Worlds 1–2, 3-1 and seasonal events free; Supporter Pack off | same on iOS (decision 9), as a non-consumable |
| **Age rating questionnaire** | Tiers 4+, 9+, 13+, 16+ and 18+, with new required questions ([Apple](https://developer.apple.com/news/?id=ks775ehf), [requirement](https://developer.apple.com/support/upcoming-requirements/requirement-20260131a)) | IARC on Play: cartoon violence Yes, digital purchases Yes (`PUBLISHING.md`) | answer the same way (#38). Expect 4+ or 9+ |
| **Small Business Program** | 15% commission instead of 30% under $1M a year; apply ([Apple](https://developer.apple.com/app-store/small-business-program/)) | Play's 15% tier | the owner applies once enrolled |
| **SDK minimum** | Since 2026-04-28, App Store Connect accepts only builds made with Xcode 26 and the iOS 26 SDK ([Apple](https://developer.apple.com/news/upcoming-requirements/?id=04282026a)) | – | CI uses GitHub's current macOS image (§6) |

**Why 9–11.** Play declares a mixed audience (6–8 up to 16–17, `PUBLISHING.md`); Apple's Kids
Category has one band, picked once. 9–11 fits the later worlds; 6–8 would undersell them; a
general Games listing would lose the Kids section and any "for kids" wording.

### 5.1 StoreKit 2 as built (#35, 2026-12-11)

How each Play Billing step maps onto StoreKit 2, behind the shared `Store` interface
(`iosApp/Byrdman/StoreKitStore.swift`). The entitlement rules stay the engine's `OneTimeProduct`, so
both phones follow one set of tested rules.

| Play Billing (Android) | StoreKit 2 (iOS) | Why |
|---|---|---|
| `queryProductDetailsAsync`, `formattedPrice` | `Product.products(for:)`, `displayPrice` | the price is the store's, never ours |
| `launchBillingFlow`; `PENDING` purchase | `product.purchase()`; `.pending` (Ask to Buy, or a payment step) | maps to the existing PENDING state: nothing unlocks |
| `PurchasesUpdatedListener` | `Transaction.updates`, listened to from launch | approvals, other devices, refunds arrive while open ([Transaction.updates](https://developer.apple.com/documentation/storekit/transaction/updates)) |
| `queryPurchasesAsync` on every resume | `Transaction.currentEntitlements` on launch and every foreground | local, signed by the App Store, works offline |
| refund: an empty answer, cleared after 3 misses a day apart (#22) | a revocation date on `Transaction.latest(for:)` or an update: **REVOKED**, cleared at once | StoreKit says "taken back" outright; an empty answer still waits for misses (another Apple Account, signed out) |
| RESTORE = the same check | RESTORE = `AppStore.sync()`, then the check; a failed sync with nothing found answers "couldn't reach" | Apple: call `sync()` only from an explicit restore, it may ask for a password ([AppStore.sync](https://developer.apple.com/documentation/storekit/appstore/sync())) |
| `acknowledgePurchase` after the grant is flushed | `transaction.finish()`, same place | unfinished transactions are handed over again at every launch |
| signature check with the licence key | only `.verified` transactions grant | StoreKit verifies the JWS on the device |
| Play lists PENDING purchases in a check | StoreKit lists none: the store remembers a pending purchase for 24 hours, in a file left out of backup | an Ask to Buy request lapses if not approved within 24 hours, and a decline sends the app nothing ([Apple, Ask to Buy](https://support.apple.com/105055)) |

**The store's name.** Every line about buying names the store through `StoreBrand`: Google Play
on Android (unchanged), the App Store and the Apple Account on iOS. App Review 2.3.10 rejects apps
that name another platform ([guidelines](https://developer.apple.com/app-store/review/guidelines/)).

**Testing without App Store Connect.** `iosApp/StoreKit/Byrdman.storekit` (one non-consumable,
`full_flight`, $4.99) drives StoreKitTest's `SKTestSession` in the unit tests on the simulator: buy,
cancel (`setSimulatedError(.generic(.userCancelled))`), Ask to Buy approved and declined
(`askToBuyEnabled`, `approveAskToBuyTransaction`, `declineAskToBuyTransaction`), refund
(`refundTransaction`) while open and on the next launch, and RESTORE on a fresh install
([SKTestSession](https://developer.apple.com/documentation/storekittest/sktestsession)). The file is
in the test bundle only; the Run scheme uses it too, for a local run from Xcode. **On CI they run on
an iOS 26.2 iPhone** (`STOREKIT_IOS` in `ci.yml`), not the 26.5 devices the other tests use: on 26.5 a
command-line test run never hands the `.storekit` file to `storekitd`, so every case timed out waiting
for the product, signed or not (PR #66's runs; FB22237318,
[forums thread 826971](https://developer.apple.com/forums/thread/826971), which reports 26.1 and 26.2
working and 26.5.1 still broken with Xcode 26.6; Acode-Foundation/Acode skips its StoreKit tests on
hosted runners, `.github/workflows/native-tests.yml`, read 2026-12-11). Move them back to the newest
runtime once Apple fixes it.

**Left to the owner** (no Apple account in this repo): the Paid Apps agreement, the `full_flight`
product at $4.99 in App Store Connect, the Small Business Program, a sandbox tester, and the
TestFlight checks (buy, reinstall and RESTORE, a second device, a revoke re-locking on the next
launch).

---

## 6. Building and shipping without a Mac (decision 6)

**The hard limit.** Kotlin/Native builds final Apple binaries, and runs `iosArm64` tests, only on
a macOS host: "Building final binaries for Apple targets on Linux and Windows is also not
possible" ([Kotlin/Native target support](https://kotlinlang.org/docs/native-target-support.html)).
Xcode, Metal shader compilation and signing need macOS too.

**GitHub-hosted macOS runners.** The repo is public, and "use of the standard GitHub-hosted
runners is free and unlimited on public repositories", macOS labels included (`macos-latest`,
`macos-15`, `macos-26`; [GitHub-hosted runners](https://docs.github.com/en/actions/reference/runners/github-hosted-runners);
[Actions billing](https://docs.github.com/en/billing/concepts/product-billing/github-actions)).
In a private repo the same runner would cost $0.062/min
([runner pricing](https://docs.github.com/en/billing/reference/actions-runner-pricing)), which is
why the first version chose Codemagic. CI gets an iOS job on PRs: `:core` and `:engine` tests on
the iOS simulator (R2 on), then the Xcode build, iPhone and iPad simulator screenshots and frame
times (#33). These jobs need no secrets, so fork PRs can run them. **No self-hosted runner**:
fork PRs would run on it (CLAUDE.md).

**TestFlight uploads (#34).** One workflow job declares `environment: testflight`. The
environment allows deployments from `main` only and has the owner as required reviewer: "a job
cannot access environment secrets until one of the required reviewers approves it", and
deployment branches "restrict which branches and tags can deploy to the environment"
([deployment environments](https://docs.github.com/en/actions/reference/workflows-and-actions/deployments-and-environments)).
Separately, "secrets are not passed to the runner when a workflow is triggered from a forked
repository" ([using secrets](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets)).
The environment holds the App Store Connect API key (App Manager role) and the signing material.
Signing on CI: **fastlane match** keeps certificates encrypted in a private git repo and accepts
an API key ([fastlane match](https://docs.fastlane.tools/actions/match/)); #34 picks between it
and Xcode's own automatic signing with the API key.

**A Mac is optional.** A used M1 Mac mini (8 GB/256 GB) costs about $240–330
([eBay](https://www.ebay.com/itm/156955506180),
[dealer](https://ubbcentral.com/store/item/USED-Apple-Mac-mini-M1-8GB-RAM-256GB-SSD-A2348_145760632181.html))
and runs current Xcode. Buy it only if a problem needs Xcode's debugger or Instruments on a
device. It is a debugging machine, never a CI runner.

**Builders considered and rejected** (checked 2026-12-04/05):

| Option | What you get | Why not |
|---|---|---|
| Codemagic free tier | 500 macOS M2 minutes a month, then $0.095/min ([pricing](https://codemagic.io/pricing/)); automatic signing and TestFlight upload with an API key ([signing](https://docs.codemagic.io/yaml-code-signing/signing-ios/), [publishing](https://docs.codemagic.io/yaml-publishing/app-store-connect/)) | a second CI system and a minute cap, now that GitHub's macOS runners are free and unlimited for this repo |
| Bitrise Hobby | 500 build minutes a month; 1 private app; Starter $89/month yearly ([pricing](https://bitrise.io/pricing)) | same, and less turnkey for KMP |
| MacinCloud | remote Mac desktop, from about $1/hour or ~$25–29/month (third-party listings; the official page didn't load: [listing](https://freedom251.com/apps/macincloud/), [comparison](https://www.greenmini.nl/compare/macincloud-alternative/), [plan help](https://macincloud.freshdesk.com/support/solutions/articles/8000044699-macincloud-s-managed-server-plan)) | only for one-off Xcode work, if ever |
| AWS EC2 Mac | dedicated hosts with a 24-hour minimum ([AWS](https://aws.amazon.com/ec2/instance-types/mac/)); `mac2.metal` about $0.65/hour ([listing](https://go.runs-on.com/instances/ec2/mac2)) | costly, needs AWS skills |

---

## 7. Batches (milestone *Byrdman iOS*, issue #25)

Each is its own issue and one `/batch-pr` PR. Android builds and tests stay green after every one.

| Issue | Batch | Notes |
|---|---|---|
| #26 | Open-source hygiene and this write-up | |
| #27 | R1: move the build to the repo root (`core/`, `engine/`, `androidApp/`, `iosApp/`, `docs/`) | no behaviour change; after Android 1.0.1 (#24) is uploaded |
| #28 | R2: `:core` becomes KMP and passes on the iOS simulator | §1.1, §3.2; the golden hashes match on both |
| #29 | R3: `:engine`, the shared menus, rules, art and input logic | §1.2 |
| #30 | R4: the draw list and Android's Canvas backend | pixel-identical screenshots, zero per-frame allocation; not in a release week |
| #31 | Bitmap pixel font on both platforms | decision 2 |
| #32 | Grown-up check before any price; no automatic paywall, both platforms | decision 8 |
| #33 | iOS shell and Metal renderer on the simulator, iPhone and iPad windows | §3.1, §4.3 |
| #34 | First TestFlight build | Developer Program, API key, `testflight` environment |
| #35 | StoreKit 2: Full Flight and Restore | Paid Apps agreement, product, sandbox tester |
| #36 | Audio and haptics | CAF/AAC, gapless loops (#158), silent switch |
| #37 | Controllers, keyboards and trackpad | decision 15 |
| #38 | App Store listing and the external TestFlight test (Kids 9–11) | iPad tester gate (decision 17) |
| #39 | Parked: iCloud save sync | |

The App Store submission comes after the external test, as Play's production access followed its
closed test.

---

## 8. Costs

| Item | One-time | Yearly | Notes |
|---|---|---|---|
| Apple Developer Program | – | **$99** | from #34 |
| GitHub Actions (macOS included) | – | **$0** | free for public repos |
| iPhone | $0 | – | the owner has one (iOS 26) |
| iPad | $0 | – | none bought: simulators plus external testers |
| Used M1 Mac mini (optional) | ~$250–330 | – | debugging only |
| Apple's commission | – | 15% of sales | Small Business Program |
| **Minimum total** | **$0** | **$99** | |

---

## 9. Risks

- **Metal backend effort.** Swift and Metal are new to the repo, and every draw-list command needs
  a Metal version that matches Android. *Mitigation:* a small command set (§2.1), the pixel font
  (no text engine), and side-by-side simulator and Android screenshots in CI.
- **Draw-list port changes Android's look.** *Mitigation:* #30 merges only with pixel-identical
  screenshots, not in a release week.
- **GC pauses or allocation in the frame path.** *Mitigation:* §3.1 rules, the zero-allocation
  test, and `gc=noop` comparisons on release builds.
- **Floating-point drift** (`sin`/`cos`, §3.2). R2 finds out before anything else is built.
- **Kotlin/Native tooling.** No debugger without a Mac; iOS build errors show only in CI logs;
  every Kotlin upgrade must pass the iOS build. *Mitigation:* pin versions in
  `libs.versions.toml` and let Dependabot's bumps run the iOS job.
- **One save format on two platforms.** Shared encoding can't drift, but a version bump migrates
  on both (tests in `commonTest`). Saves don't move between devices. The iOS unlock cache is
  re-checked with StoreKit on launch.
- **iPad without an owner iPad.** Simulators miss touch feel and real GPU timing. *Mitigation:* the
  real-iPad tester gate (decision 17).
- **Resizing rules keep moving** (TN3192: discrete resizing and a required launch screen from the
  iOS 27 SDK). *Mitigation:* support resizing now; re-read TN3192 when CI moves to a new SDK.
- **Audio.** AAC adds priming silence that can break seamless loops. *Mitigation:* CAF/PCM for
  music loops, or decode into `AVAudioPCMBuffer`s. *Decision (#36, 2026-12-11):* Apple Lossless
  came to 124 MB for the 17 tracks, so the music is AAC in CAF (96 kbit/s, about 13 MB). The
  priming and padding are in the CAF's packet table (`kAudioFilePropertyPacketTableInfo`), which
  `AVAudioFile`/`ExtAudioFile` honour when decoding, and the player schedules the decoded PCM in
  chunks, wrapping to frame 0 at the end. Sources: Apple's Technical Note TN2258 (AAC audio,
  encoder delay and synchronization) and the Core Audio Format Specification (the `pakt` chunk).
  *Decision (#128, 2026-12-15):* all of it runs on one queue of its own (`SoundQueue`), because starting
  the engine waits on the audio server (about 17 s in CI run 49643870403, on a slow simulator) and every
  other call on the engine waits behind that. The main thread leaves requests and never waits. When the
  server never answers, Core Audio aborts the app ("RPC timeout. Apparently deadlocked."); an app can't
  catch that.
- **Kids Category review** may judge the arithmetic gate too weak (§5, 1.3 row). *Mitigation:* the
  harder-question fallback.
- **Owner time.** The Apple forms (agreements, tax, IAP, privacy label, age rating, EU trader
  status) take an afternoon or two, like Play Console.

---

## Sources

New on 2026-12-22 (#157; Apple's two reference pages fetched that day, the forum thread and the session found by search):
- Apple, `UIView.LayoutRegion` (iOS 26.0+; `safeArea(cornerAdaptation:)`, `margins(cornerAdaptation:)`): https://developer.apple.com/documentation/uikit/uiview/layoutregion
- Apple, `UIView.edgeInsets(for:)` (iOS 26.0+): https://developer.apple.com/documentation/uikit/uiview/edgeinsets(for:)
- Apple Developer Forums, the window controls' frame and insets on iPadOS 26: https://developer.apple.com/forums/thread/790994
- WWDC25 session 208, Elevate the design of your iPad app (window controls, safe area for apps not updated): https://developer.apple.com/videos/play/wwdc2025/208

New on 2026-12-11 (#35, each fetched that day):
- Apple, SKTestSession (StoreKitTest: Ask to Buy, refunds, simulated errors): https://developer.apple.com/documentation/storekittest/sktestsession
- Apple, `Product.purchase(options:)` and `purchase(confirmIn:options:)`: https://developer.apple.com/documentation/storekit/product/purchase(options:)
- Apple, `Transaction.unfinished`, `latest(for:)`, `finish()`: https://developer.apple.com/documentation/storekit/transaction/unfinished
- Apple Support, Ask to Buy (requests not approved within 24 hours must be made again): https://support.apple.com/105055
- A public project's StoreKitTest suite and its CI notes on iOS 26 simulators: https://github.com/Acode-Foundation/Acode

New on 2026-12-09 (each fetched that day):
- Flutter Impeller FAQ (Skia's runtime shader compilation jank as the reason Impeller exists): https://github.com/flutter/flutter/blob/master/docs/engine/impeller/docs/faq.md
- Flutter Impeller (shaders compiled offline at build time; only renderer on iOS): https://docs.flutter.dev/perf/impeller
- Kotlin/Native memory manager (concurrent mark-and-sweep GC, `gc=noop`, GC logs and signposts): https://kotlinlang.org/docs/native-memory-manager.html
- Apple TN3192, the deprecated `UIRequiresFullScreen` key: https://developer.apple.com/documentation/technotes/tn3192-migrating-your-app-from-the-deprecated-uirequiresfullscreen-key
- Apple, ProMotion displays (`CADisplayLink`, `CADisableMinimumFrameDurationOnPhone`): https://developer.apple.com/documentation/quartzcore/optimizing-iphone-and-ipad-apps-to-support-promotion-displays
- Apple Game Controller framework: https://developer.apple.com/documentation/gamecontroller
- GitHub-hosted runners (standard runners free and unlimited on public repos; macOS labels): https://docs.github.com/en/actions/reference/runners/github-hosted-runners
- GitHub deployment environments (required reviewers, deployment branches, environment secrets): https://docs.github.com/en/actions/reference/workflows-and-actions/deployments-and-environments
- GitHub, using secrets (not passed to fork-triggered workflows): https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets

From 2026-12-04/05:
- Kotlin/Native target support (macOS host needed for Apple binaries and tests): https://kotlinlang.org/docs/native-target-support.html
- Kotlin releases (2.5.0, 2026-12-02): https://kotlinlang.org/docs/releases.html
- Compose Multiplatform compatibility (1.13.0, iOS 14+): https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html
- Compose for iOS Stable (1.8.0): https://blog.jetbrains.com/kotlin/2025/05/compose-multiplatform-1-8-0-released-compose-multiplatform-for-ios-is-stable-and-production-ready/
- GitHub Actions runner pricing: https://docs.github.com/en/billing/reference/actions-runner-pricing · Actions billing: https://docs.github.com/en/billing/concepts/product-billing/github-actions
- Codemagic pricing: https://codemagic.io/pricing/ · iOS signing: https://docs.codemagic.io/yaml-code-signing/signing-ios/ · App Store Connect publishing: https://docs.codemagic.io/yaml-publishing/app-store-connect/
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

Taken by the owner on 2026-12-09: the 17 decisions above (issue #25), summarised in DESIGN.md
"iOS and iPadOS". This replaces the 2026-12-05 working recommendation (Compose Multiplatform,
Codemagic, iOS-0..7 batches).
