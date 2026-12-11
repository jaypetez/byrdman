# products · In-app products: Full Flight (Supporter Pack dormant for 1.0)

**Source:** `PUBLISHING.md` → "Full Flight in-app product (batch 35)" and "Supporter Pack in-app
product (batch 36)". The app looks for exactly these ids; ids are **permanent**.

**Prerequisites:** a build with the billing library uploaded to any track (closed-test step 3);
identity and phone verification done.

## Steps

1. **Payments profile (merchant account).** Where: Setup → Payments profile (or the prompt on
   the Monetize page; this path wasn't checked on 2026-12-04's Console: trust the screen). The owner fills it in themselves; never share bank or tax details here.
   You should see: the Monetize section no longer asks for a payments profile.

2. **Create Full Flight.** Where: Monetize with Play → Products → In-app products (one-time
   products) → Create product. If `full_flight` already exists (created at $3.99 before
   2026-12-01), open it instead and update the description and price below.
   Product ID:
   ```
   full_flight
   ```
   Name:
   ```
   Full Flight
   ```
   Description (Worlds 1 and 2 are free since 2026-12-01, #130; seasonal events are free, #155.
   If `full_flight` already exists with "remix and seasonal events", edit it to this):
   ```
   Unlocks the rest of World 3 (its first stage is free), Worlds 4 to 10, the ending and remix. One-time purchase.
   ```

3. **Price Full Flight** (#131). Set the base price on its purchase option and let Play convert
   for other countries:
   ```
   4.99 USD
   ```
   Check the converted price in the US, UK, EEA, Canada and Australia (Japan is excluded at
   launch, #142). It's a one-time (non-consumable) product. The purchase option needs its own
   **purchase option id** (permanent, like the product id):
   ```
   buy
   ```
   Type Buy, backwards compatible. Tax category: `Digital app sales`. Product age rating:
   `All ages`. **Activate** it. You should see: status Active (2026-12-04: converted to 174
   countries). A new product can take hours to reach phones: "GOOGLE PLAY UNAVAILABLE" on the
   Full Flight screen within the first hours is likely that (#287 logs the reason); retest later.

4. **Supporter Pack: not for 1.0** (#132). Don't create `supporter_pack`. If it already exists,
   deactivate it (its purchase option) and **never delete it**: product ids are permanent. The
   app hides its screen and never asks Play for its price (`SupporterPack.ON_SALE = false`).
   You should see: no active `supporter_pack`.

5. **Licence testers.** Where: the **account level** (All apps, not inside Byrdman) → Play apps
   settings → Monetization settings → License testing. Add the testers' Google accounts and the
   owner's (the owner types them there). Licence response:
   ```
   RESPOND_NORMALLY
   ```
   You should see: the list saved.

6. **Licence key (owner's terminal only).** Where: Monetize with Play → Monetization setup →
   Licensing. The owner copies the base64 key straight into `~/.gradle/gradle.properties` as
   ```properties
   BYRDMAN_PLAY_LICENSE_KEY=<paste here, in the file, not in chat>
   ```
   You should see: `grep -c '^BYRDMAN_PLAY_LICENSE_KEY=' ~/.gradle/gradle.properties` prints `1`, and
   the next `/release` build gets past `checkBundleKeys` (it fails if the key is missing, or set
   but not a base64 RSA public key, #262).

7. **Phone check** (PUBLISHING.md step 5): locked worlds (3 and up) show FULL FLIGHT; Worlds 1
   and 2 play; the paywall shows the local price; BUY asks the grown-up question; a test purchase
   unlocks and says thank you; RESTORE (on the paywall and in Settings → Data) finds it after a
   reinstall; Settings has no SUPPORT BYRDMAN row; a refund in Order management clears it after
   three checks at least 12 hours apart (a day or more). The owner reports pass/fail per line.

Record: `full_flight` Active at 4.99 USD (date), `supporter_pack` absent or inactive, licence
testers set, licence key in place (yes/no only).
