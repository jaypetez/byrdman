---
name: run-on-emulator
description: "Build, install and launch Byrdman on a leased emulator (byrdman_test*, or byrdman_render on emulator-5570 for screenshots), take a screenshot, stream logcat, or hand the owner a debug APK in Downloads. Use whenever asked to run, start, launch or open the game, to try a change on an emulator, to take a screenshot, or to 'give me an APK'."
allowed-tools: Bash, PowerShell, Read, Glob, Grep
---

# Run Byrdman on an emulator

One command takes the current worktree to the game on screen:

```powershell
.\.claude\scripts\run-emulator.ps1 -Prefer 5570 -Screenshot "$env:TEMP\byrdman.png"
```

`-Prefer 5570` is `byrdman_render`, the one AVD whose screenshots render. Without it you get a
`byrdman_test*` AVD, which is fine for "does it launch" but shows only black.

It leases a free emulator (`emulator-lease.ps1 claim -Boot`, below), boots it
if needed, waits for the boot to really finish (`sys.boot_completed` = 1 **and**
`init.svc.bootanim` stopped; `adb wait-for-device` returns long before there is a UI),
runs `:androidApp:installDebug` with `ANDROID_SERIAL` set to that one serial, launches the
activity the device resolves, and checks the game has a process. The script's
comment-based help is the reference; this page is the map.

## Flags

| Flag | Use it when |
| --- | --- |
| `-Serial emulator-NNNN` | You already hold a lease on a running emulator. Without it the script leases one. |
| `-Prefer 5570` | Lease `byrdman_render` (screenshots, visual checks): that one or nothing. `-Prefer 5562` leases a test AVD if free, else another. |
| `-SkipBuild` | The APK on the device is current; just relaunch. |
| `-Screenshot <path>` | Save a PNG after launch (`-ScreenshotDelay` seconds, default 6). |
| `-Logcat` | Stream the game's logcat, filtered to its pid. |
| `-Apk` | Owner hand-off: build `:androidApp:assembleDebug` from this worktree, copy it to `Downloads\byrdman-debug.apk`, open Explorer on it. No emulator. |

Exit status: `0` running (or APK copied), `2` environment problem, otherwise Gradle's code.

## Leases: one emulator, one agent

| Serial | AVD |
| --- | --- |
| emulator-5554 | byrdman_test |
| emulator-5556 | byrdman_test2 |
| emulator-5558 | byrdman_test3 |
| emulator-5560 | byrdman_test4 |
| emulator-5562 | byrdman_test5 |
| emulator-5570 | byrdman_render: a Google Play image (`google_apis_playstore`: no `adb root`), API 36, a 2400x1080 420 dpi phone. **It renders.** Leased only with `-Prefer 5570`. |

Use `byrdman_render` for every screenshot, visual check and pixel-reading device test you
want to look at; a plain `claim` never hands it out, so it stays free for that. The
`byrdman_test*` AVDs are for the instrumented suite and launch checks.

```bash
L=".claude/scripts/emulator-lease.ps1"
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"                 # adb is not on PATH
powershell -NoProfile -File "$L" list                                  # who holds what, and for how long
s=$(powershell -NoProfile -File "$L" claim -Owner "<branch>") && [ -n "$s" ] && echo "leased $s"   # serial on stdout only
s=$(powershell -NoProfile -File "$L" claim -Owner "<branch>" -Prefer 5570 -Boot) && [ -n "$s" ] && echo "leased $s"   # the rendering AVD
powershell -NoProfile -File "$L" release -Serial emulator-NNNN         # when done (spell the serial out)
```

Shell variables don't survive between tool calls: use `$s` in the same call that claimed it,
and write the serial down for later ones. A lease goes stale after 6 hours or when its
Claude process exits; `claim` takes stale ones. A crashed subagent's lease stays held until
then: `release` it by serial. The run keeps the lease so nobody installs over the game while
you look; **release it when you are done**, and if you booted the emulator, stop it with
`"$ADB" -s emulator-NNNN emu kill` (that one only). Boot flags, if you boot by hand:
`-no-window -no-snapshot -gpu swiftshader_indirect -memory 2048 -port <N>`, and only
when at least 4 GB of RAM is free.

## Evidence: read the PNG

**A run that exits 0 is not evidence the game works.** Take `-Screenshot`, then open the
PNG with the Read tool and say what is on it.

- **The byrdman_test* AVDs are `aosp_atd` images, which do not render: every screenshot
  is solid black** (the home screen too, checked 2026-11-28). On them, the evidence is
  the process (`pidof com.jaypetez.byrdman`), `dumpsys activity activities | grep topResumed`
  showing `.MainActivity`, `dumpsys SurfaceFlinger --list` showing its `SurfaceView`, an
  empty crash buffer (`logcat -b crash -d`), and the instrumented tests. For a picture,
  use `byrdman_render` (`-Prefer 5570`) or a phone, and say which.
- Never `adb exec-out screencap -p > file.png` in PowerShell: the redirect is text-mode
  and corrupts the PNG. Capture on the device and `adb pull` (the script does).
- In Git Bash, `/sdcard/...` gets rewritten to a Windows path: prefix the adb command
  with `MSYS_NO_PATHCONV=1`, and then give the local side of `adb pull` as a Windows
  path (`C:\...`), because the prefix stops `/c/...` from being converted too.

## Traps

- The package is `com.jaypetez.byrdman` for debug **and** release (no `.debug` suffix), so
  a release build signed with another key won't install over the debug one.
- `local.properties` is gitignored: copy it into a new worktree from
  the main checkout's root, `C:\git\byrdman\`, before building.
- Never uninstall other apps, never `-wipe-data`, never delete an AVD, never install to
  a serial you don't hold. The git-guard hook refuses the first three.
- adb is not on PATH. Git Bash: `ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"`, then
  `"$ADB" -s "$s" ...`; PowerShell: `& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" -s $s ...`.
  Always pass `-s`: with several emulators up, adb without it fails or picks one.

## When it fails

| Symptom | Cause |
| --- | --- |
| `No emulator could be leased` | All five are leased: `list`, wait, or `prune` stale ones. |
| Boot timed out | A cold boot can be slow. Leave it running, rerun with `-Serial <it> -SkipBuild`. |
| `Gradle exited with N` | A real build failure; nothing was installed. |
| `no process` after launch | Crash on start: `"$ADB" -s <serial> logcat -b crash -d`. |
