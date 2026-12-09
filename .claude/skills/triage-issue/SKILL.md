---
name: triage-issue
description: |
  Triage one new byrdman issue: classify it, try to reproduce it (a failing `:core` JUnit test or
  a run on a leased emulator), apply labels, and post one comment with the repro status, likely
  cause and next step.

  TRIGGER when the user says any of: "/triage-issue", "triage #N", "label this issue", "can you
  reproduce #N", "someone filed a bug".

  SKIP when the issue is a planned batch to be checked against the code (use `/audit-issue`), the
  user wants the next issue picked (use `/up-next`), or the bug is already reproduced and needs
  root-causing (use `/diagnosing-bugs`).
allowed-tools: Bash, PowerShell, Read, Grep, Glob, Edit, Write
argument-hint: "<issue number>"
---

<!-- Adapted from glean's /triage-issue -->

1. `gh issue view <N> --repo jaypetez/byrdman --comments`.
2. Classify: **bug** | **enhancement** | **question** | **documentation**. A bug also gets a
   rough area: sim (`:core`), rendering/input (`:app`), saves, IAP/store, device-test flake,
   balance.
3. For a bug, try to reproduce, cheapest first:
   - **`:core` JUnit**: write the smallest test that shows it (pinned seed, hand-made level or a
     recorded input replay) in a worktree (never the main checkout), and run
     `./gradlew :core:test --tests '<Class>.<method>'` from `android-game/`. Red = reproduced.
     Keep the test: it becomes the regression test for the fix.
   - **Emulator** when it can't be shown headless (drawing, touch, lifecycle, billing UI):
     lease one and run the one instrumented class in the same Bash call (variables do not survive between calls):
     `s=$(powershell -NoProfile -File .claude/scripts/emulator-lease.ps1 claim -Owner triage -Boot) && [ -n "$s" ] && (cd android-game && ANDROID_SERIAL=$s ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=<fqcn>)`,
     or follow `/run-on-emulator` and read the screenshot. Release the lease after
     (`powershell -NoProfile -File .claude/scripts/emulator-lease.ps1 release -Serial emulator-NNNN`).
   - A **device-test flake**: rerun the class up to 5 times; record N/5.
4. Labels: one of `bug` / `enhancement` / `question` / `documentation`, plus `polish` for
   bug-bash and balance items, `v4` only for a roadmap batch, and `duplicate` / `invalid` /
   `wontfix` with a link or reason. Check `gh label list` for any new ones. Apply with
   `gh issue edit <N> --add-label <a>,<b>`. Don't create labels.
5. Post one comment (`gh issue comment <N> --body-file ...`):

```markdown
**Triage:** <type>, <area>
**Repro:** reproduced by `<Test.method>` (fails on origin/main @ <sha>) | on <serial>: <what you saw> | not reproduced (<what you tried>) | flaky N/5
**Likely cause:** <file:line and one sentence, or "unknown">
**Next:** /diagnosing-bugs | a polish batch via /batch-pr | needs the owner: <question>
```

Don't commit or push the repro test; say where it is so the fix batch picks it up.
