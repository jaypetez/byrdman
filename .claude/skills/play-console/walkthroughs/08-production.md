# production · Apply for production access, then release

**Source:** `PUBLISHING.md` "Personal account testing requirement" (apply from the dashboard and
answer questions about the test) and the Progress list.

**Prerequisites:** `closed-test` finished (12+ testers opted in for the last 14 days, recorded);
`audience`, `rating`, `data-safety`, `listing` complete; `products` Active; a production AAB from
`/release` with a versionCode higher than every uploaded one.

## Steps

1. **Check eligibility.** Where: Dashboard → "Apply for production" (shown once the testing
   requirement is met). You should see: the application form, not a "not yet eligible" notice.

2. **Answer the test questions.** The form asks about the closed test (how testers were
   recruited, feedback received, what changed). Offer `draft` from the closed-test notes and the
   merged PRs since the first test build. The owner submits.

3. **Wait for Google's decision** (days). Record the date applied. If rejected, read the reason
   out, plan the fix, and note that the clock may restart.

4. **Create the production release.** Where: Test and release → Production → Create new
   release. Upload:
   ```
   ~/byrdman-releases/byrdman-<versionName>-vc<versionCode>.aab
   ```
   **Before uploading**, turn automatic protection off for this release (#286, PUBLISHING.md Release
   checklist step 7). Release notes (`draft` on request). Before rolling out, open the release's "N of
   5 enhancements active" and check it is still **off** (2 of 5 once off); if it is on, stop and follow
   that step. Keep Play Games Sidekick
   and automatic app text translation off.

5. **Countries.** Where: Production → Countries/regions. Every country except Japan (LAUNCH.md
   decision 6), after checking the [VERIFY] on the PUBLISHING.md Countries row. Record it.

6. **Staged rollout.** Start at:
   ```
   20%
   ```
   You should see: "In review", then the rollout live.

7. **Watch for a few days:** Android vitals (crashes, ANRs), reviews, refunds. Then raise the
   rollout to 100% in the same screen.

8. **Swap private details** if not done (PUBLISHING.md: PO box, separate phone) before launch day.

Record: application date and outcome, production versionCode, rollout steps with dates, "Public
launch" ticked when 100%.
