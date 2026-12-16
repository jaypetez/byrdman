# Copy pass: player-facing words (Launch 1.0, batch 12)

Issues: #153 (copy pass), #168 (feather tiers), #185 (assist losses), #193 (event and card text),
#200 (labels that look like buttons). Sources: the pre-launch polish pass of 2026-12-01 (findings
F18, F19 and F72 on #153; the screenshots on the `polish/screens-2026-12-01` branch) and the code.

## Rules (owner decision on #153, 2026-12-01)
- Plain words a young child can read. No stage codes ("0-1") or jargon ("seed", "tier").
- One word per state: an item is WEARING on its card, on its button and in its preview.
- Stat lines capitalised the same way all along: "Coins 24 • Big coins 1/3 • Hearts lost 0".
- No pressure or money words for coins (Families policy).
- Every line fits its card at full size (#193: the event card's 23 units of text room).

## Decision
The owner was asleep when this batch shipped (the Launch 1.0 overnight run), so the table below
was applied as the conservative, kid-safe choice. The owner approves or changes it on #153.
The shared words live in `androidApp/.../ui/Words.kt`; `CopyPassTest` checks them.

| Where | Before | After |
|---|---|---|
| Shop, worn item: preview / card / button | Wearing it / ON / EQUIPPED | Wearing / WEARING / WEARING |
| Shop, owned item's button | EQUIP | WEAR |
| Birds, chosen bird: preview / card / button | Playing / ON / CHOSEN | Playing / PLAYING / PLAYING |
| Shop pager (#176) | MORE  1 / 2, MORE  2 / 2 | NEXT PAGE  2 / 2, FIRST PAGE  1 / 2 |
| Shop, feather hat: card / button (#168) | TIER 1 FEATHERS / TIER 1 FEATHERS, A WHOLE WORLD | SKY FEATHERS / SKY FEATHERS |
| Mission (#168) | Find every feather of a tier in a stage | Find every feather of one colour in a stage |
| Achievements (#168) | Find every tier 1 / tier 3 feather in a stage | Find every Sky / Violet feather in a stage |
| Achievement (#168) | Find every feather of all 3 tiers in a whole world | Find every Sky, Rose and Violet feather in a whole world |
| Results, stage | Coins 24 • big coins 1/3 • hearts lost 0 • deaths 0 | Coins 24 • Big coins 1/3 • Hearts lost 0 • Retries 0 |
| Results, bonus / daily / remix | … • hearts lost • deaths | … • Hearts lost • Retries (same case rule) |
| Results note, assisted stage (#185) | Assisted: no no-damage, Iron or time star | Assisted: no 3rd star, Iron badge or time star |
| Endless GAME OVER, assisted (#185) | Score 35   Best 29 | Score 35   Best 29 / Assisted: no record |
| Title, under the stars | classic best 1200 | Classic best 1200 |
| Daily card | Best: none yet | No best yet |
| Daily card, paid under a wrong clock (#193) | Coins claimed: play for streak | For streak only |
| World map, Training | World 0 | (no line) |
| World map, under START HERE | (tutorial) | Tutorial |
| World map, under IRON | target 1:16 | Target 1:16 |
| Settings tab | DATA | GAME |
| Settings, audio | QUIET ON SILENT: ON | MUTE WHEN PHONE IS SILENT: ON |
| Settings, feel, and the remix screen's switch | GHOST: ON | SHOW MY BEST RUN: ON (one name for one setting) |
| Settings, assist note (#185, #200) | ASSISTED CLEARS: NO NO-DAMAGE STAR / ASSISTS OFF: ALL STARS POSSIBLE (a button-shaped row) | ASSISTS ON: NO 3RD STAR, IRON BADGE, / TIME STAR, BEST SCORES OR GHOSTS, or ASSISTS OFF: NOTHING IS HELD BACK (plain text; not "every star counts": a time star still needs the standard bird) |
| Settings, replay tutorial once on | TUTORIAL: RUNS NEXT TIME YOU PLAY 0-1 (a dead button) | TUTORIAL ON: GO TO TRAINING (opens Training's map); from a paused run TUTORIAL ON: NEXT TIME IN TRAINING |
| Settings, Full Flight not bought | FULL FLIGHT: NOT BOUGHT, SEE WHAT'S IN IT | FULL FLIGHT: SEE WHAT'S IN IT |
| Remix screen | Short pieces of every world you have opened, stitched from a seed. | A new mix of short pieces from worlds you have opened. (one row at 854x480; narrower, "Short pieces from worlds you have opened.", #142) |
| Remix HUD | REMIX 10 • SEED 248525 | REMIX: 10 PIECES |
| Shop, coin magnet | Reach 4, next 5 tiles | Pulls coins from 4 tiles (next: 5) |
| Shop, Mega | Big and unhurtable | Big, and nothing can hurt you |
| Birds, High Jumper | Hold jump to go higher (true of every bird) | Held jumps go extra high (fits the preview at full size) |
| Title event card (#193) | WINTER HOLIDAYS / Event / Winter holidays is here / in every world | WINTER / Event / It's on now / in all worlds |
| Title event card, missions shown | Reward: Santa hat, Santa hat: yours | Santa hat (yellow, green once earned) |
| Goals > EVENT (#193, #200) | Winter holidays is here! Events come every year: (three mission-shaped cards) | Winter holidays: on now! Events come every year: (one text panel) |

## Not changed here
- Names (worlds, "Thunder Hawk"): the renames batch (#152, #139), below.
- The paywall's own copy: #209.
- The Iron start card line and the target time on the stage card (#153 F18): the start card's
  layout is shared with the input batch; left on #153.

## Renames (Launch 1.0, batch 14: #152, #139)

Owner decisions on #152 and #139 (2026-12-01). Shared text: `Words.WORLD_NAMES` / `Words.worldName`
(`Menu.worldName` reads it); `RenamesTest` pins the table and scans the badges, the stage titles
and the locked-mode hints for the old names.

| Where | Before | After |
|---|---|---|
| World 1 (map title, bonus hint, locked hints, badge text) | Meadow | Buttercup Meadows |
| World 2 | Forest | Whispering Woods |
| World 5 | Volcano | Mount Magma |
| World 8 | Coral Reef | Bubble Reef |
| World 9 | Moon | Moonbeam Craters |
| Paywall world list | Snowy Peaks • Desert Canyon • Volcano • Sky Castle / Night City • Coral Reef • Moon • Clockwork Tower | Snowy Peaks • Desert Canyon • Mount Magma • Sky Castle / Night City • Bubble Reef • Moonbeam Craters • Clockwork Tower |
| World missions (launch batch 13) | Finish 3 Meadow stages, … Finish 2 Moon stages | Finish 3 stages in Buttercup Meadows, … (all ten worlds, the name kept on one line; `RenamesRenderTest` checks each fits its card unshrunk) |
| Stage 6-5 title | The Storm Eagle | The Thunder Hawk |
| Badge `eagle` | Storm Chaser: Beat the Storm Eagle | Storm Chaser: Beat the Thunder Hawk |
| Badge `forest3` | Forest Master: 3 stars on every Forest stage | Woods Master: 3 stars on all of Whispering Woods |
| Badges `meadow3`, `volcano5`, `reef8`, `moon9` | 3 stars on every Meadow / Volcano / Coral Reef / Moon stage | 3 stars on all of (the new name) |
| Every world's 3-star badge | 3 stars on every Snowy Peaks stage | 3 stars on all of Snowy Peaks (the same words for all eleven, so every world name wraps onto its own line at full size, 4:3 cards too; `RenamesRenderTest`) |

Kept: stage titles that are stage names ("Meadow Path", "Forest Edge", "Moon Base"), badge names
that still fit ("Meadow Master", "Reef Diver", "Moonwalker"), "The Snow Hawk" (owner, #139), and
every internal id. "Woods Master" is an overnight choice (the badge said "Forest" for a world no
longer called that); the owner can change it.

### Name check (quick web search, 2026-12-02; not legal advice)
- **Thunder Hawk** [VERIFY]: Capcom's Street Fighter character T. Hawk's full name is "Thunder
  Hawk" (VideoGameGeek lists a "Thunder Hawk" character tied to Super Street Fighter IV). The
  same kind of echo that retired "Storm Eagle" (Mega Man X, LAUNCH.md decision 10). A word mark
  THUNDERHAWK was cancelled in 2007; a Thunderhawk Inc. holds marks outside games. Also in games:
  Games Workshop's Warhammer 40,000 **Thunderhawk** gunship, a long-running model and game-unit
  name (the most prominent gaming use), and Core Design's *Thunderhawk* series (from memory, not
  re-fetched): *Thunderhawk* (1991; Amiga, Atari ST and DOS as *AH-73M Thunderhawk*, later
  Mega-CD) and its sequel *Thunderhawk 2: Firestorm* (1995; PlayStation, Saturn, PC). The owner
  chose to keep it on #139; flagged for the owner's /legal pass (#128). This search was not
  exhaustive: a proper trademark search belongs to that pass.
- **Mount Magma** [VERIFY]: a zone name in Ninja Kiwi's *Bloons 2*. A plain descriptive pair;
  low risk, flagged only.
- **Whispering Woods** [VERIFY]: a forest in Genshin Impact's Mondstadt and a common fantasy
  place name. Descriptive; low risk, flagged only.
- **Buttercup Meadows, Bubble Reef, Moonbeam Craters**: no game or mark found.

Sources: https://videogamegeek.com/videogamecharacter/40112/thunder-hawk ,
https://trademarks.justia.com/735/58/thunderhawk-73558697.html ,
https://trademarkdir.com/owner/thunderhawk-inc , https://www.bloonswiki.com/Mount_Magma_(Bloons_2) ,
https://fables.gg/worlds/teyvat-cpp5h645n38w/areas/0195b4a2-738d-7754-b1e1-1955707de39e ,
and (added after review, not re-fetched) https://en.wikipedia.org/wiki/Thunderhawk_(video_game) ,
https://wh40k.lexicanum.com/wiki/Thunderhawk

## The Full Flight upsell (Launch 1.0, batch 22: #277)

Owner decisions on #277 (2026-12-03): World 3's first stage is a free taste, the Full Flight
screen gets a trailer, and a short glimpse of World 3 comes before the once-only offer. Families
rules: no timer, no urgency, no reward for buying, no words telling a child to buy. Text lives in
`ui/FullFlightRules` and `ui/Upsell`; `FullFlightRulesTest` and `UpsellTest` pin it.

| Where | Before | After |
|---|---|---|
| Paywall: what it holds | Every stage, boss, Iron run and practice in them, plus the ending and remix. | Their stages, bosses, Iron runs and practice, plus the ending and remix. |
| Paywall: what stays free | Worlds 1 and 2, Training, Endless, Zen, the daily and events stay free, and you keep everything you've earned. | Worlds 1 and 2, the first stage of Snowy Peaks, Training, Endless, Zen, the daily and events stay free, and you keep everything you've earned. |
| Glimpse (new), big line | — | SNOWY PEAKS |
| Glimpse (new), small line | — | World 3. Its first stage is free to play. |
| Glimpse (new), button | — | SKIP |
| Trailer (new) | — | No words: scenery and boss silhouettes only (the world names are already listed above it) |
| Play Console product description | Unlocks Worlds 3 to 10, the ending and remix. One-time purchase. | Unlocks the rest of World 3 (its first stage is free), Worlds 4 to 10, the ending and remix. One-time purchase. |
| Store listing, what's free | Training and Worlds 1 and 2 … Worlds 3 to 10, the ending and remix are one one-time purchase | … and so is the first stage of World 3, Snowy Peaks … The rest of World 3, Worlds 4 to 10, the ending and remix are one one-time purchase |

"8 MORE WORLDS" stays: Full Flight still opens World 3 (its other four stages and its boss), and
the free line says plainly which of its stages is free.

### #32: the grown-up check before any price (2026-12-10)

No product name, price or "buy" on any screen a child reaches before the check (Apple Kids
Category 1.3, decided for both platforms). Open (legal review of PR #53, ask-counsel): whether a
child-facing ASK A GROWN-UP beside paid content is a "direct appeal" under UK DMCC Act 2024
Sch 20 para 30 / EU UCPD Annex I pt 28; a door label such as GROWN-UPS is the fallback. Text lives in `ui/FullFlightRules`, `ui/ParentGate`,
`ui/Upsell` and `ui/Menu`; `NoPriceBeforeGateTest` walks every screen and pins it.

| Where | Before | After |
|---|---|---|
| Locked stage card's tag | FULL FLIGHT | ASK A / GROWN-UP (two lines) |
| Badge tag in a locked world | FULL FLIGHT | LOCKED |
| Title's REMIX door strip | FULL FLIGHT | a lock, no words |
| Settings' Full Flight row (not bought) | FULL FLIGHT: SEE WHAT'S IN IT | MORE WORLDS: ASK A GROWN-UP |
| Glimpse, second button | — | ASK A GROWN-UP |
| Grown-up check, Full Flight / Support | Buying Full Flight costs real money. A grown-up can type the answer to go on: | The next part is for grown-ups: it is about purchases. A grown-up can type the answer to go on: |
| Grown-up check, RESTORE PURCHASE (new) | — | This asks the store about past purchases. A grown-up can type the answer to go on: |
| Wrong answer (toast, outside Settings) | That wasn't it. Buying needs a grown-up. (on the paywall) | That wasn't it. That part is for grown-ups. |
| Wrong answer (Settings rows) | — | NOT OPENED: IT NEEDS A GROWN-UP / NOT CHECKED: IT NEEDS A GROWN-UP |
| Lapsed toast | Full Flight wasn't found on this Google account. Bought it? RESTORE is in Settings. | The extra worlds weren't found on this account. A grown-up can RESTORE them in Settings. |
| Lapsed note (Settings › DATA from launch, and the paywall; a restore that finds nothing) | Full Flight wasn't found on this Google account. | The extra worlds weren't found on this Google account. |
| Restore kept an owned unlock despite an empty answer | Full Flight is kept for now. Full Flight wasn't found on this Google account. | The extra worlds are kept for now. The extra worlds weren't found on this Google account. |
| Supporter Pack, the same two (dormant) | Supporter Pack wasn't found... / Supporter Pack is kept for now. ... | The supporter looks weren't found on this Google account. / Your supporter looks are kept for now. ... |
