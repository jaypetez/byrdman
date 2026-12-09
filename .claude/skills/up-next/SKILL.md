---
name: up-next
description: |
  Recommend which open byrdman issue to build next. Read-only: parses "depends on / blocked by /
  unblocks #N" markers into a dependency graph, ranks unblocked issues by how much they unblock,
  then by label and milestone, and flags thin issues that need `/audit-issue` first.

  TRIGGER when the user says any of: "/up-next", "what's next", "what should I work on", "next
  issue", "which batch next", "what unblocks the most", "pick the next polish item".

  SKIP when the user names the batch to build (use `/batch-pr`), wants one issue checked against
  the code (use `/audit-issue <N>`), or wants a new report labelled (use `/triage-issue <N>`).
allowed-tools: Bash, Read
argument-hint: "[label, e.g. polish | v4] [--full]"
---

<!-- Adapted from the owner's earlier private project's /up-next -->

Decision support for "what next?". It opens no branch, assigns nothing and posts nothing.

## 1. Pull the open issues and PRs (run in parallel)

`jq` isn't installed; use `gh`'s `--jq`.

```bash
gh issue list --repo jaypetez/byrdman --state open -L 200 \
  --json number,title,body,labels,milestone,assignees,createdAt \
  --jq '.[] | {n:.number, t:.title, l:[.labels[].name], m:(.milestone.title // ""), a:[.assignees[].login], c:.createdAt, b:.body}'
gh pr list --repo jaypetez/byrdman --state open --json number,title,headRefName,body \
  --jq '.[] | {n:.number, t:.title, h:.headRefName, b:.body}'
```

An argument label (`polish`, `v4`) filters the issue list. An issue an open PR references
(`#N` in its title, body or branch, e.g. `polish/106-powerup-flake`) is **in flight**: list it,
don't rank it.

## 2. Parse the edges

Scan each body case-insensitively:

| Pattern | Meaning |
|---|---|
| `depends on #N`, `blocked by #N`, `after #N`, `requires #N`, `needs #N` | this waits on N |
| `unblocks #N`, `blocks #N` | N waits on this |
| `**Blocked on the owner**` / "blocked on the owner's Play Console" | blocked on a **human** step, not an issue |

`closes #N` / `fixes #N` are PR links, not dependencies. A reference to a closed issue is a met
dependency. Batch numbers in ROADMAP.md ("Batch 27 after #69") count too when the issue body
quotes them.

## 3. Rank

**Think carefully**: free-text markers are messy, and a wrong pick wastes a batch. Check that each
recommended issue really is unblocked and really unblocks what you claim.

1. Drop blocked issues (an open dependency, or blocked on the owner) to the "Blocked" list.
2. Score the rest, in order:
   1. transitive unblock count (descendants in the graph), then direct count;
   2. `bug` label, then `polish`, then the current milestone's label (`v4`), then `enhancement`;
   3. owner priority in the body or an "Owner decision" comment (only if cheap to read);
   4. unassigned before assigned;
   5. lower issue number first.
3. Note the **biggest unblocker** if its transitive count is above 0.

If edges are sparse (fewer than one per five issues), say so: the ranking is falling back to
labels and age, and adding `depends on #N` lines would sharpen it.

## 4. Thin-issue check

A pick is **thin** when its body is under ~200 characters, has no `**Done when:**` (byrdman's
acceptance line) or no bullet list, or carries `TBD` / `?` in its scope. For a thin pick, recommend
`/audit-issue <N>` before `/batch-pr`.

## 5. Report

```
## up-next (<date>)
Open: <N> issues (<label filter>), <E> dependency edges, <K> blocked, <F> in flight.

Biggest unblocker: #NN <title> [labels] - unblocks #A, #B (+T transitive)

1. #NN <title> [labels, milestone]
   Unblocks: #X, #Y | Why now: <one line>
   Next: /batch-pr NN   (or: /audit-issue NN first - body is thin)
2. ...

In flight: #X (PR #P, branch ...)
Blocked: #50 - owner's Play Console setup; #A - waits on #B
```

Top 5 by default; `--full` lists every unblocked issue.
