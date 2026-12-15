# data-safety · Data safety form

**Source:** `PUBLISHING.md` Decisions (the owner's "No" of 2026-12-04, which replaced the
2026-12-01 decision on #118) and `docs/research/DATA-SAFETY.md` (the evidence); Data safety help page read
2026-11-28; payment-exemption conditions re-read 2026-12-01 (see `kids-compliance/references/google-play.md`).

**Prerequisites:** a live **privacy policy URL** (the form needs it). If there isn't one, stop
and offer to draft the policy as a batch first.

**Before step 1:** run `/kids-compliance launch` (or confirm one ran on the exact build being
released) and use its DATA SAFETY lines. The answers below hold only while the build has no
network use of its own, no analytics/crash SDK, no Play Games Services, sends no account id with
purchases (#123), and its merged manifest has only `VIBRATE`, `com.android.vending.BILLING`
(Play Billing), and `INTERNET` and `ACCESS_NETWORK_STATE` (from datatransport, which Play Billing
brings for its own logging).

**Owner decision 2026-12-04: step 2 is "No"** (entered that day), overriding the 2026-12-01
"Yes, Diagnostics" answer. Answer No in step 2, skip steps 3 to 6, and answer Yes to the Families
commitment badge if asked. Steps 3 to 6 below are kept for when it is revisited: if Google
answers #118 that the diagnostics must be declared, or private #127 finds an identifier
(`research/DATA-SAFETY.md`). **Trigger fired 2026-12-14 (#7); answer under owner review.** Ask
the owner before doing step 2.

**Revisit triggers** (then switch back to "Yes" and do steps 3 to 6; the full list is in
`research/DATA-SAFETY.md`): Google answers #118 that the diagnostics must be declared or count
as sharing; private #127 finds an identifier in the upload (fired 2026-12-14, #7; answer under
owner review); counsel answers #128; Play review or the
pre-launch report flags the answer; Play Billing or datatransport changes version; and, at the
latest, before applying for production access.

## Steps

1. **Open it.** Where: Monitor and improve → Policy and programs → App content → Data safety → Start.

2. **Data collection and security.** "Does your app collect or share any of the required user
   data types?" (the owner's answer since 2026-12-04):
   ```
   No
   ```
   The 2026-12-01 answer was Yes. Why it was: the Play Billing Library sends its own diagnostics (API success and failure, service
   connection issues) through Google's datatransport on every billing connection, and data sent
   by SDKs in the app counts as the app's. Saves stay on the device. Purchase history stays
   undeclared, pending Google's answer to question 4 on #118 [VERIFY]. The payment-service
   exemption doesn't cover it (it needs "Your app never accesses this information", and the app
   does read the `Purchase` objects Play returns). It rests on the help page's on-device rule
   instead: data processed only on the device isn't "collected". The app uses `Purchase`
   objects only on the device, and the only purchase datum that leaves it is the purchase
   token, sent back to Play to acknowledge the purchase (`research/DATA-SAFETY.md`).

3. **(Only if revisited to "Yes") Encryption in transit.** "Is all of the user data collected by your app encrypted in
   transit?":
   ```
   Yes
   ```
   Why: the upload goes to `https://firebaselogging.googleapis.com/...` (checked in the
   datatransport 3.1.8 classes, `DATA-SAFETY.md`). Re-check if Play Billing or datatransport
   changes version.

4. **(Only if "Yes") Deletion.** "Do you provide a way for users to request that their data is deleted?":
   ```
   No
   ```
   Why: we hold nothing; the logs go to Google, not to us.

5. **(Only if "Yes") Data types.** Select only App info and performance → **Diagnostics**. Leave every other
   type unselected.

6. **(Only if "Yes") Diagnostics questions:**
   - Collected or shared: `Collected`, not shared. This treats the upload as a service-provider
     transfer under the help page's exception, pending Google's answer on #118 (ask-legal). The
     exception covers a provider processing data "on behalf of the developer" (help page
     answer/10787469, read by legal-reviewer 2026-12-01), but the PBL 6.0.0
     notes say the logs are also used "to improve the performance of the Play Billing Library",
     Google's own purpose, so this answer can change.
   - Processed ephemerally: `No` (owner-confirmed 2026-12-01).
   - Required or optional: `Required` (players can't turn it off).
   - Why collected: `App functionality` and `Analytics`.

7. **Independent security review:** leave unselected (optional).

8. **Privacy policy URL:** the owner pastes the public URL into the form (public, fine to share).
   (If revisited to "Yes": the policy must describe the Billing Library's diagnostics too.)

9. **Preview and submit.** With "No" (since 2026-12-04) you should see "No data collected" and
   "No data shared with third parties". (On the "Yes" path: "Data collected: App info and
   performance".) Trust the screen.

Record: answers given, the policy URL, the date, and the build versionCode they describe. Any
later batch that adds a permission, SDK or network call must update this form in the same batch.
