---
name: bug-hunt
description: |
  Sweep the Byrdman code for real bugs: parallel read-only hunters (one per zone: sim, collision,
  save, iap, lifecycle, render) propose candidates; each kept candidate goes to a reproducer
  (failing test in a scratch worktree) and a skeptic on another model; a cold judge rules; only
  confirmed bugs are filed, one `gh issue` each, labelled `bug`, with a "Bug class & siblings"
  section.

  TRIGGER when the user says any of: "bug hunt", "/bug-hunt", "hunt for bugs", "sweep for bugs",
  "find bugs in saves / billing / physics", "bug sweep before release", "check v4 for bugs".

  SKIP when the user wants one known bug diagnosed or fixed (use `/diagnosing-bugs`), a PR
  reviewed (that's `/batch-pr`'s review), or a privacy/legal pass (use `/kids-compliance`).
argument-hint: "[--zones sim,collision,save,iap,lifecycle,render] [--cap N] (default: all zones, cap 10)"
allowed-tools: Bash, Read, Write, Grep, Glob, Agent
---

# /bug-hunt

A sweep run by hand: after a run of batches, before a release, or after a batch that touched
saves, billing or the sim core. Agents are in `.claude/agents/`: `bug-hunter`, `bug-reproducer`,
`bug-skeptic`, `bug-judge`.

**Cost:** up to 6 hunters, then 3 agents per kept candidate (reproducer, skeptic, judge). Tell
the user the estimate (about 6 + 3 × cap agents) and get a yes before step 3.

## 1. Pin

```bash
git -C C:/git/byrdman fetch origin
SHA=$(git -C C:/git/byrdman rev-parse origin/main)
DIR=<scratchpad>/bug-hunt-$(date +%F)
git -C C:/git/byrdman worktree add --detach "$DIR/wt" "$SHA"
cp C:/git/byrdman/local.properties "$DIR/wt/" 2>/dev/null || true
```

Never work in the main checkout, never `git checkout main`.

## 2. Known list

Write `$DIR/known.md`, the list hunters skip. Rebuild it every sweep:

- `gh issue list --label bug --state all -L 500 --json number,title,state`
- open issues with the current milestone label (`v4`) whose body describes a known defect
- the "Later" notes in recent merged PR bodies: `gh pr list --state merged -L 30 --json number,title,body`
- deliberate behaviour recorded in `docs/DESIGN.md` that looks like a bug (summarise the
  ones in the zones you are about to sweep)

## 3. Hunt (parallel, one message)

One `bug-hunter` per zone, all in one message. Use the registered agent type, or
`general-purpose` with "FIRST, read your role definition: `.claude/agents/bug-hunter.md`". Put
half the zones on one model tier and half on another (for example opus for save, iap, sim;
sonnet for collision, lifecycle, render) so blind spots don't line up. Give each: its zone id,
the worktree `$DIR/wt`, `SHA`, `$DIR/known.md`, its model tier, and `out: $DIR/zone-<id>.json`.

| Zone | Paths (from the repo root) |
|---|---|
| `sim` | `core/.../Game.kt`, `Motion.kt`, `Model.kt`, `Config.kt`, `Rng.kt`, `Replay.kt`, `Daily.kt`, `Remix.kt`, `Practice.kt`, `Bonus.kt`, `Bird.kt`, `TargetTimes.kt` |
| `collision` | `core/.../Motion.kt`, `Level.kt`, `Content.kt`, `Feathers.kt`, hit tests in `Game.kt`, `core/levels` levels |
| `save` | `engine/.../ui/Progress.kt`, every `*Record.kt` (in `engine/` since #29), `EndlessBests.kt`, `Goals.kt`, `Upgrades.kt`, `Birds.kt`, `PrefsFiles.kt`, `res/xml/*rules.xml` |
| `iap` | `engine/.../billing/*` (shared rules), `androidApp/.../billing/*` (Play), `engine/src/fakes`, `engine/.../ui/FullFlightRules.kt`, `SupporterRules.kt`, `ParentGate.kt`, purchase flows in `ui/Menu.kt`, `androidApp/build.gradle.kts` release guards |
| `lifecycle` | `MainActivity.kt`, `GameView.kt`, `audio/*`, `feel/Haptics.kt` |
| `render` | `GameRenderer.kt`, `*Painter.kt`, `BackdropRenderer.kt` (androidApp); `art/*`, `TouchInput.kt`, `ui/*Layout.kt` (engine) |

`--zones` narrows the sweep. Done when every zone has answered with findings or a `passed` line.

## 4. Triage (you)

Read every `zone-*.json`. Drop duplicates of `known.md` and of each other, and plain misreads
(open the cited line). Rank by priority, then confidence. Keep the top `--cap` (default 10); list
the rest as held back. Give each a key `BH-<date>-<n>`.

## 5. Reproduce and refute (parallel per candidate)

For each kept candidate, in one message, send:
- a `bug-reproducer` with the claim, file, line, scenario, the found SHA, `SHA` as main, and
  `out: $DIR/<key>/`;
- a `bug-skeptic` on **the other model tier** with the claim, file, line and scenario only (not
  the hunter's `summary`, `whyMaybeNot` or `evidence`), and `out: $DIR/<key>/skeptic.json`.

Run at most 3 candidates at a time: each one may run Gradle, and the daemons are shared.

## 6. Judge

For each candidate, a `bug-judge` gets the claim plus the **evidence only**: the reproducer's
`command`, `output`, `patch` (as a file path) and `rootCause` file:lines, and the skeptic's
`evidence` and `duplicateOf`/`staleCommit`. No `reason` prose from either. Output to
`$DIR/<key>/judge.json`.

Only `confirmed` is filed. `plausible` goes in the report with its `settle` line, for the owner
to decide. Everything else is dropped and listed.

## 7. File (one issue per confirmed bug)

Show the user the confirmed list (priority, title, file:line) and get a yes. Then, for each:

```bash
gh issue create --label bug --title "<title>" --body-file "$DIR/<key>/issue.md"
```

Write `issue.md` with the Write tool, in this shape:

~~~markdown
<!-- bug-hunt-key: BH-<date>-<n> -->
**Priority:** P1 · **Zone:** save · **Found at:** <SHA short> · **Confirmed by:** bug-judge (re-ran repro)

## What goes wrong
<summary: player-facing, plain words>

## Scenario
<the exact level/seed/inputs/save line/callback order -> wrong result>

## Where
`androidApp/.../Progress.kt:142`, with the root-cause trace.

## Failing test
Command: `./gradlew :androidApp:testDebugUnitTest --tests '...'`
Output: `<the deciding line>`
<details><summary>Patch (uncommitted; the fix PR adopts it as the regression test)</summary>

```diff
<repro.patch>
```
</details>

## Fix sketch
<the smallest fix>

## Bug class & siblings
**Pattern:** <the root pattern, e.g. "save version bumped without a chained migration">
**Search:** `<the exact grep / rg you ran across core/ and androidApp/ to find other instances>`
**Siblings:** <every hit: file:line — same bug (fix in the same PR), or safe because <reason>; or "none found">
~~~

Run the sibling search yourself before filing: a fix that solves one instance and leaves the
pattern elsewhere is half a fix. The fix PR (via `/batch-pr`) repeats this section with each
sibling marked fixed or filed.

## 8. Report and clean up

Report: counts by zone and verdict, the filed issues with links, the held-back list, every
`plausible` with its `settle` line, and dropped candidates with the deciding evidence (one line
each). Remove the worktrees (`git -C C:/git/byrdman worktree remove --force <path>` for `$DIR/wt`
and any agent left behind). Proof tests stay uncommitted in the issues.

## Rules

- Hunters, skeptics and judges are read-only; reproducers write only in scratch worktrees.
- The GitHub writes are the issue creations, after a yes. No board, no other labels.
- Never run device tests unless an emulator serial was leased for this hunt
  (`powershell -NoProfile -File .claude/scripts/emulator-lease.ps1 claim`, in the same Bash call as the run; see `/android-verify` step 4), and release it at the end.
- Never `./gradlew --stop`, never kill `java`.
