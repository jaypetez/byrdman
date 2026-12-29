# Byrdman v2: design (agreed 2026-11-26)

These are the answers from the design Q&A. Change this file when a decision changes.

## Structure
- **Worlds and stages, with a world map.** First milestone: **World 1 Meadow** and **World 2 Forest**.
- **World names (Launch 1.0, #152 and #139, 2026-12-01).** Players see Buttercup Meadows (1),
  Whispering Woods (2), Mount Magma (5), Bubble Reef (8) and Moonbeam Craters (9); the others keep
  their names. The World 6 boss is **The Thunder Hawk** (was "The Storm Eagle"), and World 3's
  Snow Hawk stays: the owner chose two hawks, one snowy and one stormy. One table,
  `ui/Words.WORLD_NAMES`, names the worlds (`RenamesTest` pins it). Only display text changed:
  theme ids (`meadow`), `EntityKind.STORM_EAGLE`, sprite names, badge ids (`eagle`, `forest3`) and
  save keys keep their old names, so saves and ghosts are untouched. This file keeps the old
  names below as the history of each world's batch.
  Each world has 4 stages and a boss stage. A stage lasts about 60–90 s and ends at a finish flag.
- **Difficulty curve (polish P3, agreed 2026-11-28): a steady climb.** Measured as *close dodges*
  (a jump or slide that can't start 67 ms early without a hit; `DifficultyCurveTest`), each world
  averages more than the one before: World 1 gentle, Worlds 2–3 a step up but no wall, Worlds 4–7
  climbing, World 7 and the giant bat the hardest. The audience includes under-13s, so nothing is
  brutal: no chunk asks for more than 3 close dodges in a stage (all its uses together, boss
  arenas aside), every stage from World 2 on asks for at least 2, and the autopilot (flat out, no
  deaths) finishes every stage in 60–90 s. **Each world has its own look and feel:** most of a
  World 6 or 7 stage's close dodges come from that world's own things (sky: lightning, gusts,
  clouds, ramparts; night: darkness, chimneys, pigeons, neon gaps, roof steps), and older
  critter pieces (`diver_gap`, `hawk_pass`) come at most once a stage there. Boss fights need
  timing from the owl on, more from the vulture to the bat; the crow (7 hits) lasts over 10 s.
  Endless keeps ramping after its speed tops out: past chunk 16 a growing share of picks (75% from
  chunk 106 on) is drawn from the hardest chunks allowed, never the same chunk twice in a row.
  Zen, the gentle mode, keeps the mix it always had. The audit: `research/DIFFICULTY.md`.
- Stages are built from **designed chunks** (written as ASCII text, so they are readable and testable),
  not generated at random.
- **Stars, up to 3 per stage:** finish ★, all 3 hidden big coins ★, no hearts lost ★.
- Progress (unlocks, stars, best scores) is saved on the phone.
- **Endless mode stays** as a bonus, unlocked after World 1. It mixes the new content and has its own high score.
  A runner can't stand still: being pinned against a wall for 3 s counts as a death. Endless
  ends; a stage respawns you at the checkpoint with seeds topped up, so nothing can softlock.

## Player
- **Controls (one thumb):** tap or hold = jump (hold is higher, as now), tap in the air = double jump,
  **swipe down = slide** (a fast-fall when in the air), **swipe right = throw a seed**.
- **Keyboard and gamepad (Launch 11, #171):** gameplay keys only; the menus stay touch-only.
  Jump (held while down): Space, Enter, Up, W, gamepad A. Slide: Down, S, B. Throw: Right, D, X.
  Start pauses and unpauses a run; Esc is back (where the game takes back; the title leaves it to
  the system). The keys feed the same `TouchInput` latches as touches (`GameKeys` maps them).
- **Controllers, keyboards and trackpads on iOS (#37, decision 15 of #25):** the same keys and the
  same routing, shared in `:engine` (`GameKey`, `GameKeys`, `KeyRouter`); only the platform codes
  differ (`AndroidKeys`; `HidKeys` and the GameController handlers on iOS). `KeyInput` does for iOS
  what Android's system does: merges devices (a key is down while any holds it), turns the left stick
  into Up/Down/Right, and makes an unused controller B back. Menu on a pad pauses, as Start. While a
  pad or keyboard is in use an unpaused run's touch buttons are hidden, until the next touch. A pad
  or keyboard disconnecting mid-run pauses it. A trackpad or mouse click is a tap
  (`UIApplicationSupportsIndirectInputEvents`); the menus stay touch (or click) only, as on Android.
- **Smooth slow speeds (Launch 11, #170):** the sim only runs whole ticks; the renderer draws the
  bird and the camera part way between the last two ticks (`FrameClock`, `TickBlend`), so GAME
  SPEED 70% and 85%, and 90/120 Hz screens, move on every frame. Looks only: the sim never sees it.
- Seeds: limited ammo or a short cooldown.
- **Health:** 3 hearts. A hit costs one heart and gives brief invincibility. Pits kill outright.
  Checkpoint flags partway through a stage are where you respawn.

## Enemies
- **Flying patrollers:** sine-wave flyers, divers that drop at you, hoverers guarding pits.
- **Shooters:** acorn-throwing squirrels and cannons. Their projectiles can be jumped or slid under.
- **A boss at the end of each world.** It is beaten with seeds, a few hits each.
- **Boss fights at launch** (owner decisions 2026-12-01, launch batch 02):
  - **No clock** (#214). The arena's closed gate is no timer: a bird held against it while the
    fight is on never dies STUCK (`Game.heldAtGate`); the fight goes on there until the boss is
    beaten. Seeds pass the gate's bars, so it can be, and an empty seed count there is topped up
    to `SEED_PICKUP` (the arena's pouches are all behind him by then). A wall anywhere else, or a
    gate with no fight on, still kills as STUCK after `STUCK_TICKS`.
  - **The crab's shell guard** (#177). In the lulls between its attack pairs (`BossPattern.guards`)
    its shell is turned and seeds bounce off, as when it flashes; it looks the same. A child who
    dodges and throws twice a second needs about 28 s (was 12-19 s), near the UFO's 27-32 s.
  - **A boss's shots burst with it** (#190): every shot about, flying, falling or lying, so an Iron
    run can't end after the winning hit.
  - **The Crow King's hearts** (#198) are a row per phase, stacked, the phases to come dimmed
    (`Game.bossPhaseHearts`): the total only ever falls, never refills.
  - **Clear of the HUD** (#215). Behind the runner a boss climbs only to `BOSS_UNDER_HUD_Y`, creeps
    forward until its box and heart dots are clear of the top-left counters (`HUD_CORNER_W` x
    `HUD_CORNER_H`), then rises over the runner to `BOSS_HIGH_Y` as before.
- No stompable ground walkers. Seeds are the way to fight.

## Obstacles and terrain
- Raised ledges, stairs, high and low routes, moving platforms, crumbling platforms.
- Springs, speed-boost strips, updraft wind zones.
- Spinning saws, timed crushers, swinging spiked balls, falling rocks.
- Low ceilings that must be slid under.

## Power-ups
Shield (absorbs one hit), coin magnet, seed refill or rapid fire, extra heart.

## Art
- **Kenney Pixel Platformer** pack (CC0): tiles, enemies, items, backgrounds. Plus parallax,
  particles and screen shake. Licence file kept next to the assets.
- **Text** (#31): one pixel font, Pixel Operator (CC0), Regular and Bold, baked into the engine's atlas and
  drawn in whole-pixel steps on every platform; no system font. It has Latin only (no Greek, Cyrillic,
  CJK, Arabic, Hebrew, Indic or Thai): a translation into another script (#17) needs another font in
  the atlas. A price in a currency sign it lacks shows the ISO code. See `docs/research/FONT.md`.

## Testing (unchanged principle)
- All gameplay stays in `:core`, deterministic and headless. Every new mechanic gets exact tests
  on hand-made levels.
- The autopilot learns to slide and throw. **A test checks that every stage and boss can be finished.**
- Device tests check menus → stage → finish → stars saved, using real gestures.

## v3 (agreed 2026-11-26)

- **Audio:** the CC0 chiptune set.
  - Music: Juhani Junkala "Stage Select" (title) and "Boss Fight" (both bosses), from *4 Chiptunes
    Adventure*; Zane Little "Flowerbed Fields" (Meadow); MintoDog "Forest Stage" (Forest); Junkala
    *5 Action Chiptunes* "Level 3" (Endless).
  - Sound effects: SubspaceAudio's *512 Sound Effects (8-bit)*, Kenney Interface Sounds for the UI,
    and Kenney Music Jingles for stage clear and game over. Gaps are filled with Kenney Digital
    Audio or sfxr.
  - Everything is OGG. Effects play through SoundPool and music through MediaPlayer. Each track
    loops with no gap (#158, Launch 18): two players take turns, the next handed over with
    `setNextMediaPlayer`, so the platform starts it the moment the other ends. No music file may
    carry the `ANDROID_LOOP` Vorbis comment: it makes the player loop the file itself and never
    report the end, so the hand-over never happens (`research/AUDIO-FOCUS.md`).
  - FreePD (closed) and Pixabay (its licence terms) are not used.
- **Settings:**
  - audio: music and effects each have on/off and volume (each value row steps down on its left
    half and up on its right, stopping at the ends: #225);
  - **sound follows the media volume** (Launch 1.0, owner decision on #212): the volume keys and
    the game use the media stream, and the ringer mode doesn't mute the game. QUIET ON SILENT stays
    as an option, **off by default**; when on, any ringer mode but normal (vibrate, silent, and the
    silent ringer Do Not Disturb reports) quiets the game, and the Audio tab adds "(PHONE ON
    SILENT)" to MUSIC and EFFECTS so the silence is explained. Saves from before settings v3 get the
    new default;
  - audio focus is held only while the app is in front and the game can be heard: a muted game
    never pauses the player's music or podcast, a permanent loss is not taken back on a new screen,
    and a request made during a call waits for the call to end (#186, #178). See
    [`research/AUDIO-FOCUS.md`](research/AUDIO-FOCUS.md);
  - a run that is over (Endless, or an Iron stage) plays the game-over jingle and the music stops (#228);
  - feel: haptics, screen shake, reduced motion;
  - assist: game speed and extra hearts (an assisted clear can't earn the no-damage star);
  - controls: left-handed, swipe sensitivity;
  - data: replay the tutorial, reset progress (behind the grown-up check; it starts over like a first
    launch, except that the once-only Full Flight offer after World 2's boss stays shown, so it isn't
    offered again: fewer offers is the kid-safe choice; owner decision 2026-12-04).
    The run on screen at the reset (a paused or finished Endless run) sets no record afterwards: its
    best goes to 0 and quitting, restarting, dying or leaving the app writes nothing back (#290).
- **Tutorial:** a guided Training 0-1 on first launch, which can be replayed.
- **Saves:** local, with a versioned format. Android Auto Backup is on. There is no sign-in, except
  later for leaderboards.
- **A stage killed in the background (Launch 18, #246, owner decision 2026-12-03):** each time the
  app goes to the background on a stage run (paused, or Settings from its pause menu), the run is
  kept in the progress line (`run=`, **save version 15**; `core/Resume.kt`): its last checkpoint,
  coins and big coins (and which are taken), hearts lost, retries, enemies beaten, feathers found
  and whether it was slowed. If Android kills the app there, the next start opens straight on that
  stage's pause menu, waiting at the checkpoint ("Back at your last checkpoint" on the start card).
  The resumed run counts its coins and stars, but earns **no time star and no Iron badge** (its
  clock was broken; `StageResult.resumed`), saves no ghost, and its results say "Played on after a
  break: no time star". Not kept (decided overnight, conservative): Iron (no checkpoints), practice,
  bonus stages, the credits flight, the daily, remixes, Endless (#163 banks its coins), demo runs and
  the tutorial's first run. The kept run is used up when it comes back, cleared on quit, restart,
  finish and every new run, and dropped if the stage is locked again (Full Flight lapsed) or the
  level no longer matches it (an update). A boss fight resumes at the checkpoint before the boss, at
  full strength. To the stats it is the same run (#283, **save version 16** adds how far it had got
  as `run=`'s last field): its start isn't another run, and only ground past where it had got counts
  as distance. It is the run on screen from the moment it comes back, so RESET PROGRESS from its
  pause menu voids it like any other run (#282). A one-run mission handed out during the run on hold still counts
  only from the next run once it plays on (#292, **save version 17** saves those slots as `run.m=`).
- **Features:** the user chose all eight: daily challenge, ghosts, missions and achievements, skins
  and a coin shop, Iron stages with time stars, World 3, Play Games leaderboards, and Zen mode. (Play Games leaderboards: dropped 2026-11-30 — see `research/PLAY-GAMES.md` (#50 closed).)
- **Missions (Launch 13, #156, owner decision 2026-12-01):** 3 slots, a pool of 59
  (`Goals.POOL`: every world, power-ups, springs, blocks, bosses, feathers, Zen, Endless, the daily,
  stomps and throws). They are dealt in a shuffled order (`Goals.takeSeq`): a Fisher-Yates shuffle
  by `Rng` from the save's seed (`mseed`, the phone's date when the save was first seen) and the
  lap, so no mission repeats until the pool laps; a new player's first three are fixed (coins,
  jumps, slides). A mission of a world that needs Full Flight (one each for Worlds 3–10) is dealt
  only while that world can be played, and leaves its slot if Full Flight lapses; 51 are free.
  Only a lapse the store confirms retires one (#267): Full Flight owned, then the store's own check
  says it isn't. The stored unlock of a restored or reinstalled owner (`full_flight.xml` isn't
  backed up) reads "not owned", and even a verified "not owned" on such a phone isn't a lapse, so a
  locked world's missions, and feather missions, stay dormant in their slots instead (kid-safe:
  never lost to a store that hasn't caught up; nothing new is dealt from a closed world).
  A Zen mission counts Zen's ground and nothing else, and pays its reward when it is finished, like
  any mission (Zen itself still earns no stat, coin or badge).
  **One free reroll a day:** a SWAP button by each mission swaps it for the next one dealt, from
  nothing; it then hides until the phone's date changes (any change, so a wrong clock never locks
  it away; a reroll pays nothing). Earn-only, never sold. **Save version 14:** `mseq` is the place
  in the deal, `mseed` its seed, `mroll` the reroll's day; an older save keeps every slot's
  mission and progress, and its deal starts again at the start of its lap. A one-way door: an
  older build would read the missions of the 59-mission pool as other ones. The economy band
  holds (`EconomyTest`: 58% and 71% of the shop for a finisher).
- **Goals' achievements tab (Launch 07, #133, owner decision 2026-12-01):** pages of 8 badges (4 x 2) with "<" and ">"
  in the shop's bottom band and "n / N" between them (`GoalsLayout.ACHIEVEMENT_PAGES`). General badges come first,
  then each world's badges together (Training, then Worlds 1 to 10), so a world's pair never splits; 38 badges
  make 5 pages. Ids and save bits are unchanged. A card's lines are placed from its own height
  (`GoalsLayout.badgeSlots`): name, a two-line description, a LOCKED strip of its own (never on an earned badge, #192), and the reward.
  Switching tabs starts the pager at page 1.
- **Greyed buttons say how to open them (#230):** ENDLESS, ZEN, REMIX and DAILY show a lock before their name
  (never "(locked)"), and a tap on any greyed mode or stage card shows a toast ("Beat the Giant Crow in Buttercup Meadows to
  open Endless and Zen", "Clear 1-1 first") with a click. The title's REMIX, without Full Flight, is a purchase
  door like a locked stage card (#220): "REMIX" at full size with the lock and gold FULL FLIGHT strip, before
  World 1 too. Counted words go through `ui/Counts` ("1 star", "+1 coin", #210).
- **Daily challenge** (batch 14): the seed comes from the local calendar date, read only in the
  app; a fixed 24-chunk course with checkpoints (always finishable), Endless speed and scoring
  less 200 per death; the first finish of each date pays 50 + 10 per streak day (up to 100), once
  per date, never for a date at or before the last one paid; assisted runs pay and keep the
  streak but set no best; it opens after the tutorial.
- **Iron, time stars and Zen** (batch 16): a stage's Iron version and target time open at 3
  stars. The target time is printed on the stage card beside its clock badge, not under the IRON
  button (#153); it is the target of the run the card's PLAY starts (power-ups on, so the
  `POWER_TICKS` table, #291), and an Iron run's start card says "IRON: one heart, no checkpoints". Iron is one heart and one life (a death restarts the stage from the start; extra
  hearts are ignored; a slowed run earns no badge). The target is the autopilot's time plus 10%,
  rounded up to a second, kept in a generated table; an unassisted clear within it earns a time
  star. Zen is Endless with no damage, no score, a steady speed and respawns just behind a fall;
  it earns nothing (no coins, missions, stats or records).
- **Rules that carry over:** gameplay stays deterministic in `:core`, and features only read or
  feed it. Assist, Iron, Zen and the daily are game options that `copy()` and `fingerprint()`
  include, so replays and ghosts stay exact.

## v4 (agreed 2026-11-27)

The batches are GitHub issues with the `v4` label (milestone *Byrdman v4*); each issue body is the
batch's spec. Every batch ends the same way: all core, app and device tests pass (new tests fail
without the change), and the PR gets the full two-model review with every thread addressed and
resolved before the admin merge (see the repo's `CLAUDE.md` and `/batch-pr`).

- **Readable start screen** (batch 19): the controls are a dark rounded panel with an orange
  outline (the tutorial's look), one row per gesture with a pixel icon (tap, hold, double tap,
  swipe down, swipe right) and bigger text that scales with the screen. Left-handed mode says
  and shows "swipe left" for the throw. The panel sits under the HUD, right of the bird, and fits
  every landscape phone (a pure layout, `ReadyLayout`, JVM-tested). Text drawn straight over the
  play field and the menu scenery gets a dark rim. A device test checks a WCAG contrast of at
  least 4.5 on every world's look.
- **Every stage looks different:** each stage has its own time of day (dawn, noon, sunset, dusk,
  night: sky gradient, a palette tint, sun or moon) and weather (rain, fog, leaves, petals, snow,
  blizzard, fireflies), set in `stages.txt` (batch 20), and its own parallax backdrop set of 4–5
  layers plus far fog (batch 21). Rendering only: the sim's fingerprints don't change. The bird
  keeps its outline, particles stay light and respect reduced motion. No two stages in a world
  share both their backdrop and their time of day.
- **Stage gimmicks** (batch 22): wind zones, ice, darkness (a lantern radius, the dark drawn only
  by the renderer), a rising flood, and a chasing wall. Deterministic in `:core`, with replay and
  `copy()` tests; introduced gently, at least one stage per world; the autopilot still clears
  everything and target times are regenerated. As built: wind (`{` `}`) and ice (`I`) are tiles
  that change one number, the bird's speed on top of the run speed (`Player.drift`: ice builds it
  and lets it fade slowly, so jumps off ice and through wind change length; a slide's timer
  pauses on ice, so it lasts the ice plus the rest of the usual slide). Floods, chases and darkness are sections in chunk text, from a marker
  (`%` `&` `D`) to the next `!`, so `stages.txt` only lists chunks. The water rises at a fixed rate
  from when you pass its marker and costs a heart; the wall starts 7 tiles behind, gains slowly
  and kills on contact; both start afresh after a respawn. Darkness is a level flag the app draws
  (a lantern, hazards glowing faintly, no flicker with reduced motion). Drift, flood and chase go
  into the fingerprint only while non-zero or running, so runs without them (and saved ghosts)
  keep their stamps. Stages: wind 1-3, flood 2-3, dark 2-4, ice 3-2, avalanche chase 3-3.
- **Four new worlds**, each 4 stages and a boss, with their own looks, music, tiles, Iron versions
  and time targets, each unlocking after the previous world's boss:
  - World 4 **Desert canyon** (batch 23): quicksand, sandstorm gusts; cacti, scorpions,
    tumbleweeds; a vulture boss (with an arena gap check against its swoop). As built: quicksand
    (`s`) is ground that drags your speed (a drift, like a headwind), lowers your jump to about
    60% and sinks you a tick at a time (`Player.sink`, in the fingerprint only while non-zero);
    1.5 s on it in all swallows you, and every tick off it climbs you back out, so a long bed is
    hopped, never waded. Cacti (`|`) are tall spikes, scorpions (`k`) pace the ground, tumbleweeds
    (`O`) roll at you from a rock-like trigger (their roll starts are copied and fingerprinted only
    once one rolls). Gusts are the wind tiles; `sandstorm` and `haze` are new looks-only weathers.
    The vulture (`V`, 12 hits, a slower bob) drops bones that land 8 tiles ahead and lie there to
    be hopped; its arena's gaps clear both its swoop and its bones. Music: Junkala's "Stage 1"
    (CC0), the boss track in the fight. Backdrops: dunes, oasis, canyon_walls, mesa and
    vulture_roost, one per stage. Not in Endless or the daily. Full Flight gating comes in
    batch 35.
  - World 5 **Volcano** (batch 24): lava pits, rising lava, timed fire spouts, crumbling basalt;
    fire bats; a phoenix boss. As built: lava (`l`) is no ground: sinking into it (6 units under
    its top) burns you up like a pit (`DeathCause.BURNED`, no shield or blink saves you), so
    running past a pool's edge is safe. Rising lava is the flood section (`%` to `!`), drawn as
    lava in the volcano; crumbling basalt is the crumbling tile (`~`) over lava, drawn as cracked
    basalt. Fire spouts (`f`) and fire bats (`e`) move on the run's clock (`Motion`), so they add no
    game state: a spout is quiet, then sputters 40 ticks (harmless, its warning), then flames 50
    ticks 2.5 tiles high; a fire bat swoops back and forth in a U down to just over a slide. The
    phoenix (`N`, 14 hits) throws fireballs up and forward that arc down about 5 and 8 tiles ahead
    and burn 90 ticks on the ground (hop them), and a head-height shot; the arena check covers
    where every fireball lands (against gaps and pickups) as well as the swoop. The crumbling
    tiles' state moved to a map that never boxes (the renderer reads it every frame); it prints as
    before, so fingerprints and every older golden digest are unchanged. Music: Junkala's "Level 2"
    (CC0), the boss track in the fight. Backdrops: lava_fields, obsidian_cliffs, smoking_cone,
    magma_cave and phoenix_nest; looks `ash` and `embers` (rendering only, still with reduced
    motion). Not in Endless or the daily.
  - World 6 **Sky castle** (batch 25): bouncy clouds, wind gusts, ramparts, lightning with a
    warning flash; a storm eagle boss. As built: castle stone high over a sea of cloud, so every gap
    is a long fall (open-air backdrops whose pits fade into deep sky). A bouncy cloud (`j`) is
    landed on from above (jumped up through from below) and throws you straight back up about 5.5
    tiles, refreshing the double jump; nobody stands on one. Ramparts (`n`) are solid stone drawn
    crenellated (arrow slits in their walls); they play exactly like `#`. Lightning (`z`, written
    on the ground) hangs a small storm cloud 2.5 tiles up and keeps its beat on the run's clock
    (`Motion`, no game state): quiet, a 60-tick warning (a steady, slowly brightening glow and an
    outline of the bolt's column, one even glow with reduced motion), then a 30-tick bolt from the
    cloud to the ground, drawn at one steady brightness exactly where it hurts. Nothing flashes and
    nothing lights the whole screen. Gusts are the wind tiles. The storm eagle (`E`, 16 hits)
    marks three spots on the ground 12, 15 and 18 tiles ahead at once and strikes them 50, 70 and
    90 ticks later, each bolt well clear of the runner; a struck spot crackles 90 ticks (hop it)
    and a strike over a pit is lost. Then a gust at head height and the swoop. Strikes are enemy
    shots that never move (`EnemyShot.delay`), printed only when present, so every older golden
    digest is unchanged. The arena check covers the strikes against gaps and pickups. Music:
    Junkala's "Level 1" (CC0), the boss track in the fight. Backdrops: cloud_sea, floating_isles,
    castle_towers, storm_front and eagle_spire; weather `wisps`. Badges `sky6` and `eagle` (bits 24
    and 25). Not in Endless or the daily.
  - World 7 **Night city rooftops** (batch 26): dark streets lit by lamps (the darkness gimmick),
    rooftop gaps, chimneys, drifting neon signs as platforms; pigeons; a bat boss. The final
    credits and achievements are updated. As built: chimneys (`m`) are solid brick tiles to hop;
    chimney smoke (`u`, on the cell over a chimney's top) keeps a beat like a spout's (quiet, 45
    ticks of thin wisps that don't hurt, then 45 of a soot cloud 2 tiles high that does: a held jump
    clears it). Pigeons (`p`) strut, flap for 30 ticks (the tell), flutter up 3.5 tiles (over a
    standing head) for about a second and glide down; hop them on the roof, run under them in the
    air, or seed them. Neon signs (`t`, a run is one sign) are one-way platforms drifting round an
    oval (2 tiles along, 0.75 up and down, 4 s a lap) over gaps too wide to jump. Street lamps (`i`)
    play no part in the game: in a dark section (`D` to `!`) each clears a pool of light round its
    head and on the roof, and a content test keeps every dark stretch, gap edge and sign within a
    lamp's reach; pigeons, smoke, signs, chimney tops and gap lips glow through the dark. All of it
    runs on the run's clock (`Motion`), so the night city adds no game state and changes no
    fingerprint. The giant bat (`A`, 16 hits, the most) dives twice a beat (both swoops pass over a
    slide; `BossPattern.swoops`) and screeches slow sonic rings at head height (slide or jump) and
    along the roof (hop); its arena has three rooftop gaps, and `ContentTest` flies every ring and
    checks no gap is crossed and no pickup reached while a dive or a ring passes. 7-5 is not dark.
    The stages run from sunset to midnight (a new, darkest `MIDNIGHT` time of day, looks only) and
    dawn, in fog and light rain. Backdrops: city_skyline, rooftops, alleys, neon_district and
    bell_tower (lit windows never touch, so none reads as a coin, a sign or a ring). Music:
    Junkala's "Ending" (CC0; World 6 has the pack's "Level 1") in the stages and HydroGene's "8-bit - Slay The Evil" (CC0) in the
    bat's fight. Badges "Rooftop Runner" (3 stars on every Night City stage) and "Belfry Hero" (beat
    the bat) take save bits 26 and 27; bits 24 and 25 are held (never shown or earned) for World 6.
    World 7 opens after the boss of the nearest world before it (6-5 once the Sky castle is in,
    5-5 until then). Beating the last world's boss rolls the credits on its results ("THE END!").
    Not in Endless or the daily.
- **Secrets:** 5 hidden feathers per stage in 3 coloured tiers, each tier on different routes,
  with a new save version (batch 27); a hidden bonus stage per world, unlocked by its tier-1
  feathers or a hidden key (batch 28). Owner decision on #42 (2026-11-27): a tier complete across
  a whole world earns a feather-themed cosmetic for that tier. As built (batch 27):
  - **Where:** every stage of worlds 1 to 8 (not Training). `levels/feathers.txt` lists each
    stage's 15 by level cell, generated by `FeatherPlacementTest` from where the autopilot
    reaches off its plain path: tier 1 a hop above it, tier 2 a full jump up, tier 3 a double jump
    (the highest routes), one of each tier per fifth of the stage at its own spot, never in a ride,
    a boss arena or on the plain run's path. `FeathersTest` has the feather-hunting autopilot
    (`Autopilot(hunt = true)`) find all 5 of every tier on all 40 stages, with power-ups off and on. Level text can write them
    too (`5` `6` `7`), kept out of the entities so no id or fingerprint moves.
  - **Play:** a plain stage run looks for one tier (`Game.featherTier`, with the ones of it already
    found as `feathersHad`): the first not complete. Its feathers are picked up like coins; others
    aren't there. Found ones are drawn faint and do nothing. A death keeps them. They change no
    physics or score, they are in `copy()` and in the fingerprint only on a feather run, and
    replays don't carry them, so ghosts, target times and golden digests are unchanged. Not in
    Iron, practice, Endless, Zen, the daily or remix; not in worlds locked behind Full Flight.
  - **Counting:** feathers count when their run finishes (a quit keeps none) and add up over runs;
    all 5 of a tier move the stage to the next. All three done: its tier 3 shows, all found.
  - **Looks:** a pixel feather, cyan, pink or violet by tier, with 1, 2 or 3 stripes (it reads
    without colour) and a dark outline: a JVM test keeps 3:1 against every sky (WCAG's bar for
    graphics). Drawn over the darkness so it always shows. Nothing flashes: a slow 3 s bob of 1.5
    units, none with reduced motion. The HUD shows the tier's feather and found/total under the
    big coins; each stage card shows the tier's feather and 5 pips (three feathers once all done);
    the results add a line ("Sky feathers 3/5", "All Sky feathers! Rose feathers now hidden").
  - **Rewards:** a FEATHERS shelf in the shop with three hats, never sold: Sky Quill Cap, Rose
    Plume and Violet Crest, each earned by its tier complete on every stage of any one world
    (a toast says so). Missions (appended to the pool): "Find 5 hidden feathers" and "Find every
    feather of a tier in a stage". Badges (bits 28-30): Feather Finder (tier 1 in a stage), Rare
    Plumage (tier 3 in a stage), Fully Fledged (all 3 tiers across a world).
  - **Bonus stages (batch 28)** read `FeatherRecord.tier1CompleteForWorld(world)`.
- **Secret bonus stages** (batch 28; owner decision on #43, 2026-11-27: unlocked by a world's
  tier-1 feathers, no key). As built:
  - **What:** one per world, `1-B` to `7-B` (core `Bonus`), listed in `levels/bonus.txt` (the
    `stages.txt` format), never in the stage list, so world unlocks, stars, badges, feathers,
    remix pieces and target times leave them out. Short (20–35 s), with one checkpoint, no big
    coins, bosses or rides, and at least twice the coins per tile of any world stage (100+ each).
    Each is in its world's look (a backdrop of the world's set, one of its weathers, a sky no stage
    of the world has) with its gimmicks (Meadow: wind, an updraft and springs; Forest: a rising
    flood; Snowy Peaks: ice; Desert: quicksand and gusts; Volcano: lava, crumbling basalt and
    spouts; Sky castle: bouncy clouds, ramparts and gusts; Night city: a neon sign, a chimney and
    lamplit dark), on `bonus_*` chunks of its own: no other stage uses them, none is tagged
    endless, so none is in Endless, the daily or remix. `BonusTest` (core) checks all of it, that
    the autopilot finishes each without a hit, and that every coin can be reached (from the
    autopilot's run, any of its actions, with no heart lost).
  - **Unlock:** every tier-1 (Sky) feather of the world found. Worked out each time, never saved.
  - **Rules** (core, `Game.bonus` from the id, so `copy()`, fingerprints and replays carry it): no
    power-ups (no slots, no upgrades: a coin best means the same for everyone), the standard bird
    only (`Game.birdAllowed`, for the same reason; every coin is proven reachable for it), no Iron, practice
    or feathers (refused), no target time. Assist applies as usual (no star to lose).
  - **Menus:** a card under the world's stage cards (`BonusRules.box`: fits 4:3 to 20:9, clear of
    every button). Locked: a dark panel with an orange outline, a lock, "SECRET BONUS STAGE" and a
    hint ("Find every Sky feather in Buttercup Meadows: 12/25"), nothing to tap. Open: gold, a coin, the
    name and the coin best. Text 4.5:1 or more on both panels (JVM test). The results show the
    coins of the stage's total, "First clear!", "New best!" or the best, and "Every coin!"; no stars.
  - **Records:** the coin best per world (`BonusRecord`). Coins are paid into the wallet, and that is
    all: a bonus run counts in no lifetime stat (the threshold badges read them, so a coin-rich stage
    would farm "Coin Collector"), moves no mission or event mission, earns no badge and saves no ghost.
  - **Pay (polish P4, owner decision on #88, 2026-11-28):** each world's bonus stage pays every coin on
    its first finish of the day, however many coins that run took ("First play today: every coin is
    yours! Next plays: 1 in 4."), then 1 coin in 4 (25%, rounded down) for the rest of that day
    ("Bonus coins today: 1 in 4. All of them again tomorrow!"), on the results and as a toast. No
    decimals and never "daily" (that word is the daily challenge's). The menus pay it
    (`Goals.payBonus`, from `Menu.finished` with the phone's date). Per world it keeps the days
    already paid in full (up to 400, like the daily's `paid`) and the last of them, with the
    daily's clock rules: a date already paid never pays in full again (switching the date back and
    forth earns nothing), a date up to a time zone behind the last pays 25%, and a last day further
    ahead than that was a wrong clock and is forgotten, so the real date pays in full if it wasn't
    paid. Replayed, a bonus stage pays about 70–90 coins a minute, against about 80 for a world stage
    replayed (`EconomyTest`; it was about 340 against 64).
  - **Full Flight:** the bonus stages of World 3 and up need it (`WorldContent.BONUS`; Worlds 1 and 2 are free since 2026-12-01, #130). A free player never
    sees those cards (their feathers are locked too, so a lock and hint would only point at a
    purchase: the Families policy), and a launch extra can't start a locked bonus stage. Results
    of one whose unlock lapsed go back to the map, never to the paywall (and since #32 nothing opens it by itself).
  - **Save version 11**, chained after batch 32's 10 (birds): `bn.<world>=<best coins>`. Older saves
    read as before (a `bn.` key in one is junk and dropped); a best over the stage's coins is
    clamped, an unknown world's dropped. A one-way door only in that an older build drops the bests.
  - **Save version 12** (polish P4), chained after 11: `bd.<world>=<last day or -1>/<days paid in
    full, comma-separated>` (epoch days). A save from before it has none (a `bd.` key in one is
    junk), so each bonus stage pays in full on its next finish; an unknown world's or a bad day is
    dropped, and a last day that isn't among the days paid reads as none.
- **Stage rewards (polish P4, owner decision on #89, 2026-11-28):** besides its coins, every finish
  of a stage (not practice, a remix, the daily, a bonus stage, a demo or a void run) pays a clear
  reward of 10 + 3 × world coins, and its first finish a first-clear bonus of 25 + 11 × world on top
  (`Goals.payClear`, from `Menu.finished`; an Iron re-finish pays the clear reward only). They are
  counted in the results' coins line with a note ("+N coins (first clear bonus!)"), so the two goal
  lines under it stay free for missions and badges. Both grow with the world, so the later worlds,
  which are longer and hold fewer coins, pay more for a clear. A player who finishes the game (every
  stage once, the missions and badges finished on the way, and each bonus stage's first full pay)
  earns about 7,100 coins taking 60% of the coins, 58% of the 12,250-coin shop, and about 8,800
  (72%) taking every coin; before, about 3,800 (31%) and 5,500 (45%). `EconomyTest` keeps the two
  within 3 points of 60% and 70%. Coin placement and prices are unchanged. Measurements:
  `research/ECONOMY.md`.
  - **Save version 9** (after batch 30's 8): `fe.<stage>=<tier 1 bits>,<tier 2>,<tier 3>@<stamp>`.
    The stamp is a hash of the stage's feather cells: a save read after `feathers.txt` was
    regenerated keeps each tier's count (as its first feathers; a complete tier stays complete).
    Goals save `pool=<size>`, the mission pool's size the numbers mean; a save without it is
    renumbered from 20 (version 8 and older), so every read after that is a no-op and later pool
    growth is covered. Bits past a stage's feathers, and a tier whose tier before it isn't
    complete, are dropped on reading. A one-way door: an older build ignores `fe.`/`pool=` keys but
    reads the renumbered missions as other ones.
  - **Feather missions never get stuck:** feathers run out (each is found once), so a feather
    mission is handed out only while enough feathers are left to find in the worlds open now (Full
    Flight's), and one that can no longer be finished gives its slot to the next mission (after a
    finished run, on reading a save, and when Full Flight changes). A free player who has found
    all of World 1's never sees one.
  - **Reachability, as players play:** `FeathersTest` runs the hunter with power-ups off and on at
    upgrade levels 0, 1, 2 and 3 (every build); the generator checks the same five.
  - The results say "New feather!" for a new feather (never "New best!"). On stage cards a found
    feather's pip is filled with a dark tier colour (3:1 against the card) and one not found is hollow.
- **Practice mode** (batch 29): any cleared stage, from any checkpoint or a frozen mid-run
  snapshot (`copy()`), instant retry; it records nothing and shows a PRACTICE badge. As built:
  - **Where:** a small teal PRACTICE tab under each cleared stage card on the world map (below
    the Iron button and its target time when those show), boss stages included. Training stages
    can be practised once the tutorial is done. A start screen offers START and each CHECKPOINT,
    plus an IRON on/off switch once the stage's Iron version is open (3 stars).
  - **Not for** the daily, Endless or Zen: they have no fixed checkpoints, and the daily is a
    once-a-day ranked run.
  - **Play:** `Game.practice(id, start)` waits at the chosen checkpoint as if just respawned there
    (a flood or chase he stands in starts afresh). The pause menu has BACK TO FLAG, SET FLAG HERE,
    and BACK TO START (forgets the flag). A flag (core `Practice.drop`) is a deep `copy()` of the
    run as it is, so floods, chases, bosses and timers come back exactly; it can only be dropped
    with the bird on the ground (a mid-air flag could be a doomed fall), so the button greys out
    to NO FLAG IN MID-AIR. Nor where the run dies by itself within a quarter of a second
    (`Practice.REACT_TICKS`: a copy is played on with no input), so every retry would die at once:
    sand about to swallow him, a chasing wall or a flood about to get him (#268); the button greys
    out to NOT SAFE HERE. Without a flag, the chosen start is the flag. Dropping one plays on at
    once with a brief "Flag set" note. A death goes straight back to the flag, with no respawn
    delay, Iron too; RETRY beside pause does the same any time. The flag is drawn as an orange
    pennant; a teal outlined PRACTICE label (not a button; a tap on it does nothing) sits left of
    pause.
  - **Records nothing:** `Game.practice` is a game option kept by `copy()` and written into the
    fingerprint only when set (so other runs and saved ghost stamps don't change); its result has
    `practice` set. Goals treat practice as void (no stats, missions, coins, achievements), the
    save ignores its results (no stars, bests, Iron badge, time star), and it records and shows no
    ghost. Its results screen shows the time, the hearts lost on the clearing attempt and every
    death of the session, and RETRY goes back to the flag.
  - **Settings:** assist applies as usual (a slowed practice is still marked slowed); left-handed
    and reduced motion need nothing special (the badge and flag don't move). Music carries on
    across retries (a retry from before a boss swaps the boss music back); tutorial prompts never
    show in practice, and practice never marks the tutorial done.
  - **Full Flight:** `PracticeRules.needsFullFlight` marks World 3 and up, and `Menu.fullFlight`
    is set from the purchase (batch 35, `FullFlightRules`): without it, practice from World 3 on is closed,
    but for World 3's free first stage (#277: practice is open wherever `FullFlightRules.playable` is).
- **Power-ups** (batch 30): coin magnet, mega and rocket burst pickups with a HUD timer ring,
  upgradable in the shop; on in stages and Endless, off in Iron, the daily and ranked boards. As built:
  - **What they do:** the magnet (`G`, as before) pulls in coins near you. Mega (`g`) draws the bird
    1.5 times as big, makes him unhurtable, and smashes breakable walls (the whole block, as a
    seed does) and every enemy a seed could beat (they count and score) in a box 1.5 times his
    height just ahead; his body for walls, floors and ceilings stays the usual size, so tunnels and
    slides still fit. The rocket burst (`y`) flies him on at 1.5 times the run speed, unhurtable,
    about 3 tiles over the highest ground under him and 3 columns ahead (so it climbs before a
    wall), holding its height over a pit; it takes no jumps or slides. It **never drops him**: in
    its last 40 ticks it sets him down on the ground below (still holding its height over a pit),
    and its last tick waits until he stands, so it never ends in the air over a 3-tile island he
    would overshoot. Flown into a wall it can't climb (a low ceiling's block, a wall to the top),
    it burns out at once, over ground (he drops in front and slides under) or over a pit (he falls
    as he would have without it, never left pinned to die as STUCK). When mega or a rocket ends,
    he blinks unhurtable for 1 s and (rocket) gets his double jump back. Pits, a chasing wall and
    quicksand still kill through either, as through a shield; a death costs them, and the
    power-ups past the checkpoint come back.
  - **Where:** a deterministic slot scheme, so no content file changes (`Content`). In a stage,
    one power-up sits 3 tiles past each `checkpoint` flag on its flat ground, the kinds taking
    turns magnet, mega, rocket from a start that moves on one per stage. In Endless and Zen,
    every 6th chunk (the 4th, 10th, ...) is a short power-up piece of a kind picked from the seed
    and its index; every other chunk is the one it would be anyway. Practice has what its stage
    has. Placed magnets (0-3, the `magnet_coins` Endless chunk) stay.
  - **Iron, the daily and remixes** (`Game.powerUpsAllowed`): no slots, no upgrades, and a placed mega or
    rocket is left where it is. A *placed* magnet (0-3's, the daily's `magnet_coins`) works there
    exactly as it always did, at standard strength, so every old Iron and daily ghost, best and
    golden digest stays valid (a test replays Iron 0-3 to the digest it had before batch 30).
    Remixes have none for the same reason: their bests are compared per length, and their
    pieces come from `Content.remixLevel`, which never adds slots (a placed magnet there works
    as always).
  - **Ranked handling:** Endless is the ranked board (with the daily, for batch 18's
    leaderboards), so Endless always plays power-ups at **standard strength**: shop upgrades
    never apply there (enforced in core). Its power-up pieces still raise scores, so its best is
    kept apart: `endless.pu` is the Endless best under the power-up rules (shown on the title as
    "Endless best"), and the old `endless` best is the **classic best**, shown small under it,
    kept and never overwritten by a power-up run. **For batch 18:** a leaderboard must take
    `endless.pu` scores only (a separate board, if the classic one is ever shown) (batch 18: dropped 2026-11-30 — see `research/PLAY-GAMES.md` (#50 closed)). Upgrades apply
    in stages, practice and Zen, which have no leaderboard.
  - **Time stars:** runs with power-ups have their own target table (`TargetTimes.POWER_TICKS`),
    generated from the autopilot playing each stage with its slots on and collecting them at
    standard strength (a rocket saves up to about 5 s), so a time star still takes what the
    autopilot does plus 10%. Runs without power-ups (Iron, old replays and ghosts) keep the
    original table, so their results and ghost stamps are unchanged. An upgraded rocket (up to
    1.5 s more) makes them a little easier; that is the upgrade's point, and time stars are not
    ranked.
  - **Shop:** a shelf after HATS, POWER-UPS, sells each power-up's next level for coins (earn-only;
    nothing here is ever for money: Families policy). 3 levels each at 150, 300 and 600 coins
    (1050 to max one). A level adds 2 s to the magnet (10 s to 18 s) and 1 tile of reach (4 to 7),
    1 s to mega (5 s to 8 s), 0.5 s to the rocket (2 s to 3.5 s). BUY-style confirm: UPGRADE:
    150 COINS, then TAP AGAIN TO UPGRADE; NEED n COINS and MAX LEVEL are greyed.
  - **Save version 8** (after the remix's 6 and the events' 7) adds `up.magnet=1;up.mega=0;up.rocket=2` and `endless.pu=`; older saves load with every
    power-up at level 0 (a one-way door: a version-7 build ignores the keys, so it keeps working
    but loses the levels). Reset progress clears them.
  - **Rides:** mega and the rocket change how the bird moves, and a ride keeps its own physics
    (`Game.ridesIgnore`): one met while riding is left where it is, and one running when he gets
    on ends there (with the usual short blink). Shield, magnet, rapid and hearts work as usual.
  - **Determinism:** `PowerUps` (on, and the three levels) is a game option like `Assist`: kept by
    `copy()`, written into the fingerprint only when on (` pu=p123`), and into replays as a last
    `:p123` part only when on, so ghosts replay with the levels they were recorded with. Mega and
    rocket ticks are fingerprinted only while they run. Runs without power-ups (every golden
    digest, every old replay and ghost) are unchanged. A replay of the daily or Iron with a `:p`
    part is refused as damaged. Without menus (tests, adb) a run plays without them.
  - **HUD:** a timer ring per power-up running (magnet, mega, rocket, and rapid fire), in a row
    under the coins: a near-black disc, a white icon, and a coloured arc that empties clockwise.
    Arc colours have at least 4.5:1 contrast with the disc over any sky, the icon 7:1. Nothing
    pulses or flashes, with or without reduced motion; the rocket's spark trail is off with reduced
    motion (its flame is drawn still). Pickups show as the same ring, full.
  - **Feel:** mega and the rocket reuse effects already in the pack (no new audio files: mega the
    power-up chime `shield.ogg`, the rocket `boost.ogg`). Running out (mega, rocket or magnet)
    plays the soft give-way scratch `crumble.ogg`, a cue no pickup or move makes. Mega and the
    rocket buzz lightly as they start and end (he can be hurt again); a magnet's end doesn't buzz.
    They count as power-ups in the stats and missions.
- **Ride sections** (batch 31): glider, mine cart and snowboard pieces with their own physics,
  entered and left by marker tiles; the autopilot learns to ride them. The owner chose all four
  rides (issue #46, 2026-11-27). As built:
  - **Markers:** a ride runs from its marker (`1` glider, `2` mine cart, `3` snowboard, `4`
    bubble) to the next `0` (ride end), like a flood or chase section; `_` is a rail, stood on like
    a one-way platform and drawn as track. These characters are free in main and in the open
    sky, night, power-up and remix branches.
  - **Controls and physics** (all in `:core`, deterministic; `Game.ride` and its state are kept by
    `copy()` and written into the fingerprint only while riding or once a flip has paid, so runs
    without rides and saved ghosts keep their stamps). While riding there is no slide or throw,
    and wind, ice and sand don't push the vehicle. Quicksand doesn't sink it, and springs, speed
    strips and updrafts (the glider's too) are ignored; a content test keeps those three tiles out
    of ride sections. A glider mounted mid-jump starts at its own climb or sink, not the jump's.
    | Ride | Controls | Physics |
    |---|---|---|
    | Glider | hold to rise, let go to sink | run speed; lift up to a climb rate, sinks gently; can't leave the top of the level |
    | Mine cart | tap to jump (always the same jump) | 1.25× run speed, gravity; no hold, no double jump |
    | Snowboard | tap to jump (hold for higher), tap in the air to flip | 1.5× run speed; each flip landed (not mid-flip) pays 2 coins, a mid-flip landing pays nothing and does no harm; at most 1 flip a jump is paid, and a section pays only on the first ride that pays (after a respawn, re-riding it pays nothing; a practice flag restores the coins with it), so a long fall or a death loop can't farm coins |
    | Bubble | tap to dodge | 0.75× run speed, floats up on its own; a tap is a short dash along the run, then a wait |
  - **Getting off:** past the end marker the controls stop; a glider or bubble comes down at a
    fixed rate and the bird steps off when it lands, so a ride always ends on the ground. Content
    tests keep the forced landing window (from the end marker to where the slowest descent from
    the top lands, plus a margin) free of hazards and pits, and each ride starts with plain riding.
  - **Deaths and practice:** a respawn or practice start at a checkpoint inside a ride is back on
    the vehicle at once; one before a ride is on foot. A practice flag is a `copy()`, so it keeps
    the ride exactly. Iron: a death ends the run as usual (the restart is on foot). Zen: rides are
    not in Endless; on a custom level a fall during a ride goes back to the last safe spot before
    it (no safe spot is noted while riding). Assists apply as usual.
  - **Power-ups:** shield, magnet and hearts work while riding; seeds and rapid fire do nothing
    (no throw). Batch 30's rocket and mega (not merged yet) are to be ignored while riding:
    `Game.ridesIgnore` is the hook.
  - **Where (for now):** glider in 1-3 Windy Ridge (`glider_cliffs`), bubble in 1-4 Crow's
    Lookout (`bubble_lookout`; 2-2 would have broken the Snowy-Peaks-denser-than-Forest rule),
    snowboard in 3-1 Frosty Foothills (`board_slope`), mine cart in 4-3 Sandstorm Canyon
    (`cart_canyon`) and 5-4 Magma Cave (`cart_magma`); target times regenerated for those stages
    only (1-3 unchanged).
  - **Sky and night (follow-up):** glider in 6-2 Floating Isles (`glider_isles`, off a rampart over
    a cloud gap), bubble in 6-4 Storm Front (`bubble_storm`), mine cart in 7-2 Chimney Tops
    (`cart_rooftops`, rails between the roofs) and glider in 7-4 Neon District (`glider_neon`, over
    a street between towers). Each takes the place of filler, but the rides are longer, so most
    stages grew (tiles at run speed, the cap is 720 tiles = 90 s):
    | Stage | Dropped | Length |
    |---|---|---|
    | 6-2 | `diver_gap` | 542 → 602 tiles (75 s) |
    | 6-4 | `hover_pit` | 554 → 602 tiles (75 s) |
    | 7-2 | `diver_gap`, `saws` | 679 → 717 tiles (89.6 s: 3 tiles under the cap, so any longer 7-2 chunk must drop something) |
    | 7-4 | `hover_pit`, `roof_steps`, `pigeon_roof` (its last stretch now has no pigeon or roof steps) | 693 → 693 tiles (86.6 s) |
    No ride runs into a dark stretch, its landing window included (`ContentTest`), and no feather sits in a
    ride or its landing window (`FeathersTest`). Golden digests and target times were regenerated for the four
    stages; feathers for them and for the older ride stages (1-3, 1-4, 3-1, 5-4) whose feathers sat in a landing.
- **Birds with abilities** (batch 32): a high jumper, a dasher, a glider and a tough bird (an
  extra heart, slower), chosen in the shop. Owner decision on #47 (2026-11-27): bought with earned
  coins only; ranked runs use the standard bird. As built:
  - **Abilities** (`core` `Bird`, all on foot, deterministic): the **high jumper** rises against
    0.8 of gravity while jump is held (a held jump about a quarter higher; a tap hops as usual);
    the **quick dasher**'s slide is a dash at 1.5 times the run speed; the **glider**, holding jump
    while falling, falls no faster than 1.2 a tick; the **tough bird** has one extra heart and runs
    at 0.9 of the run speed (a chasing wall gains on its own pace, so a chase is as long a race).
    A first try at a faster jump (1.12) left the autopilot short of the storm eagle in 6-5; lighter
    rising gravity keeps hops (its dodges) as they were. A test plays every world stage with every
    bird on the autopilot.
  - **Ranked runs** (`Game.birdAllowed`): Endless, the daily, Iron and remixes always play the
    standard bird, whatever is chosen (enforced in core; a replay saying otherwise is refused).
    Stages, practice and Zen play the chosen bird. A time star needs the standard bird (the
    targets are its autopilot's); the results say so.
  - **Power-ups and rides:** magnet and mega keep the bird's ability; a rocket flies itself at
    the standard pace (the same flight for every bird). While riding (`Game.ridesIgnore`) no
    ability acts, every ride moving each bird exactly as the standard one; the tough bird's extra
    heart stays. A dash running into a ride ends there.
  - **Determinism:** `Bird` is a game option like `PowerUps`: kept by `copy()` (so practice flags
    keep it), written into the fingerprint (` bird=hopper`), replays (a last `:bhopper` part) and
    `StageResult` only when not standard, so every golden digest, old replay and ghost is unchanged.
  - **Ghosts** are keyed by bird: a stage's standard-bird ghost keeps its key (`1-2`), another
    bird's is `1-2.hopper`, so a run races only its own bird's best.
  - **Shop:** a BIRDS button in the shop's header beside BACK (four tabs only just fit 4:3, so not
    a fifth tab) opens the birds page: the preview, a card per bird and BUY (tap again to confirm)
    / CHOOSE / CHOSEN / NEED n COINS. Prices 600, 800, 800 and 1000 coins, earn-only; nothing is
    sold for money (Families policy). The title shows the chosen bird.
  - **Looks:** each bird has a 3-by-3 chest mark (up caret, chevron, down caret, plus) inside the
    body, in near-black on light skins and white on dark ones (contrast checked against every
    skin); the outline is the standard bird's, so it reads against every backdrop as he does, and
    nothing flashes or moves with time.
  - **Save version 10** (9 is the feathers', batch 27) adds `birds=standard,hopper;bird=hopper`;
    older saves load with only the standard bird. The migrations chain by version: a v8 save gets
    the feathers' mission renumbering (v9, `pool=`) and then the standard bird (v10); tests use real
    v9 and v8-to-v9 strings from the feathers build's encoder. Any bird collects feathers (a test
    with the hunting autopilot); the every-feather reachability test stays on the standard bird.
- **Remix mode** (batch 33): 5 or 10 short pieces stitched from a seed out of every unlocked
  world, a best per length, optional ghosts, deterministic from the seed. As built:
  - **Course** (`core` `Remix.Course`): a six-digit seed, a length (5 or 10 pieces) and the
    worlds it draws from. `Content.remixChunks` builds `start`, the pieces with a checkpoint after
    every 3rd (none after the last), then `finish`; for each piece it picks one of the course's
    worlds, then an unused chunk of that world. A new seed each play (the app mixes the clock,
    `Remix.seedFrom`); the seed shows in the HUD, on the results and beside the best.
  - **Pieces** (`Content.remixPool`): single chunks from the world stages, each belonging to the
    first world (1 and up) whose stages use it (Training's shared pieces count as World 1; a
    chunk only Training uses never comes). Never a boss arena, gate, checkpoint, start or finish;
    never a chunk whose flood, chase or darkness runs on past its own end (`lights_out`,
    `nightfall`); only chunks that start on plain two-row ground with nothing above it and end on
    solid ground (so `bc_basalt`, which ends in lava, is out). New worlds (6, 7) join by being in
    `stages.txt`.
  - **Look:** neutral: the Meadow tiles with a time of day, weather and backdrop picked by the
    seed from the daily's lists (lava, quicksand and the rest draw the same in any theme). Music:
    the Endless track.
  - **Play:** `Mode.REMIX`, like a stage: the stage speed (no ramp), hearts, checkpoints,
    respawns, a finish; scored like a stage. No Iron version and no practice. The bird can't stop, so
    the raw time mostly measures the course's width: the record is the time **over par**
    (`Remix.par`: the course's start-to-flag distance at the run speed, worked out from the level
    when it is built). The best per length is the smallest margin (then the higher score), from
    any course; it shows the raw time too (`RemixRecord.format`, with tenths) and keeps its
    course, par and a content stamp (`Remix.stamp`, a hash of its pieces' names). A saved best
    whose course no longer builds the same pieces, or can't be built at all, is dropped on read. Assisted runs, demo
    (autopilot) runs and void runs set no best and save no ghost. A finish pays its coins and
    counts the usual moves, but no "stages cleared" or daily stat.
  - **Ghost:** one per length (`ghosts/remix-5.txt`, `remix-10.txt`), the best run, by the same
    margin-first order; it runs only beside its own course (RACE BEST), never on a new one. The
    remix screen's GHOST switch is the same setting as Settings, Feel.
  - **Menus:** REMIX on the title (right side; locked until World 1 is finished, as Endless is)
    opens the remix screen: 5 PIECES / 10 PIECES, that length's best with its seed and worlds,
    NEW COURSE, RACE BEST (greyed with no best yet) and GHOST. RESTART and RETRY keep the course;
    QUIT, CONTINUE and back go to the remix screen. Left-handed and reduced motion need nothing
    special (the run is a stage run; the menus don't move).
  - **Saves and replays:** save version 6 adds `r.5=<ticks>/<score>/<course>/<par>/<stamp>` and `r.10=...` (only those two keys);
    replays add `byrdman2:remix:<pieces>_<worlds>_<seed>:...`; older saves and replays read as
    before. `copy()` and `fingerprint()` keep the course (written only for a remix).
  - **Full Flight:** `RemixRules.needsFullFlight` (true) and `Menu.fullFlight`, which batch 35 sets
    from the purchase; until then it is always true, so remix is not gated yet.
- **Seasonal events** (batch 34): offline reskins by device date (Halloween, winter holidays,
  spring) with decorations, an event hat and 3 event missions; the daily's clock-skew rules; a
  setting to turn them off. As built (owner decision on #49, 2026-11-27: four events):
  - **When** (`ui/Events.kt`, inclusive): Halloween Oct 15–Nov 2, Winter holidays Dec 15–Jan 5
    (over New Year, counted as the year it started), Spring Mar 20–Apr 10, Summer Jun 21–Jul 15.
  - **Missions** (3 each, counters that add up over runs; Zen, practice and demo runs count for
    nothing): Halloween 150 coins, 15 critters, 3 stages; Winter 2000 m, 10 big coins, 3 stages;
    Spring 150 jumps, 150 coins, 8 checkpoints; Summer 30 slides, 40 seeds, 2000 m. Each pays
    30–40 coins once per event-year; all three earn the event's hat (witch hat, santa hat, bunny
    ears, sunglasses pushed up on his head), earned once and kept for good, shown on a new EVENT
    shelf of the shop and never sold. A Goals tab, EVENT, shows them (between events, when the
    events come back). Missions, hats, decorations and the banner are for everyone: events are
    free (owner decision 2026-12-01, #155; they needed Full Flight from batch 35 until then).
  - **Four more events** (launch batch 13, #154, owner decision 2026-12-01: the proposed dates
    stand), so events cover about 45% of the year (24% before), none overlapping:
    Snow Day Feb 1–21 (40 seeds, 30 slides, 3 stages; earmuffs), Birdwatch Apr 22–May 12
    (8 checkpoints, 2000 m, 10 big coins; binoculars), Autumn Leaves Sep 15–Oct 5 (150 coins,
    150 jumps, 15 critters; a leaf crown) and Byrdman's Birthday, 14 days from the 1.0 launch day
    each year (5 power-ups, 40 double jumps, 3 stages; a birthday cake hat). The launch day is
    `Launch.BIRTHDAY`, set at launch (#143); until then a stand-in, Jan 7, in the free days after
    Winter. Each pays 100 coins a year like the first four (800 a year in all, about 4% of the
    shop). Every event mission is a counter that free play moves (`EventsTest` plays Training,
    Worlds 1 and 2, Endless, the daily and Zen without Full Flight to prove it). Decorations:
    snowmen and snowflakes; nests and songbirds; acorns and falling leaves; presents and balloons.
    The Goals calendar lists all eight in date order, one a line (#117).
  - **Clock rules:** as the daily's. Progress is keyed by event and year, so dates moved inside an
    event, or back to one already done, pay nothing again; no event before 2026 runs; a run counts
    for the event on when it started; a wrong clock never locks anyone out. As with the daily, an
    offline game can't stop a player stepping the date to a future year's event and playing it.
  - **Decorations** (`art/EventDecor.kt`, rendering only, fingerprints unchanged): ground pieces
    only inside the top tile of plain solid ground (pumpkins in plum, flowers and eggs, shells
    and starfish, winter's snow edge and lights); small see-through sky pieces in the top quarter
    behind every tile (bats, snowflakes, kites, gulls); a garland across the title. Their fill
    colours keep away from every hazard and pickup colour (JVM and device tests), and they stand
    still with reduced motion. Settings, Feel: EVENT DECORATIONS on/off.
  - **Banner:** a card on the title, across from the daily card: the event's name, missions done
    and its hat. No dates counting down, no hurry words, nothing to buy.
  - **Save:** version 6 adds `ev.<event>.<year>=a,b,c` and `ev.hats=...`; settings add `eventDecor`.
- **Leaderboards** (batch 18, carried over) stay blocked on the owner's Play Console setup.
  (dropped 2026-11-30 — see `research/PLAY-GAMES.md` (#50 closed).)
- **Rules that carry over:** gameplay stays deterministic in `:core`; new modes and options that
  change play go in `copy()` and `fingerprint()`; looks-only changes prove the fingerprints are
  unchanged.

## v5: new worlds (agreed 2026-11-30)

The batches are GitHub issues with the `v5` label (milestone *Byrdman v5*). Research and the ranking:
`research/FEATURES-v5.md`. Worlds 8 to 10 follow Night City, each part of Full Flight (owners get
them free), with the last free printable level-text characters shared out between them (#114).

- **World 8 Coral reef** (batch 37, #111): swim sections, currents, air bubbles, jellyfish and
  pufferfish; a giant hermit crab boss; bonus stage 8-B. As built:
  - **Swimming** (`:core`, `Game.swimming`): a water section runs from its `$` marker to the next
    `!` (like a flood or darkness) and is water from the bottom of the level up to
    `WATER_SURFACE` (12 rows: about 10 tiles over the sea floor). The bird swims while his middle
    is under it, not riding. A press is a stroke up (`SWIM_STROKE`, about 1.7 tiles; holding does
    no more), a swipe down dives (about 1.4 tiles; on the sea floor it is the usual slide), and he
    sinks slowly (at most about 0.45 a tick). No jump or double jump in the water, so none out of
    it at the surface either: a stroke there bobs him up and he drops back in. Leaving a section
    (not just bobbing at the surface) hands the double jump back to steer the landing. **There is
    no air meter**: a whole minute on the sea floor costs nothing. A rocket flies itself in the
    water too; mega works; no bird ability acts in the water (the dasher's dash on the sea floor
    aside); rides never meet water (`ContentTest`). `swimming` is kept by `copy()` and written into
    the fingerprint only while set, so every older run, ghost stamp and golden digest is unchanged.
  - **Currents** (`(` back, `)` forward) are tiles that change the drift like wind
    (`CURRENT_SPEED` 1.0, no faster to build than the wind, so the look-ahead is unchanged), fading
    in the water at `WATER_GRIP` after them. **Air bubbles** (`@`) are pickups: one pops and lifts
    the swimmer (`AIR_BUBBLE_LIFT`) and comes back after a respawn, like a pouch; they only help.
    **Jellyfish** (`x`) pulse up 2.5 tiles and drift slowly back down; **pufferfish** (`*`) wobble
    40 ticks (the tell) and then puff up to a 30-unit spiky ball for a second. Both move on the
    run's clock (`Motion`, no state), and seeds beat both.
  - **Content rules** (`ContentTest`): every water section closes inside its chunk, has a sea
    floor under every column, keeps its terrain under the surface, and ends over flat sand with
    nothing but coins on it for as far as a swimmer leaving it at the surface can come down;
    currents, bubbles, jellyfish and pufferfish are only in the water; no checkpoint, ride, boss,
    flood, chase or darkness shares it. On the sand, coral heads are spikes and sea urchins under
    reef ledges ceiling spikes, drawn as the reef's own coral and urchins; tide pools are gaps.
  - **The giant hermit crab** (`8`, 17 hits, `Motion.CRAB`): fought on foot in its tide pool (no
    water), keeping 8 tiles ahead on the sand, never swooping (`BossPattern.walks`). Each claw snap
    is told by that claw for `CLAW_TELL_TICKS` (40): held low and forward (a snap along the sand:
    hop) or raised high (one at head height: slide). It blows slow bubbles at head height (slide or
    jump) and tosses coral chunks that arc down about five tiles ahead and lie on the sand (hop
    them). Its attacks come in tight pairs (a low snap then a bubble, a high snap then a low one).
    `ContentTest` flies every snap and bubble and lands every chunk (`Motion.coralLandX`) against
    the arena's three tide pools and its pickups. 7 close dodges in the fight (the bat 5), 21.6 s,
    18.7 s of runway to spare. It is not the final boss: the finale still goes with the last
    world's boss (`Menu.finalStage`), so it rolls after the crab until World 9 lands (and at 10-5 from batch 39).
  - **Stages:** 8-1 Sunlit Shallows meets the water, a current, air bubbles, jellyfish and a
    pufferfish one at a time before its first checkpoint (`swim_intro` to `puffer_intro`); 8-2 to
    8-4 mix them with the reef's own pieces; 8-5 is the crab, its stretch before the arena on the
    sand (a boss stage has no gimmick section, batch 22). World 8 averages 11.2 close dodges a
    stage (World 7 10.2), all from its own chunks; open water turned out gentle by measure, so
    most of the timing is on the sand between the swims (`research/DIFFICULTY.md`). Looks: dawn
    bubbles, noon plankton, sunset bubbles, dusk plankton and night bubbles (new looks-only
    weathers `bubbles` and `plankton`), backdrops sunlit_reef, kelp_forest, coral_garden, deep_reef
    and crab_cove (new backdrop kinds `CORAL` and `KELP`).
  - **App:** the reef theme (the desert's sand row through `SEA_SAND`, nothing growing on it),
    `ReefPainter` (water laid over the scenery behind the tiles, so nothing in it loses contrast;
    a rolling surface line; at each edge a bright border with small bubbles rising up it; light
    rays slanting down from the surface; current chevrons), `ReefSprites` (navy outlines and bright
    fills: every water hazard 3:1 or better against the water at every time of day, the crab
    against its cove at night; `ReefSpritesTest`). Nothing flashes; with reduced motion the
    surface, rays, bubbles and currents hold still.
  - **Everything else:** feathers (`FeatherPlacementTest`, World 8 only), bonus stage 8-B Pearl
    Lagoon (a lagoon, a current and a stair of air bubbles, its coin arcs laid along the real swim
    path), badges Reef Diver and Shell Shocker (bits 31 and 32, tagged Full Flight), target times,
    remix pieces (water chunks join like any piece), practice flags (a flag on the sea floor
    keeps the swim), every bird and power-up (autopilot runs), music: Guy G. Gamerson's
    "Underwater chiptunes" (CC0) in the stages, the shared boss track for the crab (a CC0 crab
    track would break the 12 MiB audio budget). No save change: the new stage ids, badge bits and
    the bonus record's world 8 all fit the current format (save version 12).
  - **Economy:** World 8 pays a finisher about 1,400 more coins, so the shop gains two earn-only
    reef cosmetics, the Coral skin (1,250) and the Starfish hat (850): shop 14,350, and a finisher
    buys 59% of it taking 60% of the coins, 72.5% taking them all (`EconomyTest`, the 60/70 band).
    The skins and hats shelves now hold seven each, so they page (MORE), as they did already once
    the Supporter Pack was owned.
- **World 9 Moon** (batch 38, #112): low gravity, fuel cans, meteor showers and rovers; a giant UFO
  boss; bonus stage 9-B. As built:
  - **Low gravity** is a stage line, `gravity: low` (like `backdrop:`), not a level character, so it
    costs none of the character budget. The level carries it (`Level.lowGravityAt`, spans of x): a
    Moon stage is low all over; in a remix a Moon chunk (`Content.lowGravityChunks`: used only by
    low-gravity stages) keeps it over its own columns (`Content.stitched`). Under it the pull is
    `MOON_GRAVITY` 0.2 (Earth 0.34), a jump starts at 6.2 (7.4) and a double jump at 5.0 (6.2), and
    the fall, a fast-fall too, is no faster than 4.5 (7.5): a held jump rises about 5 tiles (4.5),
    hangs about 62 ticks (44) and carries about 8 tiles (6); a hop about 4 (3). It is worked out from
    where the bird is each tick (`Game.moon`), so it is no state, and the fingerprint gets ` moon` only
    on a level that has it: every older run, golden digest and ghost stamp is unchanged.
  - **A ride keeps its own physics** on the Moon (a cart's jump is the same height), and a rocket
    flies itself exactly as on Earth; there are no rides on the Moon all the same. Every bird works
    under it: the high jumper rises against 0.8 of the Moon's pull (still under the top of the level
    with its double jump), the glider's glide is slower than the Moon's fall, the dasher and the
    tough bird as usual. The autopilot gets finer holds and later double jumps on the Moon only
    (`Autopilot.MOON_EXTRA`), as a person holds as long as he likes: without them the high jumper's
    floaty hops missed the little crater floors.
  - **Fuel cans** (`+`) are pickups: a jet burst for 28 ticks at 3 a tick or faster (about 6 tiles
    up), and the double jump back. They only help, wait while he rides or a rocket flies him, and
    come back after a respawn. `Game.jetTicks` is kept by `copy()` and in the fingerprint only while
    it burns. Eight rows over a can are kept clear.
  - **Meteors** (`?`) keep a beat on the run's clock (`Motion.meteorState`, no state): quiet, then
    falling for 70 ticks with a shadow growing on the ground under it (harmless: the warning, longer
    than any jump is in the air), then a 24-tick impact 1.5 tiles high. A row of them is a shower,
    neighbours never landing together. None stands within 9 columns past a gap or a step up (the
    lightning rule at the Moon's jump length): a first round put meteors on little crater floors,
    and some arrivals had no answer. **Rovers** (`-`) drive 2 tiles either side of their cell,
    pausing at each end, on the run's clock: hop one or seed it.
  - **Craters** are gaps, some with raised rims. A full jump carries a long way on the Moon, so open
    ground is forgiving by measure; the Moon's timing is in hops between crater floors three tiles
    apart (`crater_hops`, `rim_hops`, `rock_craters`, `rim_steps`) and under rock
    shelves hung with crystals that stop a floaty jump (`cave_hops`, `shelf_hops`, `crater_ceiling`).
    Spikes on the Moon are drawn as violet crystals. No springs, clouds, updrafts, speed strips, wind, ice, water
    or rides on the Moon (`ContentTest`).
  - **The giant UFO** (`9`, 18 hits, `Motion.UFO`, period 480): it hovers 8 tiles ahead, bobbing, with
    one swoop a beat (slide under it). Its tractor beam rings a spot 10 tiles ahead for 50 ticks (the
    tell), then beams down on it for 80: in it your speed is dragged up to 1.2 under the run speed;
    it never hurts, and you always run out of it. Its hatch glows 30 ticks before it drops a probe
    that sinks slowly and lies on the dust (hop it); its eye glows 30 ticks before a slow ray (1.3 a
    tick) at head height (slide or jump). Three pairs a beat, each a probe and then a ray timed to
    arrive as you reach the probe, so the hop must be timed against the ray. 11 close dodges in its
    fight (the crab 7), 26.4 s, with 10.1 s of runway to spare. `ContentTest` flies every ray,
    drops every probe and plays the beam's drag on the runner tick by tick against the arena's three
    craters and its pickups. It is the second-hardest boss; the Mecha Crow King (#114) goes above it.
    The finale went with it until World 10 (batch 39), whose Crow King has it now (`Menu.finalStage`).
  - **Stages:** 9-1 Sea of Tranquility meets the floaty jumps (`moon_walk`, `crater_intro`), then a
    fuel can, a meteor and a rover one at a time before its first checkpoint; 9-2 Crater Fields, 9-3
    Meteor Shower and 9-4 Moon Base mix them; 9-5 The Giant UFO. World 9 averages 12.6 close dodges a
    stage (World 8 11.2), every one from the Moon's own chunks (`research/DIFFICULTY.md`). Looks: the
    sky is the black of space at every time of day (`BackdropArt.BackdropSet.space`), full of steady
    stars, with the Earth in it; dawn, noon, dusk, sunset and midnight, with drifting stardust (a new
    looks-only weather) on three; backdrops earthrise, crater_plains, star_fields, lunar_base and
    ufo_sky (new backdrop kinds `CRATERS` and `DOMES`).
  - **App:** the Moon theme (Snowy Peaks' snow-capped row through `MoonSprites.DUST`: pale lunar dust
    over grey rock, nothing growing on it), `MoonPainter` (a meteor's growing shadow and fall, its
    impact drawn exactly its hurting box, the beam's ring and see-through beam with chevrons pointing
    the way it drags, the jet under the bird) and `MoonSprites` (dark outlines, bright warm fills:
    every hazard 3:1 or better against every Moon sky, the dust and each Moon stage's scenery band;
    `MoonSpritesTest`). Nothing flashes: the saucer's rim lights step round once every 20 ticks and
    hold still with reduced motion; its tells come on once and stay for their whole 30 ticks.
  - **Everything else:** feathers (`FeatherPlacementTest`, in each stage's own gravity), bonus stage
    9-B Starlight Crater (boulders, fuel cans and little craters, its coins laid along the real
    floaty path), badges Moonwalker and Close Encounter (bits 33 and 34, tagged Full Flight), target
    times, remix pieces (Moon pieces keep their low gravity), practice flags (a flag keeps the Moon's
    gravity, a meteor's fall, the UFO's beam and probes), every bird and power-up (autopilot runs),
    missions (the pool is generic: coins, jumps, stages and the rest count on the Moon as anywhere).
    Music: emanresU's "8-Bit Space Adventure Theme" (its loop section) in the stages, nene's "Boss
    Battle #6" for the UFO (both CC0); the audio budget goes from 12 to 14 MiB for them. No save
    change: the new stage ids, badge bits 33 and 34 and the bonus record's world 9 fit save version 12.
  - **Economy:** World 9 pays a finisher about 1,400 more coins (68.7% of the shop at 60% of the
    coins), so the shop gains two earn-only Moon cosmetics, the Lunar skin (1,300) and the Antennae
    hat (900): shop 16,550, and a finisher buys 59.6% of it taking 60% of the coins, 72.6% taking
    them all (`EconomyTest`, `research/ECONOMY.md`).
- **World 10 Clockwork Tower** (batch 39, #114): the last world. Conveyor belts, turning gears,
  swinging pendulums and time-slow bells; cuckoos, wind-up beetles, steam pistons and toy-soldier
  drummers; the Mecha Crow King, the final boss, in three phases; bonus stage 10-B. As built:
  - **The hazard clock.** A rung bell slows every hazard, moving platform, enemy and boss beat to half
    speed for 180 ticks (the bird runs on at full speed). They all run on `Game.hazardTick`: the run's
    tick less `Game.clockLag`, which grows by one on every other tick of a slow and stays where the
    slow leaves it. A beat that fires (a cannon, a drummer, a boss) fires only on a tick the hazard
    clock moved, so a held tick never fires twice. `slowTicks`, `clockLag` and the bells rung are in
    `copy()`, and in the fingerprint only once one has rung: every run without a bell, and every older
    golden digest and ghost stamp, is unchanged by the clock (`hazardTick == tick` there). One fix in
    the same batch does change older runs: a rocket burst held over a pit could meet the far lip a
    float's width low, ease up towards it forever and never end (flying on unhurtable to the stage's
    end); its landing now steps up onto the lip. The power-up runs that hit it move, so six power-up
    target times change (0-3, 3-2, 3-4, 6-4, 9-1, 9-4), and a power-up ghost whose run met that landing
    (most likely on those stages) no longer replays to its stamp and is dropped as stale; no golden digest and no target
    time without power-ups changes (`PowerUpsTest` has the regression). A bell rests 300 ticks
    after a ring; a death ends the slow and re-arms every bell (the clock is not wound back). Its rope
    hangs 10 units under it, so a bell a row over head height is rung by a seed thrown standing. Bells
    are never needed: every tower stage is finished by the autopilot with every bird without one
    ringing (`ContentTest`).
  - **Conveyors** (`[` back, `]` forward) are solid ground that, while he stands on one, drive
    `Player.drift` 0.72 (30% of the run speed) back or forward, like a headwind or ice: no new state.
    A jump over a belt doesn't feel it; one off it carries its push.
  - **Gears** (`:` at the hub): six teeth 2.5 tiles out go round once every 360 ticks, clockwise (the
    back rises, the top goes your way), each a one-way platform. The bird's platform is the gear; the
    tooth carrying him is the one nearest his feet a tick ago (`Game.toothUnder`), so a gear adds no
    state. **Pendulums** (`'` at the pivot) swing a bob 5 tiles under the pivot, 0.7 rad either side,
    every 240 ticks: a one-way platform whose rod never hurts. Both carry a bird on foot only (not a
    ride, not a rocket: they keep their own movement); mega stands on them, being on foot. Every gear's
    and pendulum's gap is crossed by the autopilot at every arrival, the tough bird (the slowest) too,
    and can't be jumped without it.
  - **Cuckoos** (`<`): in, then the door cracks open for 40 ticks (the tell), then the cuckoo pokes
    out at head height for 60 (slide under it). A seed stops it only while it is out, for the run; it
    is back after a respawn. **Beetles** (`,`) pace like scorpions, their key slowing before they turn.
    **Steam pistons** (`\`) steam 40 ticks, then shoot out 2.5 tiles for 40: from a floor (jump it) or
    a ceiling (slide under). **Drummers** (`` ` ``) lift their arm 30 ticks, then fire a slow cork at
    head height every 90 (slide, jump or seed: a seed knocks one out). No floor piston, beetle, cuckoo
    or drummer stands within 6 columns past a gap or a step up (the lightning rule).
  - **The Mecha Crow King** (`/`, `Motion.CROW_KING`): `BossPattern.phases` holds three patterns, each
    with its own hearts (8, 8 and 10: 26, the most of any boss), beat, shots and swoops. Phase 1 throws
    the vulture's bones and the phoenix's fireballs with a ground shot, made as those bosses' own shots
    (`Motion.shotKind`), so they fly, land and burn exactly as theirs; phase 2 the eagle's strikes,
    the bat's rings and a gust, on two dives a beat; phase 3 his own gear-saws, rolling and bouncing
    along the ground (hop), and spinning gears at head height (slide), and a dive, with a bell hanging
    over him (`Motion.kingBellBox`, 9 tiles up: a double jump and a throw ring it, and his beat runs at
    half speed). His last heart of a phase staggers him into the next (`GameEvent.BOSS_PHASE`): at
    least 120 ticks with no attacks and seeds bouncing off, easing from where he was to his next
    phase's hover, and on until that phase is out of a swoop, so his path never jumps. **The phase
    reached is the checkpoint** (`Game.phaseReached`): a death brings the bird back at the arena's flag
    with every seed, and he wakes in that phase, its hearts full. While he waits at his spot for the
    bird to come back, he already wears that phase's suit (dented in phase 2, cracked in phase 3), the
    one he wakes in (owner decision 2026-12-04, #298). In phase 3 that matches the music, whose
    final track plays on through the respawn; phases 1 and 2 share one fight track, so after a
    phase-2 death the stage's own track (`CLOCKWORK`) plays while he waits. `bossPhase`,
    `phaseReached` and the stagger are in `copy()`, and in the fingerprint only in a fight with phases. His fight on the
    autopilot: 15 close dodges (the UFO 11), 45.7 s (phases about 13, 17 and 15 s), with 10.2 s of
    runway to spare; a respawn in phase 2 or 3 leaves more (`BossTest`). His clock face is flat, since
    a phase can start anywhere: `ContentTest` flies every phase's shots and swoops over all of it
    against its 29 pouches and 3 rapid fires.
  - **Stages:** 10-1 Clock Gardens (sunset: belts and beetles, each met alone first), 10-2 Gear Works
    (dusk: gears and pistons), 10-3 Pendulum Hall (night: pendulums and cuckoos), 10-4 Bell Tower Top
    (midnight: bells, drummers and a light mix), 10-5 The Mecha Crow King at **the stopped hour**, a
    new time of day (`TimeOfDay.STOPPED`, appended): the darkest sky, a small dim moon, the great clock face's amber
    glow low down. Every stage's timing is in runs of little holes between little floors, some of
    them belts, some under low beams hung with spikes; World 10 averages 15.0 close dodges a stage
    (World 9 12.6), every one from its own chunks (`research/DIFFICULTY.md`). Backdrops
    `clock_gardens`, `gear_works`, `pendulum_hall`, `bell_tower_top` and `clock_face`.
  - **App:** the `CLOCK` theme (brass ground), `ClockSprites` and `ClockPainter` (every hazard drawn
    exactly its hurting box; the pendulum's rod, the gear's body and the cuckoo's house behind the
    play; the bell's slow a steady soft tint, never a flash; the King's three looks, his stagger a
    steady glow, his defeat falling apart into gears while the little crow flaps away, still with
    reduced motion), and every painter on the hazard clock. No per-frame allocation
    (`AllocationsTest`); every hazard 3:1 or better against every tower backdrop (`ClockSpritesTest`).
  - **Everything else:** feathers (`FeatherPlacementTest`), bonus stage 10-B Clockwork Vault (belts,
    a gear and a bell), badges Clockwork Climber and Crow King Toppled (bits 35 and 36, tagged Full
    Flight), target times, remix pieces (a course writes World 10 as `0`, so every older course reads
    as before), practice flags, every bird and power-up, missions. Music: HydroGene's "8-bit
    Mechanical Complex" in the stages; nene's "Boss Battle #8" for phases 1-2 and its faster second
    version from the phase-3 stagger on (kept through a respawn in phase 3); the audio budget goes
    from 14 to 18 MiB for them. The finale (`Menu.finalStage`) now rolls at 10-5. No save change.
  - **Economy:** see `research/ECONOMY.md`: two earn-only tower cosmetics, the Brass skin (1,350)
    and the Wind-up Key hat (950).
- **The finale** (batch 40, #115): the ending panels, the credits flight and the gold Byrdman. As built:
  - **When.** The first clear of the last world's boss (`Menu.finalStage`, worked out from the content:
    10-5, the Mecha Crow King) under the finale rule (not Iron, practice or the demo) gives its own
    results with CONTINUE only (AGAIN would skip the ending; back does what CONTINUE does). CONTINUE
    opens the **ending** (`Screen.Ending`, `EndingRules`), the ending leads into the **credits
    flight**, and the flight's results say **THE END!** with the credits line. Every "the end" claim
    is the Crow King's: nothing at 7-5 or 9-5 says it is the end.
  - **The panels** (`EndingPainter`, drawn in code, our own art): five wordless panels, no text at
    all: the King's suit falling apart into gears as the little crow flaps off, sulking; Byrdman
    landing on the great clock's hand as the gears turn again; the first sunrise over the tower with
    the ten worlds below; the beaten bosses waving from their worlds, the little crow last and
    grudging; the gold Byrdman on top of the tower at sunrise, every bird he owns around him. A tap
    goes on; SKIP (top right) or back goes past them all. Each panel pans 6 units over ten seconds
    and rests (most go on sooner, at 8 s or a tap, still panning); gears turn about once a minute; a
    wing waves once every 1.5 s; panels cross-fade over 45 ticks, the outgoing one carrying on from
    where it was when it left, never jumping to a settled pose (#297). Nothing flashes. With reduced motion every panel holds still and only the cross-fade
    is left. No per-frame allocation (`AllocationsTest`).
  - **The credits flight** is a special stage, `credits` (`core/Credits`, `levels/credits.txt`), kept
    out of the stage list like the bonus stages: no stars, feathers, target time, ghost, remix piece,
    Endless, daily or mission. One glider ride (the existing glider: hold to rise, let go to sink)
    over flat ground through a section per world (`credits_1` to `credits_10`), a slow wave of six
    coins in each. Nothing can hurt: no hazard, enemy, boss or pit, ground under every column
    (`CreditsTest`); the autopilot finishes it in about 67 s. No power-ups, Iron, practice or feathers.
    Each section is drawn in its world's backdrop and time of day (that world's first stage's), the
    last at sunrise over the tower (`Credits.sections`); which section is worked out from where the
    bird is (render only: the sim knows nothing of it), and a new section's old sky fades off over a
    second (no hard cut). The credits (`CreditsRoll`, held to `CREDITS.md` by a test) rise through the
    sky over the flight. Music: the meadow's "Flowerbed Fields" for the panels and the flight (no new
    track: the audio budget).
  - **Coins pay once.** The first completion that caught coins pays them (`Goals.payCredits`) and
    sets the save's "credits paid" flag (`credits=1`, save version 13; older saves read it unpaid); a
    first flight that caught none (watched hands-off) pays nothing and leaves the flag unset, so the
    coins wait for a flight that does (#181). A replay, or the demo, pays nothing. The flight counts in no stat, mission, event mission or badge, ever (like a
    bonus stage). The economy band still holds with it (`EconomyTest`: 60.1% and 72.8%).
  - **Replay.** The last world's map shows **ENDING** and **CREDITS** once its boss is beaten (and Full
    Flight is on: the flight is Full Flight's, `FullFlightRules.playable`). ENDING plays all five
    panels and goes back to the map; CREDITS flies again (FLY AGAIN on its results too).
  - **The gold Byrdman** (owner decision relayed mid-batch, replacing #115's "every tier-1 feather"):
    granted with the ending, by beating the last boss once (`Progress.goldEarned`, worked out from
    the stars, never saved). A skin (polished gold, royal-purple scarf, bronze outline, apart from the
    coin shop's Sunbeam, id `golden`), never sold: not for coins, not in the Supporter Pack, nowhere. The shop shows
    it only once it is earned, to put on (never as a locked item). Badge **Golden Byrd** (bit 37,
    tagged Full Flight), earned with it.

## Monetization (agreed 2026-11-27)

Byrdman is free to try, with a one-time **$4.99 "Full Flight"** unlock (Worlds 3–10 plus the ending) and **no ads**. (2026-12-01, #131: it was $3.99 when it unlocked Worlds 2–7.)

> **Launch 1.0** (owner decisions 2026-12-01, see [research/LAUNCH.md](research/LAUNCH.md) §1): Worlds 1 and 2 free, Full Flight **$4.99** for World 3 and up (#130, #131), Supporter Pack off sale (#132): all three built in PR launch/01. Keypad grown-up check (#109) is separate.

- **The rule:** everything in Worlds 1 and 2 is free, and everything in World 3 and up (3–10 today, and the ending) needs Full Flight (`FullFlightRules.FIRST_PAID_WORLD`; World 1 alone was free until 2026-12-01, #130), except a free taste: World 3's first stage, 3-1, with its Iron run and practice (`FullFlightRules.FREE_TASTE_STAGE`, owner decision 2026-12-03, #277). It opens in order after the World 2 boss; clearing it opens 3-2 in order, but 3-2 stays a locked card. World 3 still counts as a Full Flight world (its boss, badges, missions and bonus, and "8 more worlds").
  Training, Endless, Zen, the daily, ghosts and seasonal events (#155) are free. Remix needs Full Flight.
- **Fairness:** coins stay earn-only, and nothing paid affects ranked, daily or leaderboard runs.
- **Extras:** a cosmetic Supporter Pack, **dormant for 1.0** (#132: off sale, its screen and Settings row hidden, `SupporterPack.ON_SALE = false`; a past owner keeps its looks and credits line), and a Play Pass application.
- **Audience:** includes children under 13, so the Families policy applies.

Details, the free/locked table and the research: `research/MONETIZATION.md`. Batches 35–36 (#55,
#56) and owner task #57.

**As built (batch 35):**
- **Rules:** `ui/FullFlightRules` (pure). The gate goes by the world's number (`world >= FIRST_PAID_WORLD`, 3), so
  new worlds are covered. Locked cards still show the stars already earned, with a lock and an
  "ASK A GROWN-UP" tag over two lines ("FULL FLIGHT" until #32); a tap opens the grown-up check, and only past it the paywall. Iron and practice buttons hide for locked worlds.
  World-tied achievements in a paid world show a lock and "LOCKED" ("FULL FLIGHT" until #32) on a strip of their own above the reward line (#133; #167 first put it on the reward line; `FullFlightRules.WORLD_ACHIEVEMENTS`: add a new world's
  badges there). Remix and seasonal events call `FullFlightRules.open(Feature.REMIX / SEASONAL_EVENT, ...)`;
  `SEASONAL_EVENT` is free since #155.
- **Paywall:** "N more worlds" (counted from the content) with the world names over two lines, what stays free ("Worlds 1 and 2, ...", from the same constant), that worlds still open in order, the local price from Play (or "Real money. Google
  Play shows the price when you're online"), "real money" said once (on the price line), BUY / NOT NOW at equal size, and RESTORE ("Already bought?") at the top right (#209, #218).
  **On short screens only (854x456 and 854x444: an 854x480 phone under a status bar), "N more worlds" is left out and "Already bought?" sits beside RESTORE (owner, 2026-12-28, #161):** nothing
  else makes room for the list and all three fine-print lines. Every world is still named.
  **Two pages where one can't hold it (owner, 2026-12-28, #177):** a phone narrower still (about 782x444, with a navigation bar at its side), or a longer language. Page one names the worlds, what they hold and what stays free, with
  NOT NOW and CONTINUE; page two (the last, if a long language needs a third) has "N more worlds", that they open in order (where it fits), the ASK line, the price, RESTORE's caption, and BUY / NOT NOW. BUY is only on page two, and CONTINUE isn't where BUY will be, so a double tap never buys. `PaywallLayout`
  decides, for the buttons and the drawing alike.
  The grown-up check and the Support screen do the same (`GrownUpPages`), for a longer language, or for Support a phone as narrow as 782x444: the check says why on page one and asks on page two, over its keypad; Support has what
  the pack is and its four looks on page one, and its name again, "looks only", the cost and the price with BUY on the last ("looks only" gets a page of its own between them if a language is longer still). The price arriving never takes a page away.
  **All three fine-print lines show at every TEXT SIZE (owner, 2026-12-10, #31):** what you get, what stays
  free and that worlds open in order are never dropped to make room; the layout closes up and steps text down
  to the floor instead. The price line keeps its own size, wrapped onto two lines rather than shrunk, and is
  never smaller than the fine print; the ASK line is tinted apart and breaks only at a sentence's end.
  **The grown-up check comes before any price, and the paywall never opens by itself (2026-12-10,
  #32; owner decision 2026-12-09, iOS section decision 8; both platforms).** Every way in opens the
  check (`ui/ParentGate`) first, and only its right answer opens the panel: a locked card (stage,
  Iron, practice, or AGAIN on a lapsed stage's results), Settings' Full Flight row (not from a paused
  run; it reads "MORE WORLDS: ASK A GROWN-UP" until bought), the title's REMIX (a locked door with
  only a lock since #32, and RETRY on a lapsed remix's results), and the glimpse's ASK A GROWN-UP.
  The Support screen the same way, and Settings' RESTORE PURCHASE (the activity asks the store only
  once the check is passed; the paywall's own RESTORE is already past it). The check's own words
  (`ParentGate.why`) name no product, price or "buy" ("The next part is for grown-ups: it is about purchases."). Nothing
  leads to the panel without a tap: quitting a stage or a remix whose unlock lapsed mid-run goes
  to the map or the title. On the panel, BUY opens Google Play's own sheet directly (one check per
  visit, not two in a row; Play's sign-in and Family Link approval still apply). The visit ends when
  the app goes out of sight (`Menu.leftApp`, from the activity's onStop: another app or the lock
  screen, not Play's purchase sheet, which only pauses it): the panel closes onto where the check
  was opened, so a phone handed back to a child never shows a live BUY (legal review of PR #53). A wrong answer goes
  back where the check was opened, saying so on the Settings row it came from ("NOT OPENED" /
  "NOT CHECKED: IT NEEDS A GROWN-UP") or in a toast elsewhere. The price is asked of the store
  each time the panel opens (#203) and when a purchase fails (#196), and on a resume while it isn't known (never shown there). Pinned by `NoPriceBeforeGateTest` (walks
  every screen a child reaches without the check, from six kinds of player, and fails on any
  price, BUY outside the coin shop, or Full Flight / Supporter Pack offer words) and
  `GateFirstTest` (one test per way in). The lapsed toast no longer names the product either.
  **Review fallback (iOS):** `ParentGate.Questions.HARD` (three-digit sums, or two-digit sums
  written in words) is built and tested but unused: `ParentGate.IOS_QUESTIONS` stays `STANDARD`
  until App Review asks for a harder check (research/IOS.md §5, 1.3 row); Android never uses it.
  **Upsell (#277, `ui/Upsell`, draw-only):** after the first clear of the World 2 boss, once, a
  **glimpse** of World 3 (its scenery, its name and "World 3. Its first stage is free to play."). It
  waits for a tap (#32: it no longer goes on by itself into the offer): ASK A GROWN-UP opens the
  check, and a tap anywhere else, SKIP or back goes on to the map. On the paywall, a **trailer** in the box
  where the bird stood (52.5 to 65.5, clear of every button): each locked world's scenery with its boss
  as a dark silhouette, 0.6 s each (4.8 s), once per visit; a tap skips it. When it ends, is skipped, or REDUCED MOTION or the phone's Remove animations
  is on, the box shows a still strip of all eight. No boss is shown in colour and nothing of the ending.
  Families: no timer, no urgency, no reward for buying, and no words that tell a child to buy.
  A purchase closes it with a "Thank you! Full Flight is unlocked." toast, onto the furthest playable world when the map it came from has nothing open yet (#196). Notes about one try (a cancel) stay on that paywall visit and never show in Settings; a dropped pending payment says so (#213).
  The grown-up check (`ui/ParentGate`, #109, LAUNCH.md decision 5; before the panel since #32): a two-digit sum or a times-table
  question (4 × 4 to 9 × 9), answered by typing the number on a keypad (no answer choices, so random taps pass
  about 1 time in 100); every try gets a new question, but a question left with BACK (or by going to the
  background, or killing the app: it is kept with the misses) is asked again until it is answered, so a child can't reroll until an easy one comes up (#263;
  BACK is not a miss, so a grown-up who leaves by mistake isn't locked out); 3 misses in a row grey the keypad
  for 30 seconds; no timer while answering. Only the right answer opens the panel with the price and BUY. Going to the background closes the check.
  (Both waits count game-loop ticks, so the game-speed assist stretches them a little: at 70% the 30 s wait is about 43 s. They only get stricter.)
  RESET PROGRESS uses the same check (#180), says PROGRESS ERASED on its row after, and re-arms the tutorial (#201).
  The shop's TAP AGAIN TO BUY / UPGRADE confirm counts only half a second after the first tap, so a double tap
  only asks (#159).
- **Billing:** `billing/Store` with `PlayStore` (Play Billing 8) in release and `FakeStore` in
  debug builds (`src/debug` / `src/release` pick it). `billing/FullFlight` is the entitlement:
  stored in `full_flight.xml` (excluded from backup and device transfer), trusted offline,
  re-checked on every resume, cleared on refund or revoke (after `MISSES_TO_CLEAR` = 3 empty
  answers in a row, at most one counted per 12 hours by a saved time, so a clear spans a day:
  re-made activities and quick relaunches never add up, #22), purchases acknowledged, pending ones
  unlock nothing until paid. Settings → Data has the Full Flight line and RESTORE PURCHASE. An unlock the checks clear is remembered (`lapsed` in `full_flight.xml`): a toast says so in that session, and later sessions keep "The extra worlds weren't found on this Google account." on the paywall and in Settings next to RESTORE (#218; it names the worlds, not the product, since Settings shows it before any grown-up check, #32).
- **Debug builds:** everything open by default; Settings → Debug switches the fake store
  (unlock-all off, purchase completes / stays pending / is cancelled, settle, refund, offline).

## Platform screens (Launch 1.0, launch/06)

- **Safe area (#135):** the game draws edge to edge, into display cutouts too
  (`LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`). The backdrop, the world and the ending's panels fill
  the screen. Everything the player reads or taps (menu buttons and text, the pause button, the
  HUD, the practice badge, tutorial prompts) sits inside the safe area: the display cutout plus the
  system bars, the bars counted even while hidden (`getInsetsIgnoringVisibility`), so nothing jumps
  when they are swiped in. `ui/SafeArea` holds the insets; `Menu.layout(w, h)` lays a screen out in
  the safe rectangle and `Menu.buttons(w, h)` gives the same buttons in screen pixels (taps and
  tests use it). Units (`u = h/100`) are of the safe height.
- **Back (#134):** on Android 13+ the back callback is registered only off the title. On the
  title the system handles back (the back-to-home preview; the task is kept). Android 8-12 use
  `onBackPressed`.
- **Tablets (#136):** `android:appCategory="game"` keeps the landscape lock on Android 16 large
  screens; `checkReleasePermissions` fails a release whose merged manifest lacks it. A portrait
  surface pauses a run. Layout tests run at 1280x800, 2560x1600 and 2208x1840 too. On near-square
  screens the title and PLAY/ENDLESS/ZEN narrow to keep 3u from the side columns (`ui/TitleLayout`).
- **Menu sun (#226):** on the menus the sun or moon stays at least 44u left of the safe area's right
  edge (`ui/MenuSky`), clear of SETTINGS on 16:10 and 4:3.
- **HUD size (#195):** the HUD is at least 2.25 dp a HUD unit, so a heart is at least 27 dp (about
  4.3 mm; it was 2.9 mm on a 420 dpi phone). Tablets already draw it larger and are unchanged. The
  messages in the middle of the screen keep the world's scale.
- **Look-ahead on wide and narrow screens (#187, decided overnight, conservative):** the view
  stays 15 tiles high on every screen, so a 16:10 tablet sees about 18 tiles ahead of the bird and a
  20:9 phone about 28: a tablet has less warning (2.3 s against 3.5 s at run speed). Kept as it is
  for launch: the backdrops are painted for a 15-row screen, and boss arenas and the HUD corner
  (`Config.HUD_CORNER_W`) assume it. Difficulty is tuned on 16:9, between the two. Revisit with a
  width-based camera after launch if testers on tablets find it too hard.

## Accessibility (Launch 1.0, launch/17)
- **Colour (#145):** anything that matters in play or in the menus is told apart by shape,
  outline or an icon too, never by colour alone. A selected tab or card has a thick pale edge (and
  a card a tick); a greyed button a dashed edge (and a lockable one a lock); an earned badge a tick
  (bottom left, where the lock was; its reward line says DONE too where that clears the tick, #192) and never a LOCKED strip,
  one to earn a lock; a price the wallet can't pay a lock instead of a coin; an earned event hat a
  tick. The giant UFO's two tells change its silhouette (the hatch drops open, the eye grows), not
  just a few pixels' colour. Enemies keep their own shapes; on a bright band the ground critters'
  dark coat (#99) is as bright as 3:1 against the band allows (#206, `art/CritterCoat.kt`), so a
  cannon keeps its barrel and face instead of a black box. Checked with deuteranopia,
  protanopia and tritanopia simulation (Machado et al. 2009) over render-test frames.
- **Menu text (#146):** a TEXT SIZE setting (NORMAL 1x, LARGE 1.15x, LARGEST 1.3x; on CONTROLS,
  the tab with room) grows menu body text up to 6 units (titles keep their size) and button labels
  up to 60% of the button's height. The in-play HUD keeps its own size (#195). A first launch takes
  the phone's font size. Every fitted line is at least 3 units (`ui/TextFit.MIN_UNITS`: 32 px,
  12 sp, on a 1080 x 2400 phone); a line that won't fit at that floor wraps onto two lines, then is
  cut with an ellipsis. Settings save version 4.
- **Contrast (#147):** plain menu lines over the backdrop are drawn rimmed (results, daily, remix
  and bonus results, notes, credits thanks, badge text, star captions, the WEARING and PLAYING
  tags); greyed buttons are an opaque dark grey (white on it is over 4.5:1 on any sky). Every menu
  screen's text is measured at every TEXT SIZE (#16, `MenuContrastTest`): 4.5:1, 3:1 for large
  text, at 854 x 480. A card's lines that wrap are laid out as a block by how many lines they take,
  never over each other or off the card; a block too tall for its card shrinks down to the floor.
  A line that wraps takes its rows upward, moving what is above it up (#16, at the pixel font's
  25 px floor on 854 x 480). A bonus hint that would wrap drops the world's name. Where Bold won't
  fit at that floor (#76, `TextLayoutTest` at 854 x 480): the paywall and the credits line take the
  narrower Regular face a unit from each side (the paywall keeps all three fine-print lines, an owner
  decision); the daily card widens to the right, up to 2 units short of PLAY; a stage card is wider
  than tall so its target time fits between its badges (`StageCard.leastWidth`; also on 960 x 540),
  and its name moves down to stay a font pixel under the time; the credits results' buttons rise over
  a three-line credits line; and a locked badge that can't keep a description line beside its LOCKED
  strip puts the strip's lock alone beside the reward instead: every badge keeps its "how to earn it" line.
- **Touch targets (#147):** every enabled menu button takes taps over at least 48 dp each way
  (`ui/TouchTargets`); a tap beside a small button goes to the nearest one, a tap on a button always
  to that button, and a tap on a greyed button still gives its hint. The drawing is unchanged.
  TalkBack is not planned for 1.0 (LAUNCH.md decision 13).
- **Reduced motion (#208):** pickups don't bob and crumbling tiles don't shake (they show still
  cracks). The phone's Remove animations (animator duration scale 0) reduces motion whatever the
  switch says, and the row says "REDUCED MOTION: ON (PHONE SETTING)"; a first launch also saves it on.

## iOS and iPadOS (agreed 2026-12-09)

Byrdman comes to iPhone and iPad as one shared Kotlin engine with thin native shells. Owner
decisions from a grilling session, tracked in #25 (milestone *Byrdman iOS*). Research, reasons and
sources: [research/IOS.md](research/IOS.md) (its decisions table, §2–§6).

Standing constraints, unchanged: a kids' audience, no ads, no analytics, no network of our own,
one-time purchase only.

1. **Renderer:** the engine writes a pre-allocated **draw list** each frame (atlas sprite, rect,
   circle, gradient, line, text). iOS draws it with **Swift + Metal** (shaders compiled at build
   time, sprites batched, our own frame pacing); Android replays it on its existing Canvas.
   Compose Multiplatform / Skia rejected: runtime shader compilation stutters, and Compose owns the
   frame clock (IOS.md §2.2, §3.1; #30, #33).
2. **Text:** one free-licensed bitmap pixel font in the atlas, on both platforms (#31).
3. **iOS language:** Swift for the shell, Metal, StoreKit 2, audio and controllers; one
   Swift→Kotlin call per frame (step, get the draw buffer) (IOS.md §2.1).
4. **Layout:** the Gradle build moves to the repo root: `core/`, `engine/`, `androidApp/` (was
   `:app`), `iosApp/`, `docs/`. Package name, application id and saves unchanged (#27).
5. **Timing:** R1–R3 (#27–#29) now, no behaviour change. R4 (#30) merges only with pixel-identical
   Android screenshots, never in a release week. Android 1.0.1 (#24) ships from main before R1.
6. **iOS CI:** free GitHub-hosted macOS runners (the repo is public). TestFlight uploads from a
   protected `testflight` environment: main only, owner approval; fork PRs never see its secrets.
   No self-hosted runners (IOS.md §6; #34).
7. **App Store:** Kids Category, ages 9–11 (IOS.md §5; #38).
8. **Grown-up check:** comes before any price is shown, and the paywall never opens by itself, on
   both platforms; Android gets it in a normal update. This replaces the once-only paywall after
   the World 2 boss (#32, built 2026-12-10: see Monetization, "As built").
9. **Price:** as on Android (Monetization above): Worlds 1–2, 3-1 and seasonal events free; $4.99
   one-time Full Flight; Supporter Pack off; Apple Small Business Program (#35).
10. **Device:** the owner has an iPhone (iOS 26) and joins the Apple Developer Program ($99/yr) at
    the first TestFlight batch (#34).
11. **OSS hygiene:** SECURITY.md, Code of Conduct, issue and PR templates, a sign-off check,
    topics, badge, stale notes refreshed (#26).
12. **Old repo name:** reworded in the two skill files; history left alone (#26).
13. **Order:** #2 → Dependabot (Kotlin 2.5.0) → #26 → R1 → R2 → R3 → R4 → iOS batches (#33–#38).
14. **iPad windows:** resizable (iPadOS 26 deprecates `UIRequiresFullScreen`, Apple TN3192).
    4:3 to 21:9 fills natively, the view 15 tiles high as on Android (Platform screens, #136,
    #187); taller windows show the 4:3 game with themed bars; a minimum window size; pause on
    focus loss; a resize re-lays out mid-run (IOS.md §4.3; #33).
15. **Controllers:** GameController pads and hardware keyboards feed the same shared key routing
    as Android; touch buttons hide while a controller is in use; a trackpad click is a tap (#37).
16. **iPhone + iPad:** one universal app; Full Flight bought on one unlocks the other. Saves stay
    per device; iCloud sync is parked (#39).
17. **iPad testing:** iPad simulators in CI for layout, screenshots and frame times, plus iPad
    owners in the external TestFlight test. No iOS release until at least one tester has played
    on a real iPad (#33, #38).

**Sound and haptics on iOS (#36, built 2026-12-11):** the engine chooses, the shell plays. The
shared `GameHost` queues each tick's effects (`SoundMap.sfxFor`'s rules), a menu tap's click, the
tick's strongest buzz (`HapticMap`, now in `:engine`, only while VIBRATION is on) and the screen's
music, as Android's GameView does; the app plays them after each frame. iOS can't decode Ogg
Vorbis, so `iosApp/scripts/convert-audio.sh` makes CAF files from the Ogg files at build time
(generated, never committed; the Ogg files stay the source): the music loops as **AAC in CAF**
(96 kbit/s, about 13 MB; Apple Lossless was tried first and came to 124 MB, so the owner chose AAC
on 2026-12-11), the effects as 16-bit PCM. AAC's encoder priming and padding are recorded in the
CAF's packet table and `AVAudioFile` leaves them out when decoding, so a decoded track is exactly
the Ogg's samples in length and starts on its first sample: the loop point stays gapless (#158).
`AudioTests` checks the length, the edges and the rendered loop. Effects are preloaded on a pool of `AVAudioEngine` player nodes; each track streams
from its file in 16,384-frame chunks kept about 2 s ahead of playback, wrapping to frame 0 at the
end (gapless), and crossfades over 0.6 s as on Android. The
audio session is `.ambient` (the silent switch mutes the game, other apps' audio keeps playing); an
interruption pauses the run and the sound comes back after it. Buzzes are
`UIImpactFeedbackGenerator` impacts (light, medium, heavy), prepared ahead.

**Engine rules (R2–R4):** the frame path allocates nothing (Kotlin/Native's GC is a concurrent
mark-and-sweep); fingerprint, stamp and save text stay byte-identical on JVM and Native; the
golden-hash tests run on the iOS simulator to catch `sin`/`cos` drift (IOS.md §3).

**Determinism across platforms (R2, #28; [research/KN-MATH.md](research/KN-MATH.md)):** `:core`
is Kotlin Multiplatform (jvm, iosArm64, iosSimulatorArm64). The sim takes `sin`, `cos` and `atan2`
only from `DetMath` (fdlibm, equal to `StrictMath`), never `kotlin.math` (`NoPlatformMathTest`),
and prints Floats only through `Float.text` (the platform's `Float.toString` on the JVM and Android;
`FloatText`, the same rules, on iOS). The
level text is compiled into Kotlin at build time (`generateLevelText`): one code path, no resource
loading on iOS. These changed no fingerprint, golden hash, target time or saved stamp.
