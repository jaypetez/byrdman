# Monetization: research and decision

> **Updated 2026-12-01 for launch** (see [LAUNCH.md](LAUNCH.md) §1): Worlds 1 and 2 are free, Full Flight is **$4.99** for Worlds 3-10 and the ending, the Supporter Pack is removed for launch, and the grown-up check becomes a keypad (#109). Where this file disagrees, LAUNCH.md wins.

## Decision (agreed 2026-11-27)

> This Decision overrides the research below wherever they differ. In particular, the research
> recommends a 13+ audience (§3 "For Byrdman" and §6 Option 1); the owner chose to include
> children under 13.

| Topic | Choice |
|---|---|
| Model | **Free to try, with one one-time unlock.** No ads at all. |
| Unlock | **"Full Flight", $4.99 US** (2026-12-01, #131: raised from $3.99 because it now holds Worlds 3–10 plus the ending and the credits flight, not Worlds 2–7), a non-consumable in-app purchase. Google converts the price for each country. Use Play Console **price experiments** to test a lower price (for example $3.99) against it. |
| Paywall | A clear "N more worlds" panel ("8 more worlds" today), shown when a locked card, Settings' row or REMIX is tapped **and the grown-up check is passed** (2026-12-10, #32: the check comes before any price; it no longer opens by itself after the World 2 boss, where a glimpse of World 3 with an ASK A GROWN-UP button shows instead; #130 had moved it there from World 1's). Never mid-run, never on a timer. A restore-purchase button in Settings (behind the check since #32) and, since 2026-12-01 (#218), on the paywall. |
| Extras | A **Supporter Pack** (**$2.99**, product `supporter_pack`, decided 2026-11-27 in #56; **off sale for 1.0**, 2026-12-01, #132: one product only at launch, so the store, the reviewers and the privacy story stay simple; the code is dormant behind `SupporterPack.ON_SALE`): 2 exclusive skins, 2 hats and a thank-you in the credits, cosmetic only, sold only on the "Support Byrdman" screen (Settings → Data) behind the grown-up check. A **Google Play Pass** application once reviews are in; Play Pass players get Full Flight automatically. |
| Fairness | Coins stay earn-only. Nothing paid affects ranked, daily or leaderboard runs. |
| Target audience | **Includes children under 13.** Google's Families policy applies (see below). |
| Store listing | "Free to try, one-time unlock, no ads." Superseded by the owner on #141 (2026-12-03): the full description opens "One price. No ads, no subscription, nothing else to buy.", then says which part is free (`store/listing.md`). |

### What is free and what needs Full Flight

The rule: **everything in Worlds 1 and 2 is free, and everything in World 3 and up needs Full Flight** (owner decision 2026-12-01, #130, so a player meets the Owl and a second world's ideas before being asked to pay; it was "World 1 free, worlds 2–7 paid" on 2026-11-27). Since 2026-12-03 (#277), World 3's first stage, 3-1, is a free taste: its Iron run, time star, feathers and practice too.
Modes not tied to a world are free, except remix. Seasonal events are free for everyone (owner decision 2026-12-01, #155: a paywall on a time-limited event could feel like pressure on children, under the Families policy and for Teacher Approved; events also give free players a reason to come back).

| Free | Needs Full Flight |
|---|---|
| Training and the tutorial | |
| Worlds 1 and 2: all their stages, bosses, Iron stages and time stars, hidden feathers, bonus stages, practice; World 3's first stage, 3-1, with its Iron run, time star, feathers and practice (#277) | Worlds 3–10 (but 3-1) and the ending: the same things for each world |
| Endless, Zen, the daily challenge, ghosts | Remix |
| Missions (a mission tied to Worlds 3–10 is dealt only to owners, #156; one free reroll a day, earn-only); achievements that Worlds 1 and 2 and the free modes can earn | Achievements tied to Worlds 3–10 (marked "Full Flight" with a lock, not hidden) |
| The coin shop (earned coins only); seasonal events: their missions, hats and decorations (#155, all eight, #154) | |
| Leaderboards for Endless and the daily, **subject to the Families check in #57** (dropped 2026-11-30 — see `research/PLAY-GAMES.md` (#50 closed)) | |

- **Saves from before the unlock existed:** stars, records and achievements already earned in worlds 2–3 are kept and still shown. Playing those worlds again needs Full Flight. The game isn't published yet, so this only affects the owner's and testers' phones.
- **Debug builds** use a fake billing provider and can unlock everything, for tests and the debug APK.

### How the unlock is stored

- **Where:** in its **own preferences file, excluded from Android backup and device transfer**.
  `byrdman.xml` is backed up (`backup_rules.xml`, `data_extraction_rules.xml`), so a restored backup
  would otherwise carry the unlock to another account or device.
- **Checking:** re-check with Play Billing (`queryPurchasesAsync`) on every resume, and clear it if the purchase is refunded or revoked. Until Play answers, trust the stored flag so offline play keeps working.
- **Acknowledging:** acknowledge every purchase, or Play refunds it automatically. Handle pending purchases.

### Because the audience includes children (Families policy)

Policy: [Families policy](https://support.google.com/googleplay/android-developer/answer/9893335?hl=en).

- **Declaration:** set the target age groups in Play Console under App content → Target audience. Google reviews the app against the policy.
- **No ads:** this keeps us clear of the Families ad-SDK rules (certified networks, no personalised ads).
- **Paid items:** the unlock and the Supporter Pack must be clearly labelled as costing real money. No pressure tactics, no timers on the offer, and no purchase prompts mid-run.
  - The policy bans "not providing a distinction between the use of virtual game coins versus real-life money". So real-money items live in their own **"Support Byrdman"** section, showing the local price. Coin items keep the coin icon and never sit in the same list.
- **APIs and SDKs:** a child-directed app must not contain any APIs or SDKs that aren't approved for use in primarily child-directed services. In a mixed-audience app, a **neutral age screen** is how such features are gated for children.
  - **Play Games Services**, needed for leaderboards (batch 18, #50), is the likely trigger. Before building batch 18, check whether it is allowed for the declared child age groups. (dropped 2026-11-30 — see `research/PLAY-GAMES.md` (#50 closed).)
  - If it isn't allowed, either add a neutral age screen and keep leaderboards off for children, or drop leaderboards.
- **Data:** without leaderboards, our own code collects no personal data; whether the Play Billing Library's diagnostics count as personal information is open (#118, ask-legal, #128). Saves stay on the device plus Android backup, and Play Billing handles purchases. Purchases carry no account id (#123). The Data safety form answers **No** to collecting or sharing required data (the owner's decision of 2026-12-04, an accepted risk: the Play Billing Library still uploads its own diagnostics; see `DATA-SAFETY.md`). It replaced the 2026-12-01 answer, which declared one item, App info and performance → Diagnostics.
  - **Play Games Services collects data by default** ([details](https://developer.android.com/games/pgs/data-collection)). If leaderboards ship, the Data safety form and the privacy policy must be revised in the same batch.
  - A privacy policy URL is required either way.
- **Teacher Approved:** an optional badge we can apply for once the game meets the Families rules.

### Work this creates

- Batch 35 (#55): the Full Flight unlock, Play Billing, the paywall, restore, and the free/locked rules above.
- Batch 36 (#56): the Supporter Pack, in the "Support Byrdman" section and not mixed with coin items.
- Task #57: Families declarations, privacy policy, Data safety form, store copy, the Play Games Services check (dropped 2026-11-30 — see `research/PLAY-GAMES.md` (#50 closed)), and the Play Pass application.

---

# Research (2026-11-27)

*Researched 2026-11-27. Each claim has a source number, listed under Sources at the end. Tags: **[OLD]** = data from before 2023; **[UNVERIFIED]** = vendor estimate, or the sources disagree.*

---

## TL;DR

- **Premium-only sells poorly on Android.** Free-to-play is still about 96% of mobile game downloads [21]. Alto's Odyssey launched free with ads on Android after poor premium revenue there [19] **[OLD]**.
- **A free demo with a one-time unlock is the best match** for a game like Byrdman, which has content, no live-ops economy and plays offline. Super Mario Run converted about 3–5% of players at $9.99 [4][5] **[OLD]**. Cheap unlocks usually convert under 5% [5].
- **Ads earn little at indie scale.** At 1k–10k installs, rewarded ads bring in tens to low hundreds of dollars. They also add a consent message (UMP/CMP), Data safety entries and Families-policy risk.
- **Fees changed in 2026.** In the US, UK and EEA, the old "15% on the first $1M" rule was replaced from 2026-06-30 by a separate service fee plus a 5% billing fee [1][2]. Plan on 15–25% total (see §3).
- **Top recommendation:** a free download (World 1, Training, Endless, Daily, Zen) plus a one-time **$3.99 "Full Flight" unlock**. Ship with **no ads at launch**, and add opt-in rewarded ads in v1.1 only if installs justify them.

---

## 1. Monetization models

| Model | Comparable examples and known results | Typical payer rate | Pros for Byrdman | Cons | Effort |
|---|---|---|---|---|---|
| **Premium (paid upfront)** | Alto's Odyssey is paid on iOS but went free with ads on Android after weak Android premium revenue [19] **[OLD]**. One estimate puts the median premium title at about $30k net, with incumbents dominating [21] **[UNVERIFIED]**. Premium releases rose 77% in 2025, but free-to-play still had about 96% of downloads [22]. Geometry Dash full version is $1.99 [20] **[UNVERIFIED]**. | n/a. Every install pays, but install volume is far lower. | No ads SDK, no consent UI, no billing code. Strong review sentiment ("no ads, no IAP"). Fits offline play. | Very low organic volume on Play. A free app can never be made paid later, but a paid app can go free [9]. 2-hour courtesy refund window [27]. | Lowest |
| **Free + ads** (interstitials/banners) | Geometry Dash Lite is estimated at about 600M Android installs and 100% ad revenue [20] **[UNVERIFIED]**. Older indie postmortems found ads only pay off at large scale [6] **[OLD]**. | n/a | Zero friction to try. | Forced ads draw 1-star reviews [23]. Needs UMP/CMP [14], Data safety entries, Families checks [3]. Revenue scales only with volume. | Medium |
| **Free + remove-ads IAP** | Dadish sells a single "Remove Ads" IAP at $5.99–6.99 [18]. Breakout Ninja: $23k from ads vs $1.1k from a $1.99 remove-ads IAP, about **0.08%** conversion [24] **[OLD]**. | 0.1–1% | Simple. | Most of the revenue still comes from ads, so you carry all the ad overhead. | Medium |
| **Free demo + one-time unlock** ("free to start") | Super Mario Run: $9.99 unlock, about 5% of 78M paid per Nintendo, about 3% per Newzoo, and 7% in the US early on [4][5] **[OLD]**. Retention fell once players had cleared the free levels [5a] **[OLD]**. Geometry Dash Lite → full game is a classic funnel [20]. | 2–5% of installs. Cheap unlocks usually under 5% [5]. | One SKU. Works offline once owned. Fair: no pay-to-win. Players can try before they buy. | Some "fake free" complaints when the paywall is unclear. Needs Play Billing. | Low–medium |
| **Cosmetic IAP / coin packs** | Industry-wide, only 1–3% of DAU ever buy [25]. IAP ARPMAU fell from $0.83 to $0.58 in 2024 [11] **[UNVERIFIED]**. | 0.8–3% [11][25] | Byrdman already has a skins and hats shop. | Coin packs on an earned-coin economy invite "grindy" complaints. Small revenue at indie scale. | Medium |
| **Battle/season pass** | Limited-time passes get complaints about FOMO and manipulation [23]. | Low at indie scale | Could fit seasonal events. | Needs steady new content (live ops). Feels predatory in an offline game. | High |
| **Subscription** | Subscriptions now carry a 10% service fee plus 5% billing fee in the US, UK and EEA [2]. | Very low for a casual platformer | — | Poor fit for a single-purchase offline game. Unsure whether reviewers would accept it. | High |
| **Google Play Pass** | Google says participants roughly doubled their Play revenue on average [7]. Payment is an algorithmic royalty [7]. Any developer can express interest [26]. | n/a | Pairs well with premium or an unlock. Integration is a single IAP that Play Pass grants automatically [26]. | Curated, so not guaranteed. Revenue figures come from Google [7] **[UNVERIFIED]**. | Low (with unlock IAP) |
| **Tip jar / supporter pack / pay what you want** | Mekorama's pay-what-you-want model drew praise from critics, but no revenue was disclosed [17]. Other pay-what-you-want experiments did poorly [17a] **[OLD]**. | Well under 1% **[UNVERIFIED]** | Goodwill. Pairs with cosmetics (a "Supporter hat"). | Unreliable as the main income. | Low |

**Not found:** public revenue data for Leo's Fortune, Cat Bird or Pixel Cup. Leave them out of any planning numbers.

---

## 2. Player sentiment

- **What players hate:** forced ads ("force ads on them and they'll rate you 1 star and delete the app"), FOMO passes [23], and pay-to-win and aggressive monetization. One vendor analysis attributes about 34% of 1–3★ reviews in the top 50 games to these [23a] **[UNVERIFIED]**. Academic review studies find complaints about microtransactions and dark patterns are common in negative reviews [23b].
- **What players accept:** opt-in rewarded video. 54% of players named rewarded video as their preferred way to "pay" (Unity) [12] **[OLD]**. Players preferred opt-in rewarded ads to mandatory video 54% to 32% (Tapjoy) [12a] **[OLD]**. 66% preferred rewarded video over other rewarded formats (InMobi, 2022) [12b]. No 2024+ survey with a comparable percentage turned up **[gap]**.
- **What reviews reward in premium or unlock games:** "no ads, no IAP" is a selling point that Alto's iOS listing advertises [19]. Super Mario Run's reception suggests the size of the paywall and how clearly it is shown matter more than the price [5a] **[OLD]**.
- **Play policy itself bans** unexpected interstitials and "made for ads" patterns. Interstitials are allowed only at natural breaks [16].

**For Byrdman:** no energy system, no paid currency that affects ranked play, no interstitials during or between stages, no ads in Zen mode.

---

## 3. Play Store mechanics

> **Superseded in part:** this section was written for a 13+ audience. The owner chose to include children under 13; see the Decision at the top.


| Topic | Finding |
|---|---|
| **Free → paid** | A free app can't later be made paid. You need a new package name [9]. A paid app *can* go free [9]. Decide before the first publish. |
| **Fees (US/UK/EEA, from 2026-06-30)** | Google's blog says the service fee "starts at 10% on your first $1M", plus a **5% billing fee** when you use Play Billing [1]. The help center table lists other transactions on **new installs at 20% + 5%**, or 15% + 5% for Games Level Up members [2]. Subscriptions are 10% + 5% [2]. Australia and Japan follow from 2026-09-30. Other markets keep the old 15% on the first $1M [2]. **The two pages conflict [UNVERIFIED]**: plan on 15–25% total and check Play Console. All Byrdman installs will count as "new installs". |
| **Pricing** | You enter a base price and Play converts it into local prices for each country [9]. Pricing templates were retired on 2025-10-27, so prices are now set per product [9]. Allowed price ranges vary by country [9]. |
| **Billing Library** | Digital goods must go through Play Billing (or an allowed alternative) [1]. The deprecation FAQ puts the publishing deadline at **v7 by 2026-08-31** (extension to 2026-11-01) and **v8 by 2027-08-31** [10]. One localized page says v8 by 2026 [10] **[UNVERIFIED]**. Start on v8 now. |
| **Refunds** | Paid apps: full courtesy refund within 2 hours [27]. Developers can't issue partial refunds on paid apps [27]. Some EEA/UK purchases waive the statutory right of withdrawal [27]. |
| **Ads declaration** | The ads question is on App content in Play Console. Answering yes adds the **"Contains ads"** label to the listing. Cross-promoting your own apps doesn't count as ads [16]. |
| **Consent (EEA/UK/CH)** | Personalized ads require a Google-certified CMP using TCF (from 2024-01-16 in the EEA/UK, 2024-07-31 in Switzerland). Without one, you get only "Limited Ads". UMP is free but optional [14]. |
| **US states** | AdMob supports US state regulation messages using the GPP standard (California, Virginia, Colorado, Connecticut and others) and restricted data processing (RDP) [15]. RDP does not cover data shared with mediation partners [15]. |
| **Data safety** | Ads SDKs collect the device/advertising ID and diagnostics, which must be declared. An unlock-only build collects almost nothing (inference from [14][16]). |
| **Mediation** | Mediation adds networks, but each one needs its own consent and data-sharing setup [15]. In child-directed traffic, only Families self-certified SDKs may serve [3]. At indie scale, plain AdMob is enough. |

### Families policy and the cute-bird question

- The **target audience you declare** decides whether the Families policy applies. Any target age group that includes children triggers it [3][8]. The IARC "Everyone" rating does not.
- If children are *not* in your target audience, Google says the app must not *unintentionally appeal* to them. Google checks the app's marketing to confirm this and may ask for changes [8]. The policy points to imagery and terms "that could be considered targeting children" [3]. **No source says a cartoon art style alone triggers this.** The risk is in the marketing (screenshots, copy such as "for kids") **[UNVERIFIED]**.
- **If Families applies:** ads only from self-certified SDKs, no personalized ads or remarketing, a neutral age screen for mixed audiences, restrictions on disruptive ads and launch interstitials, and no ad identifiers sent in child-only apps [3][13].
- **Teacher Approved** is an optional rating that only Families-compliant apps can opt into, with no guarantee of inclusion [3]. It doesn't apply unless you target kids.
- **For Byrdman:** declare a 13+ target audience (13–15, 16–17, 18+), keep the store copy about challenge, speedruns and ghosts, and avoid "for kids" wording. With **no ads at all**, most of the Families risk goes away. Only the declaration remains.

---

## 4. Offline implications

| Area | Implication |
|---|---|
| **Ads** | They need a network. Show the rewarded button **only when an ad has loaded**, and never gate progress on an ad. Offline players simply don't see the offer. |
| **IAP verification** | `queryPurchasesAsync` reads the Play Store app's local cache without a network call [28]. Developers disagree on how long that cache lasts: some report it works for long periods, others report failures after 8–12 hours offline [28] **[UNVERIFIED]**. **Keep your own entitlement flag** in its own preferences file (excluded from backup) after a purchase is verified and acknowledged, and re-check with Play on resume [26][28]. Purchases must be acknowledged, or Play refunds them automatically [29]. |
| **Play Pass** | Play Pass unlocks the same IAP. Detect it on resume through the Billing API [26]. |
| **Deterministic leaderboards and ghosts** | Payments must never touch ranked inputs. Ranked or daily runs disable assists, power-ups and revives, so a rewarded "revive" is only allowed in unranked Endless or practice. The paid unlock adds *stages*, not *advantages*. Leaderboards for Endless and the daily stay fully open to free players. |

---

## 5. Discoverability and economics

### Realistic installs

- With no marketing, a new game on Play gets "hundreds to low thousands" of installs in month one. One developer got about 2,000 Android installs in a month with store listing work. Others saw 10–30 installs a day, or 3,817 in total [30] **[mostly OLD]**.
- Outliers come from Reddit or community posts. Idle Pixel Fantasy reached 23k players and $4.8k in 5 days [30].
- **Retention drives everything.** GameAnalytics medians are D1 about 22%, D7 about 4% and D30 about 0.7%. The top 10% reach about 40% / 12% / 4% [31]. Play's algorithms and featuring editors reward rating quality and retention. No official featuring criteria turned up **[gap]**. Google's indie programs are now funds rather than a festival [32].

### Revenue scenarios (net of fees, US-skewed traffic)

**Assumptions:**
- **L** = lifetime active days per install = 4 (between median and good D1–D30 retention [31]).
- **r** = rewarded views per DAU = 0.5 (opt-in only).
- **eCPM_r** = $8 global rewarded (low end of Playwire's 2025 range of $8–18 [11b]). US-only can reach $25+ [11b] **[UNVERIFIED]**.
- **fee** = 20% blended (from §3).
- Unlock conversion **c_u** = 2–4% of installs [4][5].
- Remove-ads conversion **c_ra** = 0.1–0.5% [24].
- Cosmetic payer rate **c_p** = 1%, average spend $3 [25].
- Premium sales **S** are entered directly.

**Formulas:**

- Rewarded ads = I × L × r × eCPM_r / 1000 = I × $0.016
- Unlock = I × c_u × P × (1 − fee)
- Cosmetics = I × c_p × $3 × (1 − fee)
- Premium = S × P × (1 − fee)

| Installs (I) | Rewarded ads only | Ads + $2.99 remove-ads | **Free + $3.99 unlock** (no ads) | Unlock + rewarded ads | Cosmetic packs |
|---|---|---|---|---|---|
| 1,000 | $16 | $18–28 | **$64–128** | $80–144 | $24 |
| 10,000 | $160 | $184–280 | **$640–1,277** | $800–1,437 | $240 |
| 100,000 | $1,600 | $1,840–2,796 | **$6,384–12,768** | $8,000–14,368 | $2,400 |

**Premium at $3.99** (net $3.19 per sale): 100 sales → $319, 1,000 → $3,192, 10,000 → $31,920. Paid listings convert page views to installs far less often than free ones, since about 96% of downloads are free-to-play [22]. So the same store traffic produces many fewer sales than it would free installs **[UNVERIFIED magnitude]**.

> **2026-12-01 (#131):** the launch price is $4.99, not $3.99. At the same conversion range the unlock column scales by 4.99/3.99 (about 1.25×; net about $3.99 per sale after the 20% fee): for example $80–160 at 1,000 installs. Conversion may dip at the higher price; a later price experiment can test $3.99 against it. The figures above are kept as researched.

**Reading the table:** at every scale the unlock earns about 4–8× what rewarded ads earn. Ads add about 10–25% on top of an unlock and cost a week or more of compliance work.

---

## 6. Recommendation for Byrdman

> **Superseded in part:** Option 1 was chosen, with changes (audience includes children under 13; one free/locked table; how the unlock is stored); see the Decision at the top.


### Option 1 (recommended): Free demo + one-time "Full Flight" unlock, no ads at launch

- **Free:** World 1 (4 stages and boss), Tutorial, Training, Endless, Daily challenge with streaks, Zen, ghosts, missions, coin shop (earned coins only), Play Games leaderboards for Endless and the daily (dropped 2026-11-30 — see `research/PLAY-GAMES.md` (#50 closed)).
> **2026-12-01 (#130, #131, #132):** as decided for launch, Full Flight is $4.99 for Worlds 3–10 plus the ending, the paywall follows the World 2 boss, and the Supporter Pack is off sale. The recommendation below is kept as researched.

- **One non-consumable IAP, "Full Flight", $3.99 US** (local prices auto-converted; consider $2.99 in low-income markets). It unlocks Worlds 2–7, bonus stages, remix, practice for every stage, hidden-feather tracking past World 1, and seasonal events. The paywall shows **after the World 1 boss**, with a clear "Full game: 6 more worlds" panel. Never show it mid-run.
- **Optional later:** a $1.99–4.99 "Supporter Pack" with exclusive hats and skins and a thank-you credit. It is cosmetic only, and coins stay earn-only.
- **Ads: none.** Declare "No ads". No UMP or CMP needed. Data safety stays minimal. Families exposure is limited to the target-audience declaration (13+).
- **Build:** Play Billing (v8) wrapper, entitlement cache in its own non-backed-up prefs file with re-query on resume, purchase acknowledgement, restore-purchase button, Play Pass compatible. Apply to Play Pass once reviews are in.
- **Risks:** about 95%+ of players never pay. Missing the "fake free" tension that hurt Super Mario Run requires saying "Free to try, one-time unlock, no ads" in the listing. A $3.99 price may still feel high on Android, so A/B test $2.99 vs $3.99 with Play Console price experiments.

### Option 2: Option 1 + opt-in rewarded ads (v1.1, only if Option 1 passes about 10k installs)

- **Rewarded ads appear only:** on the results screen for "double coins" (capped at 3 a day), and for an "extra continue" in **unranked** Endless or Practice.
- **Rewarded ads never appear:** in ranked, daily or boss runs, in Zen mode, as interstitials or banners, or for anyone who bought Full Flight (the unlock removes the offers).
- **Build:** AdMob + UMP (EEA/UK/CH + US states), "Contains ads" declaration, Data safety update, max ad content rating G, and the button hidden when no ad has loaded or the device is offline.
- **Risks:** compliance overhead for about +$160 per 10k installs. Families scrutiny goes up if the marketing reads as aimed at kids.

### Option 3: Premium $2.99–3.99 + Play Pass

- **Build:** set a price before the first publish, add the Play licensing check, no IAP, no ads. Apply to Play Pass.
- **Pros:** simplest build, cleanest reviews, and Byrdman can still go free later [9].
- **Risks:** few installs without marketing, so daily-challenge and leaderboard communities stay small. Inclusion in Play Pass isn't guaranteed.

**Ranking:** Option 1, then Option 2 as an add-on, then Option 3. Option 1 keeps the one-way door open (free → paid is impossible, but adding an IAP is easy), protects leaderboard fairness, and avoids the ad compliance work that only pays off at large scale.

---

## Sources

1. Android Developers Blog, "Play expanded billing" (June 2026): https://android-developers.googleblog.com/2026/06/play-expanded-billing.html
2. Play Console Help, Service fees: https://support.google.com/googleplay/android-developer/answer/112622?hl=en
3. Play Console Help, Families policy: https://support.google.com/googleplay/android-developer/answer/9893335?hl=en
4. 9to5Mac, Super Mario Run conversion (2017) [OLD]: https://9to5mac.com/2017/01/03/super-mario-run-revenue-conversion/ and MobileSyrup (Nintendo 5%): https://mobilesyrup.com/2017/01/31/5-percent-of-super-mario-run-players-have-paid-to-unlock-the-full-game/
5. Super Mario Run official revenues, PocketGamer.biz [OLD]: https://www.pocketgamer.biz/super-mario-run-official-revenues/ ; IBTimes (WSJ analyst: cheap unlocks under 5%): https://ibtimes.com/super-mario-run-sales-nintendos-mobile-title-amasses-78-million-downloads-just-5-2484073
5a. PocketGamer.biz, "Free-to-Start is DOA" (Jan 2017) [OLD]: https://www.pocketgamer.biz/free-to-start-is-doa/
6. Game Developer, "Going free post-mortem" [OLD]: https://www.gamedeveloper.com/business/going-free-post-mortem ; PocketGamer.biz, "Are paid apps dead": https://www.pocketgamer.biz/indie-mavens-are-paid-apps-dead/
7. Google Play Console, Play Pass: https://play.google.com/console/about/googleplaypass/
8. Play Console Help, Target audience and app content: https://support.google.com/googleplay/android-developer/answer/9867159?hl=en
9. Play Console Help, Set up your app's prices: https://support.google.com/googleplay/android-developer/answer/6334373?hl=en
10. Play Billing deprecation FAQ: https://developer.android.com/google/play/billing/deprecation-faq ; RevenueCat on PBL 8: https://www.revenuecat.com/blog/engineering/play-billing-8-migration
11. Adjust 2025 report via GameDev Reports: https://gamedevreports.substack.com/p/adjust-mobile-games-insights-report ; MAF conversion benchmarks: https://maf.ad/en/blog/mobile-game-conversion-rates/
11b. Playwire, AdMob eCPM benchmarks (2025): https://www.playwire.com/blog/admob-ecpm-benchmarks-what-publishers-should-expect ; Appodeal Q4 2024: https://appodeal.com/the-mobile-ecpm-report-updated-q4-2024-view
12. Unity, rewarded video study [OLD]: https://blog.unity.com/games/new-study-reveals-the-future-of-mobile-game-monetization
12a. Tapjoy [OLD]: https://medium.com/tapjoy/mobile-gamers-prefer-rewarded-ads-by-4-to-1-margin-tapjoy-research-finds-bb107c6266dc
12b. InMobi (2022): https://www.inmobi.com/blog/2022/06/01/what-consumers-really-think-about-rewarded-video-ads
13. Families Self-Certified Ads SDK policy: https://support.google.com/googleplay/android-developer/answer/12918983 ; AdMob child-directed: https://support.google.com/admob/answer/6223431?hl=en
14. Google consent management requirements (EEA/UK/CH): https://support.google.com/admob/answer/13554116?hl=en
15. AdMob US state privacy: https://support.google.com/admob/answer/9561022 ; https://developers.google.com/admob/unity/privacy/us-states
16. Play Console Help, Ads declaration and "Contains ads": https://support.google.com/googleplay/android-developer/answer/9859455 ; Unexpected interstitials policy (2022): https://support.google.com/googleplay/android-developer/answer/14554661
17. Mekorama, Wikipedia: https://en.wikipedia.org/wiki/Mekorama
17a. PC Gamer, Proun pay-what-you-want [OLD]: https://www.pcgamer.com/proun-pirated-by-40-of-players-pay-what-you-want-model-did-pretty-badly-says-creator
18. Dadish App Store listing (Remove Ads IAP): https://apps.apple.com/app/id1482353224 ; Dadish 3D: https://apps.apple.com/ro/app/dadish-3d/id6479280861
19. Android Central, Alto's Odyssey on Android [OLD]: https://www.androidcentral.com/altos-odyssey ; PocketGamer.biz on Noodlecake: https://www.pocketgamer.biz/snowman-team-up-with-noodlecake-to-bring-altos-odyssey-to-android
20. AppGoblin, Geometry Dash Lite [UNVERIFIED]: https://appgoblin.info/apps/com.robtopx.geometryjumplite ; Wikipedia: https://www.wikiwand.com/en/articles/Geometry_Dash
21. Jules Baculard, "Are premium games on mobile dead?" (2022 data): https://julesbaculard.substack.com/p/are-premium-games-on-mobile-dead
22. GameDev.net, premium releases up 77% in 2025: https://gamedev.net/news/4367/ ; Pocket Tactics: https://www.pockettactics.com/premium-mobile-games-increase
23. AppFollow, monetization insights from reviews: https://appfollow.io/blog/what-mobile-game-players-want-monetization-insights-from-app-store-reviews
23a. Unstar.app 2026 [UNVERIFIED]: https://unstar.app/blog/gaming-app-reviews-what-mobile-gamers-hate-most-2026
23b. ConPro 2024 dark-patterns review study: https://ieee-security.org/TC/SPW2024/ConPro/papers/sameen-conpro24.pdf
24. Game Developer, Breakout Ninja remove-ads IAP [OLD]: https://gamedeveloper.com/business/-i-breakout-ninja-i-dev-highlights-the-waning-appeal-of-ad-removal-iaps
25. Unity, IAP guide (1–3% of DAU buy): https://unity.com/resources/in-app-purchases-guide
26. RevenueCat, Play Pass integration: https://www.revenuecat.com/docs/platform-resources/google-platform-resources/google-play-pass.md
27. Play Console Help, Refunds: https://support.google.com/googleplay/android-developer/answer/2741495?hl=en ; EEA/UK: https://support.google.com/googleplay/answer/15576634
28. Query purchases (local cache): https://ploxtoolsdeveloper.github.io/PloxTools.github.io/plugins/billing/implementation/query_owned_purchases ; offline-cache discussion [UNVERIFIED]: https://kiwix.lema.org/stackoverflow.com_en_all_2023-11/questions/74748808/purchase-cache-validity-for-google-play-billing-library-5
29. Play Billing integration (acknowledge purchases): https://developer.android.com/google/play/billing/integrate
30. Game Developer, first-month marketing postmortem [OLD]: https://www.gamedeveloper.com/business/marketing-my-latest-mobile-game-postmortem-of-the-first-month ; 80.lv, Idle Pixel Fantasy: https://80.lv/articles/no-marketing-no-microtransactions-usd4-8k-and-23k-players-in-5-days-one-indie-story
31. GameAnalytics 2026 benchmarks summary: https://gamedevreports.substack.com/p/gameanalytics-mobile-and-pc-game
32. Google Indie Games Fund 2026: https://blog.google/intl/en-africa/products/android-chrome-play/indie-games-fund-2026-meet-the-selected-studios-in-africa/
