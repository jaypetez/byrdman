---
topic: iap-parental-gate
last_verified: 2026-11-28
refresh_after_days: 90
volatility: medium
sources:
  - https://support.google.com/googleplay/android-developer/answer/9893335?hl=en — Families policy: no manipulative tactics for IAP; coins vs money (read 2026-11-28) [primary]
  - https://developer.apple.com/app-store/review/guidelines/ — Apple Kids Category 1.3 parental gates (not re-read 2026-11-28; Apple-only, used as a benchmark) [primary, benchmark]
  - coppa.md "Enforcement themes" — FTC in-app purchase cases [VERIFY there]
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

## Unverified / low confidence

- FTC case details (see `coppa.md`).
- Apple's guideline wording was not re-read this run; it is a benchmark, not a rule for Play.
