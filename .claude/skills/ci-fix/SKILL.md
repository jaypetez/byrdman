---
name: ci-fix
description: |
  Diagnose and fix a failing byrdman gate: a red `ci` run, or the same gates failing
  locally (`:core:jvmTest`, `:androidApp:testDebugUnitTest`, `:androidApp:assembleDebug`, `:androidApp:lintDebug`, R8
  release build, the device suite). Matches a known-failure table first, then fixes the earliest
  failure, re-runs the gate and reports. Does not commit.

  TRIGGER when the user says any of: "/ci-fix", "CI is red", "CI failed", "fix the build", "lint
  is failing", "the gates fail", "tests fail on CI but not locally", "the device run crashed".

  SKIP when the user only wants status (use `/ci`), a gameplay bug found by playing (use
  `/diagnosing-bugs`), or a PR review thread addressed (use `/batch-pr`).
model: sonnet
allowed-tools: Bash, PowerShell, Read, Edit, Write, Grep, Glob, Agent
argument-hint: "<run-id> | local (default: the newest failed ci run on this branch)"
---

<!-- Adapted from chronary's /ci-fix -->

## 1. Gather the failure

For a CI run, run these in parallel:

```bash
gh run view <id> --json conclusion,headBranch,headSha,jobs --jq '{conclusion,headBranch,headSha,failed:[.jobs[]|select(.conclusion=="failure")|{name,steps:[.steps[]|select(.conclusion=="failure")|.name]}]}'
gh run view <id> --log-failed | tail -150
gh run download <id> -n reports -D "$SCRATCH/ci-<id>"   # test + lint HTML reports
```

For a local failure, rerun only the failing task from the repo root with `--console=plain` and
read its report: `core/build/reports/tests/test/`, `androidApp/build/reports/lint-results-debug.html`,
`androidApp/build/outputs/androidTest-results/connected/`.

Find the **earliest** failure. Gradle prints "BUILD FAILED" and a "What went wrong" block at the
end, but with `--continue` or parallel tasks the first failed task is the root; later ones are
often fallout. Summarize:

```
Failure: <workflow or local> / <task> / <test or check>
Error:   <one line>
Evidence: <the 5-15 log lines that show it>
```

## 2. Match the table first

In rows 8–9, `ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"` (adb is not on PATH).

These come from byrdman's own history (the CI workflow itself has been green on all ~155 runs to
date; the reds were local gates and device runs, which use the same Gradle tasks).

| # | Signature | Cause | Fix |
|---|---|---|---|
| 1 | `Lint found N errors` + `> Task :androidApp:lintDebug FAILED` | A new lint error in `:androidApp` (seen: `GestureBackNavigation` for `onBackPressed`) | Fix the code the check names (e.g. `OnBackPressedDispatcher`). Never add a `lint.xml` ignore, `@SuppressLint` or a baseline to get green unless the owner agrees it is a false positive |
| 2 | `core tests run: 0` and the "Check tests actually ran" step fails | No `:core` tests executed (task skipped, filter typo, test sources moved) | Find why the test task ran nothing; never relax the guard |
| 3 | `java.lang.OutOfMemoryError: Java heap space` inside a test's `<failure>` | A test feeds the sim a huge input (seen: a replay decoder expanding a 7-digit run length) or loops forever building a list | It is a real bug in `:core` (bound the input, catch `OutOfMemoryError` is not a fix), or a test that leaks; not a heap-size problem |
| 4 | `Expected <x> but was <y>` in a golden / digest / `TargetTimes` test | Gameplay changed and the recorded digest or target times are stale | If the change is intended, regenerate per the test's comment and say so in the PR; if not, the change broke determinism: find it |
| 5 | Test passes alone, fails in the full run | Shared state between tests (a singleton, a static clock, an unpinned seed from `System.nanoTime()`) | Pin the seed / inject the clock; the sim must be deterministic |
| 6 | Job cancelled at ~30 min | The 30-minute `timeout-minutes` hit (a run has taken 28 min); usually a cold Gradle cache or a hanging test | Look for a test without a tick bound; rerun once if the cache was cold (`gh run rerun <id>`) |
| 7 | `R8: Missing class` / `Missing classes detected while running R8` (release build only) | A dependency (Play Billing) references classes R8 can't see. R8 is off for 1.0 (`isMinifyEnabled = false`, `docs/research/LAUNCH.md`), so this appears only once shrinking is turned on | Add the `-dontwarn` / `-keep` rule R8 prints into a `proguard-rules.pro` wired via `proguardFiles`; verify with `:androidApp:assembleRelease`, not just debug |
| 8 | `Test run failed to complete. Instrumentation run failed due to Process crashed.` | The app crashed on the emulator; the device XML has 0 real tests | `"$ADB" -s <serial> logcat -d -b crash` for the stack trace; fix the crash. A 0-test device run is a failure |
| 9 | `INSTALL_FAILED_INSUFFICIENT_STORAGE` | Emulator storage full | `"$ADB" -s <serial> shell pm trim-caches 2G`, retry. Never uninstall other apps or wipe the AVD |
| 10 | `device offline`, `ShellCommandUnresponsiveException`, `DeadSystemException`, emulator gone | Emulator died (often low host memory) | Release and re-claim a serial (`powershell -NoProfile -File .claude/scripts/emulator-lease.ps1 release -Serial <it>`, then `claim`), restart ONE emulator, rerun |
| 11 | A device E2E test fails once, passes on rerun (seen: `FullFlightE2ETest` settings write race, `PowerUpE2ETest` ring count, gesture timing, allocation counts) | Timing: `SharedPreferences.apply()` not flushed, ticks landing mid-gesture, other threads' allocations | Rerun once. If it fails again, it is real. A repeat flake gets an issue and a deterministic fix (`manualTicks`, pinned seed, wait for the write) |
| 12 | `Timeout waiting to lock`, `Unable to delete directory`, `The process cannot access the file` (Windows) | Another agent's Gradle build holds the same build dir or daemon | Work in your own worktree; wait and retry. Never `./gradlew --stop` or kill `java.exe` |

## 3. If nothing matches

**Think carefully** before editing. Read the failing test and the code it covers; for `:core`,
reproduce with the narrowest command (`./gradlew :core:jvmTest --tests '<Class>.<method>'`), and
check what changed: `git log --oneline -5 -- <file>`, `git diff origin/main...HEAD -- <file>`.

## 4. Fix and verify

- Fix the **earliest** failure only, minimally. Rerun that task, then the full gate line:
  `./gradlew :core:jvmTest :engine:jvmTest :androidApp:testDebugUnitTest :androidApp:assembleDebug :androidApp:lintDebug`, and count the
  tests from the XMLs (0 is a failure).
- **Never mask an error**: no `@Ignore`, no loosened assertion, no lint suppression, no
  `continue-on-error`, no lowered timeout bar. Change a test only when its expectation was wrong,
  and say why.
- Do NOT commit. Report:

```
## CI fix: <run-id or local>
Failure: ...
Root cause: ...
Fix: <files>
Verification: <command> -> <N> core + <M> app tests, lint clean
Ready to commit: yes/no
```
