# Floating-point parity: JVM, Android and Kotlin/Native (#28)

**Decision (R2, #28):** `:core`'s sim takes every `sin`, `cos` and `atan2` from `DetMath`, a pure-Kotlin
port of fdlibm in `commonMain` that allocates nothing for the sim's arguments. It prints every Float in
the fingerprint through `Float.text`: on the JVM and Android that is the platform's own
`Float.toString` (so Android's text cannot change), and on iOS it is `FloatText`, a Ryu port that
prints exactly what the JVM's `Float.toString` prints. Nothing in `commonMain` calls a `kotlin.math`
transcendental (`NoPlatformMathTest`). The fingerprint text, golden hashes, ghost stamps and target
times did not change.

## Why

A ghost is checked by replaying it and hashing the end state's text (`Game.fingerprint()`, hashed
by `ui/Ghosts.stampOf`). The golden-hash tests hash the same text. If one platform computes a
different bit or prints a Float differently, its ghosts don't match and the golden tests fail.

## The spike (branch `spike/kn-math-parity`)

Kotlin 2.5.0. It hashed the raw bits of `kotlin.math` results and `toString` texts over edge cases,
the sim's argument ranges and 2 million seeded random inputs, on JVM x86_64 Linux (Temurin 21), JVM
arm64 macOS (Temurin 21), Kotlin/Native `macosArm64` (debug and `-opt`) and `iosSimulatorArm64`.

Run 1, `kotlin.math` and `toString`: <https://github.com/jaypetez/byrdman/actions/runs/48429515924>

- **Bit-identical everywhere:** `+ - * /` (Float and Double), `sqrt`, `abs`, `floor`, `ceil`,
  `round`, `Float.roundToInt`, `toInt`; no FMA contraction of `a * b + c` on either platform.
- **Differ between JVM and Native:** `sin`, `cos`, `tan`, `exp`, `ln`, `atan2`, `pow`, `hypot`,
  Double `roundToInt`/`roundToLong` (edge values), in Float and Double forms.
- **`sin` and `cos` differ between the two JVMs too:** HotSpot's `Math.sin`/`cos` intrinsics are not
  `StrictMath`; 3-8% of inputs differ from it by 1 ulp. Android's ART uses its own libm. So the
  sim's `wave`, `half` and `pendulum` samples differed on the JVMs as well.
- **`Float.toString` differs for sim-range values** (`str.f.range`, floats in ±10^4): a tie between
  two shortest decimals is broken differently. `-6263.40625f` prints `-6263.4062` on the JVM (the
  even digit) and `-6263.4063` on Kotlin/Native. Also `str.f.vel`, `str.f.big`, `str.f.wide` and
  Double `str.d.edge`/`str.d.wide`. Positions on quarter tiles (`str.f.tile`) happened to match.

Run 2, the fix: <https://github.com/jaypetez/byrdman/actions/runs/48433277959>

- `DetMath` (fdlibm 5.3's `sin`, `cos`, `atan2`, `atan`, built only from the operations above) gave
  **the same bits on all five builds** and **0 mismatches against `StrictMath`** over 2 million
  inputs per set on both JVMs.
- NaN: `sin`/`cos` of ±Infinity give different NaN bit patterns on x86_64. Hash NaN as one canonical
  pattern. No sim value is NaN, and the fingerprint prints Floats as text, where every NaN is `NaN`.
- Speed: `DetMath.sin` 32-48 ns on the JVM against 11-22 ns for `kotlin.math`; about 33 ns on native
  `-opt`; `atan2` about the same as `kotlin.math`. Fine for the sim.
- Licence: the fdlibm notice permits use, copying and changes as long as it is kept (it is, at the
  top of `DetMath.kt`). Ryu (`FloatText.kt`) is Apache-2.0, compatible with GPL-3.0-or-later.

## What R2 did

- `Motion.kt`'s 12 `sin`/`cos` calls (wave, half-wave, pendulum, gears, beetle, tumbleweed hop,
  gear-saw bounce, boss bob, mace) go through `DetMath`. `TargetTimes`/`Remix.par` use `ceil`, which
  is exact. No other transcendental is in `commonMain`.
- `Float.text` replaces every Float in the fingerprint (`Player`, `Rock`, `EnemyShot`, `Seed`, the
  speed, checkpoints, flood and chase walls, ride spans, the paid ride set). `FloatText` (iOS) equals
  the JVM's `Float.toString` over about 7M values (`FloatTextJvmTest`).
- **Android's ART is not the JVM.** It still prints Floats with the JDK's old algorithm, which gives
  more digits than the shortest for some values at 10^7 and up and for subnormals (`1.27434149E15`
  for `1.2743415E15`, `2.24E-44` for `2.2E-44`; still the same value). No port can match both the
  JDK 21 the tests run on and ART there, so the JVM build keeps the platform's `Float.toString`
  (`expect`/`actual`): Android's fingerprint text is unchanged by construction. Below 10^7, ART and
  `FloatText` agree on every normal Float tested (1.2M sampled values plus every power of two and its
  neighbours, on an API 34 emulator) except 13 exact powers of two below 10^-3 (2^-126, 2^-96 ... 2^-27;
  e.g. 2^-27 is `7.4505806E-9` on ART, `7.450581E-9` shortest), which `FloatTextDeviceTest` lists as
  known differences (#44 review). The guarantee is that, not all of them: the two may also differ
  on values the test did not reach. Ghosts are per device, so this only matters for iOS and Android
  stamping one run alike, not for a save.
- The first device run caught `DetMath` allocating two `DoubleArray`s per call (the renderer
  calls `sin`/`cos` every frame for maces, saws, movers and gears): the existing allocation tests
  failed. Its argument reduction is now inline with the results in locals; only arguments over
  2^19 pi/2 (none in the sim) use arrays.
- **Did any stamp change?** No. `DetMath` equals `StrictMath`, which may differ from HotSpot's or
  ART's `Math.sin` by 1 ulp of a Double. Every sim use rounds the result to a Float (or multiplies it
  into one), which absorbs a 1-ulp Double difference except within about 2^-29 of a rounding
  boundary. All golden hashes, target times and the stamps of the autopilot's run of every stage and
  ten remixes (taken from the build before R2, `SavedStampsTest`) came out unchanged on the JVM, and the
  same values pass on the iOS simulator. Ghosts and remix bests saved by that build still load
  (androidApp's `SavedGhostsTest`). So no save migration was needed.
- **Residual risk:** a ghost recorded on a device whose `Math.sin` differed from fdlibm by enough to
  flip a Float on its exact path would fail its check and be dropped (as a content change drops a
  ghost). Its record is kept; only the ghost to race goes. The stage tests found no such case.
