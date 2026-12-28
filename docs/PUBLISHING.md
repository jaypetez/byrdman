# Publishing Byrdman on Google Play

Notes and decisions for getting Byrdman onto the Play Store, kept here so we can pick
the work up again when the game is ready. Requirements change often, so check them
against the [Play Console Help Center](https://support.google.com/googleplay/android-developer)
before relying on them.

> **Launch 1.0 (2026-12-01):** the owner's launch decisions in `research/LAUNCH.md` §1 replace
> parts of this checklist: Full Flight is $4.99 and gates World 3 and up, all but World 3's first stage (#130, #131, #277), and
> the Supporter Pack is off sale for launch (#132). The app follows them since PR launch/01 (2026-12-01).

iOS (App Store and TestFlight): see [iOS and TestFlight](#ios-and-testflight-34).

## Progress

- [x] Account type chosen: **personal**
- [x] Google account picked, 2-Step Verification on
- [x] Signed up for Play Console, chose "Yourself"
- [x] Trader status (EU Digital Services Act): **Trader**, because the game will earn money
- [x] $25 one-time registration fee paid
- [x] Government ID submitted
- [x] Proof of address uploaded (a bank statement PDF works; it doesn't have to be a utility bill)
- [x] Android device verified with the Play Console app
- [x] Identity verification approved by Google (they send an email): the owner confirmed the account is approved (LAUNCH.md §1 decision 1, 2026-12-01; also relayed on #57)
- [x] Phone numbers verified (owner-confirmed 2026-12-04: no banner in Play Console)
- [x] App created in Play Console on **2026-12-04**: "Byrdman: Run and Jump", package
  `com.jaypetez.byrdman`, Game, Free; all three declarations accepted, the Play App Signing terms
  included. (Correction: this line was ticked before 2026-12-04, but the app didn't exist until then.)
- [x] Payments profile (merchant account) set up (2026-12-04; see [Full Flight](#full-flight-in-app-product-batch-35) step 1)
- [x] Upload key created (see [Signing](#signing))
- [x] Release signing set up in Gradle
- [x] Licence key `BYRDMAN_PLAY_LICENSE_KEY` in `~/.gradle/gradle.properties` (2026-12-04)
- [x] Signed AAB uploaded: 1.0.0 (versionCode `1000000`) live on internal testing, and added to
  the closed testing track "Closed testing - Alpha" (2026-12-04; see [the upload table](#release-checklist))
- [x] In-app product `full_flight` (**$4.99 USD** base price since 2026-12-01, #131; was $3.99) created and active, licence testers added (2026-12-04: the owner's account only so far; add the closed testers too, see [Closed test](#closed-test-144)) (see [Full Flight](#full-flight-in-app-product-batch-35))
- Not for 1.0: in-app product `supporter_pack` is off sale (#132; if it was already created, **deactivate** it (in today's Play Console: its purchase option), never delete it). See [Supporter Pack](#supporter-pack-in-app-product-batch-36).
- [x] Store listing, content rating, privacy policy, "No ads" declaration, Families target audience (#57): all 11 App content declarations and the store listing done 2026-12-04 (see [App content answers](#app-content-answers-142))
- [x] Sent for review (Publishing overview, 2026-12-04)
- [ ] 12+ testers opted in for 14 days in a row
- [ ] Applied for production access
- [ ] Public launch

## Walkthrough progress

| Walkthrough | Last step done | Date | Notes |
|---|---|---|---|
| create app | done | 2026-12-04 | The create form asked for the package name and had a Play App Signing terms box (`01-app-signing.md`, "Creating the app"). |
| signing | 2 of 4 | 2026-12-04 | Upload cert SHA-256 recorded in [Signing](#signing). Steps 3 and 4 (the App integrity page, the app-signing key fingerprint) not recorded yet. |
| products | 6 of 7 | 2026-12-04 | `full_flight` Active, 4.99 USD converted to 174 countries, purchase option `buy`. Licence testing: the owner's account, RESPOND_NORMALLY. Licence key in place. Step 7 (phone check) open: the internal-test install showed "GOOGLE PLAY UNAVAILABLE" about an hour after the product was created, likely propagation; #287 adds logging. |
| audience | 7 of 7 (step 6 unrecorded) | 2026-12-04 | Ages 6-8, 9-12, 13-15, 16-17. Ads: No. The form is saved and complete, but whether Teacher Approved was opted in (step 6, LAUNCH.md decision 16) is not recorded: **check it** (the Progress line is ticked, so nothing else will reopen this). |
| rating | 5 of 5 | 2026-12-04 | Violence Yes (cartoon); digital purchases Yes; every other question No. IARC email `byrdman.support@gmail.com`. The ratings per region are not recorded yet. |
| data-safety | done | 2026-12-04 | "Collect or share required data types": **No** (owner, overriding the 2026-12-01 Diagnostics answer; see Decisions). Families commitment badge: Yes. |
| listing | done | 2026-12-04 | Text exactly as `store/listing.md` (#141 approved by entering it); all graphics; AI asset declaration "Don't label"; App access is "Sign in details" with a promo code. |
| closed-test | 7 of 9 | 2026-12-05 | Track "Closed testing - Alpha", all countries except Japan, email list `byrdman-closed-testers` (fewer than 12 testers so far), release 1000000 from the library, sent for review. 2026-12-05: Google Group `byrdman-testers` created for Reddit recruiting; adding it to the track's Testers tab (group step 3 of 4) is **not confirmed yet**, and group step 4 (check the opt-in link) is still to do. See [Google Group and Reddit](#google-group-and-reddit-2026-12-05). The 14-day clock hasn't started. |
| production | 0 of 8 | | Waits for the closed test. |

## Decisions

| Decision | Choice | Notes |
|---|---|---|
| Account type | Personal | Organization accounts need a D-U-N-S number but skip the testing requirement. Switching later is hard. |
| Trader status | Trader | EU users see the trader name, address, phone and email in "About this app". |
| Package name | `com.jaypetez.byrdman` | Set in `androidApp/build.gradle.kts`. **Permanent after the first upload.** |
| Store title | **Byrdman: Run and Jump** (21 characters; the owner's pick, 2026-12-03, confirmed 2026-12-18 after the search) | The knockout search (#12, 2026-12-18: [`research/NAME-CLEARANCE.md`](research/NAME-CLEARANCE.md)) found no BYRDMAN mark in classes 9, 28 or 41. It found one close live mark: the EU and UK BIRDMAN word mark for games and playthings in class 28 (EUTM 001364280). **The owner accepts that risk (2026-12-28):** Byrdman keeps its name, and releases under it in the EU and the UK, without asking a trademark lawyer first. A complaint could still lead to a takedown or a rename. Not legal clearance. |
| Free or paid | **Free to try, plus a one-time "Full Flight" unlock ($4.99 US, Worlds 3-10 plus the ending; World 3's first stage is free, #277); no ads** (decided 2026-11-27 at $3.99; raised to $4.99 on 2026-12-01, #131, `research/LAUNCH.md` §1) | A free app can never become paid; a paid app can become free. Also a cosmetic Supporter Pack (off sale for launch, #132) and a Play Pass application. See `research/MONETIZATION.md`, batches 35–36 (#55, #56) and #57. |
| Data safety | **"Does your app collect or share any of the required user data types?" No** (the owner's decision on 2026-12-04, entered in Play Console that day; it overrides the 2026-12-01 answer, Diagnostics collected by the Play Billing Library). Families commitment badge: Yes | Our own code collects and sends nothing (`NoNetworkTest`, `:androidApp:checkReleasePermissions`); the only upload is Google's own Play Billing Library diagnostics, sent to Google. The owner chose to treat that as Google's, not data the app collects. This is a judgment call against the earlier conservative reading: **revisit if Google answers #118** (or private #127 shows the upload holds an identifier). **Trigger fired 2026-12-14 (#7); answer under owner review.** See `research/DATA-SAFETY.md`. |
| Target audience | **Includes children under 13**: a mixed audience (decided 2026-11-27). Age groups: Ages 6–8, 9–12, 13–15, 16–17 (not 5 and under, per the kids-compliance pack; 18+ not declared: the owner's pick on 2026-11-30, revisited and entered in Play Console on 2026-12-04). The under-13 audience was decided 2026-11-27; the exact age groups were first recorded 2026-11-30 | Google Play's Families policy applies. See `research/MONETIZATION.md` and `research/PLAY-GAMES.md`. |

## Privacy: what's public

| Detail | Who sees it | How to keep it private |
|---|---|---|
| Developer name | Everyone | Use a brand name, e.g. "Byrdman Games" |
| Contact email | Everyone | Use a separate support address |
| Website | Everyone (optional) | Leave blank or use a game site |
| Trader name, address, phone | EU users | PO box or virtual mailbox, Google Voice number |

Private: the ID documents, the payments profile's bank and tax details, and the account's
current trader details (kept in the owner's private notes, never in this public repo).

The details can be changed under **Settings → Developer account → Account details** in Play
Console. The trader name will most likely have to stay the legal name. Only an organization
account (for example, an LLC) can show a business name there instead.

## Personal account testing requirement

Personal accounts created after 13 Nov 2023 can't publish to production until:

1. A signed AAB is on a **closed testing** track.
2. **At least 12 testers** opt in through the test link and stay opted in for **14 days in a row**.
3. You **apply for production access** from the dashboard and answer questions about the test.

Start recruiting testers (friends, family, a Discord group) early so the 14 days can begin as
soon as the first build is up.

## Signing

Play App Signing: Google holds the key that signs the app for users. We sign each upload with
our own **upload key**. If the upload key is lost, Google can reset it, but that takes time.

Create it in your own terminal, outside any chat, so the password isn't recorded anywhere.
`scripts/New-UploadKey.ps1` finds `keytool` (PATH, `JAVA_HOME` or Android Studio's JDK), refuses
to overwrite an existing key or to write one inside a git repo, and lets `keytool` ask for the
password:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\New-UploadKey.ps1
```

The key lives at `~\byrdman-upload.jks` with the alias `upload`.

**Upload certificate** (public; `/release` checks every AAB against it): `CN=Byrdman Games`,
SHA-256
`B8:E0:4F:32:3C:2B:AD:64:E4:9F:77:2E:C7:B8:E8:CE:58:9D:1A:0C:20:3D:A2:35:9D:8A:EE:9B:B7:CE:0D:1B`
(from the 1.0.0 AAB, 2026-12-04). The app-signing key (Google's) fingerprint is not recorded yet
(`/play-console` signing step 4).

- **Never** commit the `.jks` file or its password. `.gitignore` blocks `*.jks`, `*.keystore`
  and `keystore.properties`.
- Back the file up (password manager, USB drive).

### Release signing in Gradle

`androidApp/build.gradle.kts` signs release builds with the upload key when it finds these settings in
`~/.gradle/gradle.properties` (outside the repo) or as environment variables:

```properties
BYRDMAN_UPLOAD_STORE_FILE=C:/Users/<you>/byrdman-upload.jks
BYRDMAN_UPLOAD_KEY_ALIAS=upload
BYRDMAN_UPLOAD_STORE_PASSWORD=...
BYRDMAN_UPLOAD_KEY_PASSWORD=...
```

`scripts/Set-UploadKeyProperties.ps1` writes these for you. It asks for the password (hidden),
checks it against the keystore with `keytool`, keeps the file's other lines, and makes the file
readable by your Windows account only:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\Set-UploadKeyProperties.ps1
```

`BYRDMAN_UPLOAD_KEY_ALIAS` defaults to `upload`, and `BYRDMAN_UPLOAD_KEY_PASSWORD` defaults to the
store password (a PKCS12 keystore uses one password for both). Without `BYRDMAN_UPLOAD_STORE_FILE`,
a release APK stays unsigned, so CI and other machines still build, but `bundleRelease` fails:
an AAB for Play needs the upload key and `BYRDMAN_PLAY_LICENSE_KEY` (#262). A signed release APK
without the licence key fails too, except a throwaway-key smoke APK (`-PBYRDMAN_RELEASE_SMOKE=true`,
/android-verify). A licence key that is set but doesn't parse as a base64 RSA public key fails any
release build.

Build the bundle for Play with `./gradlew :androidApp:bundleRelease`. It's written to
`androidApp/build/outputs/bundle/release/androidApp-release.aab`. Every upload needs a new `versionCode`
(see [Versions](#versions)).

## Versions

Decided for Launch 1.0 (#143; `research/LAUNCH.md` §1 decision 20). Launch is **1.0.0**.

- `versionName` is `MAJOR.MINOR.PATCH`, set once in `androidApp/build.gradle.kts` (`appVersionName`).
- `versionCode` is derived from it, so the two can't drift:
  `MAJOR × 1,000,000 + MINOR × 10,000 + PATCH × 100 + UPLOAD`.
  1.0.0 is `1000000`; 1.0.1 is `1000100`; 1.2.0 is `1020000`.
- `UPLOAD` (`appVersionUpload`, 0–99) counts the uploads of one `versionName`. A re-upload of the
  same version (a closed-test fix, say) raises it by one; a new `versionName` sets it back to 0.
- Play rejects a `versionCode` it has seen on **any** track, forever, and each upload must be higher
  than the last. Versions only ever go up, so the code does too. Never lower a version.
- The build fails if the name isn't `MAJOR.MINOR.PATCH` or a part is out of range (MINOR, PATCH
  and UPLOAD are 0–99), and `VersionPolicyTest` checks the built `BuildConfig` follows the rule.
- `/release prepare <X.Y.Z>` makes the version change as its own PR.

## Release checklist

Every upload to Play, the closed test included, goes through these steps in order. `/release`
runs steps 1–4 and 8; the owner does the rest. Record each upload in the table at the end.

1. **Gates green** on the merged commit, from the repo root:
   `./gradlew :core:jvmTest :engine:jvmTest :androidApp:testDebugUnitTest :androidApp:assembleDebug :androidApp:lintDebug`, then the device
   suite on a leased emulator (`ANDROID_SERIAL=<serial> ./gradlew :androidApp:connectedDebugAndroidTest`).
   Count the tests from the XML reports; 0 tests is a failure. CI must be green on the same commit.
2. **Release checks:** `./gradlew :androidApp:checkReleasePermissions` passes (the permissions and SDKs
   the Data safety form was answered from), and the release build prints
   `Release classes: no fake store`. `bundleRelease` runs both on its own.
3. **Signed AAB:** `./gradlew :androidApp:bundleRelease` with the upload key set up
   ([Release signing in Gradle](#release-signing-in-gradle)). Check the signature:
   `jarsigner -verify androidApp/build/outputs/bundle/release/androidApp-release.aab` says `jar verified.`, and
   `keytool -printcert -jarfile androidApp-release.aab` shows the upload certificate's SHA-256 (not
   `CN=Android Debug`). Check `versionCode` and `versionName` follow [Versions](#versions).
4. **16 KB pages:** Play requires apps targeting Android 15+ to support 16 KB memory pages
   when they ship native code. List the bundle's native libraries:
   `unzip -l androidApp-release.aab | grep '\.so$'`. None means the check passes (Byrdman is Kotlin only,
   and Play Billing 8.3.0 brings no `.so`: checked 2026-12-01 on the 1.0.0 release APK, #143). If
   any appear, check their alignment (Android Studio's APK Analyzer, or `zipalign -c -P 16 -v 4` on
   an APK from `bundletool`) and run the game on a 16 KB emulator image before uploading.
5. **Release smoke test** (owner, or `/android-verify`'s release smoke (throwaway key); never install
   the upload-signed build on an emulator): the title, a stage, the paywall and Restore work, and
   the in-app privacy policy link opens the live page. The release build ignores the `stage`,
   `seed` and `autopilot` launch extras (#157).
6. **The paperwork matches this build** (owner): the privacy policy page is live and final (not
   the #138 draft; /legal has signed it off), and `research/DATA-SAFETY.md`, the Play Console Data
   safety form, Target audience, "Contains ads: No" and the store listing's claims (`store/listing.md`:
   what is paid and that World 3's first stage is free, "one price", "no subscription", "nothing
   else to buy", "no ads", "no account") still describe this build. If step 2's pins
   changed in this release, update those first. Don't upload until this holds.
7. **Upload** to the closed testing track (`/play-console`), then read the **pre-launch report**
   (Play Console > Test and release > Pre-launch report): crashes, ANRs, accessibility, security
   and screenshots. File an issue for each finding; accessibility findings go to #147. Don't
   promote a build with a crash or ANR in it.
   **Automatic protection must be off on every release** (#286): the privacy policy says it is. Google
   turns it back on for each new release
   ([Play help](https://support.google.com/googleplay/android-developer/answer/10183279), read
   2026-12-16). Don't rely on an app-level page: it was turned off when the app was created
   (2026-12-04), yet the App integrity page still showed it on. So, on every release:
   - While preparing the release, **before uploading the bundle**: open the app bundle enhancements
     ("N of 5 enhancements active"), click the info button beside automatic protection, choose **Turn
     off protection for this release** and save.
   - After the upload and **before rollout**, open it again: it reads "2 of 5" once off. If it is on,
     don't roll out: turn it off in this same draft, add the bundle again there if Play asks for it,
     and check again. Rolling out with it on means the privacy policy page has to change first.
   - Write "automatic protection off" (or on) in the release's *Paperwork checked* cell below.

   Keep Play Games Sidekick and automatic app text translation off too.
8. **Tag** the merged commit `v<versionName>` (`/release tag`) once Play has accepted the upload.

| Date | versionName | versionCode | Track | Paperwork checked | Pre-launch report | 16 KB |
|---|---|---|---|---|---|---|
| 2026-12-04 | 1.0.0 | 1000000 | Internal testing (live); Closed testing - Alpha (sent for review) | App content and the store listing entered that day. Automatic protection on this release: **not recorded, check** (#286) | Not read yet | `/release` build |

The 1.0.0 AAB is `byrdman-1.0.0-vc1000000.aab`, built by `/release` from `8acf837` and signed with
the upload key ([Signing](#signing)). Its gates: core 595 tests, app 844 tests. Not tagged yet.

**1.0.1** (versionCode `1000100`, `/release prepare 1.0.1`): a tester build after Launch batches
27 and 28: #289 (PR #294), #290 #291 #292 (PR #302, save version 16 to 17) and #293 #295-#299
(PR #303). Not uploaded yet; add its row above when it is. Release notes for Play (482 of 500
characters; paste them between the `<en-US>` tags in Play Console):

```text
What's new in Byrdman 1.0.1:
- Resetting your progress now really starts fresh, even from the Endless game-over screen.
- Stage cards show the right time to beat for the time star, and their labels fit.
- A one-run mission given mid-run now starts with your next run, even if the game was closed.
- Smoother quicksand and ending.
- The Crow King keeps his battle damage when you try again.
- The coin count is easy to read in the snow.
- Small fixes that help the game run smoothly.
```

### The first 1.0.0 upload (one time, #143)

The first upload has a few steps of its own, before and around the checklist above. Status on
2026-12-03: the version (1.0.0, versionCode `1000000`), the checklist and `/release` are ready
(#232); everything below is the owner's.

1. **Byrdman's Birthday date** (#154): set `Launch.BIRTHDAY` in `androidApp/.../ui/Events.kt` to the real
   launch day (it is a stand-in, Jan 7), as a PR before the release build. `EventsTest` fails if
   the 14 days overlap another event; if they do, move that event in the same PR.
2. **Licence key** (done 2026-12-04: set, 392 characters, valid base64) in `~/.gradle/gradle.properties` (see [Full Flight](#full-flight-in-app-product-batch-35),
   step 6). Every AAB needs it, the first one included: `bundleRelease` fails without it, or with
   one that doesn't parse (#262). It is shown under Monetize with Play > Monetization setup >
   Licensing once the app exists in Play Console, before any upload. If Console doesn't show it
   before the first upload, record that here and ask the owner: there is no bypass for an AAB.
3. **Run the checklist** above, steps 1–6, on the merged commit: `/release build` (signed AAB,
   permissions pin, 16 KB listing), then the smoke test and the paperwork check.
4. **Upload to the closed testing track** first (Test and release > Testing > Closed testing).
   Play Console only lets you create `full_flight` after a build with the billing permission is on
   a track, so the order is: upload, then create and activate `full_flight` at $4.99, then add
   the licence testers. **What happened (2026-12-04):** the AAB went to **internal testing** first
   (live the same day, testers list `byrdman-internal`), then the same release was added to the
   closed track from the library. Internal testers join by the opt-in link (Play sends no email);
   accepting it in a web browser first avoids "item not found" in the Play Store app.
5. **App content and the store listing** must be complete before the build goes to review
   (all of them were entered before the closed-test release went to review on 2026-12-04):
   [App content answers](#app-content-answers-142) and `store/listing.md` (#141).
6. **Pre-launch report:** read it once Play has run it (it can take an hour or more), and file each
   finding (accessibility findings go to #147). Record the date and result in the upload table.
7. **Tag** `v1.0.0` (`/release tag`) once Play has accepted the upload. Then the closed test
   ([Closed test](#closed-test-144)) starts.

## Ads

> **Decided 2026-11-27: no ads.** Byrdman is free to try, with a one-time unlock (see
> `research/MONETIZATION.md`). The notes below are kept for reference in case ads are reconsidered.

Free with ads works with the same signing and upload steps. When we add them:

- **AdMob** account (admob.google.com) for the ad unit IDs.
- Declare **"Contains ads"** under App content in Play Console.
- A **privacy policy** page (required with ads).
- A **consent prompt** for EU/UK players (AdMob's User Messaging Platform).
- **Target age:** if the game targets children under 13, the Families policy applies and only
  certified ad SDKs are allowed. (Decided 2026-11-27: the audience includes children under 13, so this applies if ads are ever added.)

Order: get the game into closed testing first, then add ads before the public launch.

### What ads earn (rough estimates)

Earnings per 1,000 ads shown, US players. Other countries often pay 2–10× less.

| Ad type | Per 1,000 |
|---|---|
| Banner | $0.10–$1 |
| Interstitial (full screen) | $2–$10 |
| Rewarded video | $10–$30 |

A casual game typically makes about **$0.01–$0.05 per daily player per day**:

| Daily players | Rough income per month |
|---|---|
| 100 | $30–$150 |
| 1,000 | $300–$1,500 |
| 10,000 | $3,000–$15,000 |

Ideas for Byrdman:

- **Rewarded ads** pay best and players don't mind them: "watch an ad to continue" in Endless,
  or to refill seeds or a heart.
- An **interstitial every few stages**, never after every death.
- A **"Remove ads"** in-app purchase for $1–$3.

## Full Flight in-app product (batch 35)

The app is built against Play Billing Library 8 and asks Play for one product. Release builds
talk to Google Play; debug builds use a fake store and never reach Play. Before testers can buy:

1. **Merchant account:** Play Console → Setup → Payments profile, linked to the developer account
   (needed to sell anything). **Done 2026-12-04:** business name "Jayson Petersen", category
   "Computer software", support email `byrdman.support@gmail.com`, card statement name `BYRDMAN`,
   no phone. Trader details: see [Privacy: what's public](#privacy-whats-public). Never write an
   address here.
2. **Upload a build with billing first:** in-app products can only be created once an APK or AAB
   that includes the billing library (it adds the `com.android.vending.BILLING` permission) is
   uploaded to a track (internal testing is enough).
3. **Create the product:** Monetize with Play → Products → In-app products → Create product.
   - Product ID: **`full_flight`** (exact; it is permanent and the app looks for this id).
   - Name: "Full Flight". Description: "Unlocks the rest of World 3 (its first stage is free), Worlds 4 to 10, the ending and remix. One-time purchase." (2026-12-01, #130, #131, #155; 2026-12-03, #277: Worlds 1 and 2, World 3's first stage and seasonal events are free)
   - **Owner step (#155):** seasonal events became free, so a `full_flight` created with the older description (it ended "remix and seasonal events") must be edited: open it, replace the description with the one above, and save. A parent must not pay for something their child already has free.
   - Price: **$4.99 USD** base price, set on its purchase option in today's Console (2026-12-01, #131; was $3.99). Let Play convert it for other
     countries, then check the converted price in the countries that matter most (US, UK, EEA,
     Canada, Australia; Japan is excluded at launch, #142). The app never hard-codes the price: it
     shows what Play returns. **Owner step:** if `full_flight` already exists at $3.99, open it,
     set the base price to $4.99 USD, update the description above, and save.
   - It is a one-time (non-consumable) product. **Activate** it (its purchase option). After deactivating any old product, check with a licence tester that RESTORE still finds a purchase they already own.
   - **Created 2026-12-04:** Active; $4.99 USD base converted to 174 countries. Purchase option id
     `buy` (required; permanent like the product id), type Buy, backwards compatible. Tax category:
     Digital app sales. Product age rating: All ages. The description is the one above.
   - **Open (2026-12-04):** the Full Flight screen showed "GOOGLE PLAY UNAVAILABLE" on the
     internal-test install about an hour after the product was created. Likely propagation (new
     products can take hours to reach devices); #287 adds logging of why Play returned no price.
     Retest before calling it a bug.
4. **Licence testers:** at the **account level** (All apps, not inside Byrdman) → Play apps
   settings → Monetization settings → License testing → add the testers' Google accounts (and your own),
   response "RESPOND_NORMALLY". (2026-12-04: the owner's account, RESPOND_NORMALLY.) They buy with test cards and are never charged; test purchases
   can be refunded from Order management. Testers must install the app from the testing track's
   opt-in link (or have it installed from Play once) for billing to work.
5. **Check on a phone:** locked worlds show "ASK A GROWN-UP" and open the grown-up check, past which the paywall shows the local price (#32), a
   test purchase unlocks, Settings → Data → RESTORE PURCHASE (after the grown-up check) finds it after a reinstall, and a
   refund in Order management clears it after three checks that don't find it, at least 12 hours apart, so a day or more
   (`OneTimeProduct.MISSES_TO_CLEAR`, `MISS_GAP_MS`, #22). To see it sooner, move the phone's clock 12 hours further ahead before each launch, and put it right only after the unlock clears (a clock put back keeps the saved miss time).
6. **Licence key (owner step):** copy the app's base64 licence key from Play Console →
   Monetize with Play → Monetization setup → Licensing into `~/.gradle/gradle.properties` (outside the repo):
   `BYRDMAN_PLAY_LICENSE_KEY=MIIBIjANBgkq...`. Release builds then check each purchase's
   signature on the phone and ignore one that doesn't match. `bundleRelease` (and any signed release
   APK, except a throwaway-key smoke APK built with `-PBYRDMAN_RELEASE_SMOKE=true`) fails without it,
   and any release build fails if it doesn't parse as a base64 RSA public key (#262), so a Play build
   always checks signatures.
   - **Accepted residual risk:** there is no server, so every check runs on the phone. A modified
     APK or a fake-billing tool on a rooted phone can still unlock Full Flight. For a one-time
     $4.99 unlock (#131) with no accounts or online play, that is accepted; the signature check only
     raises the bar. Purchases carry no account id: the per-install obfuscated id was dropped in
     #123 (optional in the API, unused by the signature check, and a persistent identifier sent
     off a child's device with every purchase).
7. **Later:** a price experiment (for example $3.99 against the $4.99 launch price, #131) under Monetize → Price experiments, and the
   Play Pass application (#57): Play Pass grants the same product, so no app change is needed.

## Supporter Pack in-app product (batch 36)

> **Dormant for 1.0 (#132, 2026-12-01):** off sale. The app hides the Support screen and its
> Settings row, never asks Play for the price and never opens the purchase sheet
> (`SupporterPack.ON_SALE = false`); a past owner still gets the looks and the credits line. If
> `supporter_pack` was already created in Play Console, **deactivate** it (its purchase option in today's Console; never delete it: ids
> are permanent). The code is kept dormant
> (`research/LAUNCH.md` §1, decision 4). Skip this section until the owner brings it back.

A cosmetic-only extra: 2 skins, 2 hats and a thank-you line in the credits. It never changes
play. The app sells it only on the "Support Byrdman" screen (Settings → Data → SUPPORT
BYRDMAN), behind the same grown-up check as Full Flight, and shows the price Google Play gives.
It uses the same billing setup as Full Flight (merchant account, licence testers, licence key),
so only the product itself is new. **Owner step:**

1. **Create the product:** Monetize with Play → Products → In-app products → Create product.
   - Product ID: **`supporter_pack`** (exact; it is permanent and the app looks for this id).
   - Name: "Supporter Pack". Description: "2 exclusive skins, 2 exclusive hats and a thank-you in
     the credits. Looks only: it doesn't change the game. One-time purchase."
   - Price: **$2.99 USD** base price (decided 2026-11-27, #56; off sale for launch, #132); let Play convert it for other
     countries. The app never hard-codes the price.
   - It is a one-time (non-consumable) product. **Activate** it.
2. **Check on a phone:** Settings → Data → SUPPORT BYRDMAN asks the grown-up question first (#32),
   then shows the local price; a test purchase shows the four looks in the shop (SKINS and HATS shelves,
   tagged SUPPORTER) and the thank-you in the credits; it does **not** unlock Full Flight; RESTORE
   PURCHASE finds both products after a reinstall; a refund clears it after three checks that don't find it,
   at least 12 hours apart, so a day or more (#22).
3. **Play Pass:** during the Play Pass application (#57), check how Play Pass treats this product.
   The app needs no change either way: a Play Pass grant arrives as an ordinary purchase.

## Before the store listing

- Privacy policy URL: `https://jaypetez.github.io/work/byrdman/privacy/` (the in-game link, Settings >
  ABOUT > PRIVACY POLICY behind the grown-up check, uses the same address: `ui/PrivacyLink.kt`).
  Final by owner decision since 2026-12-04 (effective 4 Dec 2026; site PR #89), and entered in Play
  Console that day. Counsel questions remain on #128.
- Graphics (#141, drafts for the owner to approve): upload `store/graphics/icon-512.png` as the
  app icon and `store/graphics/feature-1024x500.png` as the feature graphic; the screenshots are
  in `store/screenshots/` (phone, 7-inch and 10-inch). `store/listing.md` "Graphics" says how they
  were made and how to remake them (`store/graphics/tools/render.sh`).
- Content rating questionnaire
- Data safety form. **Entered 2026-12-04 as "No" to "collect or share any of the required user
  data types"** (the owner's decision that day; Decisions table; `research/DATA-SAFETY.md`),
  with the Families commitment badge: Yes. The bullets below are the 2026-12-01 answer it
  replaced, kept for when the owner revisits it (if Google answers #118, or private #127 finds an
  id). **Trigger fired 2026-12-14 (#7); answer under owner review.**
  - (2026-12-01, superseded) App info and performance → **Diagnostics**: collected by the Google Play Billing Library, not
    shared, required. Purposes: Analytics and App functionality. Encrypted in transit: **Yes**
    (the upload goes to an `https://` endpoint, checked 2026-12-01). Processed ephemerally:
    **No** (owner-confirmed 2026-12-01). Deletion requests: none, because we hold nothing.
  - "Not shared" treats the upload as a service-provider transfer, pending Google's answer on
    #118. What the upload contains was captured on 2026-12-14 (#7, was private #127); the COPPA questions are
    with the owner's own legal review (#128, 2026-12-01).
  - Every other data type: not collected. Purchases carry no account id (#123).
  - These answers rest on the release permissions and SDKs, which
    `./gradlew :androidApp:checkReleasePermissions` pins (#124; CI runs it, and release builds depend on
    it). It also enforces that `play-services-location` (pulled in by Billing) ships without a
    location permission. If it fails, revise the form before updating the lists in
    `androidApp/build.gradle.kts`.
  - Beside it, `NoNetworkTest` (`androidApp/src/test`, in the `:androidApp:testDebugUnitTest` gate and CI) fails if
    our own code uses a network or identifier API (`java.net`, sockets, OkHttp, WebView,
    `Settings.Secure`/`ANDROID_ID`, the advertising ID, `TelephonyManager` ids, Firebase, a web
    address other than the privacy link; #266). The manifest check can't see these, because
    billing needs INTERNET. If it fails, that is a Data safety change: review it with
    `/kids-compliance` before touching the test.
  - If Google support says the Billing Library's diagnostics must be declared, switch back to the
    Diagnostics answer above (the 2026-12-01 plan was the reverse: "No" only once Google confirmed
    the exemption).
  - Play Games Services was declined on 2026-11-30 (#50 is closed; see `research/PLAY-GAMES.md`).
    Revise the form if it is ever added.
- Target audience and content
- Store listing text, the feature graphic text and the screenshot plan: `store/listing.md` (#141).
  The owner approved it by entering it, exactly, on 2026-12-04, with every graphic.

## App content answers (#142)

Prepared 2026-12-03; **all 11 declarations entered by the owner on 2026-12-04.** In today's Console
the forms are under **Monitor and improve > Policy and programs > App content**; completed ones
move to the **Actioned** tab, and App access is called **Sign in details**. The walkthroughs in
`.claude/skills/play-console/walkthroughs/` read each question from the screen. The owner's
decisions are on #142 and in `research/LAUNCH.md` §1. Form labels change: if a question on screen
doesn't match a row, stop and check, don't guess. The Done column has the date and, where it
differs from the prepared answer, what was really entered. Before changing a Data safety answer,
re-read `research/DATA-SAFETY.md`, #118 and #7 (was private #127).

| Form | Question | Answer to enter | Why / source | Done |
|---|---|---|---|---|
| Privacy policy | Privacy policy URL | `https://jaypetez.github.io/work/byrdman/privacy/` | LAUNCH.md decision 8; the same URL the game opens (`ui/PrivacyLink.kt`). Final, effective 4 Dec 2026 (site PR #89). | 2026-12-04 |
| Sign in details (App access) | Is any functionality restricted? | Yes: all or some functionality is restricted | Worlds 3–10 need a purchase (all but World 3's first stage, #277). Play **required** ticking "provide full access... including paid content", so reviewers get a promo code (next row). | 2026-12-04 |
| Sign in details (App access) | Instructions | Name "Full Flight purchase"; no username or password; the "other information" box (**500 characters max**) holds short instructions with one Play promo code | See [App access instructions](#app-access-instructions). | 2026-12-04 |
| Ads | Does your app contain ads? | No, my app does not contain ads | Decided 2026-11-27; the build has no ad SDK. | 2026-12-04 |
| Content rating | Category | Game | | 2026-12-04 |
| Content rating | Violence | Yes: cartoon or fantasy violence against non-human, non-realistic characters (seeds thrown at pixel-art critters and bosses; no stomping: DESIGN.md "Seeds are the way to fight"). No blood, no gore, no human victims, no realistic weapons. | #142; `walkthroughs/05-content-rating.md`. | 2026-12-04: Yes (cartoon) |
| Content rating | Fear / horror | No | Cartoon bosses (a giant bat, a UFO); the Halloween event is hats and decorations. | 2026-12-04 |
| Content rating | Sexuality, nudity, language, drugs, alcohol, tobacco, crude humour | No | | 2026-12-04 |
| Content rating | Gambling, simulated gambling, random paid items (loot boxes) | No | One fixed unlock; coins are earned only by playing and never sold. | 2026-12-04 |
| Content rating | Users interact or exchange content, share location, share personal info | No | No chat, no accounts, no online play; leaderboards are on the phone only. | 2026-12-04 |
| Content rating | Digital purchases | Yes: digital goods only, no random items, no trading | Full Flight. | 2026-12-04 |
| Content rating | Unrestricted internet access or a web browser | No | The only link out (the privacy policy) is behind the grown-up check and opens the phone's own browser. | 2026-12-04 |
| Content rating | IARC email | `byrdman.support@gmail.com` | | 2026-12-04 |
| Content rating | Expected result | ESRB Everyone, PEGI 3 or 7, USK 0 or 6 | If higher, stop and find the answer that drove it. | Ratings per region not recorded yet |
| Target audience | Age groups | Ages 6–8, 9–12, 13–15, 16–17 | #142 owner decision; not 5 and under, not 18+ (Decisions table). | 2026-12-04 |
| Target audience | Could the listing appeal to children? | It is designed for children (we target them) | `walkthroughs/04-target-audience-families.md` step 3. | 2026-12-04 (form complete) |
| Target audience | Families policy declarations | Accept, after reading each one out against the build | No AAID, no location permission, only Google's own SDKs, no ads. `play-services-location` ships inside Play Billing with no location permission; `:androidApp:checkReleasePermissions` enforces that. | 2026-12-04 (form complete) |
| Target audience | Teacher Approved | Opt in | LAUNCH.md decision 16. Teachers look at age fit, design, and how purchases are shown to under-13s [S17]; inclusion isn't guaranteed. | Not recorded on 2026-12-04: check |
| Data safety | Collect or share any required user data types? | **No** (owner, 2026-12-04) | Overrides the 2026-12-01 "Yes, Diagnostics" (Decisions table, `research/DATA-SAFETY.md`). Revisit if Google answers #118. The 2026-12-01 rows below are skipped while the answer is No. | 2026-12-04: No |
| Data safety | Families commitment badge | Yes | | 2026-12-04 |
| Data safety | (superseded) Encrypted in transit? | Yes | The upload is `https://` (DATA-SAFETY.md, checked 2026-12-01). | Not asked (No above) |
| Data safety | (superseded) Account creation | My app does not allow users to create an account | No accounts. | Not asked |
| Data safety | (superseded) Deletion request mechanism | No | We hold nothing; the logs go to Google. | Not asked |
| Data safety | (superseded) Data types | App info and performance > Diagnostics only | The 2026-12-01 answer; #127 and #118 question 4 could change it. | Not asked |
| Data safety | (superseded) Diagnostics: collected, not shared; not ephemeral; required; App functionality and Analytics | | DATA-SAFETY.md. | Not asked |
| Advertising ID | Does your app use advertising ID? | No | The release merged manifest has only INTERNET, ACCESS_NETWORK_STATE, VIBRATE and BILLING (no `AD_ID`); `:androidApp:checkReleasePermissions` pins it. | 2026-12-04 (merged manifest checked) |
| Government apps | Is it a government app? | No | | 2026-12-04 (not applicable) |
| Financial features | Financial features | My app doesn't provide any financial features | One in-app purchase through Play Billing is not a financial feature. | 2026-12-04: none |
| Health | Health features | My app does not have any health features | | 2026-12-04 (not applicable) |
| Trader status | Does trader status apply to this app? | Yes | The account is a Trader (Decisions table). Terms of Service: none. | 2026-12-04 |
| News | Is it a news app? | No | | Not shown as a separate item on 2026-12-04 |
| Account deletion | (shown only for apps with accounts) | Not applicable: no accounts | LAUNCH.md §2. | Not shown on 2026-12-04 |
| Countries | Countries/regions | Every country except Japan | LAUNCH.md decision 6 (Japan's seller authorisation). **[VERIFY]** in Play Console whether excluding Japan is enough, before setting production countries. | 2026-12-04 on Closed testing - Alpha; production not set yet |
| Store settings | App or game; category | Game; Action | The owner's pick, 2026-12-03 (#141, `store/listing.md`). Tags picked from Play's list. | 2026-12-04 |
| Store settings | Contact email | `byrdman.support@gmail.com` | LAUNCH.md decision 17. Public. | 2026-12-04 |
| Store settings | Website | `https://jaypetez.github.io/work/byrdman/` | #142. | 2026-12-04 |
| Store settings | Phone | Leave blank | Optional for the listing; trader details are separate (Privacy, above). | 2026-12-04: blank |
| Store settings | External marketing (Google may promote the app outside Play) | On | The owner's choice; nothing in it collects data from players. | 2026-12-04: on |
| Store listing | Title, short and full description | Exactly as `store/listing.md` | The owner approved #141 by entering it. | 2026-12-04 |
| Store listing | Graphics | Icon, feature graphic, 7 screenshots each for phone, 7" and 10" tablets | `store/graphics/`, `store/screenshots/`. | 2026-12-04 |
| Store listing | AI asset declaration | Don't label | | 2026-12-04 |

Before submitting, run `/kids-compliance` on the final answers (#142's Kids compliance note):
the target audience, Teacher Approved, Data safety and the privacy policy must agree with each
other and with the build.

### App access instructions

Sign in details > Add instructions: name "Full Flight purchase", no username or password. Play
**required** the "provide full access... including paid content" box to be ticked, and a reviewer
can only reach the paid worlds by buying, so the "other information" box carries a **Play promo
code** for `full_flight`. That box is limited to **500 characters**, so the long text below no
longer fits as it is: the owner entered a shorter version that says how to reach the Full Flight
screen and how to redeem the code. **That entered text is not in the repo yet:** next session,
record it here with `<PROMO-CODE>` in place of the code, plus the promotion's end date and how
many unused codes are left (none of those is secret; the codes are). **[VERIFY]** on a release
build that the labels and paths it names (PLAY, the ASK A GROWN-UP cards, the grown-up check's OK,
BUY FOR, Settings > DATA > RESTORE PURCHASE) still match. **#32 changed the path** (owner step
before the next review: update the entered text): the grown-up check now comes **before** the Full
Flight screen, BUY FOR then opens Google Play's sheet directly, nothing opens the Full Flight
screen after the World 2 boss by itself (its glimpse has an ASK A GROWN-UP button), and RESTORE
PURCHASE asks the check first.

- Codes: 5 single-use promo codes, made 2026-12-04 in the promotion "Play review access"
  in Play Console. The owner keeps the CSV. **Never commit a code, or paste one
  into an issue, PR or chat.**
- **Every later review needs an unused code** in that box: before each submission, swap in a fresh
  code from the CSV, and make a new promotion when they run out.

The original long text, for reference (trim it to 500 characters with the code if it is ever
rewritten; it predates the promo code, so drop its "No test account is provided" line):

```text
No account or login is needed. Worlds 1 and 2, the first stage of World 3 (and Training, Endless and the daily challenge) are free to play. The rest of World 3, Worlds 4 to 10, the ending and remix need the one-time in-app purchase "Full Flight" (product id full_flight).

To reach the purchase: on the title screen tap PLAY. On the world map, go to World 3 and tap a stage card marked ASK A GROWN-UP (3-2 or later; 3-1 is free) (the same check opens from the REMIX button on the title screen once World 1 is finished, from Settings > DATA, and from the ASK A GROWN-UP button on the short look at World 3 after the World 2 boss stage, 2-5). A grown-up check appears: type the answer to a two-digit sum or a times-table question on the number pad, then tap OK. The Full Flight screen opens: tap BUY FOR (the price). Google Play's purchase sheet opens.

No test account is provided. After buying, the Full Flight locks are gone, but the worlds still open in order: finish the World 2 boss stage (2-5) to open World 3, and each world's boss opens the next. Settings > DATA > RESTORE PURCHASE (after the grown-up check) finds the purchase again after a reinstall.
```

## Closed test (#144)

A personal account must run a closed test with **at least 12 testers opted in for 14 days in a
row** before it can apply for production ([Personal account testing requirement](#personal-account-testing-requirement)).
The owner's plan (#144, LAUNCH.md decision 14): 12–15 family and friends, plus adult testers from
Reddit tester-swap communities since 2026-12-05 ([Google Group and Reddit](#google-group-and-reddit-2026-12-05)), on the finished 1.0.0
build, after every other must-fix and polish issue in the milestone is closed (except #147, which
needs this upload's pre-launch report). Steps in Play Console: `/play-console` closed-test.

**State (2026-12-04):** the track "Closed testing - Alpha" has all countries except Japan, the
email list `byrdman-closed-testers` (fewer than 12 testers so far; addresses stay in Play Console)
and release 1000000 (1.0.0), added from the library, sent for review. The 14 days haven't started.

### Google Group and Reddit (2026-12-05)

To reach 12 testers, the owner is also recruiting adult strangers on Reddit's tester-swap
subreddits, through a Google Group that anyone can join, so no one has to send their email address.

- **Group:** `byrdman-testers@googlegroups.com` (https://groups.google.com/g/byrdman-testers),
  owned by the Play Console account. Settings: anyone on the web can find it; anyone can join;
  conversations, posting and the member list are **Group managers only**, so testers can't see
  each other's addresses. A signed-out visitor sees "You don't have permission"; a signed-in
  Google account sees **Join group**.
- **Play Console:** Closed testing - Alpha → Testers → Google Groups → the address above, with the
  email list `byrdman-closed-testers` kept ticked. Given to the owner on 2026-12-05;
  **not confirmed done yet**. After it, check that the Testers tab's opt-in link is
  `https://play.google.com/apps/testing/com.jaypetez.byrdman`.
- **Post and replies:** `store/reddit-testers.md`. Image: `store/graphics/feature-1024x500.png`.
- **When to post:** only after the group is on the track (above) and the release is approved: the
  opt-in link works only once the app is Published (support.google.com/googleplay/android-developer/answer/9845334,
  read 2026-12-05). Post the "Joined and installed" reply only after really joining and installing.
- **Adults only:** the post and the reply say testers must be 18 or over (Reddit allows 13+). If a
  member says or appears to be under 18, remove them from the group the same day. Contact stays in
  public comments (no DMs); feedback goes to the [Feedback form](#feedback-form).
- **Ratings:** swaps are for closed testing only. Never ask for or trade a public rating or review
  (Ratings, Reviews and Installs policy, answer/9898684). Reciprocal testing of other people's apps
  is better done on a separate Google account and device, so the Play Console account isn't exposed.
- **Purchases:** Reddit testers are not licence testers, so buying Full Flight would charge them
  real money. The post and the reply say what's free, that the rest charges real money even in the
  test, and that nothing needs buying. The
  [Invite message](#invite-message) below ("costs nothing for testers") is only true for
  family and friends added under License testing: don't send it to Reddit testers.
- **Feedback form:** the [Feedback form](#feedback-form) asks for no sign-in and nothing about
  children, and the post says adults only, so it is safe to link in the post once it exists.
- **Retire the group:** see the Plan's last row. The group holds strangers' Google account
  addresses; it doesn't outlive the closed test.

### Plan

| When | What | Who |
|---|---|---|
| Before day 1 | Gather 15 adult testers (aim above 12, so a dropout doesn't end the run): family and friends, plus Reddit testers through the Google Group (above). Put family and friends' Google accounts in a Play Console email list (`byrdman-closed-testers`), never in the repo or a chat. Add those accounts (not the Reddit testers) under License testing (account level > Play apps settings > Monetization settings) so they can buy Full Flight without being charged. | Owner |
| Before day 1 | Make the feedback form (below) and put its link in the invite. | Owner |
| Day 0 | The 1.0.0 AAB is live on the closed track ([The first 1.0.0 upload](#the-first-100-upload-one-time-143)). Send the invite. | Owner |
| Day 1 | The day the 12th tester opts in. Write the date in the tracker. | Owner |
| Days 1–14 | Testers play a few times a week. Check the tester count in Play Console every few days; nudge anyone who hasn't installed. A fixed build can go to the same track (UPLOAD + 1). | Owner |
| Day 7 | A short reminder: "halfway, please stay opted in, and the form is here". | Owner |
| Day 14 + | 12+ testers still opted in for the last 14 days: triage the feedback (bugs filed as issues, launch blockers fixed), then apply for production (`/play-console` production). | Owner, then Claude for the fixes |
| Production access granted | Remove the Google Group `byrdman-testers` from the closed track, then delete the group (or remove all its members). Record the date in Walkthrough progress. | Owner |

Leaving the test resets that tester's 14 days. Whether a new build resets the clock is
[VERIFY] with Play Console support (`walkthroughs/02-closed-test.md` step 9).

### Invite message

Send it by text or email from your own account. Fill in the two links.

```text
Hi! I've made a little Android game called Byrdman, and before it goes on Google Play I need a few people to test it for two weeks. Would you help?

1. Open this link on your Android phone or tablet, signed in to the Google account you gave me, and tap "Become a tester": <opt-in link>
2. Install Byrdman from Google Play (the same link has a button for it).
3. Play it a few times over the next two weeks. Please stay signed up for the full 14 days: Google counts every day.
4. Tell me what you think with this short form (no sign-in, about 2 minutes): <form link>

The game is free to try, and the paid part (Worlds 3 to 10, past World 3's first stage) costs nothing for testers: Google Play shows it as a test purchase and doesn't charge you. If your kids play, they play on your phone, and you fill in the form. Please don't put their names or ages in it.

Thank you!
```

### Feedback form

A form with **no sign-in** and **email collection off** (in Google Forms: Settings > Responses >
Collect email addresses: Do not collect, and "Limit to 1 response" off, because it needs a sign-in).
The testers should be adults (the Reddit post says 18+, but nobody checks), so ask nothing about
children (no names, ages or photos), and put "Please don't include your name, email or personal
details" at the top. Six questions:

1. What phone or tablet did you play on? (short answer)
2. What was the most fun part? (paragraph)
3. Was anything confusing, or hard to read? (paragraph)
4. Did the game crash, freeze or get stuck anywhere? Where? (paragraph)
5. Would you pay $4.99 for the full game (Worlds 3 to 10, past World 3's free first stage)? (Yes / Maybe / No)
6. Anything else? (paragraph, optional)

Record the form's link here (it is not personal data): `<form link>`.

### Tracker

Kept in the owner's private notes, not here: this repo is public. No tester names, emails or
phone numbers in the repo.

| Tester | Opted in | Installed | Feedback sent |
|---|---|---|---|
| | | | |

| Closed test started (day 1) | Day 14 completes | Testers opted in on day 14 | Applied for production | Google's answer |
|---|---|---|---|---|
| | | | | |

### Applying for production

When the 14 days are done, Play's form asks about the test: how testers were found, what they
found, and what changed. Answer from the feedback form and the issues filed from it. A draft:
"<N> testers, family and friends plus developers from Reddit tester-swap communities (through a
Google Group), tested 1.0.0 for 14 days on phones and tablets. They reported
<findings>. We fixed <issues> in <version>." `/play-console` production walks through it.

## iOS and TestFlight (#34)

The iOS app (epic #25, decisions 6 and 10) goes to TestFlight from the `testflight` workflow
(`.github/workflows/testflight.yml`). It runs on a GitHub-hosted Mac on every push to main that touches
`iosApp/`, `engine/`, `core/` or the game's assets, and when started by hand (Actions, testflight,
Run workflow, on main). It archives a Release build for a device (unsigned), then exports it for the App
Store, signed by Xcode's **cloud-managed distribution signing** through an App Store Connect API key,
and uploads it to App Store Connect. Nothing is signed for development, so no device has to be
registered and no certificate or private key is kept on the runner or in a secret beyond the API key.

Until the four secrets below exist, the workflow stops at its first step with a notice ("No TestFlight
upload") and stays green. Each pull request's `ci` run (job `ios-app`) archives the same build unsigned,
so a broken archive shows up before it reaches main.

### Owner steps, one at a time

- [ ] **Enrol** in the Apple Developer Program ($99/yr) as an individual, the same as the Play
  account. Note the **Team ID** (Membership details).
- [ ] **Register the bundle ID** `com.jaypetez.byrdman` (Certificates, Identifiers & Profiles,
  Identifiers, App IDs; explicit, the same id as Android). Then create the **app record** in App Store
  Connect (Apps, +, New App: iOS, that bundle ID, name "Byrdman", SKU of your choosing).
- [ ] **Set the rules of the `testflight` environment** in GitHub (repo Settings, Environments). The
  workflow's first run on main (when #34's PR merged) made the environment by itself, with **no
  rules**: open `testflight`, or create it (New environment, name `testflight`) if it is missing.
  - Deployment branches and tags: **Selected branches**, add `main` only.
  - Required reviewers: **the owner**. Each upload then waits for your approval (Actions shows
    "Review deployments").
  - Save both rules **before** adding any secret: a secret added to an environment with no rules is
    open to any branch's run of the workflow.
- [ ] **Create an App Store Connect API key** (Users and Access, Integrations, App Store Connect API,
  Team Keys, +), role **Admin**. Admin, not App Manager: cloud-managed distribution signing with an
  API key needs it (developers report App Manager keys failing with "Cloud signing permission error",
  and a key can't be given the cloud-certificate access a user can). Admin is a powerful key, which
  is why it lives only in the protected environment. Download the `.p8` (Apple lets you download it
  once). Add four **environment secrets** to `testflight` (not repository secrets), with exactly these names:

  | Secret | Value |
  |---|---|
  | `APP_STORE_CONNECT_API_KEY_ID` | the key's Key ID |
  | `APP_STORE_CONNECT_API_ISSUER_ID` | the Issuer ID shown above the keys list |
  | `APP_STORE_CONNECT_API_KEY_P8` | the whole text of the `.p8` file, from `-----BEGIN PRIVATE KEY-----` to `-----END PRIVATE KEY-----` |
  | `APPLE_TEAM_ID` | the Team ID from the first step |

  The key goes **only** there: never in the repo, an issue, a PR, a chat or a log. Delete the
  downloaded `.p8` once it is stored (or keep it only in your password manager). If it leaks, revoke
  the key in App Store Connect first, then make a new one.
- [ ] **Create an internal TestFlight group** (the app, TestFlight, Internal Testing, +), add your
  Apple ID, and install **TestFlight** on the iPhone.
- [ ] **Run it**: Actions, testflight, Run workflow (branch main), approve the deployment. When the run
  is green, App Store Connect processes the build (minutes); add it to the internal group if it isn't
  added by itself, and install it from TestFlight.
- [ ] Play a stage on the iPhone, and record the device frame times in #34.

If the export step fails with "Cloud signing permission error", check the key's role is **Admin**.
If it isn't, make a new Admin key, replace `APP_STORE_CONNECT_API_KEY_ID` and
`APP_STORE_CONNECT_API_KEY_P8`, and revoke the old key.

**One upload at a time.** A run waiting for your approval holds the workflow's queue: a newer push or
manual run waits behind it (one waiting run at most; the newest replaces any other), and approving the
older run uploads the older commit first. To upload only the newest main, **reject** the older run's
deployment ("Review deployments", Reject); the newest then starts and asks for approval.

### Build numbers

- The marketing version (`CFBundleShortVersionString`) is `MARKETING_VERSION` in
  `iosApp/project.yml` (1.0 today). Raise it there for a new App Store version.
- The build number (`CFBundleVersion`) of an upload is **100 + the workflow's run number**, set by
  `iosApp/scripts/archive.sh`. Run numbers only go up, so builds do too. Every other build (local,
  simulator, CI tests) stays at project.yml's `1`.
- A **re-run** of the same run makes the same build number, which App Store Connect refuses: start
  a new run (Run workflow) instead.

### Why a fork can't upload

- The workflow's only triggers are a push to `main` and a manual run; never `pull_request` or
  `pull_request_target`. A fork's PR runs `ci` with a read-only token and no secrets, and never this
  workflow. The job also skips itself on any branch but main.
- The secrets live only in the `testflight` environment, which accepts `main` only and waits for the
  owner's approval.
- `iosApp/scripts/test-testflight-workflow.sh` (in `ci`'s `build-test` job) fails if the triggers,
  the main-only guard, the environment, the GitHub-hosted runner, the read-only token, the key's
  handling (written owner-only, deleted at the end, never echoed, no `set -x`), distribution-only
  signing or the commit-SHA pin of every third-party action change.

## App Store (iOS, #38)

The iPhone and iPad app is published through App Store Connect, not here; its decisions are epic
#25's table and [`research/IOS.md`](research/IOS.md) §5. Nothing has been entered in App Store
Connect yet.

- **Listing text, age rating answers and App Privacy answers:** the draft for the owner's review is
  [`research/APP-STORE-LISTING.md`](research/APP-STORE-LISTING.md) (2026-12-23): the name kept as on
  Play, the subtitle, promotional text, description, keywords, URLs, Games with Made for Kids 9-11,
  the questionnaire (expected 9+) and "Data Not Collected", each with its evidence and the list of
  what the owner still decides.
- Before submitting: the privacy policy needs its iOS paragraph, and the support URL must show the
  support email (both noted in that file); then `/kids-compliance` on the final text and answers.

### External TestFlight test: the tester guide (#38)

**Adults only, and you must check.** Apple's developer agreement (section 7.4): "if Your Application is
primarily intended for children, You must verify that Your Beta Testers are of the age of majority in their
jurisdiction." Byrdman is planned as Made for Kids, so treat that as applying. TestFlight's own terms bar
under-13s. Whether a written "I'm an adult" is enough to verify is a question for counsel (#8).

Before the first external build (it goes through Apple's beta review):

- [ ] The internal build works.
- [ ] The privacy policy's iOS paragraph is live, with its TestFlight part
  (`docs/research/APP-STORE-LISTING.md`, "The privacy policy's iOS paragraph"). Apple points testers to it.
- [ ] Each tester has told you in writing that they are an adult. **At least one has a real iPad** (epic #25,
  decision 17). Keep names, emails and replies in App Store Connect and your private notes, never here.
- [ ] Invite them by email. Anyone can pass on a public link, and whoever joins by one shows as anonymous, so
  you can't check them. If you must use one, set its tester limit to the number you checked and disable it
  when they have joined.

Send this from your own account, before the invitation:

```text
Hi! Would you help me test Byrdman, a little running and jumping game, on your iPhone or iPad before it goes on the App Store? It needs iOS 26 or iPadOS 26.

This test is for adults only (18, or the age of majority where you live). Apple doesn't allow children under 13 to use TestFlight, so please don't let children play the test version, and don't pass the invitation on. If you'd like to help, reply to say that you're an adult and which device you have.

When the invitation arrives:

1. Install Apple's free TestFlight app from the App Store.
2. Open the invitation on the same device and tap Accept, then Install.
3. Play a few stages. Please try:
   - Training and World 1, and anything else you like.
   - On an iPad: turn it upright and back in the middle of a run. If your iPad has windows turned on, make the game's window smaller and larger, then open the world map or the shop and check that BACK at the top left still works.
   - A game controller or a keyboard, if you have one.
   - Lock the screen in the middle of a run, then come back.
4. Worlds 3 to 10 are a purchase (the first stage of World 3 is free). In TestFlight purchases are free: Apple doesn't charge you, and the purchase doesn't carry over to the App Store version. If you try it, please also delete the game (this erases your stars and coins) and install it again. The worlds should open by themselves. If they don't, go to SETTINGS, DATA, RESTORE PURCHASE.
5. To tell me about a problem, take a screenshot in the game, tap it, then tap Share Beta Feedback. Please keep names, faces and anything about a child out of it.

What is shared: while you test, Apple automatically collects crash logs and how often you use the game, with your device model and iOS version, and shares them with me. You can't turn that off, but you can stop by deleting the game. Feedback also sends your screenshot, your comment and details such as your carrier, time zone and battery level. More: https://www.apple.com/legal/privacy/data/en/test-flight/

A test build stops working after 90 days. Thank you!
```

- Sources, read 2026-12-27: the developer agreement
  (https://developer.apple.com/support/terms/apple-developer-program-license-agreement/), TestFlight's terms
  (https://www.apple.com/legal/internet-services/itunes/testflight/sren/terms.html) and data page (linked in the
  message), public links
  (https://developer.apple.com/help/app-store-connect/test-a-beta-version/invite-external-testers/), and
  https://testflight.apple.com/ for the 90 days and free purchases ("any in-app purchases made during testing
  will not carry over to App Store versions"). #38 first said external testers can't try the purchase; they can.
- File what they find as issues **in your own words**, with the device model and iOS version. Never attach a
  tester's screenshot, crash file or comment, or name them: issues are public. On #38, record that one iPad and
  one iPhone tester played, that the iPad window was resized, and how smooth it was. The iPad result also
  answers #157.
