#!/usr/bin/env bash
# Fails when any non-merge commit in BASE..HEAD lacks a "Signed-off-by: Name <email>" line.
# The sign-off agrees to CONTRIBUTING.md's licence grant (needed to ship on the App Store).
# Usage: bash .github/scripts/check-signoff.sh <base-sha> <head-sha>
# Test:  bash .github/scripts/check-signoff.test.sh
set -euo pipefail

if [ $# -ne 2 ] || [ -z "$1" ] || [ -z "$2" ]; then
    echo "usage: bash .github/scripts/check-signoff.sh <base-sha> <head-sha>" >&2
    exit 2
fi
base=$1
head=$2

missing=0
checked=0
for sha in $(git rev-list --no-merges "$base..$head"); do
    checked=$((checked + 1))
    if git log -1 --format=%B "$sha" | grep -Eq '^Signed-off-by: [^<]+ <[^>]+>[[:space:]]*$'; then
        continue
    fi
    echo "::error::Commit $(git log -1 --format='%h %s' "$sha") has no Signed-off-by line."
    missing=$((missing + 1))
done

if [ "$missing" -gt 0 ]; then
    cat <<'EOF'

Every commit needs a "Signed-off-by: Your Name <you@example.com>" line. It agrees to the licence
terms in CONTRIBUTING.md. Add it to your last commit with `git commit --amend -s`, or to all of
them with `git rebase --signoff <base>`, then force-push your branch.
EOF
    exit 1
fi
echo "All $checked commit(s) are signed off."
