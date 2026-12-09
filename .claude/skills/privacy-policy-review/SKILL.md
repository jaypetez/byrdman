---
name: privacy-policy-review
description: |
  Legal review of Byrdman's published privacy policy page (jaypetez.github.io/work/byrdman/privacy/,
  source `src/pages/work/byrdman/privacy.astro` in jaypetez/jaypetez.github.io): every required
  element present (COPPA 312.4(d), Play User Data and Families, GDPR Art 13, the UK Children's
  code, CalOPPA), every factual claim matched to the code on origin/main, wording a parent can
  read. Returns a ranked findings table with replacement wording; on request, applies the fixes
  in a site PR pinned by its build test.

  TRIGGER when the user says any of: "review the privacy policy", "legal review of the policy",
  "is the privacy policy compliant", "check the privacy policy", "/privacy-policy-review".

  SKIP for the app code itself (use `/kids-compliance`) and for the Play Console forms, Data safety
  included (use `/play-console`).
argument-hint: "[--apply] (review only by default; --apply, or a request to make the changes, runs step 5)"
allowed-tools: Read, Bash, Grep, Glob, Agent, WebSearch, WebFetch, Edit, Write
---

# /privacy-policy-review

**Not legal advice.** The report starts with: "AI review of the privacy policy, not legal advice
and not a lawyer's review. Counsel signs off (#128)." The draft banner stays on the page until
counsel has.

This skill extends `/kids-compliance`; it doesn't repeat it. The law and store policy live in
`.claude/skills/kids-compliance/references/` (`coppa.md`, `google-play.md`, `uk-eu-children.md`,
`iap-parental-gate.md`, and `byrdman-facts.md` as the map of where facts live). This skill adds
what a policy review needs on top: the required-contents checklist
([`references/required-contents.md`](references/required-contents.md)), the claim-by-claim fact
check, and the readability pass.

## 0. Set up (run these in parallel)

- **byrdman:** `git fetch origin`, then read the code from `origin/main` (`git show
  origin/main:<path>`), never from a worktree's stale branch. Record the SHA.
- **The site:** in a jaypetez/jaypetez.github.io checkout (ask the owner for its path if none
  is known), `git fetch origin`, then a fresh branch from the fetched `origin/main` in a
  worktree (`git worktree add <path> -b byrdman/<topic> origin/main`, or `git checkout -b
  byrdman/<topic> origin/main` in a site worktree you were handed). Record the site `origin/main`
  SHA. Read `src/pages/work/byrdman/privacy.astro` and the privacy tests in
  `tests/build/output.test.ts`.
- **The live page:** WebFetch `https://jaypetez.github.io/work/byrdman/privacy/`. If it differs
  from the source on the site's `origin/main`, the deploy is behind: say so, and review the source.

Done when you hold the source, the live text, and both SHAs.

## 1. Required contents

Read [`references/required-contents.md`](references/required-contents.md). For every row: find
the clause on the page (or, for row A0, the place in the app) that meets it, quote it, and mark it
**met**, **partial** or **missing**. **Re-verify on the web** each rule whose row is past the
file's `refresh_after_days`, or tagged `[FLUX]` or `[VERIFY]`, on the primary source the row
names, and give the date you read it. A rule you can't confirm stays `[VERIFY]` and can only be
**ask-counsel**, never a blocker.

Done when every row has a status and a quote (or "no clause").

## 2. Fact check: every claim against the code

Think carefully: this is where a policy turns deceptive (FTC Act §5) or contradicts the Data
safety form (a Play enforcement issue). List **every factual sentence** on the page, then check
each against its source on byrdman `origin/main`:

| Claim on the page | Source of truth |
|---|---|
| The permissions and "no others" | `expectedPermissions` in `android-game/app/build.gradle.kts` (`checkReleasePermissions`); our own `AndroidManifest.xml` |
| The SDKs, the diagnostics upload and what it carries | `expectedRuntimeModules` / `exactVersions` in the same task; `android-game/research/DATA-SAFETY.md` |
| What is saved, what backup copies and what it leaves out | `android-game/app/src/main/res/xml/backup_rules.xml`, `data_extraction_rules.xml`; the `getSharedPreferences` names in `MainActivity.kt` |
| What reset erases and keeps | `eraseProgress()` in `ui/Menu.kt`, `Progress.clear()` in `ui/Progress.kt`, the ghosts cleared in `GameView.kt` |
| The grown-up check: what it guards, its question, its wait | `ui/ParentGate.kt` (`For`, `next`, `MISSES_BEFORE_WAIT`, `WAIT_TICKS`) |
| What is free and what Full Flight unlocks | `ui/FullFlightRules.kt`; the price in `PUBLISHING.md` |
| Menu paths a parent follows (Settings > GAME > RESET PROGRESS, FEEL, ABOUT > PRIVACY POLICY) | the `SettingRow`s in `ui/Menu.kt`, and `Words.settingsTab` in `ui/Words.kt` (the shown tab name, which differs from the id) |
| The page's address, and the child-facing line beside the in-app link | `ui/PrivacyLink.kt` (`URL`); `Menu.PRIVACY_NOTE` |
| The Data safety answers the page quotes | `PUBLISHING.md` "Before the store listing" and `research/DATA-SAFETY.md` Decision |
| Target age groups | `PUBLISHING.md` Decisions table (Target audience) |

Each claim gets one verdict, **true**, **stale** (true once, not on `origin/main`), **unprovable**
(no source in the repo) or **false**, and a `path:line` (or, for unprovable, the grep that came
up empty).

**Claims only Google can know** (what Google does with diagnostics, how long it keeps them, Play's
refund window, what the Play Console shows the developer, how Android backup works, Family Link)
must be attributed to Google on the page ("Google says …", with a link to Google's page), never
stated as the developer's own fact. An unattributed one is a **risk**. So is a claim about the
owner's own practice that no repo file records (who reads the mailbox, what copies the owner
keeps): it goes in the owner-confirm list, not on the page as fact.

Done when every factual sentence has a verdict and evidence.

## 3. Readability for parents (and the kids' summary)

The UK Children's code (standard 4, Transparency) expects privacy information that is concise,
prominent and suited to the child's age, with child-friendly explanations; GDPR Art 12(1)
expects clear, plain language, in particular for a child. For **each section**, record pass or
fail on each of these four checks:

- **Findable:** a parent finds each COPPA and Play element by its heading (who we are, what we
  collect, who receives it, how long it is kept, how it is protected, your rights, contact,
  changes). A required element buried in another section is a **note**; one with no findable
  home is a **risk**.
- **Plain words:** sentences mostly under 25 words (count the ones over); jargon (SDK, API, token,
  CCT, IP address, diagnostics) explained at first use or replaced; one name for each thing (Full
  Flight, the grown-up check, the developer).
- **The kids' summary:** near the top, a few short sentences a 6–8-year-old can follow (the
  youngest declared band): the game doesn't ask who you are, your game stays on your phone, a
  grown-up helps with buying, ask a grown-up if you have a question. Missing or too thin is a
  **risk** under the Children's code.
- **No promises the code can't keep:** each "never", "only", "no others" and "nothing" has a
  step-2 verdict.

Done when the per-section table is filled in.

## 4. Report

Rank: **blocker** (a required element missing, except the A1 phone number, which is ask-counsel
by owner decision; or a false claim), **risk** (likely non-compliant, an unattributed Google
claim, a stale claim), **ask-counsel** (a judgment call or a `[VERIFY]` rule), **note** (cheap
clarity or polish). Merge one root cause into one finding.

```
AI review of the privacy policy, not legal advice and not a lawyer's review. Counsel signs off (#128).

Page: <URL> · Source: privacy.astro @ <site SHA> · Code: byrdman origin/main @ <SHA>
Rules re-verified live: <n> (rule — date — URL)

| # | Rank | Clause (quote or section) | Rule | Evidence | Replacement wording |
|---|------|---------------------------|------|----------|---------------------|

Readability (step 3):
| Section | Findable | Plain words (sentences over 25) | Kids' summary | Promises checked |
|---------|----------|---------------------------------|---------------|------------------|

Owner-only placeholders: <what only the owner can supply: postal address, effective date, banner removal>
Owner to confirm: <practices only the owner knows>
Ask counsel: <the exact questions, one per line>
Checklist corrections: <rows of required-contents.md that the re-verification changed>
```

Every row's **replacement wording** is the exact text to put on the page, ready to paste, or
"(owner: …)" when only the owner can supply it.

Then: run step 5 if the user passed `--apply` or asked for the changes to be made ("review it
and fix it", "make the changes"). Otherwise stop here, and offer step 5 in one line.

## 5. Apply the fixes (site repo)

Apply every blocker and risk, and the notes that are cheap, on the site branch from step 0:

1. Edit `privacy.astro`. Facts only the owner can give stay as visible placeholders a reader
   understands ("A postal address will be added here before the game's public release."), and
   go in the report's owner-only list. Never invent an address or date. **No phone number on
   the page** (owner decision, 2026-12-03): keep the phone out of placeholders and fixes; a
   missing phone is an ask-counsel row (A1), never a blocker. A legal judgment (a lawful
   basis, an exception) goes on the draft page only as proposed wording that says it is under
   legal review, and is also an ask-counsel row.
   Nothing else ranked ask-counsel goes on the page.
2. **Pin each fix** in `tests/build/output.test.ts`, in the privacy tests: a `toMatch` for the
   new wording, and a `not.toContain` / `not.toMatch` for the wording it replaced when that was
   false. Astro adds `data-astro-cid-*` attributes to tags, so match tags with `<tag[^>]*>`;
   apostrophes and quotes render as `&rsquo;` / `&ldquo;` or the literal characters, so match
   `(?:’|&rsquo;)`; prettier may wrap a sentence, so match spaces with `\s+`.
3. **Show each pin red without its fix.** Keep the branch's tests and swap in only the old page.
   With the Node in `package.json` `engines`: `git checkout origin/main --
   src/pages/work/byrdman/privacy.astro`, `npm run build && npm run test:built` (red: quote the
   failing pins), then `git checkout HEAD -- src/pages/work/byrdman/privacy.astro` and build and
   run again (green). When the local Node is older and can't build, run the new pins' patterns against the old and new
   `privacy.astro` sources with a short Node script (old: every pin fails; new: none), quote both
   counts, and let CI's Build job run `test:built` on the real output. A source check is weaker:
   a `not.` pin can pass on a line the old source wrapped, so write `not.` pins as `s+` regexes.
4. Gates, from the site worktree: `npx prettier --check .`, `npm run check` (astro check) and
   `npm run test` (quote the test count). `check` and the build need the `engines` Node; when
   the local Node is older, CI's Test and Build jobs run them, and say so in the PR.
5. Commit (ending with the session's Co-Authored-By line), `git push -u origin <branch>`, and
   `gh pr create --repo jaypetez/jaypetez.github.io --base main --head <branch> --title "<title>"
   --body-file <file>` (body: the
   findings table, owner-only placeholders, owner-confirm items, "Not legal advice").
6. **Review**, the site's version of `/batch-pr` steps 5 and 6 (its hunters, refuters and
   responder are byrdman- and Gradle-specific, so use these instead): in one message, a
   `legal-reviewer` on `model: opus` and a `privacy-reviewer` on `model: sonnet`, each given the
   PR, the worktree and this skill's checklist, hunting false claims, missing elements and pins
   that can't match. Merge duplicates (found by both: AGREED); send every single-reviewer
   finding to a `general-purpose` agent on the other tier to refute (confirmed / plausible /
   refuted). Post one review (`event: "COMMENT"`, `commit_id` = the head, inline comments on
   diff lines for AGREED and confirmed findings) with `gh api -X POST
   repos/jaypetez/jaypetez.github.io/pulls/<N>/reviews --input <payload.json>`, before pushing
   any fix, so the threads anchor on the reviewed head. Fix each thread on top (a pin that fails
   without the fix), re-run items 3 and 4 above, push, then reply with the commit SHA and
   resolve (the `addPullRequestReviewThreadReply` and `resolveReviewThread` GraphQL mutations in
   `/batch-pr` step 6, with `o=jaypetez r=jaypetez.github.io`). Run a second round on the fix commits; stop after two.
7. **Merge** only when CI is green on the head, every thread is resolved, and the head is the
   one you tested: `gh pr merge <N> --repo jaypetez/jaypetez.github.io --merge --admin
   --match-head-commit <sha>`.
8. Wait for the Pages deploy run on the merge commit (`gh run list --repo
   jaypetez/jaypetez.github.io --commit <full sha>`), then fetch the live URL: done when it
   returns 200 and the new wording.
9. Post the ask-counsel list as one comment on byrdman #128, disclaimer first:
   `gh issue comment 128 --repo jaypetez/byrdman --body-file <file>`.

## Rules

- Never force-push, never `git push --delete`, and never push to the site's `main`: every change
  goes through the PR, merged with `--merge`.
- Never remove the draft banner or set the effective date: the owner does, after counsel (#128).
- A page claim that no longer matches byrdman `origin/main` is fixed **on the page**. A byrdman
  doc that disagrees with byrdman code (`DATA-SAFETY.md` against `build.gradle.kts`, say) is a
  byrdman issue to file, not a page edit. The page's header comment says a change to what the app
  sends changes the page first.
- Send only generic queries to the web, never project details.
