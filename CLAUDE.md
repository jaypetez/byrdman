# Byrdman

## Layout
- The game is at the repo root (Kotlin): `:core` (`core/`) is the pure, deterministic, headless sim (all
  gameplay and its tests); `:engine` (`engine/`, #29) is what both apps share on top of it (menus and
  their rules, saves, the grown-up check, Full Flight's rules, art as text, touch and key input);
  `:androidApp` (`androidApp/`) only draws (Canvas), plays sound, and holds the Android pieces (activity,
  SharedPreferences, ghost files, Play Billing).
- Decisions: `docs/DESIGN.md`. Batches: `docs/ROADMAP.md` (checkboxes).
- iOS and iPad: the `ios` label, milestone *Byrdman iOS*, tracked by epic #25 (its decisions
  table is binding). Research: `docs/research/IOS.md`.
- Current work: GitHub issues with the `v4` label (milestone *Byrdman v4*). Each issue is its
  batch's spec.
- Research lives in `docs/research/` (e.g. `MONETIZATION.md`, `FEATURES-v4.md`). Save
  every piece of research there, with its sources and the decision it led to, in the same PR as
  the decision.
- Publishing and Play Console steps: `docs/PUBLISHING.md`.

## This repo is public
- Anyone can read every file, commit, issue, PR, review thread and Actions log. Never write a key,
  password, licence key, promo code, address, phone number, tester name or email (other than
  `byrdman.support@gmail.com`) anywhere in it. `/secret-scan` before anything sensitive-looking ships.
- The owner's private notes (trader details, tester tracker, promo codes) live outside this repo, in
  `jaypetez/byrdman-private`. Don't copy from there into here.
- CI runs on GitHub-hosted runners only. Never add a self-hosted runner: fork PRs would run on it.
- `#N` references dated before this repo's first commit point at `jaypetez/byrdman-private`, not here.
- Code is GPL-3.0-or-later; the name, icon and store graphics are reserved (`NOTICE.md`). External
  contributions need a `Signed-off-by` per `CONTRIBUTING.md` (App Store relicensing grant).

## Tests (from the repo root)
- Gates (the same as `/batch-pr` step 2):
  `./gradlew :core:jvmTest :engine:jvmTest :androidApp:testDebugUnitTest :androidApp:assembleDebug :androidApp:lintDebug`.
  Count the tests from the XML reports (`core/build/test-results/jvmTest/*.xml`,
  `engine/build/test-results/jvmTest/*.xml`, `androidApp/build/test-results/testDebugUnitTest/*.xml`).
- `:core` is Kotlin Multiplatform (#28): `:core:jvmTest` runs commonTest and jvmTest on the JVM.
  `:core:iosSimulatorArm64Test` runs commonTest on the iOS simulator: macOS only, so CI's `core-ios`
  job runs it (`gh run watch`). On Windows, `:core:compileTestKotlinIosSimulatorArm64` still compiles
  it, so a JVM-only call in common code fails here first.
- `:engine` is Kotlin Multiplatform too (#29), the same way: `:engine:jvmTest`, and
  `:engine:iosSimulatorArm64Test` in CI's `engine-ios` job (`:engine:compileTestKotlinIosSimulatorArm64`
  on Windows). Its tests are in `commonTest`, on a JUnit-shaped assert shim (`testing/Asserts.kt`), with
  the file-reading ones in `jvmTest`; tests that need Android or `FileGhostDir` stay in `:androidApp`.
- Device: `ANDROID_SERIAL=<serial> ./gradlew :androidApp:connectedDebugAndroidTest`, then count
  `tests=` in `androidApp/build/outputs/androidTest-results/connected`. Emulators: `byrdman_test` =
  `emulator-5554`, `byrdman_test2` = `emulator-5556`. Use only the one you were given.
- No emulator on this host (a Raspberry Pi, say): CI's `device` workflow runs the same suite on `aosp_atd`
  API 34, on PRs that touch the app. `gh workflow run device.yml -f pr=<N>` runs it on an open PR (not a fork's) as
  merged into main, without pushing to its branch. Quote the counts from the run's summary.
- **0 tests run is a failure, never a pass** (Gradle can say BUILD SUCCESSFUL after a failed install).
- New tests must fail without the change they cover.

## Working rules
- Work in a git worktree, never switch branches in the main checkout, and never
  `git checkout main`. Sync with `git fetch origin`, and branch with
  `git worktree add <path> -b v4/<NN>-<topic> origin/main` (see `/batch-pr` steps 0, 1 and 7).
- Commits end with the session's `Co-Authored-By` trailer.
- Never uninstall other apps on the emulators or wipe the AVDs. Never force-kill `java.exe`
  (and don't run `./gradlew --stop`): other agents share the Gradle daemons.
- **Emulators are leased, not assigned:** `powershell -NoProfile -File .claude/scripts/emulator-lease.ps1
  claim -Owner <you> [-Boot]` prints your serial; `release -Serial <it>` when done. Claim and use
  it in one Bash call (`s=$(...) && [ -n "$s" ] && ANDROID_SERIAL=$s ./gradlew ...`): tool calls
  don't share variables. adb is not on PATH: `"$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe" -s <serial>`. The
  `aosp_atd` test AVDs render black screenshots; for visual checks lease `byrdman_render`
  (`emulator-5570`, a Google Play image, `google_apis_playstore`: no `adb root`) with
  `claim -Prefer 5570`.
- `.claude/hooks/git-guard.mjs` (PreToolUse) enforces these rules and blocks pushes to main,
  squash/rebase merges, and uninstalling other apps. If it blocks you, fix the command; don't
  work around the hook. It catches accidental rule-breaking, not deliberate evasion, and a false
  deny of normal work is its worst failure: keep its "everyday work is allowed" test green.
- `:core` purity: no `android.*` imports, no wall-clock time, and RNG only seeded through `Rng`.
  commonMain has no platform imports (no `java.*`), no `kotlin.math` sin/cos/atan2/pow/exp (use
  `DetMath`; NoPlatformMathTest) and no `Float.toString` in fingerprint or save text (use `.text`).
  Save-format changes bump the save version and add a migration test.
- `:engine` purity: `engine/src/commonMain` imports nothing from `android.*`, `java.*` or `javax.*`
  (`NoPlatformImportsTest`); a platform service is a small interface the app implements (`GhostDir`,
  `JobQueue`, `KeyValue`, the `Menu` clocks). Saves stay byte-identical: `SaveGoldenTest` and
  `BillingPrefsGoldenTest` hold strings captured before the move; fix the code, never the golden.
- Bug-fix PRs carry a **Bug class & siblings** section listing the root pattern, the search
  you ran, and the sibling instances you fixed or filed.

## Tooling (`.claude/`)
- Ship: `/batch-pr` (state in the worktree's `.batch-state.md`), with agents `pr-hunter`,
  `pr-refuter`, `pr-responder` and `pr-fixer`. Pause: `/session-handoff`.
- Device: `/run-on-emulator` (`-Apk` hands the owner a debug APK) and `/android-verify` (the test ladder).
- Bugs: `/diagnosing-bugs` and `/bug-hunt` (agents `bug-hunter`, `bug-reproducer`, `bug-skeptic`,
  `bug-judge`), plus `/ci` and `/ci-fix`, `/coverage` (Kover via an init script; `:core` only),
  `/triage-issue`.
- Kids and Play: `/kids-compliance` (agents `privacy-reviewer` and `legal-reviewer`; `/batch-pr`
  runs them when the manifest, dependencies, billing or store text change),
  `/privacy-policy-review` (the published privacy policy: required contents, fact check against
  the code, fixes in the site repo), `/play-console`
  (owner walkthroughs, one step at a time), `/release` (user-invoked only), `/secret-scan`,
  `/dependabot`.
- Planning: `/up-next`, `/audit-issue`, `/grilling`, `/idea` (saved to `docs/ideas/`),
  `/retro`, `/writing-for-agents`. The saved workflow `.claude/workflows/play-readiness.js` runs a
  one-time launch audit.

## Merge rules (mandatory)
- **One PR per batch, via `/batch-pr`** (`.claude/skills/batch-pr/SKILL.md`).
- **Before any merge, including `gh pr merge --admin`:** run the full two-model PR review: an opus
  and a sonnet reviewer in parallel, merge duplicates, cross-examine each single-reviewer finding
  on the other model tier, and post one review with inline threads.
- **Then address every thread:** fix it with a regression test that fails without the fix, reply
  with the commit SHA, and resolve the thread (or reply why not, per `/batch-pr`).
- Re-run all gates (unit, build, lint and device) and wait for CI to be green.
- **Never merge with an unresolved thread or a failing test.**
