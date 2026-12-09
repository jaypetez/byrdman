# signing · Play App Signing and the upload key

**Source:** `android-game/PUBLISHING.md` → Signing. **State (2026-11-28):** upload key created
(`~/byrdman-upload.jks`, alias `upload`); release signing set up in Gradle. Play App Signing's terms
were accepted on the create-app form (2026-12-04; see "Creating the app").

**Prerequisites:** none for steps 1–2; step 3 needs the first AAB uploaded (closed-test step 3).

## Creating the app (done 2026-12-04)

Where: Play Console home (All apps) → Create app. The form (as seen 2026-12-04) asks for:
- App name: `Byrdman: Run and Jump`
- **Package name** (a field on this form; permanent): `com.jaypetez.byrdman`
- Default language; App or game: Game; Free or paid: Free.
- Three declarations to tick, the last a **Play App Signing Terms of Service** box. Ticking it
  accepts Play App Signing here, before the first upload.

Record: the date and the name entered (done: PUBLISHING.md Progress, 2026-12-04).

## Steps

1. **Confirm the key is backed up.** Ask: is `byrdman-upload.jks` copied to the password manager
   or a USB drive, with its password in the password manager? (Yes/no only. Never the password.)
   You should see: the owner answers yes. If no, that is this step: back it up now.

2. **Print the upload certificate fingerprint** (owner's terminal; prompts for the password
   itself):
   ```powershell
   keytool -list -v -keystore $HOME\byrdman-upload.jks -alias upload
   ```
   (Recorded 2026-12-04 in PUBLISHING.md Signing, from the 1.0.0 AAB: `CN=Byrdman Games`.)
   You should see: `SHA256:` followed by a fingerprint. The owner may paste the **SHA-256 line**
   (it is public). Record it in PUBLISHING.md Signing as the expected upload cert; `/release`
   checks every AAB against it.

3. **Check Play App Signing after the first upload.**
   Where: Play Console → Byrdman → the App integrity / Play app signing page (on 2026-11-28 the
   help page called it "Protected with Play > Play Store protection > Manage Play app signing";
   trust the screen).
   You should see: "App signing key certificate" (Google's) and "Upload key certificate" whose
   SHA-256 matches step 2.

4. **Note the app-signing key fingerprint** shown there (public). Record it in PUBLISHING.md.
   It's what users' devices see; the upload key never reaches them.

## If the upload key is lost or leaked

Rotate first, then clean up. On the same page: **Request upload key reset**. The owner makes a
new key with `android-game/scripts/New-UploadKey.ps1` (refuses to overwrite; move the old file aside first),
exports its certificate in their own terminal:
```powershell
keytool -export -rfc -keystore $HOME\byrdman-upload.jks -alias upload -file $HOME\upload_certificate.pem
```
uploads `upload_certificate.pem` with a reason, then reruns `android-game/scripts/Set-UploadKeyProperties.ps1`.
Google takes some time to approve; uploads wait until then. See `/secret-scan`.
