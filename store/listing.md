# Store listing: draft for the owner (#141)

Drafted 2026-12-03 in the Launch 1.0 overnight run (LAUNCH.md decision 15: Claude drafts, the owner
approves). **Status: draft, with the owner's decisions of 2026-12-03 applied.** Nothing here is in
Play Console yet. The owner approves it on #141, then enters it with `/play-console` store listing.

The text between the `text` fences is what goes into Play Console, copied exactly. The character
counts are against Play's limits (see [Counts](#counts)).

## Owner decisions (#141, 2026-12-03)

- Title: **Byrdman: Run and Jump**. The knockout search is done (#12: `docs/research/NAME-CLEARANCE.md`). The owner accepted the risk of the EU and UK BIRDMAN mark in class 28 on 2026-12-28.
- The "$4.99 in the US" line is **dropped**. The description names the purchase and says Google
  Play shows the price; it gives no figure.
- The full description **leads with the parent pitch**: "One price. No ads, no subscription,
  nothing else to buy." The line under it says which part is free (added after the
  `/kids-compliance` review of 2026-12-03: a reader who stops at the top, after "ten worlds" and
  paid-world screenshots, should still know most of the game is a purchase).
- Screenshots **may show the paid worlds**; the description says which worlds Full Flight opens.
- Category: **Game > Action**.
- **No launch sale**: $4.99 from day one, so the listing never mentions a sale or an intro price.

## Rules this text follows

From `research/LAUNCH.md` §2 "Store listing" [S33–S37] and #141's owner decisions:

- No emoji, no ALL-CAPS for emphasis, no ranking or award claims ("#1", "best", "new"), and no
  price promotion. "Free" never appears in the title, the short description, the icon or the
  feature graphic. The full description uses "free" only to say plainly which part costs nothing.
  "One price" says how the game is sold (one purchase), not that it is cheap, and names no figure.
- It states the purchase in words: Worlds 1 and 2 and World 3's first stage are free to play; the
  rest of World 3, Worlds 4 to 10, the ending and remix are one one-time purchase (Full Flight)
  through Google Play, which shows the price where the reader lives.
- No other game, brand or character names ("like ..."), and no keyword stuffing.
- No calls to action in the short description ("Download now").
- No mention of the Supporter Pack (off sale for 1.0, #132).
- Names come from the build: `ui/Words.kt` `WORLD_NAMES`, the boss stage titles in
  `core/levels/stages.txt` (x-5), and `research/COPY.md` (World 6's boss is
  **The Thunder Hawk**; World 3's is **The Snow Hawk**). The third star's words match the game's
  caption, "No hits or falls" (`ui/Words.kt`).
- "Nothing else to buy" (in the first line and the last paragraph) holds only while the Supporter
  Pack is off sale (`SupporterPack.ON_SALE = false`); release checklist step 6 re-checks it and `StoreListingTest` pins it. "No
  subscription" holds while Full Flight is a one-time product (it is: `full_flight`, PUBLISHING.md).
- No privacy promise beyond the privacy policy and the Data safety form: the listing says "no ads"
  and "no account", which are facts of the build, and doesn't say "collects no data". The Data
  safety form says "No" by the owner's decision (2026-12-04), but the Play Billing Library still
  uploads its own diagnostics (`research/DATA-SAFETY.md`), so the listing must not repeat that claim.
- Families policy: nothing that pushes a child to buy; the paid part is described, not sold.

## Title (30 characters or fewer)

```text
Byrdman: Run and Jump
```

The owner's pick (2026-12-03). It says what the game is in plain words a child can read. The form
is "Byrdman: \<subtitle\>" (LAUNCH.md decision 9). The name clearance search (#12, 2026-12-18:
`docs/research/NAME-CLEARANCE.md`) found one close mark, a risk the owner accepted on 2026-12-28. If they want another title, the other drafts were `Byrdman: Bird Platform Runner`
(29), `Byrdman: Little Bird, Big Run` (29), `Byrdman: Ten Worlds Adventure` (29) and
`Byrdman: A Bird's Big Run` (25).

## Short description (80 characters or fewer)

```text
A round bird in a red scarf runs, jumps and slides through ten worlds. No ads.
```

## Full description (4,000 characters or fewer)

```text
One price. No ads, no subscription, nothing else to buy.
Training, Worlds 1 and 2 and the first stage of World 3 are free to play. One purchase through Google Play, Full Flight, opens the rest of the worlds, in order as you beat each boss, plus the ending and remix.

Byrdman is a round bird in a red scarf who can't quite fly. He runs on his own, and you help him over everything in the way.

Tap to jump. Hold to jump higher. Tap again in the air to double jump. Swipe down to slide under low ceilings, and swipe right to throw a seed at walls that crumble and at the critters in your path. Every critter can be dodged without seeds too.

Ten worlds to run through
Start in Training, then on to Buttercup Meadows, Whispering Woods, Snowy Peaks, Desert Canyon, Mount Magma, Sky Castle, Night City, Bubble Reef and Moonbeam Craters, and up the Clockwork Tower to the end. Each world adds something of its own: quicksand and tumbleweeds in the desert, lava to climb away from on the mountain, bouncy clouds in the sky, swimming under the sea, floaty low-gravity jumps on the moon, and gears and pendulums to ride in the tower.

A boss at the end of every world
The Giant Crow, The Great Owl, The Snow Hawk, The Vulture, The Phoenix, The Thunder Hawk, The Giant Bat, The Giant Crab, The Giant UFO, and last of all The Mecha Crow King. Each one has its own moves to learn, and only seeds can beat it.

More to play
- Up to three stars on every stage: finish it, find its three big coins, and get through with no hits or falls.
- Checkpoint flags, so a fall sends you back only a little way.
- Endless, where the run keeps going and keeps getting faster.
- A daily challenge: a new course every day.
- A see-through ghost of your best run to race.
- Missions and achievements.
- Seasonal events through the year, each with a hat to earn, open to every player.
- Coins you collect in the game buy hats, skins, birds and upgrades in the shop. Coins are only ever earned by playing. They are never sold.

Play your way
Extra hearts and a slower game speed are there for anyone who wants them (a stage played with them on earns up to two stars), and a tutorial walks new players through every move. It plays offline, with no account and no sign-in.

What's free and what costs money
Training and Worlds 1 and 2, with their bosses, are free to play, and so is the first stage of World 3, Snowy Peaks. So are Endless, the daily challenge, the shop and the seasonal events. The rest of World 3, Worlds 4 to 10, the ending and remix are one one-time purchase called Full Flight, through Google Play, which shows the price where you live. You pay once, and there is nothing else to buy. A grown-up check (a sum or a times-table question typed on a number pad) comes before the game shows any real-money price, and the purchase screen never opens by itself. There are no ads.
```

## Feature graphic text

The feature graphic (1024 x 500) is art, not a poster: Byrdman over a world backdrop, drawn from the
game's own pixel art (#141: `art/ByrdmanSprites.kt` and `art/BackdropArt.kt`). Text on it:

```text
Byrdman
```

- Only the game's name, in the game's own lettering style, or **no text at all**. Play draws the
  title next to the graphic in most places, so text is optional [S36].
- Never "free", a price, "new", a rating, "download" or a button shape on it [S34, S36].
- Keep the bird and the name inside the middle of the frame, clear of the edges, since Play crops
  it in some places [S36]. No alpha channel: JPEG or 24-bit PNG.

## Graphics (made 2026-12-04)

Both are in [`store/graphics/`](graphics/), drawn from the game's own art by
`store/graphics/tools/render.sh` (a JVM run of `StoreGraphics.java` against the app's compiled
Kotlin; outside the app build). Run it again after the art or the launcher icon changes.

| File | Play slot | Spec (checked 2026-12-04 on [S36] and Play's icon spec, developer.android.com/distribute/google-play/resources/icon-design-specifications) |
|---|---|---|
| [`icon-512.png`](graphics/icon-512.png) | App icon | 512 x 512, 32-bit PNG, fully opaque, at most 1,024 KB, full square: Play rounds the corners (30% radius) and adds the shadow itself |
| [`feature-1024x500.png`](graphics/feature-1024x500.png) | Feature graphic | 1024 x 500, 24-bit PNG, no alpha |

- **Icon:** the launcher icon itself (`res/mipmap-anydpi-v26/ic_launcher.xml`): Byrdman's face from
  `drawable/ic_launcher_foreground.xml` on `byrdman_sky` (#78C4EC), cropped to the middle 72 of the
  108 dp canvas, which is what a phone shows. The face stays inside the 66 dp safe circle, clear of
  Play's rounded corners. No text, no badge. The script refuses to render from a changed XML, and
  `StoreGraphicsTest` fails if the XML no longer matches the face the generator draws. After
  changing the face, update `StoreGraphics.java` and rerun `render.sh`; no gate compares the PNG
  itself with the XML.
- **Feature graphic:** noon backdrops from the game, Snowy Peaks (left), Buttercup Meadows (middle)
  and Whispering Woods (right), run into each other with a pixel dither; snow, meadow and forest
  ground tiles under them; Byrdman's jump frame, larger than in play, with a coin arc; and the
  name "Byrdman" in white with a dark outline, like the title screen. The bird and the name sit in
  the middle third, so a crop of the edges loses only scenery. The game's full-body sprite, not the
  icon's face, so the two don't repeat each other when Play shows them side by side [S36].
- **Only free content** is pictured. Each backdrop is a free stage's own: `pine_ridge` (3-1
  Frosty Foothills, Snowy Peaks' free first stage), `rolling_hills` (1-1) and `forest_edge` (2-1).
  `StoreGraphicsTest` checks them against `FullFlightRules`. The review swapped out the paid
  desert and Snowy Peaks' paid `snow_peaks` (3-3), so the main promotional image doesn't sell what
  costs money. The owner can switch them back on #141.
- The forest ground shows Kenney tile 127, which looks like a cactus. It is the forest's own
  decoration in World 2 (`TileArt.FOREST`), not the desert's cactus hazard.
- The name is set in **Roboto Bold** v2.138 (googlefonts/roboto, Apache License 2.0), the same
  family as the game's default system font (Roboto on stock Android, where the game draws its
  title with synthetic bold), from the file committed in `store/graphics/tools/fonts/` with its
  licence (credited in `CREDITS.md`). The generator uses that file only, checks its SHA-256, and
  fails if it is missing rather than fall back to an installed font, so every machine draws the
  same letters. The owner swapped it in for the installed bold sans first used, whose licence
  legal flagged (2026-12-04).
- [VERIFY] the owner approves both on #141, or picks another scene.

## Screenshots

### Play's rules (checked 2026-12-03 on [S36], support.google.com/googleplay/android-developer/answer/9866151)

- JPEG or 24-bit PNG, **no alpha**; each side 320 to 3,840 px; the long side at most 2.3 times the
  short side; up to 8 MB each.
- Phone: 2 to 8 shots, 16:9 or 9:16. Tablets (7-inch and 10-inch): at least 4 each to be shown on
  tablets, up to 8, 16:9 or 9:16, each side 1,080 px or more.
- Games, to be eligible for Play's screenshot-led spots: at least three 16:9 landscape shots of
  1920 x 1080 or more, showing the real game. No text outside the game's own screens (Play may crop it).

### The shots (in `screenshots/`)

Taken 2026-12-03 on the `byrdman_render` AVD (emulator-5570, `google_apis_playstore`), from a debug build.
Every file is a 24-bit PNG (alpha stripped), 16:9 landscape, with no system bars (the game hides
them). The phone set is 1920 x 1080 (`wm size 1080x1920`, density 420); the 7-inch set is
1920 x 1080 at density 280 (600 dp short side); the 10-inch set is 2560 x 1440 at density 320
(720 dp), with the display turned to landscape so the game fills it. The size and rotation were
reset afterwards.

| # | File: `phone/<name>`, `tablet/7in-<name>`, `tablet/10in-<name>` | Shot | Caption (optional) |
|---|---|---|---|
| 1 | `01-meadows-jump.png` | Byrdman mid-jump in Buttercup Meadows (1-1), coins ahead | Run, jump and slide |
| 2 | `02-world-map.png` | The world map on World 1, Buttercup Meadows: stars, best times, Iron and Practice | Three stars on every stage |
| 3 | `03-giant-crow.png` | The Giant Crow arrives (1-5), seeds on the ground | A boss in every world |
| 4 | `04-bubble-reef.png` | Swimming through Bubble Reef (8-1) | Swim, float and climb |
| 5 | `05-moon-jump.png` | A long low-gravity leap over a gap on Moonbeam Craters (9-1) | Floaty jumps on the moon |
| 6 | `06-shop-hat.png` | The shop's hats, the party hat worn; prices in coins only | Hats and skins from coins you find |
| 7 | `07-daily-title.png` | The title screen with today's daily challenge card, as a free player sees it (REMIX shows its locked door: a lock since #32; the shot, taken before, shows the old FULL FLIGHT tag and should be retaken) | A new course every day |

- Seven shots in each set (inside Play's 2–8 for phones and 4–8 for tablets). Shots 4 and 5 are in
  paid worlds; the owner allowed that (2026-12-03), and the full description says which worlds
  Full Flight opens.
- **No paywall shot**: the debug build shows its fake store's price, and the listing shows no price.
- **Captions are not on the images.** Play takes the image alone; the captions above are for a
  caption band only if the owner wants one later. They follow the text's rules (no "free", no
  price, no ranking, no emoji, no other names).
- How they were made: gameplay shots are real runs, by hand (adb taps for jumps and swim strokes)
  or by the debug autopilot for the boss (shot 3). The autopilot draws a "DEMO" label; that one
  label was left out of a local screenshot build, never committed. The save behind shots 2, 6 and
  7 was seeded (36 stars on Training and Worlds 1–2, 1,240 coins, the party hat worn, no daily
  streak) so the screens look like a player's, not a fresh install's.
- **Which shots show Full Flight as owned:** shots 4 and 5 (paid worlds) were taken with the debug
  build's "unlock all" on, which is how a debug build opens paid stages. Shots 1, 2, 3 and 6 were
  taken with it on too, but show only free content (World 1, the shop's coin items). Shot 7 was
  retaken with it off (2026-12-04), so REMIX shows its FULL FLIGHT door as a free player sees it.
  Afterwards the app's data was cleared (`pm clear`), which puts "unlock all" back to its debug
  default, on.
- Shot 7's daily card shows `MON 1 JUN` (2026-06-01), a neutral date rather than the day it was
  taken: the first take showed FRI 4 DEC, which would look stale on the store (owner decision,
  2026-12-04). It was retaken that day with the emulator's clock set to 2026-06-01 12:00, a day
  outside every seasonal event and the birthday, so the title looks as it does on most days of the
  year. `StoreListingTest` checks that the date named here is the card's label for it and falls in
  no event, and that the three shot-7 files are the ones taken on it (SHA-256 below). A retake
  updates the date and these hashes together:
  - `phone/07-daily-title.png`: `7a3e042adc8a2d5a2ddbced3616ef3102d9ce13d1da6c472762f04fb6af93e74`
  - `tablet/7in-07-daily-title.png`: `3360c6cfffda90aae4f3072ca3c50f3247acba2cdb93fe68502645090d48ee94`
  - `tablet/10in-07-daily-title.png`: `dd5f6d9ecc936672c42c740af7fbdbe806e61759bac704dc2564203955bc1d0c`

### Retaking the shots

The shots are a one-time capture; to retake one the same way:

1. A rendering AVD (`byrdman_render`, a Play image, `google_apis_playstore`; the `aosp_atd` test AVDs draw black). Phone: `adb shell wm size
   1080x1920`; 7-inch: the same size with `wm density 280`; 10-inch: `wm size 1440x2560` and
   `wm density 320`. For both tablet sizes also `settings put system accelerometer_rotation 0` and
   `settings put system user_rotation 1`, so the landscape game fills a large screen (without it
   the 7-inch frame comes out portrait, the game letterboxed in the middle). Undo all four
   afterwards (`wm size reset`, `wm density reset`, rotation back to 0 and auto).
2. For shot 3 only, a debug build with the one `if (demo) outlined(c, "DEMO", ...)` line in
   `GameRenderer.kt` switched off locally; never commit it.
3. For shots 2, 6 and 7, stop the app and write this `progress` string into
   `shared_prefs/byrdman.xml` with `run-as com.jaypetez.byrdman` (save version 15):
   `v=15;endless=1860;endless.pu=0;0-1=3;0-2=3;0-3=3;1-1=3;1-2=3;1-3=2;1-4=3;1-5=3;2-1=3;2-2=2;2-3=3;2-4=2;2-5=3;iron=;time=;wallet=1240;ach=0;mseq=3;pool=59;m0=0;mp0=0;m1=1;mp1=0;m2=2;mp2=0;s.earned=0;s.runs=0;s.stages=0;s.jumps=0;s.doubles=0;s.slides=0;s.throws=0;s.coins=0;s.big=0;s.defeats=0;s.bosses=0;s.deaths=0;s.checkpoints=0;s.powerups=0;s.dist=0;s.ticks=0;s.missions=0;s.dailies=0;s.feathers=0;skins=classic,robin;hats=none,cap,party;skin=classic;hat=party;d.last=-1;d.streak=0;d.top=0;d.bday=-1;d.best=0;d.paid=;ev.hats=;up.magnet=0;up.mega=0;up.rocket=0;birds=standard;bird=standard`
   with `<int name="best" value="1860" />` beside it. Shots 4 and 5 need the debug fake store's
   "unlock all" on (the debug default; the debug tab in Settings turns it off); shot 7 needs it off.
4. For shot 7, set the clock to the neutral date first (the AVDs aren't rootable, so not `date`):
   `adb shell cmd time_detector set_auto_detection_enabled false`, then
   `adb shell cmd alarm set-time <ms>` with 2026-06-01 12:00 local time in Unix milliseconds
   (1780340400000 for US Pacific). Afterwards `cmd time_detector set_auto_detection_enabled true`
   puts the real time back.
5. Launch with `am start -n com.jaypetez.byrdman/.MainActivity --es stage <id>` (add
   `--ez autopilot true` for the boss), tap to jump or swim, and `adb exec-out screencap -p`.
   Convert to RGB (no alpha) before committing. Afterwards `pm clear com.jaypetez.byrdman`, which
   puts the fake store back to its debug default (unlock all ON). A leftover OFF breaks
   `FinaleE2ETest`, which expects a debug build to have Full Flight open.

## App Store screenshots (#38)

Six shots in `screenshots/ios/`, each at both sizes App Store Connect asks for: `iphone-6.9-*` (2868 x 1320)
and `ipad-13-*` (2752 x 2064), landscape, no alpha. Apple scales them down for smaller devices.

| # | File | Shot |
|---|---|---|
| 1 | `01-meadows-jump.png` | Byrdman mid-jump in Buttercup Meadows (1-1) |
| 2 | `02-world-map.png` | The world map on World 1 |
| 3 | `03-giant-crow.png` | The Giant Crow (1-5) |
| 4 | `04-woods-jump.png` | Mid-jump in Whispering Woods (2-1) |
| 5 | `05-shop-hats.png` | The shop's hats, prices in coins only |
| 6 | `06-title.png` | The title with the daily card, on the same neutral date as Play's shot 7 |

- **Free content**, as a player without Full Flight sees it, with the save above. No real-money price. The one
  paid item in view is the title's REMIX button, shown locked; the description says remix is in Full Flight.
- **How they are made:** `StoreShotsTest` (`:engine`) plays each scene in the game host the iOS app runs, in that
  device's window and safe areas, and draws it with the renderer the app's Metal frames are checked against. They
  are not captures from a device. No Mac or simulator is needed, and the same code always draws the same pixels.
- **To retake them:** `./gradlew :engine:jvmTest --tests '*StoreShotsTest.everyShot*' -PstoreShots`, then copy
  `engine/build/store-shots/` to `store/screenshots/ios/`. Look at every one before committing.
- **Before uploading:** compare the title, a stage and the shop with the TestFlight build on a real iPhone and
  iPad. Apple wants the shots to show the app as it is (2.3.3); retake them if they differ.
- Sizes: https://developer.apple.com/help/app-store-connect/reference/app-information/screenshot-specifications
  (read 2026-12-27).

## Compliance review (2026-12-03)

`/kids-compliance` on this text (AI review, not legal advice): **clear with risks**.

- Legal-reviewer (opus): "One price. No ads, no subscription, nothing else to buy." is not price
  promotion. Play's Metadata policy bans price and promotional text in the title, icon and
  developer name, and promotions such as "10% off" [S34, read 2026-12-03]; the line names no
  figure, discount or deadline. The risk it raised: the free/paid split sat only in the last
  paragraph, under "ten worlds" and paid-world screenshots. **Fixed**: the second line now says
  what is free. Ask counsel: whether the top of the description now gives a clear enough net
  impression for a child-and-parent audience (FTC Act §5).
- Privacy-reviewer (sonnet): "no ads", "no account and no sign-in", "plays offline", "no
  subscription" and "nothing else to buy" are true of the build; the listing promises nothing
  beyond the privacy policy and Data safety form. "Nothing else to buy" and "no subscription" are
  held by hand (`SupporterPack.ON_SALE = false`, one INAPP product); release checklist step 6
  re-checks them, and `StoreListingTest` (app unit tests) pins them to `SupporterPack.ON_SALE`,
  the INAPP-only store and `FullFlightRules`.
- "The first stage of World 3 is free" is true from the upsell batch on (issue #277, PR #278). Enter this text in
  Play Console only with a build that has it.

## Category and tags

- App category: **Game > Action** (owner, 2026-12-03).
- Tags (Play lets you pick up to 5 from its list): platformer, runner, side-scroller, offline, single
  player, if those tags are on Play's list at entry time. [VERIFY] at entry.
- Contact details and the privacy policy URL are in `PUBLISHING.md` ("App content answers").

## Counts

Counted 2026-12-03 as Unicode code points of the text inside each fence (the text is plain ASCII, so
that is the plain character count). Recount after any edit.

| Field | Characters | Limit |
|---|---|---|
| Title | 21 | 30 |
| Short description | 78 | 80 |
| Full description | 2,813 | 4,000 |
