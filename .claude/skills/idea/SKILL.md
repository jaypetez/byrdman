---
name: idea
description: |
  Capture or brainstorm game ideas for Byrdman, one markdown file per idea in
  `android-game/ideas/`, using a game-design template (pitch, player feel, mechanic, world, `:core`
  impact, kids/IAP implications, open questions).

  TRIGGER when the user says any of: "/idea", "I have an idea", "save this idea", "what if the
  bird could...", "brainstorm ideas for", "ideas for World N", "jot this down".

  SKIP when the idea is ready to build (file an issue and use `/batch-pr`), or needs its decisions
  settled now (use `grilling`).
allowed-tools: Read, Write, Glob, Grep
argument-hint: "<the idea or topic>"
---

<!-- Adapted from blissfullypassing's /idea -->

Two modes:
- **Capture**: one specific idea. Structure it into one file.
- **Brainstorm**: "ideas for X". Generate 5-8, keep the strong ones (one weak idea named honestly
  beats five filler ones), one file each.

## Ground it first

Skim what isn't already loaded:
- `android-game/DESIGN.md`: the one-button core, worlds 1-7, enemies, power-ups, rides, modes,
  monetization (free + one-time Full Flight, Supporter Pack, no ads, under-13s in the audience).
- `android-game/ROADMAP.md` and open issues (`gh issue list -L 100`): don't re-propose what
  shipped or is queued; build on gaps.
- `android-game/ideas/`: if it duplicates an existing idea, refine that file instead.

Brainstorm angles: one-button verbs (tap / hold / swipe) the bird doesn't have yet; a world's
theme pushed further; SCAMPER on a shipped mechanic; "what makes a 7-year-old laugh / quit?",
then invert the quit answers.

## Write it

`android-game/ideas/<short-kebab-slug>.md` (suffix `-2` if taken):

```markdown
# Idea: <title>

- **Captured:** <YYYY-MM-DD>
- **Status:** Unreviewed
- **Mode:** capture | brainstorm

## Pitch
<1-2 sentences a kid would get.>

## Player feel
<The moment it creates: the tension, the laugh, the "one more go". Which input (tap / hold / swipe)?>

## Mechanic
<Rules precise enough to test: what triggers it, what it changes, how long, how it ends.>

## Where it lives
<Which world(s) 1-7, which mode (stages, Endless, Zen, daily, events, remix), and free vs Full Flight.>

## `:core` impact
<New Tile/EntityKind chars, sim state, save keys and a save-version bump, determinism risks,
the exact `:core` test that would prove it. Anything that must stay in `:app` (drawing only).>

## Kids, IAP and policy
<Under-13 fit, Families policy, no ads, parental gate if it touches purchases, photosensitivity
(no flashing above 3 Hz), data collection (none by default).>

## Open questions
<Honest unknowns; mark hard ones [TBD]. Balance checks the autopilot could run.>
```

## Finish

List the files written (path + title). They're uncommitted; they land through a normal PR. Offer
`grilling` for an idea worth deciding, or filing an issue for one ready to build.
