# v4 feature research (2026-11-27)

This is the web research behind the v4 roadmap, issues #34–#50. The owner chose all four new
worlds (Desert, Volcano, Sky castle, Night city), its own look for every stage (time of day,
weather, backdrop and a gimmick), and all eight features below. See `../DESIGN.md` (v4) and
`../ROADMAP.md`.

**Caveat:** few 2024–2026 reviews of these specific games exist. Most sources date from 2011
(Tiny Wings) to 2018. The only recent ones are 2025–2026 Subway Surfers pieces. No GDC talks or
Play chart data turned up for these features, and Geometry Dash search results were mostly spam,
so only its wiki is cited.

**Already in the game before v4, so left off the list:** mid-stage checkpoints, and the coin
magnet (batch 30 reworks it alongside the new power-ups).

## Features, best value for effort first

| # | Feature | Why players value it | Effort | Risk | Batch |
|---|---|---|---|---|---|
| 1 | **Hidden collectibles in tiers.** 5 feathers per stage; collecting all of them unlocks a harder set on different routes. | Super Mario Run's main reason to replay. Reviewers call the later sets "dastardly" and say they force you to "deeply analyze" a level. [mariowiki](https://www.mariowiki.com/Color_coin), [Pocket Gamer](https://www.pocketgamer.com/super-mario-run/how-to-unlock-bonus-levels-in-super-mario-run-with-pink-purple-and-black-coins/) | S–M, mostly level data | Players who don't enjoy hunting for coins tire of it | 27 (#42) |
| 2 | **Practice mode.** Restart from any point you choose; it never counts toward progress. | Geometry Dash's practice mode lets players drill hard sections. [GD wiki](https://geometry-dash.fandom.com/wiki/Practice_Mode) | S–M; a deterministic game makes snapshots easy | Low | 29 (#44) |
| 3 | **Power-ups during a run:** magnet, shield and a short "mega" mode. | Mega Jump's short-lived pickups can be upgraded with coins. [GameRevolution](https://www.gamerevolution.com/guides/62814-mega-jump-2-available-power-ups) | M | Inflated scores; keep them out of Iron and the daily | 30 (#45) |
| 4 | **Ride or transform sections:** glider, mine cart, snowboard. | Vehicles in Jetpack Joyride work as pacing breaks that feel "fun and empowering". [Adrian Crook](https://adriancrook.com/?p=4709) | M–L; each needs its own physics | Scope creep | 31 (#46) |
| 5 | **Birds with different abilities.** | Characters in Alto's Odyssey and Mega Jump play differently. [MacStories](https://www.macstories.net/reviews/altos-odyssey-review-desert-tranquility/), [Gamezebo](https://www.gamezebo.com/reviews/mega-jump-2-review/) | M | Fairness on ranked runs; use the standard bird or separate records | 32 (#47) |
| 6 | **Secret bonus stages** unlocked by keys or collectibles. | Dadish's keys; Super Mario Run opens bonus levels when you finish coin sets. [Pocket Gamer](https://www.pocketgamer.com/dadish-3/review) | M | New content to build | 28 (#43) |
| 7 | **Remix mode:** short stage pieces stitched together from a seed. | Super Mario Run's Remix 10 offers "the shortest courses you'll ever play". [App Store](https://apps.apple.com/app/1145275343) | M, using existing chunks | Joins between pieces can feel uneven | 33 (#48) |
| 8 | **Seasonal events** built into the app and switched on by date. | Subway Surfers' World Tour is its main engagement tool. [Global Games Forum](https://www.globalgamesforum.com/news/keeping-the-world-running-how-liveops-fuel-over-a-decade-of-subway-surfers) | M | All art ships in the app; players can change the device clock | 34 (#49) |
| — | Equippable perks (+10% coins and similar) | Jetpack Joyride's gadgets. [Wikipedia](https://en.wikipedia.org/wiki/Jetpack_Joyride) | M | Feels pay-to-win; little to chase once owned | not chosen |

## Making each world and stage look and feel distinct

1. **One signature mechanic per world.** Leo's Fortune adds a new mechanic in each world, such as water that changes jump height and wind that pushes you. [AppSpy](https://www.appspy.com/review/8464/leos-fortune), [Pocket Gamer](https://www.pocketgamer.com/leos-fortune/review/). This became batch 22, gimmicks (#37), and the world mechanics in batches 23–26.
2. **Scenery the player can use.** Alto's Odyssey has bounce balloons, tornado updrafts and water you can ride. [MacStories](https://www.macstories.net/reviews/altos-odyssey-review-desert-tranquility/)
3. **Time of day changing across a world.** Alto shifts its palette with the day and night, though players found the hero hard to see at night, so keep the bird's outline bright. Tiny Wings uses nightfall as its threat. [AppleInsider](https://appleinsider.com/articles/18/02/27/review-altos-odyssey-for-ios-heads-down-the-mountain-as-an-excellent-sequel-to-altos-adventure), [GameSpot](https://www.gamespot.com/games/tiny-wings/reviews/). This became batch 20 (#35), with a rim of light around the bird after dark.
4. **Weather as a light overlay.** Alto added sandstorms and rain, but one reviewer found they sometimes muddied the view, so keep particles light. [TechCrunch](https://techcrunch.com/2018/02/12/altos-adventure-sequel-altos-odyssey-launches-on-ios-on-february-22/). This became batch 20 (#35); the weather is drawn behind the hazards.
5. **Deeper parallax:** 4–5 background layers, far fog, and a brighter band where the player runs. [Unbound on the Unreal forums](https://forums.unrealengine.com/t/unbound/85195/40). This became batch 21 (#36).
6. **Small daily changes to the scenery.** Tiny Wings' islands change pattern every day, "so you'll never lose interest". [Ducksters](https://ducksters.com/games/tiny_wings.php)

Across all the reviews, players most reward good level design and tight controls. That favours
the hidden collectibles, practice and the world mechanics over extra systems around the game.
[Destructoid](https://www.destructoid.com/?p=204539)
