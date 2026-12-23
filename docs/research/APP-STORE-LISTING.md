# App Store listing: draft for the owner (#38)

Drafted 2026-12-23 (#38, part of epic #25, decisions 7, 9, 16 and 17). **Status: draft.** Nothing
here is in App Store Connect yet. The owner reviews it, then enters it. The text between the `text`
fences is what goes into App Store Connect, copied exactly. Every limited field has its count next
to it (Unicode characters and UTF-8 bytes; the text is plain ASCII, so the two are equal). Recount
after any edit.

The Play listing this follows is [`store/listing.md`](../../store/listing.md) (#141). Its rules hold
here too: no emoji, no ALL-CAPS for emphasis, no ranking or award claims, no price figure, no other
game, brand or character names, nothing that pushes a child to buy, no Supporter Pack
(`SupporterPack.ON_SALE = false`, `engine/src/commonMain/kotlin/com/jaypetez/byrdman/billing/SupporterPack.kt:30`),
and no privacy promise beyond the privacy policy and the App Privacy answers. On iOS the store is
always "the App Store" and the account "the Apple Account" (App Review 2.3.10 rejects names of other
platforms; `StoreBrand`).

## Apple's rules, checked 2026-12-23

Sources at the end ([A1] to [A7]). Read on the web on 2026-12-23.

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
Play with touch, or connect a game controller (Xbox, PlayStation or MFi) or a keyboard. The touch buttons step aside while you use a controller. On iPad the game fills the screen, and it works in a resized window too.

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

**3,261 characters, 3,261 bytes.** The Play description
(`store/listing.md`) with these changes for iOS:

- "Google Play" is "the App Store" (twice).
- New **Touch, controller or keyboard** paragraph. Pads with Apple's extended gamepad profile (Xbox,
  PlayStation, MFi) and hardware keyboards (`iosApp/Byrdman/Controllers.swift:7-13`,
  `iosApp/Byrdman/Info.plist` `GCSupportedGameControllers`). The touch buttons hide while a keyboard
  or controller is in use (`engine/src/commonMain/kotlin/com/jaypetez/byrdman/host/GameHost.kt:725-734`).
  Resizable iPad windows (#25 decision 14; `Info.plist` has no `UIRequiresFullScreen`).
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
platformer,runner,side scroller,bird,pixel,retro,boss,adventure,offline,daily challenge,endless
```

**95 bytes (95 characters), 11 keywords**, each more than two characters, comma-separated with no
spaces after the commas (spaces would count against the 100). None repeats the name ("Byrdman",
"run", "jump"), and none is another game, brand, company or trademark [A2], [A3] 2.3.7. Every word
describes the build: "offline" (`IosNoNetworkTest`), "daily challenge" and "endless" (free modes),
"pixel" and "retro" (the pixel art and the bitmap font, #31).

## What's New (version 1.0)

```text
The first release on iPhone and iPad. Byrdman runs, jumps and slides through ten worlds, with touch, a game controller or a keyboard.
```

**133 characters, 133 bytes.** App Store Connect doesn't show this field for the first version [A2],
so there is nothing to enter for 1.0. Kept for reference; the first update (1.0.1) needs its own
text, saying what changed.

## URLs and contact

| Field | Value | Notes |
|---|---|---|
| Privacy policy URL | `https://jaypetez.github.io/work/byrdman/privacy/` | The same as Play and as the game's own link (`engine/src/commonMain/kotlin/com/jaypetez/byrdman/ui/PrivacyLink.kt:9`). **As fetched on 2026-12-23 the page says nothing about iPhone, iPad, Apple or StoreKit**: it needs the iOS paragraph #25's table asks for (StoreKit in place of Play Billing; Apple's purchase handling) before submission. The fix is in the site repo; run `/privacy-policy-review` after. |
| Support URL | `https://jaypetez.github.io/work/byrdman/` **after** the owner adds the support email to that page | Apple requires the support URL to lead to contact details [A2]. As fetched on 2026-12-23 the game page has no email and describes the game as Android only. Until it is updated, the privacy page is the only page with `byrdman.support@gmail.com` on it, so it would be the fallback support URL. |
| Marketing URL (optional) | `https://jaypetez.github.io/work/byrdman/`, or blank | |
| Support email shown in the store and to App Review | `byrdman.support@gmail.com` | The only email allowed in this repo. |
| Copyright | the year and the owner's legal name or brand | Entered by the owner; not written here. |
| User privacy choices URL (optional) | blank | Nothing is collected, so there are no choices to offer [A5]. |

## Category and the Kids Category age band

- **Primary category: Games**; subcategories (one or two): **Action**, plus **Adventure** or
  **Family** if the owner wants a second (Play uses Game > Action).
- **Made for Kids: Yes, ages 9-11** (#25 decision 7). It is chosen in the age rating form, under
  "Age Categories and Override", and is offered only if the calculated rating is 4+ or 9+ [A4].

Why 9-11 (from `docs/research/IOS.md` §5 and the build):

- Apple's Kids Category has one band, picked once [A6]. Play declares a mixed audience of 6-8 up to
  16-17; 9-11 is the band the later worlds fit (bosses with patterns to learn, timed hazards, the
  Clockwork Tower), where 6-8 would undersell them.
- The expected rating (below) is 9+, from mild cartoon violence. A 9+ app listed for 6-8 year olds
  would contradict its own rating; 9-11 matches it.
- The grown-up check asks two-digit sums and times tables up to 9 x 9 (`ParentGate.kt`). That is easy
  for many 9-11 year olds; Apple sets no bar beyond "adult-level tasks" [A6]. The fallback, if App
  Review objects, is ready: `ParentGate.Questions.HARD` through `IOS_QUESTIONS`
  (three-digit sums, or sums written in words).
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
| In-App Controls | Age Assurance | No | No age question, no declared-age API, no age estimation anywhere in the iOS sources. |
| Capabilities | Unrestricted Web Access | No | No browser or web view in the app (`IosNoNetworkTest` rule "a web view"). The only link out, the privacy policy, opens Safari after the grown-up check (`engine/src/iosMain/kotlin/com/jaypetez/byrdman/ios/IosGame.kt:132`). |
| Capabilities | User-Generated Content | No | Nothing a player makes is shared; the ghost of your best run stays on the device. |
| Capabilities | Social Media | No | No accounts, no sharing, no feeds. |
| Capabilities | Messaging and Chat | No | No chat, no online play, no network code of our own (`IosNoNetworkTest`). |
| Capabilities | Shared Location | No | No location API; `Info.plist` asks for no location permission. |
| Capabilities | Advertising | No | No ad SDK; `IosNoNetworkTest` bans ad attribution and the advertising identifier. |
| Mature Themes | Profanity or Crude Humor | None | All text is in `iosApp/Byrdman/Localizable.xcstrings` (English); none of it is crude. |
| Mature Themes | Horror/Fear Themes | None | Cartoon bosses (a giant bat, a UFO); Night City and the Halloween event are hats and decorations, not dread. Play's IARC answer was No. |
| Mature Themes | Alcohol, Tobacco, or Drug Use or References | None | None in the game. |
| Mature Themes | Dating and Relationships | No | None. |
| Medical or Wellness | Medical or Treatment Information | None | None. |
| Medical or Wellness | Health or Wellness Topics | No | None. |
| Sexuality or Nudity | Mature or Suggestive Themes; Sexual Content or Nudity; Graphic Sexual Content and Nudity | None | None. |
| Violence | Cartoon or Fantasy Violence | **Infrequent (mild)** | Byrdman throws seeds at pixel-art critters and bosses (DESIGN.md "Seeds are the way to fight"). A hit critter vanishes in a small purple puff (`GameEvent.DEFEAT`, `engine/src/commonMain/kotlin/com/jaypetez/byrdman/GameRenderer.kt:724`); no blood, no injury shown, no human victims, and every critter can be dodged instead. Play's IARC answer: cartoon violence, Yes. **"Frequent" would make it 13+, and Made for Kids would not be offered** [A4], [A7]. |
| Violence | Realistic Violence; Prolonged Graphic or Sadistic Realistic Violence | None | Nothing realistic. |
| Violence | Guns or Other Weapons | **Infrequent** | No guns. But there are cartoon cannons that fire cannonballs, spinning saws and swinging spiked balls as hazards (DESIGN.md "Shooters", hazards). Apple's definition covers "objects that may cause bodily harm" [A7], so "Infrequent" is the honest answer; it adds nothing above the 9+ that the violence answer already gives. |
| Chance-Based Activities | Gambling | No | No real-money betting. |
| Chance-Based Activities | Simulated Gambling | None | No slots, cards or wheels. |
| Chance-Based Activities | Contests | **None** (see the note below) | Apple's definition is events where "users compete with one another" [A7]. Byrdman has no online play, no shared leaderboard; best times and the ghost are the player's own, on the device. |
| Chance-Based Activities | Loot Boxes | No | Full Flight is one fixed unlock; coins are earned only by playing and buy fixed items in the shop; nothing random is sold. |
| Age Categories and Override | | **Made for Kids, 9-11** | See above. |
| Age Suitability URL (optional) | | blank | |

**Expected result: 9+** (from the cartoon violence and weapons answers). If App Store Connect
calculates anything higher, stop and find the answer that drove it: above 9+, Made for Kids isn't
offered.

Notes for the owner:

- **Parental Controls.** Apple's definition includes tools that restrict "making purchases" [A7], so
  "Yes" is arguable; ticking it doesn't raise the rating (4+ may include it). The draft says No
  because the check isn't something a parent sets up. Either is defensible; the owner picks.
- **Contests.** Apple's definition also mentions "the achievement of personal goals" (missions,
  achievements, stars). The draft reads the definition's lead ("compete with one another") and says
  None. If the owner reads it the other way, **Infrequent** keeps 4+ for this question; **Frequent
  would make it 13+** and end the Kids Category.

## App Privacy ("nutrition label")

In App Store Connect: App Privacy > Get Started [A5].

| Question | Answer | Evidence |
|---|---|---|
| Do you or your third-party partners collect data from this app? | **No, we do not collect data from this app** (shown on the product page as **Data Not Collected**) | Below. |
| Tracking | Not asked after "No". The app doesn't track | `iosApp/Byrdman/PrivacyInfo.xcprivacy:11-14` (`NSPrivacyTracking` false, no tracking domains). |
| Privacy policy URL | `https://jaypetez.github.io/work/byrdman/privacy/` | Needs its iOS paragraph first (URLs, above). |

Why "Data Not Collected" is true, and differs from Play's case:

1. **Our code sends nothing.** `engine/src/jvmTest/kotlin/com/jaypetez/byrdman/IosNoNetworkTest.kt:20-73`
   scans every Swift file in `iosApp/Byrdman` and every Kotlin file in `engine/src/iosMain` for a
   network API (line 23), a device or advertising identifier (26), tracking or ad attribution (27), an
   account token sent with a purchase (`appAccountToken`, 22), web views, loading from a URL, and
   logging; the only allowed lines are the privacy link and a test-only frame-time readout. It runs in
   CI's `:engine:jvmTest`.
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
   sees payment details or an account identifier. The only purchase data the app holds is StoreKit's
   on-device answer (the product id and transaction id) and, while an Ask to Buy request waits, a
   timestamp in a local file left out of backup (`StoreKitStore.swift:261-278`); none of it leaves the
   device. Apple: "You are not responsible for disclosing data collected by Apple", and payment
   details entered outside the app are not collected [A5].
5. **Crash reports** that a user chooses to share with developers go through Apple (App Store Connect
   and Xcode Organizer); the app has no crash SDK. They are Apple's collection, not ours.
6. **Saves stay on the device.** Progress, settings and ghosts are local files and UserDefaults;
   iCloud sync is parked (#39). If #39 is ever built, re-answer this form.

Unlike Android: on Play the answer "No" was a judgment call, because Google's Play Billing Library
uploads its own diagnostics from inside the app (`docs/research/DATA-SAFETY.md`). StoreKit is part of
iOS, not a library bundled in the app, and Apple says plainly that its collection is not the
developer's to disclose. So on iOS the answer needs no such call.

Re-check before submitting: the built app's upload warnings in App Store Connect (a missing
required-reason API), and that `IosNoNetworkTest` is still green on the commit being uploaded.

## What the owner still decides or enters

- [ ] Approve or edit the subtitle, promotional text, description and keywords above.
- [ ] The EU and UK BIRDMAN mark (#12) before an EU or UK release: the name is the same as Play's.
- [ ] Parental Controls (No or Yes) and Contests (None or Infrequent): the two judgment calls above.
- [ ] Cartoon violence **Infrequent**: confirm it; "Frequent" loses the Kids Category.
- [ ] Add the iOS paragraph to the privacy policy (site repo), then `/privacy-policy-review`.
- [ ] Add the support email (and iOS) to `https://jaypetez.github.io/work/byrdman/`, or use the
  privacy page as the support URL.
- [ ] Family Sharing for `full_flight` (on or off) in App Store Connect; the description says nothing
  about it either way.
- [ ] Second subcategory (Adventure, Family, or none).
- [ ] Copyright line, the EU Digital Services Act trader details (from the private notes, never here),
  and the App Review contact details.
- [ ] Screenshots: iPhone 6.9-inch and iPad 13-inch sets (the screenshot job, #38), free content
  preferred as on Play, nothing that shows a price, and every image fit for 4+ (2.3.8).
- [ ] Run `/kids-compliance` on the final text and answers before submitting.

## Sources

Read 2026-12-23.

- [A1] App Store Connect Help, App information (name, subtitle, privacy policy URL, category, Made for Kids): https://developer.apple.com/help/app-store-connect/reference/app-information/app-information
- [A2] App Store Connect Help, Platform version information (promotional text, description, keywords, What's New, support URL): https://developer.apple.com/help/app-store-connect/reference/app-information/platform-version-information
- [A3] App Review Guidelines (1.3 Kids Category, 2.3.7, 2.3.8, 2.3.10, 5.1.4): https://developer.apple.com/app-store/review/guidelines/
- [A4] App Store Connect Help, Set an app age rating (Age Categories and Override; Made for Kids only at 4+ or 9+): https://developer.apple.com/help/app-store-connect/manage-app-information/set-an-app-age-rating
- [A5] App privacy details on the App Store (definition of collect; Apple's data; payments): https://developer.apple.com/app-store/app-privacy-details/ and App Store Connect Help, Manage app privacy: https://developer.apple.com/help/app-store-connect/manage-app-information/manage-app-privacy
- [A6] Apple Developer, Kids apps (age bands, parental gates): https://developer.apple.com/app-store/kids-apps/
- [A7] App Store Connect Help, Age ratings values and definitions: https://developer.apple.com/help/app-store-connect/reference/app-information/age-ratings-values-and-definitions
- The game's own pages, fetched 2026-12-23 to check the support and privacy URLs: https://jaypetez.github.io/work/byrdman/ and https://jaypetez.github.io/work/byrdman/privacy/

## Decision

Owner, 2026-12-23: draft the #38 listing text, age rating answers and App Privacy answers for review;
nothing submitted. The draft keeps the Play title, lists the game in Games with Made for Kids 9-11
(#25 decision 7), answers the age rating for an expected **9+** (cartoon violence infrequent or mild),
and answers App Privacy **No data collected**. Open points for the owner are in the list above.
