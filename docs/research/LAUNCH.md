# Launch 1.0: Google Play submission research and decisions

Researched 2026-12-01 for the "Launch 1.0" milestone. The sections are:
- the owner's decisions (§1);
- what Google Play requires of a new kids' game (§2);
- the licence and IP audit (§3);
- the risks most likely to get the app rejected (§4).

Sources are listed at the end, all read on 2026-12-01. Anything not confirmed on a primary source is marked [VERIFY]. This is an engineering summary, not legal advice. The owner does the legal review (#128).

## 1. Owner decisions (2026-12-01)

| # | Decision | Issue | Replaces |
|---|---|---|---|
| 1 | Personal developer account (already approved). | #57 | — |
| 2 | **Worlds 1 and 2 are free.** Full Flight gates World 3 and up. The one-time paywall moves to after the World 2 boss. 2026-12-03 (#277): World 3's first stage (3-1, Snowy Peaks) is free too, a taste; a short glimpse of World 3 comes before the once-only offer, and the Full Flight screen has a trailer. | #130, #277 | "World 1 free" (MONETIZATION.md, 2026-11-27) |
| 3 | **Full Flight costs $4.99 US** (Worlds 3–10 past World 3's free first stage, plus the ending). Google converts it to local prices. | #131 | $3.99 (2026-11-27) |
| 4 | **Supporter Pack removed for launch.** The screen is hidden and the code kept dormant. It may come back after launch. | #132 | $2.99 Supporter Pack (#56) |
| 5 | **The grown-up check becomes a number keypad** with a new question on every retry and a cooldown after 3 misses. | #109 | A 3-button times table |
| 6 | Countries: everywhere except Japan for now. Japan's seller authorization was due 2026-12-01, and missing it holds payments globally [S8]. | #142 | Not recorded before |
| 7 | English at launch. Moving the text into `strings.xml` comes after launch. | #148 | — |
| 8 | The privacy policy lives at `jaypetez.github.io/work/byrdman/privacy` (the public Astro site repo) and is linked from the listing and from inside the game. | #138 | — |
| 9 | Store title "Byrdman: \<subtitle\>": picked 2026-12-03, kept after the free USPTO/EUIPO knockout search. The search: [`NAME-CLEARANCE.md`](NAME-CLEARANCE.md) (2026-12-18). | #140 (here #12) | — |
| 10 | Rename the World 6 boss "The Storm Eagle" to **"The Thunder Hawk"**. Confirmed 2026-12-01: World 3's "The Snow Hawk" stays too (two hawks, snowy and stormy). Shipped in Launch batch 14. | #139 | — |
| 11 | Achievements: pages of 8 (4×2) with arrows, grouped by world, plus a test that the text fits each card. | #133 | A 4-column grid with no paging |
| 12 | Phones and tablets, with `android:appCategory="game"`. | #136 | Phone-only layout checks |
| 13 | Accessibility before launch: colour-blind-safe cues, a bigger-text option, and fixes from the pre-launch report. TalkBack is not planned. | #145, #146, #147 | — |
| 14 | Closed test with 12–15 family and friends testers for 14 days, **after** all polish is done. Widened 2026-12-05: plus adult testers from Reddit tester-swap communities through the Google Group `byrdman-testers` (PR #307; PUBLISHING.md "Google Group and Reddit"). | #144 | — |
| 15 | The store listing text and art are drafted by Claude and approved by the owner. | #141 | — |
| 16 | Opt in to Teacher Approved. | #142 | — |
| 17 | Public support email: `byrdman.support@gmail.com`. The other account details stay as they are. | #142 | — |
| 18 | The owner does the legal review with their own skill. | #128 | Counsel |
| 19 | Order: the deep polish pass first, then build the Launch 1.0 backlog. | — | — |
| 20 | Launch as version 1.0.0, with a versionCode policy and a release checklist (signed AAB, 16 KB pages, pre-launch report). | #143 | — |

### Decisions 2026-12-01 (late)

- Daily date-forward coin farming is allowed (moving the phone's date forward to replay the daily is not blocked).
- Enemy colours stay as they are; #206 is out of the milestone.
- Boss arenas have no time limit (#214).
- Sound follows the media volume, and QUIET ON SILENT defaults to OFF (#212).
- Tester credits say "Jude and Otto" (#151).
- Thunder Hawk stays (#139).
- New boss and ending art is drawn for launch (#164, #169, #207, #224).
- Keyboard and gamepad: gameplay keys only (#171).
- The Giant Crab gets a shell guard, so throw-mashing no longer makes it the shortest fight (#177).
- The privacy page is a PR in the pages repo, merged as a draft pending /legal (#138).

### Decisions 2026-12-03

- **#206 is back in scope** (owner, 2026-12-03): the cannons' and squirrels' dark coat is brightened so they read on bright stages. Replaces "Enemy colours stay as they are" above. Shipped in Launch batch 19: the coat is as bright as 3:1 against its band allows (`art/CritterCoat.kt`).
- **R8 stays off for 1.0** (#262): `release` keeps `isMinifyEnabled = false`. Why: Byrdman has no secrets in code and no size problem (no native code, a small APK), while shrinking adds keep rules for Play Billing and reflection, and a crash only a minified build shows. It can be turned on after launch, with a "release smoke (throwaway key)" run (`/android-verify`, step 5) before any upload. Until then that smoke test checks the unminified release build.
- **A release build never quietly misses a key** (#262): a signed release APK without `BYRDMAN_PLAY_LICENSE_KEY` fails (except a throwaway-key smoke APK, which passes `-PBYRDMAN_RELEASE_SMOKE=true`), and `bundleRelease` fails without the upload key or the licence key. CI compiles the release variant (`:androidApp:compileReleaseKotlin :androidApp:checkReleaseHasNoFakeStore`).
- **The grown-up check keeps its question until it is answered** (#263, overnight, Launch batch 20; the owner hadn't picked one of the issue's two options). Back, going to the background, or killing the app, then reopening asks the same question; any answer, right or wrong, uses it up. Back is not counted as a miss. The open question is kept on the phone with the misses and the wait (the activity's `grown_up_check` prefs, #235), so swiping the app away doesn't draw a new one either (PR #275 review). Why: an easy question can no longer be fished for, without locking out a grown-up who leaves the check by mistake, and without a new way for a child to trigger the 30 s lockout on a parent. Only clearing the app's data (which erases the save too) draws a new one.

## 2. What Google Play requires (and where Byrdman stands)

### Account
- New personal accounts (created after 2023-11-13) must run a **closed test with at least 12 testers opted in for 14 days in a row**, then apply for production access. Google usually reviews the application in 7 days or less [S5].
- The account fee, identity check and device check are done: the owner confirmed the account is approved on #57 (2026-11-30), and PUBLISHING.md's Progress list records it.
- A payments profile is needed before creating in-app products [S6, S13].
- File the tax form (W-9 or W-8BEN) under Payments settings, or payouts can be held [S7].
- Trader status must be declared from November 2026 [S8]; it is already declared.
- **Japan**: seller authorization was due 2026-12-01. Excluding Japan may avoid this for now; confirm in Play Console [VERIFY] [S8, S9].
- The 2026 Android developer verification: Play developers are registered automatically when they create the app [S3, S4].

### App content declarations
- **Privacy policy:**
  - It must be a live, public https web page that works worldwide with no login, and must not be a PDF [S10, S11, S12].
  - It must be linked from the listing **and inside the app** [S10, S11, S12].
  - It is required before the Target audience and Data safety forms [S10, S11, S12].
- **Ads:** No [S10].
- **App access:** Worlds 3–10 (all but World 3's first stage) are behind a purchase, so give reviewers instructions for reaching them. Paid content does count: on 2026-12-04 Play required ticking "provide full access... including paid content" (Sign in details), so reviewers get a Play promo code (PUBLISHING.md "App access instructions") [S10].
- **Content rating (IARC):** answer honestly. Cartoon stomping counts, and there is no user interaction [S14].
- **Target audience:** 6–8, 9–12, 13–15 and 16–17 (PUBLISHING.md). Choosing under-13 groups brings in the Families policy. Review can take 7 days or more. A mismatch between the audience and the art is a common reason for rejection [S11].
- **Families policy:**
  - No AAID or device identifiers from children [S15, S16].
  - Only SDKs approved for children [S15, S16].
  - The app must follow COPPA and GDPR [S15, S16].
  - A neutral age screen is needed only for ads or for SDKs not approved for children; Byrdman uses neither [S15, S16].
- **Data safety:** the owner answered **No** to "collect or share required data types" on 2026-12-04, overriding the #118 decision (Diagnostics declared as collected by the Play Billing Library); revisit if Google answers #118 or #127 finds an identifier. See `DATA-SAFETY.md` [S12].
- **Advertising ID:** none. `:androidApp:checkReleasePermissions` pins the absence of `AD_ID` [S24].
- **Government, financial, health and news:** answer "none" on each form [S19–S22].
- **Account deletion:** not applicable, because there are no accounts [S23].
- **Teacher Approved:** opt in. Teachers judge design and age fit, and how purchases are shown to under-13s [S17].

### Technical
- **Target API:** new apps must target **API 36** from 2026-08-31. Byrdman targets 36 [S25].
- **AAB and Play App Signing:** new apps upload an Android App Bundle [S26], and Google enrolls a new app in Play App Signing automatically [S27].
- **16 KB pages:** a Kotlin-only app complies. Check for `.so` files [S28].
- **Play Billing Library:** new apps and updates must use version 8 or later until 2027-08-31 (extension to 2027-11-01); after that they need version 9 or later [S30].
- **Android 16 changes for apps targeting 36** [S32]:
  - **Predictive back:** `onBackPressed` and `KEYCODE_BACK` are not delivered. Already handled: `MainActivity` registers a platform `OnBackInvokedCallback` on API 33+ and the manifest sets `enableOnBackInvokedCallback="true"`. What's left (#134): register the callback only off the title screen, and add an API 36 device test.
  - **Edge-to-edge:** it is enforced, so insets must be handled.
  - **Orientation locks:** they are ignored on screens sw600dp and up unless `android:appCategory="game"` is set.
- **Pre-launch report:** it runs on upload and checks stability, accessibility (labels, touch targets, contrast) and screenshots [S41, S42].
- **Vitals:** problems start above a 1.09% crash rate or a 0.47% ANR rate [S29].

### Store listing
- **Length limits:** title 30 characters, short description 80, full description 4,000 [S33, S34].
- **Listing text, policy** [S34]: no emoji, no ALL-CAPS for emphasis, no ranking or price promotion ("#1", "Best", "New", "Free" as a price claim), no keyword stuffing, and no other brands' names. "Free" is banned outright only in the feature graphic and icon, or as price promotion.
- **Listing text, Google recommends** [S35]: no calls to action ("Download now") in the short description.
- **Images** [S35, S36]:
  - Icon: 512×512 PNG.
  - Feature graphic: 1024×500, with no alpha and no "Free".
  - Phone screenshots: 2–8, at least 3 at 1920×1080 recommended for games.
  - Tablet screenshots (7" and 10"): 4–8 each.
- **Paid content must be stated:** the listing must say that Worlds 3–10 (past World 3's free first stage) and the ending need a one-time purchase, and the price in the app must match Play [S37].

### In-app purchases for kids
- No manipulative or pressuring tactics [S15].
- Coins and real money must be clearly separated [S15].
- Loot boxes must disclose their odds; Byrdman has none [S37].
- Refunds: users can get one within 48 hours through Google; after that the developer handles them [S39, S40].
- A parental gate is not required by policy but is best practice, and Teacher Approved reviewers look for one [VERIFY] [S15, S17].

## 3. Licence and IP audit

- **APK assets: all CC0, credited in `CREDITS.md` and in the in-game credits roll. Licence pages checked live on 2026-12-01.**
  - All 17 music tracks: Juhani Junkala, Zane Little, MintoDog, HydroGene, Guy G. Gamerson, emanresU, nene.
  - All 26 sound effects: the SubspaceAudio 512-sound pack and three Kenney packs.
  - Kenney *Pixel Platformer* art.
  - The APK ships no fonts (the game draws text in the phone's system font), no unlisted assets, and no CC-BY, CC-NC or unknown licences.
- **Store-graphics tooling (not in the APK):** the feature graphic's title is drawn from `store/graphics/tools/fonts/Roboto-Bold.ttf`, Roboto Bold v2.138, Apache-2.0, credited in `CREDITS.md` (#281).
- **Our own work:**
  - The art drawn in code, the launcher icon and the level data.
  - There are no AI-generated asset files.
  - Play's AI-generated content policy covers apps that *generate* content, so it does not apply here.
- **Dependencies:**
  - Kotlin stdlib and AndroidX (Apache-2.0).
  - Play Billing and Play services (Android SDK licence).
  - javax.inject (Apache-2.0).
  - Pulled in by Play Billing (Apache-2.0): `com.google.android.datatransport` transport-api, transport-backend-cct and transport-runtime, and `com.google.firebase` firebase-encoders, firebase-encoders-json and firebase-encoders-proto.
  - The complete release set is the pinned list in `androidApp/build.gradle.kts` (`checkReleasePermissions`: `expectedRuntimeGroups` and `expectedRuntimeModules`). Build #137's page from that list.
  - **An open-source licences page is needed**: Apache-2.0 §4, and Google's guide on Play services notices. Hand-write it, because the oss-licenses SDK would trip `:androidApp:checkReleasePermissions`.
  - **Built (#137, launch batch 10):** `androidApp/src/main/assets/licences.txt`, shown in the game from Settings > ABOUT and the credits flight's results. How it was made, and the open-source parts Google's own libraries bundle, are in [`LICENCES.md`](LICENCES.md).
- **Name:**
  - [VERIFY] These came from a preliminary web search and a Play search on 2026-12-01, not a trademark-register search. #140's knockout search (USPTO and EUIPO) is the record and replaces them.
  - [VERIFY] No app, game or trademark called "Byrdman" was found.
  - [VERIFY] The sound-alike "Birdman" is used by a class-28 toy and game mark, the *Harvey Birdman* mark, the Play game *Birdman GO!*, a film and a rapper.
  - [VERIFY] Risk is low to medium. Do the knockout search (decision 9, #140).
  - **Done 2026-12-18** (#12, was private #140): [`NAME-CLEARANCE.md`](NAME-CLEARANCE.md). It found no BYRDMAN mark in classes 9, 28 or 41. The close live mark is the EU and UK BIRDMAN word mark in class 28, "games and playthings" (EUTM 001364280), and the owner decides what to do about it. *Birdman GO!* didn't turn up on Play this time.
- **In-game names:**
  - "The Storm Eagle" echoes Capcom's *Mega Man X* boss, so it is being renamed (decision 10).
  - "sonic rings" appears in code, docs and `CREDITS.md`, never on screen; keep it out of the listing.
  - The rename makes two "Hawk" bosses (World 3's "The Snow Hawk" and World 6's "The Thunder Hawk"); #139 asks the owner to confirm it.
  - Every other name is generic.
- **Listing:** name no other games ("Mario", "Flappy", "Sonic", "Celeste", "Angry Birds") anywhere in the text, tags or screenshots.

## 4. Top rejection risks for Byrdman

1. The Data safety answers don't match what the build sends. Partly guarded: `checkReleasePermissions` pins the permissions and SDKs. The upload payload is not captured yet (#127), and "not shared" waits on Google (#118).
2. A library merges in an `AD_ID` permission. This is guarded.
3. The listing calls the game "free" without saying Worlds 3–10 (past World 3's first stage) are paid.
4. The purchase prompts pressure children.
5. The declared target audience doesn't match the art.
6. The privacy policy is missing from the app, or is a PDF or blocked in some regions.
7. Reviewers can't reach the paid content because there are no App access instructions.
8. Broken functionality, such as the back button under Android 16 predictive back. The platform callback already handles back; #134 adds the API 36 device test.
9. Metadata violations: emoji, "#1", keyword stuffing.
10. An IP look-alike, such as the Storm Eagle name or the Birdman sound-alike.

## Sources (read 2026-12-01)

"…" = `https://support.google.com/googleplay/android-developer`.

S3 developer.android.com/developer-verification · S4 developer.android.com/developer-verification/guides/google-play-console · S5 …/answer/14151465 · S6 …/answer/7161426 · S7 …/answer/7163598 · S8 …/answer/18100766 · S9 …/answer/6223646 · S10 …/answer/9859455 · S11 …/answer/9867159 · S12 …/answer/10787469 · S13 …/answer/1153481 · S14 …/answer/9898843 · S15 …/answer/9893335 · S16 …/answer/11043825 · S17 https://play.google.com/console/about/programs/teacherapproved/ · S19 …/answer/9514050 · S20 …/answer/16550159 · S21 …/answer/14738291 · S22 …/answer/16926792 · S23 …/answer/13327111 · S24 …/answer/6048248 · S25 developer.android.com/google/play/requirements/target-sdk · S26 developer.android.com/guide/app-bundle · S27 …/answer/9842756 · S28 developer.android.com/guide/practices/page-sizes · S29 …/answer/17492799 · S30 developer.android.com/google/play/billing/deprecation-faq · S32 developer.android.com/about/versions/16/behavior-changes-16 · S33 …/answer/9859152 · S34 …/answer/9898842 · S35 …/answer/1078870 · S36 …/answer/9866151 · S37 …/answer/9858738 · S39 support.google.com/googleplay/answer/15574897 · S40 …/answer/2741495 · S41 …/answer/9842757 · S42 …/answer/9844487.

S1, S2, S18, S31 and S38 are not used: no claim in this doc cites them, and the other numbers are kept so the citations stay stable.

Licence pages: Kenney (kenney.nl/assets/pixel-platformer, interface-sounds, music-jingles, digital-audio) and OpenGameArt (4-chiptunes-adventure, 5-chiptunes-action, flowerbed-fields-loop, node/168830, 512-sound-effects-8-bit-style, 8-bit-slay-the-evil, underwater-chiptunes, 8-bit-space-adventure-theme, boss-battle-6-8-bit, boss-battle-8-retro, 8-bit-mechanical-complex). Apache-2.0 notices: developers.google.com/android/guides/opensource.
