---
name: kids-compliance
description: |
  Children's privacy and store-policy review for Byrdman (Play audience includes under-13s; free
  + one-time IAP behind a grown-up check; no ads). Runs the `privacy-reviewer` and
  `legal-reviewer` agents in parallel on a PR, diff, issue plan, file, or the whole launch state,
  using the dated reference pack in `references/` (COPPA incl. 2025 amendments, Play Families,
  Data safety, Play Billing, IARC, UK Children's code, GDPR Art 8, IAP and parental gate), and
  merges their findings into one report. `refresh` re-verifies the pack on the web.

  TRIGGER when the user says any of: "kids compliance", "/kids-compliance", "COPPA check",
  "Families policy check", "is this OK for kids", "privacy review" or "legal review" of a PR,
  diff, issue, the app, the store listing or the paywall, "check the Data safety answers",
  "review the store listing", "launch readiness compliance", "refresh the compliance pack".
  Also run it from `/batch-pr` when a diff
  touches the manifest, dependencies, `billing/*`, `ParentGate.kt`, paywall copy, backup rules,
  any network use, or store/privacy text.

  SKIP when the user wants a code bug hunt (use `/bug-hunt`), a secret scan (use `/secret-scan`),
  or to click through a Play Console form (use `/play-console`; it calls this skill for answers).
  For the published privacy policy page itself, use `/privacy-policy-review`.
argument-hint: "<PR# | issue# | --diff[=BASE..HEAD] | path | launch> [--full] | refresh [file|all]"
allowed-tools: Read, Bash, Grep, Glob, Agent, WebSearch, WebFetch, Write
---

# /kids-compliance

**Not legal advice.** Every report starts with: "AI compliance review, not legal advice and not
a lawyer's review." The owner decides.

**Read first:** `references/README.md`. It says, in a box, that chronary's "COPPA applies only
if we learn a user is under 13" stance **does not apply** to Byrdman: we declared an under-13
audience, so COPPA, Families and the Children's code apply by design.

The privacy policy page (required contents, a claim-by-claim fact check, parent readability, and
the fixes in the site repo) has its own skill: `/privacy-policy-review`, which reads this pack.

## 1. Resolve the target

| Argument | Target |
|---|---|
| `<PR#>` | `gh pr view <N> --json title,body,files` and `gh pr diff <N>` |
| `<issue#>` | `gh issue view <N> --comments` (a plan: review the design) |
| `--diff[=A..B]` | `git diff A..B` (default `origin/main...HEAD`) |
| `<path>` | that file or folder (store copy, manifest); the published privacy policy page goes to `/privacy-policy-review` |
| `launch` | the whole app at `origin/main` plus `android-game/PUBLISHING.md` state; implies `--full` |

Say in one line what you resolved and which reference files it touches (use the review triggers
in `references/byrdman-facts.md`). If it touches none, say so and stop: no agents needed.

## 2. Check the pack's age

Read each touched file's `last_verified` and `refresh_after_days`, and its Watch list. List what
is stale or due. The agents re-verify those live; you don't need to first.

## 3. Run both reviewers (one message, in parallel)

Use the registered agent types (`privacy-reviewer`, `legal-reviewer`), or `general-purpose` with
"FIRST, read your role definition: `.claude/agents/<name>.md`". Give each:

- the target (PR number, diff range, issue number or paths) and the worktree path to read in;
- the depth (`quick`, or `full` for `launch`/`--full`);
- the reference files that apply and the stale/due items from step 2;
- a web budget (about 10 fetches for `quick`, 25 for `full`): re-verify what decides a
  blocker/gap first.

Put them on **different model tiers** if you can, so one model's blind spot isn't both.

## 4. Merge

- Merge duplicates (the same fact found by both): keep the higher severity, cite both.
- A privacy `ask-legal` that the legal reviewer answered: fold the answer in.
- Conflicts between the two: show both, with the evidence each cites; don't pick silently.
- Collect every live re-check (item, date, source). Where a re-check found the pack wrong, list
  the correction.

## 5. Report

```
AI compliance review, not legal advice and not a lawyer's review.

Target: … · Depth: … · Pack: <files> (last_verified …) · Re-checked live: <n> items

VERDICT: Clear | Clear with risks | Blocked   (privacy: …, legal: …)

Blockers / gaps (fix before merge or launch)
  1. <title> — <rule, verified date> — <file:line> — <fix>
Risks / weaknesses
Ask counsel / owner decisions
Notes
OK
Pack corrections (for a follow-up PR)
```

Then offer, one at a time and only on a yes:
1. Post a summary comment on the PR or issue (`gh pr comment` / `gh issue comment`), with the
   disclaimer first.
2. File the follow-up issue drafts (`gh issue create`, labels from the drafts that exist in the
   repo; check `gh label list`).
3. Apply the pack corrections in a branch and ship them via `/batch-pr` (bump `last_verified`,
   cite the source and date).

## `refresh [file|all]`

Re-verify the pack itself. For each rule block and Watch-list item in the named files: check the
primary source, update the text only with a citation, mark what couldn't be confirmed
`[VERIFY]` and list it under "Unverified", bump `last_verified`, and keep `references/README.md`
in step. Ship the change via `/batch-pr`. Never invent a source, quote or date.

## Rules

- The reviewers only read. This skill writes only the report, approved comments/issues, and pack
  updates through a PR.
- Never ask the owner for passwords, keys or account details. Play Console state comes from
  `PUBLISHING.md`, or by asking the owner what the screen shows.
- Send generic queries to the web, never project details.
