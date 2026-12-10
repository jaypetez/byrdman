# Coin economy (polish P4, #88 and #89)

**Decision (owner, 2026-11-28, on #88 and #89):** balance both sides. Bonus stages pay full coins
only on the first clear each day, then a reduced rate; stage rewards and first-clear bonuses go up
so that finishing the game buys roughly 60–70% of the shop. Coin placement stays as it is (polish
P3 is editing the chunks at the same time); only what a coin or a clear pays changes.

**Review of PR #105 (two-model review, coordinator decision):** the 60–70% band is for a *real
player who finishes the game*, not the coin-skipping autopilot: about 60% for one who takes 60% of
the coins, about 70% for one who takes them all, counting each bonus stage's first full pay. The
first tuning (aimed at the autopilot) put real players at 74–85%, so the rewards came down.

## Sources

- The balance audit in #88 and #89 (`origin/main` @ 6395453): the default `Autopilot` plays every
  stage; coins a minute are a stage's coins (and 5 per big coin) over the autopilot's time.
- `androidApp/src/test/kotlin/com/jaypetez/byrdman/ui/EconomyTest.kt` (this batch): the same calls the
  game makes (`Menu.finishedRun`, then `Goals.record`, as `GameView` does each tick), with the
  autopilot playing. The modelled player keeps the autopilot's rewards (clear rewards, first-clear
  bonuses, missions and badges), swaps its coins for 60% or 100% of every stage's coins and big
  coins (counted from the levels), and adds each bonus stage's first full pay at the same share.

| Measure | Before (main @ 1f51305) | After |
|---|---|---|
| Shop total (birds 3,200, upgrades 3,150, skins 3,650, hats 2,250) | 12,250 | 12,250 (unchanged) |
| Player finishing the game, 60% of the coins (+ bonus first pays) | ~3,800 (31%) | 7,111 (58%) |
| Player finishing the game, every coin (+ bonus first pays) | ~5,500 (45%) | 8,770 (72%) |
| Autopilot first clear (info only: it takes few coins) | 1,966 (16%) | 5,256 (43%) |
| World stage replayed, every coin, coins/min (all worlds) | 64 | 80 |
| Bonus stage replayed the same day, every coin, coins/min | 283–355 (343 for 1-B) | 71–87 |
| Bonus stage, first finish of the day | every coin | every coin |

60% and 100% of the coins can't both land exactly on 60% and 70%: the coins between them are worth
about 14 points of the shop, so the tuning splits the difference (58% and 72%, each 2 points out).

## What changed

- **Clear reward:** every finish of a stage pays 10 + 3 × world coins (Training 10, World 7 31).
- **First-clear bonus:** a stage's first finish also pays 25 + 11 × world (Training 25, World 7 102).
- Both show in the results' coins line ("+N coins (first clear bonus!)"), not as goal lines, so
  missions and badges stay in sight.
- **Bonus pay:** a bonus stage pays every coin on its world's first finish of the day, then 1 coin
  in 4 (rounded down) for the rest of that day. The days paid in full are kept per world (save v12,
  `bd.<world>`) with the daily challenge's clock rules: a date already paid never pays in full
  again (so switching the phone's date between two days earns nothing), and a wrong clock never
  locks the full pay away.

Per world, with every coin (coins + clear rewards, over the autopilot's time):

| World | Coins/min before | After, first clear | After, replayed |
|---|---|---|---|
| Training | 83 | 140 | 99 |
| 1 Meadow | 85 | 123 | 95 |
| 2 Forest | 70 | 117 | 82 |
| 3 Snowy Peaks | 50 | 105 | 64 |
| 4 Desert | 54 | 114 | 68 |
| 5 Volcano | 73 | 149 | 91 |
| 6 Sky castle | 61 | 153 | 83 |
| 7 Night city | 57 | 147 | 78 |

## World 8 (batch 37, #111)

The coral reef is the first world added after this tuning. With its clear rewards (34 a finish, 113
more the first time), its badges (Reef Diver 300, Shell Shocker 160), its stages' coins and 8-B's
first full pay, a finisher earns about 1,400 more coins: 68.5% of the 12,250-coin shop at 60% of
the coins, out of the 60 +- 3 band. Rather than change what anything pays, the shop grew by two
earn-only reef cosmetics, sinks for what the new world pays (owner decision made overnight,
recorded on the PR):

| Measure | Before World 8 | With World 8 and its two items |
|---|---|---|
| Shop total | 12,250 | 14,350 (Coral skin 1,250, Starfish hat 850) |
| Player finishing the game, 60% of the coins (+ bonus first pays) | 7,111 (58%) | 8,480 (59.1%) |
| Player finishing the game, every coin (+ bonus first pays) | 8,770 (72%) | 10,402 (72.5%) |

8-B (Pearl Lagoon) was trimmed to 147 coins (from 177) so it sits with the other bonus stages
(108 to 118, it is longer). The skins and hats shelves hold seven each now, so for everyone they
page (MORE), as they already did once the Supporter Pack was owned. Each later world will need its
own sink the same way, or the band revisited.

## World 9 (batch 38, #112)

The Moon pays like the reef: its clear rewards, its badges (Moonwalker 300, Close Encounter 170),
its stages' coins and 9-B's first full pay. With it, a finisher taking 60% of the coins earned
9,865 coins: 68.7% of the 14,350-coin shop, out of the 60 +- 3 band again. As for World 8, nothing
was changed in what anything pays; the shop grew by two earn-only Moon cosmetics (owner decision
made overnight, recorded on the PR):

| Measure | Before World 9 | With World 9 and its two items |
|---|---|---|
| Shop total | 14,350 | 16,550 (Lunar skin 1,300, Antennae hat 900) |
| Player finishing the game, 60% of the coins (+ bonus first pays) | 8,480 (59.1%) | 9,862 (59.6%) |
| Player finishing the game, every coin (+ bonus first pays) | 10,402 (72.5%) | 12,023 (72.6%) |

9-B (Starlight Crater) pays 57 coins a minute replayed with every coin taken, under the other
bonus stages (70 to 87) and the world stages (84): its coins are laid along the real floaty path,
so a replay takes about as long as its first run. The skins shelf now holds eight (ten with the
Supporter Pack: the Lunar skin is on the second page with them) and the hats eight; both page.

## World 10 (batch 39, #114)

The Clockwork Tower pays like the Moon: its clear rewards, its badges (Clockwork Climber 300, Crow
King Toppled 200), its stages' coins and 10-B's first full pay. With it, a finisher taking 60% of the
coins earns 11,238 coins: 67.9% of the 16,550-coin shop, out of the 60 +- 3 band once more. Nothing
was changed in what anything pays; the shop grew by two earn-only tower cosmetics (owner decision
made overnight, recorded on the PR):

| Measure | Before World 10 | With World 10 and its two items |
|---|---|---|
| Shop total | 16,550 | 18,850 (Brass skin 1,350, Wind-up Key hat 950) |
| Player finishing the game, 60% of the coins (+ bonus first pays) | 9,862 (59.6%) | 11,238 (59.6%) |
| Player finishing the game, every coin (+ bonus first pays) | 12,023 (72.6%) | 13,601 (72.2%) |

10-B (the Clockwork Vault) pays 92.9 coins a minute replayed with every coin taken: the most of the
bonus stages (57 to 87) and a little over the world stages (84.7), since its forward belts carry a
replay through it quickly. Its one-full-pay-a-day rule (`BonusRules`) keeps that in hand. The skins
shelf now holds nine (eleven with the Supporter Pack: the Brass skin is on the second page with them)
and the hats nine; both page.

## Worlds 1 and 2 free (launch 1.0, #130, 2026-12-01)

The owner made World 2 free (Full Flight gates World 3 and up). Nothing in what anything pays
changed; only what a free player can reach. `EconomyTest` ("a free player ... earns a fair start")
plays every free stage once with the autopilot, without Full Flight:

| Measure (autopilot first clears, no Full Flight) | Worlds 0-1 free (before) | Worlds 0-2 free (now) |
|---|---|---|
| Coins in the wallet | 875 | 1,436 (7.6% of the 18,850-coin shop) |

So a free player can now afford a first bird, power-up level or cosmetic or two, and still only a
small part of the earn-only shop; a finisher's numbers (60.1% and 72.8%) are unchanged. The test
fails if World 2 stops adding coins, if a free player can afford nothing, or if they reach a third
of the shop.

## Not done (possible later changes)

- **Pay above the day's best** (from the review): the first bonus run of the day uses up the full
  pay however many coins it took, so a fumbled 12-coin run means 25% for a 120-coin run after it.
  An alternative with the same cap: pay every coin *above the day's best paid run* in full and 25%
  of the rest (saving the day plus the coins paid in full that day), so the day's full pay always
  tops out at the stage's total. Kept out for now: the owner chose "full coins on the first clear
  each day", and the results now say the full pay is used ("Next plays: 1 in 4").
- No coins were added to the stages (#89's first proposal): P3 owns the chunks. Worlds 3 and 4
  still replay at the lowest rates (64–68/min); more coins on their high routes would fix that.
- Prices are unchanged; `BIG_COIN_WORTH` stays 5.
