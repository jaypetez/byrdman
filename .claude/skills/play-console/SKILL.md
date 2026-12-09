---
name: play-console
description: |
  Walk the owner through a Google Play Console task for Byrdman one step per message, with exact
  values in code blocks, waiting for "done" each time, and record progress in
  `android-game/PUBLISHING.md`. Walkthroughs: closed testing, content rating (IARC), target
  audience & Families, Data safety, in-app products (Full Flight; Supporter Pack dormant for 1.0), Play App
  Signing / upload key, store listing, production release. Never asks for passwords or keys.

  TRIGGER when the user says any of: "/play-console", "walk me through Play Console", "next Play
  step", "set up the closed test", "content rating", "IARC", "target audience", "Families
  declaration", "Data safety form", "create the in-app product", "set up Full Flight in Play",
  "upload key", "app signing", "store listing", "apply for production", "release to production",
  "where are we with Play", or answers a previous step ("done", "next", a screenshot of Play Console).

  SKIP when the work is code Claude can do itself, when the owner wants the signed AAB built
  (use `/release`, which hands back here for the upload), or when they want a compliance opinion
  without clicking anything (use `/kids-compliance`).
argument-hint: "[walkthrough id or topic | status] (default: the next unchecked item in PUBLISHING.md)"
allowed-tools: Read, Edit, Write, Bash, Grep, Glob
---

# /play-console: one step at a time

The owner has said plainly that multi-step plans and tables are too much during hands-on setup:
**one step per message, then wait.** This skill keeps Play Console sessions short and resumable.

## Step 0: find where things stand (silently)

1. `git -C C:/git/byrdman fetch origin` and read `android-game/PUBLISHING.md` **at
   `origin/main`** (`git show origin/main:android-game/PUBLISHING.md`): the **Progress**
   checklist, the **Walkthrough progress** table (if present), the Decisions table and the
   section for the topic.
2. Pick the walkthrough: the argument, or the first walkthrough whose prerequisites are met and
   whose Progress line is unchecked. Walkthroughs are in `walkthroughs/` (this folder):

| id | File | Progress line it closes |
|---|---|---|
| `signing` | `01-app-signing.md` | "App created in Play Console" (its first section); verifies "Upload key created", "Release signing set up" |
| `closed-test` | `02-closed-test.md` | "Signed AAB uploaded to the closed testing track", "12+ testers opted in for 14 days" |
| `products` | `03-in-app-products.md` | `full_flight` line ($4.99), `supporter_pack` not for 1.0 |
| `audience` | `04-target-audience-families.md` | the "Families target audience" part of the store-listing line |
| `rating` | `05-content-rating.md` | "content rating" part |
| `data-safety` | `06-data-safety.md` | "Data safety" in "Before the store listing" |
| `listing` | `07-store-listing.md` | "Store listing, … privacy policy, 'No ads' declaration" |
| `production` | `08-production.md` | "Applied for production access", "Public launch" |

3. Read the walkthrough and find the first step not yet done. If something the step needs can be
   checked from here (a versionCode in `app/build.gradle.kts`, an AAB in `~/byrdman-releases/`,
   a product id in the code), check it instead of asking.
4. If a prerequisite is missing (identity not approved, no AAB yet, no privacy policy URL), say
   so in one line, name what unblocks it, and offer that instead.

`/play-console status`: print the Progress checklist and the Walkthrough progress table, nothing
else.

## Each message: exactly one step

```
<Walkthrough> · step <n> of <N>: <one action, imperative>.
Where: <menu path in Play Console>
<exact value(s) in a code block, if any>
You should see: <the one thing that confirms it worked>.

Reply "done", "help", "draft" (where offered), or "skip".
```

Then stop. No overview of later steps, no alternatives, no tables unless asked.

**Where:** always give the full menu path to click. This owner's Play Console had **no search box**
(2026-12-04), so never say "search for X".

- **done** → record it (below), acknowledge in one line, and give the next step in the **next**
  message only when they say "next" (or re-invoke). Don't auto-advance.
- **help** → explain that step more, or give the smallest corrective action. Stay on it.
- **draft** → write the text (store description, release notes, tester invite) inline; ask
  approve / change. Approved text goes in the walkthrough's record line.
- **skip** → record it as skipped with the reason and move the pointer.
- **Something else on screen** → ask for a screenshot or the exact text, then one corrective step.
  **Console menus drift: trust what the owner sees over the walkthrough's wording**, and note the
  difference so the walkthrough gets fixed.

## Exact values

Put every literal the owner types or pastes in a code block: product ids (`full_flight`,
`supporter_pack`), prices, names, descriptions, the package name `com.jaypetez.byrdman`,
release notes. Never "enter a suitable description".

## Secrets and identity: never in chat

- Never ask for a password, the keystore password, the licence key, a card number, a recovery
  code, ID documents or a tester's personal email. If the owner starts pasting one, tell them to
  stop and that it isn't needed.
- Values that must reach the machine go through the owner's own terminal:
  `android-game/scripts/Set-UploadKeyProperties.ps1` for the upload key, and they edit
  `~/.gradle/gradle.properties` themselves for `BYRDMAN_PLAY_LICENSE_KEY`.
- Public values are fine: the app's package name, product ids, a closed-test opt-in link, the
  upload certificate's SHA-256 fingerprint.

## Answers that need judgment

For Target audience, Content rating and Data safety, the walkthrough gives the answers our code
and decisions support. If the build has changed since (new permission, SDK, network use, Play
Games Services), stop and run `/kids-compliance` on the current state before answering a form
question. Never guess a declaration: a false answer is a policy violation.

## Recording progress

Progress lives in `android-game/PUBLISHING.md`, which ships through PRs. During a session, keep a
running log in the session; when the walkthrough finishes or the owner pauses:

1. In a worktree branched from `origin/main` (`git -C C:/git/byrdman worktree add <path> -b
   play/<id>-<date> origin/main`), tick the Progress lines that are now true, and add or update a
   row in a `## Walkthrough progress` section (create it under Progress the first time):

   ```markdown
   ## Walkthrough progress

   | Walkthrough | Last step done | Date | Notes |
   |---|---|---|---|
   | closed-test | 4 of 9 | 2026-12-02 | 14-day clock started 2026-12-02; 12 opted in |
   ```

   Notes record facts a later session needs (dates, what differed on screen), never secrets.
2. Ship it via `/batch-pr` as a docs-only batch (the merge rules still apply), or fold it into
   the batch already open if the owner prefers. Say which.
3. If a step now waits on something outside the session (identity review, the 14-day clock,
   Google's production review), say what and when to come back.

## Rules

- One step per message. Never batch steps.
- Never click anything yourself, never sign in for the owner, never touch the payments profile.
- Never install a real-key (upload-signed) build on an emulator or phone.
- Keep walkthrough files current: when the screen differs, fix the walkthrough in the same PR as
  the progress update.
