# Third-party notices

Some skills in `.claude/` are adapted from outside sources. Each carries a one-line source comment
under its frontmatter (or at the top of a script). The original licenses are reproduced below.

## mattpocock/skills (MIT)

Source: https://github.com/mattpocock/skills, taken via chronary's adaptation (upstream commit
`abeeaf9`, 2026-11-19; the same text ships with blissfullypassing's copies). Adapted for byrdman
in 2026-11.

| Skill here | Upstream path | Changes for byrdman |
|---|---|---|
| `grilling` | `skills/productivity/grilling` | Fact sources are DESIGN.md, ROADMAP.md, `research/`, issues and "Owner decision" comments; kids/no-ads/Full Flight as standing constraints; Play Console steps one per turn |
| `grill-me` | `skills/productivity/grill-me` | TRIGGER/SKIP line only |
| `retro` | `skills/engineering/retro` | Byrdman's environment: CLAUDE.md, `.claude/skills`, `.claude/agents`, hooks, memory, the CI workflow and `/batch-pr` gates; byrdman's recurring failure list |
| `writing-for-agents` (+ `SKILL-MECHANICS.md`) | `skills/productivity/writing-for-agents` | "Byrdman skill conventions" replaces chronary's; `SKILL-MECHANICS.md` unchanged |
| `session-handoff` | `skills/productivity/handoff` (via chronary's `session-handoff`, which folded in upstream `handoff`) | Writes `.claude/HANDOFF.md` for byrdman sessions (goal, state, files in flight, failed attempts, next step) |
| `diagnosing-bugs` (+ `scripts/hitl-loop.template.sh`) | `skills/engineering/diagnosing-bugs` | Byrdman repro ladder (seeded `:core` JUnit, replayed inputs, leased emulator, `git bisect run`) |

```
MIT License

Copyright (c) 2026 Matt Pocock

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Sources checked that need no notice here

- **blissfullypassing** `.claude/skills/*/LICENSE`: `grilling`, `grill-me`, `handoff`, `teach`,
  `to-questionnaire`, `wait-what` and `writing-for-agents` carry the Matt Pocock MIT license above;
  `apple-design` carries an MIT license by Emil Kowalski. Of these only `grilling`, `grill-me` and
  `writing-for-agents` are ported (covered above, via chronary); `apple-design` is not ported. The
  blissfullypassing agents (`pr-*`, `bug-*`), `git-guard.mjs`, `burndown/scripts/guard.mjs` and
  `/idea` carry no third-party license: they are the owner's own work.
- **pacesetters** `long-task-coordinator`: from the "agent-playbook" collection, shipped with no
  LICENSE file. Only its READ -> RECOVER -> DECIDE -> PERSIST -> REPORT loop is reused as an idea
  in `/batch-pr`'s `.batch-state.md`; no text is copied. Add its license here if text is ever
  copied.
- **ollama-mobile** (`run-on-emulator`, `run-emulator.ps1`, `check-repo-size.sh`,
  `merge-dependabot-prs`) and **ideaforge** (`android-verify`, `work-issues`): MIT, copyright 2026
  Jayson Petersen, the owner of this repo.
- **chronary** (`ci`, `ci-fix`, `audit-issue`; `session-handoff` is listed above), **agent-gpu** (`audit-issue`),
  **glean** (`triage-issue`) and the owner's earlier private project (`up-next`): the owner's own repos, no
  third-party license.
