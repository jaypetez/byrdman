---
topic: google-play
last_verified: 2026-11-28
refresh_after_days: 60
volatility: high
sources:
  - https://support.google.com/googleplay/android-developer/answer/9893335?hl=en — Families policy requirements (page undated; read in full 2026-11-28) [primary]
  - https://support.google.com/googleplay/android-developer/answer/12918983 — Families Self-Certified Ads SDK program (not re-read 2026-11-28; linked from the Families page) [primary]
  - https://support.google.com/googleplay/android-developer/answer/10787469?hl=en — Data safety section (change log last entry 2023-12-05; read 2026-11-28; payment-exemption conditions re-read 2026-12-01) [primary]
  - https://support.google.com/googleplay/android-developer/answer/14151465 — testing requirements for new personal accounts (12 testers opted in continuously for the preceding 14 days; an opt-out restarts that tester's run; silent on whether a new build resets anything; read 2026-11-29) [primary]
  - https://support.google.com/googleplay/android-developer/answer/9842756?hl=en — Play App Signing, upload key reset (read 2026-11-28) [primary]
  - https://developer.android.com/google/play/billing/deprecation-faq — Billing Library deprecation table (read in full 2026-11-29: v7 2026-08-31 / ext. 2026-11-01; v8 2027-08-31 / ext. 2027-11-01; v9 2028-08-31 / ext. 2028-11-01) [primary]
  - https://support.google.com/googleplay/android-developer/answer/16569691 — Play Age Signals API and US state app-store laws (search snippets 2026-11-28; versions conflict) [primary]
  - https://www.manchesterdigital.com/post/foresight-mobile/google-gave-you-two-deadlines-for-the-same-play-billing-change — PBL v7 cut-off 2026-08-31 (2026; its "v8 by 2027-08-31" reading is superseded by the official table: 2027-08-31 is v8's own cutoff) [secondary]
  - https://betanews.com/article/google-play-age-signals-api-global-rollout/ — Age Signals rollout; UT and LA laws delayed (2026) [secondary]
---

# Google Play policy for a kids-audience game

## Applicability at a glance

| Policy | Applies? | Why |
|---|---|---|
| Families policy | **Yes** | Our declared target audience includes children (Target audience and content). |
| Families Self-Certified Ads SDK program | **No (n/a)** | We ship no ads and no ad SDK. It would apply the day an ad SDK is added; then only certified SDK versions may serve children or unknown-age users. |
| Neutral age screen (Play) | **Not today** | Play requires it for mixed-audience apps that serve ads or use non-child-approved SDKs to children. We have neither. |
| Teacher Approved | Optional | Only Families-compliant apps can opt in; inclusion not guaranteed. |
| Data safety form | **Yes, required even with no data collected** | |
| Play Billing (payments policy) | **Yes** | Digital goods (Full Flight, Supporter Pack) must be sold through Play Billing. |
| IARC content rating | **Yes** | Required for every app; answers must stay accurate (Families rule 3). |
| Closed-testing rule | **Yes** | Personal account created after 2023-11-13. |

## Rule blocks

### Target audience and content
- **Requirement:** Declare the target age groups in Play Console → App content → Target audience
  and content. Pick several groups only if the app suits each. Google may dispute the declaration
  from imagery or wording. Misstating it can lead to removal or suspension. Apps for babies,
  toddlers and preschoolers pick only "Ages 5 & under".
- **Citation:** Families policy page (read 2026-11-28).
- **Applies?** Yes. Our decision: includes under-13 (exact bands are the owner's call in the
  play-console walkthrough; do not include "5 & under" for a platformer with bosses).
- **Check:** [ ] Store listing art and copy match the declared ages. [ ] The declaration in
  Console matches `PUBLISHING.md`.

### Families policy requirements (when children are in the audience)
- **Requirement (summary of the page, 2026-11-28):**
  1. Content appropriate for children. 2. No webview-only or affiliate apps. 3. Accurate Target
  audience, Data safety and IARC answers. 4. Disclose any PI/sensitive data from children,
  including via SDKs; child-only apps must not transmit AAID, SIM serial, build serial, BSSID,
  MAC, SSID, IMEI, IMSI (mixed-audience: not from children or unknown-age users); child-only apps
  targeting API 33+ should not request `AD_ID`; no device phone number; child-only apps must not
  request location or collect precise location. 5. Only SDKs approved for child-directed services
  (mixed: only behind a neutral age screen or without collecting children's data). 6. AR safety
  warning. 7. Social features need an online-safety reminder, adult controls, and adult
  verification before children share PI; anonymous/stranger chat apps must not target children
  (expanded 2026-08-26 [FLUX]). 8. Comply with COPPA, GDPR and other laws, including SDKs.
- **Monetisation lines that apply even with no ads:** no "shocking or emotionally manipulative
  tactics to encourage … in-app purchases"; must distinguish "virtual game coins versus real-life
  money". Google may act on "overly aggressive commercial tactics".
- **Applies?** Yes, all of it. Items 6–7 are n/a (no AR, no social).
- **Check:** [ ] Merged manifest has no `AD_ID`, location, phone-state or Bluetooth permissions.
  [ ] No SDK beyond Play Billing (check `libs.versions.toml` and the dependency tree). [ ] Coin
  prices never look like money; Full Flight and Supporter Pack show Play's real price. [ ] No
  timers, guilt or "your bird is sad" copy near a paywall.

### Families Self-Certified Ads SDK program — n/a
- Applies only if ads are added. `PUBLISHING.md` "Ads" keeps the reference notes. Re-open this
  file's ad rules before any ads work: certified SDK versions only, no personalised ads or
  remarketing for children or unknown-age users, no launch interstitials, rewarded ads closable
  after 5 seconds, ads not disguised as content.

### Teacher Approved
- Opt-in rating for Families-compliant apps; inclusion is not guaranteed. A later, optional step.

### Data safety form
- **Requirement:** Every app completes it, even with no data collected. A privacy policy link is
  needed to complete it. Data processed only on the device is not "collected". Data a payment
  service (Google Play billing) collects need not be declared if **both** hold: "Your app never
  accesses this information" and "The payment service collects this information directly from
  the user" (read live by legal-reviewer 2026-12-01). Still consider purchase history and any
  data the service sends back (e.g. for anti-fraud). Transfers to a service provider acting for
  us are not "sharing". The form asks whether users
  can request deletion. Discrepancies with app behaviour are enforced.
- **Citation:** Data safety help page (read 2026-11-28; payment-exemption conditions re-read
  2026-12-01).
- **Applies?** Yes. **Owner decision 2026-12-04:** "No" to "collect or share any of the required
  user data types", plus the Families commitment badge. It is a judgment call that treats the
  Play Billing Library's diagnostics as Google's, against this page's rule that SDK data counts
  as the app's; an accepted risk (`research/DATA-SAFETY.md`). It replaced the 2026-12-01 answer
  (App info and performance → Diagnostics, collected by the Play Billing Library, not shared,
  required, Analytics and App functionality, encrypted in transit). Revisit, and declare
  Diagnostics again, if Google answers #118 that way, #127 finds an identifier, counsel answers
  #128, Play flags it, or Billing or datatransport changes version. Purchases carry no account id
  (#123). Evidence: `android-game/research/DATA-SAFETY.md`. If Play Games Services
  ships, the answers change (PGS collects data by default).
- **Check:** [ ] Answers match the merged manifest and SDK list for this exact release (except the owner's accepted Billing-diagnostics risk of 2026-12-04 above: flag it only if a revisit trigger in `research/DATA-SAFETY.md` has fired). [ ] Privacy
  policy URL live and consistent.

### Play Billing and payments
- **Requirement:** In-app digital goods use Play's billing system. New apps and updates must use a
  supported Billing Library version. Per the official deprecation table (read 2026-11-29): v7's
  deadline was 2026-08-31 (extension 2026-11-01), so **v8 or later is already required**;
  **2027-08-31 is v8's own deadline** (extension 2027-11-01), after which new apps and updates
  need **v9 or later** (v9's deadline is 2028-08-31). The deadline gates publishing, not running
  apps.
- **Applies?** Yes. We use 8.3.0, which is fine today; the v9 migration must land before
  2027-08-31 (plan it by 2027-04 so a release can go out with margin).

### IARC content rating
- **Requirement:** Complete the IARC questionnaire in Console; ratings issue per region (ESRB,
  PEGI, USK, ClassInd and others). Declare interactive elements honestly, including in-app
  purchases (shown as "In-Game Purchases" or similar). [VERIFY current labels at run time]
- **Check:** [ ] Answers reflect cartoon violence against enemies and bosses, no blood, no chat,
  no location sharing, digital purchases present.

### Closed testing (new personal accounts)
- **Requirement:** Personal accounts created after 2023-11-13 must run a closed test with **at
  least 12 testers opted in continuously for the 14 days** before applying for production access.
- **Status:** Confirmed on Google's help page, 2026-11-28. Third-party reports that a rejected
  application restarts the clock: [VERIFY].

### Play App Signing and the upload key
- New apps are enrolled automatically when an AAB is uploaded (the page now describes
  "quantum-ready, hybrid signing" with Google-generated keys [FLUX]). A lost or leaked upload key is
  reset from the Play app signing page → "Request upload key reset", uploading a new certificate
  exported with `keytool -export -rfc -keystore <new.jks> -alias upload -file upload_certificate.pem`.
  The menu path read on 2026-11-28 was "Protected with Play > Play Store protection > Manage Play
  app signing"; Console menus drift, trust the screen.

### Play Age Signals API and US app-store laws [FLUX]
- Texas SB 2420 (App Store Accountability Act) is reported in effect after a federal appeals court
  stayed the injunction; Google's docs say the API returns signals for eligible Texas users whose
  accounts were created after 2026-05-28. Utah and Louisiana laws were reported delayed. What a
  developer must do with the signal (and whether a no-PI game must call the API at all) is
  [VERIFY] — check Google's current integration guide and the statutes before relying on this.

## Watch list

| Item | Recheck by |
|---|---|
| Families policy page changes (Policy announcements / "Upcoming new policies") | 2027-01-31 |
| Billing Library: v9 migration planned and the official table re-read (v8 cutoff 2027-08-31) | 2027-02-28 |
| Age Signals API: Texas live behaviour, UT/LA/AL/CA dates, developer duties | 2027-01-15 |
| Whether Play Games Services is allowed for declared child age groups (issue #57) | before batch 18 |
| Closed-testing rule unchanged (12 × 14) | at each walkthrough run |

## Unverified / low confidence

- IARC questionnaire labels are from knowledge.
- Age Signals: Google's help page versions conflicted in search results on 2026-11-28.
- The Families Self-Certified Ads SDK page was not re-read (n/a today).
