---
name: retro
description: |
  Retrospective on a coding session: propose edits to byrdman's agent environment (CLAUDE.md,
  skills, agents, hooks, memory, gates), most severe first. Proposes; applies only what the owner
  picks.

  TRIGGER when the user says any of: "/retro", "retro", "retrospective", "what went wrong this
  session", "how do we stop this happening again", "improve the skills after this".

  SKIP when the user wants the session's state saved for a fresh session (use `/session-handoff`),
  or a bug in the game diagnosed (use `/diagnosing-bugs`).
allowed-tools: Read, Grep, Glob, Bash, Edit
---

<!-- Ported from mattpocock/skills (MIT) via chronary, see ../THIRD_PARTY_NOTICES.md -->

You suggest improvements to the coding agent's **environment** so future runs go better. You
suggest; you change nothing until the owner picks.

## Steps

1. Call the Skill tool with `writing-for-agents` for the style guide.

2. Read the primary sources for the session the owner names (default: this one). Past sessions
   are JSONL transcripts under `~/.claude/projects/C--git-byrdman/` (subagents too); search them
   with Grep, never read them whole. Also read `.batch-state.md` / `.claude/HANDOFF.md` if the
   session left one.

3. **Think carefully** about where the session lost time or made mistakes. Byrdman's recurring
   ones: context ran out mid-batch, two agents on one emulator or Gradle daemon, emulator and
   device-test flakes, save-version clashes between parallel batches, `0 tests` read as a pass,
   gameplay leaking into `:app`. Look for candidates in these categories:

   - **Navigation**: did finding a file or fact take long? Would a pointer in CLAUDE.md, a skill
     or DESIGN.md have saved it?
   - **Automated checks**: could a gate have caught it? Read the real ones first: `.github/workflows/android-game.yml`,
     the `/batch-pr` gates, `.claude/hooks/` (git-guard), the lint config, the `:core` test suite.
     A check that exists but is unwired or ignored is the finding, not a new check. A
     **mechanical** rule (a banned import such as `android.*` in `:core`, a file-location rule)
     belongs in a test or hook; only **judgement calls** belong in a reviewer agent.
   - **Review**: should `.claude/agents/pr-hunter.md` / `pr-refuter.md` gain, drop or sharpen a
     lens? _Use when_ a review let a bug through.
   - **CLAUDE.md size**: loaded every session. Does something belong in a skill or doc with a
     pointer left behind? _Use when_ an instruction was ignored or misapplied.
   - **Memory**: `~/.claude/projects/C--git-byrdman/memory/` (`MEMORY.md` index,
     `byrdman-game-v2.md`). Stale, duplicated, contradicted by the repo, or a correction the owner
     had to repeat? Live PR/agent status belongs in `.batch-state.md`, not memory.
   - **Skills and agents**: a skill misfired, was missed, or its steps were hand-written instead?
     Is a TRIGGER list wrong? Check `origin/main:.claude/skills` too.
   - **Tool economy**: huge reads, unfiltered `gh` or logcat output, oversized fan-outs, full
     device suites where one test class would do.
   - **No-ops**: steering text that doesn't change behaviour versus the default.
   - **Information access**: a fact the agent lacked (logcat, a test XML report, a screenshot).

4. Present the candidates in order of severity. For each: what happened (a quote or tool call as
   evidence), the proposed change, and the file it touches. Ask which to apply. Repo files
   (CLAUDE.md, `.claude/skills`, `.claude/agents`, `.claude/hooks`) change through a PR
   (`/batch-pr` rules); memory edits are made directly.

## Where things go

- `CLAUDE.md`: every session pays for it. Mostly navigation pointers and hard rules.
- Skills (`.claude/skills/`) and agents (`.claude/agents/`): procedures and reviewer lenses.
  Coding standards go to the review stage (`pr-hunter`), not CLAUDE.md, because the reviewer
  reads a diff while the builder is short on context.
- `android-game/DESIGN.md` and `research/`: product decisions and their evidence.
- Memory: facts about the owner and the machine the repo doesn't record (emulators, keys' locations).
