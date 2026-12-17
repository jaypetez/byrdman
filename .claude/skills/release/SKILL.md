---
name: release
description: |
  Cut a Byrdman release for Google Play: `prepare` bumps versionCode/versionName in a normal batch
  PR; `build` makes the upload-signed AAB from the merged SHA in a clean worktree with the local
  upload key; `verify` checks the signer certificate and versionCode; `tag` tags the merged SHA;
  the AAB is saved to `~/byrdman-releases/` and handed to `/play-console` for upload. Never
  installs the real-key build. Manual only.

  TRIGGER only when the user types "/release prepare <version>", "/release build <PR#>",
  "/release verify <file>", or explicitly asks to cut a release.

  SKIP for a debug APK hand-off (use the run-on-emulator skill's `-Apk` mode), a release smoke test
  (throwaway key; use `/android-verify`), or uploading (use `/play-console`).
disable-model-invocation: true
argument-hint: "prepare <X.Y.Z> | build <PR#> | verify <aab> | tag <X.Y.Z> <PR#>"
allowed-tools: Bash, PowerShell, Read, Edit, Grep, Glob
---

# /release

`VERSION` is a stable `MAJOR.MINOR.PATCH` (`versionName`), `CODE` is the integer `versionCode`,
`TAG` is `v<VERSION>`. An unspecified action means **preflight only**, never a build or a tag.
Confirm a missing version before changing anything. Tool calls don't share shell state: keep
each block's variable assignments and the commands that use them in one invocation, or pass the
validated literal values.

## How signing works here (check it, don't assume)

Every upload follows the **release checklist** in `docs/PUBLISHING.md` ("Release
checklist"; #143). This skill runs its steps 1–4 and 8; the owner uploads and reads the
pre-launch report.

Read `androidApp/build.gradle.kts` first. As of 2026-12-01:
- `versionName` is `appVersionName` (`MAJOR.MINOR.PATCH`) and `versionCode` is derived from it
  plus `appVersionUpload` (0–99): `MAJOR*1_000_000 + MINOR*10_000 + PATCH*100 + UPLOAD`
  (PUBLISHING.md, "Versions"). Never set `versionCode` by hand.
- Release builds are signed with the **upload key** only when `BYRDMAN_UPLOAD_STORE_FILE` is set
  in `~/.gradle/gradle.properties` (or the environment), with `BYRDMAN_UPLOAD_STORE_PASSWORD`,
  `BYRDMAN_UPLOAD_KEY_ALIAS` (default `upload`), `BYRDMAN_UPLOAD_KEY_PASSWORD` (defaults to the
  store password). Without them a release APK is unsigned, and **`bundleRelease` fails** (#262).
- `bundleRelease` depends on `checkReleaseHasNoFakeStore`, which fails if a fake billing class is
  compiled in.
- `BYRDMAN_PLAY_LICENSE_KEY` goes into `BuildConfig` for purchase signature checks. It is
  **required**: `bundleRelease`, and any signed release APK, fail without it (#262; only a
  throwaway-key smoke APK may pass `-PBYRDMAN_RELEASE_SMOKE=true`).
- R8 is off for 1.0 (`isMinifyEnabled = false`; `research/LAUNCH.md`, 2026-12-03).

If any of that has changed, stop and reconcile this skill first.

**Never** print, cat, grep or echo `~/.gradle/gradle.properties` or any password. Check only
that the keys are present:
```bash
grep -c '^BYRDMAN_UPLOAD_STORE_FILE=' ~/.gradle/gradle.properties   # expect 1
grep -c '^BYRDMAN_PLAY_LICENSE_KEY=' ~/.gradle/gradle.properties    # expect 1 (bundleRelease fails without it, #262)
```
If they're missing, the owner runs `scripts/Set-UploadKeyProperties.ps1` in **their own**
terminal. Never ask for the password in chat.

## 1. Preflight (read-only)

```bash
git -C C:/git/byrdman fetch origin --tags
git -C C:/git/byrdman show origin/main:androidApp/build.gradle.kts | grep -E 'appVersionName|appVersionUpload'
git -C C:/git/byrdman tag --list 'v*' --sort=-v:refname | head -5
ls -1 ~/byrdman-releases/ 2>/dev/null
```

The new `CODE` must be greater than every code already uploaded to **any** Play track (check the
AAB names in `~/byrdman-releases/` and the Walkthrough progress table in `PUBLISHING.md`; Play
rejects a reused code forever). The `TAG` must not exist.

## 2. prepare <VERSION>: a PR, not a release

Through `/batch-pr` as a normal batch (branch `release/<VERSION>`): set `appVersionName = "<VERSION>"`
in `androidApp/build.gradle.kts`, and `appVersionUpload` to 0 for a new version or one more than the last
upload of the same version, so `CODE` follows PUBLISHING.md "Versions"; add a row to the table at
the end of PUBLISHING.md's release checklist, and nothing else. All gates, the two-model review and the merge rules apply. The PR
being open is not a release.

## 3. build <PR#>: from the merged SHA, in a clean worktree

```bash
SHA=$(gh pr view "$PR" --json state,mergeCommit --jq 'select(.state=="MERGED") | .mergeCommit.oid')
case "$SHA" in ''|*[!0-9a-f]*) echo "not a merged PR / bad SHA" >&2; exit 1;; esac
[ "${#SHA}" -eq 40 ] || { echo "Expected a 40-character merge SHA" >&2; exit 1; }
git -C C:/git/byrdman merge-base --is-ancestor "$SHA" origin/main || { echo "SHA not on origin/main" >&2; exit 1; }
gh run list --workflow ci.yml --commit "$SHA" --json conclusion,event --jq '.[] | select(.event=="push") | .conclusion'
```

**Never let an empty SHA fall back to `HEAD`.** Require the push-run conclusion `success` (if the
workflow didn't run because no path in its filter changed, say so and get the owner's OK).

```bash
WT=<scratchpad>/release-$SHA
git -C C:/git/byrdman worktree add --detach "$WT" "$SHA"
cp C:/git/byrdman/local.properties "$WT/"
git -C "$WT" status --porcelain            # must be empty apart from local.properties (ignored)
cd "$WT"
grep -E '^val appVersion(Name|Upload)' androidApp/build.gradle.kts   # must give VERSION and CODE
./gradlew :core:jvmTest :engine:jvmTest :androidApp:testDebugUnitTest :androidApp:bundleRelease
```

Expect `Release classes: no fake store (...)` in the output and the bundle at
`androidApp/build/outputs/bundle/release/androidApp-release.aab`. Quote the test counts from the XML reports
(0 tests is a failure). Never `./gradlew --stop`.

## 4. verify <aab>

The AAB is JAR-signed, so use `keytool`/`jarsigner` on it (`apksigner` is for APKs: use it only
on an APK built from this bundle, and **never install** that APK).

```bash
keytool -printcert -jarfile androidApp-release.aab | grep -E 'Owner|SHA256'
jarsigner -verify androidApp-release.aab | tail -1       # "jar verified."
```

- The SHA-256 must equal the **upload certificate** fingerprint recorded in `PUBLISHING.md`
  (Signing; recorded by `/play-console signing` step 2). If none is recorded, the owner prints it
  in their own terminal (`keytool -list -v -keystore $HOME\byrdman-upload.jks -alias upload`) and
  pastes only the `SHA256:` line. No signer, or a different one (e.g. the debug key's
  `CN=Android Debug`): **stop**.
- versionCode: if `bundletool` is available,
  `java -jar bundletool.jar dump manifest --bundle androidApp-release.aab --xpath /manifest/@android:versionCode`;
  otherwise read the merged release manifest:
  `grep -rho 'versionCode="[0-9]*"' androidApp/build/intermediates/merged_manifest/release/`. It must
  equal `CODE`. Also confirm no `android:debuggable="true"`.

## 5. Save

```bash
mkdir -p ~/byrdman-releases
DEST=~/byrdman-releases/byrdman-$VERSION-vc$CODE.aab
[ -e "$DEST" ] && { echo "refusing to overwrite $DEST" >&2; exit 1; }
cp androidApp/build/outputs/bundle/release/androidApp-release.aab "$DEST"
sha256sum "$DEST" > "$DEST.sha256"
```

## 6. tag <VERSION> <PR#>

Only on the owner's explicit go-ahead, after verify passed, with the same guards:

```bash
(
  : "${VERSION:?}" "${SHA:?}"
  printf '%s\n' "$VERSION" | grep -Eq '^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$' || exit 1
  case "$SHA" in ''|*[!0-9a-f]*) exit 1;; esac; [ "${#SHA}" -eq 40 ] || exit 1
  git -C C:/git/byrdman tag -a "v$VERSION" "$SHA" -m "Byrdman $VERSION (versionCode $CODE)" &&
  git -C C:/git/byrdman push origin "refs/tags/v$VERSION"
)
```

Never `--force`, never push all tags, never move or delete an existing tag. If the tag exists at
the same SHA, skip; at a different SHA, stop.

## 7. Hand off and clean up

- `git -C C:/git/byrdman worktree remove --force "$WT"`.
- Report: VERSION, CODE, SHA, tag, the AAB path and its SHA-256, the signer fingerprint match,
  test counts, and whether the licence key was present.
- Hand off to `/play-console` (closed-test step 3, or production step 4). The owner uploads.
- Tell the owner, on every release: **turn automatic protection off before uploading the bundle, and
  check it is still off before rollout** (PUBLISHING.md Release checklist step 7). Google turns it
  back on for each new release, and the privacy policy says it is off: with it on, don't roll out
  unless the policy page has changed first. Ask for the result (on or off) for the release table.

## Never

- Install the upload-signed AAB or any APK made from it on an emulator or phone. Device checks use
  debug builds or `/android-verify`'s release smoke (throwaway key).
- Commit an AAB, APK or key (`/secret-scan` and `check-repo-size.sh` block them).
- Build from a branch, a dirty tree or an unmerged SHA.
