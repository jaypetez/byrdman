---
name: session-handoff
description: |
  Write or read `.claude/HANDOFF.md` — a structured snapshot of the current Claude Code session (goal, state, files in flight, failed attempts, next step) so a fresh session can continue from exactly where this one left off. Use BEFORE running `/clear`, starting a new session, stepping away for a few hours, or when the current session keeps re-trying the same broken approach. The point is to defeat the failure mode where a long session accumulates bad assumptions, messy debugging attempts, and dead-end context that `/compact` carries forward instead of cleaning up — a full handoff + `/clear` gives a fresh agent the signal without the noise.

  TRIGGER when the user says any of: "session handoff", "wrap up the session", "wrap the session", "before I clear", "I'm about to /clear", "I'm stepping away", "I need a break", "hand off to a fresh session", "fresh start", "this session is getting dumb", "write a handoff", "create a handoff doc", "HANDOFF.md". Also trigger when the user says "/clear" or "starting a new session" in a way that implies they want continuity (not a clean slate).

  SKIP when: a `/batch-pr` run is in flight (its `.batch-state.md` in the worktree root is the handoff for that; write this one too only if the user asks), or the user wants to record long-term project memory (use the auto-memory system, not a per-session handoff).
model: sonnet
allowed-tools: Read, Write, Edit, Bash, Grep, Glob
argument-hint: "[optional notes — e.g. 'tried X and Y, both failed; next try Z'] or leave empty to read existing HANDOFF.md"
---
<!-- Ported from chronary's .claude/skills/session-handoff (same author); ideas from mattpocock/skills `handoff` (MIT), see ../THIRD_PARTY_NOTICES.md. -->

## Live context
- Current branch: !`git branch --show-current`
- Recent commits (last 10): !`git log --oneline -10`
- Uncommitted files: !`git status --short`
- Diff stat vs HEAD: !`git diff --stat HEAD`
- Current date: !`date -u +"%Y-%m-%d %H:%M UTC"`

## Why this skill exists

A long Claude Code session accumulates dead weight: failed debugging attempts, false assumptions absorbed from earlier turns, and tangents that bias every subsequent response. `/compact` preserves the *shape* of that conversation — it summarizes the mess instead of clearing it. The fix is a full handoff: write down the goal, the actual current state, and (critically) **what has already been tried and failed**, then `/clear` and have a fresh session read the handoff. The new session gets the signal without the noise.

`.claude/HANDOFF.md` is per-worktree and per-session: write it in the worktree you are working in (byrdman work happens in worktrees, never the main checkout `C:/git/byrdman`).

## Mode selection

- **Write mode** — arguments are provided, OR the user explicitly asks to write/update the handoff, OR the user signals they're about to `/clear` or step away.
- **Read mode** — no arguments AND the user signals they're resuming (just opened a session, just ran `/clear`, asks "where were we").

When ambiguous, default to write mode and confirm at the end.

---

## Write mode

Produce `.claude/HANDOFF.md` capturing the current session state. Overwrite any existing file — handoffs are ephemeral and per-session, not a log.

### Step 1 — Gather evidence in parallel

Run these reads concurrently (they're independent):

1. `git diff HEAD` — to know exactly what's changed but not committed.
2. `git diff --name-only HEAD~5..HEAD` — files touched in recent commits this session.
3. Re-skim the current conversation for: the user's original goal, any pivots, any approaches you tried that the user rejected or that failed mechanically (tests still red, build still broken, behavior unchanged).
4. Check `.claude/HANDOFF.md` if it already exists — note what's stale and replace, don't merge. If `.batch-state.md` exists in the worktree root, link it rather than restating it.
5. `powershell -NoProfile -File .claude/scripts/emulator-lease.ps1 list` — any emulator lease this session holds goes under Current state (release it before handing off unless the next session needs that exact emulator).

### Step 2 — Synthesize honestly

The single most valuable section is **Failed attempts**. Be specific and brutally honest:
- Useless: "tried adding logging".
- Actionable: "tried resetting `vy` in `android-game/core/src/main/kotlin/com/jaypetez/byrdman/core/Motion.kt:88` on landing. `GameTest.jumpBufferedOnLanding` still red: the buffer is consumed a tick earlier in `Game.step`. Reverted in commit abc123."

If you don't know why something failed, say so — "tried X, test still red, root cause unknown" is better than fabricating an explanation. The new session needs to know what *not* to repeat, and why, so it can route around it.

For **Next step**, pick the single most concrete thing to try next, not a menu of options. If there's a genuine fork in the road, name it as a fork ("decide between A and B") rather than burying the new session in three half-baked plans.

### Step 3 — Write `.claude/HANDOFF.md`

Use this exact structure. If a section genuinely has nothing in it, write `_(none)_` rather than deleting the header — consistent shape makes the file scannable.

```markdown
# Session Handoff

**Written:** {{DATE_UTC}}
**Worktree:** {{WORKTREE_PATH}}
**Branch:** {{BRANCH}}
**Last commit:** {{SHORT_SHA}} — {{COMMIT_SUBJECT}}

## Goal
{{One or two sentences: what is the user actually trying to accomplish in this session? Not "fix bug" — "make a jump pressed up to 4 ticks before landing fire on landing (v4 issue #NN)". Be specific enough that a fresh Claude could explain it back.}}

## Current state
{{Where do things actually stand right now? What works, what doesn't, what's half-done. Mention any uncommitted changes and what they represent. If tests are red, say which ones and why, with the counts from the XML. Note any emulator lease held and any open PR.}}

## Files in flight
{{Bulleted list of files currently being edited or central to the work. Use `path:lineNumber` where the line matters. Note which are committed vs uncommitted.}}

## Changes made this session
{{Summary of commits made in this session (subject lines + one-line description) plus a summary of uncommitted diff if any. Not a `git log` dump — a human-readable account of what direction the session moved in.}}

## Failed attempts
{{Critical section. Each entry: what was tried, where (file:line), what happened, and best-known reason it failed. If reason is unknown, say so. The point is to prevent the next session from re-running these experiments.}}

## Open questions / decisions pending
{{Anything the user needs to decide, or that's unresolved. Forks in the road. Ambiguities in the spec (DESIGN.md, the roadmap item or the v4 issue). _(none)_ if nothing.}}

## Next step
{{One concrete next action. Not "continue working on X" — "open `android-game/core/src/main/kotlin/com/jaypetez/byrdman/core/Game.kt`, find `step()`, and consume the jump buffer after the landing check". Specific enough to execute.}}

## Useful context the next session won't have
{{What did you learn this session that isn't obvious from the code or git history? Quirks discovered, dead ends ruled out for reasons not visible in commits, conversation decisions ("user said don't bother with X"), gotchas. This is the part that prevents the next session from rediscovering the same things the hard way.}}

## Suggested skills
{{Which skills the next session should reach for first, and why — e.g. "`/android-verify`: rung 1 is `./gradlew :core:test --tests 'com.jaypetez.byrdman.core.GameTest'`, already red", "`/batch-pr`: resume from `.batch-state.md`, step 6, three threads open". _(none)_ if nothing obvious.}}
```

**Link, don't copy.** Anything already recorded in another artifact (the issue body, `DESIGN.md`, `ROADMAP.md`, a PR description, `.batch-state.md`, a commit message, a diff) gets referenced by path, URL or `#N`, not restated. The handoff carries only what lives nowhere else.

**Redact.** No tokens, keystore passwords, signing keys or Play Console credentials in the handoff: write `<REDACTED>` in their place.

`.claude/HANDOFF.md` is not committed: never `git add` it.

### Step 4 — Report back

Confirm to the user in 2-3 lines:
- "Wrote `.claude/HANDOFF.md` ({{N}} sections)."
- The one-line goal you captured (so they can spot misreadings before clearing).
- A reminder: "Run `/clear` (or start a new session) and your first message should be: `read .claude/HANDOFF.md and continue`."

Do not ask the user to review the handoff section-by-section unless they request it — the format is fixed and the content is derived from session state. Just surface the goal line as a sanity check.

---

## Read mode

User opened a session and wants to pick up where the last one left off.

1. Read `.claude/HANDOFF.md`. If it doesn't exist, say so; if `.batch-state.md` exists, offer to resume `/batch-pr` from it instead.
2. Verify the handoff isn't stale: compare its `Last commit` to current `git log -1 --format=%h`. If they differ, the branch has moved since the handoff was written — flag this prominently and check `git log {{handoff_sha}}..HEAD --oneline` to see what landed in between.
3. Verify the branch and worktree match: compare `Branch:` to `git branch --show-current` and `Worktree:` to the current directory. If different, flag it.
4. Skim **Failed attempts** carefully — these are the highest-signal lines. Surface them in your summary so the user can confirm they still apply (sometimes a failed attempt becomes viable after a dependency upgrade or a related fix).
5. Echo back a tight summary: **Goal · Where we are · Next step · Things to NOT re-try**. Under 15 lines.
6. Ask the user: "Continue from the next step, or take a different direction?" Don't immediately start coding — give them a chance to redirect or amend.

If the handoff is more than 24 hours old, mention that explicitly and ask whether it's still relevant before acting on it. An emulator lease it mentions has likely gone stale by then: re-claim rather than reuse.
