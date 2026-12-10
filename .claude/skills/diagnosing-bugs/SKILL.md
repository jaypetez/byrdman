---
name: diagnosing-bugs
description: |
  Diagnosis loop for hard Byrdman bugs and performance regressions: build a loop that goes red on
  the bug, minimise it, rank hypotheses, instrument, fix with a regression test, clean up.

  TRIGGER when the user says any of: "diagnose", "debug this", "why is this broken", "why does
  Byrdman ...", "this replay desyncs", "the ghost drifts", "the save didn't load", "the purchase
  didn't unlock", "it crashes on resume", "frame drops", or reports something broken, crashing,
  flaky or slow in the game.

  SKIP when a CI job failed (use `/ci-fix`), when the user wants a repo-wide sweep for unknown bugs
  (use `/bug-hunt`), or when a flaky instrumented test is in the known-flakes table (rerun once).
allowed-tools: Bash, PowerShell, Read, Edit, Write, Grep, Glob
---

<!-- Ported from mattpocock/skills (MIT) via chronary, see ../THIRD_PARTY_NOTICES.md -->

# Diagnosing bugs

A discipline for hard bugs. Skip a phase only when you can say why.

Read the area first: `docs/DESIGN.md` for the rule the code is meant to follow (save
versions, replay format, Full Flight rules), and the test next to the code (`core/src/commonTest/...`,
`androidApp/src/test/...`).

## Redact

Never show the upload-key password, `BYRDMAN_PLAY_LICENSE_KEY`, purchase tokens or a tester's
Google account in commands or output. Write `<REDACTED>`. A logcat from a release build carries
purchase tokens: quote only the lines that carry the signal.

## Phase 1: build a feedback loop

**This is the skill.** With a tight pass/fail signal that goes red on *this* bug, you will find
the cause. Without one, staring at code won't save you. Spend most of your effort here.

Byrdman's sim is deterministic and headless, which makes most bugs cheap to pin. Build the loop
in roughly this order:

1. **Seeded `:core` JUnit on a hand-made level.** The default for any gameplay bug (physics,
   collision, enemies, rides, power-ups, scoring, stars). Build the smallest level in
   `TestLevels` style, fix the seed, step `Game` tick by tick, and assert the exact symptom (a
   position, a flag, a count, a tick number). Run one test:
   `./gradlew :core:jvmTest --tests 'com.jaypetez.byrdman.core.PhysicsTest.<name>'` (from
   the repo root). Seconds, deterministic, no device.
2. **Replay recorded inputs through the headless sim.** When the user has a replay string or a
   ghost (`byrdman2:stage:1-1:b1a200...`, see `core/Replay.kt`), play it back:
   `./gradlew :core:run --args="--replay <text>"` prints the end state, and
   `Replay.decode(text).play()` in a test asserts on it. A replay that ends differently from what
   was recorded is a determinism bug: diff the per-tick state of two runs.
3. **`:androidApp` JVM unit test** for saves, migrations, Full Flight / Supporter Pack entitlement, the
   grown-up check, menus and layout: `./gradlew :androidApp:testDebugUnitTest --tests '<class>'`.
   `billing/MemoryKeyValue.kt` and the debug fake store stand in for prefs and Play. For a save
   bug, feed the exact old save line (every version `v=1` … current `Progress.VERSION`) and
   assert what loads.
4. **CLI watch.** `./gradlew :core:run --args="--stage 0-1 --watch"` or
   `--endless --seed 7 --ticks 3600` renders the sim as text. Good for seeing a bug; turn what
   you see into rung 1.
5. **Instrumented test on a leased emulator.** Only for what needs Android: lifecycle (pause,
   resume, process death), touch input, rendering, audio, real `SharedPreferences`, the billing
   client. Claim a serial and use it in the **same** Bash call (tool calls don't share
   variables; an empty `ANDROID_SERIAL` runs on every emulator), from the worktree root:
   ```bash
   s=$(powershell -NoProfile -File .claude/scripts/emulator-lease.ps1 claim -Owner diagnose -Boot) && [ -n "$s" ] \
     && echo "leased $s" \
     && ANDROID_SERIAL=$s ./gradlew :androidApp:connectedDebugAndroidTest \
          -Pandroid.testInstrumentationRunnerArguments.class=com.jaypetez.byrdman.<Class>
   ```
   Count `tests=` in the results (0 tests is a failure). Note the printed serial; when done:
   `powershell -NoProfile -File .claude/scripts/emulator-lease.ps1 release -Serial emulator-NNNN`.
   adb is not on PATH: `ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"`, and always
   `"$ADB" -s "$s" ...` (with several emulators up, a bare adb fails or picks one at random).
6. **Property / fuzz loop.** For "sometimes wrong" bugs: loop 1,000 seeds through `Game` in a
   test and assert the invariant (never falls through the ground, never negative coins, the
   level is always finishable by `Autopilot`).
7. **Differential loop.** Same replay or seed through two commits (or two configs: assists on and
   off, a bird, power-ups) and diff the end state or the golden digest.
8. **Bisection.** When the bug appeared between two known states, wrap rung 1 or 2 in a script
   that exits 0 for good and 1 for bad, then:
   ```bash
   git bisect start <bad> <good>
   git bisect run bash -c './gradlew -q :core:jvmTest --tests "<test>"'
   git bisect reset
   ```
   Run it in a scratch worktree (`git worktree add --detach <scratch> <bad>`), never in the main
   checkout. Exit 125 skips commits that don't build.
9. **HITL script.** Last resort, when a person must play on a real phone (feel, haptics, a
   purchase on a licence-tester account). Copy
   [scripts/hitl-loop.template.sh](scripts/hitl-loop.template.sh) to the scratchpad, edit the
   steps, and have the **user** run it in their own terminal (your tool calls have no
   interactive stdin). They paste the `KEY=VALUE` block back. Never capture a password or a card.

### Tighten the loop

- Faster: one test class, `--tests` filter, `:core` before `:androidApp` before a device.
- Sharper: assert the user's exact symptom, not "didn't crash".
- More deterministic: fix the seed, pass the date in (the daily reads the calendar only at the
  edge), never read the wall clock inside `:core`.

### Non-deterministic bugs

`:core` must not have any. A bug that only shows sometimes in `:core` is itself the finding:
look for `HashMap` iteration order, `System.nanoTime`, `Random()` without the seed, float
accumulation that depends on frame time. On a device, raise the reproduction rate (loop the
trigger 50×, rotate, background) until it's debuggable.

### When you can't build a loop

Stop and say so. List what you tried. Ask for: a replay string, the save file
(Settings → Data, or `"$ADB" -s "$s" shell run-as com.jaypetez.byrdman cat shared_prefs/<file>.xml` on a
debug build), a screen recording with timestamps, or the phone model and Android version. Don't
hypothesise without a loop.

### Done when

You can name **one command** you have already run (show it and its output) that is:

- [ ] **Red-capable**: drives the real code path and asserts the user's exact symptom.
- [ ] **Deterministic**: the same verdict every run.
- [ ] **Fast**: seconds, not minutes.
- [ ] **Agent-runnable**: unattended (the HITL script is the one exception).

If you catch yourself reading code to build a theory before this command exists, stop.

## Phase 2: reproduce and minimise

Run the loop and watch it go red. Check it is the **user's** failure, not a nearby one, and that
it repeats. Then shrink: cut level columns, ticks, inputs, save keys and options **one at a
time**, rerunning after each cut. Done when removing any remaining element turns it green.

## Phase 3: hypothesise

Write **3–5 ranked, falsifiable hypotheses** before testing any:

> "If <X> is the cause, then <changing Y> will make the bug disappear / <changing Z> will make it worse."

Show the ranked list to the user; they may re-rank it at once ("save version 12 just landed").
Don't block on an answer.

## Phase 4: instrument

Each probe maps to one prediction. Change one variable at a time. Prefer an assertion in the
test over a log. Tag any temporary log `[DEBUG-a4f2]` so cleanup is one grep. Never leave
`println` in `:core` or `Log.d` in `:androidApp`.

**Performance:** measure first. Baseline with a timing test or `AllocationsTest`-style allocation
count (the render loop must not allocate per frame), then bisect. Logs are usually the wrong
tool for perf.

## Phase 5: fix and regression test

Write the regression test **before the fix**, at the layer that would have caught it:

| Bug class | Permanent test |
|---|---|
| Physics, collision, enemies, scoring, stars, rides | `:core` test on a hand-made level, exact values |
| Determinism, replays, ghosts, golden digests | `:core` replay test, or the golden digest test |
| Save load, migration chain, new save key | `:androidApp` unit test feeding every older save version |
| Full Flight / Supporter entitlement, refunds, grown-up check | `:androidApp` unit test with the fake store |
| Lifecycle, touch, rendering, audio | instrumented test on a leased emulator |

1. Turn the minimised repro into a failing test at that seam.
2. Watch it fail. If you forced red by mutating code, `git diff` to prove the mutation landed.
3. Apply the fix. 4. Watch it pass. 5. Rerun the Phase 1 loop on the original scenario.

A test at a seam too shallow to replicate the bug's chain gives false confidence. If no correct
seam exists, that is the finding: say so in the PR and file an issue.

## Phase 6: clean up

- [ ] The original repro no longer reproduces.
- [ ] The regression test passes and fails without the fix.
- [ ] `git grep -n "DEBUG-" -- core androidApp` is empty.
- [ ] Throwaway scripts are deleted or in the scratchpad; scratch worktrees removed; emulator
      lease released.
- [ ] The confirmed hypothesis and a `## Bug class & siblings` section (pattern, search, siblings)
      go in the PR body.
- [ ] The fix ships through `/batch-pr` (gates, two-model review, every thread addressed).
