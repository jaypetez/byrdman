---
name: dependabot
description: |
  Triage, verify and merge the open Dependabot PRs on byrdman one at a time: verify each is
  really Dependabot's, read release notes for majors, handle the Gradle couplings (AGP ↔ Gradle
  wrapper ↔ Kotlin, `gradle/libs.versions.toml` groups, Play Billing majors), run the gates in a
  scratch worktree, then merge with `--merge --admin --match-head-commit` only when CI is green.

  TRIGGER when the user says any of: "/dependabot", "dependabot PRs", "merge the dependency
  bumps", "clear the dependency backlog", "bump AGP", "bump Kotlin", "update the Gradle wrapper",
  "sweep dependencies".

  SKIP when the user wants a feature batch (use `/batch-pr`), a CI failure on a non-bot PR
  (use `/ci-fix`), or a release (use `/release`).
argument-hint: "[--audit] [PR#...] (default: audit, then sweep every open Dependabot PR)"
allowed-tools: Bash, Read, Grep, Glob, WebFetch, Agent
---

# /dependabot

## The one rule

**`--admin` gets past review requirements and branch rules. It never gets past CI.** Before every
merge, read the head SHA and the check rollup in one call, and pass that SHA to
`--match-head-commit`. If a push lands between the check and the merge, GitHub rejects the merge:
that rejection is the point.

Byrdman merges with **`--merge`**, never `--squash` or `--rebase` (the git-guard hook denies
those). CLAUDE.md's merge rules apply to bot PRs too: a two-model review (short for a bump: the
diff plus the release notes), every thread addressed, all gates green.

## 0. Is Dependabot even configured?

```bash
gh api repos/jaypetez/byrdman/contents/.github/dependabot.yml --jq .path 2>&1
```

Since #110 (2026-12-01) `.github/dependabot.yml` exists: ecosystems `gradle` (directory
`/android-game`, which includes the wrapper and its `distributionSha256Sum`) and `github-actions`
(directory `/`), weekly. If it has gone missing, say so and offer a batch that restores it, with
groups that keep coupled things together:

| Group | Members | Why |
|---|---|---|
| `android-toolchain` | `com.android.application`, `org.jetbrains.kotlin*`, (if ever added) `org.jetbrains.kotlin.plugin.compose` | AGP, the Kotlin Gradle plugin and the Compose compiler plugin must move together |
| `androidx-test` | `androidx.test*`, `junit` | test-only, low risk |
| majors | none: ignore `version-update:semver-major` in groups | each major arrives alone and gets its notes read |

Don't create the file from this skill; it ships through `/batch-pr`.

## 1. Audit (read-only)

```bash
gh pr list --state open --author app/dependabot --json number,title,headRefName,headRefOid,mergeStateStatus,statusCheckRollup,createdAt
```

For each PR, before anything else:

- **Really Dependabot's?** The REST login is authoritative (`gh pr view --json author` says
  `app/dependabot`, never `dependabot[bot]`):
  `gh api repos/jaypetez/byrdman/pulls/<n> --jq '.user.login'` must be `dependabot[bot]`, and every
  commit's author must be too:
  `gh api repos/jaypetez/byrdman/pulls/<n>/commits --jq '.[].author.login' | sort -u`.
  Anything else: **refuse** and report; never merge a PR someone pushed to.
- **Files changed** (`gh pr diff <n> --name-only`): only `android-game/gradle/libs.versions.toml`,
  `android-game/gradle/wrapper/*`, `android-game/**/build.gradle.kts`, or
  `.github/workflows/*.yml`. Anything else: refuse.
- **Major?** Compare old and new versions from the title. A semver major, an AGP major (8 → 9),
  a Kotlin minor (2.4 → 2.5: Kotlin minors carry language changes), a Gradle major, or a Play
  Billing major is `REVIEW`.
- **Checks:** `MERGE` if green, `PENDING` if running, `BLOCKED` if red, `COUPLED` if it can only be
  green together with another open PR.

Show the table (PR, bump, verdict, reason) and stop if `--audit`.

## 2. Gradle couplings (the judgement the audit can't make)

- **AGP ↔ Gradle wrapper.** Each AGP version has a minimum Gradle version (AGP release notes,
  "Compatibility"). An AGP bump red with "Minimum supported Gradle version is X" needs the wrapper
  bump first or together. A wrapper bump should change `distributionUrl` **and** the wrapper jar
  and scripts (`./gradlew wrapper --gradle-version X` regenerates them); our
  `gradle-wrapper.properties` has no `distributionSha256Sum` yet, so suggest adding it in that PR.
- **AGP ↔ Kotlin.** AGP 9 compiles `:app`'s Kotlin itself (built-in Kotlin; there's no
  `kotlin-android` plugin in `libs.versions.toml`), while `:core` uses `kotlin-jvm` at
  `versions.kotlin`. Keep the catalog's Kotlin compatible with the Kotlin AGP bundles; a mismatch
  shows as "incompatible Kotlin metadata" or a KGP/AGP compatibility error. Bump them together.
- **Compose compiler** (not used today): since Kotlin 2.0 it is the `org.jetbrains.kotlin.plugin.compose`
  plugin at the **same version as Kotlin**. If Compose is ever added, it joins the toolchain group.
- **compileSdk / targetSdk** are not Dependabot's: an AGP bump may need a newer compileSdk;
  that's a separate batch (targetSdk changes behaviour and Play policy).
- **Play Billing** (`playBilling`): a major changes APIs and has a Play deadline. Per
  developer.android.com/google/play/billing/deprecation-faq (read 2026-11-29), v8 is already
  required (v7's cutoff was 2026-08-31), and **2027-08-31 is v8's cutoff**: new apps and updates
  after it need v9 or later, so a v9 bump is welcome well before then. Read the migration guide,
  run the billing unit tests and `FullFlightE2ETest`/`SupporterE2ETest` on a leased emulator,
  and run `/kids-compliance --diff` (a billing change is a review trigger).
- **GitHub Actions** (`actions/checkout`, `setup-java`, `gradle/actions/setup-gradle`): read the
  notes for a major. `gradle/actions` v6 moved caching into a component under separate terms of use:
  that's a policy decision for the owner, not a CI question.

For a coupled set that can't be green alone: replace it with one combined PR (a normal batch via
`/batch-pr`), and close the bot's halves with a comment naming the replacement.

## 3. Read the notes for each REVIEW

Read every major boundary the bump crosses, not only the target (8.x → 10.y means reading 9.0 and
10.0). Sources: AGP release notes on developer.android.com, kotlinlang.org "What's new", Gradle
release notes, the Play Billing release notes, `gh api repos/<owner>/<action>/releases/tags/<tag>`.
A 404 on a tag isn't "nothing to read": fall back to the changelog or the compare view.

Halt and ask the owner when the notes show a removed API we use, a changed default we rely on, a
licence or terms change, a new required secret, or a JDK/runner requirement CI can't meet (CI uses
Temurin 21).

## 4. Per-PR loop (strictly one at a time)

1. **Refresh:** `gh pr view <n> --json state,mergeStateStatus,headRefOid`. Closed → superseded,
   next. Behind or conflicting → comment `@dependabot rebase` (or `recreate`) and wait for the
   head to change. **Never push to a Dependabot branch** and never click "Update branch".
2. **Gates in a scratch worktree** on the PR head:
   ```bash
   git -C C:/git/byrdman fetch origin pull/<n>/head
   git -C C:/git/byrdman worktree add --detach <scratchpad>/dep-<n> FETCH_HEAD
   cp C:/git/byrdman/android-game/local.properties <scratchpad>/dep-<n>/android-game/
   cd <scratchpad>/dep-<n>/android-game && ./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
   ```
   Count the tests from the XML reports (0 is a failure). Toolchain, billing or AndroidX-test
   bumps also run device tests on a leased emulator
   (`powershell -NoProfile -File .claude/scripts/emulator-lease.ps1 claim`, in the same Bash call as the run; see `/android-verify` step 4). Never `./gradlew --stop`.
3. **Review** per CLAUDE.md (two models on the diff plus notes; post one review; address threads).
4. **Gate and merge:**
   ```bash
   gh pr view <n> --json headRefOid,statusCheckRollup \
     --jq '.headRefOid, ([.statusCheckRollup[] | (.conclusion // .state)] | unique | join(","))'
   ```
   Every check must be `SUCCESS` (or `SKIPPED` by design, e.g. a path-filtered workflow; name it).
   Then:
   ```bash
   gh pr merge <n> --merge --admin --match-head-commit <headRefOid>
   gh pr view <n> --json state --jq .state      # must be MERGED
   ```
   Rejected because the head moved → back to step 1.
5. **Red:** read the failure (`gh run view <id> --log-failed`) before changing anything. A fix
   goes in a **separate** PR via `/batch-pr` (never on the bot's branch); then `@dependabot rebase`.
   After three failed attempts, comment what failed, leave it open, move on.
6. Remove the scratch worktree.

## Never

- Merge a PR not authored by `dependabot[bot]`, merge on a red or pending check, or merge without
  `--match-head-commit`.
- Use `--squash`, `--rebase` or `--auto`.
- Make a check pass by editing workflows, skipping tests, or adding `ignore` entries; propose
  that to the owner instead.

## Report

| PR | Bump | Outcome |
|---|---|---|
| #81 | junit 4.13.2 → 4.13.3 | merged (gates: core 812, app 640 tests) |
| #82 | AGP 9.5.3 → 9.6.0 | merged with #83 (wrapper) as combined PR #85 |
| #84 | play billing 8.3.0 → 9.0.0 | left open: notes need owner decision |

End with a **Needs you** list (left open, policy decisions) and whether `dependabot.yml` exists.
