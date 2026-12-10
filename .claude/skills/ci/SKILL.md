---
name: ci
description: |
  Quick status of byrdman's GitHub Actions CI (the `ci` workflow): recent runs, what is
  in progress, and the tail of a failed run's log.

  TRIGGER when the user says any of: "/ci", "CI status", "is CI green", "did the build pass",
  "what's running in CI", "check the checks".

  SKIP when a run failed and needs fixing (use `/ci-fix <run-id>`), or a PR needs the full
  review-and-merge loop (use `/batch-pr`).
model: haiku
allowed-tools: Bash, Read
argument-hint: "[run-id] (default: the 8 most recent runs)"
---

<!-- Adapted from chronary's /ci -->

There is one workflow, `.github/workflows/ci.yml` (job `build-test`, ubuntu, 30-minute
timeout). It runs the same gates as `/batch-pr` minus the device suite:
`./gradlew --no-daemon :core:jvmTest :engine:jvmTest :androidApp:testDebugUnitTest :androidApp:assembleDebug :androidApp:lintDebug`, then
fails if the `:core` or `:androidApp` test XMLs sum to 0 tests. It triggers only on changes to the game and its docs (`core/`, `androidApp/`, Gradle files, `docs/`, `store/`, `scripts/`)
or the workflow file, so a PR touching only `.claude/` has **no** CI run: say so rather than wait.

## No argument

1. `gh run list --workflow ci.yml -L 8`
2. Show a short table: title, branch, status, conclusion, duration, age.
3. Name any `in_progress` run first (the owner is probably waiting on it). A run past ~25 minutes
   is close to the 30-minute timeout: flag it.
4. If the newest run on a branch failed, give its id and suggest `/ci-fix <id>`.

## With a run id

Run these in parallel (the second is empty on success):

```bash
gh run view <id>
gh run view <id> --log-failed | tail -40
```

Show the failed step and the first error (not the last line: Gradle's "BUILD FAILED" summary
follows the real cause). If the cause is obvious (a named lint check, a failing test class, the
0-tests guard), say so in one line and point at `/ci-fix <id>`.

For a PR's checks at a glance: `gh pr checks <pr>`.

Keep it short: a status check, not an investigation.
