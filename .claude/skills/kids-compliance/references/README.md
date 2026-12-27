# Kids-compliance knowledge pack: index

A snapshot of the law and store policy that applies to Byrdman, a game whose declared Play
audience **includes children under 13** (decided 2026-11-27, `docs/PUBLISHING.md`),
with citations and dates. `/kids-compliance` and its two agents (`privacy-reviewer`,
`legal-reviewer`) read it first, then **re-check every time-sensitive item live** before relying
on it. **The pack is not the law.** When a file and a primary source disagree, the primary
source wins and the file gets fixed.

> **Chronary's stance does not carry over.** Chronary's pack says "COPPA applies only on actual
> knowledge" because it is an 18+ developer API. Byrdman is the opposite case: we **chose** an
> under-13 target audience on Play, and a bright, cute bird platformer is child-directed on its
> face. COPPA, the Families policy and the UK Children's code apply **by design**, not on
> knowledge. Never import the "general audience, delete on notice" posture into a Byrdman review.

| File | Covers | last_verified | refresh_after_days | Volatility |
|---|---|---|---|---|
| `byrdman-facts.md` | Where Byrdman's own facts live (a map, not copies): audience, data flows, permissions, billing, saves, decisions | 2026-11-28 | 30 | high |
| `coppa.md` | COPPA and the 2025 Rule amendments; mixed-audience vs child-directed; internal-operations exception; FTC in-app purchase and dark-pattern cases | 2026-11-28 | 90 | medium |
| `google-play.md` | Target audience and content; Families policy; Families Self-Certified Ads SDKs (n/a); Teacher Approved; Data safety form; Play Billing and payments; IARC rating; closed-testing rule; Play App Signing; Age Signals API | 2026-11-28 | 60 | high |
| `uk-eu-children.md` | UK Age Appropriate Design Code (Children's code); DUAA 2025; ICO mobile-games review; GDPR Art 8 age of digital consent (GDPR-K); EU DSA minors | 2026-11-28 | 90 | medium |
| `iap-parental-gate.md` | What a parental gate must do; IAP copy and pressure rules; refunds; coins vs money; what Byrdman's grown-up check must satisfy; UK advertising (CAP/ASA) and consumer law (DMCC Act ss.227, 230) on in-game purchases | 2026-11-28 (UK blocks: 2026-12-27) | 90 | medium |

## Format every topic file follows

- **Frontmatter:** `topic`, `last_verified`, `refresh_after_days`, `volatility`, `sources`
  (primary first, each labelled `[primary]` or `[secondary]`, with the date read).
- **Rule blocks:** Requirement → Citation → Status as of `last_verified` → Applies to Byrdman?
  (and why) → Check in our build.
- **Tags:** `[FLUX]` (changed in 2025–26 or still moving) and `[VERIFY]` (not confirmed on a
  primary source; never decides a blocker on its own).
- **Watch list:** pending items, each with a recheck date. Reviewers re-check any item that is due.
- **Unverified / low confidence:** claims that could not be confirmed. Never present these as settled.

## Updating

- Change a file only with a citation for the change, and bump `last_verified` when you re-verify.
- Keep this index in step with the files.
- Pack updates ship through `/batch-pr`, like any other change.
