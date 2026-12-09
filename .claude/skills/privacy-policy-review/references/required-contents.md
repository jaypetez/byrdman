---
topic: privacy-policy-required-contents
last_verified: 2026-12-03
refresh_after_days: 90
volatility: medium
sources:
  - https://www.law.cornell.edu/cfr/text/16/312.4 — 16 CFR 312.4 as amended (Cornell mirror; ecfr.gov bot-blocked automated reads 2026-12-03) [primary text via mirror]
  - https://www.law.cornell.edu/cfr/text/16/312.10 — 16 CFR 312.10 retention (read 2026-12-03) [primary text via mirror]
  - https://www.govinfo.gov/content/pkg/FR-2025-04-22/html/2025-05904.htm — 90 FR 16918, FR Doc 2025-05904 (2025-04-22): effective 2025-06-23, compliance 2026-04-22 (read 2026-12-03) [primary]
  - https://support.google.com/googleplay/android-developer/answer/10144311 — Play User Data policy, "Privacy Policy" (read 2026-12-03) [primary]
  - https://support.google.com/googleplay/android-developer/answer/9893335 — Play Families policy (read 2026-12-03) [primary]
  - https://gdpr-info.eu/art-13-gdpr/ and https://gdpr-info.eu/art-12-gdpr/ — GDPR Arts 12 and 13 (mirror of the Official Journal text, read 2026-12-03) [primary text via mirror]
  - https://ico.org.uk/for-organisations/uk-gdpr-guidance-and-resources/childrens-information/childrens-code-guidance-and-resources/age-appropriate-design-a-code-of-practice-for-online-services/4-transparency/ — ICO Children's code, standard 4 (read 2026-12-03) [primary]
  - https://codes.findlaw.com/ca/business-and-professions-code/bpc-sect-22575/ — CalOPPA, Bus. & Prof. Code 22575 (mirror; leginfo returned 403, 2026-12-03) [primary text via mirror]
  - https://codes.findlaw.com/ca/civil-code/civ-sect-1798-140/ and https://www.cppa.ca.gov/regulations/cpi_adjustment.html — CCPA "business" thresholds; $26,625,000 from 2025-01-01 (read 2026-12-03) [primary / primary text via mirror]
  - https://www.privacyworld.blog/2026/11/app-store-age-verification-laws-your-questions-answered-updated/ — US app-store accountability laws, developer duties (2026-11-19) [secondary]
  - https://www.ftc.gov/legal-library/browse/ftc-policy-statement-deception — FTC Policy Statement on Deception (1983; read 2026-12-03) [primary]
  - https://www.ftc.gov/news-events/news/press-releases/2011/11/operator-social-networking-website-kids-settles-ftc-charges-site-collected-kids-personal-information — Skid-e-kids: "false privacy policy claims violated the FTC Act" (2011-11-08; read 2026-12-03) [primary]
---

# What Byrdman's privacy policy must contain

A checklist for `/privacy-policy-review` step 1. The law itself, and how it applies to Byrdman,
is in `../../kids-compliance/references/` (`coppa.md`, `google-play.md`, `uk-eu-children.md`):
read the matching rule block there for "applies to Byrdman?". This file lists only **what the
page has to say**. Quotes are verbatim fragments (the 2026-12-03 reads went through a summarizer
that shortens quotes); re-read the source before quoting a whole sentence on the page.

Tags: `[FLUX]` changed in 2025–26 or still moving; `[VERIFY]` not confirmed on a primary source,
so it can only be **ask-counsel**, never a blocker.

## A. COPPA online notice, 16 CFR 312.4(d), as amended [FLUX]

Amended by 90 FR 16918 (2025-04-22); in force since 2025-06-23, compliance date 2026-04-22 (except
312.11(d)(1), (d)(4) and (g)). Applies by design: our declared audience includes under-13s
(`coppa.md` "Applicability at a glance"). The notice must be linked, clearly labelled, from the
app's home or landing screen and wherever children's data is collected (312.4(d) lead-in).

| # | The page must say | Citation and wording |
|---|---|---|
| A0 | (In the app, not on the page.) A **prominent, clearly labelled link** to the notice on the app's home or landing screen, and wherever children's data is collected. Byrdman's link is Settings > ABOUT > PRIVACY POLICY behind the grown-up check (`ui/PrivacyLink.kt`, `Menu.PRIVACY_NOTE`): whether that placement meets the rule while the game collects nothing for the developer is **ask-counsel** | 312.4(d) lead-in: a "prominent and clearly labeled link" on "the home or landing page or screen" |
| A1 | The **name, address, telephone number and email address** of every operator, or of one operator who answers all inquiries. **Byrdman:** the owner decided on 2026-12-03 to publish no phone number on the privacy page (name, support email and a PO box only), so a missing phone is **ask-counsel** (#128), not a blocker. This covers the privacy page only; the Play Console trader details are separate (`PUBLISHING.md`) | 312.4(d)(1): "The name, address, telephone number, and email address of all operators"; or "one operator who will respond to all inquiries" |
| A2 | What it collects from children, how it uses it, and its **disclosure practices** | 312.4(d)(2) |
| A3 | The **identities and specific categories of third parties** it discloses children's personal information to, and why | 312.4(d)(2): "the identities and specific categories of any third parties to which the operator discloses personal information" and "the purposes for such disclosures". Whether this wording is new in 2025: [VERIFY] |
| A4 | Its **data retention policy**: the purposes, the business need, and a deletion timeframe; never "indefinitely" | 312.4(d)(2) requires "the operator's data retention policy as required under § 312.10"; 312.10: "for only as long as is reasonably necessary", "may not be retained indefinitely", "a timeframe for deletion" |
| A5 | If a persistent identifier is collected under the internal-operations exception, **the specific internal operations**, and **the measures that keep the identifier from being used to contact a specific person, build a profile or serve behavioural advertising** | 312.4(d)(3): "If applicable, the specific internal operations for which the operator has collected a persistent identifier pursuant to § 312.5(c)(7)", and the safeguards (`coppa.md`: "operations and the safeguards"; safeguards wording read through a summary 2026-12-03 [VERIFY]). Whether Play Billing's diagnostics are ours to disclose is byrdman #128 |
| A6 | (Audio of a child's voice: n/a, Byrdman records none) | 312.4(d)(4) |
| A7 | That a parent can **review** and **have deleted** the child's information, and **refuse further collection or use**, and how to do each | 312.4(d)(5): "that the parent can review or have deleted the child's personal information" and "refuse to permit further collection or use". The procedures wording: [VERIFY] |
| A8 | (Direct notice to parents, 312.4(b)–(c): only before collecting a child's personal information; n/a while the game collects none for us) | 312.4(b), (c) |

## B. Google Play

| # | The page must | Citation and wording |
|---|---|---|
| B1 | Give **developer information and a privacy point of contact** | User Data policy: "Developer information and a privacy point of contact or a mechanism to submit inquiries." |
| B2 | Disclose the **types of personal and sensitive data** the app accesses, collects, uses and shares, and **the parties it is shared with** (SDK traffic counts as the app's own) | User Data: "the types of personal and sensitive user data your app accesses, collects, uses, and shares"; "any parties with which any personal or sensitive user data is shared" |
| B3 | Describe **secure data handling** | User Data: "Secure data handling procedures for personal and sensitive user data." |
| B4 | State the **retention and deletion policy** | User Data: "The developer's data retention and deletion policy." |
| B5 | Be **labelled a privacy policy** and live on an active, public, non-geofenced URL, not a PDF; linked in Play Console **and** in the app | User Data: "Clear labeling as a privacy policy"; "active, publicly accessible and non-geofenced URL (no PDFs)"; "a privacy policy link or text within the app itself" |
| B6 | Match the app's real practices and **disclose any collection from children**, SDKs included | Families: "Apps must have a privacy policy that accurately reflects data collection and handling practices"; item 4: "You must disclose the collection of any personal and sensitive information from children". "Including through APIs and SDKs": [VERIFY] |
| B7 | Agree with the **Data safety** answers (`PUBLISHING.md`, `research/DATA-SAFETY.md`) | Families item 3 (accurate declarations), `google-play.md` "Data safety form" |

## C. GDPR (EU) and UK GDPR, and the UK Children's code

Applies to personal data of people in the UK and EU (the support email, Google's order records
shown to the developer). See `uk-eu-children.md` for scope.

| # | The page must say | Citation |
|---|---|---|
| C1 | Who the **controller** is, with contact details | Art 13(1)(a) |
| C1b | The data protection officer's contact details, where applicable (likely n/a: no DPO is required at this scale, Art 37; record why) | Art 13(1)(b) |
| C2 | The **purposes and the legal basis** for each use; the legitimate interest where that is the basis | Art 13(1)(c), (d). The basis is a legal judgment: propose it, and send it to counsel |
| C3 | The **recipients** or categories of recipients | Art 13(1)(e) |
| C4 | **Transfers** outside the UK/EU and the safeguard | Art 13(1)(f) |
| C5 | **How long** data is kept, or how that is decided | Art 13(2)(a) |
| C6 | The rights: **access, rectification, erasure, restriction, objection, portability**; withdrawing consent where consent is the basis | Art 13(2)(b), (c) |
| C7 | The right to **complain to a supervisory authority** (the ICO in the UK) | Art 13(2)(d) |
| C8 | Whether giving the data is required, and automated decisions (none) | Art 13(2)(e), (f) |
| C9 | For data not obtained from the person (Google's order records): the Art 14 equivalents and the source | Art 14 [VERIFY: text not re-read 2026-12-03] |
| C10 | Clear and plain language, "in particular for any information addressed specifically to a child" | Art 12(1) |
| C11 | **Child-friendly transparency**: "concise, prominent, and in clear language suited to the age of the child", plus "bite-sized" explanations at the point of use; full information for parents alongside the child-focused version (13–15, 16–17); never simplified "with the aim of hiding" anything | ICO Children's code standard 4 (read 2026-12-03); age-band table 0–5, 6–9, 10–12, 13–15, 16–17 |
| C12 | An EU or UK **representative** (Art 27) for a controller outside the EU/UK: whether the "occasional" exemption covers us | Art 27; ask-counsel [VERIFY] |

## D. California and other US states

| # | Rule | Status for Byrdman (2026-12-03) |
|---|---|---|
| D1 | **CalOPPA** (Bus. & Prof. Code 22575): an operator that "collects personally identifiable information" from California consumers posts a policy with the categories of PII and third parties (b)(1), the review/change process if any (b)(2), how material changes are notified (b)(3), the **effective date** (b)(4), how it responds to **Do Not Track** signals (b)(5), and whether other parties collect PII across sites (b)(6) | Triggered by the support email at least. Cheap to meet in full: add the effective date and a Do Not Track line |
| D2 | **CCPA/CPRA** privacy policy (1798.130(a)(5); 11 CCR 7011) | Applies only to a "business": over $26,625,000 revenue (from 2025-01-01), or buys/sells/shares PI of 100,000+ consumers, or 50%+ revenue from selling/sharing (1798.140(d)(1)). Byrdman meets none: **note** only. 7011 contents not re-read [VERIFY] |
| D3 | **California AADC** (AB 2273) | Applies only to CCPA businesses, so n/a; Ninth Circuit narrowed the injunction 2026-03-12 [VERIFY which parts are in force] |
| D4 | **App-store accountability laws**: Texas SB 2420 (enforceable since the Fifth Circuit's stay, 2026-06-04), Utah SB 142 (from 2027-05-06), Louisiana HB 570 (from 2027-07-01), Alabama (from 2027-01-01), California AB 1043 (age signals, from 2027-01-01) | Developer duties are age signals, parental consent for downloads and IAPs, rating IAPs, and limits on using age data, **not privacy-policy content** (secondary source, 2026-11-19). If the game uses age signals, the policy says so. Statute texts not read [VERIFY] |
| D5 | Maryland Kids Code, Vermont and Nebraska design codes, New York Child Data Protection Act, Texas SCOPE Act, Connecticut and Colorado minors' amendments | Not verified 2026-12-03 [VERIFY]; ask-counsel if Byrdman ever collects data itself |

## E. Accuracy: FTC Act §5 (15 U.S.C. 45)

| # | Rule | Citation |
|---|---|---|
| E1 | Every statement on the page is **true for the shipped build**: a material misstatement likely to mislead a reasonable consumer is deceptive | FTC Policy Statement on Deception (1983-10-14); exact definition wording [VERIFY]. Example: Skid-e-kids (2011-11-08), "the Skid-e-kids' false privacy policy claims violated the FTC Act" |
| E2 | Absolute words ("never", "only", "no others", "nothing") are claims too: each needs a source in the code | `/privacy-policy-review` step 2 |
| E3 | Facts about Google (its use of diagnostics, retention, refunds, what the Play Console shows) are **attributed to Google** with a link, not asserted as ours | §5 plus B2 |

## Watch list

| Item | Recheck by |
|---|---|
| COPPA FAQ rewritten for the 2025 amendments; any FTC guidance on 312.4(d)(3) internal-operations notice | 2027-03-03 |
| Play User Data policy "Privacy Policy" section changes | 2027-03-03 |
| Texas SB 2420 merits ruling; Utah, Louisiana, Alabama, California AB 1043 start dates | 2027-01-15 |
| ICO games review outcome (`uk-eu-children.md`) and any update to standard 4 | 2027-03-03 |

## Unverified / low confidence

- ecfr.gov blocked automated reads on 2026-12-03; the COPPA text came from the Cornell LII mirror.
- 312.4(d)(5) procedures wording; whether 312.4(d)(2)'s third-party wording is new in 2025.
- Families item 4's "APIs and SDKs" wording; GDPR Art 14; CCPA 7011; state laws in D5; the
  Deception Statement's exact definition.
