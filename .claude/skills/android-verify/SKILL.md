---
name: android-verify
description: "Verify a byrdman change, cheapest check first: one :core test, :core:jvmTest, app unit tests, assemble + lint, then device tests on a leased emulator; prove new tests fail without the change; count tests from the XML; release smoke (throwaway key); known flakes. Use for any change to the game (core/, androidApp/, docs/, store/), before /batch-pr's gates, or when asked to 'verify', 'test this', 'prove it works'."
allowed-tools: Bash, PowerShell, Read, Grep, Glob
---

# Verifying byrdman

Run Gradle from the repo root (`./gradlew` in Git Bash, `.\gradlew.bat` in PowerShell).
A new worktree needs `local.properties` copied from the main checkout's root, `C:/git/byrdman/`.

**Shared machine.** Other agents share the Gradle daemons and the emulators. Never
`./gradlew --stop`, never kill `java.exe`, never uninstall other apps or wipe an AVD, and
use only the emulator serial you leased. The git-guard hook refuses most of these.

## 1. The ladder: cheapest rung first

| Rung | Command | When |
| --- | --- | --- |
| 1 | `./gradlew :core:jvmTest --tests 'com.jaypetez.byrdman.core.<Class>'`, or `:engine:jvmTest --tests 'com.jaypetez.byrdman.ui.<Class>'` | While fixing; seconds |
| 2 | `./gradlew :core:jvmTest`, or `:engine:jvmTest` | The sim changed, or `:engine` (menus, saves, billing, art, input) |
| 3 | `./gradlew :androidApp:testDebugUnitTest` | `:androidApp` changed |
| 4 | `./gradlew :core:jvmTest :engine:jvmTest :androidApp:testDebugUnitTest :androidApp:assembleDebug :androidApp:lintDebug` | The gate (CI runs exactly this) |
| 5 | `ANDROID_SERIAL=<leased> ./gradlew :androidApp:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true` | Device; once, on the final head |

Climb only as far as the change needs, then run rung 4 (and 5 for any `:androidApp` change) once
on the final head. A change to the head (even test-only) invalidates earlier evidence.

No routine `clean`, `--rerun-tasks` or cache deletion: they throw away the warm build
every agent shares. If a task looks stale, rerun that one task.

## 2. Count the tests (0 is a failure)

Gradle says BUILD SUCCESSFUL when nothing ran (a filter that matched nothing, a failed
install). Read the numbers:

```bash
grep -ho 'tests="[0-9]*" skipped="[0-9]*" failures="[0-9]*" errors="[0-9]*"' core/build/test-results/jvmTest/*.xml engine/build/test-results/jvmTest/*.xml
grep -ho 'tests="[0-9]*"[^>]*failures="[0-9]*"' androidApp/build/test-results/testDebugUnitTest/*.xml
grep -rho 'tests="[0-9]*" failures="[0-9]*"' androidApp/build/outputs/androidTest-results/connected
```

Quote the totals. `tests="0"`, or a `--tests` filter whose class has no XML, is a failure.

## 3. Prove a new test bites

A green test is evidence only if it can go red. Before claiming it protects something,
plant the fault it should catch, run rung 1, see it **fail for the right reason**, restore:

```bash
# e.g. break the rule in core/src/commonMain/kotlin/.../Game.kt, then:
./gradlew :core:jvmTest --tests 'com.jaypetez.byrdman.core.<NewTest>'   # must FAIL
git restore core/src/commonMain/kotlin/com/jaypetez/byrdman/core/Game.kt
./gradlew :core:jvmTest --tests 'com.jaypetez.byrdman.core.<NewTest>'   # green again
```

Or run the new test on the parent commit in a scratch worktree. Check `git status`
before staging: planted faults never get committed.

## 4. Device tests on a leased emulator

Claim and run in **one** Bash call, from the worktree root. Tool calls don't share shell
variables: a serial claimed in one call is gone in the next, and an empty `ANDROID_SERIAL`
makes the run hit every attached emulator, other agents' included.

```bash
s=$(powershell -NoProfile -File .claude/scripts/emulator-lease.ps1 claim -Owner "<branch>" -Boot) && [ -n "$s" ] \
  && echo "leased $s" \
  && ANDROID_SERIAL=$s ./gradlew :androidApp:connectedDebugAndroidTest \
       -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
```

- Write the printed serial down (`.batch-state.md` or your notes): later calls name it
  literally, e.g. `s=emulator-5556`.
- `leaveApksInstalledAfterRun` stops AGP uninstalling the app (and its data) after the run.
- Release the lease afterwards, with the serial spelled out:
  `powershell -NoProfile -File .claude/scripts/emulator-lease.ps1 release -Serial emulator-NNNN`.
- adb is not on PATH. Use `ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"` and
  always `"$ADB" -s "$s" ...`.
- In Git Bash, adb paths on the device need `MSYS_NO_PATHCONV=1`
  (`MSYS_NO_PATHCONV=1 "$ADB" -s "$s" shell ls /sdcard/`), and then a local path must be
  written the Windows way.
- The byrdman_test* images are `aosp_atd`: screenshots are black. For visual checks (a
  screenshot, a render test's PNG you want to open) lease `byrdman_render` on emulator-5570
  with `claim -Prefer 5570 -Boot`: a 2400x1080 phone that renders, a Google Play image
  (`google_apis_playstore`): no `adb root`. A plain
  `claim` never hands it out. See `/run-on-emulator`.

**No emulator on this host:** use CI's `device` workflow (`.github/workflows/device.yml`), the same suite on
the same kind of image. It runs on PRs that touch the app; `gh workflow run device.yml -f pr=<N>` runs it on
an open PR (not a fork's) as merged into main. Quote the counts from the run's summary, and the commit it tested.

## 5. Release smoke (throwaway key)

Run it when the release build's setup changes (build type, signing, keep rules). R8 is **off for
1.0** (`isMinifyEnabled = false`; decision in `research/LAUNCH.md`, #262); if it is ever turned on,
a crash it causes never shows in a debug build, so this run becomes mandatory. Sign with a
**throwaway** key in the scratchpad, never the real one. A signed release without
`BYRDMAN_PLAY_LICENSE_KEY` fails the build (#262), so the smoke APK passes
`-PBYRDMAN_RELEASE_SMOKE=true`, which excuses only that check, and never for `bundleRelease`.

This machine's `~/.gradle/gradle.properties` defines `BYRDMAN_UPLOAD_*`, and
`androidApp/build.gradle.kts` signs `release` with them, so a plain `assembleRelease` produces
`androidApp-release.apk` signed with the **real upload key** (and no `-unsigned` APK). Override all
four properties on the command line (`-P` beats `gradle.properties`), then check the signer
before anything is installed. One Bash call, from the worktree root, with your leased serial:

```bash
s=emulator-NNNN                                   # the serial you leased (step 4)
SCRATCH="<your scratchpad dir>"
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
# The newest release build-tools: version order, not alphabetical, and no -rc previews.
BT="$(ls -d "$LOCALAPPDATA"/Android/Sdk/build-tools/* | grep -E '/[0-9]+\.[0-9]+\.[0-9]+$' | sort -V | tail -1)"
APK=androidApp/build/outputs/apk/release/androidApp-release.apk
[ -f "$SCRATCH/throwaway.jks" ] || keytool -genkeypair -keystore "$SCRATCH/throwaway.jks" -alias t -keyalg RSA \
  -keysize 2048 -validity 365 -storepass throwaway -keypass throwaway -dname "CN=throwaway"
if ./gradlew :androidApp:assembleRelease -PBYRDMAN_UPLOAD_STORE_FILE="$SCRATCH/throwaway.jks" \
     -PBYRDMAN_UPLOAD_STORE_PASSWORD=throwaway -PBYRDMAN_UPLOAD_KEY_ALIAS=t -PBYRDMAN_UPLOAD_KEY_PASSWORD=throwaway \
     -PBYRDMAN_RELEASE_SMOKE=true \
   && "$BT/apksigner.bat" verify --print-certs "$APK" | grep -q 'CN=throwaway'; then
  "$ADB" -s "$s" uninstall com.jaypetez.byrdman   # may say "not installed"; fine
  "$ADB" -s "$s" install "$APK"
else
  echo "STOP: the release APK is not signed with the throwaway key; do not install it"
fi
```

(`apksigner verify --print-certs`, not `keytool -printcert -jarfile`: with minSdk 26 the APK
carries only a v2+ signature, which keytool can't read.) Debug and release share
`com.jaypetez.byrdman`, so the smoke APK replaces debug (byrdman's own package only). Launch
it, play past the title screen, check `"$ADB" -s "$s" logcat -b crash -d` is empty, then
uninstall it again and reinstall debug. **Never install a build signed with the real upload
key** on an emulator, and never copy the keystore or its passwords anywhere (`*.jks`,
`keystore.properties` are gitignored for a reason).

## 6. Known flakes: rerun once, don't debug

| Symptom | Do |
| --- | --- |
| Emulator boot timeout | Rerun once (the emulator may just be slow); if it times out again, free RAM or pick another serial. |
| `INSTALL_FAILED_*` / `Failed to install APK` / `0 tests` after install | Rerun once on the same serial; twice means a real problem (storage, signature clash with a release build). |
| Gesture or timing test fails on device, passes on rerun | One rerun; report both results. Red twice is real. |
| Windows exit `-1073741502` (0xC0000142, a process failed to start) or a hung job | Rerun once. |

A flake that needs a second rerun is not a flake: debug it (`/diagnosing-bugs`).
Report every rerun with both results; never present the green rerun alone.
