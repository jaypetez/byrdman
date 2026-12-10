# Difficulty curve audit (polish P3, #83–#87, #90)

**Decision (owner, 2026-11-28):** a *steady climb*. Worlds 2–3 are eased, Worlds 4–7 ramp up,
and World 7 with its final boss is the hardest. Nothing is brutal: the audience includes under-13s.
On review of PR #104 the owner added that **each world has its own look and feel**: most of a
World 6 or 7 stage's difficulty must come from that world's own mechanics, not from older
worlds' critters. Recorded in `DESIGN.md` (Structure) and enforced by `DifficultyCurveTest`.

## Method

`core/src/commonTest/kotlin/.../Difficulty.kt` (run by `DifficultyCurveTest`, which writes
`core/build/difficulty.txt`):

- The default `Autopilot` plays the stage. Every jump or slide press (throws are not dodges) is
  then replayed from a copy of the game 1 to 8 ticks earlier, with the same inputs.
- A **close dodge** is a press that can't start 4 ticks (67 ms) early without a hit, a death or a
  fall: a press a person has to time. The autopilot is never hit, so this stands in for a
  person's near misses.
- Each close dodge is put down to the chunk of the **hazard it dodges** (where the earlier try was
  hit or fell), not the chunk the bird pressed in. Before the review it was the press position,
  which put a hop over `spikes2` down to the `stairs` before it.
- **Arena:** close dodges from the boss waking to its defeat. **Fight:** that stretch's length.
- **Own chunk:** a chunk whose home world (the first world stage that uses it, as for remix) is
  the stage's world.

The same tool reproduces the original balance audit's numbers exactly on `main`.

## Per world (average close dodges per stage, boss stage included)

| World | Before (main) | First PR round | After review |
|---|---|---|---|
| 1 Meadow | 4.2 | 4.4 | 4.0 |
| 2 Forest | 12.2 | 7.2 | 7.2 |
| 3 Snowy Peaks | 12.2 | 7.4 | 7.4 |
| 4 Desert | 8.6 | 8.0 | 8.0 |
| 5 Volcano | 7.8 | 8.6 | 8.2 |
| 6 Sky castle | 0.4 | 9.0 | 9.0 |
| 7 Night city | 3.4 | 10.4 | 10.2 |
| 8 Coral reef | — | — | 11.2 |
| 9 Moon | — | — | 12.6 |
| 10 Clockwork Tower | — | — | 15.0 |

The climb is strict: each world's average is above the one before (`DifficultyCurveTest`).

## Per stage

`close` is the stage's close dodges. *Own* is the share of a World 6 or 7 stage's close dodges
(boss fight aside) that come from its own world's chunks. The "before" boss-stage totals use the
audit's arena counts, from `main`'s boss beats.

| Stage | Before | First round | After | After: by chunk (hazard's chunk) | Own (first round → after) |
|---|---|---|---|---|---|
| 1-1 | 3 | 3 | 3 | spikes2×3 | |
| 1-2 | 5 | 5 | 4 | spikes2×3 gap4×1 | |
| 1-3 | 3 | 4 | 4 | double_gap×2 spikes2×1 squirrel×1 | |
| 1-4 | 6 | 6 | 5 | double_gap×3 spike_gap×2 | |
| 1-5 | 4 | 4 | 4 | spike_gap×2 double_gap×1 spikes2×1 | |
| 2-1 | 12 | 5 | 5 | double_gap×2 flyers×1 hover_pit×1 spike_gap×1 | |
| 2-2 | 13 | 6 | 6 | diver_gap, double_gap, hover_pit, spikes2, squirrel, squirrel_steps ×1 | |
| 2-3 | 15 | 10 | 10 | diver_gap×2 and eight others ×1 | |
| 2-4 | 12 | 7 | 7 | spike_gap×3 diver_gap, double_gap, hover_pit, mover_gap ×1 | |
| 2-5 | 9 | 8 | 8 | spike_gap×3 owl_arena×2 double_gap, hover_pit, squirrel_steps ×1 | |
| 3-1 | 16 | 9 | 9 | hawk_pass×3 snow_drifts×2 and four others ×1 | |
| 3-2 | 13 | 7 | 7 | diver_gap×2 hawk_pass×2 glacier_steps, snow_drifts, snowball_alley ×1 | |
| 3-3 | 9 | 6 | 6 | hawk_pass×2 avalanche_run, cannon_ridge, hover_pit, snowball_alley ×1 | |
| 3-4 | 15 | 8 | 8 | hawk_pass×3 cannon_ridge×2 snowball_alley×2 glacier_steps×1 | |
| 3-5 | 8 | 7 | 7 | hawk_pass×2 and five others ×1 | |
| 4-1 | 7 | 6 | 6 | diver_gap×2 quicksand_cactus×2 bc_cactus, sand_gust ×1 | |
| 4-2 | 14 | 11 | 11 | mesa_scorpions×3 cactus_garden×2 diver_gap×2 quicksand_cactus×2 bc_cactus, spike_gap ×1 | |
| 4-3 | 9 | 10 | 10 | diver_gap×2 mesa_scorpions×2 quicksand_cactus×2 sand_gust×2 bc_cactus, cactus_garden ×1 | |
| 4-4 | 9 | 9 | 9 | diver_gap×2 mesa_scorpions×2 quicksand_cactus×2 and three others ×1 | |
| 4-5 | 4 | 4 | 4 | bc_cactus, cactus_garden, scorpion_den, vulture_arena ×1 | |
| 5-1 | 6 | 8 | 8 | diver_gap×2 lava_pools×2 lava_steps×2 basalt_steps, bc_basalt ×1 | |
| 5-2 | 13 | 13 | 11 | diver_gap×2 lava_pools×2 lava_steps×2 spike_gap×2 and three others ×1 | |
| 5-3 | 8 | 8 | 8 | lava_pools×2 lava_steps×2 and four others ×1 | |
| 5-4 | 7 | 7 | 7 | lava_pools×2 lava_steps×2 basalt_steps, bc_basalt, mover_gap ×1 | |
| 5-5 | 5 | 7 | 7 | diver_gap×2 lava_pools×2 phoenix_arena×2 bc_basalt×1 | |
| 6-1 | 0 | 9 | 9 | rampart_hops×3 diver_gap×2 gust_islands×2 bolt_hops×1 cloud_perch×1 | 0/9 → 7/9 |
| 6-2 | 2 | 9 | 8 | rampart_hops×3 hawk_pass×2 bolt_hops×1 cloud_perch×1 gust_islands×1 | 0/9 → 6/8 |
| 6-3 | 0 | 9 | 9 | rampart_hops×3 diver_gap×2 gust_islands×2 bolt_hops×1 cloud_perch×1 | 0/9 → 7/9 |
| 6-4 | 0 | 9 | 9 | rampart_hops×3 gust_islands×2 hawk_pass×2 bolt_hops×1 cloud_perch×1 | 0/9 → 7/9 |
| 6-5 | 0 | 9 | 10 | eagle_arena×3 rampart_hops×3 diver_gap×2 bolt_hops×1 cloud_perch×1 | 0/6 → 5/7 |
| 7-1 | 4 | 9 | 10 | roof_hops×2 and eight own ×1, diver_gap×1 | 1/9 → 9/10 |
| 7-2 | 4 | 10 | 9 | chimney_gap×2 neon_hop×2 roof_hops×2 smoke_gap×1 hawk_pass×2 | 4/10 → 7/9 |
| 7-3 | 2 | 11 | 11 | chimney_gap×2 dark_ledges×2 roof_hops×2 smoke_gap×2 neon_hop, pigeon_gap ×1 diver_gap×1 | 1/11 → 10/11 |
| 7-4 | 6 | 12 | 11 | neon_hop×2 roof_hops×2 bc_neon, chimney_gap, dark_ledges, neon_gap, smoke_gap ×1 hawk_pass×2 | 3/12 → 9/11 |
| 7-5 | 1 | 10 | 10 | bat_arena×5 roof_hops×2 chimney_gap, pigeon_gap, smoke_gap ×1 | 1/5 → 5/5 |

First round, Worlds 6–7 borrowed almost all their close dodges: across W6–W7 there were 17
`diver_gap` and 13 `hawk_pass` uses. After review they have at most one each per stage. The new
own chunks are as follows.

**Sky** (each lands you on a small spot over a cloud gap):
- `rampart_hops`: rampart pillars one tile up (3 close dodges).
- `gust_islands`: little islands in a tailwind (2).
- `cloud_perch`: a cloud throws you onto a lone tower (1).
- `bolt_hops`: lightning on the ledge before an island (1).

**Night**:
- `roof_hops`: roofs up and down with gaps between (2).
- `chimney_gap`: a chimney at a roof's edge (1).
- `pigeon_gap`: a pigeon at a gap's lip (1).
- `smoke_gap`: a smoking chimney just before a gap (1).
- `dark_ledges`: little lamplit roofs between gaps, in the dark (1).

Every one of them is finished by the autopilot with every bird and without throws, at eight
arrival times. Theme pieces the first round deleted are back where the 60–90 s length allows:

- `lightning_row` in 6-1.
- `lightning_rampart` in 6-4 and 6-5.
- `cloud_lightning` back in 6-2, and still in 6-3 and 6-4.
- `roof_steps` in 7-2 and 7-4.
- `pigeon_roof` in 7-2 and 7-4.
- `chimney_row` stays in 7-2 and 7-3.

The night pieces are still fewer than on `main`: the new night chunks took their room. 1-2, 1-4
and 5-2 each lost one use of a chunk that had made 4 close dodges in the stage (#84's cap is per
chunk name, all uses together). A neon variant with short hops after its sign (`neon_ledges`) was
dropped: every gap in a sign chunk must have its own sign (`NightTest`).

## Bosses

| Boss | Crow | Owl | Hawk | Vulture | Phoenix | Thunder Hawk | Giant Bat |
|---|---|---|---|---|---|---|---|
| Arena close dodges, before | 0 | 2 | 0 | 1 | 2 | 0 | 0 |
| Arena close dodges, after | 0 | 2 | 1 | 1 | 2 | 3 | **5** |
| Fight length, after (s) | 13.3 | 15.1 | 19.7 | 22.9 | 35.4 | 34.0 | 34.8 |

The crow has 7 hits (5 on `main`, 6 in the first round): its fight lasts 13.3 s (6.2 s on main,
8.2 s with 6 hits). A hit that just misses its window waits a whole beat, so 7 hits land over
10 s rather than at it. From the hawk on, no arena asks for fewer close dodges than the one before.

A fight still on at the gate pins the bird there until it dies stuck, and the boss comes back at
full strength. So every arena leaves at least 6 s between the autopilot's perfect fight and the
gate (`DifficultyCurveTest`): room for a missed opening or two. The crow's arena gate moved 40
tiles later (2 s spare at 7 hits before, now 7 s) and the owl's 24 tiles (3.9 s before, now 7 s),
each with a seed pouch and coins in the new stretch.

## Endless (200 seeds, chunk difficulty `d` by index)

| Chunks | Before: mean d | Before: d2 share | After: mean d | After: d2 share | Same chunk twice in a row, after |
|---|---|---|---|---|---|
| 1–15 | 1.06 | 24% | 1.06 | 24% | unchanged (71 of 2800) |
| 16–40 | 1.33 | 46% | 1.39 | 52% | 0 of 5000 (90 before) |
| 41–80 | 1.32 | 46% | 1.57 | 66% | 0 of 8000 (135 before) |
| 81–120 | 1.33 | 47% | 1.78 | 82% | 0 of 8000 (139 before) |
| 121–200 | 1.32 | 46% | 1.83 | 86% | 0 of 16000 (280 before) |

From chunk 16 on, the share drawn from the hardest chunks allowed grows by 1/120 a chunk, and
reaches its cap of 75% at chunk 106. The first 15 picks and the daily are unchanged. **Zen keeps
the "before" column** (it is the gentle mode and its speed never climbs): `ContentTest` checks
that Zen's chunks are exactly the plain picks.

## World 8, the coral reef (batch 37, #111)

World 8 joined the curve after the audit, so it has no "before" or "first round" columns: its row
is measured on the batch-37 branch with the same tool. It averages **11.2** close dodges a stage,
above World 7's 10.2, and every one of them comes from the reef's own chunks.

| Stage | Close | By chunk (hazard's chunk) |
|---|---|---|
| 8-1 | 11 | shell_hops×3 coral_gap×2 coral_heads×2 coral_hops×2 bc_coral, tide_pools ×1 |
| 8-2 | 9 | coral_gap×2 coral_heads×2 coral_hops×2 bc_coral, reef_steps, tide_pools ×1 |
| 8-3 | 10 | coral_gap×2 coral_heads×2 coral_hops×2 bc_coral, jelly_curtain, reef_steps, tide_pools ×1 |
| 8-4 | 12 | shell_hops×3 coral_heads×2 coral_hops×2 bc_jelly, coral_gap, puffer_reef, reef_steps, tide_pools ×1 |
| 8-5 | 14 | crab_arena×7 coral_heads×2 coral_hops×2 bc_coral, reef_steps, tide_pools ×1 |

- **Swimming is gentle by measure.** A stroke rises about 1.7 tiles and the bird sinks about 0.45
  units a tick, so a stroke made a few ticks early still clears what it was for: open water asks
  for almost no close dodges, even with jellyfish and pufferfish in it (a first round of lanes
  between urchins and coral made none, or hit the autopilot at every arrival). The water's
  timing is in the critters' beats (`jelly_curtain`, `puffer_reef`, `bc_jelly`); most of the
  reef's close dodges are on the sand between the swims: coral heads (spikes, drawn as coral) and
  tide pools (gaps), with sand bars to land on (`shell_hops`, `coral_hops`, `reef_steps`, `coral_gap`).
- **The giant crab** asks for 7 close dodges in its fight (the bat 5): low snaps followed hard by
  a bubble at head height, a high snap followed by a low one, and coral lying on the sand. Its
  fight takes the autopilot 21.6 s, with 18.7 s of runway to spare before the gate (6 s needed).
- 8-5 has no water: like every boss stage it has no gimmick section (batch 22's rule), so its
  stretch before the arena is on the sand.

## World 9, the Moon (batch 38, #112)

World 9 joined the curve the same way as World 8: measured on the batch-38 branch with the same
tool, no "before" columns. It averages **12.6** close dodges a stage, above World 8's 11.2, and
every one comes from the Moon's own chunks (World 10, the Clockwork Tower, has to climb above it).

| Stage | Close | By chunk (hazard's chunk) |
|---|---|---|
| 9-1 | 10 | crater_hops×3 rim_hops×3 rock_craters×2 crater_rims, rover_ledges ×1 |
| 9-2 | 14 | cave_hops×3 crater_hops×3 rim_hops×3 rock_craters×2 rover_ledges×2 crater_rims×1 |
| 9-3 | 12 | cave_hops×3 crater_hops×3 rim_hops×3 shelf_hops×2 rim_steps×1 |
| 9-4 | 12 | cave_hops×3 crater_hops×3 rim_hops×3 shelf_hops×2 crater_rims×1 |
| 9-5 | 15 | ufo_arena×11 rim_hops×3 crater_rims×1 |

- **Low gravity is gentle by measure.** A held jump carries about 8 tiles and hangs about a second,
  so a press made a few ticks early still clears almost anything on open ground: the first round
  of Moon chunks (wide craters, meteor showers on the dust, rovers on flat ground, a crumbling
  bridge) asked for one close dodge between them. The timing comes back where a floaty jump is too
  much: little crater floors three tiles apart (a full jump carries past them, so each is a hop,
  timed off the lip: `crater_hops`, `rim_hops`, `rock_craters`, `rim_steps`), and rock shelves hung
  with crystals over them that stop a full jump (`cave_hops`, `shelf_hops`). They were found by
  sweeping crater, floor and shelf sizes and measuring each piece alone; pits four tiles wide or
  more asked for none.
- **Meteors are fair, so they are no timing.** A meteor on a little crater floor (where a forced
  hop lands) had no answer at a few arrivals, so meteors keep 9 columns clear past a gap or a step
  up (the lightning rule at the Moon's jump length), and their 70-tick warning is longer than any
  jump is in the air. On open dust they are a reading test, not a timing one. Rovers likewise:
  a rover driving on a little crater floor (`rover_hops`, two close dodges) left a few arrivals
  with nowhere to land, so rovers drive on wide ground only.
- **The giant UFO** asks for 11 close dodges in its fight (the crab 7). They come from its three
  pairs a beat: a probe dropped to lie on the dust, then a slow ray timed to reach the bird as he
  reaches the probe, so the hop over one must be timed against the other (the first pair is met
  slowed by the tractor beam). The pairs are fragile to tune: a ray 25 ticks after its probe left
  the autopilot no answer at all, 20 or 30 ticks after it nothing to time; 52, 50 and 46 ticks give
  each pair two ticks of slack. Its fight takes the autopilot 26.4 s, with 10.1 s of runway to
  spare before the gate (6 s needed).
- The autopilot gets finer holds on the Moon only (`Autopilot.MOON_EXTRA`): with the run's holds
  alone the high jumper's floaty hops overshot the little crater floors. Every Earth run plays
  exactly as before.

## World 10, the Clockwork Tower (batch 39, #114)

World 10, the last world, joined the curve the same way: measured on the batch-39 branch with the
same tool. It averages **15.0** close dodges a stage, above World 9's 12.6, and every one comes from
the tower's own chunks. The Mecha Crow King's fight asks for 15 (the UFO 11): the hardest fight in
the game, and the `DifficultyCurveTest` "hardest boss" check now names him.

| Stage | Close | By chunk (hazard's chunk) |
|---|---|---|
| 10-1 | 13 | belt_gap×3 belt_hops×3 garden_hops×3 beetle_belts×2 hedge_steps×2 |
| 10-2 | 14 | pipe_hops×3 piston_belts×3 gear_hops×3 piston_row×3 gear_pair×2 |
| 10-3 | 15 | cuckoo_hall×3 cuckoo_steps×3 pendulum_cuckoo×3 belt_cuckoos×3 bc_gear, bc_pendulum, pendulum_intro ×1 |
| 10-4 | 15 | bell_drummers×3 bell_hops×3 drummer_ledges×3 rafter_hops×3 tower_mix×3 |
| 10-5 | 18 | king_arena×15 garden_hops×3 |

- **The tower's own things are gentle by measure.** A first round of chunks built on gears,
  pendulums, pistons, cuckoos, beetles and drummers on open ground asked for 1 to 5 close dodges a
  stage: each of them is told well ahead (steam, a cracking door, a key slowing, an arm lifting) and
  can be met a few ticks early. A piston's 40-tick flame is jumped from anywhere in a three-tile
  window; a cuckoo is slid under the same. Two pistons out of step under a low roof did ask for
  timing, but the autopilot could not always answer them (a hit at some arrivals), so they were not
  used.
- **The timing is in little holes.** A sweep of runs of four holes (2, 3 or 4 wide), the floors
  between them (2, 3 or 4 wide), a low beam over them (none, or spiked at row 6 or 7) and belt
  floors (none, back, forward, both) measured each alone: holes 3 wide between 3-wide floors with no
  beam, holes 2 wide between 3-wide floors under a beam at row 6 (belts or not), holes 4 wide under a
  beam at row 7, and 2-wide holes between back-belt floors each asked for three. Every tower piece
  now ends in such a run after its own thing (the belts, a gear's gap, the pistons, the cuckoos, the
  drummers, the bell), so each stage features one or two of the tower's things and its holes carry
  the timing: no piece asks for more than three in a stage (`DifficultyCurveTest`), and the belts
  change every hop's length.
- **Fair landings.** No floor piston, beetle, cuckoo or drummer stands within 6 columns past a gap
  or a step up (`ContentTest`); a cuckoo and a beetle first written five columns past a step were
  moved. A drummer's cork rolls off the end of its ledge, so it never meets a runner stepping up onto
  it from below (bc_drummer was hit at some arrivals at the tough bird's pace before that).
- **The Mecha Crow King** asks for 15 close dodges in a 45.7-s fight (phases about 13, 17 and 15 s,
  with two 2-s staggers), with 10.2 s of runway to spare (6 s needed); a respawn in phase 2 or 3
  comes back at the arena's flag with the whole clock face, and more to spare (`BossTest`). His
  close dodges come from pairs, as the UFO's did: in phase 1 a bone dropped to lie ahead with a
  ground shot rolled to arrive as he reaches it (25 ticks after the bone), twice a beat; in phase 2
  a low ring with a high ring 15 ticks behind it, twice a beat, among the eagle's crackling spots; in
  phase 3 a gear-saw to hop with a spinning gear 20 ticks behind it to slide under, three times a
  beat. Tuning went from 6 (a first beat with its attacks spread out) through 10 and 11 (pairs, 20
  hearts) to 15 with 26 hearts (8, 8 and 10): the issue's suggested 20 left the fight at 34 s and 11
  close dodges, not above the UFO. Phase 3's beat is 420 ticks with its dive at 300: at 360 the
  autopilot found one opening a beat, and the tough bird's fight ran past the gate.
- **Rocket landings.** Generating 10-3's feathers found a rocket burst that never ended: held on its
  last tick over a pit, it came down to the ground's height there and reached the far lip a float's
  width under its top, then eased up forever, flying on unhurtable. The fix (a rocket a hair under
  the lip steps up onto it) moves six power-up target times (0-3, 3-2, 3-4, 6-4, 9-1 and 9-4, each by
  1 to 4 s); no target without power-ups and no golden digest changed.

## Sources

- The balance audit in issues #83–#87 and #90, and the reviews on PR #104.
- `core/build/difficulty.txt`, as written by `DifficultyCurveTest` on this branch. "Before" is
  `main`'s `stages.txt` and `chunks.txt`, measured with the same tool.
