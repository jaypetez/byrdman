---
topic: byrdman-facts
last_verified: 2026-12-10
refresh_after_days: 30
volatility: high
sources:
  - docs/PUBLISHING.md — progress, decisions, Full Flight and Supporter Pack setup [primary, repo]
  - docs/research/MONETIZATION.md — Decision (2026-11-27) and the Families notes [primary, repo]
  - docs/DESIGN.md — game rules, saves, Full Flight gating [primary, repo]
---

# Byrdman facts: where to look (a map, not copies)

Read these at review time; they change every batch. Quote the line you rely on.

**Changes at launch:** `docs/research/LAUNCH.md` §1 (2026-12-01) replaces the price,
the free worlds, the Supporter Pack and the times-table gate below: Worlds 1–2 free (#130),
Full Flight $4.99 (#131), Supporter Pack off sale (#132), and a number-keypad gate (#109). The
rows below include #130, #131 and #132 since PR #233 (launch/01, 2026-12-01), and #109 since launch/05 (2026-12-02).

| Fact | Where it lives | As of 2026-12-02 |
|---|---|---|
| Target audience on Play | `PUBLISHING.md` Decisions table; `MONETIZATION.md` Decision | **Includes children under 13.** Families policy applies. |
| Monetisation | `MONETIZATION.md` Decision | Free to try; one-time **Full Flight** `full_flight` $4.99 (Worlds 3–10 but World 3's first stage, the ending and remix; Worlds 1–2, stage 3-1 and seasonal events free, #130, #131, #155, #277; a glimpse of World 3 before the once-only offer and a trailer on the paywall, #277); **Supporter Pack** `supporter_pack` $2.99 (cosmetic, **off sale for 1.0**, #132: `SupporterPack.ON_SALE = false`, no screen, no price query, past owners keep it); Play Pass application later. **No ads.** |
| The grown-up check (parental gate) | `engine/src/commonMain/kotlin/com/jaypetez/byrdman/ui/ParentGate.kt`; purchase flows in `ui/Menu.kt` (both in `:engine` since R3, #29) | A number keypad (two-digit sum or 4×4–9×9, new question each try, 30 s wait after 3 misses; #109). Since #32 it comes **before any price**: every way into the Full Flight panel (locked card tagged "ASK A GROWN-UP", Settings' row, REMIX, the World 2 boss glimpse's ASK A GROWN-UP button) and the dormant Supporter Pack screen opens it first, the paywall never opens by itself, and BUY on a panel reached through it opens the store's sheet directly. RESTORE PURCHASE in Settings, RESET PROGRESS (#180) and the privacy policy link (#138) are behind it too. `NoPriceBeforeGateTest` walks every screen a child reaches without it and fails on any price, BUY (coin shop aside) or offer words. An iOS-only harder question set exists behind `ParentGate.IOS_QUESTIONS`, off. Its miss count and wait are saved on the phone in `grown_up_check.xml` since #235 (so leaving the app does not skip the wait), excluded from backup and device transfer (`backup_rules.xml`, `data_extraction_rules.xml`), and never logged or sent. RESTORE (Settings, behind the check since #32, and, since #218, the paywall) only queries purchases and never opens the purchase sheet. |
| Billing | `engine/.../billing/*` (the shared rules: `Store`, `OneTimeProduct`, `FullFlight`, `StoreRouter`, `SupporterPack`); `androidApp/.../billing/*` (`PlayStore`, `PurchaseSignature`, `PrefsKeyValue`); `engine/src/fakes` (the fake store, debug and tests only); `androidApp/build.gradle.kts` | Play Billing Library 8 (`gradle/libs.versions.toml` `playBilling`). Purchases checked on the phone with the licence key. No obfuscated account or profile id is sent with a purchase (dropped in #123; `PurchaseFlowTest` guards it). The library sends its own diagnostics through Google datatransport (#118). Release build fails if a fake store class is compiled in. |
| Billing on iOS (#35, 2026-12-11) | `iosApp/Byrdman/StoreKitStore.swift` (StoreKit 2 behind the shared `Store`); `engine/.../host/HostBilling.kt`; `engine/.../billing/StoreBrand.kt`; tests `iosApp/ByrdmanTests/StoreKitStoreTests.swift` (StoreKitTest, `iosApp/StoreKit/Byrdman.storekit`) and `engine/src/iosMain` scanned by `IosNoNetworkTest` | App Store Kids Category, ages 9–11 (#25 decision 7). Same $4.99 `full_flight` non-consumable, behind the same grown-up check. Only StoreKit-verified transactions unlock; no `appAccountToken` or other id is sent; `AppStore.sync()` only on RESTORE; a revocation date clears the unlock at once (REVOKED). The unlock and the Ask to Buy mark (`storekit_pending`, a timestamp, kept 24 h) are files marked isExcludedFromBackup. Every buying line names the App Store and the Apple Account, never Google Play (App Review 2.3.10). App Privacy: Data Not Collected. Open: the privacy policy's iOS paragraph (site repo), and an iOS-only licences page. |
| Permissions | `androidApp/src/main/AndroidManifest.xml` | Exactly four, pinned by `checkReleasePermissions`: `VIBRATE`, plus `com.android.vending.BILLING` (from the billing library) and `INTERNET` and `ACCESS_NETWORK_STATE` (from `com.google.android.datatransport:transport-backend-cct` / `transport-runtime`, which the billing library brings to send its diagnostics). `./gradlew :androidApp:checkReleasePermissions` (in `androidApp/build.gradle.kts`, run by CI) fails the build if the release merged manifest has any other permission, or if a non-AndroidX/Kotlin SDK module is added or removed, or the billing/datatransport versions change (AndroidX and Kotlin are pinned by group only). |
| Network | grep `java.net`, `okhttp`, `HttpURLConnection`, `INTERNET` | None of our own today. The one link out is the privacy policy (Settings > ABOUT), opened in a browser only after the grown-up check (#138). Play Billing talks to the Play Store app, and its datatransport dependency uploads the library's diagnostics over HTTPS (not declared on the Data safety form since the owner's "No" of 2026-12-04, an accepted risk; it was declared as Diagnostics from 2026-12-01; #118, `research/DATA-SAFETY.md`). Any new network use is a review trigger. |
| Saves | `ui/Progress.kt` (`VERSION`), `res/xml/backup_rules.xml`, `data_extraction_rules.xml` | On-device `SharedPreferences`, plus Android Auto Backup. No account, no server. |
| Leaderboards / Play Games Services | `MONETIZATION.md` "Because the audience includes children"; issue #57; batch 18 (#50) | **Not built.** PGS collects data by default; if it ships, Data safety and the privacy policy change in the same batch, and its use for child users must be checked first. |
| Privacy policy | `engine/src/commonMain/kotlin/com/jaypetez/byrdman/ui/PrivacyLink.kt` (`URL`; the browser opener stays in `androidApp`'s `MainActivity.kt`); `PUBLISHING.md` "Privacy policy URL" | **Final by owner decision**, effective 2026-12-04 (site PR #89), at the URL in `ui/PrivacyLink.kt`; counsel questions remain on #128. In the game: Settings > ABOUT > PRIVACY POLICY, behind the grown-up check (#138); the same tab has an ungated, text-only line a child can read, "WE DON'T ASK WHO YOU ARE. YOUR GAME IS SAVED ON THIS PHONE." (`Menu.PRIVACY_NOTE`). Needed for the Data safety form and the store listing. |
| Store copy | `MONETIZATION.md` Decision | "Free to try, one-time unlock, no ads." |
| Play Console progress | `PUBLISHING.md` Progress checklist | Read the checklist; never assume. |

## Review triggers (path-based)

Run `/kids-compliance` when a change touches any of: `AndroidManifest.xml` (permissions,
`<queries>`, services), `libs.versions.toml` / `build.gradle.kts` dependencies (a new SDK),
`billing/*`, `ParentGate.kt`, purchase or paywall copy, `backup_rules.xml` /
`data_extraction_rules.xml`, anything that opens a URL or a network socket, analytics or crash
reporting, Play Games Services, store listing or privacy policy text.
