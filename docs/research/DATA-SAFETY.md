# Data safety: what the release build sends off the device

Research for [#118](https://github.com/jaypetez/byrdman/issues/118) and
[#123](https://github.com/jaypetez/byrdman/issues/123). Not legal advice.

## Decision (owner, 2026-12-04): "No" to collecting or sharing required data

The owner answered the Data safety form's first question, "Does your app collect or share any of
the required user data types?", with **No** on 2026-12-04 in Play Console, and turned on the
Families commitment badge. This **overrides the 2026-12-01 answer below** (Diagnostics declared).

- **Reason:** our own code collects and sends nothing (`NoNetworkTest`; the release permissions
  and SDKs are pinned by `:androidApp:checkReleasePermissions`; the release merged manifest has only
  INTERNET, ACCESS_NETWORK_STATE, VIBRATE and BILLING). The only upload is the Play Billing
  Library's own diagnostics, sent to Google (Findings, below). The owner chose to treat that as
  Google's, not data the app collects.
- **Accepted risk:** Google's own help text counts data sent by SDKs in the app as the app's
  ("You must reflect data collection or sharing carried out by such third-party code", Findings
  below), so this answer contradicts that reading. The owner accepted that risk on 2026-12-04.
  The upload still carries device and network details (device model, build, locale, country,
  carrier, network type, and the IP address it is sent from; see "Checks made for #123" below);
  #127 hasn't captured a real one yet.
- **What it rests on:** a judgment call, not a confirmed exemption. The Findings below say the
  payment-service exemption doesn't clearly cover the diagnostics, and Google uses them for its own
  library. The 2026-12-01 plan was to answer No only once Google confirmed it; the owner decided
  not to wait.
- **Revisit if Google answers #118** (if it says the diagnostics must be declared, switch back to
  the 2026-12-01 answer), or when any of these happens: #127 shows the upload holds an identifier;
  counsel answers #128; Play review or the pre-launch report flags the answer; the Play Billing
  Library or datatransport changes version (the Billing 9 migration included); or a batch adds a
  permission, SDK or network call. If none has happened, re-check it **before applying for
  production access** at the latest.
- **2026-12-10, R3 (#29):** `org.jetbrains.kotlinx:kotlinx-datetime` 0.8.0 joined the release SDK pin. Checked:
  a pure date library (its `-jvm` jar holds only `kotlinx.datetime` classes), no network, no
  permissions (the release merged manifest is unchanged), no data collected or sent. The answer stays No.

## Decision (owner, 2026-12-01, on #118; Data safety answer superseded 2026-12-04)

- **Drop the obfuscated account id** from Play purchases (#123, this PR). It was optional in the
  API, our licence-key signature check didn't use it, and the app never read it back. It was a
  random per-install id kept out of backups, so it couldn't link devices and had little
  anti-fraud value. But every purchase still sent a persistent identifier off a child's device,
  and no Data safety exemption clearly covered it.
- **Data safety form, until Google answers** (replaced by "No" on 2026-12-04, above):
  - App info and performance → **Diagnostics**: collected (by the Google Play Billing Library),
    not shared, required. Purposes: Analytics and App functionality. Encrypted in transit: Yes.
    Processed ephemerally: No (owner-confirmed 2026-12-01). No deletion mechanism, because we
    hold nothing.
  - Every other data type: not collected.
  - If Google confirms that Billing's diagnostics are exempt, switch to "No data collected".
- **Ask Google:** the owner sends the support message on #118 (the wider version, which also
  asks whether the upload is "sharing" and what it contains; Play Console → Help → Contact
  support).
- **Follow-ups:** [#127](https://github.com/jaypetez/byrdman/issues/127) captures a real upload
  from a release-signed build; [#128](https://github.com/jaypetez/byrdman/issues/128) takes the
  COPPA questions to the owner's own legal review (decided 2026-12-01).

The form answers are in `PUBLISHING.md` ("Before the store listing") and the `/play-console`
data-safety walkthrough.

## Findings (privacy-reviewer on #118, build `origin/main` ae00309)

Our own code sends nothing over the network. The release build sends two things off the device:

1. **A per-install obfuscated account id with each purchase** (`PlayStore.kt:129`,
   `BillingFlowParams.Builder.setObfuscatedAccountId`): a SHA-256 of a random UUID made once per
   install, kept in `full_flight.xml` (excluded from backup) and never read back. **Removed by
   #123.**
2. **Play Billing Library diagnostics**, sent on every billing connection through Google's
   datatransport/CCT (`transport-backend-cct:3.1.8` under `billing:8.3.0`). The PBL 6.0.0 release
   notes [2] say the library "includes additional logging, which provides insight into API usage
   (such as success and failure) and service connection issues. This information will be used to
   improve the performance of the Play Billing Library and provide better support for errors."
   (quote confirmed live by legal-reviewer, 2026-12-01). **Still sent.** Declared as Diagnostics from 2026-12-01 until 2026-12-04, when the owner
   answered "No" instead (Decision, above).
   The second sentence is what both open questions turn on: whether the upload is "sharing" or
   a service-provider transfer (Google uses it for its own library), and whether it fits COPPA's
   "support for the internal operations" (#128).

Neither is clearly covered by the Data safety help page's payment-service exemption [1]. It
requires that the service "collects this information directly from the user" and that "your app
never accesses this information". SDK traffic counts as the app's own: "You must reflect data
collection or sharing carried out by such third-party code."

## Checks made for #123 (2026-12-01)

- **The upload is HTTPS.** Billing builds its logger with `CCTDestination.INSTANCE`
  (`com.android.billingclient.api.zzdn`, `billing-8.3.0` classes, read with `javap`). That
  destination's default endpoint, decoded from `CCTDestination`'s static initializer
  (`StringMerger.mergeStrings`), is `https://firebaselogging.googleapis.com/v0cc/log/batch?format=json_proto3`;
  the legacy one is `https://firebaselogging-pa.googleapis.com/v1/firelog/legacy/batchlog`. Both
  are `https`. The app's `targetSdk` is 36, so cleartext traffic is off by default too.
- **Permissions in the release build.** The manifest-merger report shows `INTERNET` and
  `ACCESS_NETWORK_STATE` added by `com.google.android.datatransport:transport-backend-cct:3.1.8`
  (`ACCESS_NETWORK_STATE` also by `transport-runtime:3.1.8`), and `com.android.vending.BILLING`
  by `billing:8.3.0`. Our own manifest asks only for `VIBRATE`. Billing is an `implementation`
  dependency of every build type, so release has the same four. `:androidApp:checkReleasePermissions` (#124)
  pins this set on every CI run, and the exact versions the answer was read from: `billing:8.3.0`,
  `transport-backend-cct:3.1.8`, `transport-runtime:3.1.8` and `transport-api:3.0.0`.
- **Other identifier sends (the bug class).** A grep of `androidApp/src/main`, `androidApp/src/release` and
  `core/src/commonMain` for `ANDROID_ID`, `Settings.Secure`, `randomUUID`, advertising id,
  `getDeviceId`, `Build.SERIAL`, `setObfuscated*`, `java.net`, `HttpURLConnection`, sockets,
  OkHttp/Retrofit, `WebView`, install referrer, Firebase installations, Wi-Fi/Bluetooth/telephony
  and `AccountManager` finds nothing after this change. The only ids that still go to Play are
  Play's own purchase tokens, sent back to Play to acknowledge a purchase. That grep was one-time;
  the standing evidence is `NoNetworkTest` (`androidApp/src/test/.../NoNetworkTest.kt`, #266), which runs
  in every CI build and fails on any network, identifier, reflection or link-out API in those
  sources, and on any web address in the shipped resources or build scripts, outside its
  line-by-line allowlist (the gated privacy-policy link, and the animator scale read for Remove
  animations).
- **What datatransport attaches [VERIFY].** Read from the `transport-backend-cct-3.1.8` class
  signatures with `javap` (2026-12-01), not from captured traffic. Each upload's
  `AndroidClientInfo` has setters for: model, manufacturer, build fingerprint, locale, country,
  MCC/MNC, hardware, device, product, OS build, SDK version and application build. Each event
  carries a network type and mobile subtype (`net-type`, `mobile-subtype`), timestamps, a
  time-zone offset, and Billing's own event payload (`setSourceExtension`, opaque bytes we
  can't read from the classes). None of these setters is a per-device, per-install or per-user
  id. Country and MCC/MNC are coarse (country and carrier), so "Approximate location" and
  "Device or other IDs" stay unselected; the upload also exposes the device's IP address to
  Google, as any connection does. The real payload, and whether Billing's event payload holds
  an id or purchase details, is not captured yet: #127 does that.
- **Why Purchase history isn't declared [VERIFY, pending question 4 on #118].** The
  payment-service exemption does not cover this: its first condition, "Your app never accesses
  this information", fails, because the app reads the `Purchase` objects Play returns. The
  conclusion rests instead on the help page's on-device rule: data processed only on the device
  is not "collected" (help page answer/10787469, read 2026-11-28). The app uses `Purchase`
  objects only on the device (to grant Full Flight and the Supporter Pack and check their
  signatures). The only purchase datum that leaves the device is the purchase token, sent back
  to the Play service that issued it to acknowledge the purchase. Question 4 on #118 asks
  Google to confirm this; question 3 (what the diagnostics upload contains) does not settle
  it.
- **The stale key.** Builds before #123 wrote `installId` to `full_flight.xml`. `FullFlight`
  now deletes it when it starts (each launch), so no stored identifier is left behind.

## Sources

1. Google Play Console Help, "Provide information for Google Play's Data safety section":
   https://support.google.com/googleplay/android-developer/answer/10787469 (quoted by the
   privacy-reviewer on #118, 2026-12-01).
2. Android Developers, Play Billing Library release notes, 6.0.0:
   https://developer.android.com/google/play/billing/release-notes
3. Android Developers, `BillingFlowParams.Builder.setObfuscatedAccountId` (optional):
   https://developer.android.com/reference/com/android/billingclient/api/BillingFlowParams.Builder
4. `com.google.android.datatransport:transport-backend-cct:3.1.8`, classes
   `com.google.android.datatransport.cct.internal.{AndroidClientInfo,NetworkConnectionInfo,LogEvent}$Builder`,
   read with `javap` from the Gradle cache AAR (2026-12-01).
5. In the repo: `androidApp/src/main/kotlin/com/jaypetez/byrdman/billing/PlayStore.kt`,
   `billing/FullFlight.kt`, `androidApp/build/outputs/logs/manifest-merger-debug-report.txt` (after a
   build), and the `billing-8.3.0` and `transport-backend-cct-3.1.8` AARs in the Gradle cache.
