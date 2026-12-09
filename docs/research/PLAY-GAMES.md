# Play Games Services for Byrdman: research and decision (2026-11-30)

> **Update 2026-12-04:** where this page says the Data safety form "declares" Play Billing's
> diagnostics, that was the 2026-12-01 answer. The owner answered "No" on 2026-12-04 (an accepted
> risk; `DATA-SAFETY.md`). The billing telemetry itself is unchanged. If Play Games ever ships, the
> form becomes "Yes" whatever the Billing answer is.

## Decision (owner, 2026-11-30)
The Play Console developer account was approved on 2026-11-30, which unblocked #50. The research
below led to these decisions:
- **No Play Games Services and no competition features for now.**
  [#50](https://github.com/jaypetez/byrdman/issues/50) (Play Games leaderboards) is closed as
  won't-do. The owner also declined the offline alternatives in Option A (ghost codes, per-device
  boards, share-code races) for now. Both stay below as options for later.
  - **Why:** Play Games Services brings no direct revenue. Google's policy allows it only as an
    optional extra kept away from children (in practice, behind a neutral age screen). It would add player data (gamer tag,
    scores) to a Data safety form that otherwise declares only Play Billing's own diagnostics (#118, `DATA-SAFETY.md`), and it gives under-13 players nothing.
- **Target audience:** a **mixed audience**. Age groups: Ages 6–8, 9–12, 13–15, 16–17 (not 5 and under, per the kids-compliance pack; 18+ not
  declared: the owner's pick on 2026-11-30, to revisit in the /play-console walkthrough).
  The under-13 audience was decided 2026-11-27; the exact age groups were first recorded
  2026-11-30. The Families policy applies. This may keep Play Games Services possible later as an
  optional, age-screened extra (Option B), subject to counsel on the FTC "primarily directed to
  children" test (16 CFR 312.2), which Google's API policy defers to; the Console declaration is
  one piece of evidence.
- **Google Play Games on PC** doesn't need Play Games Services. It is parked for research after
  v5 in [#116](https://github.com/jaypetez/byrdman/issues/116).
- **What follows for `PUBLISHING.md`:** Play Games adds nothing to the Data safety form, which declares only Play Billing's own diagnostics (decided 2026-12-01 on #118; see `DATA-SAFETY.md`), and the
  target audience row records the age groups above.

The rest of this file is the research as written, with its sources. Its "recommended plan" (§3)
and "owner decisions" (§4) were the inputs to the decision above.

> Not legal advice. Every claim has a source number (the list is at the end). Tags: **[VERIFY]**
> means not confirmed on a primary source, or from memory. **[ASK-LEGAL]** means the policy text
> is ambiguous and a lawyer (or Google support) should settle it. Where the policy text matters,
> it is quoted.

---

## 1. Summary: what is allowed for Byrdman's audience

Byrdman's declared audience **includes children under 13** (decided 2026-11-27, `PUBLISHING.md`).
It is offline, has no ads and no accounts, and our own code sends nothing over the network.
(The release build still has `INTERNET` and `ACCESS_NETWORK_STATE` and Google datatransport
telemetry via Play Billing 8.3.0, declared as Diagnostics on the Data safety form; see #118 and
`DATA-SAFETY.md`.) The questions are whether
it may use Google Play Games Services (PGS v2) at all, and if so, how.

### 1.1 The rule that decides it: Google's API Services User Data Policy [1]

The policy (last updated 2024-02-15) says, quoted:

> "If your application is directed primarily at children, it should not use Google Sign-In or any
> other Google API Service that accesses data associated with a Google Account. This restriction
> includes Google Play Games Services [...]"

> "Applications that are mixed audience shouldn't require users to sign in to a Google Account,
> but can offer, for example, Google Sign-In or Google Play Games Services as an optional feature.
> In these cases, users must be able to access the application in its entirety without signing
> into a Google Account."

So the answer depends on which kind of app Byrdman is:

| If Byrdman is... | PGS is... |
|---|---|
| **Primarily directed at children** (FTC test; the Play declaration is evidence; target audience in Play Console = only under-13 bands) | **Not allowed** ("should not use"), with or without an age screen. |
| **Mixed audience** (target audience = under-13 bands **and** 13+ bands) | **Allowed only as an optional feature**; the whole game must work without it. |
| **Not for children** (13+ only, Option C) | Allowed, with the usual Data safety and privacy-policy duties. |

What "primarily" means is not defined in [1]. Play Console's Target audience page uses three
buckets instead: "designed primarily for children under 13", "designed for everyone, including
children", and "not designed for children" [4]. The safe mapping is: only-child bands =
"primarily", child + teen/adult bands = "mixed". **[ASK-LEGAL]** COPPA has its own test (the FTC
looks at subject matter, animated characters, audience composition and so on), and a bright,
cartoon bird game may be read as primarily child-directed even with 13+ bands ticked [kids pack:
`coppa.md`].

### 1.2 The Families policy: SDKs and the neutral age screen [3][4]

Families requirement 5 (APIs and SDKs), quoted from [3]:

- Child-only apps "must not contain any APIs or SDKs that are not approved for use in primarily
  child-directed services".
- Mixed-audience apps "must not implement APIs or SDKs that are not approved for use in
  child-directed services" unless "they are used behind a neutral age screen" or "implemented in a
  way that does not result in the collection of data from children".
- Mixed-audience apps must not "require users to access app content through an API or SDK that
  is not approved."

PGS is not "approved for child-directed services": the API policy above says child-directed apps
should not use it. The **Families Self-Certified SDK program covers ads SDKs and mediation
platforms only** [5]; there is no Google list of approved non-ad SDKs, and PGS is on no such
list. So for a mixed-audience Byrdman, PGS is allowed **only behind a neutral age screen** (or if it
collects nothing from children, which PGS can't promise: it collects data by default [2]).

What a neutral age screen is, quoted from Play's Target audience page [4]:

> "A neutral age screen is a mechanism to verify a user's age in a way that doesn't encourage them
> to falsify their age. An example of this would be a system that asks users to freely enter their
> month, day, and year of birth."

Incorrect setups named there: "presetting the birth date to the required age" and "indicating that
a certain age is required to access areas of the app." The amended COPPA Rule's "mixed audience"
definition uses the same idea (collect age "in a neutral manner", no default age, no
encouragement to lie) and forbids collecting personal information before the screen
[kids pack: `coppa.md`; 14].

**Does a mixed-audience app need a neutral age screen if it has no PGS?** No. Play requires it
for mixed-audience apps that serve ads or use non-approved SDKs to children [3][4]; Byrdman has
neither today. The screen is the price of adding PGS, not a general requirement.

### 1.3 What PGS v2 does on the phone [6][7]

- **No sign-in button:** "Authentication occurs automatically in the background when the game
  launches. Play Games Services doesn't require a manual Sign in button" [6]. Users with a PGS
  profile see a welcome pop-up. Users without one are **prompted to create a profile** at SDK
  initialisation unless the manifest flag
  `com.google.android.gms.games.SUPPRESS_GAME_PROFILE_CREATION=true` is set (SDK 21.0.0+) [7].
- **Initialisation is explicit:** `PlayGamesSdk.initialize(context)`; Google recommends calling it
  in `Application.onCreate` [7]. Byrdman would call it **only after** an over-age answer and an
  opt-in (see §3). **[VERIFY]** on a device that the SDK does no sign-in or network traffic before
  `initialize` (check the merged manifest for auto-start providers, and logcat for
  `com.google.android.gms.games` lines before opt-in).
- **Player ID** is stable per game across devices; PGS must not be the game's primary identity
  [6]. Byrdman has no in-game accounts, so PGS would only carry scores and achievements.
- **OAuth scopes:** `games-lite`, plus `drive.appdata` if Saved Games is used [6]; the Cloud
  consent screen must list `games`, `games_lite`, `drive.appdata` [8].
- **Children with supervised (Family Link) accounts can have a Play Games profile**, but "a parent
  must give approval"; supervised profiles get an auto-generated gamer tag, cannot record or share
  gameplay, and cannot have Play Games friends [9][10]. "Not all games support automatic sign-in
  with a Play Games profile for supervised Google Accounts" [9]. This does **not** change the
  developer-side rules in §1.1–1.2: our neutral age screen still has to keep under-13s off PGS.

### 1.4 What PGS collects (Data safety) [2]

From Google's PGS data-collection page (quoted/condensed):

| Collected | When |
|---|---|
| Gamer identity (gamer tag, avatar) | Automatically, when a user creates or updates a games account |
| Analytics and diagnostics "to improve the stability of our SDKs and make product improvements" | Automatically |
| Achievements, scores, engagement and spend statistics, social connections | Depending on use |
| Metagame data (level, XP) | Depending on use |
| Saved game progress and screenshot | If Saved Games is used |

- Encrypted in transit (HTTPS). Users delete data from their Play Games profile or Google
  MyAccount [2].
- Visibility: profiles can be "Everyone", "Friends only" or "Only you"; public profiles' game
  data is visible to all users [2]. Public leaderboards show other players' gamer tags [11].

**Consequence:** with PGS, the honest Data safety answer is no longer "no data collected". Likely
entries **[VERIFY against the form at the time; ASK-LEGAL on "shared"]**: *Personal info → User
IDs* (gamer identity/Player ID); *App activity → Other actions* (scores, achievements); *App info
and performance → Diagnostics* (SDK); purposes App functionality and Analytics; collection
**optional**; encrypted in transit; deletion via Play Games profile. Whether showing a player's
score and gamer tag to other players counts as "shared" is unclear.

### 1.5 COPPA's 2025 amendments: third-party disclosure [14][15]

- In force; compliance date 2026-04-22 [kids pack `coppa.md`].
- §312.5(a)(2): parents must be able to consent to collection and use **without** consenting to
  disclosure to third parties, unless the disclosure is "integral to the website or online
  service"; non-integral disclosure needs **separate** verifiable parental consent [15]
  (text from eCFR, checked 2026-11-30:
  https://www.ecfr.gov/current/title-16/chapter-I/subchapter-C/part-312/section-312.5).
- With a working neutral age screen, Byrdman collects nothing from under-13s through PGS, so this
  does not bite. Without the screen (sending a child's scores and identity to Google), it would:
  PGS is a third party, and leaderboards are not integral to a single-player offline platformer.
  **[ASK-LEGAL]** whether Google's own parental approval for a supervised child's Play Games profile
  (§1.3) changes this; we should not rely on it.
- UK Children's code (covers under-18s): high-privacy defaults, no nudges to weaken privacy
  [kids pack `uk-eu-children.md`]. So even for 13–17, PGS must be **off by default** and the game
  must not nag players to turn it on. GDPR Art 8 (age of digital consent 13–16 by member state)
  matters if consent is the legal basis **[ASK-LEGAL]**.

### 1.6 Level Up program: not a reason to add PGS [12][13]

- The revamped Level Up program is **voluntary** (enrolment from 2026-09-01). Its reward is a
  lower service fee: 15%/20% instead of 20%/25% **above $1M a year**. Under $1M everyone already
  pays 10% (+ billing fee, if applicable) [13]. At Byrdman's scale it changes nothing.
- It would require: PGS v2 initialised **at startup**, at least 10 achievements, 5+ Game Stats,
  cloud save, Sidekick, rewards, PC distribution, large screens and more [12]. Initialising at
  startup conflicts with gating PGS behind an age screen.
- `LU-CS-EAA` exempts games with no in-game accounts (guest-only saves) from cloud save, and any
  cloud-save solution is accepted [12].
- Exemptions apply to "Games that primarily target players aged under 13" (`LU-PA-EAA`,
  `LU-AC-EAA`, `LU-SK-EAA`, `LU-GS-EAA`, `LU-RE-EAA`) [12]. Byrdman (mixed) may not qualify for
  them, but it doesn't matter: we don't need Level Up.
- Google notes "Sidekick is disabled on children's accounts" and "Game Stats is not enabled for
  players under 13" [12]: Google itself treats PGS features as adult/teen features.

### 1.7 The other features asked about

| Feature | Facts | Fit for Byrdman |
|---|---|---|
| **Leaderboards** [11] | Up to **70** per game. Daily, weekly and all-time versions are automatic; **daily resets at UTC−7 all year**. "Larger is better" or "smaller is better" (fixed once published). Time format takes milliseconds. Optional min/max **limits** to discard implausible scores. **Tamper protection** is on by default for new Android leaderboards ("checks for suspected tampered scores and hides them automatically"). `Players.hide` (Management API) hides cheaters. | Endless (larger), daily (larger), Iron per stage (smaller, ms). The daily needs care: see §3.3. |
| **Achievements** [16] | Min 10 (Level Up), max **400** lifetime; up to **2,000 points** in total, multiples of 5, max **200** each; standard, incremental, hidden; unlock works offline and syncs later. | Byrdman has 31 local badges (`Goals.ACHIEVEMENTS`, bits in a Long), more coming with worlds 8–10. A one-way mirror fits. |
| **Events** [overview] | Aggregate counters for analytics in Play Console. | No: adds analytics collection for no player value. |
| **Friends** [2][10] | Friends list access needs user consent; supervised profiles can't have friends. | No: social surface, no value offline. |
| **Saved Games** (cloud save) [17] | Blob ≤ **3 MB** plus cover image ≤ 800 KB, stored in the player's Drive app folder (`drive.appdata`), must be enabled in Console, needs conflict resolution, works offline and syncs later. | Possible, but Android Auto Backup already restores saves; adds a conflict UI and a second copy of the save. Full Flight's entitlement must never be in it (it is excluded from backup on purpose). |
| **Recall API** [18] | Links a PGS profile to an **in-game account on the game's own server** (recall tokens stored by the game server). | No: Byrdman has no accounts and no server. |
| **Play Games on PC** [19] | Playability: playable with mouse and keyboard (compatibility mode is enough for simple input), not blocked by unsupported permissions or Google APIs, OpenGL ES ≤ 3.2 or Vulkan ≤ 1.1. **PGS is recommended, not required.** | Independent of PGS. Swipe-up jump and swipe-down slide need keyboard keys (vertical swipes are awkward with a mouse [19]). Families eligibility on PC not checked **[VERIFY]**. |
| **Play Integrity** [20] | Standard requests carry a `requestHash`; the verdict is meant to be **decoded and checked on the developer's server**; Google says it should not be the only anti-abuse signal. | No: Byrdman has no server, so there is nowhere to check the verdict. A client-side check proves nothing. |

### 1.8 What similar games do

No reliable public data turned up on which kids/family Play games use PGS (Play listings don't
say; searches for rejections tied to PGS in Families apps found nothing) **[gap]**. The FEATURES-v5
research found that the family-favourite comparables (Toca Boca, Super Mario Run's Toad Rally
replay races, Alto's) lean on offline or account-free sharing, and that "race another player's run"
works without accounts [FEATURES-v5 §4, sources 14–22 there].

### 1.9 Bottom line

- **Allowed:** PGS as an **optional, off-by-default** feature, **only for players who pass a neutral
  age screen**, **only if** Byrdman's declared audience includes 13+ bands (mixed audience), with
  Data safety and privacy policy revised in the same release.
- **Not allowed:** PGS for under-13 players; PGS initialised at launch for everyone; anything in the
  game that needs PGS to be reached.
- **No real anti-cheat** is possible without a server: we can raise the bar, not close it.

---

## 2. Options matrix

Effort sizes: S ≈ 1 small batch, M ≈ 1 normal batch, L ≈ 2+ batches.

| | A. No PGS: offline alternatives | B. PGS optional, behind a neutral age screen (13+ or 16+) | C. Change audience to 13+ only | D1. Saved Games only (behind the same screen) | D2. Play Games on PC, no PGS |
|---|---|---|---|---|---|
| **What players get** | Ghost codes ("beat my run"), per-device family leaderboards, share-code races; no global boards | Global Endless and daily boards, Play achievements and XP, optionally cloud save; under-13s get A's features only | Everything in B for everyone; no age screen | Cross-device saves for 13+ | PC players (keyboard) |
| **Effort** | M (ghost codes codec + import screen; local boards S) | L: core ranked checks S, app abstraction + age screen + fake M, SDK + Console + policy M | S code (drop age screen) but **L policy/marketing**: new store art, reverse a decision, lose Families | M (conflict UI, save blob, merge rules) + all of B's policy work | S–M (keyboard input, PC testing) |
| **Compliance risk** | **None** (our own code sends nothing; codes carry no free text; the release build's Play Billing telemetry is declared as Diagnostics, #118) | **Medium**: age-screen design must be neutral; "primarily child-directed" reading could still bar PGS; Data safety accuracy; UK code defaults | **High**: cute cartoon bird art "may" be read as appealing to children [4]; Play may reject or force Families; FTC child-directed factors still apply regardless of the Play declaration | Medium (same as B) plus Drive-scope data | Low **[VERIFY Families on PC]** |
| **Data safety / privacy policy** | Unchanged (Diagnostics via Play Billing only, #118) | Rewritten: PGS data types (§1.4), optional, deletion via Play Games; privacy policy gains a PGS section, the age-screen description, retention/"we keep only an over/under flag" | Rewritten as in B, for all users | As B, plus saved game data | Unchanged |
| **Manifest / deps** | None | `com.google.android.gms:play-services-games-v2` (pin a version, not `+`); `<meta-data> com.google.android.gms.games.APP_ID`; `SUPPRESS_GAME_PROFILE_CREATION=true`; merged-manifest diff (GMS providers; `INTERNET` and `ACCESS_NETWORK_STATE` are already in the release build via Play Billing 8.3.0, see #118) **[VERIFY]** | As B, minus the age screen | As B | Possibly `<uses-feature android:name="android.hardware.touchscreen" android:required="false"/>` **[VERIFY]** |
| **`/kids-compliance` review** | Only for a share button (parental gate) | **Required** (manifest, dependency, store text, privacy policy, Data safety all change): `privacy-reviewer` + `legal-reviewer`, plus a lawyer on the [ASK-LEGAL] items | Required, plus a store-listing rework | Required | Light |
| **Reversibility** | Fully | PGS can be removed in a later release (Data safety and privacy policy revised back); players' Google-held data stays in their Play Games profiles | Hard: Families declaration history, store art, reviews | As B | Easy |
| **Keeps "offline, no accounts, nothing of ours sent"?** | Yes | Only for players who don't opt in | No | No | Yes |

---

## 3. Recommended plan

> **Superseded 2026-11-30:** the owner declined Options A and B for now; #50 is closed. See the Decision at the top.

### 3.1 Recommendation

1. **Now: Option A.** Build ghost codes (FEATURES-v5 Feature 4) and a per-device family
   leaderboard. They give the "beat my score" loop to every player, including under-13s, with zero
   compliance cost. Re-scope #50 to them.
2. **Later, only if the owner wants Play-profile presence: Option B, narrowly**: Endless + daily
   leaderboards and a one-way achievements mirror; **no** Saved Games, events, friends, Recall,
   Sidekick or Level Up. Gate it behind a neutral age screen, off by default, inside Settings.
3. **Reject C** (it reverses the 2026-11-27 audience decision, likely fails on the store art,
   loses Families and Teacher Approved [4], and the FTC's test would still look at the content).
4. **D1 (Saved Games):** not now; Android Auto Backup already covers device moves.
   **D2 (PC):** a separate, PGS-free item worth an issue of its own (done: #116).

Why not B straight away: Byrdman's selling points are "offline, no ads, no accounts". B would add
the first SDK we call that sends player data (Play Billing already brings its own telemetry, declared as Diagnostics, #118), rewrites the Data safety answer and the privacy policy, and its leaderboards
can't be defended against cheating without a server (§3.3, "Score validation"). For a small indie launch, public
boards may also look empty. A gives most of the fun at none of that cost, and B's design below is
ready if the owner still wants it.

### 3.2 Option A batches (recommended now)

**A1. Ghost codes** (M): as FEATURES-v5 §4 describes. `:core`: a `GhostCode` codec over the existing
`Replay.encode()` (run-length text → compressed bytes → base32 with a checksum), the options
fingerprint check, and a refusal for codes from other content versions. `:androidApp`: a "Race a friend"
import screen (typing or pasting; QR later), a results-screen "Make code" button. Any Android
share-sheet button goes behind the parental gate. No free text in codes. Tests: round-trip every
golden replay; corrupted, truncated and wrong-version codes are refused; a code from a ranked mode
with a non-standard bird is refused (mirrors `Replay.init`).

**A2. Family leaderboard on the device** (S): top 10 per board (Endless power-up best, the daily
per date, Iron per stage) kept in the save. Each entry is labelled by a **picked bird icon** or
"Player 1–4" slot, never typed names. Save-format change: bump `Progress.VERSION` (12 on main
today; check what batch 37 lands first) and add a migration test.

### 3.3 Option B design (if chosen later)

**Which leaderboards** (cap 70 per game [11]):

| Board | Score | Order | Source in the game | Notes |
|---|---|---|---|---|
| Endless | points | larger | `endless.pu` best only (power-ups at standard strength; DESIGN.md "for batch 18") | Never the classic best; never Zen, assisted or custom runs. |
| Daily | points | larger | the daily's best | **Problem:** the daily seed comes from the **local** calendar date (`Daily.seed(yyyymmdd)`), while PGS daily boards reset at **UTC−7** [11]. Players in different time zones play different courses on the same PGS day. Options: (a) a ranked daily keyed to the UTC−7 date (a `:core` rule change, and the local daily stays as is); (b) one board per date is impossible (70 cap); (c) no daily board. **Recommend (a)** only if B ships; decide before building. |
| Iron, per stage | time (ms) | smaller | Iron clear time, standard bird, no assist | 10 worlds × ~5 stages ≈ 45–50 boards: fits the cap but crowds it. **Recommend: not in the first B batch.** Maybe later, per world. |

Remix boards: no (seeded per course; bests compared per length; too many combinations).

**Achievements mirror:** one PGS achievement per `Goals.ACHIEVEMENTS` entry, same order, as
standard achievements (incremental ones later for counters such as `jumps500`). Budget the 2,000
points: about 31 now plus worlds 8–10, so keep most at 20–50 points and reserve a few hundred for
future worlds. When a player opts in, **backfill** every already-earned local bit once. The local
badge stays the source of truth; PGS is a mirror and never writes back.

**Where the code goes:**

- `:core` (pure, testable): `Ranked.kt` with `eligible(result): Board?` (uses
  `Game.birdAllowed`, `powerUpsAllowed`, assist/practice/zen/custom flags) and
  `verify(replay, claimedScore): Boolean` that replays the run through `Replay.play()` and checks
  the score matches. No Android, no time.
- `androidApp/.../games/`: an interface `Games` (`available`, `signedIn`, `submit(board, score, tag)`,
  `unlock(id)`, `showBoards()`, `showAchievements()`, `end()`), mirroring `billing/Store.kt`:
  - `PlayGamesService` (release): the only class importing `com.google.android.gms.games`.
  - `NoGames`: used until the player has opted in, and whenever Play services is missing.
  - `FakeGames` in `src/debug` (records calls; debug-tab switches for "signed in", "offline",
    "SIGN_IN_REQUIRED"). Extend `checkReleaseHasNoFakeStore` so `*Fake*` covers it.
  - `GamesRules` / `GamesOutbox` (pure JVM): the opt-in state machine and a persisted "best not
    yet sent" per board, resent on resume. PGS keeps the best score, so resending is idempotent.
- `ui/AgeScreen.kt` + `Screen.AgeScreen` in `Menu.kt`; a "Play Games" row in Settings → Data.
- Save: `pgs.opt=on|off`, `pgs.age=over|under` (**never the birth date**), `pgs.sent.<board>=`,
  `pgs.ach=<bits mirrored>`. Bump the save version and add a migration test.

**Keeping the age screen neutral (Play [4] and COPPA mixed-audience definition):**

- Shown only when the player taps **Settings → Data → Play Games** (off by default). Never at
  launch, never after a run, no badge or nag pointing at it (UK code, no nudges).
- Asks "When were you born?" with **empty** month and year pickers, both required, no default, no
  preselected year, and **no mention** of an age limit or of what the answer unlocks.
- Pass (≥ threshold, §4 Q3): next screen explains plainly what Google gets (gamer tag, scores,
  achievements), links the privacy policy, and offers **Turn on** / **Not now**. Only "Turn on"
  calls `PlayGamesSdk.initialize`.
- Fail: "Play Games isn't available here. Everything else in Byrdman works the same." Store
  `pgs.age=under`, and **don't offer the screen again** (no instant retry with a different year).
  Only "Reset progress" (already behind a confirmation) clears it.
- Not the times-table parental gate: a parental gate checks for a grown-up, not the player's age.
- Turning PGS off: a switch in the same row, any time, no age question. It stops submissions and
  calls nothing more on the SDK. Explain that Google-held data is deleted from the Play Games
  profile [2].
- Shared family tablet: scores go to whichever Google account is the device's PGS profile. Say so on
  the explanation screen.

**Offline-first:** every Byrdman feature keeps working with PGS off, failed or offline. The "Play
Games" buttons (boards, achievements) show only when `signedIn`. Submissions queue in
`GamesOutbox`; achievements unlock offline and sync later per [16]. No spinner, no blocking
dialog, never mid-run.

**Score validation (the honest version):**

- What we can do: submit only scores from a run that just finished in this process, after
  `Ranked.verify` replays it through `:core` and gets the same score (this catches edited saves and
  our own bugs, not a modified APK); set leaderboard **min/max limits** from autopilot benchmarks
  (e.g. the Endless max from the autopilot's best seed run × a margin); keep tamper protection on
  [11]; put a short replay hash in the score tag for spot checks (score tag length and charset
  **[VERIFY]**); the owner hides cheaters with `Players.hide` [11].
- What we cannot do: deterministic replay checking **on a server**. Byrdman has none, and PGS has no
  hook to run our verifier. Play Integrity needs a server too [20]. Accept the residual risk (as
  PUBLISHING.md already does for billing) or don't ship public boards.

**Tests (new tests must fail without the change):**

- `:core`: `RankedTest`: every non-ranked mode is refused; a tampered replay (one input changed)
  fails `verify`; golden replays pass with their recorded scores.
- `:androidApp` JVM: `AgeScreenTest` (no default value; under → `pgs.age=under` and never offered again;
  the birth date is never stored); `GamesRulesTest` (no SDK call before opt-in; off stops
  submissions; backfill sends exactly the earned bits once); `GamesOutboxTest` (offline then
  resume sends the best only); a save migration test.
- Device (with `FakeGames`): `GamesE2ETest`: opt-in flow, under-13 flow, game fully playable with
  PGS off. Real PGS can't run on the `aosp_atd` AVDs (no Play services): use the owner's phone or a
  `google_apis_playstore` AVD with a tester account.
- Release guard: build fails if a fake games class is compiled in; a lint/grep check that
  `PlayGamesSdk.initialize` appears only in the opt-in path.

**B batches:**

| Batch | Scope | Ships to users? |
|---|---|---|
| B0 (owner, no code) | Decisions in §4; lawyer on the [ASK-LEGAL] items; Console setup (§3.4) | — |
| B1 | `:core` `Ranked` + tests (also helps A's ghost codes) | No behaviour change |
| B2 | `:androidApp` `Games` interface, `NoGames`, `FakeGames`, outbox, age screen, Settings row, save bump; no SDK yet | Age screen visible only in debug builds |
| B3 | SDK, manifest meta-data, `PlayGamesService`, boards + achievement mirror; privacy policy + Data safety text; `/kids-compliance` (privacy-reviewer + legal-reviewer); two-model PR review | Yes |

### 3.4 Play Console steps for the owner (B only) [8][11][16]

1. **Play Console → Grow users → Play Games Services → Setup and management → Configuration**:
   "No, my game doesn't use Google APIs" → name "Byrdman" → Create. This creates the PGS project
   and a linked Google Cloud project. Note the **Project ID** (digits) for `game_services_project_id`.
2. **Google Cloud**: enable the Google Play Game Services API; **configure the OAuth consent
   screen** for everyone the game is available to, with scopes `games`, `games_lite`
   (`drive.appdata` only if Saved Games is ever added); **publish** it [8].
3. **Credentials (Android OAuth clients, package `com.jaypetez.byrdman`)**, one per signing cert:
   the **app signing key** SHA-1 (Play Console → App integrity → App signing); the **upload key**
   SHA-1 (`keytool -list -v -keystore ~/byrdman-upload.jks -alias upload`), for release builds
   installed directly; the **debug** keystore SHA-1 (`%USERPROFILE%\.android\debug.keystore`; debug
   builds use the same package, no suffix). A mismatch makes every call fail [8].
4. **Properties**: description and graphics matching the store listing (needed before publishing).
5. **Leaderboards**: create "Endless" (numeric, larger is better, limits set) and, if decided,
   "Daily" (§3.3); tamper protection ON. **Achievements**: bulk-upload names, descriptions, icons
   (512×512) and points. Copy the generated IDs to the developer for `games-ids.xml`.
6. **Testers**: add your own account first ("or the Play Games SDK won't work for your user
   account" [8]) and the closed-test track under Testers → Release tracks.
7. **Publish order at release**: publish the **game configuration first**, then the app
   release [8].
8. **App content**: update the Data safety form and the privacy policy URL in the same release;
   re-answer the Target audience declaration if anything changed.

---

## 4. Owner decisions to lock before building

> **Superseded 2026-11-30:** the owner declined Options A and B for now; #50 is closed. See the Decision at the top.
>
> Answers: **Q1** = neither A nor B (no competition features for now). **Q2** = mixed audience
> (age groups in the Decision above). **Q10** = done, [#116](https://github.com/jaypetez/byrdman/issues/116).

| # | Decision | Options | Recommendation |
|---|---|---|---|
| Q1 | **Leaderboards at all?** | A only (ghost codes + device boards) / A now, B later / B now | **A now, B later only if wanted.** Re-scope #50 to A. |
| Q2 | **Exact target age bands** in Play Console (decides "primarily child-directed" vs "mixed") | Under-13 bands only / under-13 + 13–15/16–17/18+ | If B is ever wanted, **declare child + teen/adult bands** (mixed). With child-only bands, PGS is off the table [1]. |
| Q3 | **Age threshold for PGS** | 13 everywhere / 16 everywhere / per-country (GDPR 13–16) | **16 everywhere** unless counsel says 13 is fine. Simple, and covers GDPR Art 8 member-state ages. **[ASK-LEGAL]** |
| Q4 | **Which boards** | Endless / + daily / + Iron per stage / + per-world Iron | **Endless only first**, the daily only with Q5 settled, Iron later. |
| Q5 | **Daily board vs local-date seed** | Ranked daily on the UTC−7 date / no daily board | **No daily board** in B's first release; revisit after launch. |
| Q6 | **Achievements mirror** | Yes (one-way, backfilled) / no | Yes, if B ships (cheap once the SDK is in); points budget kept under 2,000 with room for worlds 8–10+. |
| Q7 | **Cheating risk** | Accept client-only checks + limits + tamper protection / build a server / no public boards | **Accept** with limits, as for billing. No server. |
| Q8 | **Saved Games** | Yes / no (Auto Backup is enough) | **No.** |
| Q9 | **Level Up** | Enrol / ignore | **Ignore** (no fee benefit under $1M; conflicts with the age gate). |
| Q10 | **Play Games on PC** (no PGS) | Investigate as its own issue / skip | **Open an issue** (keyboard controls, PC emulator check, Families-on-PC check); done: #116. |
| Q11 | **Lawyer review** before B3 | Yes / rely on agents | **Yes**, on the [ASK-LEGAL] items in §1. Agent reviews are not legal advice. |

---

## 5. Sources (all fetched 2026-11-30 unless marked)

1. Google API Services User Data Policy (last updated 2024-02-15): https://developers.google.com/terms/api-services-user-data-policy
2. Android Developers, Play Games Services data collection (Data safety): https://developer.android.com/games/pgs/data-collection
3. Play Console Help, Families policies: https://support.google.com/googleplay/android-developer/answer/9893335?hl=en
4. Play Console Help, Target audience and app content (neutral age screen, Restrict Minor Access, Teacher Approved eligibility): https://support.google.com/googleplay/android-developer/answer/9867159?hl=en
5. Play Console Help, Families Self-Certified Ads SDK program (ads SDKs only): https://support.google.com/googleplay/android-developer/answer/12918983
6. Android Developers, PGS platform authentication: https://developer.android.com/games/pgs/platform-authentication
7. Android Developers, PGS v2 sign-in for Android (dependency, `APP_ID`, `SUPPRESS_GAME_PROFILE_CREATION`): https://developer.android.com/games/pgs/android/android-signin
8. Android Developers, set up PGS in Play Console (OAuth consent screen, SHA-1 credentials, testers, publish order): https://developer.android.com/games/pgs/console/setup
9. Google Families Help, Google Play & your child's Google Account (Play Games profiles need parent approval): https://support.google.com/families/answer/7106960?hl=en
10. Google Play Help, Manage your child's Google Play apps (supervised profiles: auto gamer tag, no friends; via search results): https://support.google.com/googleplay/answer/7103028
11. Android Developers, PGS leaderboards (70 cap, UTC−7 reset, limits, tamper protection, `Players.hide`): https://developer.android.com/games/pgs/leaderboards ; Android client: https://developer.android.com/games/pgs/android/leaderboards
12. Android Developers, Google Play Games Level Up user experience guidelines (under-13 exemptions): https://developer.android.com/games/guidelines?hl=en
13. Google Play, Level Up program page (rate card, dates): https://google.play/business/levelup
14. Federal Register, COPPA Rule amendments (2025-04-22): https://www.federalregister.gov/documents/2025/04/22/2025-05904/childrens-online-privacy-protection-rule
15. eCFR 16 CFR 312.5 (checked 2026-11-30): https://www.ecfr.gov/current/title-16/chapter-I/subchapter-C/part-312/section-312.5 ; IAPP, top 5 impacts of the new COPPA rule: https://iapp.org/news/a/top-5-impacts-of-the-new-coppa-rule ; Latham & Watkins summary: https://www.lw.com/en/insights/2025/05/ftc-publishes-updates-to-coppa-rule
16. Android Developers, PGS achievements (400 max, 2,000 points, 200 per achievement, multiples of 5, offline unlock): https://developer.android.com/games/pgs/achievements
17. Android Developers, cloud save and Saved Games (3 MB, 800 KB cover, conflicts, offline): https://developer.android.com/games/pgs/savedgames
18. Android Developers, PGS Recall API (needs a game server): https://developer.android.com/games/pgs/recall
19. Android Developers, Google Play Games on PC: playability requirements: https://developer.android.com/games/playgames/start
20. Android Developers Blog / docs, Play Integrity API (standard requests, `requestHash`, server-side checks; via search results): https://developer.android.com/blog/posts/stronger-threat-detection-simpler-integration-protect-your-growth-with-the-play-integrity-api?hl=en ; https://developer.android.com/google/play/integrity/overview
21. Android Developers, Play Age Signals API (beta; returns data only where Play is legally required; via search results): https://developer.android.com/google/play/age-signals/use-age-signals-api ; https://android-developers.googleblog.com/2026/07/google-play-age-signals-api-safer-experiences.html

Repo context read (origin/main @ d040330): `CLAUDE.md`; `docs/research/FEATURES-v5.md`
(Feature 4 ghost codes, Feature 10, sources 32–40); `research/MONETIZATION.md` (Decision, Families
notes); `PUBLISHING.md`; `DESIGN.md` (ranked runs, Endless `endless.pu`, daily, Iron, birds);
issues #50 and #57; `.claude/skills/kids-compliance/references/` (`google-play.md`, `coppa.md`,
`uk-eu-children.md`, `byrdman-facts.md`); `core/Replay.kt`, `core/Daily.kt`, `ui/Goals.kt`,
`billing/Store.kt`, `androidApp/build.gradle.kts`, `AndroidManifest.xml`, `gradle/libs.versions.toml`.

### Not settled (open items)

- Whether the PGS SDK does anything before `PlayGamesSdk.initialize` (device check needed).
- The merged-manifest permissions and dependency tree that `play-services-games-v2` brings.
- Whether showing gamer tag + score to other players is "sharing" on the Data safety form.
- Whether Google's parental approval for a supervised child's Play Games profile changes the
  COPPA analysis (we assume not).
- Score tag limits (from memory: up to 64 URI-safe characters) **[VERIFY]**.
- Families eligibility and Kids-content rules on Google Play Games on PC.
- Age Signals API: could act as an extra signal where available, but it only returns data where
  Play is legally required to [21], so it can't replace the neutral age screen.
