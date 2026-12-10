---
name: audit-issue
description: |
  Pre-build brief for one byrdman issue: for each acceptance criterion ("Done when", bullets),
  whether the code already does it (done / partial / missing, with file refs), which open PRs or
  branches cover it, and only the questions that really block building it. Posts one comment on
  the issue. Writes no code.

  TRIGGER when the user says any of: "/audit-issue", "audit issue N", "what should I know before
  building N", "is N ready to build", "check N against the code", or when `/up-next` flags a pick
  as thin.

  SKIP when the user wants a fresh report labelled and reproduced (use `/triage-issue`), the issue
  built (use `/batch-pr`), or a design decision talked through (use `grilling`).
allowed-tools: Bash, Read, Grep, Glob, Agent, AskUserQuestion, WebSearch, WebFetch
argument-hint: "<issue number or URL>"
---

<!-- Adapted from agent-gpu's and chronary's /audit-issue -->

## 1. Read the issue and what's in flight (run in parallel)

```bash
gh issue view <N> --repo jaypetez/byrdman --json number,title,body,labels,milestone,state,comments
gh pr list --repo jaypetez/byrdman --state all -L 30 --search "<N> in:title,body" --json number,title,state,headRefName,mergedAt
git fetch origin && git branch -r | grep -E "/<N>-|-<N>-|/(v4|polish)/<N>"
```

The issue body is the batch spec. Its criteria are the bullets plus the `**Done when:**` line;
"Owner decision" comments override the body. Note any earlier audit comment: update it, don't
post a second.

## 2. Classify every criterion against `origin/main`

Spawn `Explore` agents (one per area: `:core` sim, `:androidApp` rendering/input, saves/IAP, tests) with
the criteria list; each returns file:line evidence. For each criterion pick one:

- **done**: the code on `origin/main` does it, and a test covers it (cite both).
- **partial**: some of it exists (say what's missing), or it exists without a test.
- **missing**: nothing touches it.
- **in flight**: an open PR or branch covers it (cite it; don't re-audit that PR's code).

Byrdman specifics to check while classifying:
- Gameplay belongs in `:core` (pure Kotlin, no `android.*`), deterministic, with an exact test on
  a hand-made level. A criterion implemented only in `:androidApp` is **partial**.
- A save-format change needs the next save version: find the current one (`grep -rn "version"`
  in the save code) and the versions other open PRs claim, and name the clash risk.
- Kids audience, no ads, parental gate before any purchase, Families policy: flag a criterion
  that touches IAP, network, data collection or flashing visuals (photosensitivity).
- Device-visible criteria need an instrumented test; note which emulator suite would run it.

## 3. Real questions only

**Think carefully** about what the issue leaves undecided that changes what gets built. Ask the
owner (`AskUserQuestion`, recommended option first, one-sentence why) only when:
- two readings of a criterion lead to different code, or
- it conflicts with DESIGN.md, a research doc or an Owner decision, or
- it needs an owner-only step (Play Console, signing, a price).

Anything with a sensible default, answered in DESIGN.md / `research/`, or a routine detail:
decide it and say so in the brief. A web search is for a concrete unknown (a Play policy, an API
behaviour), cited by URL; skip it otherwise.

## 4. Post one comment

```bash
gh issue comment <N> --repo jaypetez/byrdman --body-file "$SCRATCH/audit-<N>.md"
```

```markdown
## Pre-build audit (origin/main @ <sha>)

| # | Criterion | Status | Evidence |
|---|---|---|---|
| 1 | ... | done | `core/src/commonMain/.../Game.kt:120`, `GameTest.kt:88` |
| 2 | ... | in flight | PR #M (`polish/NN-topic`) |
| 3 | ... | missing | - |

**Build plan:** <3-6 steps, naming files to reuse>
**Tests that must fail first:** <the :core / device tests the batch adds>
**Risks:** <save version, determinism, kids/IAP policy, flake-prone device tests>
**Decisions:** <question -> answer (owner) or -> default (audit)>; "none" if none.
```

Then tell the user the comment URL and the recommended next step (`/batch-pr <N>`, or the
owner step that blocks it).
