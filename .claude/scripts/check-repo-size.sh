#!/usr/bin/env bash
#
# check-repo-size.sh -- repository hygiene gate for byrdman.
# Adapted from ollama-mobile's scripts/check-repo-size.sh.
#
# Fails if a tracked (or staged) file is larger than the limit, or if a file that must never be
# tracked (signing keys, keystore passwords, SDK paths, service-account JSON, app packages) is
# in the index, or a font file (*.ttf, *.otf) outside the one folder allowed them. CI runs it.
#
# The damage is not undoable by a normal revert: once a keystore or a 50 MB AAB is in the object
# database, every clone carries it, and removing it means rewriting history. A committed upload
# key is a compromised upload key: rotate it in Play Console (see the secret-scan skill).
#
# Sizes are read from the git *index*, not the working tree, so staged content is what gets
# judged. That is right for a pre-commit hook and still correct on a clean checkout.
#
# Install as a pre-commit hook (once per clone or worktree's common git dir; not committed):
#   printf '#!/bin/sh\nexec bash .claude/scripts/check-repo-size.sh\n' > "$(git rev-parse --git-common-dir)/hooks/pre-commit"
#   chmod +x "$(git rev-parse --git-common-dir)/hooks/pre-commit"
#
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd -- "${SCRIPT_DIR}/../.." && pwd)"

MAX_BYTES=$((10 * 1024 * 1024))

usage() {
    cat <<'EOF'
Usage: bash .claude/scripts/check-repo-size.sh [options]

Fails when:
  * any tracked or staged file exceeds the size limit (default 10 MB), or
  * any tracked or staged file matches a banned pattern:
        *.jks  *.keystore  *.p12  *.pfx  *.pepk  keystore.properties  local.properties
        google-services.json  *service-account*.json  *.apk  *.aab
  * any tracked or staged font file (*.ttf, *.otf) outside store/graphics/tools/fonts/

Options:
  --max-bytes <n>   Size limit in bytes. Default 10485760 (10 MB).
  --max-mb <n>      Size limit in megabytes.
  -h, --help        This text.

Exit status:
  0  clean
  1  at least one violation (each is listed with how to fix it)
  2  usage problem or not a git repository
EOF
}

die() {
    printf '\nERROR: %s\n' "$1" >&2
    exit 2
}

while [ $# -gt 0 ]; do
    case "$1" in
        --max-bytes) [ $# -ge 2 ] || die "--max-bytes needs a value"; MAX_BYTES="$2"; shift 2 ;;
        --max-bytes=*) MAX_BYTES="${1#--max-bytes=}"; shift ;;
        --max-mb) [ $# -ge 2 ] || die "--max-mb needs a value"; MAX_BYTES=$(( $2 * 1024 * 1024 )); shift 2 ;;
        --max-mb=*) MAX_BYTES=$(( ${1#--max-mb=} * 1024 * 1024 )); shift ;;
        -h|--help) usage; exit 0 ;;
        *) usage >&2; die "Unknown argument: $1" ;;
    esac
done

case "${MAX_BYTES}" in
    ''|*[!0-9]*) die "The size limit must be a positive integer number of bytes." ;;
esac

cd "${REPO_ROOT}"
git rev-parse --git-dir >/dev/null 2>&1 || die "${REPO_ROOT} is not a git repository."

# The Gradle wrapper jar is the one binary this project accepts.
ALLOWLIST_EXACT=(
    "gradle/wrapper/gradle-wrapper.jar"
)

is_allowlisted() {
    local path="$1" allowed
    for allowed in "${ALLOWLIST_EXACT[@]}"; do
        if [ "${path}" = "${allowed}" ]; then return 0; fi
    done
    return 1
}

violations=0

# --- banned file types -----------------------------------------------------
# In a git pathspec `*` also matches `/`, so `*.jks` finds keys at any depth. Bare names
# (local.properties) match only at the root, hence the `*/` twin for each.

BANNED_PATTERNS=(
    '*.jks'
    '*.keystore'
    '*.p12'
    '*.pfx'
    '*.pepk'
    'keystore.properties' '*/keystore.properties'
    'local.properties' '*/local.properties'
    'google-services.json' '*/google-services.json'
    '*service-account*.json'
    '*serviceaccount*.json'
    '*.apk'
    '*.aab'
)

banned_hits="$(git ls-files --cached -- "${BANNED_PATTERNS[@]}" || true)"

if [ -n "${banned_hits}" ]; then
    printf 'Tracked or staged files that must never be committed:\n\n'
    while IFS= read -r path; do
        [ -n "${path}" ] || continue
        printf '  %s\n' "${path}"
        violations=$((violations + 1))
    done <<<"${banned_hits}"
    cat <<'EOF'

Why each is banned:
  *.jks *.keystore *.p12 *.pfx *.pepk
             Signing keys. A committed upload key is a compromised upload key: rotate it
             (Play Console > App signing > Request upload key reset) before anything else.
  keystore.properties
             Keystore passwords. Byrdman keeps them in ~/.gradle/gradle.properties.
  local.properties
             The machine's SDK path. Per-machine, never shared.
  google-services.json, *service-account*.json
             Firebase config or a Play Console API service account. A service-account key is a
             credential: revoke it in Google Cloud before cleaning up.
  *.apk *.aab
             Build output. Signed bundles live in ~/byrdman-releases/, never in git.

Untrack them (this keeps the file on disk):
  git rm --cached <path>

Then make sure .gitignore covers the pattern and commit that too. If the file is already in a
pushed commit, untracking is not enough: the blob is in history. Rotate the secret first, then
raise it before rewriting anything.
EOF
    printf '\n'
fi

# --- font files ------------------------------------------------------------
# #31 review: a font's metadata can carry its author's contact details, and this repo is public.
# The game's font ships only as generated glyph data (scripts/font/gen_pixel_font.py reads the
# TTFs from outside the repo). The one allowed folder holds the store-graphics tool's Roboto Bold
# (Apache-2.0, pinned by hash in StoreGraphics.java, checked by StoreGraphicsTest, never in the APK).

FONT_ALLOWED_DIR='store/graphics/tools/fonts/'

font_hits="$(git ls-files --cached -- ':(icase)*.ttf' ':(icase)*.otf' ":(exclude)${FONT_ALLOWED_DIR}*" || true)"

if [ -n "${font_hits}" ]; then
    printf 'Font files outside %s:\n\n' "${FONT_ALLOWED_DIR}"
    while IFS= read -r path; do
        [ -n "${path}" ] || continue
        printf '  %s\n' "${path}"
        violations=$((violations + 1))
    done <<<"${font_hits}"
    cat <<'EOF'

Fonts are not committed (their name tables can carry personal contact details). For the game's
font, keep the TTFs outside the repo and run scripts/font/gen_pixel_font.py on them
(docs/research/FONT.md). Untrack it (this keeps the file on disk):
  git rm --cached <path>
EOF
    printf '\n'
fi

# --- oversized files -------------------------------------------------------

index_listing="$(git ls-files --stage)"

if [ -n "${index_listing}" ]; then
    object_ids="$(printf '%s\n' "${index_listing}" | awk '{ print $2 }')"
    paths="$(printf '%s\n' "${index_listing}" | cut -f2-)"
    sizes="$(printf '%s\n' "${object_ids}" | git cat-file --batch-check='%(objectsize)')"

    path_count="$(printf '%s\n' "${paths}" | wc -l | tr -d '[:space:]')"
    size_count="$(printf '%s\n' "${sizes}" | wc -l | tr -d '[:space:]')"

    if [ "${path_count}" != "${size_count}" ]; then
        die "Could not match ${path_count} paths to ${size_count} object sizes. A tracked path probably contains a newline; fix that first."
    fi

    oversized="$(paste -d '\t' <(printf '%s\n' "${sizes}") <(printf '%s\n' "${paths}") \
        | awk -F'\t' -v limit="${MAX_BYTES}" '$1 + 0 > limit { printf "%s\t%s\n", $1, $2 }' \
        | sort -rn)"

    reported=""
    if [ -n "${oversized}" ]; then
        while IFS=$'\t' read -r size path; do
            [ -n "${path}" ] || continue
            if is_allowlisted "${path}"; then
                continue
            fi
            reported="${reported}$(printf '  %8.2f MB  %s' "$(awk -v s="${size}" 'BEGIN { print s / 1048576 }')" "${path}")"$'\n'
            violations=$((violations + 1))
        done <<<"${oversized}"
    fi

    if [ -n "${reported}" ]; then
        printf 'Tracked files over %s bytes (%s MB):\n\n' "${MAX_BYTES}" "$((MAX_BYTES / 1024 / 1024))"
        printf '%s' "${reported}"
        cat <<'EOF'

A git repository never forgets. Before committing a large file, ask whether it should be
generated by the build, compressed (audio as .ogg at a lower bitrate, art as indexed PNG),
or kept out of the repo.

Untrack it:
  git rm --cached <path>
and add a matching .gitignore rule in the same commit.
EOF
        printf '\n'
    fi
fi

# --- verdict ---------------------------------------------------------------

if [ "${violations}" -gt 0 ]; then
    printf 'FAILED: %s repository hygiene violation(s).\n' "${violations}" >&2
    exit 1
fi

printf 'check-repo-size: clean (limit %s MB)\n' "$((MAX_BYTES / 1024 / 1024))"
exit 0
