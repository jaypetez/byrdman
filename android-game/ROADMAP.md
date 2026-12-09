# Byrdman v2 roadmap

Each line is one batch, shipped as one PR with `/batch-pr` (`.claude/skills/batch-pr/SKILL.md`):
build, all tests green, PR, two-model review, address the threads, admin merge.
The decisions behind these batches are in [DESIGN.md](DESIGN.md).

- [x] **0. Baseline:** the v1 endless runner, CI, this roadmap and the `/batch-pr` skill.
- [x] **1. Engine rework:** tile terrain (solid, one-way, ceilings), stages written as ASCII chunks,
  hearts and invincibility, checkpoints, finish flag, slide and fast-fall, the seed throw, an
  autopilot that slides and throws, and stage results (stars).
- [x] **2. Obstacles:** moving and crumbling platforms, springs, speed strips, updrafts, saws,
  crushers, swinging spiked balls, falling rocks, low ceilings.
- [x] **3. Enemies and power-ups:** sine flyers, divers, hoverers, acorn squirrels, cannons and their
  projectiles; shield, coin magnet, seed refill, extra heart.
- [x] **4. Art:** Kenney Pixel Platformer (CC0), sprite atlas, animation, tiles, parallax, particles,
  screen shake.
- [x] **5. Screens:** title, world map, stage select, pause, results with stars, saved progress,
  swipe gestures.
- [x] **6. Content:** World 1 Meadow and World 2 Forest (4 stages and a boss each), plus Endless
  mode rebuilt on the new content. A test checks that every stage can be finished.
- [x] **7. Device end-to-end:** menu → stage → finish → stars saved, all with real gestures.

# v3 roadmap (agreed 2026-11-26)

Same loop per batch. The choices behind these are in [DESIGN.md](DESIGN.md#v3-agreed-2026-11-26).

- [x] **8. Settings and saves:** a settings screen (audio, feel and motion, assist, controls, data).
  Settings are saved, the save format gets a version, Android Auto Backup covers progress and
  settings, reset progress asks first, and there are left-handed (mirrored) controls and a swipe
  sensitivity setting.
- [x] **9. Audio:** the CC0 chiptune set. Music per screen and world (title, Meadow, Forest, boss,
  Endless) loops and crossfades, sound effects come from game events, music and effects have
  their own on/off and volume, the game is quiet when the phone is on silent, and there is a
  `CREDITS.md`.
- [x] **10. Feel and assist:** haptics on game events, screen shake and reduced motion toggles,
  game speed (70/85/100%), and extra hearts. An assisted clear can't earn the no-damage star.
- [x] **11. Tutorial:** Training 0-1 becomes a guided first stage. It pauses at each new move and
  shows a hand animation until you do it. It runs on first launch and can be replayed from Settings.
- [x] **12. Coins, missions, achievements, stats:** a coin wallet, 3 active missions that pay out
  coins, achievements stored locally, and a lifetime stats screen.
- [x] **13. Skins and shop:** cosmetic bird skins and hats in pixel art, bought with coins. The
  equipped one shows in game and on the menus.
- [x] **14. Daily challenge:** a run built from the date each day, with its own best score and a
  coin reward, offline.
- [x] **15. Ghosts:** a see-through replay of your best run on each stage and on the daily, built
  on the existing deterministic replays.
- [x] **16. Iron stages, time stars, Zen mode:** once a stage has 3 stars, a one-heart Iron version
  and a target time unlock. Zen mode is Endless with no hearts, no score and no game over.
- [x] **17. World 3:** a new world (Snowy Peaks) with 4 stages and a boss, built on the existing
  mechanics. A test checks that every stage can be finished.
- [x] ~~**18. Play Games leaderboards:** Endless and the daily, through Google Play Games. This needs
  a Play Console app and the app published to at least internal testing, so it comes last and is
  hidden when Play Games is not available. Carried into v4 below as [#50](https://github.com/jaypetez/byrdman/issues/50).~~
  (dropped 2026-11-30 — see `research/PLAY-GAMES.md` (#50 closed).)

# v4 roadmap (agreed 2026-11-27)

Same loop per batch, one PR each with `/batch-pr`; no merge without the full two-model review and
every thread resolved (see the repo's `CLAUDE.md`). Each batch's issue is its spec; the choices
behind them are in [DESIGN.md](DESIGN.md#v4-agreed-2026-11-27).

- [x] **19. Readable controls panel, v4 plan, `CLAUDE.md`** ([#34](https://github.com/jaypetez/byrdman/issues/34)):
  the start screen's controls in a dark panel with gesture icons and bigger text, mirrored for
  left-handed play, with a contrast test on every world; this plan; merge rules in `CLAUDE.md`.
- [x] **20. Time of day and weather per stage** ([#35](https://github.com/jaypetez/byrdman/issues/35)):
  dawn to night skies, tints and a sun or moon; rain, fog, leaves, petals, snow, blizzard or
  fireflies; set in `stages.txt` for all 18 stages. Rendering only (fingerprints unchanged).
- [x] **21. A backdrop per stage** ([#36](https://github.com/jaypetez/byrdman/issues/36)): new
  4–5 layer parallax sets plus far fog (hills, lake, ruins, caves, frozen lake); every stage
  names one that exists, and no two stages in a world share both backdrop and time of day.
- [x] **22. Stage gimmicks** ([#37](https://github.com/jaypetez/byrdman/issues/37)): wind zones,
  ice, darkness with a lantern, a rising flood, a chasing wall; at least one stage per world;
  replay and `copy()` tests; the autopilot still clears all; target times regenerated.
- [x] **23. World 4: Desert canyon** ([#38](https://github.com/jaypetez/byrdman/issues/38)):
  4 stages and a vulture boss; quicksand, sandstorm gusts, cacti, scorpions, tumbleweeds;
  unlocks after 3-5.
- [x] **24. World 5: Volcano** ([#39](https://github.com/jaypetez/byrdman/issues/39)): 4 stages
  and a phoenix boss; lava pits, rising lava, fire spouts, crumbling basalt, fire bats; unlocks
  after 4-5.
- [x] **25. World 6: Sky castle** ([#40](https://github.com/jaypetez/byrdman/issues/40)): 4 stages
  and a storm eagle boss; bouncy clouds, gusts, ramparts, lightning with a warning flash;
  unlocks after 5-5.
- [x] **26. World 7: Night city rooftops** ([#41](https://github.com/jaypetez/byrdman/issues/41)):
  4 stages and a bat boss; lamp-lit dark streets, rooftop gaps, chimneys, neon-sign platforms,
  pigeons; unlocks after 6-5; final credits and achievements updated.
- [x] **27. Hidden feathers, in tiers** ([#42](https://github.com/jaypetez/byrdman/issues/42)):
  5 per stage, 3 coloured tiers on different routes; a new save version; progress on stage
  select; missions and achievements; a test that every feather in every tier is reachable.
- [x] **28. Secret bonus stages** ([#43](https://github.com/jaypetez/byrdman/issues/43)): one per
  world, unlocked by all of its world's tier-1 (Sky) feathers (owner decision on #43: no key); short and coin-rich; lock icons and
  hints. Needs 27.
- [x] **29. Practice mode** ([#44](https://github.com/jaypetez/byrdman/issues/44)): any cleared
  stage from any checkpoint or a frozen snapshot, instant retry; records nothing; a PRACTICE badge.
- [x] **30. Power-ups** ([#45](https://github.com/jaypetez/byrdman/issues/45)): coin magnet, mega,
  rocket burst with HUD timer rings; shop upgrades; not in Iron, the daily or ranked boards;
  replay and `copy()` tests.
- [x] **31. Ride and transform sections** ([#46](https://github.com/jaypetez/byrdman/issues/46)):
  glider, mine cart, snowboard and bubble (owner decision); marker tiles; at least one stage per
  world where it fits (worlds 1–5 now, sky and night city after they merge); the autopilot rides them.
- [x] **32. Birds with abilities** ([#47](https://github.com/jaypetez/byrdman/issues/47)): high
  jumper, dasher, glider, tough bird; chosen in the shop; ranked runs and Iron use the standard
  bird or keep separate records; replays record the bird.
- [x] **33. Remix mode** ([#48](https://github.com/jaypetez/byrdman/issues/48)): 5 or 10 short
  pieces from a seed across unlocked worlds; a best per length; optional ghosts; deterministic.
- [x] **34. Seasonal events** ([#49](https://github.com/jaypetez/byrdman/issues/49)): Halloween,
  winter holidays, spring and summer by device date, offline; decorations, an event hat, 3 event
  missions; the daily's clock-skew rules; a setting to turn them off.
- [x] **35. Full Flight unlock** ([#55](https://github.com/jaypetez/byrdman/issues/55)): free to
  try, with a one-time $3.99 unlock through Play Billing v8 and no ads.
  - Everything in World 1 is free (stages, boss, Iron, feathers, its bonus stage, practice), as are
    Training, Endless, Zen, the daily and ghosts.
  - Worlds 2–7, remix and seasonal events need Full Flight. Achievements for those worlds show a
    "Full Flight" tag. Records already earned are kept.
  - The paywall shows after the World 1 boss and on locked cards, never mid-run.
  - The unlock is stored outside Android backup and re-checked with Play on resume.
  - Also: restore, Play Pass, and a fake billing provider for debug builds and tests.
  - Full table: `research/MONETIZATION.md`.
- [x] **36. Supporter Pack** ([#56](https://github.com/jaypetez/byrdman/issues/56)): a cosmetic-only
  purchase with exclusive skins and hats, and a thank-you in the credits. It is sold in its own
  "Support Byrdman" section, never mixed with coin items (Families policy).
- [ ] **Store and policy setup** ([#57](https://github.com/jaypetez/byrdman/issues/57)): tasks for the owner
  in Play Console: the Families declarations, a privacy policy, the Data safety form, store copy and Play Pass.
- [x] ~~**18. Play Games leaderboards**~~ ([#50](https://github.com/jaypetez/byrdman/issues/50)):
  **dropped on 2026-11-30.** The owner declined Play Games Services and the offline competition
  alternatives for now. Play Games on PC is parked in
  [#116](https://github.com/jaypetez/byrdman/issues/116). See `research/PLAY-GAMES.md`.

## v5: new worlds
Decided 2026-11-30; the research and ranking are in `research/FEATURES-v5.md`.
- [x] **37. World 8: Coral reef** ([#111](https://github.com/jaypetez/byrdman/issues/111)): swim
  sections, currents, air bubbles, jellyfish and pufferfish, a giant hermit crab boss, and bonus
  stage 8-B. It is part of Full Flight.
- [x] **38. World 9: Moon** ([#112](https://github.com/jaypetez/byrdman/issues/112)): low gravity,
  jet bursts, meteor showers, rovers, a giant UFO boss, and bonus stage 9-B. It is part of
  Full Flight and depends on #111.
- [x] **39. World 10: Clockwork Tower** ([#114](https://github.com/jaypetez/byrdman/issues/114)):
  the last world. Turning gears, swinging pendulums, conveyor belts and a time-slow bell; cuckoo
  birds, wind-up beetles, steam pistons and toy-soldier drummers; the **Mecha Crow King** final
  boss in 3 phases with a checkpoint between each; and bonus stage 10-B. It is part of Full Flight
  and depends on #112.
- [x] **40. The finale** ([#115](https://github.com/jaypetez/byrdman/issues/115)): wordless ending
  panels (the clock restarts, the first sunrise), a playable credits flight through all ten worlds
  (coins pay only once), and the gold Byrdman: granted with the ending for beating the Mecha Crow
  King (owner decision relayed mid-batch; #115 had every tier-1 feather), with a fifth ending panel. It depends on #114.

## Launch 1.0
Decided 2026-12-01; the owner decisions, the Play requirements checklist and the licence and IP
audit are in [`research/LAUNCH.md`](research/LAUNCH.md) ([#149](https://github.com/jaypetez/byrdman/issues/149)).
The batches are the [Launch 1.0 milestone](https://github.com/jaypetez/byrdman/milestone/3).
