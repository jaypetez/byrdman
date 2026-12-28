---
topic: iap-parental-gate
last_verified: 2026-11-28
refresh_after_days: 90
volatility: medium
sources:
  - https://support.google.com/googleplay/android-developer/answer/9893335?hl=en — Families policy: no manipulative tactics for IAP; coins vs money (read 2026-11-28) [primary]
  - https://developer.apple.com/app-store/review/guidelines/ — Apple Kids Category 1.3 parental gates (not re-read 2026-11-28; Apple-only, used as a benchmark) [primary, benchmark]
  - coppa.md "Enforcement themes" — FTC in-app purchase cases [VERIFY there]
  - https://www.asa.org.uk/static/4028c436-5861-4035-8d98c148d3c66b7e/Guidance-on-advertising-in-game-purchases.pdf — CAP/BCAP, Guidance on advertising in-game purchases (no date shown, PDF created 2021-09-16; 12 pp; read 2026-12-27) [primary]
  - https://www.asa.org.uk/type/non_broadcast/code_section/05.html — CAP Code section 5, Children (read 2026-12-27) [primary]
  - https://www.legislation.gov.uk/ukpga/2024/13/section/227 — DMCC Act 2024 s.227, misleading omissions; also /section/225, /section/230 (invitations to purchase) and /schedule/20 para 30 (read 2026-12-27) [primary]
  - https://www.gov.uk/government/publications/unfair-commercial-practices-cma207/unfair-commercial-practices — CMA207, Unfair commercial practices (updated 2025-11-18; examples seen through a page summary, 2026-12-27) [primary]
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
- **Requirement** (this block and the next were verified 2026-12-27, not on the file's `last_verified`
  date):
  - **Scope:** in-game inducements and purchase mechanics are marketing communications "where they
    relate to transactional decisions involving real money". So are app store listings (the guidance's
    table, p. 6). A shop using a currency that "can be earned in the game" is very unlikely to be in
    scope; remit is case by case (pp. 5–6).
  - **Price:** where marketing quotes a price, material information includes "the price of the
    advertised product, including taxes" (CAP Code 3.4.3, as the guidance quotes it). It doesn't make a
    screen that quotes none (the ASK A GROWN-UP doors) show one. Advertising for a game makes clear that
    it contains in-game purchasing (p. 10).
  - **Children** (the Code: under 16). Marketing "must not include a direct appeal to children to buy an
    advertised product or persuade their parents or other adults to buy an advertised product for them"
    (5.4.2; the same practice is banned outright by DMCC Act 2024 Sch 20 para 30). One with "a direct
    appeal to buy a product via a direct-response mechanism must not be directly targeted at children"
    (5.5; a BUY button may be such a mechanism). "[A]dult permission must be obtained before children
    are committed to buying complex or costly products" (5.2.4), and it must be easy for children to
    judge the product's "size, characteristics and performance" (5.2.3).
  - **Pressure:** for offers within gameplay, avoid mechanics that put undue pressure on players, such
    as short countdown timers, "implications that a purchase will lead to success", complex offers and
    significant sums (p. 9).
- **Citation:** the CAP/BCAP guidance and CAP Code section 5, above. The guidance interprets the Codes;
  it does not bind the ASA Council.
- **Applies?** In the UK, yes, to the Full Flight panel (and the dormant Supporter Pack screen) and to
  the store listing. The child-facing glimpse and the ASK A GROWN-UP doors may be in scope (counsel,
  below). The coin shop very probably isn't: coins are earn-only.
- **Check:** [ ] The panel shows the store's local price, or says real money when offline. [ ] No words
  that urge a child to buy, or to ask a parent to buy, on any screen. A panel's BUY FOR button, behind
  the grown-up check, is the payment control, and the coin shop's BUY spends coins: neither is one, and
  the "Ask a grown-up" wording is the open question below (`NoPriceBeforeGateTest` catches prices, "buy"
  and the products' names on the screens before the check, but not other urging, such as "get it now":
  read those words by eye). [ ] No timer, no offer in a run, no hint that paying helps you win. [ ] The
  store listing says the game has an in-app purchase, and makes clear when content it shows, such as a
  paid world's screenshot, needs it (p. 11).
- **Open question [ask-counsel, #8]:** next to a price on a screen that opens only after the check, is
  "Ask a grown-up first" (`full_flight_ask`, `support_cost`) a permission message (5.2.4) or a direct
  appeal (5.4.2, 5.5, Sch 20 para 30)? The 2026-12-17 review read it as permission, low exposure.
  Fallback wording: "Only a grown-up can buy this". The same question about the ASK A GROWN-UP door
  labels is in `docs/research/COPY.md` (#32).

### UK consumer law: material information at the point of purchase
- **Requirement:**
  - **Invitation to purchase (s.230), the stricter rule for the panel.** Information that gives a
    product's characteristics and price and lets the consumer decide to buy is an "invitation to
    purchase" (s.230(10)). It must give, unless already apparent from the context: the main
    characteristics; the total price; the trader's identity, business address, service address if
    different, and any business email; and any right of withdrawal or cancellation (s.230(2)(a), (b),
    (d), (e), (h)). Read (c), (f), (g), (i) and (j) if the price can't be fixed, we act for someone
    else, there may be delivery charges, our practice departs from what we publish, or another enactment
    applies. Leaving an item out is unfair without having to show it changed anyone's decision
    (s.225(4)(b)); so is giving it unclearly, late, or where the consumer is unlikely to see it
    (s.230(9)).
  - **Every practice, the panel included (s.227).** It must not omit material information, "information
    that the average consumer needs to take an informed transactional decision", where that is likely to
    change the decision (s.225(4)(a)). Omitting includes giving it "in a way that is unclear or
    untimely", or so that the consumer "is unlikely to see it". Nor may it hide its commercial intent,
    unless that is apparent from the context (s.227(1)(c)): the ASK A GROWN-UP doors rely on the check
    behind them saying "it is about purchases" (`gate_why_purchase`).
  - Both weigh limits of space or time, and what the trader did to give the information another way
    (ss.227(3), 230(8)); CMA207 says they will rarely excuse leaving out the price.
- **Citation:** DMCC Act 2024 ss.225, 227 and 230; s.227 in force 6 April 2025 (S.I. 2025/272). Current
  guidance: CMA207. Older and secondary: OFT1519 (2014), Principle 2 (material information "clearly,
  accurately and prominently up-front"), Principle 7 (no direct exhortations to children) and Principle
  8 (no payment without the account holder's "express, informed consent"). The CMA keeps OFT1519 up
  unamended from before the DMCC Act; where it conflicts with CMA7, CMA7 prevails.
- **Applies?** Yes, in the UK. s.230 applies wherever a price is shown with the product: the panel when
  online, and the store page if the store shows an in-app price there [VERIFY]. s.227 applies to all of
  it, and is the only one of the two for the offline panel and listing text with no price.
- **Check:** [ ] Before BUY, the panel says what is bought, what stays free, and that the worlds still
  open in order (`FullFlightRules.WHAT_LINE`, `freeLine()`, `ORDER_LINE`), readable at every TEXT SIZE
  and supported screen (short screens: #161). [ ] When online, the panel shows the total price. Report
  the trader, address and cancellation items as unverified, not as a pass or a fail: they are the open
  question below. [ ] The store listing says what is bought and what is free (`store/listing.md`). [ ]
  No translation ships while a purchase screen doesn't fit (#177).
- **Open question [ask-counsel, #8]:** do the store's listing and purchase sheet give the trader
  identity, address and cancellation information that s.230(2) asks for, given s.230(8)?
  `docs/PUBLISHING.md` records Play showing the trader's name and address to EU users only, so don't
  tick that item for the UK until a UK listing has been checked [VERIFY].

### Refunds and restore
- **Check:** [ ] A refunded Full Flight or Supporter Pack is cleared after three (`MISSES_TO_CLEAR`)
  checks without it, at least 12 hours apart (`MISS_GAP_MS`, #22; `PUBLISHING.md`), and never by
  quick reopenings while Play answers empty. [ ] Restore purchase works after reinstall. [ ] RESTORE on
  the paywall (#218) only queries purchases; it never opens the purchase sheet. [ ] A pending
  purchase is never treated as owned.

### TestFlight testers (Apple)
- **Rule:** for an app "primarily intended for children", the developer "must verify that Your Beta Testers
  are of the age of majority in their jurisdiction"; purchases in a beta must be free. Children under 13 may
  not use TestFlight. Testers can't opt out of crash and usage collection.
- **Citation:** Apple Developer Program License Agreement s.7.4; TestFlight Terms (06/21/2023). Both read
  2026-12-27; URLs in `docs/PUBLISHING.md`, "External TestFlight test".
- **Check:** [ ] The invitation says adults only, and what is collected. [ ] Each tester's confirmation is
  kept privately, never in this repo. [ ] Any public link has a limit and is disabled when full. [ ] The
  privacy policy covers TestFlight before the first external build.
- **Open question [ask-counsel, #8]:** is a written "I'm an adult" enough to verify?

## Watch list

| Item | Recheck by |
|---|---|
| Any Play policy text specific to parental gates or kids IAP | 2027-01-31 |
| EU Digital Fairness Act on in-game currencies and minors | 2027-03-31 |
| UK: CAP in-game purchases guidance and CAP Code section 5; DMCC Act ss.227 and 230 and Sch 20 (S.I. 2026/1275, on the s.230 page's "yet to be applied" list, amends only Sch 22, on subscription contracts); CMA207; whether the CMA replaces OFT1519 | 2027-06-30 |

## Unverified / low confidence

- FTC case details (see `coppa.md`).
- CAP Code 3.4.3 was read as quoted in the CAP guidance, not in the Code's section 3. CMA207's examples
  were seen through a page summary, and CMA7 was not read.
- Apple's guideline wording was not re-read this run; it is a benchmark, not a rule for Play.
