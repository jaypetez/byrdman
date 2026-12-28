# App Store listing: draft for the owner (#38)

Drafted 2026-12-23 (#38, part of epic #25, decisions 7, 9, 16 and 17). **Status: draft.** Nothing
here is in App Store Connect yet. The owner reviews it, then enters it. The text between the `text`
fences is what goes into App Store Connect, copied exactly. Every limited field has its count next
to it (Unicode characters and UTF-8 bytes; the text is plain ASCII, so the two are equal). Recount
after any edit.

The Play listing this follows is [`store/listing.md`](../../store/listing.md) (#141). Its rules hold
here too: no emoji, no ALL-CAPS for emphasis, no ranking or award claims, no price figure, no other
game, brand or character names (one exception: the description names the controllers it works with,
Xbox, PlayStation and MFi, as Apple itself does; that is naming compatible hardware, not borrowing a
brand), nothing that pushes a child to buy, no Supporter Pack
(`SupporterPack.ON_SALE = false`, `engine/src/commonMain/kotlin/com/jaypetez/byrdman/billing/SupporterPack.kt:30`),
and no privacy promise beyond the privacy policy and the App Privacy answers. On iOS the store is
always "the App Store" and the account "the Apple Account" (App Review 2.3.10 rejects names of other
platforms; `StoreBrand`).

## Apple's rules, checked 2026-12-23

Sources at the end ([A1] to [A11]). Read on the web on 2026-12-23 ([A9] to [A11] on 2026-12-27).

| Field or rule | Apple's limit or rule | Source |
|---|---|---|
| Name | 2 to 30 characters. Editable until the app is submitted; later only with a new version | [A1], [A3] 2.3.7 |
| Subtitle | at most 30 characters; standard metadata rules, no other apps, no unverifiable claims | [A1], [A3] 2.3.7 |
| Promotional text | at most 170 characters; can be changed at any time without a new submission | [A2] |
| Description | at most 4,000 characters, plain text, no HTML | [A2] |
| Keywords | at most **100 bytes**; each keyword more than two characters; don't repeat the app or company name; no names of other apps or companies | [A2], [A3] 2.3.7 |
| What's New | at most 4,000 characters; **not shown for the first version**, required for every later one | [A2] |
| Support URL | required; must lead to real contact details (an email, address or phone) as local law requires | [A2] |
| Privacy policy URL | required for iOS apps | [A1], [A5] |
| Metadata and prices | no prices in the name, subtitle, screenshots or previews; no trademarked or popular app names in keywords | [A3] 2.3.7 |
| "For Kids" wording | reserved for the Kids Category; screenshots and icons must suit 4+ even if the app is rated higher | [A3] 2.3.8, 5.1.4 |
| Kids Category | age bands: 5 and under, 6-8, 9-11. No links out, purchases or other distractions except behind a parental gate ("adult-level tasks"); no personal or device information to third parties; no third-party analytics or advertising | [A3] 1.3, [A6] |
| Made for Kids | offered **only when the calculated age rating is 4+ or 9+**. Can't be changed after App Review approves it; every later update must follow the Kids rules | [A1], [A4] |
| Age rating tiers | 4+, 9+, 13+, 16+, 18+. 9+ includes "infrequent or mild cartoon or fantasy violence" and infrequent guns or other weapons; 13+ includes frequent cartoon or fantasy violence, frequent weapons and frequent contests | [A7] |
| App Privacy | "collect" means sending data off the device where you or your partners can keep it longer than the request needs. "You are not responsible for disclosing data collected by Apple." Payment details entered outside the app that the developer never sees are not collected. Data handled only on the device is not collected | [A5] |

## Name (30 characters)

```text
Byrdman: Run and Jump
```

**21 characters, 21 bytes.** The same title as on Play (`docs/PUBLISHING.md`, Decisions). The EU and
UK BIRDMAN mark (#12, `docs/research/NAME-CLEARANCE.md`) is still the owner's decision, and it covers
this listing as much as Play's: decide it before the App Store release in the EU or the UK. No new
title is proposed here.

## Subtitle (30 characters)

```text
Ten worlds, a boss in each
```

**26 characters, 26 bytes.** Plain facts of the game (ten worlds, `ui/Words.kt` `WORLD_NAMES`; a boss
stage at x-5 in each). Words in the name and subtitle are searched, so it avoids repeating "run" and
"jump". Other drafts, if the owner prefers: `A round bird's ten-world run` (28) or
`Run, jump and slide, no ads` (27; repeats name words, and "no ads" is already in the description).

## Promotional text (170 characters)

```text
A round bird in a red scarf runs, jumps and slides through ten worlds. Play with touch, a game controller or a keyboard, on iPhone and iPad. No ads, no account.
```

**160 characters, 160 bytes.** Every claim is in the build: controllers and keyboards (#37,
`iosApp/Byrdman/Controllers.swift:7-13`), one universal app (`iosApp/project.yml:55`,
`TARGETED_DEVICE_FAMILY: "1,2"`), no ads and no account (`IosNoNetworkTest`). It can be changed later
without a new build.

## Description (4,000 characters)

```text
One price. No ads, no subscription, nothing else to buy.
Training, Worlds 1 and 2 and the first stage of World 3 are free to play. One purchase through the App Store, Full Flight, opens the rest of the worlds, in order as you beat each boss, plus the ending and remix.

Byrdman is a round bird in a red scarf who can't quite fly. He runs on his own, and you help him over everything in the way.

Tap to jump. Hold to jump higher. Tap again in the air to double jump. Swipe down to slide under low ceilings, and swipe right to throw a seed at walls that crumble and at the critters in your path. Every critter can be dodged without seeds too.

Touch, controller or keyboard
Play with touch, or connect a game controller (Xbox, PlayStation or MFi) or a keyboard. The touch buttons step aside while you use a controller. On iPad it fills the screen in landscape, and plays in portrait and in a resized window too.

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

iPhone and iPad
One app for both. Full Flight bought on one opens on the other with the same Apple Account. Your progress is kept on each device.

What's free and what costs money
Training and Worlds 1 and 2, with their bosses, are free to play, and so is the first stage of World 3, Snowy Peaks. So are Endless, the daily challenge, the shop and the seasonal events. The rest of World 3, Worlds 4 to 10, the ending and remix are one one-time purchase called Full Flight, through the App Store, which shows the price where you live. You pay once, and there is nothing else to buy. A grown-up check (a sum or a times-table question typed on a number pad) comes before the game shows any real-money price, and the purchase screen never opens by itself. There are no ads.
```

**3,281 characters, 3,281 bytes.** The Play description
(`store/listing.md`) with these changes for iOS:

- "Google Play" is "the App Store" (twice).
- New **Touch, controller or keyboard** paragraph. Pads with Apple's extended gamepad profile (Xbox,
  PlayStation, MFi) and hardware keyboards (`iosApp/Byrdman/Controllers.swift:7-13`,
  `iosApp/Byrdman/Info.plist` `GCSupportedGameControllers`). The touch buttons hide while a keyboard
  or controller is in use (`engine/src/commonMain/kotlin/com/jaypetez/byrdman/host/GameHost.kt:725-734`).
  On iPad, landscape fills the screen; portrait, or any window taller than 4:3, shows the 4:3 game
  across the full width with themed bars above and below (`engine/src/commonMain/kotlin/com/jaypetez/byrdman/ui/Viewport.kt:3-10,22`;
  #25 decision 14). Resizable windows: `Info.plist` allows every iPad orientation and has no
  `UIRequiresFullScreen`.
- New **iPhone and iPad** paragraph: one universal app, Full Flight follows the Apple Account
  (StoreKit's `Transaction.currentEntitlements`, `iosApp/Byrdman/StoreKitStore.swift:214-248`), saves
  stay on each device (#25 decision 16; iCloud sync is parked, #39). It does **not** mention Family
  Sharing: that is an App Store Connect switch on the product, and the owner hasn't decided it.
- The grown-up check line is unchanged: the iOS build asks the same questions as Android
  (`ParentGate.IOS_QUESTIONS = Questions.STANDARD`,
  `engine/src/commonMain/kotlin/com/jaypetez/byrdman/ui/ParentGate.kt:46`), and the check comes before
  any price (#32, `NoPriceBeforeGateTest`). If App Review asks for a harder check and `HARD` is
  switched on, change "a sum or a times-table question" to "a three-digit sum, or a sum written in words".
- No "for kids" wording. The Kids Category would allow it (2.3.8), but nothing needs it, and the
  text stays the same as Play's, which can't use it.

## Keywords (100 bytes)

```text
platformer,runner,side scroller,bird,pixel,retro,adventure,offline,daily challenge,endless
```

**90 bytes (90 characters), 10 keywords**, each more than two characters, comma-separated with no
spaces after the commas (spaces would count against the 100). No keyword word repeats a word of the
name ("Byrdman", "run", "and", "jump") or of the subtitle ("ten", "worlds", "a", "boss", "in",
"each"), since Apple already searches both; "boss" was dropped for that reason. None is another game, brand, company or trademark [A2], [A3] 2.3.7. Every word
describes the build: "offline" (`IosNoNetworkTest`), "daily challenge" and "endless" (free modes),
"pixel" and "retro" (the pixel art and the bitmap font, #31).

## What's New (version 1.0)

```text
The first release on iPhone and iPad. Byrdman runs, jumps and slides through ten worlds, with touch, a game controller or a keyboard.
```

**133 characters, 133 bytes.** App Store Connect doesn't show this field for the first version [A2],
so there is nothing to enter for 1.0. Kept for reference; the first update (1.0.1) needs its own
text, saying what changed.

## In-app purchase: Full Flight (#35)

Entered in App Store Connect under In-App Purchases, not with the listing. A draft like the rest:
the owner approves it.

| Field | Value | Limit |
|---|---|---|
| Type | Non-Consumable | |
| Reference name | `Full Flight` (only the owner sees it) | 64 |
| Product ID | `full_flight` (exact and permanent: the app looks for this id) | 100 |
| Price | $4.99 USD base; the app shows the price StoreKit returns | |
| Display name | `Full Flight` (11) | 2 to 30 |
| Description | `Rest of World 3, Worlds 4-10, ending, remix.` (44) | 45 |
| Review notes | The text below (673) | 4,000 |

Review notes (the same path as Play's App access text, `docs/PUBLISHING.md`; they say stages still open
in order, or a reviewer on a new install could think the purchase opened nothing):

```text
On the title screen tap PLAY. On the world map go to World 3 and tap a stage card marked ASK A GROWN-UP (3-2 or later; 3-1 is not part of the purchase). Answer the grown-up check on the number pad and tap OK. The Full Flight screen opens: tap BUY FOR (the price). After buying, the ASK A GROWN-UP tags are gone and Settings > DATA shows FULL FLIGHT: UNLOCKED. Stages still open in order, as the Full Flight screen says before buying: on a new install World 3 stays closed until the World 2 boss stage (2-5) is beaten, and each world's boss opens the next. To restore: Settings > DATA > RESTORE PURCHASE, or RESTORE on the Full Flight screen (both after the grown-up check).
```

- **Submit it with version 1.0.** Apple requires the first non-consumable to go in with a new app
  version: add both to the same submission before Submit for Review [A11].
- Play's description ("Unlocks the rest of World 3 (its first stage is free), Worlds 4 to 10, the ending and
  remix. One-time purchase.") is too long for Apple's field, so this says the same in fewer words: it
  doesn't promise anything that is already free. The game's own panel gives the full text before BUY.
- The limits come from App Store Connect Help [A9], read through a page summary on 2026-12-27. Check them
  against the form. Apple's product-page guide gives 35 and 55 characters for a promoted purchase [A10];
  the text above fits both.
- A review screenshot of the purchase panel is required. It is for App Review only.
- **Family Sharing can't be turned off once it is on** [A9]: decide it first (owner's list, below).

## URLs and contact

| Field | Value | Notes |
|---|---|---|
| Privacy policy URL | `https://jaypetez.github.io/work/byrdman/privacy/` | The same as Play and as the game's own link (`engine/src/commonMain/kotlin/com/jaypetez/byrdman/ui/PrivacyLink.kt:9`). **As fetched on 2026-12-23 the page says nothing about iPhone, iPad, Apple or StoreKit**: it needs the iOS paragraph that `docs/research/IOS.md` §5 asks for (the 5.1.4 row) before submission; the full list of what it must cover is under [The privacy policy's iOS paragraph](#the-privacy-policys-ios-paragraph). The fix is in the site repo; run `/privacy-policy-review` after. |
| Support URL | `https://jaypetez.github.io/work/byrdman/` **after** the owner adds the support email to that page | Apple requires the support URL to lead to contact details [A2]. As fetched on 2026-12-23 the game page has no email and describes the game as Android only. Until it is updated, the privacy page is the only page with `byrdman.support@gmail.com` on it, so it would be the fallback support URL. |
| Marketing URL (optional) | `https://jaypetez.github.io/work/byrdman/`, or blank | |
| Support email shown in the store and to App Review | `byrdman.support@gmail.com` | The only email allowed in this repo. |
| Copyright | the year and the owner's legal name or brand | Entered by the owner; not written here. |
| User privacy choices URL (optional) | blank | Nothing is collected, so there are no choices to offer [A5]. |

### The privacy policy's iOS paragraph

The live policy (fetched 2026-12-23) speaks only of Android phones, Google Play and the Play Billing
Library's diagnostics. Before submission it needs an iOS paragraph (`docs/research/IOS.md` §5, the
5.1.4 row) that says:

- The game is on iPhone and iPad too, as one app.
- **iCloud Backup and device transfer** (Apple's, if the player has them on) can copy the game save
  and the best-run ghosts, as Android's backup does, but **not** the Full Flight unlock note or the
  grown-up check's state: those files are marked excluded from backup
  (`engine/src/iosMain/kotlin/com/jaypetez/byrdman/ios/IosPlatform.kt:98,112-134`). On a new device the
  purchase is checked again with the App Store.
- **No billing diagnostics on iOS**: StoreKit is part of iOS, and no billing library in the app sends
  reports (unlike the Play Billing Library on Android).
- **Crash reports**: Apple's opt-in "Share with App Developers" crash reports, which Apple shows the
  developer in App Store Connect and Xcode.
- **TestFlight** (before the first external build, #38): Apple automatically collects adult testers' crash
  logs and usage, with device details, and shares them with the developer; testers can't opt out. Feedback
  adds screenshots, comments and more device details, and an email invitation adds a name and email. Say how
  long the developer keeps these and how to ask for deletion: Apple's TestFlight data page
  (https://www.apple.com/legal/privacy/data/en/test-flight/, read 2026-12-27) sends testers to this policy
  for that.
- **App Store Connect sales records**: Apple keeps order records and shows the developer sales and
  refund reports; the developer can't delete them.
- **Made for Kids, ages 9-11**: the App Store lists the game in its Kids Category.
- **Ask to Buy and refunds go through Apple**: a child's purchase request goes to the family
  organiser; refunds are asked for from Apple, and the game locks Full Flight again when Apple says
  it was refunded.
- Apple named as the party for each of these, in the list of who handles what, beside Google.

## Category and the Kids Category age band

- **Primary category: Games**; subcategories (one or two): **Action**, plus **Adventure** or
  **Family** if the owner wants a second (Play uses Game > Action).
- **Made for Kids: Yes, ages 9-11** (#25 decision 7). It is chosen in the age rating form, under
  "Age Categories and Override", and is offered only if the calculated rating is 4+ or 9+ [A4].

Why 9-11 (from `docs/research/IOS.md` §5 and the build):

- Apple's Kids Category has one band, picked once [A6]. Play declares a mixed audience of 6-8 up to
  16-17; 9-11 is the band the later worlds fit (bosses with patterns to learn, timed hazards, the
  Clockwork Tower), where 6-8 would undersell them.
- The expected rating (below) is 9+, from infrequent cartoon violence. A 9+ app listed for 6-8 year olds
  would contradict its own rating; 9-11 matches it.
- The grown-up check asks two-digit sums and times tables up to 9 x 9 (`ParentGate.kt`). That is easy
  for many 9-11 year olds; Apple sets no bar beyond "adult-level tasks" [A6]. The fallback, if App
  Review objects, is ready: `ParentGate.Questions.HARD` through `IOS_QUESTIONS`
  (three-digit sums, or sums written in words). #25 decision 8 keeps STANDARD until App Review
  objects; whether to ship 1.0 with HARD instead is on the owner's list below.
- **One-way door:** once approved, Made for Kids can't be changed, and every later update must follow
  the Kids rules, even if the category is dropped [A1], [A3] 1.3. The game is built that way
  already (no ads, no analytics, no network of its own, everything that sells or links out behind the
  check).

## Age rating questionnaire

In App Store Connect: App Information > Age Ratings > Set Up Age Ratings [A4]. Apple's current
sections [A7] are below, each with the answer and why. Apple doesn't define "Infrequent" and
"Frequent"; its rating table says "infrequent **or mild**" (9+) against "frequent **or intense**"
(13+) [A7]. If a question on screen doesn't match a row here, stop and check; don't guess.

| Section | Question | Answer | Why (from the code) |
|---|---|---|---|
| In-App Controls | Parental Controls | **No** (see the note below) | The grown-up check (`ParentGate.kt`) is a gate before buying, restoring, erasing and the one link out; it isn't a setting a parent uses to manage or limit the child's play. |
| In-App Controls | Age Assurance | No | No age question, no declared-age API (no `DeclaredAgeRange` in `iosApp/`), no age estimation anywhere in the iOS sources. Accurate today, but see Texas SB 2420 on the owner's list (#181). |
| Capabilities | Unrestricted Web Access | No | No browser or web view in the app (`IosNoNetworkTest` rule "a web view"). The only link out, the privacy policy, opens Safari after the grown-up check (`engine/src/iosMain/kotlin/com/jaypetez/byrdman/ios/IosGame.kt:132`). |
| Capabilities | User-Generated Content | No | Nothing a player makes is shared; the ghost of your best run stays on the device. |
| Capabilities | Social Media | No | No accounts, no sharing, no feeds. |
| Capabilities | Messaging and Chat | No | No chat, no online play, no network code of our own (`IosNoNetworkTest`). |
| Capabilities | Shared Location | No | No location API; `Info.plist` asks for no location permission. |
| Capabilities | Advertising | No | No ad SDK; `IosNoNetworkTest` bans ad attribution and the advertising identifier. |
| Mature Themes | Profanity or Crude Humor | None | All text is in `iosApp/Byrdman/Localizable.xcstrings` (English); none of it is crude. |
| Mature Themes | Horror/Fear Themes | None | Cartoon bosses (a giant bat, a UFO). Night City (World 7, stages 7-1 to 7-5, `core/levels/stages.txt:416-474`) is a night-time cartoon world and the Halloween event is hats and decorations; neither is played for fright. Play's IARC answer was No. |
| Mature Themes | Alcohol, Tobacco, or Drug Use or References | None | None in the game. |
| Mature Themes | Dating and Relationships | No | None. |
| Medical or Wellness | Medical or Treatment Information | None | None. |
| Medical or Wellness | Health or Wellness Topics | No | None. |
| Sexuality or Nudity | Mature or Suggestive Themes; Sexual Content or Nudity; Graphic Sexual Content and Nudity | None | None. |
| Violence | Cartoon or Fantasy Violence | **Infrequent** (owner decision before submission, see [How often](#how-often-violence-and-weapons)) | Byrdman throws seeds at pixel-art critters and bosses (DESIGN.md "Seeds are the way to fight"). A hit critter vanishes in a small purple puff (`GameEvent.DEFEAT`, `engine/src/commonMain/kotlin/com/jaypetez/byrdman/GameRenderer.kt:724`); no blood, no injury shown, no human victims, and every critter can be dodged instead. Play's IARC answer: cartoon violence, Yes. **"Frequent" would make it 13+, and Made for Kids would not be offered** [A4], [A7], a choice that can't be undone after approval. |
| Violence | Realistic Violence; Prolonged Graphic or Sadistic Realistic Violence | None | Nothing realistic. |
| Violence | Guns or Other Weapons | **Infrequent** (owner decision, as above) | No guns. But there are cartoon cannons that fire cannonballs, spinning saws and swinging spiked maces as hazards (DESIGN.md "Shooters", hazards). Apple's definition covers "objects that may cause bodily harm" [A7], so None isn't honest. Counts under [How often](#how-often-violence-and-weapons). "Frequent" would make it 13+ as well. |
| Chance-Based Activities | Gambling | No | No real-money betting. |
| Chance-Based Activities | Simulated Gambling | None | No slots, cards or wheels. |
| Chance-Based Activities | Contests | **Infrequent** (alternative: None; see the note below) | Apple's definition is events where "users compete with one another" but also "the achievement of personal goals" [A7]: stars, missions, achievements and the daily challenge are personal goals. There's no online play or shared leaderboard; best times and the ghost are the player's own, on the device. Infrequent contests still rate 4+ [A7], so this costs nothing and leaves no room for a mis-rating argument. |
| Chance-Based Activities | Loot Boxes | No | Full Flight is one fixed unlock; coins are earned only by playing and buy fixed items in the shop; nothing random is sold. |
| Age Categories and Override | | **Made for Kids, 9-11** | See above. |
| Age Suitability URL (optional) | | blank | |

**Expected result: 9+** (from the Infrequent cartoon violence and weapons answers). If App Store Connect
calculates anything higher, stop and find the answer that drove it: above 9+, Made for Kids isn't
offered.

Notes for the owner:

- **Parental Controls.** Apple's definition includes tools that restrict "making purchases" [A7], so
  "Yes" is arguable; ticking it doesn't raise the rating (4+ may include it). The draft says No
  because the check isn't something a parent sets up. Either is defensible; the owner picks.
- **Contests.** The draft says **Infrequent**, because Apple's definition includes "the achievement of
  personal goals" (stars, missions, achievements, the daily challenge) and Infrequent still rates 4+.
  The alternative is **None**, reading only the definition's lead ("compete with one another"), since
  nothing is shared between players. **Frequent would make it 13+** and end the Kids Category.

### How often: violence and weapons

Apple's form values are **Infrequent** and **Frequent**: how often, not how intense. "Mild" is not an
option on the form, so the answer must stand on frequency. Counted 2026-12-23 from `core/levels/`
(the 53 stages in `stages.txt` built from `chunks.txt`; Endless, the daily and the 10 bonus stages are
built from the same chunks and are not counted separately). The script parses each stage's chunks
and counts the level letters (`core/levels/README.md`):

| What | Stages with it (of 53) | Total |
|---|---|---|
| Critters a seed can defeat (`b h d q k e p x * - < ,` and the drummer, a backtick; `EntityKind.defeatable`) | 48 | 395 (median 6 a stage, most 25) |
| Boss stages (each boss is beaten only with seeds) | 10 | 10 |
| Cannons (`c`, fire cannonballs; seeds bounce off) | 14 | 36 |
| Saws (`X`, `Z`) | 19 | 43 |
| Maces (`Q`) | 10 | 11 |
| Spikes (`^`, `v`) | 31 | (tiles, not counted as objects) |

A median stage is about 660 tiles, roughly a minute and a half of running, so a typical stage has a
handful of critters, each of which can be dodged instead ("Every critter can be dodged without seeds
too", the Play description). Seeds are the way to fight in most stages and in every boss stage. The case for
Infrequent: the fighting is a small share of play, which is mostly running and jumping, and no
critter has to be fought. The case against: seeds appear in 48 of 53 stages and decide all 10 boss
stages. **This is the owner's decision before submission**, because Frequent makes the rating 13+
and rules out Made for Kids, which can't be undone after approval. #180 collects the counts in more
detail and Play's per-region IARC result for comparison.

## App Privacy ("nutrition label")

In App Store Connect: App Privacy > Get Started [A5].

| Question | Answer | Evidence |
|---|---|---|
| Do you or your third-party partners collect data from this app? | **No, we do not collect data from this app** (shown on the product page as **Data Not Collected**) | Below. |
| Tracking | Not asked after "No". The app doesn't track | `iosApp/Byrdman/PrivacyInfo.xcprivacy:11-14` (`NSPrivacyTracking` false, no tracking domains). |
| Privacy policy URL | `https://jaypetez.github.io/work/byrdman/privacy/` | Needs its iOS paragraph first (URLs, above). |

Why "Data Not Collected" is true, and differs from Play's case:

1. **Our code sends nothing.** `engine/src/jvmTest/kotlin/com/jaypetez/byrdman/IosNoNetworkTest.kt`
   scans every Swift file in `iosApp/Byrdman` and every Kotlin file in `engine/src/iosMain` for a
   network API, a device or advertising identifier, tracking or ad attribution, an account identifier
   (`appAccountToken`, `appTransactionID`), iCloud, Game Center, MetricKit, notifications, web views,
   loading from a URL, and logging; the only allowed lines are the privacy link and a test-only
   frame-time readout. Since #179 it also fails on a Swift package, linked binary or entitlement in
   `project.yml`, a permission prompt (`*UsageDescription`) in `Info.plist`, or a privacy manifest that
   declares anything collected. It runs in CI's `:engine:jvmTest`.
2. **No third-party code.** The Swift shell imports only Apple frameworks (UIKit, Foundation, Metal,
   QuartzCore, AVFoundation, GameController, StoreKit) and the game's own `ByrdmanEngine`
   (the `import` lines of `iosApp/Byrdman/*.swift`). `iosApp/project.yml` declares no Swift packages.
   `ByrdmanEngine` depends only on `:core` and `kotlinx-datetime` (`engine/build.gradle.kts:34-37`),
   neither of which uses the network.
3. **The privacy manifest says the same.** `iosApp/Byrdman/PrivacyInfo.xcprivacy:15-16`:
   `NSPrivacyCollectedDataTypes` is empty. Its required-reason APIs (UserDefaults `CA92.1`, boot time
   `35F9.1`) are used on the device only.
4. **The purchase is Apple's.** Full Flight goes through StoreKit 2
   (`iosApp/Byrdman/StoreKitStore.swift`); the payment is entered in Apple's sheet, and the app never
   sees payment details. StoreKit's objects do carry an Apple Account-scoped id (`appTransactionID`);
   the app **reads, keeps and sends no account identifier**. What it keeps about the purchase, all on
   the device:
   - the unlock state in the unlock file: owned, pending, lapsed, and the count and time of checks that
     found nothing (`engine/src/commonMain/kotlin/com/jaypetez/byrdman/billing/OneTimeProduct.kt:303-353`,
     opened at `engine/src/iosMain/kotlin/com/jaypetez/byrdman/ios/IosGame.kt:119`);
   - while an Ask to Buy request waits, its start time (`StoreKitStore.swift:261-278`);
   - transaction ids, in memory only until the purchase is finished (`StoreKitStore.unfinished`).

   Both files are marked excluded from backup (`engine/src/iosMain/kotlin/com/jaypetez/byrdman/ios/IosPlatform.kt:112-134`,
   wired up at `iosApp/Byrdman/GameViewController.swift:134-135` and `IosGame.kt:428-431`). None of
   it leaves the device. Payment details entered outside the app are not collected [A5].
5. **Apple's own data.** Apple's page says, in full: "If you collect data about your app from Apple
   frameworks or services, you should indicate what data you collect and how you use it. You are not
   responsible for disclosing data collected by Apple." [A5] The app uses no MetricKit and no other
   framework that hands diagnostics to the developer, and no crash SDK. **Crash reports** that a user
   opts to share with developers go through Apple and are shown in App Store Connect and Xcode Organizer.
   The draft reads them as Apple's collection, not ours: they are opt-in, gathered by iOS and aggregated
   by Apple, not sent by the app. TestFlight testers' crash logs and usage are **not** opt-in: Apple
   collects them automatically from the adults invited to test, and shows them to the developer. The draft
   reads those as Apple's collection too. **That reading is
   an owner decision**, recorded the way `docs/research/DATA-SAFETY.md` records #118's on Android:
   revisit it if Apple's guidance says otherwise.
6. **Saves stay on the device.** Progress, settings and ghosts are local files and UserDefaults;
   iCloud sync is parked (#39). If the player has **iCloud Backup** or a device transfer on, iOS can
   copy the save and the ghosts (`IosPlatform.kt:98,120`) to the player's iCloud or new device, but
   not the unlock or the grown-up check (excluded, above). That backup is part of the device and the
   player's Apple Account, run by Apple, not by Byrdman, and the developer cannot see it, so it is not
   collection (the Android policy says the same of Google's backup). If #39 is ever built, re-answer
   this form.

Unlike Android: on Play the answer "No" was a judgment call, because Google's Play Billing Library
uploads its own diagnostics from inside the app (`docs/research/DATA-SAFETY.md`). StoreKit is part of
iOS, not a library bundled in the app, and Apple says plainly that its collection is not the
developer's to disclose. So on iOS the answer needs no such call.

Re-check before submitting: the built app's upload warnings in App Store Connect (a missing
required-reason API), and that `IosNoNetworkTest` is still green on the commit being uploaded.

## What the owner still decides or enters

- [ ] Approve or edit the subtitle, promotional text, description and keywords above.
- [ ] The EU and UK BIRDMAN mark (#12) before an EU or UK release: the name is the same as Play's.
- [ ] Parental Controls (No or Yes) and Contests (Infrequent or None): the two judgment calls above.
- [ ] **Cartoon violence and weapons, Infrequent or Frequent**: decide before submission from the
  counts in [How often](#how-often-violence-and-weapons) (#180). Frequent makes the rating 13+ and
  rules out Made for Kids, for good.
- [ ] Ship 1.0 with `ParentGate.Questions.HARD` (`IOS_QUESTIONS = HARD`), so App Review sees the
  stronger check the first time? #25 decision 8 keeps STANDARD until App Review objects; the
  description's swap text is ready (Description notes).
- [ ] Crash reports read as Apple's collection, not ours (App Privacy point 5): confirm.
- [ ] **Texas SB 2420 (ask counsel, #181).** Apple says new Apple Accounts in Texas are subject to it
  from 2026-06-04: age assurance and parental consent for downloads, in-app purchases and
  "significant changes", with the Declared Age Range API, PermissionKit's Significant Change API,
  `AppStore.ageRatingCode` and a consent-withdrawn server notification [A8]. The app uses none of
  them today. What a no-personal-data Kids app must do is for counsel.
- [ ] Add the iOS paragraph to the privacy policy (site repo; the list under
  [The privacy policy's iOS paragraph](#the-privacy-policys-ios-paragraph)), then `/privacy-policy-review`.
- [ ] Add the support email (and iOS) to `https://jaypetez.github.io/work/byrdman/`, or use the
  privacy page as the support URL.
- [ ] Family Sharing for `full_flight` (on or off) in App Store Connect; the description says nothing
  about it either way.
- [ ] Add `full_flight` to the same submission as version 1.0 [A11].
- [ ] Second subcategory (Adventure, Family, or none).
- [ ] Copyright line, the EU Digital Services Act trader details (from the private notes, never here),
  and the App Review contact details.
- [ ] Screenshots: look at and upload the iPhone 6.9-inch and iPad 13-inch sets in `store/screenshots/ios/`
  (`store/listing.md`, "App Store screenshots"): free content only, no price, fit for 4+ (2.3.8).
- [ ] Run `/kids-compliance` on the final text and answers before submitting.

## Sources

Read 2026-12-23, unless an entry says otherwise.

- [A1] App Store Connect Help, App information (name, subtitle, privacy policy URL, category, Made for Kids): https://developer.apple.com/help/app-store-connect/reference/app-information/app-information
- [A2] App Store Connect Help, Platform version information (promotional text, description, keywords, What's New, support URL): https://developer.apple.com/help/app-store-connect/reference/app-information/platform-version-information
- [A3] App Review Guidelines (1.3 Kids Category, 2.3.7, 2.3.8, 2.3.10, 5.1.4): https://developer.apple.com/app-store/review/guidelines/
- [A4] App Store Connect Help, Set an app age rating (Age Categories and Override; Made for Kids only at 4+ or 9+): https://developer.apple.com/help/app-store-connect/manage-app-information/set-an-app-age-rating
- [A5] App privacy details on the App Store (definition of collect; Apple's data; payments): https://developer.apple.com/app-store/app-privacy-details/ and App Store Connect Help, Manage app privacy: https://developer.apple.com/help/app-store-connect/manage-app-information/manage-app-privacy
- [A6] Apple Developer, Kids apps (age bands, parental gates): https://developer.apple.com/app-store/kids-apps/
- [A7] App Store Connect Help, Age ratings values and definitions: https://developer.apple.com/help/app-store-connect/reference/app-information/age-ratings-values-and-definitions
- [A8] Apple Developer News, "Update for Apps Distributed in Texas" (2026-06-03; Texas SB 2420 from 2026-06-04): https://developer.apple.com/news/?id=sg176nne
- The game's own pages, fetched 2026-12-23 to check the support and privacy URLs: https://jaypetez.github.io/work/byrdman/ and https://jaypetez.github.io/work/byrdman/privacy/
- [A9] App Store Connect Help, In-app purchase information, and Turn on Family Sharing for in-app purchases (read 2026-12-27): https://developer.apple.com/help/app-store-connect/reference/in-app-purchases-and-subscriptions/in-app-purchase-information/ and https://developer.apple.com/help/app-store-connect/configure-in-app-purchase-settings/turn-on-family-sharing-for-in-app-purchases
- [A10] Creating your product page (promoted in-app purchases; read 2026-12-27): https://developer.apple.com/app-store/product-page/
- [A11] App Store Connect Help, Submit an In-App Purchase (read 2026-12-27): https://developer.apple.com/help/app-store-connect/manage-submissions-to-app-review/submit-an-in-app-purchase

## Decision

Owner, 2026-12-23: draft the #38 listing text, age rating answers and App Privacy answers for review;
nothing submitted. The draft keeps the Play title, lists the game in Games with Made for Kids 9-11
(#25 decision 7), answers the age rating for an expected **9+** (cartoon violence and weapons Infrequent, to be
confirmed by the owner before submission),
and answers App Privacy **No data collected**. Open points for the owner are in the list above.
