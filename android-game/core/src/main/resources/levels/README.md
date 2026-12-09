# Level text

`chunks.txt` holds level pieces. `stages.txt` lists which pieces make each stage.
Both are plain text, so a level can be read, diffed and edited by hand.

## Chunks

```
=== <name> d=<difficulty 0-3> tags=<comma list>
<rows, top first, all the same width, at most 15 rows>
```

- The last row is row 0, the bottom of the level. Ground is normally two rows, with its top
  at y = 36. Shorter chunks are padded with empty space above.
- `tags=endless` lets Endless mode use the chunk. `d=` is how early Endless may pick it.
- A line starting with `;` is a comment.

| Char | Meaning | Char | Meaning |
|---|---|---|---|
| `#` | solid | `o` | coin |
| `=` | one-way platform (jump up through it) | `C` | big coin (3 per stage = a star) |
| `B` | breakable: a seed breaks it | `a` | seed pouch (+3 seeds) |
| `^` | floor spikes | `K` | checkpoint flag |
| `v` | ceiling spikes | `F` | finish flag |
| `.` | empty | | |
| `~` | crumbling platform (falls soon after you stand on it, grows back) | `M` | platform sliding left/right (a run of `M` is one platform) |
| `S` | spring (put it at the foot of the wall it should clear) | `U` | platform rising/sinking |
| `>` | speed strip | `X` | saw |
| `w` | updraft (lifts you) | `Z` | saw moving up and down |
| | | `T` | crusher (slams onto its own row; a run is one crusher) |
| | | `Q` | mace pivot (write it one row above head height: slide under it) |
| `b` | flyer (figure of eight) | `P` | shield (absorbs a hit) |
| `h` | hoverer (bobs up and down) | `G` | coin magnet |
| `d` | diver (swoops to the ground when you're near; write it 4 rows up) | `r` | rapid fire |
| `q` | squirrel (rolls acorns along the ground: hop them) | `H` | extra heart |
| `c` | cannon (fires at head height: slide or jump; seeds bounce off) | | |
| | | `R` | rock (falls about 50 ticks before you reach it at your current speed, then sits on the ground) |
| `L` | gate: solid until every boss in the level is beaten (stack it to the top row) | `W` | boss: giant crow (world 1) |
| | | `Y` | boss: great horned owl (world 2) |
| | | `J` | boss: snow hawk (world 3) |
| | | `V` | boss: vulture (world 4) |
| | | `N` | boss: phoenix (world 5) |
| | | `E` | boss: storm eagle (world 6) |
| | | `A` | boss: giant bat (world 7) |
| | | `8` | boss: giant hermit crab (world 8, on foot) |
| | | `9` | boss: giant UFO (world 9, the Moon) |
| | | `/` | boss: the Mecha Crow King (world 10, the last, in three phases) |

### Desert (batch 23)

| Char | Meaning |
|---|---|
| `s` | quicksand: ground you sink into. On it your speed is dragged `QUICKSAND_SLOW` under the run speed (a drift, like a headwind) and a jump starts at `QUICKSAND_JUMP` of the usual speed (about 60% of the height, still over a cactus). Each tick on it sinks you one deeper (`Player.sink`); off it (in the air too) you climb `QUICKSAND_RECOVER` back out. At `QUICKSAND_SINK_TICKS` (1.5 s in all) it swallows you: a death no shield saves. A bed you can wade is at most about 6 tiles; a longer one must be hopped |
| `\|` | cactus: a hazard like spikes, nearly a tile tall (stack two for a taller one; a stacked one hurts all the way up). Not solid: you get hurt passing through, never stopped |
| `k` | scorpion: a ground enemy pacing `SCORPION_RANGE` either side of its cell. Hop it or seed it (a seed thrown standing hits it) |
| `O` | tumbleweed: sits still until you are `TUMBLE_LEAD_TICKS` away at your real speed, then rolls at you, bouncing a little. Hop it. It blows away after `TUMBLE_RANGE` or over a pit, and is back in its cell after a respawn. Put it on a long flat run |

Sandstorm gusts are the wind tiles (`{` `}`). The `sandstorm` and `haze` weathers are looks only.

### Sky castle (batch 25)

| Char | Meaning |
|---|---|
| `j` | bouncy cloud: land on it from above (jump up through it from below) and it throws you back up at `CLOUD_BOUNCE_VELOCITY` (about 5.5 tiles high, 6 along), refreshing the double jump. Nobody stands on one. Put one at the lip of a cloud gap, or a row of them across one |
| `n` | rampart: solid stone, drawn crenellated (arrow slits in its walls). Plays exactly like `#` |
| `z` | lightning: write it on the ground. A small storm cloud hangs `LIGHTNING_HEIGHT` (2.5 tiles) over it; on its own beat (`LIGHTNING_PERIOD`, phase from where it is) it is quiet, glows `LIGHTNING_WARN_TICKS` (harmless: the warning), then strikes `LIGHTNING_STRIKE_TICKS`, `LIGHTNING_W` wide from the ground to the cloud. Pass while it is quiet or glowing, or jump the bolt. Never where a forced jump (a step up, a gap, a bounce) comes down: `ContentTest` checks |

Cloud gaps are pits (the sky castle's backdrops draw them as a long fall); gusts are the wind tiles
(`{` `}`). The `wisps` weather is looks only.

### Volcano (batch 24)

| Char | Meaning |
|---|---|
| `l` | lava: not ground. Sink into it (`LAVA_SURFACE` under its top) and it burns you up like a pit (`DeathCause.BURNED`), through a shield or a blink; running past a pool's edge is safe. A pool is lava in both ground rows |
| `f` | fire spout: write it on the ground. On its own beat (`SPOUT_PERIOD`, phase from where it is) it is quiet, then sputters `SPOUT_WARN_TICKS` (harmless: the warning), then shoots flame `SPOUT_FLAME_TICKS`, `SPOUT_HEIGHT` (2.5 tiles) high and `SPOUT_W` wide. Run past while it's quiet or sputtering, or jump the flame |
| `e` | fire bat: write it 5 rows up. It swoops back and forth `FIRE_BAT_AMP_X` either side of its spot in a U, `FIRE_BAT_DEPTH` low in the middle: down to just over a slide, so a standing runner is hit there. Slide under the dip, jump it, or seed it |

Crumbling basalt is the crumbling tile (`~`) over lava, drawn as basalt in the volcano; rising lava
is the flood (`%` to `!`), drawn as lava in the volcano. The `embers` and `ash` weathers are looks only.

### Night city (batch 26)

| Char | Meaning |
|---|---|
| `m` | chimney: solid brick, a tile per `m` (stack them for a taller one). Hop it, or land on its top. Never within 6 columns past a gap's far edge or a step up (`ContentTest`), where a forced jump comes down |
| `u` | chimney smoke: write it on the cell right over a chimney's top. On its own beat (`SMOKE_PERIOD`) it is quiet, then wisps `SMOKE_WARN_TICKS` (harmless: the tell), then puffs soot `SMOKE_PUFF_TICKS`, `SMOKE_HEIGHT` (2 tiles) over the chimney's top and `SMOKE_W` wide. Hop the chimney while it is quiet or wisping, or jump high over the puff |
| `t` | neon sign: a one-way platform drifting round an oval, `NEON_RANGE_X` either side along the run and `NEON_RANGE_Y` up and down, every `NEON_PERIOD` ticks. A run of `t` is one sign. Put one over a gap too wide to jump (12 tiles or more: `NightTest` checks no jump and double jump crosses it without the sign) |
| `p` | pigeon: write it on the roof. It struts, flaps `PIGEON_TELL_TICKS` (the tell), flutters up `PIGEON_RISE` (over a standing head), stays a while and glides down (`Motion.pigeonLift`). Hop it, run under it, or seed it. Not within 6 columns past a gap's far edge or a step up |
| `i` | street lamp: no part of the game. In a dark section it lights a pool `LAMP_LIGHT` (4.5 tiles) round its head (two tiles up). In the night city every dark column, every roof edge and both ends of every sign's drift are within 4 tiles of a lamp (`ContentTest`) |

The bat (`A`, write it 4 rows up like the other bosses) dives twice a beat and screeches sonic rings
(`RING`, `RING_LOW`, a high one hard on the heels of the low one); its arena's gaps and pickups are
kept clear of both and of both dives (its gaps sit two tiles later since polish P3). Lamplit darkness is the
darkness section (`D` to `!`) with lamps in it: `lamplight_intro` and `lamps_out` are the gentle one.

### Coral reef (batch 37)

| Char | Meaning |
|---|---|
| `$` | a water section starts here (marker; it runs to the next `!`, like a flood or darkness). From the bottom of the level up to `WATER_SURFACE` (row 12) is water: the bird swims while his middle is under it. A press strokes up (`SWIM_STROKE`, about 1.7 tiles), a swipe down dives, and he sinks slowly; no jump or double jump. There is no air to run out of |
| `(` | a current running back against you (like a headwind, `CURRENT_SPEED`). Fill it from the sea floor up |
| `)` | a current running with you |
| `@` | an air bubble: swim through it and it pops, lifting you (`AIR_BUBBLE_LIFT`). It only helps, and it is back after a respawn |
| `x` | a jellyfish: it pulses up `JELLY_RISE` (2.5 tiles) and drifts slowly back down on its own beat. Dodge it or seed it |
| `*` | a pufferfish: calm and small, then it wobbles `PUFFER_SWELL_TICKS` (the tell) and puffs up to `PUFFER_BIG` for a while. Pass it calm, or go round it puffed; or seed it |

Every water section must (`ContentTest`): close inside its own chunk (so a stage and a remix both
see it whole); have a sea floor under every column (sinking is slow, but a pit is still a pit);
keep its terrain under the surface (rows 0 to 11); and end over flat sand with nothing but coins on
it for about 11 tiles past its `!`, where a swimmer leaving it at the surface can come down. Currents,
air bubbles, jellyfish and pufferfish go only in the water, and no checkpoint, ride, boss, flood,
chase or darkness shares it. On the reef's sand, spikes are drawn as coral heads and ceiling spikes
as sea urchins under reef ledges; gaps are tide pools. Open water is forgiving by measure (a stroke a
few ticks early still clears what it was for), so timing pieces keep the water narrow or put the
critters' beats in the way (`jelly_curtain`, `puffer_reef`, `bc_jelly`), and the sand between swims
carries the rest (`shell_hops`, `coral_hops`, `reef_steps`, `coral_gap`, `tide_pools`, `coral_heads`).

The giant crab (`8`) is fought on foot: it stands on the sand, keeps 8 tiles ahead and never swoops.
It raises a claw 40 ticks before each snap (`CLAW_LOW` along the sand: hop; `CLAW_HIGH` at head
height: slide), blows slow bubbles at head height, and tosses coral chunks that arc down about 5
tiles ahead and lie on the sand (hop them). Its arena (`crab_arena`) has no water, eleven pouches,
two rapid fires and three tide pools, each clear of every snap, bubble and chunk (`ContentTest`).

### Moon (batch 38)

| Char | Meaning |
|---|---|
| `+` | a fuel can: run through it and a jet burst lifts you (`FUEL_JET_TICKS` at `FUEL_JET_VY` or faster: about 6 tiles up), and the double jump is yours again. It only helps, it waits while you ride or a rocket flies you, and it is back after a respawn. Keep the eight rows over it clear (`ContentTest`) |
| `?` | a meteor's landing spot, written on the ground. On its own beat (`METEOR_PERIOD`, phase from where it is) it is quiet, then falls for `METEOR_WARN_TICKS` while its shadow grows on the ground under it (harmless: the warning, longer than any jump is in the air), then hits for `METEOR_IMPACT_TICKS`, `METEOR_HEIGHT` (1.5 tiles) high and `METEOR_W` wide. A row of them is a shower: neighbours never hit together. Never within `MOON_LANDING` (9) columns past a gap or a step up, where a forced jump comes down (`ContentTest`) |
| `-` | a rover: it drives `ROVER_RANGE` (2 tiles) either side of its cell, pausing at each end. Hop it or seed it. Give it ground for its whole drive |
| `9` | boss: the giant UFO (world 9) |

**Low gravity is not a character**: it is a stage line, `gravity: low`, after the stage header (with
`backdrop:` and `look:`, in any order). The whole stage is under it (`Level.lowGravityAt`): the pull
is `MOON_GRAVITY` (0.2 against 0.34), a jump starts at `MOON_JUMP_VELOCITY` and the fall is no faster
than `MOON_MAX_FALL`, so a held jump rises about 5 tiles, hangs about 62 ticks and carries about 8
tiles (a hop about 4). A ride keeps its own physics. A chunk used only by low-gravity stages is a
Moon chunk (`Content.lowGravityChunks`): in a remix (and in the tests that try a chunk alone) it keeps
its low gravity over its own columns (`Content.stitched`). No springs, bouncy clouds, updrafts, speed strips, wind,
ice, water or rides on the Moon: they would throw the bird out of the sky (`ContentTest`).

Craters are gaps (some with raised rims). Under low gravity a full jump carries a long way, so the
Moon's timing is in hops between little crater floors three tiles apart (`crater_hops`, `rim_hops`,
`rock_craters`, `rim_steps`), and under rock shelves hung with crystals that stop a floaty jump
(`cave_hops`, `shelf_hops`, `crater_ceiling`). On the Moon, spikes are drawn as violet crystals.

The giant UFO (`9`) hovers and keeps 8 tiles ahead. It marks a spot `BEAM_LEAD` ahead with a ring of
light (`BEAM_TELL_TICKS`), then beams down on it (`BEAM_ON_TICKS`): in the beam your speed is dragged
`BEAM_PULL` under the run speed; it never hurts. Its hatch glows `UFO_TELL_TICKS` before it drops a
probe that sinks slowly and lies on the dust (hop it); its eye glows as long before a slow ray at
head height (slide or jump). Its arena (`ufo_arena`) has three craters, each clear of every probe,
ray and swoop, and of the beams by `BEAM_CLEAR` tiles (the arena check plays the beam's drag on the
runner tick by tick, `ContentTest`).

### Clockwork Tower (batch 39)

| Char | Meaning |
|---|---|
| `[` | a conveyor belt running back: solid ground that, while you stand on it, drags your speed `CONVEYOR_SPEED` (about 30%) under the run speed (`Player.drift`, like a headwind). Write it in the top ground row |
| `]` | a conveyor belt running with you: it speeds you up `CONVEYOR_SPEED` while you stand on it; a jump off it carries further, a jump over it doesn't feel it |
| `:` | a turning gear, written at its hub: `GEAR_TEETH` teeth go round it `GEAR_RADIUS` (2.5 tiles) out, once every `GEAR_PERIOD` ticks, clockwise (the back rises, the top goes your way). Each tooth is a one-way platform that carries a bird on foot (not a ride, not a rocket). Put one over a gap too wide to jump, its hub 2 rows over the ground |
| `'` | a clock pendulum, written at its pivot: its bob swings `PENDULUM_LENGTH` (5 tiles) under it, `PENDULUM_SWING` either side, a one-way platform that carries a bird on foot. Its rod never hurts. Put the pivot 6 rows over a gap of about 13 |
| `"` | a time-slow bell: seed it and every hazard, moving platform and enemy runs at half speed for `BELL_SLOW_TICKS` (the bird doesn't), on the hazard clock (`Game.hazardTick`); it rings again `BELL_REARM_TICKS` after. Its rope hangs `BELL_ROPE` under it, so one written a row over head height is rung by a seed thrown standing. Never needed (`ContentTest`) |
| `<` | a cuckoo clock's door, written on the ground: in, then its door cracks open `CUCKOO_TELL_TICKS` (the tell), then the cuckoo pokes out at head height for `CUCKOO_OUT_TICKS`. Slide under it, or seed it while it is out (back after a respawn) |
| `,` | a wind-up beetle pacing `BEETLE_RANGE` either side of its cell, its key slowing before it turns: hop it or seed it |
| `\` | a steam piston: on the ground it shoots up from the floor, written under a ceiling it shoots down from it. Steam `PISTON_STEAM_TICKS` (harmless: the warning), then out `PISTON_REACH` (2.5 tiles) for `PISTON_OUT_TICKS`. Jump a floor's; slide under a ceiling's written one row over head height |
| `` ` `` | a toy-soldier drummer: its arm lifts `DRUM_TELL_TICKS`, then it fires a slow cork at head height, once every `DRUM_PERIOD`. Slide, jump or seed it (a seed knocks it out) |

No piston on a floor, beetle, cuckoo or drummer stands within 6 columns past a gap or a step up,
where a forced jump comes down; no ride crosses a gear, a pendulum or a belt; no speed strips in the
tower (`ContentTest`). The tower's timing is in runs of little holes between little floors (some of
them belts, some under low beams hung with spikes), each piece's own things before them.

The Mecha Crow King (`/`) fights in three phases (`Motion.BossPattern.phases`), each with its own
hearts, beat, shots and swoops: phase 1 the vulture's bones, the phoenix's fireballs and a ground
shot; phase 2 the eagle's strikes, the bat's rings and a gust, on two dives a beat; phase 3 his own
gear-saws that roll and bounce along the ground (hop) and spinning gears at head height (slide), and
a dive, with a bell hanging over him (`Motion.kingBellBox`: a double jump and a throw ring it, and his
beat runs at half speed). Between phases he staggers about 2 s (no attacks, seeds bounce off). The
phase reached is the checkpoint: a death brings you back at the arena's flag with every seed, and he
wakes in that phase, its hearts full. His arena (`king_arena`) is flat, since a phase can start
anywhere: every phase's shots and swoops are flown over all of it, against its pouches (`ContentTest`).

### Gimmicks (batch 22)

| Char | Meaning |
|---|---|
| `}` | tailwind: speeds you up while any part of you is in it (jumps carry further) |
| `{` | headwind: slows you down while you're in it (jumps fall shorter) |
| `I` | ice: solid ground you skate on. You speed up on it, the speed fades only slowly after you leave it (a jump off ice goes further), and a slide's timer pauses on ice, so a slide lasts the ice plus the rest of the usual slide |
| `%` | rising flood starts here (marker) |
| `&` | chasing wall starts here (marker) |
| `D` | darkness starts here (marker) |
| `!` | ends every flood, chase and darkness running (marker) |

Markers are invisible and take up no room; put them in an empty cell (row 2 by convention).
Each opens a **section** that runs to the next `!` (in any later chunk), or to the end of the
stage if none follows. `Level.sections` lists them.

- **Wind and ice** change only your speed along the run (`Player.drift`): wind moves it towards
  ±`WIND_SPEED`, ice towards +`ICE_SPEED`; elsewhere it fades back to 0, quickly on the ground and
  slowly in the air. Fill a wind zone from the ground up past jump height so the whole arc feels it.
- **Flood** (`%`): when you run past the marker, water rises from the bottom of the level at
  `FLOOD_RISE` (0.3 units a tick: about one row per 8 tiles you run). Water over your feet costs a
  heart, like a hazard; losing every heart sends you back to the checkpoint and the flood drains.
  It stops when you run past its `!`. Climb faster than the water: from the marker, ground at
  row 2 is safe for about 17 tiles, and each row higher buys about 8 tiles more.
- **Chase** (`&`): a wall starts `CHASE_START_GAP` (7 tiles) behind you and moves at the run speed
  plus `CHASE_GAIN`, so it closes in by about a tile every 16 tiles you run, and by 2.5 units a
  tick while a wall pins you. If it reaches you, you die (no shield or blink saves you). It stops
  at its `!`; keep a chase under about 90 tiles so a clean run is never caught.
- **Darkness** (`D`): the stage's darkness flag (`Level.dark`). It plays no part in the game: the
  app darkens everything but a lantern around the bird. Hazards, moving platforms, crumbling tiles
  and the lips of gaps glow faintly, so you can see what to dodge and where to land beyond it.
- Floods and chases start afresh after a respawn: put their marker after a checkpoint, and a
  respawn inside one (a checkpoint between its marker and `!`) restarts it at once.
- Introduce each gimmick gently: a stretch of plain running in the gimmick before anything to
  misjudge (see `breeze`, `ice_rink`, `lights_out`, `rising_creek`, `avalanche`).

### Rides (batch 31)

| Char | Meaning |
|---|---|
| `1` | a glider ride starts here (marker): hold to rise (`GLIDER_LIFT`, up to `GLIDER_MAX_RISE`), let go to sink (up to `GLIDER_MAX_SINK`); it can't leave the top of the level |
| `2` | a mine cart ride starts here (marker): `CART_SPEED` × the run speed; a press jumps, always `CART_JUMP` high (no hold, no double jump) |
| `3` | a snowboard ride starts here (marker): `BOARD_SPEED` × the run speed and the usual jump (hold for higher); a press in the air flips (`FLIP_TICKS`). Landing with no flip in progress pays `FLIP_COINS` per flip; landing mid-flip pays nothing (no harm) |
| `4` | a bubble ride starts here (marker): `BUBBLE_SPEED` × the run speed, rising `BUBBLE_RISE` a tick on its own; a press dodges (`BUBBLE_DASH_SPEED` extra for `BUBBLE_DASH_TICKS`, then a `BUBBLE_DASH_COOLDOWN` wait). At any one spot a dodge leaves you lower, so it passes under a saw on the way up, or past a bobbing one before it comes round |
| `0` | ends the ride running (marker) |
| `_` | rail: stood on from above like a one-way platform, drawn as track. Lay it in row 1 over a pit (or over lava in row 0) for a cart; a break in it is a jump |
| `5` `6` `7` | a hidden feather of tier 1, 2 or 3 (batch 27). Not an entity (`Level.feathers`), so it shifts no entity id. Only a stage run looking for that tier sees it |

**Feathers in the stages** are not written in the chunks (chunks are shared between stages,
Endless and the daily): `feathers.txt` lists each world stage's 15 by level cell, a line per tier.
It is generated, never edited by hand: `FeatherPlacementTest` (run with `BYRDMAN_GEN_FEATHERS=1`)
picks cells the autopilot reaches with a hop (tier 1), a full jump (tier 2) or a double jump
(tier 3), off the plain run's path, one per fifth of the stage, and `FeathersTest` proves the
feather-hunting autopilot finds every one, with and without power-ups. Regenerate it after changing a world stage.

A ride runs from its marker to the next `0` (`Level.rides`). Markers are invisible: put one in
the first empty cell above the ground. Running past a marker mounts the ride; while riding there is
no slide and no throw, and wind, ice and quicksand drift do nothing (nor does quicksand sink a
ride). Springs, speed strips and updrafts (`S`, `>`, `w`) are ignored while riding, so keep them
out of a ride section (a content test checks). Past the `0` the controls stop:
a glider sinks at `GLIDER_LAND_SINK`, a bubble at `BUBBLE_LAND_SINK`, a cart or board falls as
usual, and the bird steps off once he is on the ground.

- Introduce each ride gently: mount on ground, then at least six tiles of plain riding.
- End on safe ground. The **landing window** after a `0` must be flat ground at the usual height
  with nothing on it but coins: for a glider or bubble, as far as it travels coming down from the
  top of the level at its landing sink (a bubble's dodge included), for a cart or board one full
  jump; plus three tiles. `ContentTest` checks it (about 13 tiles for a glider, 14 for a bubble,
  10 for a cart, 12 for a board).
- Floods and chases start afresh after a respawn, and so do rides: a respawn (or a practice start)
  at a checkpoint inside a ride is back on it at once. Keep checkpoints out of rides all the same.
  Zen never notes a safe spot mid-ride, so a fall there goes back to before it.
- Rocks, tumbleweeds and divers time themselves by the ride's real speed.

Rides in the stages (none in Endless, the daily, training or a boss stage): `glider_cliffs` in 1-3
Windy Ridge (off a cliff, over a long chasm), `bubble_lookout` in 1-4 Crow's Lookout, `board_slope`
in 3-1 Frosty Foothills (downhill steps, gaps, spikes and an icicle), `cart_canyon` in 4-3
Sandstorm Canyon and `cart_magma` in 5-4 Magma Cave (rails over a canyon and over lava),
`glider_isles` in 6-2 Floating Isles (off a rampart, over a cloud gap), `bubble_storm` in 6-4 Storm
Front, `cart_rooftops` in 7-2 Chimney Tops (rails between the roofs) and `glider_neon` in 7-4 Neon
District (over a street between towers). Keep a ride, and its landing window, out of a dark stretch
(`ContentTest` checks). No feather goes in a ride or its landing window (`FeathersTest` checks).

A single tile is 18 × 18 units. Standing, Byrdman is 12 × 20; sliding, 12 × 10. A held
jump rises about 4.5 tiles and travels about 6. The double jump adds about 3 more tiles of height.

## The credits flight (batch 40)

`credits.txt` holds one special stage, `credits`, in the format of `stages.txt`: the credits flight
played after the ending. It is never in the stage list (no stars, feathers, target time, remix,
Endless, daily or missions). Its chunks are `credits_takeoff`, `credits_1` to `credits_10` (one per
world, in order: the app reads the number to draw that world's backdrop and time of day; looks only)
and `credits_landing`: one glider ride from the take-off's `1` to the landing's `0`, over flat
ground with nothing on it but coins. `CreditsTest` checks there is no hazard, enemy or pit, and that
the autopilot finishes it; ContentTest's ride checks leave it to `CreditsTest`.

## Stages

```
=== <id> <name>
backdrop: <name>
look: <time> <weather>
gravity: low
<chunk names in order, any number per line>
```

The `backdrop:` and `look:` lines are optional, go before the chunks (in either order, each at
most once), and only change how the stage is drawn, never how it plays. The `gravity:` line (batch
38) does change play: `gravity: low` puts the whole stage under the Moon's low gravity (see
"Moon"); without it a stage has Earth's. It too goes before the chunks, at most once.

`look:` times: `dawn noon sunset dusk night midnight`. Weather: `none rain storm fog leaves petals snow
blizzard fireflies sandstorm haze embers ash wisps bubbles plankton stardust`. A stage without one is `noon none`. Endless and the daily
challenge pick a look by their seed. A test checks that no two stages in a world share a look.

`backdrop:` names the stage's parallax scenery: 4–5 layers that scroll at their own speeds, plus
far haze, tinted by the time of day. The sets are `village ruins cavern rolling_hills lakeside
windy_cliffs farmland crow_crags` (Meadow and training), `forest_edge mossy_hollow thorn_thicket
deepwood owl_ruins` (Forest), `pine_ridge ice_cavern snow_peaks frozen_lake storm_summit`
(Snowy Peaks), `dunes oasis canyon_walls mesa vulture_roost` (Desert canyon), `lava_fields
obsidian_cliffs smoking_cone magma_cave phoenix_nest` (Volcano), `cloud_sea floating_isles
castle_towers storm_front eagle_spire` (Sky castle, open air: a pit is a long fall) and
`city_skyline rooftops alleys neon_district bell_tower` (Night city), `sunlit_reef kelp_forest
coral_garden deep_reef crab_cove` (Coral reef) and `earthrise crater_plains star_fields lunar_base
ufo_sky` (Moon: under the black sky of space, with the Earth in it); any set can be
used by any world. A stage without one is `rolling_hills`; Endless, Zen and the daily challenge
pick one by their seed. Tests check that every stage names a set that exists, and that every
stage in a world has its own (so no two share both backdrop and time of day). To add a set, add
its name to `StageBackdrop.NAMES` (core) and its layers to `BackdropArt.SETS` (app); a test
checks the two lists match.

Tests check that every chunk parses, that every chunk can be cleared by the autopilot,
that every pair of Endless chunks can be cleared at every Endless speed, that every timed
obstacle (`M U Z T Q f z t u`) can be cleared whenever you arrive, and that every stage can be finished.

Seeds defeat every enemy but the cannon. Every enemy chunk must also be clearable by dodging
alone, without a single seed. A test checks that at every arrival time and every speed.

## Bonus stages

`bonus.txt` lists the secret bonus stages (batch 28), one per world, `<world>-B`, in the
`stages.txt` format. They are built only from `bonus_*` chunks (in `chunks.txt`, after the worlds),
which no other stage uses and none is tagged `endless`, so they never turn up in Endless, the daily
or remix. A bonus stage: `start`, its chunks with one `checkpoint`, `finish`; 20–35 s; no big
coins, bosses, rides or feathers; a backdrop and weather of its world and its world's gimmicks;
lots of coins, every one reachable. `BonusTest` checks all of it.

## Remix pieces

Remix mode (batch 33, `Remix` and `Content.remixPool`) stitches single chunks from the world
stages, so a chunk used in a world stage can turn up beside any other. A chunk is a remix piece
when it is used by a stage of world 1 or later (its world is the first such) and:

- has no boss, gate (`L`), checkpoint (`K`) or finish (`F`), and isn't `start`, `checkpoint` or `finish`;
- closes every flood, chase and darkness it opens (`%` `&` `D` ... `!` inside the chunk);
- starts on plain two-row ground (solid or ice in rows 0 and 1, nothing solid in rows 2–3 of its
  first column) and ends on solid ground (rows 0 and 1 of its last column).

`RemixTest` checks the pool, that 40 seeds of each length clear without a death, and that every
piece can follow every piece (every ordered pair, start + A + B + finish, cleared by the autopilot
without a death). A chunk that fails the rules simply
isn't a piece; to make one a piece, give it plain ground at both ends.

## Bosses

A boss (`W`, `Y`, `J`, `V`, `N`, `E`, `A`, `8`, `9`) waits at its spot and wakes when you come within its lead (8 tiles) of it.
Then it keeps 8 tiles ahead of you, bobbing, and repeats a fixed beat: shots at head height
(slide or jump) and along the ground (hop) while it is high, a dip low (the opening for a seed),
and a swoop that passes over a slide and back above any jump. Only seeds hurt it; after a hit it
flashes and seeds bounce off for half a second. Beating it opens every gate (`L`) in the level.
If you die first it waits at its spot again at full strength. An arena chunk carries its own
seed pouches, rapid fire and gate, and must be long enough to win in (tests check the autopilot
does, at stage speed). Boss chunks aren't for Endless. Each boss is tougher than the last:
the crow has 7 hits, the owl 8 and a double volley, the hawk 10, a faster beat, a third
volley and a late shot at head height. Its arena has eight pouches, rapid fire and three small crevasses. The vulture (`V`) has
12 hits, soars on a slower bob, and instead of head-height shots drops bones from under itself
that land about 8 tiles ahead and lie on the ground to be hopped (one ground shot between them);
every bone is passed well before its swoop. Its arena is the longest: eleven pouches, two rapid
fires and three gaps, each clear of the swoop and at least two tiles from where any bone lands
(`ContentTest` checks both for every arena). The phoenix (`N`) has 14 hits and throws fireballs up
and forward from under itself: a near and a far one together (they land about 5 and 8 tiles ahead
of you), one more later, and a shot at head height between. A fireball burns `FIRE_BURN_TICKS` where
it lands (hop it) and is lost in lava or a pit. Its arena has twelve pouches, two rapid fires and
three lava pools; `ContentTest` flies every fireball exactly as the game does (`Motion.fireLandX`)
and checks none lands within two tiles of a pool, a pouch or a rapid fire. The storm eagle (`E`)
has 16 hits; it marks three spots on the ground 12, 15 and 18 tiles ahead and strikes them with
lightning 50, 70 and 90 ticks later (each bolt well ahead of you), and a struck spot crackles
`STRIKE_CHARGE_TICKS` (hop it; one over a pit is lost); a gust at head height among the crackling
spots, another after them, and the swoop.
Its arena has twelve pouches, two rapid fires and three cloud gaps; `ContentTest` checks none is
within two tiles of a struck spot.

## Worlds

Each world stage has exactly 3 big coins and 2 checkpoints, lasts 60-90 s at run speed, and
has a boss stage last. World 1 (Meadow) is gentle; World 2 (Forest) has more critters, saws,
crushers and moving platforms; World 3 (Snowy Peaks) has no new mechanics but packs them
tighter: snowball throwers (`snowball_alley`, two squirrels), hawks (`hawk_pass`, two divers
over a crevasse), icicles (`icefall`, three rocks), thin ice (`thin_ice`, crumbling with a gap),
`blizzard`, `glacier_steps`, `cannon_ridge` and `snow_drifts`, plus `bc_updraft` and `bc_peak`
for big coins. `icefall`, `hawk_pass` and `glacier_steps` are also in Endless (d=2). World 4
(Desert canyon) adds quicksand, cacti, scorpions, tumbleweeds and sandstorm gusts: 4-1 meets each
alone first (`quicksand_intro`, `cactus_intro`, `scorpion_intro`, `tumbleweed_intro`, `sand_gust`),
then 4-2 to 4-4 mix them (`quicksand_bed`, `quicksand_cactus`, `quicksand_steps`, `cactus_garden`,
`mesa_scorpions`, `tumble_run`, `tumble_scorpion`, `dust_devil`, `tail_gust`, ...), with `bc_mesa`,
`bc_quicksand` and `bc_cactus` for big coins. No desert chunk is in Endless or the daily. World 5
(Volcano) adds lava, rising lava, fire spouts, crumbling basalt and fire bats: 5-1 meets each alone
first (`lava_intro`, `spout_intro`, `firebat_intro`, `basalt_intro`, `lava_rise`), then 5-2 to 5-4
mix them with the older hazards (`lava_pools`, `lava_steps`, `spout_row`, `spout_ledges`,
`firebat_pair`, `firebat_lava`, `basalt_bridge`, `basalt_steps`, `lava_spout`, `magma_climb`), with
`bc_lava`, `bc_spout` and `bc_basalt` for big coins. Rising lava runs in 5-1, 5-3 and 5-4. No
volcano chunk is in Endless or the daily. World 6 (Sky castle) adds bouncy clouds, ramparts,
lightning and gusts over cloud gaps: 6-1 meets each alone first (`cloud_intro`,
`rampart_intro`, `lightning_intro`, `gust_intro`), then 6-2 to 6-4 mix them (`cloud_hops`,
`cloud_ledges`, `rampart_walk`, `rampart_towers`, `lightning_row`, `lightning_rampart`,
`storm_gap`, `gust_gaps`, `cloud_lightning`, `gust_cloud`), with `bc_cloud`, `bc_rampart` and
`bc_lightning` for big coins. Its timing comes from its own harder pieces (polish P3, #85), each
landing you on a small spot over a cloud gap: `rampart_hops` (rampart pillars a tile up),
`gust_islands` (little islands in a tailwind), `cloud_perch` (a cloud throws you onto a lone
tower) and `bolt_hops` (lightning on the ledge before an island). The storm eagle's stage (6-5)
has no gusts, like every boss stage. No sky chunk is in Endless or the daily. World 7 (Night
city) adds chimneys, chimney smoke, pigeons, neon signs and lamplit darkness: 7-1 meets each alone
first (`chimney_intro`, `smoke_intro`, `pigeon_intro`, `neon_intro`, `lamplight_intro` to
`lamps_out`), then 7-2 to 7-4 mix them (`roof_steps`, `chimney_row`, `pigeon_roof`,
`pigeon_chimney`, `neon_gap`, `neon_hop`, and in the dark `dark_roofs` and `dark_chimneys`; no sign
is ever over a dark gap), with `bc_neon`, `bc_chimney` and `bc_billboard` for big coins. Its timing
comes from its own harder pieces (polish P3, #85): `roof_hops` (roofs up and down with gaps
between), `chimney_gap` (a chimney at a roof's edge), `pigeon_gap` (a pigeon at a gap's lip),
`smoke_gap` (a smoking chimney just before a gap) and, in the dark, `dark_ledges` (little roofs
between gaps, a lamp by every edge), with the neon signs' gaps. Lamplit darkness runs in 7-1, 7-3
and 7-4, never at the bat (7-5). No night chunk is in Endless or the daily.
World 8 (Coral reef) adds swim sections, currents, air bubbles, jellyfish and pufferfish: 8-1 meets
each alone first (`swim_intro`, `current_intro`, `bubble_intro`, `jelly_intro`, `puffer_intro`),
then 8-2 to 8-4 mix them (`jelly_garden`, `puffer_reef`, `current_jellies`, `coral_arch`,
`bubble_wall`, `urchin_lane`, `jelly_curtain`) with the sand's pieces (`reef_shallows`,
`coral_heads`, `coral_hops`, `tide_pools`, `shell_hops`, `reef_steps`, `coral_gap`), and `bc_coral`,
`bc_jelly`, `bc_bubble`, `bc_grotto`, `bc_tidepool` and `bc_shell` for big coins. 8-5 (the crab) has
no water. No reef chunk is in Endless or the daily; water chunks join remixes like any piece.
World 9 (Moon, every stage `gravity: low`) adds fuel cans, meteor showers and rovers over craters:
9-1 meets the floaty jumps (`moon_walk`, `crater_intro`), then each alone (`fuel_intro`,
`meteor_intro`, `rover_intro`), and 9-2 to 9-4 mix them (`crater_rims`, `meteor_crater`,
`meteor_shower`, `meteor_rover`, `rover_crater`, `rover_ledges`, `dust_bridge`, `big_crater`,
`crater_ceiling`, `moon_base`) with its timing pieces (`crater_hops`, `rim_hops`,
`rock_craters`, `rim_steps`, `cave_hops`, `shelf_hops`), and `bc_crater`, `bc_fuel`, `bc_rover` and
`bc_meteor` for big coins. 9-5 is the giant UFO. No Moon chunk is in Endless or the daily; Moon
pieces join remixes, keeping their low gravity.

Worlds 6 and 7 borrow older critter pieces only as guests: at most one `diver_gap` and one
`hawk_pass` a stage, and most of each stage's close dodges come from its own world's chunks
(`DifficultyCurveTest`). No chunk makes more than 3 close dodges in a stage, all its uses added
together (boss arenas aside).

Gimmick stages (none in Endless, the daily or a boss stage): 1-3 Windy Ridge has wind
(`breeze`, `headwind`, `gusty_gap`, `crosswind`); 2-3 Thorn Thicket floods (`rising_creek`,
`flood_ledges`); 2-4 Deepwood goes dark gently: a short, easier dark stretch (`lights_out` to `dawn`), lit through the middle, then dark again from its second checkpoint (`nightfall`) to the finish; 3-2 Icicle Caverns has ice
(`ice_rink`, `ice_gap`, `ice_spikes`); 3-3 Avalanche Pass has two avalanches to outrun
(`avalanche`, `avalanche_run`).

Moving things follow the run's clock, so the same run always sees the same timing. A runner
can't slow down, so a timed obstacle must have an answer for every arrival time: run under,
jump over, or slide. The tests check exactly that.

## Power-ups (batch 30)

| Char | Meaning |
|---|---|
| `g` | mega: big and unhurtable for a while, smashing breakable walls and enemies |
| `y` | rocket burst: flies on ahead, fast and unhurtable; it never runs out over a pit |

No chunk places these yet: they come from power-up slots (`Content.levelFor` and
`Content.endlessLevel` with power-ups on): one 3 tiles past each `checkpoint` chunk's flag in a
stage, and a generated piece every 6th chunk in Endless. So keep `checkpoint` 10 wide with flat
ground under its column 8. Iron and the daily get no slots, and a placed `g` or `y` does nothing there (a placed `G` works as always). Inside a ride section (`1`..`4` to `0`) a `g` or `y` is left untouched: a vehicle keeps its own physics.
