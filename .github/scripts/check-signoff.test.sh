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
expect() { # expect <0|1> <description> <base> <head>
    if out=$(bash "$script" "$3" "$4" 2>&1); then got=0; else got=1; fi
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
expect 1 "a missing argument is a usage error" "$base" ""

if [ "$fails" -gt 0 ]; then echo "$fails test(s) failed"; exit 1; fi
echo "all tests passed"
