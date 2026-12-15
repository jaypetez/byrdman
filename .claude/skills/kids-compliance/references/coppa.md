---
topic: coppa
last_verified: 2026-11-28
refresh_after_days: 90
volatility: medium
sources:
  - https://www.federalregister.gov/documents/2025/04/22/2025-05904/childrens-online-privacy-protection-rule — amended COPPA Rule, 90 FR (2025-04-22); effective 2025-06-23; compliance 2026-04-22 except §312.11(d)(1), (d)(4), (g) (dates confirmed via the govinfo/regulations.gov copies in search, 2026-11-28) [primary]
  - https://www.ftc.gov/legal-library/browse/rules/childrens-online-privacy-protection-rule-coppa — FTC COPPA Rule page (not re-read 2026-11-28) [primary]
  - https://www.ftc.gov/business-guidance/resources/complying-coppa-frequently-asked-questions — FTC COPPA FAQ (body pre-dates the 2025 amendments; not re-read 2026-11-28) [primary]
  - https://www.davispolk.com/insights/client-update/ftc-prioritizes-coppa-enforcement-new-compliance-obligations-take-effect — amended Rule in full effect; separate consent for third-party disclosure (read via search 2026-11-28) [secondary]
  - https://www.whitecase.com/insight-alert/unpacking-ftcs-coppa-amendments-what-you-need-know — mixed-audience definition added; two-step analysis unchanged (read via search 2026-11-28) [secondary]
  - https://www.toyassociation.org/PressRoom2/News/2026-News/updated-coppa-rule-requirements-take-effect-april-22.aspx — 2026 compliance-date reminder (search 2026-11-28) [secondary]
---

# COPPA (US)

**How to use:** read "Applies to Byrdman?" first, then run "Check in our build" against the code
and `byrdman-facts.md`. Re-verify every `[FLUX]`/`[VERIFY]` item and every Watch-list item that
is due before citing it.

## Applicability at a glance

| Question | Answer for Byrdman | Why |
|---|---|---|
| Is Byrdman "directed to children"? | **Treat as yes (child-directed or mixed audience).** | We declared an under-13 target audience on Play; the FTC's factors include subject matter, visual content, animated characters, audience composition and the operator's own statements. |
| Chronary's "only on actual knowledge" posture? | **Does not apply.** | That is for general-audience services. A child-directed service owes COPPA duties whether or not it knows a particular user's age. |
| Does Byrdman collect "personal information" from children? | **Designed not to.** | No accounts, no names, no chat, no photos, no location, no ads, no analytics SDK of our own, no network of its own. Purchases carry no account id (dropped in #123). The open questions are the Play Billing Library's own diagnostics (not declared on the Data safety form since the owner's "No" of 2026-12-04; declared as Diagnostics before; #118, #128) and Android Auto Backup. See rule blocks below. |
| So what does COPPA require today? | Keep it that way, prove it, and say so accurately. | No PI collected → no verifiable parental consent (VPC) needed. Every new SDK, network call or identifier reopens this. |

## Rule blocks

### Child-directed vs mixed audience [FLUX]
- **Requirement:** A service directed to children must give notice and get VPC before collecting
  PI from children. The 2025 amendments add a defined **"mixed audience website or online
  service"**: a child-directed service whose primary audience is not children. Such a service may
  use a **neutral age screen** before collecting any PI and treat under-13s as children; it may
  not collect PI before the screen. The FTC kept its existing two-step analysis for deciding mixed
  audience.
- **Citation:** 16 CFR §312.2 (definitions, as amended); 90 FR (2025-04-22).
- **Status as of 2026-11-28:** In force; compliance date 2026-04-22 has passed.
- **Applies to Byrdman?** Yes. Whether we are "primarily" child-directed or mixed audience only
  matters once we collect PI. Today we collect none, so no age screen is required by COPPA.
- **Check in our build:** [ ] No PI collected anywhere a child can reach. [ ] If any feature
  ever needs PI (leaderboards, cloud save, contact form, crash reports), it ships behind a neutral
  age screen (no pre-filled year, no "you must be 13" hint) with under-13s kept off it, or with VPC.

### Personal information includes persistent identifiers [VERIFY detail]
- **Requirement:** PI includes a persistent identifier that can recognise a user over time and
  across services (cookie, device ID, IP, customer number). Collection for **support for the
  internal operations** of the service (e.g. maintaining or analysing functions, fraud prevention,
  fulfilling a request) is exempt from notice and consent, provided the identifier is used for
  nothing else (no behavioural ads, no profiling). The 2025 amendments add biometric identifiers
  to PI. The online notice must state "the specific internal operations for which the operator
  has collected a persistent identifier" (16 CFR 312.4(d)(3); LII read by legal-reviewer
  2026-12-01, [VERIFY on eCFR]).
- **Citation:** 16 CFR §312.2 ("personal information", "support for the internal operations");
  §312.5(c)(7).
- **Applies to Byrdman?** Our own code sends no persistent identifier. The per-install
  obfuscated account id that purchases used to carry was dropped on 2026-12-01 (#123): it was
  optional, the signature check didn't use it, and no Data safety exemption clearly covered it.
  Builds before #123 left the install id in `full_flight.xml`; `FullFlight` deletes it on the
  next launch. What remains is the Play Billing Library's own diagnostics (sent by Google's SDK
  through datatransport). They are **not** declared: the Data safety answer has been "No" since
  2026-12-04 (#118, `research/DATA-SAFETY.md`). The private #127 trigger fired 2026-12-14 (#7:
  per-session and per-purchase-attempt random ids); answer under owner review.
  Whether that is "collection" by us under COPPA, and whether it fits 312.5(c)(7) when Google
  also uses the logs to improve its library, is an **ask-legal** item (#128).
- **Check in our build:** [ ] No `setObfuscatedAccountId` / `setObfuscatedProfileId`
  (`PurchaseFlowTest` fails if one comes back). [ ] No Android ID, AAID, account email or
  hardware ID read anywhere. [ ] If relying on 312.5(c)(7), the privacy policy names the
  specific internal operations and the safeguards (312.4(d)(3); LII read 2026-12-01, [VERIFY on
  eCFR]).

### 2025 amendments: written programs [FLUX]
- **Requirement:** Operators must keep a **written children's data retention policy** (purposes,
  business need, deletion timeframe; no indefinite retention) and a **written information security
  program** proportionate to the data. Separate VPC is required before **disclosing** children's
  PI to third parties (e.g. for targeted advertising) unless the disclosure is integral to the
  service.
- **Citation:** 16 CFR §§312.10, 312.8, 312.5(a)(2) as amended. [VERIFY section numbers]
- **Status as of 2026-11-28:** In force since 2026-04-22.
- **Applies to Byrdman?** Thin today (no PI). The retention policy can be one paragraph in the
  privacy policy: "we collect no personal information from children; game progress stays on your
  device". Required in substance the moment any PI is collected.
- **Check:** [ ] Privacy policy states what is (not) collected, the Play Billing Library's
  diagnostics (not declared on the Data safety form since 2026-12-04, an owner-accepted risk), and Google Play's own role as an
  independent party for payments.

### Enforcement themes that bite games
- **Epic Games (Fortnite), 2022:** a COPPA penalty plus a separate order and refunds over
  **dark patterns that led to unwanted in-game purchases**, including by children. [VERIFY
  amounts and dates on ftc.gov before citing.]
- **Apple (2014), Google (2014), Amazon (2016–17):** FTC actions over children's in-app purchases
  made without the account holder's informed consent; refunds ordered. [VERIFY]
- **Lesson for Byrdman:** a purchase a child can complete without a grown-up's informed action,
  or copy that pressures a child to buy, is an FTC Act §5 unfairness risk on its own, separate
  from COPPA. See `iap-parental-gate.md`.

## Watch list

| Item | Recheck by |
|---|---|
| FTC COPPA FAQ rewritten for the 2025 amendments (mixed audience, retention policy wording) | 2027-02-28 |
| Any FTC policy statement or case on app-store age signals and COPPA "actual knowledge" | 2027-02-28 |
| COPPA 2.0 / KOSA in Congress (would extend protections to teens; not law as of last check) [VERIFY status] | 2027-01-31 |
| State children's privacy and app-store accountability laws (TX SB 2420 in effect; UT, LA delayed) — see `google-play.md` Age Signals | 2027-01-31 |

## Unverified / low confidence

- Section numbers for the retention-policy and security-program duties were not read on the
  eCFR text on 2026-11-28 (search snippets only).
- Whether the amended Rule's online-notice duties apply when an operator collects **no** PI
  under any exception: not confirmed; conservative position is to publish a short notice anyway
  (Play requires a privacy policy regardless).
- Epic, Apple, Google and Amazon case details are from knowledge, not re-read this run.
- COPPA 2.0 / KOSA status not checked this run.
