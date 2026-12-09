# Byrdman

An Android side-scroller. Byrdman, a round bird in a red scarf who can't quite fly,
runs on his own through tile-built levels. You jump and double jump over spikes, pits
and walls, slide under low ceilings, and throw seeds to crumble breakable walls. On the way
there are springs, speed strips, updrafts, moving and crumbling platforms, saws, crushers,
swinging maces and falling rocks. Flyers, hoverers, divers, acorn-rolling squirrels and
cannons get in the way. Seeds defeat all of them except the armoured cannon, and every one can
be dodged without seeds too. Power-ups: shield, coin magnet, rapid fire, extra heart. You also
collect coins and the three hidden big coins in each stage.

- **Tap** to jump. **Hold** to jump higher. **Tap again in the air** to double jump.
- **Swipe down** to slide (in the air it's a fast-fall). **Swipe right** to throw a seed.
- **3 hearts.** Spikes cost a heart, then you blink and can't be hit for a moment. Pits,
  or losing every heart, send you back to the last checkpoint flag.
- **Stages** end at a finish flag, with up to 3 stars: one for finishing, one for all 3
  big coins, one for losing no hearts.
- **Eight worlds**, Buttercup Meadows (1-1 to 1-4), Whispering Woods (2-1 to 2-4), Snowy Peaks (3-1 to 3-4), Desert
  Canyon (4-1 to 4-4), Mount Magma (5-1 to 5-4), Sky Castle (6-1 to 6-4), Night City (7-1 to 7-4) and Bubble Reef (8-1 to 8-4), each stage about 60-90 s with two checkpoints and
  3 big coins, and a boss stage each: the giant crow (1-5), the great horned owl (2-5), the snow
  hawk (3-5), the vulture (4-5), the phoenix (5-5), the Thunder Hawk (6-5), the giant bat (7-5) and the giant hermit crab (8-5). A boss keeps ahead of you shooting and
  swooping; only seeds hurt it, and the gate before the finish opens once it is beaten. Snowy
  Peaks packs the old hazards tighter, with a hawk with 10 hits and a third volley. The desert
  adds quicksand (it slows you, lowers your jump and swallows you if you stay on it), cacti,
  scorpions, rolling tumbleweeds and sandstorm gusts, and a vulture with 12 hits that drops bones
  to hop. The volcano adds lava (a fall into it burns you up), rising lava to climb away from,
  fire spouts that sputter before they flame, crumbling basalt over lava and swooping fire bats,
  and a phoenix with 14 hits that throws fireballs which arc down ahead and burn on the ground.
  The sky castle adds bouncy clouds that throw you up, castle ramparts, lightning that glows a
  warning before it strikes, and gusts over long falls into the clouds, and the Thunder Hawk with
  16 hits that marks spots ahead and strikes them with lightning.
  World 7, the Night City (7-1 to 7-5): rooftops with gaps between them, chimneys
  to hop (some puff hot soot on a beat, after a wisp of warning), pigeons that strut, flap and
  flutter up over your head, neon signs drifting round slow ovals to ride over the wide gaps, and
  dark stretches lit by street lamps. Its boss, the giant bat (7-5, 16 hits), dives twice a beat
  and screeches sonic rings to slide under or hop. It opens after the boss of the world before it.
  World 8, Bubble Reef (8-1 to 8-5): swim sections where a tap swims up
  and you sink slowly (no air to run out of), currents, air bubbles that lift you, jellyfish
  that pulse up and pufferfish that puff up after a wobble, and coral heads and tide pools on the
  sand. Its boss, the giant hermit crab (8-5, 17 hits), is fought on foot: it raises a claw before
  each snap (low: hop; high: slide), blows slow bubbles and tosses coral to hop.
  World 9, Moonbeam Craters (9-1 to 9-5): low gravity everywhere, so jumps are long
  and floaty, fuel cans that fire a jet burst up, meteor showers that fall with a shadow growing
  under each first, robot rovers, and craters, under a black sky with the Earth in it. Its boss,
  the giant UFO (9-5, 18 hits), rings a spot with light and then drags you back in its tractor
  beam, glows its hatch before dropping probes to hop, and its eye before a slow ray at head
  height.
  World 10, the Clockwork Tower (10-1 to 10-5), is the last world: up the great clock tower from
  sunset to the stopped hour, with conveyor belts, turning gears and swinging pendulums to ride,
  time-slow bells to seed (every hazard runs at half speed a while; never needed), cuckoos that pop
  out at head height, wind-up beetles, steam pistons and toy-soldier drummers. Its boss, the Mecha
  Crow King (10-5, 26 hits in three phases), throws the old bosses' attacks, then his own gears,
  staggering between phases; the phase you reach is a checkpoint, and beating him rolls the credits.
- **Endless** never ends and keeps speeding up. Dying ends the run.
- **Daily challenge** (DAILY on the title, bottom left; it opens once the tutorial is done, since
  the course uses every move, and stays open after that even if the tutorial is replayed). One course a day, built from the phone's calendar date: the date's
  digits (20261126) go through a fixed 64-bit mix (`Daily.seed`), so every phone gets the same
  course on the same day, and `:core` only ever sees the seed. The course is `start`, 24 Endless
  chunks (easier ones first, never the same one twice in a row), a checkpoint every 8 and a
  finish flag: about a minute. It plays like a stage (hearts, respawn at the checkpoint, so it can
  always be finished) but speeds up and scores like Endless (coins, big coins, critters,
  distance), less 200 per death. The first finish of each day pays a reward into the wallet: 50
  coins, plus 10 for each day of the streak before it, up to 100 from day 6. The streak counts
  days finished in a row; a missed day starts it again (the longest is kept too). Replaying the
  same day keeps the better score but pays nothing more: a date pays at most once (the last 400
  paid dates are saved), so setting the phone's date back to one never pays it again, and a jump
  forward of more than a day starts the streak again at the base 50. A wrong clock never locks
  you out: a date a day behind the last one played can still be played for its best (no reward,
  the streak untouched), and a last day further ahead than that is taken as a wrong clock and
  forgotten, so the real date counts again. What an offline game can't stop: stepping the date
  forward one day at a time and finishing a whole run each time pays like real days (one run per
  date, never twice for the same date). A run that goes past midnight counts for
  the day it started on. An assisted run (extra hearts or a slower game) pays the reward and keeps
  the streak but sets no best, as in Endless; a demo run (the autopilot) records and pays nothing. The run's own coins bank once at the finish, like a
  stage (quitting part way keeps none), and it counts for stats and missions like an Endless run
  (not as a stage cleared), plus its own "Daily challenges" stat. The title's daily card shows
  today's date, today's best, the streak and the reward waiting (or claimed); the results screen
  shows the score, the day's best, the reward and the streak. Saved with the progress (save
  format v4: `d.last`, `d.streak`, `d.top`, `d.bday`, `d.best`, `d.paid`; older saves load with no daily
  played, damaged values read as none) and "reset progress" erases it. The pure logic is
  `ui/DailyRecord.kt` and `ui/DailyLayout.kt`; the course is `Content.dailyChunks` and
  `Game.daily(seed)`.
- **Iron stages and time stars** (batch 16): once a stage has 3 stars, an IRON button opens
  under its map card, with the stage's target time under it. Iron is the same stage with one
  heart: heart pickups are left alone, the extra-hearts assist is ignored, and a death ends the
  run ("IRON RUN OVER"; a tap starts the stage again from the very start, no checkpoints). An
  unassisted Iron clear earns the stage's Iron badge (a steel shield in the card's top-left
  corner); a slowed game (game speed below 100%) makes the run assisted, so it earns no badge.
  The target time is the autopilot's finishing time plus 10%, rounded up to a whole second
  (`core/TargetTimes.kt`, a table `TargetTimesTest` regenerates and keeps in sync); an
  unassisted clear (Iron or not) within it, once the stage has 3 stars (that run's own third
  star counts), earns a time star (a clock in the card's top-right corner). Both are saved
  (save format v5: `iron=1-1,2-3;time=1-1`; older saves load with none, a badge on a stage
  without 3 stars is dropped, reset clears them). Two achievements go at the end of the list:
  Iron Will (any Iron clear) and Speedster (10 time stars).
- **Zen** (ZEN on the title, beside ENDLESS; it opens with Endless): an Endless level where hits
  do no damage (Byrdman just blinks), the speed stays at the start speed, there is no score, and
  a fall or being pinned puts you back on firm ground just behind where it happened (the last
  spot with 3 tiles of ground ahead), so it never ends. The HUD shows only seeds and "ZEN". Zen
  earns nothing: no coins, stats, missions, achievements or Endless best. Leave from the pause
  menu. Replays keep both variants (`byrdman2:iron:1-1:...`, `byrdman2:zen:42:...`). Iron and
  Zen runs record no ghost and show none.
- **Ghosts:** a see-through bird replays your best run on each stage and on each day's daily.
  Every stage and daily run is recorded (one input per tick, `core.Recorder`). When it reaches
  the finish **unassisted** (no extra hearts, full speed, not the autopilot) with a better
  **score** than the saved ghost (a tie on score: the faster time), its replay becomes the
  ghost. Next time, a second `Game` built the same way steps the ghost's inputs in lockstep
  with yours: it waits while you wait for your first tap and starts on the same tick you do,
  then keeps its own timeline (it doesn't wait while you respawn) and vanishes when it finishes.
  It is drawn behind you as a pale, see-through classic bird (whatever you wear), and has no
  collisions, effects, sounds, haptics or goals. Since the sim is deterministic it plays back
  exactly (tests check the fingerprint). SHOW MY BEST RUN: ON/OFF (the ghost) is on the FEEL tab of Settings and the remix screen; OFF
  stops the ghost at once and builds none for later runs (ON again: from the next run).
  Ghosts are small files of their own, out of the one-line progress save:
  `filesDir/ghosts/<stage>.txt` and `ghosts/daily-yyyymmdd.txt` (the 3 most recently *saved*
  days kept, never the one just written, so a wrong clock can't push today out), each
  `ghost2;score=..;ticks=..;end=<hash>` then the `byrdman2:` replay. `end` is the content stamp:
  a hash of the game's state at the finish. On load the ghost is replayed and must reach the
  same score, time and end state, so a ghost recorded before a stage, the daily course or the
  physics changed is dropped. All ghost disk work (and that replay) runs on one background
  thread (`GhostKeeper`), never on the game or UI thread: a ghost is attached when it arrives,
  caught up into lockstep if you already started (skipped for that run if more than 2 s late).
  Files over 64 KB, runs over 30 minutes (checked before expanding the run-length text),
  damaged files, and ghosts saved under another stage's or day's name are removed; a read that
  merely fails (IOException) leaves the file. They are in Auto Backup (`res/xml/*backup*`
  rules); "reset progress" deletes them all. The logic is `ui/Ghosts.kt` (`Ghost`,
  `GhostStore`, `GhostKeeper`, `GhostRun`).
- A runner can't stand still: pinned against a wall for 3 s counts as a death. In a stage you
  respawn at the checkpoint with your seeds topped up.
- **Screens:** title, world map (stars per stage, locks), pause (button or back), results.
  Stars, unlocks and the Endless best are saved on the phone. A stage opens when the one before
  it is finished; Endless opens after World 1.
- **Sound:** chiptune music for the menus, each world, the bosses and Endless, crossfading as
  you go, and a sound for every jump, coin, hit, power-up and boss moment (see [Audio](#audio)).
- **Settings** (title screen, or the pause menu) are split into tabs. Audio: music and effects
  each on/off with their own volume; sound follows the media volume, and "quiet on silent" (off by
  default) is an opt-in switch that also mutes the game while the phone is on silent or vibrate. Feel: screen shake.
  Controls: swipe *left* to throw (left-handed) and swipe sensitivity. Data: replay the tutorial, reset progress,
  which asks a grown-up (the keypad check) first and starts over like a first launch. Settings and progress are saved in a versioned
  format, and Android's backup carries them to a reinstall or a new phone.
- **Feel and assist** (Settings): vibration on hits, deaths and boss moments; screen shake;
  reduced motion (a still background, fewer particles, no blinking: a player who can't be hit is
  drawn faded). Game speed 70/85/100% and up to two extra hearts make a stage easier; an
  assisted clear can't earn the no-damage star, and replays record the assist.
- **Goals** (GOALS on the title): a coin wallet, three missions at a time and 18 achievements,
  plus lifetime stats (jumps, slides, throws, coins, critters, bosses, deaths, stages, distance,
  time played...). A finished stage pays its coins into the wallet (a big coin is worth 5); an
  Endless run pays when it ends, by game over or by quitting it; a stage quit or restarted part
  way pays nothing (its coins still count in the stats and for missions). Assisted runs earn
  coins too, but not the "no assists" missions and badges. Missions come from a fixed pool of 20
  in order (no clock); a finished one pays at once, a toast says so, and the next takes its slot;
  after the last the pool starts again, goals doubling each lap. Some say "in one run" (those
  count from the next run when handed out mid-run). Distance counts new ground only, demo mode
  (the autopilot) earns nothing, and a run on when progress is reset counts for nothing. The results
  screen shows the coins banked and what was completed. All of it is saved with the progress
  (save format v2; v1 saves still load) and "reset progress" erases it too. The pure logic is
  `ui/Goals.kt` (`Goals.record(events, game, progress)` each tick) and `ui/GoalsLayout.kt`.
- **Shop** (SHOP on the title, above the wallet): looks only, nothing in `:core` sees them. Six
  colour skins (Classic free; Robin 250, Bluebird 400, Cardinal 600, Raven 900, Sunbeam 1500
  coins), palette swaps of the pixel-art Byrdman, and five hats drawn in code like him (Cap 100,
  Beanie 200, Party hat 350, Top hat 600, Crown 1000; "No hat" is free). Tabs SKINS / HATS, a
  grid of cards each showing the bird wearing the item with its price or OWNED / ON; tapping a
  card previews it big on the left. BUY needs a second tap (TAP AGAIN TO BUY), counted only half a second after the first, so a double tap only asks (#159; any
  other tap, hit or miss, or the app going to the background forgets it),
  takes the price from the wallet and is greyed (NEED n COINS) when the wallet is short; EQUIP puts on an owned
  item. What is on shows in game, on the title and on the results screen; a hat sits on the head
  in every frame (run, jump, fall, slide) and makes the bird taller upwards, never moving his
  feet. Purchases and what is on are saved with the progress (save format v3: `skins=`, `hats=`,
  `skin=`, `hat=`; older saves load with only the free items). Unknown ids are dropped and an
  unowned item that is "on" falls back to the free one, so a damaged save can't give anything;
  "reset progress" takes everything back to the free ones. The pure logic is `ui/Wardrobe.kt`
  and `ui/ShopLayout.kt`; the art is `art/Cosmetics.kt` and `ByrdmanSprites.dress`.
- **Tutorial:** the first time you play Training 0-1 it guides you. At each new move the game
  stops and a looping hand shows what to do: tap to jump, tap then tap again in the air (double
  jump), hold to jump higher, swipe right (left when left-handed) to throw, swipe down to slide.
  It goes on the moment you do that move; anything else is ignored. A move only counts once the
  game shows it happened (a real double jump, a seed thrown, a jump held about a quarter second);
  otherwise the prompt comes back, and after a death every move not yet done is asked again.
  With reduced motion the hand stands still beside an arrow. SKIP TUTORIAL (up top, beside
  pause, only while a prompt waits) ends it, and so does finishing 0-1; Settings > data >
  REPLAY TUTORIAL turns it on again for the next time you play 0-1. Players who already have
  stars, or settings from before the tutorial, count as done. Until then, a new player's map
  opens on Training with 0-1 marked START HERE. Demo mode (the autopilot) never runs it. The game
  itself never knows: the view just doesn't step it while a prompt waits, so replays and
  determinism are untouched.
- Forgiving controls: *coyote time* (you can still jump a few frames after running off a
  ledge) and a *jump buffer* (a press just before landing jumps on touchdown).

The plans (v2: worlds, enemies, art, screens; v3: settings, audio, tutorial, features) are in [DESIGN.md](DESIGN.md) and
[ROADMAP.md](ROADMAP.md).

## Layout

| Path | What |
|---|---|
| `core/` | The whole game in plain Kotlin with no Android: rules, physics, levels, autopilot, replays |
| `core/src/main/resources/levels/` | Level text: the chunk library and the stage list ([format](core/src/main/resources/levels/README.md)) |
| `app/` | The Android app: a `SurfaceView` that runs `core` at 60 ticks/s, draws it and turns touches into inputs |

## Playing the game in code

`Game` has no clock and no screen. You call `step(Input)` once per tick and read the state:

```kotlin
val game = Game.stage("0-1")                 // or Game.endless(seed = 42)
game.step(Input.JUMP)                        // the first press starts the run
repeat(120) { game.step(Input.NONE) }        // two seconds of running
game.step(Input.SLIDE); game.step(Input.THROW)
println("${game.phase} ${game.hearts} ${game.score}")
println(AsciiRenderer.render(game))          // see it as text
```

- **Deterministic.** The same start and the same inputs always give the same game: a fixed
  timestep, a seeded RNG, and no wall clock.
- **`game.copy()`** clones the game so you can try inputs ahead without touching the real one.
- **`Autopilot`** plays by trying jumps, slides and throws on copies. Tests use it to prove
  every chunk and stage can be cleared. The app uses it for demo mode.
- **`Replay` / `Recorder`** record a run as a short string (`byrdman2:stage:0-1:b1a215b2...`)
  that plays back exactly.
- **`Game.fromRows(...)`** builds a game from a few lines of level text, for exact tests.

From a terminal:

```sh
./gradlew :core:run --args="--stage 0-1 --watch"          # autopilot plays, animated as text
./gradlew :core:run --args="--endless --seed 7"
./gradlew :core:run --args="--daily 20261126"                # that date's daily challenge
./gradlew :core:run --args="--replay byrdman2:stage:0-1:b1a200"
```

## Tests

```sh
./gradlew :core:test :app:testDebugUnitTest   # JVM, about 10 s, no device needed
./gradlew :app:connectedDebugAndroidTest      # on an emulator or a phone
```

- `PhysicsTest`, `ActionsTest`, `HealthAndStageTest`, `ObstaclesTest`, `EnemiesTest`: every rule on hand-made
  levels. They cover jumps, coyote time, the buffer, walls, steps, one-way platforms, ceilings,
  slides, fast-falls, seeds, pickups, hearts, checkpoints, the finish, stars and every obstacle.
  Each timed obstacle is also met at every phase of its cycle.
- `IronZenTest` (core): Iron's one heart (also with extra hearts), a hit ending the run with no
  respawn, a tap restarting the same stage from the start, heart pickups left alone, Iron
  results and an assisted Iron clear; Zen never losing a heart, scoring or ending over three
  minutes of clumsy play, a fall putting you back on firm ground just behind, Zen's steady
  speed; and both variants through `copy()`, `fingerprint()` and replay round trips.
- `TargetTimesTest` (core): the target table matches the autopilot's times (it prints a new
  table when not), the autopilot beats every target, no target is looser than the margin plus a
  second or 30% over the stage's run time, and the time-star rule.
- `IronZenTest` (app, JVM): Iron opening per stage at 3 stars, restart and again keeping Iron,
  the badge and time-star rules, the v5 save round trip, a v4 save, junk and reset, the two new
  achievements, Zen opening with Endless and earning nothing, and the title and every map
  fitting 16:9 and 4:3 (the map's cards narrow on 4:3 so five fit between the arrows).
- `IronZenE2ETest` (device): an old save with 3 stars on 0-1 opens IRON on the map; a one-heart
  run played with real gestures reaches the finish and the badge is in the file on disk and
  after a relaunch; a Zen run from the title takes hits and falls, never loses a heart or ends,
  and earns nothing. `IronZenRenderTest` saves frames of the map's badges, the Zen and Iron
  HUDs, Iron's run-over screen and an Iron clear's results.
- `DailyTest` (core): a date's seed is pinned and differs every day for three years, the course
  depends only on the seed (start, 24 Endless chunks, 2 checkpoints, finish), 60 consecutive dates
  are all finished by the autopilot without a death, the score rules, deaths going back to a
  checkpoint and costing points, an assisted run setting no best, and daily replays and copies.
- `DailyTest` (app, JVM): the best, streak and reward rules (first finish pays, a replay the same
  day doesn't, days in a row grow the reward up to its cap, a missed day starts again, the date
  set backwards pays nothing and changes nothing, assisted runs), the save round trip, old saves,
  damaged values and reset, the DAILY button locked until the tutorial is done, results, again,
  quit and back, a run past midnight, a whole daily played through `Goals` (its coins bank once,
  stats count it, not as a stage), and the button and card fitting 16:9 and 4:3 without overlaps.
- `DailyE2ETest` (device): with the date set by the test (`MainActivity.clock`), opens DAILY with
  a real tap, plays the daily to its finish with real gestures, checks the reward banked once and
  saved to the prefs file on disk, plays it again (no second reward, the best kept), and that the
  best and streak are the same after closing and reopening. `DailyRenderTest` saves frames of the
  daily card (locked, reward waiting, claimed) and the daily results at 16:9 and 4:3, and the
  daily in play.
- `GhostsTest` (app, JVM): a finished run saves, loads back and replays to the same fingerprint;
  a ghost stepped in lockstep with a player who starts late (and then dies) ends identical to
  the original; the best-run rule (score, then time; ties and assisted runs never replace);
  daily ghosts keyed by date with the 3 most recently saved kept, future-dated files never
  pushing out the day just saved; a ghost loaded late caught up into lockstep; runs offered
  under the wrong key refused; reset deletes; damaged, oversized, impossibly long (2e9 ticks in
  a tiny file) and stale (content stamp) files dropped; the keeper doing all I/O on its
  executor, in order; the GHOST settings row. `GhostE2ETest` (device): opens 0-2 from
  the menus, plays it to the finish with real gestures (the ghost file is written), plays again
  and checks the ghost is drawn and exactly where a fresh replay of the file is, tick for tick
  with the player; SHOW MY BEST RUN: OFF hides it; reset progress deletes the file. `RenderTest` saves
  `ghost-1-1.png` and checks the ghost is pale and only around its bird.
- `ContentTest`: the level text parses, every chunk can be cleared without a hit, every
  stage can be finished, every pair of Endless chunks can be cleared at top speed, and every big
  coin can be reached. Every world stage (bosses included) is finished by the autopilot
  without a death, has 3 big coins, 2 checkpoints and lasts 60-90 s. Each world is busier than
  the one before.
- `BossTest`: waking, the chase, the shots and the swoop, seeds as the only weapon, the flash
  after a hit, the gate, a reset after a death, and copies mid-fight. Each boss is tougher than
  the one before, and every arena holds enough seeds.
- `DeterminismTest`: same inputs give the same game, copies and replays match, and bad
  replays are rejected.
- `EndToEndTest`: the autopilot plays 3 minutes of Endless on 60 seeds without a hit and
  finishes the training stage flawless, and its replay reproduces the run exactly.
- `SoundMapTest`, `AudioAssetsTest` (app, JVM): every game event has its sound (or is silent on
  purpose) and every sound is a file in the assets; the right music for each screen, world, boss
  and Endless; volume rules (off, volume steps, silent mode); every audio file is a real Ogg
  Vorbis stream, credited, and all of it fits the 12 MB budget.
- `GoalsTest`, `GoalsScreenTest` (app, JVM): stats counted from events (and from a whole stage
  played by the autopilot), missions progressing, paying and rotating (never twice at once, harder
  on the second lap), one-run and no-assist missions, Endless banking once, a stage quit paying
  nothing, achievements unlocking once (crow, owl and hawk from real boss stages), the save round trip,
  old saves, damaged values, reset, and the Goals screen fitting 16:9 and 4:3 without overlaps.
- `GoalsE2ETest` (device): from a version-1 save, opens GOALS with real taps, plays 0-2 with real
  gestures, checks stats, wallet and missions moved, that they reach the prefs file on disk and
  are the same after closing and reopening. `GoalsRenderTest` saves frames of every Goals tab, the
  title wallet and the results screen at 16:9 and 4:3.
- `ShopTest`, `CosmeticsTest` (app, JVM): prices (only the first of each shelf free, hats
  cheaper), buying takes the price once and only with enough coins, a made-up item or price
  can't be bought, only owned items can be put on, BUY and reset ask for a second tap (and
  forget it on any other tap, a missed one too, and in the background), the save round trip, old
  saves, damaged saves, reset, the title with SETTINGS, GOALS and SHOP and both shop tabs fitting
  16:9 and 4:3 without overlaps; every skin and hat builds every frame with the body and feet
  unchanged (a hat that sticks out at a side widens the frame evenly), and every hat pixel is
  exactly where it belongs: the band on the row above the eyes, centred on the head, in every frame.
- `ShopE2ETest` (device): from a version-2 save with 1000 coins, opens SHOP with real taps, buys
  Bluebird and the party hat (each confirmed by a second tap), puts them on, checks a BUY asked
  for and then backgrounded is forgotten, starts a stage and checks, pixel by pixel in the bird's
  own area of the view's frame, the body in bluebird colours and the hat exactly on his head; then
  that they are in the prefs file on disk and still owned and on after closing and reopening.
  `ShopRenderTest` saves frames of both shop tabs, buying, the title and results in an outfit at
  16:9 and 4:3, and the bird in a stage in every hat and every skin, and every hat while jumping
  and sliding: every bird and hat pixel at its spot, his feet and centre, and (with the hat
  against without) nothing changed outside the hat's place over his head.
- `TutorialTest`, `MenuTest` (app, JVM): the tutorial's stops all sit in 0-1 in order; a learner
  who answers each prompt (after a wrong gesture, which is ignored while nothing moves) sees all
  six and finishes 0-1 flawless, even with one quick tap per jump prompt; a quick tap is not a
  hold; skip; a stop you get past on your own is let go; the left-handed throw prompt; the
  replay-tutorial row, the skip button, and a new player's map opening on Training.
- `TouchInputTest`, `TileArtTest` (app, JVM): taps, holds, swipes and second fingers become the right
  inputs; every tile and enemy has a picture, ground edges pick the right tiles, each world has
  its own look.
- `RenderTest` (device): draws frames of every test stage and Endless into bitmaps and checks them
  (sky on top, enough colours, Byrdman where he stands).
- `GameplayE2ETest` (device): real touches and swipes injected on screen. It covers tap to
  start, death and restart, hold vs tap height, swipe to throw and slide, and the autopilot
  finishing the training stage and playing Endless.
- `TutorialE2ETest` (device): a fresh install, PLAY, the map on Training, 0-1 played with real
  gestures through every prompt (a wrong gesture first, which must not move the game), finished
  without a death, `tutorialDone` written to disk; then replayed from Settings, met again, and
  skipped. A second run does it left-handed (swipe left to throw). `RenderTest` also draws every
  prompt (normal, reduced motion, left-handed) and the map's START HERE.
- `MenuE2ETest` (device): the whole app the way a person uses it. Real taps go from the title to
  the map, then every Training stage is played to the finish with real finger gestures (hold to
  jump, swipe down to slide, swipe right to throw), and the stars are still there after the app
  is closed and reopened. A second run plays all of World 1 the same way, crow boss included,
  checks that Endless unlocks, then plays 20 s of Endless by gestures without a hit. It also
  covers pause, resume, and pausing when you leave the app.
  `GestureDriver` does the playing: a test-side autopilot picks each move, the driver makes it
  as a real touch, and only then does the game take one tick (`GameView.manualTicks`), so the
  clock can't make the test flaky.

Demo mode from adb (debug builds only; release builds ignore the `stage`, `seed` and `autopilot` extras, #157): `adb shell am start -S -n com.jaypetez.byrdman/.MainActivity --es stage 0-1 --ez autopilot true`. The extras are read when the game starts, so `-S` stops a running game first.

## Art

Tiles, items, enemies and backgrounds come from **Kenney's Pixel Platformer** (CC0, licence in
`app/src/main/assets/kenney/License.txt`, www.kenney.nl). Thanks, Kenney! Credits for all the
art and audio are in [CREDITS.md](CREDITS.md). The pack has no bird,
so Byrdman is our own pixel art (`art/ByrdmanSprites.kt`), drawn in the same style. Which picture
goes with what is in `art/TileArt.kt`. Snowy Peaks uses the sheet's snow-capped ground tiles
and the pale sky with bare drifts; the snow hawk is the boss bat, drawn biggest and tinted icy
white. The Desert Canyon uses the borderless sand-topped tiles and the orange sky with dunes and
palms; its scorpion, tumbleweed, cacti, vulture, bones and quicksand are our own pixel art
(`art/DesertSprites.kt`). The Volcano draws the sheet's ground through a colour matrix as dark basalt
under a pale ash crust (`TileArt.BASALT`), with our own lava, fire spouts, fire bats, phoenix and
fireballs (`art/VolcanoSprites.kt`, drawn by `VolcanoPainter`). `RenderTest`, `DesertRenderTest` and
`VolcanoRenderTest` and `SkyRenderTest` (device) draw real frames, check them, and
`VolcanoRenderTest` (device) draw real frames, check them, and
the Night City draws its own slate-and-brick rooftops, chimneys, street lamps, pigeons and giant bat
(`art/NightSprites.kt`) and its neon signs, smoke and sonic rings (`NightPainter`); `NightRenderTest`
(device) checks those too, and
saves them as PNGs under the app's files dir (`frames/`) for a look.

## Audio

CC0 chiptunes and 8-bit effects, all OGG Vorbis under `app/src/main/assets/audio/` (about 5 MB).
Every file, its author and its source is listed in [CREDITS.md](CREDITS.md).

- `audio/SoundMap.kt` decides everything in plain Kotlin: which effect a `GameEvent` plays, which
  track goes with a screen (title track on menus; Meadow, Forest or the boss track in a stage;
  its own track in Endless, silent once the run is over), and the volumes from Settings.
- `audio/AudioPlayer.kt` plays it: effects preloaded into a `SoundPool` (8 streams, game usage),
  music in looping `MediaPlayer`s that crossfade over 0.6 s. It runs on its own thread, so the
  game loop only posts to it. Music pauses with the app and everything is freed when it closes.
- "Quiet on silent" reads the ringer mode: anything but normal (silent or vibrate) mutes both.

## Building

Needs JDK 17+ and the Android SDK (compileSdk 36). Put `sdk.dir=...` in `local.properties`
or set `ANDROID_HOME`. Then run `./gradlew :app:assembleDebug` and the APK is in
`app/build/outputs/apk/debug/`. The project is self-contained, so `android-game/` can move
to its own repo as is.
