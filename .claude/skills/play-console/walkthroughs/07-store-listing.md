# listing · Store listing, privacy policy and app content

**Source:** `PUBLISHING.md` Progress ("Store listing, content rating, privacy policy, 'No ads'
declaration, Families target audience (#57)") and "Privacy: what's public"; `android-game/store/listing.md`
(the text, the shots and the owner's #141 decisions).

**Prerequisites:** `audience`, `rating` and `data-safety` done or in progress; screenshots and a
feature graphic exist (if not, offer a batch to capture them on a leased emulator via the
run-on-emulator skill).

## Steps

1. **Developer name and contact.** Where: Settings → Developer account → Account details. Check
   the public name and the support email. PUBLISHING.md says swap in a brand name and a separate
   support address before launch: ask whether that's done (yes/no).

2. **App name.** Where: Grow users → Store presence → Main store listing. App name (the owner's
   pick on #141, 2026-12-03; name clearance #140 is the owner's):
   ```
   Byrdman: Run and Jump
   ```

3. **Short description** (80 characters max). Paste the `text` fence under "Short description" in
   `android-game/store/listing.md`, exactly.

4. **Full description.** Paste the `text` fence under "Full description" in
   `android-game/store/listing.md`, exactly. It opens with the owner's line "One price. No ads, no
   subscription, nothing else to buy.", says plainly what is free (Training, Worlds 1 and 2,
   World 3's first stage, Endless, the daily, the shop and the seasonal events) and what Full
   Flight opens, and gives no price figure (#141: Google Play shows the price). Enter it only with
   a build that has #277 (3-1 free).

5. **Graphics.** Upload the app icon `android-game/store/graphics/icon-512.png` (512×512) and the
   feature graphic `android-game/store/graphics/feature-1024x500.png` (1024×500). Screenshots are
   in `android-game/store/screenshots/`: the seven `phone/*.png` for phones, `tablet/7in-*.png`
   for 7-inch tablets and `tablet/10in-*.png` for 10-inch tablets, in their number order. No
   captions are typed. You should see: no red "required" markers.

6. **Category and tags.** Where: Store settings. Game, category (the owner's pick on #141, 2026-12-03):
   ```
   Action
   ```
   Tags: pick from Play's list. Contact email `byrdman.support@gmail.com`, website
   `https://jaypetez.github.io/work/byrdman/`, no phone, external marketing on (2026-12-04).

   **AI asset declaration** (on the listing, 2026-12-04): `Don't label`.

7. **Privacy policy URL.** Where: Monitor and improve → Policy and programs → App content →
   Privacy policy (done forms move to the **Actioned** tab). The owner pastes the public URL.

8. **Sign in details** (what Play used to call App access). Where: Monitor and improve → Policy and
   programs → App content → Sign in details. Paid worlds are restricted, and Play **requires** ticking "provide full access...
   including paid content", so give reviewers a way in: name `Full Flight purchase`, no username
   or password, and in "other information" (**500 characters max**) short steps to the Full Flight
   screen plus one unused Play promo code for `full_flight` (the owner pastes it from their CSV;
   never in chat or the repo). Each later review needs a fresh code. See PUBLISHING.md
   "App access instructions".

9. **Remaining App content items**: Ads (No), Advertising ID (No; check the release merged
   manifest), Financial features (none), Health and Government apps (not applicable), Trader
   status (Yes, applies; Terms of Service: none). Read each out first. On 2026-12-04 there were 11
   declarations in all (PUBLISHING.md "App content answers").

Record: approved short and full description text (in PUBLISHING.md), graphics done, date.
