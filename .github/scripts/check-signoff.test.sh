#!/usr/bin/env bash
# Tests check-signoff.sh against a throwaway repo. Usage: bash .github/scripts/check-signoff.test.sh
set -uo pipefail

script="$(cd "$(dirname "$0")" && pwd)/check-signoff.sh"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cd "$tmp" || exit 1
git init -q -b main .
git config user.name "Test"
git config user.email "test@example.com"
git config commit.gpgsign false

commit() { git commit -q --allow-empty -m "$1"; git rev-parse HEAD; }

fails=0
expect() { # expect <exit code> <description> <base> <head>
    out=$(bash "$script" "$3" "$4" 2>&1); got=$?
    if [ "$got" = "$1" ]; then
        echo "ok   $2"
    else
        echo "FAIL $2 (exit $got, wanted $1)"; echo "$out" | sed 's/^/     /'
        fails=$((fails + 1))
    fi
}

base=$(commit "base")
signed=$(commit "$(printf 'Signed work\n\nSigned-off-by: A Person <a@example.com>')")
expect 0 "a signed commit passes" "$base" "$signed"

unsigned=$(commit "Unsigned work")
expect 1 "an unsigned commit after a signed one fails" "$base" "$unsigned"

git checkout -q -b fake "$signed"
fake=$(commit "$(printf 'Mentions it inline: Signed-off-by: A <a@example.com>')")
expect 1 "a sign-off that isn't at the start of a line fails" "$signed" "$fake"
noemail=$(commit "$(printf 'x\n\nSigned-off-by: A Person')")
expect 1 "a sign-off with no email fails" "$fake" "$noemail"

# A merge commit is skipped; only the commits it brings in count.
git checkout -q -b side "$signed"
side=$(commit "$(printf 'Side\n\nSigned-off-by: B <b@example.com>')")
git checkout -q main
git reset -q --hard "$signed"
git merge -q --no-ff --no-edit side
merge=$(git rev-parse HEAD)
expect 0 "an unsigned merge commit of signed work passes" "$signed" "$merge"

expect 0 "an empty range passes" "$signed" "$signed"
expect 2 "a missing argument is a usage error" "$base" ""

expect 2 "an unknown base commit fails closed" "deadbeefdeadbeefdeadbeefdeadbeefdeadbeef" "$signed"

# The maintainer's own commits are exempt only when listed; a contributor's commit in the
# same PR is still checked.
git checkout -q -b maint "$signed"
git -c user.email=owner@example.com commit -q --allow-empty -m "Maintainer work, unsigned"
owner_only=$(git rev-parse HEAD)
expect 1 "a maintainer commit fails when no exemption is set" "$signed" "$owner_only"
SIGNOFF_EXEMPT_EMAILS="owner@example.com" expect 0 "an exempt maintainer commit passes" "$signed" "$owner_only"
contrib=$(commit "Contributor work carried by the maintainer, unsigned")
SIGNOFF_EXEMPT_EMAILS="owner@example.com" expect 1 "a contributor commit in a maintainer PR still fails" "$signed" "$contrib"

if [ "$fails" -gt 0 ]; then echo "$fails test(s) failed"; exit 1; fi
echo "all tests passed"
