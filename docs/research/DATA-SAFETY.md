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
  private #127 hadn't captured a real one yet (captured 2026-12-14, #7: see "Captured upload").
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
- **2026-12-14, #7 (was #127): the revisit trigger "the upload holds an identifier" has fired.**
  A capture from a release-signed build shows every Billing event carries
  `billingClientSessionId`, a random 64-bit number made once per `BillingClient` (so once per app
  launch) and never stored. It is a per-session id, not a per-install, per-device or per-user
  one, and no purchase details were seen on the paths captured ("Captured upload", below). The
  code (not the capture) shows a second random id: `billingClientTransactionId`, made fresh by
  every `launchBillingFlow` call, sent to the Play Store in the buy-intent bundle and logged in
  field 1.6 of that flow's events. The Play answer above is unchanged: whether this changes it
  is the owner's call.
- **2026-12-22, #170:** `kotlinx-datetime` 0.8.0 → 0.9.0. Same shape: the `-jvm` POM still depends only on
  `kotlin-stdlib`, no network, no permissions; the new tz-data artifact (`kotlinx-datetime-zoneinfo`) is not
  used. The answer stays No.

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
  an id or purchase details, is not captured yet: #127 does that. **Superseded 2026-12-14 by
  "Captured upload" below:** datatransport adds no id, but Billing's own payload carries a
  per-session id.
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

## Captured upload (#7, was private #127; 2026-12-14)

What Play Billing's datatransport store held, read from a real release build, field by field.
**Re-run this whenever `billing` or any `com.google.android.datatransport` artifact changes
version** (`:androidApp:checkReleasePermissions` pins the versions, so a bump fails CI first).

### Versions

From `./gradlew :androidApp:dependencies --configuration releaseRuntimeClasspath` at `origin/main`
54a2a2b: `com.android.billingclient:billing:8.3.0`,
`com.google.android.datatransport:transport-api:3.0.0`, `transport-backend-cct:3.1.8` and
`transport-runtime:3.1.8`. App `versionName` 1.0.1, `versionCode` 1000100.

### Method

- **Build:** `:androidApp:assembleRelease` with all four `BYRDMAN_UPLOAD_*` overridden by a
  throwaway keystore in a scratch folder, and `-PBYRDMAN_RELEASE_SMOKE=true`
  (`/android-verify` section 5). `apksigner verify --print-certs` showed `CN=throwaway` before
  anything was installed. Neither the keystore nor the APK is in the repo.
- **Capture 1: `emulator-5556` (`byrdman_test2`, aosp_atd API 34, `adb root`, no Play Store).**
  The plain release APK (not debuggable). Airplane mode on, so the queue couldn't upload; the
  `TRuntime.*` log tags set to VERBOSE. Launched twice (a force-stop between), then the store
  `databases/com.google.android.datatransport.events` was copied out as root.
- **Capture 2: `emulator-5570` (`byrdman_render`, Google Play image API 36, Play Store 54.9.11,
  no root; Play's billing service answered BILLING_UNAVAILABLE, logged as "In-app billing API
  version 3 is not supported on this device", most likely because no Google account is signed
  in).** The same release build with one local-only change, an
  init script setting `release { debuggable = true }`, so that `run-as` can read the store
  without root. Same key, same release source set (so `PlayStore`, not the fake store). Only the
  app's own network was blocked (`cmd connectivity set-package-networking-enabled false`), so
  the Play Store stayed online. Driven with `adb input`: title, Settings > GAME > MORE WORLDS,
  the grown-up check, the Full Flight paywall, its disabled buy button, then RESTORE.
- **Decoding:** each `events.payload` (`payload_encoding` `proto`, all inline) was parsed as a
  generic protobuf (field numbers, varints, strings). Field meanings come from the
  `billing-8.3.0` classes read with `javap`: `BillingClientImpl`'s constructor fills the
  client-info message (`zzjr`), and `zzkh` is the top-level event with a oneof body.
- **The upload itself:** with networking back on, both emulators logged
  `TRuntime.CctTransportBackend: Making request to: https://firebaselogging.googleapis.com/v0cc/log/batch?format=json_proto3`
  then `Status Code: 200`, and the store was empty afterwards. The request body was not
  intercepted (HTTPS; release builds trust only system CAs). It is built from these same stored
  rows, plus the request fields listed under "Per request" below.

### Results

Capture 1: 24 events over two launches. Capture 2: 28 events (launch, paywall, buy tap, restore).
All have the transport name `PLAY_BILLING_LIBRARY` (it becomes the request's log source), go to
the backend `cct` at priority DEFAULT, and have `code` empty. `log_event_dropped` was empty.
`transport_contexts.extras` is base64 for `1$https://firebaselogging.googleapis.com/v0cc/log/batch?format=json_proto3\`:
the default CCT destination with an **empty API key** (so no `X-Goog-Api-Key` header).

**Per event, datatransport's metadata** (`event_metadata`; the CCT backend's `decorate()` adds
it when the event is stored, and sends it as `AndroidClientInfo` and `NetworkConnectionInfo`):

| Name | ATD value | Play image value | What it is |
|---|---|---|---|
| `sdk-version` | 34 | 36 | Android API level |
| `model` | Android SDK built for x86_64 | sdk_gphone64_x86_64 | `Build.MODEL` |
| `manufacturer` | unknown | Google | `Build.MANUFACTURER` |
| `hardware` | ranchu | ranchu | `Build.HARDWARE` |
| `device` | emulator64_x86_64 | emu64xa | `Build.DEVICE` |
| `product` | sdk_slim_x86_64 | sdk_gphone64_x86_64 | `Build.PRODUCT` |
| `os-uild` (sic) | UE1A.230829.036.A1 | BP22.250325.006 | `Build.ID` |
| `fingerprint` | the image's build fingerprint | same | `Build.FINGERPRINT` (one per OS build, shared by every phone on that build) |
| `locale` | en | en | language |
| `country` | US | US | the locale's country |
| `mcc_mnc` | 310260 | 310260 | the SIM operator (country + carrier codes) |
| `application_build` | 1000100 | 1000100 | our `versionCode` |
| `tz-offset` | -28800 | -28800 | time-zone offset in seconds |
| `net-type` | -1 (none) | 0 (mobile) or 1 (Wi-Fi) | network type |
| `mobile-subtype` | 0 | 0 or 100 | mobile network subtype |

Plus the event's `timestamp_ms` (wall clock) and `uptime_ms` (time since the phone booted).

**Per event, Billing's own payload** (the opaque `source_extension` bytes; message `zzkh`):

| Field | Seen | What it is (from `billing-8.3.0`) |
|---|---|---|
| 1 | always | Client info (`zzjr`), below |
| 2 | always | API failure (`zziw`), below |
| 3, 4, 5, 6, 7, 8 | never | Other oneof bodies: API success (`zzja`), and four more. Not reached here: no call succeeded without a signed-in Play account. |

Client info (field 1). Fields 1.1, 1.2, 1.4 and 1.7 to 1.15 are the same on every event of one
launch; 1.3 changes once a connection succeeds, and 1.6 is set only on purchase-flow events:

| Field | Value seen | Source |
|---|---|---|
| 1.1 | `8.3.0` | Billing library version (constant) |
| 1.2 | `com.jaypetez.byrdman` | `Context.getPackageName()` |
| 1.3 | 0 | highest Play Billing API level supported (`BillingClientImpl.zzm`, which the library's own log calls `mHighestLevelSupportedForInApp`; 0 before a successful connection). Copied into every event (`zzdl` → `zzjp.zzc(I)`). Not personal data. |
| **1.4** | **a random 64-bit number, new every launch** (4747276570291102839, then 17964879702733185119 after a force-stop; 653520239697947855 on the Play image) | **`new java.util.Random().nextLong()` in `BillingClientImpl`'s constructor, field `zzJ`.** Not stored anywhere. The same value also goes to the Play Store over IPC as `billingClientSessionId`. |
| 1.5 | absent | the `billing-ktx` version (we don't use ktx) |
| **1.6** | **absent (code only, not captured)** | **`billingClientTransactionId`, a second random 64-bit number: `launchBillingFlow` starts with `new java.util.Random().nextLong()`, puts it into the buy-intent bundle sent to the Play Store (`putLong("billingClientTransactionId", …)`), and passes it to that flow's log events (`zzdl` → `zzjp.zze(J)` → field 6, a long).** New for every purchase attempt, never stored. Absent here because the capture never reached `launchBillingFlow`. |
| 1.7 | 1 | not traced (the constructor sets one boolean from `BillingClient.Builder`; probably this) |
| 1.8 | 34 / 36 | `Build.VERSION.SDK_INT` |
| 1.9 | 1000100 | our `versionCode` (`PackageInfo.versionCode`) |
| 1.10 | 846465066 | a constant compiled into the library (`ldc2_w 846465066`), the same for every app |
| 1.11 | `Android` / `google` | `Build.BRAND` |
| 1.12 | the model | `Build.MODEL` |
| 1.13 | the manufacturer | `Build.MANUFACTURER` |
| 1.14 | the build fingerprint | `Build.FINGERPRINT` |
| 1.15 | 1973 / 1971 | total RAM in MB (`ActivityManager.MemoryInfo.totalMem / 1048576`) |

API failure (field 2):

| Field | Values seen | What it is |
|---|---|---|
| 2.1 | 5, 6, 8 | which operation failed: 5 with every connection-attempt failure; 6 and 8 only with "Service connection is disconnected." (calls made while disconnected; not mapped to named calls) |
| 2.2.1 | 3, 5, -1 | `BillingResult` response code (BILLING_UNAVAILABLE, DEVELOPER_ERROR, SERVICE_DISCONNECTED) |
| 2.2.2 | `Billing service unavailable on device.`, `Client is already in the process of connecting to billing service.`, `Service connection is disconnected.` | `BillingResult.getDebugMessage()` |
| 2.2.4 | 1, 35, 36, 40 | the library's internal reason code |
| 2.2.5 | never | Play's `ADDITIONAL_LOG_DETAILS` string, from a failed `launchBillingFlow` (code only; see Verdict) |
| 2.2.8 | 0 | an int (Play image only) |
| 2.6.3 | 127 to 5655 | inferred: a duration in ms |
| 2.6.4 | 1 | inferred: reconnection details |
| 2.6.5 | 1, 2, 3 | inferred: the retry attempt number (matches the library's three retries, then "Max retries reached.") |
| 2.6.6 | 0 | not traced (Play image only) |

**Per request** (static, from `CctTransportBackend` 3.1.8, not captured): request time and
uptime, the QoS tier, client type, the log source name, and the headers `User-Agent:
datatransport/3.1.8 android/`, `Content-Type`, `Content-Encoding: gzip`, `Accept-Encoding`. The
IP address the request comes from is visible to Google, as with any connection.

### Verdict

- **Per-session id: yes.** Field 1.4 is `billingClientSessionId`, a random 64-bit number. It is
  new for every `BillingClient` (each app launch), kept only in memory, and sent with every
  Billing event. In the upload it links the events of one session to each other, not one session
  to the next. But the same value also goes to the Play Store over IPC, and the Play Store knows
  the signed-in account, so Google *could* join the upload to an account on its side. The code
  can't show whether it does.
- **Per-purchase-attempt id: yes, from the code (not captured).** Field 1.6 is
  `billingClientTransactionId`, a random 64-bit number made fresh by each `launchBillingFlow`
  call, sent to the Play Store in the buy-intent bundle, and logged with that flow's events. The
  same caveat applies: the Play Store sees it next to the signed-in account.
- **Per-install, per-device or per-user id: none seen.** No Android ID, advertising id, Firebase
  installation id, account, or the old obfuscated account id (#123). Neither datatransport
  3.1.8's store nor its request has a pseudonymous-id field. The build fingerprint and RAM size
  describe the phone model and OS build, not one phone.
- **Purchase details: none seen on the paths captured.** No product id, price, purchase token, order id or purchase
  state is in any captured event. **Not exercised:** a real purchase sheet, a successful
  product query, or a successful purchase query. Play answered BILLING_UNAVAILABLE on both
  emulators (no Play Store on ATD; on the Play image, most likely no signed-in account), so the paywall showed GOOGLE PLAY UNAVAILABLE and never got as
  far as `launchBillingFlow`. What the code says about those paths: in `billing-8.3.0`, the only
  strings any logging message can carry are the client-info strings above, the `BillingResult`
  debug message, an exception's class name and message, truncated
  (`zzcy.zza(Exception)`), and Play's `ADDITIONAL_LOG_DETAILS` string. That last one is read from
  the buy-intent response bundle when `launchBillingFlow` fails, and logged as field 2.2.5
  (`zzcy.zzb(…, String, …)` → `zzjb.zza(String)`), separate from the debug message (2.2.2). Play
  writes it, and nobody has seen what it holds. The other string fields in the logging protos (`zzjo`, `zzke`,
  `zzkc`, `zzkk`) have no setter in this build. The debug message on a real purchase error comes
  from Play, so its text is not ours to check; a capture on a device with a licence-test account
  and the app in a Play test track would settle it.
- **Data safety:** the Play-facing answers above are unchanged. The owner decides whether a
  per-session id (and the per-purchase-attempt id) changes them (the question is open on the issue).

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
6. `billing-8.3.0` classes `com.android.billingclient.api.{BillingClientImpl,zzcy}` and
   `com.google.android.gms.internal.play_billing.{zzkh,zzjr,zzjp,zziw,zzjf,zzjb,zzc}`,
   `com.android.billingclient.api.{zzdl,zzbw}`, and
   `transport-backend-cct-3.1.8`'s `CctTransportBackend`, read with `javap -p -c` (2026-12-14),
   with the two captures in "Captured upload" (#7).
