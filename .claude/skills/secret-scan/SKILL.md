---
name: secret-scan
description: |
  Prove nothing secret is in the byrdman repo (full git history, every branch, staged and
  tracked files): gitleaks over history (or a `git log -p` grep fallback), a forbidden-file check
  (`*.jks`, `*.keystore`, `keystore.properties`, `local.properties`, service-account JSON,
  `google-services.json`, `*.apk`, `*.aab`), the GitHub push-protection settings, and the
  rotate-first playbook (upload key reset via Play Console). Reports locations only, never values.

  TRIGGER when the user says any of: "/secret-scan", "scan for secrets", "did I leak the
  keystore", "check for leaked keys", "is the upload key in git", "before making the repo
  public", "before a release", or after anything touched signing, billing keys or
  `gradle.properties`.

  SKIP when the user wants a code security review (use `/security-review`) or a
  children's-privacy review (use `/kids-compliance`).
allowed-tools: Bash, Read, Grep, Glob
---

# /secret-scan

Goal: prove that no secret is in git (any branch, any commit) and that none will be once the
working tree is committed. **Report locations only; never print a secret value** into the
conversation, a PR, an issue or a commit. Mask any line you quote (`MIIB…<REDACTED>`).

Byrdman's secrets, and where they must live (outside the repo):

| Secret | Lives in |
|---|---|
| Upload keystore | `~/byrdman-upload.jks` (+ the owner's backup) |
| Keystore password(s) | `~/.gradle/gradle.properties` `BYRDMAN_UPLOAD_*` |
| Play licence key (base64) | `~/.gradle/gradle.properties` `BYRDMAN_PLAY_LICENSE_KEY` |
| Signed AABs | `~/byrdman-releases/` |
| Any future Play API service account JSON | outside the repo; never created yet |

Run everything from the worktree you were given (or a scratch worktree), never by switching the
main checkout's branch.

## 1. History: gitleaks, or the grep fallback

```bash
git fetch origin --prune
gitleaks git --redact --no-banner -v .                       # all reachable history
gitleaks dir --redact --no-banner .                          # working tree, incl. untracked
```

gitleaks scans `git log -p --all`, so every fetched branch is covered. Exit 0 with no findings is
clean. On findings, rerun with `-f json -r <scratchpad>/gitleaks.json` and read the
file/commit/rule fields (values are already redacted).

If gitleaks isn't installed (`command -v gitleaks`), say so, suggest
`go install github.com/zricethezav/gitleaks/v8@latest`, and run the fallback. It prints file and
commit only:

```bash
git log --all -p --no-color -G 'BYRDMAN_UPLOAD_(STORE|KEY)_PASSWORD *= *[^ .<$]|BYRDMAN_PLAY_LICENSE_KEY *= *MII[A-Za-z0-9+/]{40}|storePassword *= *"|keyPassword *= *"|-----BEGIN (RSA |EC |)PRIVATE KEY|"private_key": *"|AIza[0-9A-Za-z_-]{35}' \
  --format='COMMIT %h %ad %s' --date=short --name-only | grep -E '^COMMIT|^[^ ]+\.[a-z]+$' | uniq
```

A hit is a lead: open that commit's line (masked) and decide. The pattern ignores the `...` and `MIIBIjANBgkq...`
placeholders in `PUBLISHING.md`.

## 2. Forbidden files

```bash
bash .claude/scripts/check-repo-size.sh            # index: banned types + files over 10 MB
git log --all --diff-filter=A --name-only --format= -- '*.jks' '*.keystore' '*.p12' '*.pepk' \
  '*keystore.properties' '*local.properties' '*google-services.json' '*service-account*.json' '*.apk' '*.aab' | sort -u
git check-ignore -v android-game/local.properties android-game/app/x.jks android-game/keystore.properties
```

The first checks what is tracked or staged now, the second whether any such file was **ever**
added in history, the third that `.gitignore` still covers them.

### Install the pre-commit check (owner's choice; not committed)

`check-repo-size.sh` works as a pre-commit hook. To install it for this clone and all its
worktrees (they share the common git dir), the owner runs, from the repo root:

```bash
printf '#!/bin/sh\nexec bash .claude/scripts/check-repo-size.sh\n' > "$(git rev-parse --git-common-dir)/hooks/pre-commit"
chmod +x "$(git rev-parse --git-common-dir)/hooks/pre-commit"
```

Agents don't install hooks themselves. A hook a branch lacks the script for fails the commit:
remove the hook or check out a branch that has it.

## 3. GitHub side

```bash
gh api repos/jaypetez/byrdman --jq '{private, sa: .security_and_analysis}'
gh api repos/jaypetez/byrdman/secret-scanning/alerts --jq 'length' 2>&1
```

The repo has been **public** since 2026-12-09, so GitHub's secret scanning is free on it. Want
`private: false`, and `secret_scanning`, `secret_scanning_push_protection` and
`secret_scanning_non_provider_patterns` all `enabled`, with 0 open alerts. On 2026-12-09 the
first two were enabled and non-provider patterns were not: the owner turns that on in Settings →
Code security (#26). Report any setting that has switched off, and any open alert by its
location (never its value). Push protection only catches known token formats, so the local scan
and the pre-commit hook still matter, for a keystore or a password that isn't in a known token format.

## 4. Triage

- **Placeholder or test value** (`BYRDMAN_UPLOAD_STORE_PASSWORD=...`, a fixture key in a test):
  confirm by reading the line, masked. If gitleaks flags it, add its fingerprint to
  `.gitleaksignore` with a comment, in a PR.
- **Real secret in an unpushed commit:** remove it and rewrite the local commit before pushing.
- **Real secret already pushed: rotate first.** Rewriting history doesn't help once it's been
  pushed: clones, forks and caches keep it.
  - **Upload key or its password:** the owner requests an upload key reset in Play Console (see
    `/play-console signing`, "If the upload key is lost or leaked"), makes a new key with
    `android-game/scripts/New-UploadKey.ps1`, uploads the new certificate, and reruns
    `android-game/scripts/Set-UploadKeyProperties.ps1`. The app-signing key Google holds is unaffected.
  - **Play licence key:** it's a public key, so not a secret in itself, but keep it out of git
    anyway. No rotation needed; move it back to `gradle.properties`.
  - **Service-account JSON:** delete the key in Google Cloud IAM, then remove it from Play
    Console's API access.
  - Then clean history only with the owner's explicit go-ahead (`git filter-repo` plus a
    force-push is a main-branch rewrite the git-guard hook blocks for a reason).
- Tell the owner plainly what leaked, where, since when, and what was rotated.

## 5. Report

Per pass: clean, or N findings with file, commit and rule (values masked); the forbidden-file
results; the GitHub settings; every rotation the owner must do. Never paste a value.
