---
topic: uk-eu-children
last_verified: 2026-11-28
refresh_after_days: 90
volatility: medium
sources:
  - https://ico.org.uk/for-organisations/uk-gdpr-guidance-and-resources/childrens-information/childrens-code-guidance-and-resources/ — ICO Children's code hub (via search 2026-11-28; ICO blocks some automated reads) [primary]
  - https://ico.org.uk/about-the-ico/media-centre/news-and-blogs/2025/12/children-s-online-privacy-in-mobile-games-under-spotlight — ICO review of 10 popular mobile games (2025-12; via search 2026-11-28) [primary]
  - https://ico.org.uk/about-the-ico/media-centre/news-and-blogs/2023/02/new-guidance-to-industry-issued-for-game-developers-on-protecting-children — ICO tips for games designers (2023-02) [primary]
  - https://www.freeths.co.uk/insights-events/legal-articles/2026/ico-launches-scrutiny-of-children-s-privacy-practices-in-mobile-gaming/ — ICO games scrutiny (2026) [secondary]
  - https://gdpr.algolia.com/gdpr-article-8 — GDPR Art 8 text (16 default; member states may lower to no less than 13) (2026-11-28) [primary text via mirror]
  - https://fra.europa.eu/en/publication/2017/mapping-minimum-age-requirements-concerning-rights-child-eu/consent-use-data-children — FRA country mapping (2017; may be stale) [secondary]
---

# UK and EU children's rules

## Applicability at a glance

| Regime | Applies? | Why |
|---|---|---|
| UK Age Appropriate Design Code (Children's code) | **Yes, if offered in the UK** | Covers online services **likely to be accessed** by under-18s that process personal data. A Play-distributed kids game is squarely in scope if any personal data is processed. |
| UK GDPR Art 25 + DUAA 2025 "children's higher protection matters" [FLUX] | Yes, same trigger | DUAA (Royal Assent 2025-06-19) writes high-privacy-by-default for children into UK GDPR; ICO updated its data-protection-by-design guidance. Commencement detail [VERIFY]. |
| GDPR Art 8 (age of digital consent, "GDPR-K") | **Only if we rely on consent for an information society service** | We process no personal data on a consent basis today. |
| EU DSA Art 28 (minors on online platforms) | **No** | Byrdman is not an online platform (no user content hosting). |

## Rule blocks

### Children's code: the 15 standards, as they bear on Byrdman
- **Requirement:** 15 standards: best interests of the child; DPIA; age-appropriate application;
  transparency; detrimental use of data; policies and community standards; **default settings
  (high privacy)**; data minimisation; data sharing; **geolocation off by default**; parental
  controls (transparent to the child); **profiling off by default**; **nudge techniques** (don't
  nudge children to weaken privacy or extend use); connected toys; online tools for exercising
  rights. The ICO reads "likely to be accessed" broadly and treats under-18s as children.
- **Games guidance:** natural break points and age-appropriate prompts to take breaks; no default
  profiling for marketing; check in-game ads suit children; age assurance proportionate to risk.
- **Status as of 2026-11-28:** In force since 2021; ICO reviewing 10 popular mobile games since
  2025-12 (default settings among the focus areas).
- **Applies to Byrdman?** Lightly while we process no personal data. Even so: no nudges toward
  purchases (overlaps Play's "emotionally manipulative tactics" rule), break-friendly design
  (short stages, no "keep playing" streak pressure that punishes stopping), and a short DPIA-style
  note on file once anything personal is processed.
- **Check in our build:** [ ] Daily streaks don't punish a missed day harshly or nag. [ ] No push
  notifications to children. [ ] Defaults: nothing shared, nothing tracked.

### GDPR Art 8 — age of digital consent
- **Requirement:** Where consent is the basis for offering an ISS directly to a child, the child
  must be at least 16, or parental consent is needed; member states may set 13–15. National ages
  vary (e.g. Austria 14, Germany 16; others 13–16) — check the specific state at run time.
- **Applies to Byrdman?** Not today (no consent-based processing). It becomes live if we add
  leaderboards, cloud save or analytics that rely on consent.

## Watch list

| Item | Recheck by |
|---|---|
| ICO mobile-games review outcomes and any games-specific guidance | 2027-02-28 |
| DUAA children's higher protection matters: commencement and ICO guidance | 2027-01-31 |
| EU Digital Fairness Act proposal (dark patterns, minors, in-game currencies) [FLUX] | 2027-03-31 |
| UK Online Safety Act duties (n/a without user-to-user features; recheck if social features ever ship) | on any social feature |

## Unverified / low confidence

- DUAA's exact amendment to UK GDPR Art 25 and its commencement date were not read on
  legislation.gov.uk this run.
- The member-state age table comes from 2017–2018 sources.
- ICO pages were reached via search results, not full reads.
