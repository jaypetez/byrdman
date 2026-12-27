---
topic: iap-parental-gate
last_verified: 2026-11-28
refresh_after_days: 90
volatility: medium
sources:
  - https://support.google.com/googleplay/android-developer/answer/9893335?hl=en — Families policy: no manipulative tactics for IAP; coins vs money (read 2026-11-28) [primary]
  - https://developer.apple.com/app-store/review/guidelines/ — Apple Kids Category 1.3 parental gates (not re-read 2026-11-28; Apple-only, used as a benchmark) [primary, benchmark]
  - coppa.md "Enforcement themes" — FTC in-app purchase cases [VERIFY there]
  - https://www.asa.org.uk/static/4028c436-5861-4035-8d98c148d3c66b7e/Guidance-on-advertising-in-game-purchases.pdf — CAP/BCAP, Guidance on advertising in-game purchases (undated PDF, 13 pp; read 2026-12-27) [primary]
  - https://www.asa.org.uk/type/non_broadcast/code_section/05.html — CAP Code section 5, Children (read 2026-12-27) [primary]
  - https://www.legislation.gov.uk/ukpga/2024/13/section/227 — DMCC Act 2024 s.227, misleading omissions (read 2026-12-27) [primary]
  - https://www.gov.uk/government/publications/principles-for-online-and-app-based-games — OFT/CMA, Principles for online and app-based games, OFT1519 (January 2014; page and PDF read 2026-12-27) [primary, pre-DMCC]
---

# In-app purchases and the parental gate

Byrdman sells one one-time product to a kids audience at launch: **Full Flight** ($4.99, World 3
and up plus the ending; #130, #131). The **Supporter Pack** ($2.99) is off sale for 1.0 (#132,
`SupporterPack.ON_SALE = false`). Every purchase path is behind the grown-up check (`ui/ParentGate.kt`).

## Rule blocks

### Informed account-holder consent (FTC Act §5) [VERIFY cases]
- **Requirement:** A purchase in a kids app must not be completable by a child without the account
  holder's informed action. FTC actions against Apple, Google and Amazon (2014–2017) and Epic
  (2022) turned on unauthorised children's purchases and confusing purchase flows.
- **Applies?** Yes. Play's own purchase sheet (and Family Link approval, where set up) sits after
  our gate; neither excuses a confusing flow on our side.
- **Check:** [ ] Every path to `launchBillingFlow` passes `ParentGate` first (grep the callers).
  [ ] Back, rotate or app switch during the gate returns to the paywall, never to a purchase.
  [ ] The paywall names what is bought, the price Play returns, and "one-time purchase".

### What a gate should be (benchmark)
- **Benchmark:** Apple's Kids Category requires a parental gate before purchases and external
  links, one a child can't easily pass. Google's Families policy has no gate spec, but our
  `PUBLISHING.md` sells both products "behind the grown-up check", and the policy forbids
  manipulative purchase tactics.
- **Byrdman today (#109, owner decision 2026-12-01, LAUNCH.md decision 5):** a two-digit sum or a
  times-table question answered on a **number keypad** (no answer choices), a new question on every
  try, and the keypad greyed for 30 s after 3 misses in a row. A random tapper passes about **1 time
  in 100**. Going to the background closes the check. RESET PROGRESS uses the same check (#180).
  Recorded in `DESIGN.md`. (Before #109: three answer buttons, 1 in 3 by chance.)
- **Check:** [ ] No external links (website, store listing, email) reachable by a child without
  the gate. [ ] The gate never shows the answer and doesn't repeat the same question twice in a row.

### Pressure, coins and copy (Play Families)
- **Requirement:** no "shocking or emotionally manipulative tactics" to drive purchases; clear
  distinction between virtual coins and real money.
- **Check:** [ ] Coins are earn-only (the Decision says so); nothing in the coin shop shows a real
  price. [ ] The paywall appears only after the last free world's boss (World 2's since #130,
  `FullFlightRules.lastFreeBoss`) and on a locked card, never mid-run,
  never on a timer (the Decision). [ ] No "limited time", countdowns, or a sad character on the
  paywall. [ ] Supporter Pack copy says "looks only: it doesn't change the game".

### UK advertising: CAP/ASA on in-game purchases
- **Requirement** (these blocks were verified 2026-12-27, not on the file's `last_verified` date):
  - **Scope:** in-game inducements and purchase mechanics are marketing communications "where they
    relate to transactional decisions involving real money". A shop using a currency that "can be
    earned in the game" is out of scope, even if it can also be topped up (guidance, pp. 5–6).
  - **Price** is material information: "the price of the advertised product, including taxes"
    (CAP Code 3.3, 3.4.3, as the guidance quotes them).
  - **Children** (the Code: under 16). Marketing "must not include a direct appeal to children to buy
    an advertised product or persuade their parents or other adults to buy an advertised product for
    them" (5.4.2, which reflects a banned practice in DMCC Act 2024 Sch 20). "Adult permission must be
    obtained before children are committed to buying complex or costly products" (5.2.4). It must be
    "easy for children to judge the size, characteristics and performance" of the product (5.2.3).
  - **Pressure:** for offers within gameplay, avoid mechanics that put undue pressure on players,
    such as short countdown timers, "implications that a purchase will lead to success", complex
    offers and significant sums (guidance, p. 9).
- **Citation:** the CAP/BCAP guidance and CAP Code section 5, above. The guidance interprets the
  Codes; it does not bind the ASA Council.
- **Applies?** Yes, in the UK: the Full Flight panel (and the dormant Supporter Pack screen) sells
  for real money. The coin shop doesn't: coins are earn-only.
- **Check:** [ ] The panel shows the store's local price, or says real money when offline. [ ] No
  "buy", "get it now" or "ask your parents to buy" aimed at a child, on any screen before the
  grown-up check (`NoPriceBeforeGateTest`) or on the panel. [ ] No timer, no offer in a run, no hint
  that paying helps you win.
- **Open question [ask-counsel, #8]:** next to a price on a screen that opens only after the check, is
  "Ask a grown-up first" (`full_flight_ask`, `support_cost`) a permission message (5.2.4) or an
  exhortation (5.4.2)? The 2026-12-17 review read it as permission, low exposure. Fallback wording:
  "Only a grown-up can buy this". The same question about the ASK A GROWN-UP door labels is in
  `docs/research/COPY.md` (#32).

### UK consumer law: material information at the point of purchase
- **Requirement:** a commercial practice must not omit material information, "information that the
  average consumer needs to take an informed transactional decision". Omitting includes giving it "in
  a way that is unclear or untimely", or so that the consumer "is unlikely to see it". Limits of space
  or time in the medium, and steps taken to make up for them, are weighed.
- **Citation:** DMCC Act 2024 s.227(1)–(4), in force 6 April 2025 (S.I. 2025/272). Also OFT1519
  (2014), Principle 2 (material information "clearly, accurately and prominently up-front", before the
  consumer plays, downloads or agrees to buy), Principle 7 (no direct exhortations to children) and
  Principle 8 (no payment without the account holder's "express, informed consent"). The CMA keeps
  OFT1519 up unamended from before the DMCC Act; where it conflicts with CMA7, CMA7 prevails.
- **Applies?** Yes, in the UK.
- **Check:** [ ] Before BUY, the panel says what is bought, what stays free, and that the worlds still
  open in order (`FullFlightRules.WHAT_LINE`, `freeLine()`, `ORDER_LINE`), readable at every TEXT
  SIZE and supported screen (short screens: #161). [ ] The store listing says the same
  (`store/listing.md`). [ ] No translation ships while a purchase screen doesn't fit (#177).

### Refunds and restore
- **Check:** [ ] A refunded Full Flight or Supporter Pack is cleared after three (`MISSES_TO_CLEAR`)
  checks without it, at least 12 hours apart (`MISS_GAP_MS`, #22; `PUBLISHING.md`), and never by
  quick reopenings while Play answers empty. [ ] Restore purchase works after reinstall. [ ] RESTORE on
  the paywall (#218) only queries purchases; it never opens the purchase sheet. [ ] A pending
  purchase is never treated as owned.

## Watch list

| Item | Recheck by |
|---|---|
| Any Play policy text specific to parental gates or kids IAP | 2027-01-31 |
| EU Digital Fairness Act on in-game currencies and minors | 2027-03-31 |
| UK: CAP in-game purchases guidance and CAP Code section 5; DMCC Act s.227 and Sch 20; whether the CMA replaces OFT1519; CMA7 (not read) | 2027-06-30 |

## Unverified / low confidence

- FTC case details (see `coppa.md`).
- CAP Code 3.3 and 3.4.3 were read as quoted in the CAP guidance, not in the Code's section 3. DMCC Act
  Sch 20 was not read; the note under CAP rule 5.4.2 cites it.
- Apple's guideline wording was not re-read this run; it is a benchmark, not a rule for Play.
