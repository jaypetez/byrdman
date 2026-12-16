# closed-test · Closed testing (12 testers × 14 days)

**Source:** `PUBLISHING.md` → "Personal account testing requirement". **Rule (verified
2026-11-28, Google help 14151465):** a personal account created after 2023-11-13 must have **at
least 12 testers opted in continuously for the preceding 14 days** before applying for
production access. Recheck the numbers on that page at the start of each run.

**Prerequisites:** identity verification approved and phone numbers verified (Progress list);
a signed AAB in `~/byrdman-releases/` from `/release` (check: `ls ~/byrdman-releases/`).

## Steps

1. **Collect 12+ tester Google accounts.** The owner gathers them outside chat (friends, family,
   a Discord). Offer `draft` for an invite message. Don't paste addresses into chat.
   You should see: the owner says they have a list (count only). Aim for 15–20: people drop out.

2. **Create the closed track.**
   Where: Test and release → Testing → Closed testing → Create track (or use the default
   "Closed testing - Alpha").
   You should see: the track's page with Testers and Releases tabs.

3. **Upload the AAB.** Where: the track → Create new release. Turn automatic protection off for this
   release first (#286, PUBLISHING.md Release checklist step 7), then Upload (or **Add from library** if
   the same AAB is already on internal testing, as 1000000 was on 2026-12-04). File:
   ```
   ~/byrdman-releases/byrdman-<versionName>-vc<versionCode>.aab
   ```
   You should see: the version code and "com.jaypetez.byrdman"; no signing errors. (This first
   upload enrols Play App Signing: run `signing` step 3 afterwards.)

4. **Release notes.** Paste (or `draft` new ones):
   ```
   First closed test of Byrdman. Please play World 1, try the daily, and tell us anything that felt wrong.
   ```

5. **Countries.** Where: the track → Countries/regions. Every country except Japan (LAUNCH.md
   decision 6; chosen 2026-12-04).

6. **Testers.** Where: the track → Testers → Create email list. Name:
   ```
   byrdman-closed-testers
   ```
   The owner pastes the addresses there (not here). Add a feedback URL or email if asked.
   **Or a Google Group** (for strangers, such as Reddit tester swaps; set up 2026-12-05): at
   groups.google.com → Create group, then on the privacy settings screen choose: who can search,
   Anyone on the web; who can join, Anyone can join; who can view conversations, post and view
   members, Group managers. Then, on the track → Testers → Google Groups, add
   `<name>@googlegroups.com` and keep the email list ticked. Check it in a private window
   **signed in to another account**: a signed-out window always shows "You don't have permission".

7. **Review and roll out** the release to the closed track. Before sending, open the release's
   "N of 5 enhancements active" and check automatic protection is **off** (2 of 5 once off; #286).
   It is turned off before the bundle is uploaded, on every release; if it is on here, stop and follow
   PUBLISHING.md Release checklist step 7. Keep Play Games Sidekick
   and automatic app text translation off. Then send it for review from the Publishing overview. You should see: "In review", then
   "Available to testers" (review can take hours to days).

8. **Share the opt-in link** from the Testers tab with every tester. Each must open it, tap
   **Become a tester**, then install from Play. Play sends no email: testers only get the link from
   the owner. Tell them to accept it **in a web browser first**; opening it straight in the Play
   Store app can show "item not found" (seen on internal testing, 2026-12-04). Record the date the 12th tester opted in: that's
   day 1 of 14.

9. **Keep them in for 14 days.** Remind testers to stay opted in and open the game a few times.
   Ship a fixed build to the same track if needed. Opting out does reset a tester's run: the
   rule counts testers "opted in continuously for the preceding 14 days"
   (support.google.com/googleplay/android-developer/answer/14151465, read 2026-11-29). That page
   says nothing about new builds, so "a new build doesn't reset the clock" is [VERIFY] with Play
   Console support before relying on it.
   Record the date day 14 completes. Then go to `production`.

Record: track name, first upload versionCode, the day-1 date, tester count (number only).
