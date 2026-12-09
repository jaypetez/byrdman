---
name: grilling
description: |
  Grill the owner about a game-design plan, decision or idea in rounds until every branch of the
  design tree is settled.

  TRIGGER when the user says any of: "grill me", "poke holes in this", "interview me about this
  plan", "stress-test this idea", or before writing a batch issue whose owner decisions are still
  open.

  SKIP when the user wants an idea saved, not questioned (use `/idea`), or wants a finished issue
  checked against the code (use `/audit-issue`).
allowed-tools: Read, Grep, Glob, Bash, Agent
---

<!-- Ported from mattpocock/skills (MIT) via chronary, see ../THIRD_PARTY_NOTICES.md -->

Interview the owner relentlessly until you reach a shared understanding. Map it as a **design
tree**: every decision branches into the decisions that hang off it.

Work the tree in **rounds**. The **frontier** is every decision whose prerequisites are already
settled: the questions you can ask _now_ without guessing at answers you haven't heard yet. Ask the
whole frontier in one round: number each question and give your recommended answer. Then wait for
the answers before the next round.

Format a round like so:

```
**Q1 - <question title>**: <question body, with the choices if there are several>

Recommended: <your answer>

---

**Q2 - <question title>**: ...
```

Word each question so "yes" accepts your recommended answer.

Each round reshapes the tree: settled decisions push the frontier outward. Recompute it and ask
the next round. A question whose answer depends on another question still open in this round
belongs to a _later_ round.

Rounds are for **design decisions**. When the tree reaches steps the owner does by hand (a Play
Console click, a signing key, a store listing), switch to one step per turn and wait for
confirmation (`android-game/PUBLISHING.md` tracks those).

Finding _facts_ is your job, never the owner's. When a frontier question needs a fact, dispatch a
sub-agent with a fresh context to find it. Byrdman's fact sources:

- `android-game/DESIGN.md`: agreed decisions per version (v2, v3, v4, Monetization).
- `android-game/ROADMAP.md`: batches and what shipped.
- `android-game/research/` (`MONETIZATION.md`, `ECONOMY.md`, `FEATURES-v4.md`, ...).
- GitHub issues (`gh issue view <N> --comments`): the batch spec, and "Owner decision" comments.
- The `:core` code and its tests: what the sim actually does today (a headless run:
  `./gradlew :core:run --args="--seed 7 --ticks 3000"`).

A decision already recorded in DESIGN.md, a research doc or an "Owner decision" comment is
settled: cite it rather than re-asking, unless the owner wants to reopen it. Kids' audience,
no ads and the one-time Full Flight purchase are standing constraints; flag any branch that
strains them.

Don't block on a running exploration: only the questions downstream of it wait; ask the rest of
the frontier now.

In a non-interactive run or a subagent (no human to answer), don't grill: list the open decisions
with your recommended answers and stop.

The session is done when the frontier is empty: every branch visited, nothing silently assumed.
Do not act on it until the owner confirms the shared understanding. Then offer to write the
decisions where they belong: the issue body, DESIGN.md, or the research doc that led to them.
