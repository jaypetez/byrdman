# v5 feature research (2026-11-30)

## Decision (owner, 2026-11-30)
The owner picked **new worlds** from the ranked list below. The other candidates (assist mode 2.0,
Buddy bird, the course builder, ghost codes, the bird nest, the photo mode, the parent corner, story
panels) stay here as options for later.
- **World 8: Coral reef** ([#111](https://github.com/jaypetez/byrdman/issues/111)): swim sections
  (tap to swim up, slow sink), currents, air bubbles, jellyfish and pufferfish, and a **giant
  hermit crab** boss (chosen over an eel: it reads clearly and differs from the seven flying
  bosses). It has no air meter that can kill you.
- **World 9: Moon** ([#112](https://github.com/jaypetez/byrdman/issues/112)): lower gravity, jet-burst
  fuel pickups, craters, telegraphed meteor showers, robot rovers, and a **giant UFO** boss (no
  longer the final one; see World 10).
- Both worlds come after Night City, and both are part of **Full Flight** (existing owners get them free).
- **Leaderboards ([#50](https://github.com/jaypetez/byrdman/issues/50)):** Play Games services
  policy discourages its use in child-directed apps (see Feature 10 and its sources). Check this
  before building #50; ghost codes (Feature 4) are an offline alternative.
  (dropped 2026-11-30 — see `research/PLAY-GAMES.md` (#50 closed).)

### Follow-up decision (owner, 2026-11-30): World 10 and the finale
The owner rounded the game out to **ten worlds**, with World 10 as the last. It is memorable for
its final boss and its ending. The picks, from options weighed in the same session:
- **World 10: Clockwork Tower** ([#114](https://github.com/jaypetez/byrdman/issues/114)), chosen
  over a UFO mothership (too close to the Moon), a "greatest hits" gauntlet (little that is new)
  and a dream world (the most new art).
  - **Mechanics:** all four stage mechanics, turning gears, swinging pendulums, conveyor belts and
    a time-slow bell. The bell is an optional helper, never required.
  - **Enemies:** all four, cuckoo birds, wind-up beetles, steam pistons and toy-soldier drummers.
    Each stage features one or two of them, so the ≤3 close-dodges rule holds.
- **Final boss: the Mecha Crow King.** The World 1 crow returns in a clockwork suit, which pays
  off the whole game. It was chosen over an alien mothership, a shadow Byrdman (a mirror copying
  your inputs) and a sky serpent.
  - **Three phases, with a checkpoint between each.** Chosen over one long go (harsh for kids), two
    phases, and a boss rush. Phase 1 throws back the vulture's and phoenix's attacks, phase 2 the
    storm eagle's and bat's, and phase 3 is his own gear-saws.
  - **An optional bell** hangs over the phase-3 arena and slows him ("use what the world taught
    you").
  - **Music:** one new track for phases 1–2, and a bigger one for phase 3.
- **Story:** sore from losing in World 1, the crow jammed the great clock so morning never comes.
  Beating him restarts it, and the ending is the first sunrise. It was chosen over a stolen egg
  and a plain rematch, because it ties into the time-of-day system.
- **The finale** ([#115](https://github.com/jaypetez/byrdman/issues/115)) has all four extras that
  were offered:
  - wordless ending panels (they build on research item 9);
  - a playable credits flight through all ten worlds, which can be replayed, with coins paid only
    the first time so it can't be farmed;
  - new final-boss music (one track for phases 1–2 and a bigger one for phase 3). It ships with
    World 10 (#114, batch 39), not with the finale batch;
  - a true ending: every tier-1 feather in Worlds 1–10 earns a gold Byrdman skin and a fifth panel.
    The tier-1 goal was chosen over all ~750 feathers, which would be out of reach for most kids.
- **Shipping:** two batches (39: World 10 and its boss music; 40: the ending panels, the credits
  flight and the true ending), both in Full Flight.
- **Level characters:** Worlds 8–10 need about 21 new level characters. That uses every free
  printable ASCII character except `;`, which is left out on purpose: `Content.kt` skips any line
  that starts with it, so a chunk with `;` in its first column would silently lose a row. The
  budget is shared out in advance in #111, #112 and #114, so the three batches never collide. `/`
  is the Crow King's unless World 9 needs it first. In that case the fallback is `;`, never in a
  row's first column and with a content test that checks it. A non-ASCII character comes only
  after that.

## Research

This research pass was done to pick the next phase after v4. It covers what well-loved mobile and indie
platformers do to keep kids and families coming back without dark patterns, the 2025–2026 trends
for kid-friendly mobile games, and what the Play Families policy allows. It ends with 10 candidate
features, ranked.

**Read first, from the repo** (`DESIGN.md`, `ROADMAP.md`, `research/FEATURES-v4.md`,
`research/MONETIZATION.md`):
- The game already has **some assist options**: game speed and extra hearts. An assisted clear
  can't earn the no-damage star. It also has reduced motion, haptics and shake toggles, a
  left-handed mode, and **local achievements** (v3).
- The audience is **mixed and includes under-13s**, so the Families policy applies. There are no
  ads or accounts, and our own code sends nothing over the network (Play Billing's own telemetry: #118). Coins are earn-only, and nothing paid touches ranked, daily or
  leaderboard runs. Leaderboards (#50) wait on the Play Games Services check in #57 (dropped 2026-11-30 — see `research/PLAY-GAMES.md` (#50 closed)).
- Gameplay is deterministic in `:core`. Assist, Iron, Zen, the daily, power-ups and remix are
  game options that `copy()` and `fingerprint()` include, so ghosts and replays stay exact. Remix
  already turns a 6-digit seed into a course.

**Caveat:** few sources study kids specifically. Most game evidence comes from reviews (2014–2019)
and store listings, and the trend figures come from surveys by firms that sell to families, so
treat them as directional. The Mott poll is the most independent one. The policy text comes from
Google's own pages, fetched 2026-11-30; re-check it before building anything networked.

## What the research says

### What keeps kids and families coming back (without dark patterns)
- **Let players turn the difficulty down without shame.** Celeste's Assist Mode offers game speed,
  invincibility, infinite stamina and chapter skips. Maddy Thorson renamed it from "Cheat Mode"
  because that name was "judgmental" [1][2]. The Game Accessibility Guidelines list an adjustable
  game speed and avoiding repeated inputs as basic items, and say not to convey information by
  colour alone [3][4]. Ubisoft's mobile Prince of Persia: The Lost Crown made colourblind-safe
  design part of its mobile release [5].
- **Making things, and sharing them by code.** Super Mario Maker 2 gives each uploaded course an
  ID, and players trade IDs in forum threads. In one thread a parent says their 8-year-old son
  spent a month building a course and asked for feedback on it [6][7]. Digital Trends calls the
  game engaging "whether you want to create levels or not" and praises its creation tutorials
  [8]. Geometry Dash's editor and level IDs keep a large community going. Its Creator School
  Discord has about 38,000 members [9][10]. Both depend on servers, which Byrdman doesn't have.
- **Toys, not only games.** Toca Boca builds open-ended "digital toys" that don't have to be won,
  with no in-app purchases or ads [11][12]. A review of Toca Boca World notes that open-ended play
  can grow less engaging over time [13].
- **A home base you decorate.** Super Mario Run's Kingdom Builder spends coins on decorations and
  houses, and some buildings unlock characters [14]. Reviewers split. GameSpot calls building "a
  beautiful and busy kingdom" a reason to keep playing, while Game Informer says the loop "never
  hooked me" because most unlocks are cosmetic [15][16]. Rayman Adventures' creature incubator,
  with gem-sped timers, was called "a weird meta collecting game" bolted on [17][18]. Lesson:
  decorate with no timers and no currency for skipping waits.
- **Light story.** Leo's Fortune tells a predictable story in cutscenes every few levels, and
  reviewers say its narration carries it [19][20].
- **Calm modes and photos.** Alto's Odyssey's Zen mode (no score, no coins, no death) was praised
  as almost meditative. Its photo mode (pinch, pan and zoom from the pause screen) "works well
  but isn't really needed" [21][22].

### Trends for kid-friendly mobile games, 2025–2026
- **Playing together, offline.** In a Harris poll, 45% of 8–12-year-olds preferred offline free
  play with friends, against 25% who preferred online activities [23]. Parenting guides say local
  co-op on one device is the easiest kind for parents to supervise [24]. Local multiplayer on one
  device has its own Pocket Gamer roundups [25].
- **Interactive and creative screen time.** 73% of parents in a Lingokids survey (a vendor) think
  interactive screen time, such as games, puzzles and creative tools, is better than passive
  watching [26]. The Toy Association's 2025 trend report highlights creativity, self-esteem and
  wellbeing [27].
- **Parents limit time with OS tools.** Google Family Link sets daily and per-app limits, with
  downtime and weekly reports. Google's own advice is to add a few minutes "so your child can
  finish their game" [28][29]. Kids' gaming time fell slightly in 2025 (Qustodio) [30]. US children
  aged 0–8 average 23 minutes of digital games a day, rising to about 3 hours by the tween years
  (Mattel/Childwise) [31].
- **Accessibility as a default** (see [3][4][5]).

### What Play Families policy and the law allow
- **Social features**, meaning any functionality that lets users "share freeform content" or talk
  with large groups: before children exchange freeform media, apps must show an in-app reminder to
  stay safe online. They need "adult action" (a check that the user isn't a child) before
  children can exchange personal information, and a way for adults to manage or turn off social
  features. The features must be declared in the content-rating questionnaire [32].
- **UGC that others can reach** needs robust moderation, terms of use, in-app reporting and
  blocking [32][33]. Anonymous chat apps may not target children from 26 Aug 2026 [32].
- **APIs and SDKs** must be approved for child-directed use. Mixed-audience apps may use other
  SDKs only behind a neutral age screen [32][34].
- **Play Games Services:** Google's API Services User Data Policy says an app *directed primarily
  at children* "should not use Google Sign-In or any other Google API Service that accesses data
  associated with a Google Account... This restriction includes Google Play Games Services".
  Mixed-audience apps may offer it only as an optional feature [35]. Play's Level Up guidelines
  exempt games for under-13s from the achievements and sign-in requirements [36]. PGS collects
  data by default [37].
- **COPPA's amended rule** has applied since 22 April 2026. It requires separate parental
  consent before children's data goes to third parties, and other changes [38][39].
- **UK Children's Code standard 13:** don't use nudges to make children give up data or weaken
  their privacy settings, and use pro-privacy nudges where they fit [40].
- **Commercial tactics:** Families bans "shocking or emotionally manipulative tactics" to drive
  purchases, and Play may remove apps for "overly aggressive commercial tactics" [32].

**Takeaway for Byrdman:** anything that stays on the device and has no free text is close to
free on compliance. A level or ghost **code** that the player types or scans themselves is not a
hosted UGC service: the app transmits nothing. Avoid free-text names in codes, though, so a code
can't carry a message, and put any "Share" button (the Android share sheet) behind the parental
gate. Play Games (achievements and leaderboards) is the one item here that touches Google
accounts, and for a child audience it is the riskiest.

## Ranked shortlist

| Rank | Feature | Pitch | Effort | Kids/compliance risk | Network |
|---|---|---|---|---|---|
| 1 | **Assist mode 2.0** | Celeste-style toggles: invincibility, unlimited seeds, skip a stage, auto-seed, colour-safe hazard shapes | S–M | None | No |
| 2 | **Local 2-player "Buddy bird"** | A second player on the same phone flies a helper bird (asymmetric co-op), plus pass-and-play ghost races | M–L | None | No |
| 3 | **Course builder with share codes** | Build a course from pieces (tiles later); the autopilot must clear it before a short code is made; codes are typed in, not hosted | M (pieces) / L (tiles) | Low–med (no free text; share sheet behind the parental gate) | No |
| 4 | **Ghost codes** | Turn any best run into a short code a friend types in to race your ghost | S–M | Low | No |
| 5 | **Bird nest home** | A nest to decorate with earned coins and found feathers; trophies for bosses; no timers | M | Low (no timers, no paid currency) | No |
| 6 | **New worlds: Coral reef and Moon** (**chosen for v5**, later widened to Worlds 8–10 and a finale; see Decision) | Two worlds each with a signature mechanic: swimming/currents and low gravity | L (each) | None | No |
| 7 | **Photo mode** | Pause, frame the shot with stickers and the bird's pose, and save to the gallery | S | Low (save only; sharing behind the gate) | No |
| 8 | **Parent corner and break reminders** | A gated page with play time and progress, and an optional gentle "good place to stop" at stage ends | S | None (lowers risk) | No |
| 9 | **Wordless story panels** | 3–4 picture panels between worlds: why Byrdman flies, and each boss's reason | M | None | No |
| 10 | **Play Games achievements** | Mirror the local achievements to Play Games | S–M code, L policy | **High** (PGS and Google accounts for under-13s) | Yes |

**Top 5:** Assist 2.0, Buddy bird, Course builder, Ghost codes, Bird nest. Assist 2.0 is the
cheapest big win and widens the audience the owner's son belongs to. Buddy bird and the course
builder are the two features the 2025 trends point to: offline play together, and creative play.
Ghost codes and the course builder share one codec, so building them in a row is cheap. The nest
gives coins a sink and gives players a reason to look for feathers.

## Feature details

### 1. Assist mode 2.0 — S–M, risk none, offline
- **Pitch:** extend the existing assist settings (game speed, extra hearts) into Celeste-style
  options. Invincibility (falls put you back on the last ground), unlimited seeds, skip a stage
  after 5 failed tries, optional auto-seed at bosses, and a **colour-safe mode** that gives
  hazards and feather tiers shapes or patterns as well as colours.
- **Why families love it:** Celeste's assist mode is the reference for removing friction without
  judgement [1][2]. Adjustable speed and not relying on colour alone are basic accessibility items
  [3][4]. Younger siblings and parents who don't play games can finish stages.
- **Fit:** Assist is already a game option inside `copy()` and `fingerprint()`, so new flags only
  extend it, and ghosts and replays stay exact. Assisted runs already give up the no-damage star
  and daily bests. Reuse that rule (no star, no record, no ranked), but **don't mark the save**
  the way Celeste first did [2]. A skip counts as "seen" for unlocks, not "cleared" for stars.
  Colour-safe mode is render-only in `:androidApp`. Lint can assert the shape mapping, and a JVM contrast
  test like the night-outline one can cover it.
- **Effort:** S for the flags, M with colour-safe art.
- **Risk:** none. It reads only local settings.

### 2. Local 2-player "Buddy bird" — M–L, risk none, offline
- **Pitch:** a second player touches the other half of the screen to fly a small helper bird. It
  can't die, it throws seeds, it carries back a coin the hero missed, and it can hold up a falling
  hero once per checkpoint. The asymmetric design suits a parent and a young child, in either
  role. A smaller first cut is **pass-and-play ghost races**: each player runs the same seed in
  turn, then both ghosts race on the results screen.
- **Why families love it:** kids prefer offline play with friends (45% vs 25%) [23]; local co-op
  on one device is the easiest to supervise [24]; reviewers single out asymmetric co-op like It
  Takes Two for parents with young children [24]. Super Mario Maker 2 shows how badly co-op is
  received online ("laggy"), and local co-op avoids that [8].
- **Fit:** the sim gets a second input stream (`InputFrame` for P2), deterministic like P1, and
  replays record both. A co-op run is its own option (no records, no ranked), like Zen.
  Pass-and-play needs nothing new in the sim: it reuses ghosts and remix seeds. Phones are small,
  so P2's zone is the left third (or the right in left-handed mode), and P2 has no jump.
- **Effort:** S for pass-and-play, M–L for the buddy bird (sim, input zones, art, tutorial).
- **Risk:** none. Watch the touch-zone conflicts and test on small phones.

### 3. Course builder with offline share codes — M (pieces) / L (tiles), risk low–med, offline
- **Pitch:** "Build your own stage." v1 has kids pick and order 5–15 pieces from every unlocked
  world's chunk library, choose a world look and music, and place up to 5 feathers and 1 boss. v2
  is a tile editor on a short canvas. Before it can be shared, the **autopilot must finish the
  course** (as Mario Maker requires its creator to clear a course [8]). Then the game makes a short
  code (v1: piece IDs plus look, about 16–24 characters in Crockford base32 with a checksum; v2 is
  longer, and a QR code helps). A friend types or scans the code to play.
- **Why families love it:** creative screen time is what parents rate as "better" [26]. Mario
  Maker's kid creators and the course-ID trading culture [6][7], Geometry Dash's level-ID
  community [9][10], and Toca's open-ended play [11] all point the same way.
- **Fit:** Remix already turns a seed into an ordered list of pieces, so a v1 code is just an
  explicit list instead of a seed. The autopilot, the always-finishable checks and the
  checkpoint rules already exist, so a course that fails them can't be shared. Imported courses
  are fixed data, so ghosts work on them. Keep saved courses in a versioned save section (bump
  the save version and add a migration test).
- **Effort:** M for the piece builder, L for a tile editor (UI on a phone screen is the hard
  part).
- **Risk:** low–med. There's no server, so nothing hosted needs moderation [33]. Still:
  **no free text** (names from word lists, like "Brave Windy Canyon"), the code alphabet can't
  spell words (Crockford leaves out I, L, O and U), and the import screen only shows the course,
  never any text. If an Android share sheet "Share" button is added, put it behind the parental
  gate and say in the content-rating questionnaire that users can share content [32].
- **Network:** no. Codes travel by voice, paper, a text message or a QR code shown on a parent's
  screen.

### 4. Ghost codes — S–M, risk low, offline
- **Pitch:** "Beat my run!" Any best on a stage, the daily, a remix seed or a built course
  becomes a code. A friend enters it to race that ghost.
- **Why families love it:** friendly rivalry between siblings and friends without leaderboards
  or accounts. It is the offline, kid-safe stand-in for Toad Rally's "race another player's run"
  [14], and it is useful while #50 stays blocked (dropped 2026-11-30 — see `research/PLAY-GAMES.md` (#50 closed)).
- **Fit:** the sim is deterministic, so a ghost is (course ID, options fingerprint, inputs).
  Inputs are swipe events, so they compress well: run-length coding then base32. A 60 s run with
  about 100 swipes fits in about 150–250 characters, so it needs a QR code, or a "short code"
  that stores only the course and the time and plays an autopilot ghost. Check the fingerprint so
  a ghost from different options is refused.
- **Effort:** S for the codec and import screen, M with QR.
- **Risk:** low. No free text, and the same parental-gate rule as item 3 applies to any share
  button.

### 5. Bird nest home — M, risk low, offline
- **Pitch:** a nest scene that grows as you play. Spend earned coins on twigs, lanterns and
  pennants, show the bosses' trophies and a feather wall, and watch the birds you've unlocked hop
  around.
- **Why families love it:** a home base to decorate gives the collectibles a purpose. GameSpot
  liked building Super Mario Run's kingdom [15] and Nintendo World Report enjoyed the Toads
  wandering it [14]. Game Informer's complaint was that the unlocks were purely cosmetic [16],
  and Rayman's creature timers drew "weird meta" criticism [17], so: **no timers, no energy, no
  daily login rewards**, and some items unlocked by feats (a boss trophy, all of a tier's
  feathers), not only bought.
- **Fit:** a coin sink beside the shop, and saved state is a list of placed items (bump the save
  version). All of it lives in `:androidApp` plus save data, with no sim changes.
- **Effort:** M (mostly art and a simple placement UI with fixed slots).
- **Risk:** low. Keep it earn-only. Mixing it with the paid Supporter Pack would risk the
  "manipulative tactics" line [32].

### 6. New worlds: Coral reef and Moon — L each, risk none, offline (chosen for v5; see Decision)
- **Pitch:** an underwater world with swimming, currents and bubbles for air (the bubble ride
  already exists), and a space world with low gravity, short jet bursts and craters.
- **Why families love it:** a new signature mechanic per world is what reviewers praised in Leo's
  Fortune and Alto (see the v4 research). Both themes appeal to young kids.
- **Fit:** the same pipeline as batches 23–26: gimmicks, looks, stage tables, autopilot time
  targets and Iron versions. The swim and low-gravity physics are new sim code with tests, and
  they add to the existing bird abilities.
- **Effort:** L each (art, music, 5 stages, a boss).
- **Risk:** none. It is content, not the systems the family features need, so rank it after the
  top 5. *(This was the ranking as researched. The owner chose new worlds for v5 anyway; see Decision.)*

### 7. Photo mode — S, risk low, offline
- **Pitch:** from the pause screen, hide the HUD, pan and zoom, add a sticker frame or the bird's
  pose, and save to the gallery.
- **Why families love it:** kids like showing off a boss fight or their nest. Alto's photo mode
  works, but reviewers call it a "nice little addition" [21][22]. It costs little, so it is
  worth doing.
- **Fit:** the sim is paused and the state is frozen, so it is render-only. `MediaStore` needs no
  storage permission on API 29+. **But `minSdk` is 26:** on API 26–28 saving to the gallery needs `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion=28`), a new permission in a Families app that needs a `/kids-compliance` review. Otherwise, offer photo mode on API 29+ only. The nest (item 5) is a natural second subject.
- **Effort:** S.
- **Risk:** low. Saving to the device is fine. Put any in-app "Share" behind the parental gate,
  and add no text input.

### 8. Parent corner and break reminders — S, risk none (it lowers risk), offline
- **Pitch:** a gated page (the existing parental gate) showing play time today and this week,
  progress and settings shortcuts, plus an **optional** "good place to stop" card at the end of a
  stage after N minutes. Never in the middle of a run, and with no penalty.
- **Why families love it:** parents set limits with Family Link already [28][29]. The game should
  **work with it**: end-of-stage stopping points make an OS limit land well ("finish their game"
  [29]). Pro-wellbeing nudges are welcome under the Children's Code [40].
- **Fit:** play time is counted in `:androidApp` (wall clock is fine there, and never in `:core`). It's
  stored locally and never sent anywhere. A full **parent dashboard with hard limits is rejected**:
  Family Link already does this, and a second limit system confuses parents.
- **Effort:** S.
- **Risk:** none. Nothing leaves the device.

### 9. Wordless story panels — M, risk none, offline
- **Pitch:** 3–4 pixel-art comic panels when a world opens and after each boss, telling why
  Byrdman flies and what each boss wants. They can be skipped and replayed from the map.
- **Why families love it:** story gives younger kids a reason to push on. Leo's Fortune's light
  cutscenes were liked, though reviewers called them "predictable" [19][20]. Wordless panels work
  for pre-readers and need no localisation.
- **Fit:** `:androidApp` only, triggered by events the save already tracks (a world opened, a boss
  beaten).
- **Effort:** M (about 30 panels of art). Narration is optional, and would mean licensed or
  recorded voices.
- **Risk:** none. The value is lower for older players, so rank it low.

### 10. Play Games achievements — S–M code, L policy work, risk high, network yes — **reject for now**
- **Pitch:** mirror the local achievements to Google Play Games.
- **Why not:** the game already has local achievements, so this only adds the Play overlay. The
  API Services User Data Policy says child-directed apps should not use Play Games Services, and
  mixed-audience apps may offer it only as an optional feature [35]. It needs Families-approved
  SDK status or a neutral age screen [32], Data safety and privacy-policy changes because PGS
  collects data by default [37], and it falls under the COPPA third-party rules [38]. Level Up
  exempts under-13 games from achievements anyway [36].
- **Decision** (dropped 2026-11-30 — see `research/PLAY-GAMES.md` (#50 closed)): fold it into #50's Families check (#57). If PGS is allowed behind a neutral age
  screen for 13+, add achievements and leaderboards together in that batch. Otherwise, drop both.

### Ideas the brief asked about: kept or rejected
| Idea | Verdict |
|---|---|
| Level editor and share codes | **Kept** (#3), as an offline piece builder first, tiles later |
| Local 2-player | **Kept** (#2), as asymmetric co-op plus pass-and-play |
| Accessibility and assist | **Kept** (#1); it extends the existing assist settings |
| Story and cutscenes | **Kept, low** (#9), as wordless panels |
| Bird nest home | **Kept** (#5), with no timers |
| Photo mode | **Kept, low** (#7), save-only by default |
| Achievements via Play Games | **Rejected for now** (#10); depends on #57 (dropped 2026-11-30 — see `research/PLAY-GAMES.md` (#50 closed)) |
| New worlds (underwater, space) | **Kept, mid** (#6); **chosen for v5** (see Decision) |
| Parent dashboard and play-time limits | **Changed** (#8): a parent corner and soft break reminders, no hard limits (Family Link does those) |

## Sources
1. Vice, "Celeste's assist mode, difficulty": https://www.vice.com/en/article/celeste-difficulty-assist-mode
2. Vice, "Celeste assist mode change and accessibility": https://www.vice.com/en/article/celeste-assist-mode-change-and-accessibility
3. Game Accessibility Guidelines, Basic: https://gameaccessibilityguidelines.com/basic/
4. Game Accessibility Guidelines, Celeste assist mode: https://gameaccessibilityguidelines.com/celeste-assist-mode
5. Ubisoft, Prince of Persia: The Lost Crown mobile accessibility spotlight (2025): https://news.ubisoft.com/en-us/article/7HvHq2SIDTcXg6ap0v4QgD/prince-of-persia-the-lost-crown-mobile-accessibility-spotlight
6. Nintendo Life, where to find your course ID in Super Mario Maker 2: https://www.nintendolife.com/guides/where-to-find-your-course-id-in-super-mario-maker-2
7. Nintendo Life forums, Super Mario Maker 2 level sharing: https://www.nintendolife.com/forums/nintendo-switch/super_mario_maker_2_level_sharing?start=1180
8. Digital Trends, Super Mario Maker 2 review: https://www.digitaltrends.com/game-reviews/super-mario-maker-2-review/
9. Ludo guide, Geometry Dash: sharing your level IDs: https://www.ludo.guide/guide/geometry-dash/the-editor-level-creation/sharing-your-level-ids-search
10. Geometry Dash Creator School (Discord): https://discord.com/servers/414295025883545600
11. Wikipedia, Toca Boca: https://www.wikipedia.com/wiki/Toca_Boca
12. Kidscreen, "Toca talks: why freedom is best for kids and apps": https://kidscreen.com/?p=49360
13. Tampere PlayLab, Toca Boca World review: https://blogs.tuni.fi/playlab/game-reviews/toca-boca-world-a-whole-new-level-of-dollhouse/
14. Nintendo World Report, Super Mario Run review: https://www.nintendoworldreport.com/review/43802
15. GameSpot, Super Mario Run review: https://www.gamespot.com/reviews/super-mario-run-review/1900-6416589/
16. Game Informer, Super Mario Run review: https://gameinformer.com/games/super_mario_run/b/ios/archive/2016/12/15/super-mario-run-iphone-game-informer-review.aspx
17. TouchArcade forum, Rayman Adventures thread: https://toucharcade.com/community/threads/266069
18. TouchArcade, Rayman Adventures review: https://toucharcade.com/2015/12/11/rayman-adventures-review/
19. Pocket Gamer, Leo's Fortune review: https://www.pocketgamer.com/leos-fortune/review/
20. Engadget, Leo's Fortune review: https://www.engadget.com/2014-05-30-leos-fortune-review-gold-stache.html
21. CGMagazine, Alto's Odyssey review: https://www.cgmagonline.com/review/game/altos-odyssey-review/
22. App Store, Alto's Odyssey: https://apps.apple.com/app/1182456409
23. Ypulse, "Kids today want to play offline on their own" (Aug 2025): https://www.ypulse.com/newsfeed/2025/08/12/kids-today-want-to-play-offline-on-their-own-but-their-parents-have-to-let-them/
24. Geek Culture, digital multiplayer games to play with your family (June 2025): https://geekculture.co/?p=317586
25. Pocket Gamer, best local multiplayer games on the same device: https://www.pocketgamer.com/ios/best-local-multiplayer-games-same-device
26. Lingokids, 2026 Interactive Entertainment Report: https://lingokids.com/press/2026-interactive-entertainment-report-lingokids
27. The Toy Association, 2025 Trend Hunter report: https://toyassociation.org/PressRoom2/News/2025_News/latest-trend-hunter-report-highlights-whats-new-in-kids-and-play.aspx
28. Google Families Help, get started with Family Link: https://support.google.com/families/answer/7101025?hl=en
29. Google Families Help, manage your child's screen time: https://support.google.com/families/answer/7103340?hl=en
30. Qustodio annual report 2025: https://www.qustodio.com/lost-in-the-scroll
31. Kidscreen, Mattel research on kids' play: https://kidscreen.com/?p=221498
32. Play Console Help, Families policies: https://support.google.com/googleplay/android-developer/answer/9893335?hl=en
33. Play Console Help, user-generated content policy: https://support.google.com/googleplay/android-developer/answer/9876937
34. Play Console Help, target audience and app content: https://support.google.com/googleplay/android-developer/answer/9867159?hl=en
35. Google API Services User Data Policy: https://developers.google.com/terms/api-services-user-data-policy
36. Android Developers, Play Games quality guidelines (Level Up): https://developer.android.com/games/guidelines?hl=en
37. Android Developers, Play Games Services data collection: https://developer.android.com/games/pgs/data-collection
38. Federal Register, COPPA Rule (22 Apr 2025): https://www.federalregister.gov/documents/2025/04/22/2025-05904/childrens-online-privacy-protection-rule
39. Toy Association, updated COPPA rule requirements take effect 22 April (2026): https://www.toyassociation.org/PressRoom2/News/2026-News/updated-coppa-rule-requirements-take-effect-april-22.aspx
40. ICO Children's Code, standard 13, nudge techniques: https://ico.org.uk/for-organisations/uk-gdpr-guidance-and-resources/childrens-information/childrens-code-guidance-and-resources/age-appropriate-design-a-code-of-practice-for-online-services/13-nudge-techniques/
