#!/bin/bash
# The TestFlight workflow's guard rails (#34), checked on Linux by ci's build-test job:
# .github/workflows/testflight.yml runs only on a push to main or a manual run (never pull_request or
# pull_request_target, so a fork's PR can't start it or reach its secrets), skips itself off main, runs in
# the `testflight` environment on a GitHub-hosted macOS runner, with a read-only token, no `set -x`, no
# secret echoed, signs for distribution only (never an Apple Development identity), pins every third-party
# action to a full commit SHA, and deletes the key file in an always() step. Each rule is also checked against a copy of
# the workflow broken on purpose, so a rule that can't fail is caught too.
#
# Usage: test-testflight-workflow.sh [workflow]   (default: .github/workflows/testflight.yml)
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
wf=${1:-$here/../../.github/workflows/testflight.yml}
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
fails=0

# Prints one line per broken rule; exits 1 if any.
problems() { # <workflow file>
  local f=$1 out=""
  [ -f "$f" ] || { echo "no workflow at $f"; return 1; }
  # Comments say why the rules exist; only code counts.
  local code; code=$(sed -e 's/^[[:space:]]*#.*$//' -e 's/[[:space:]]#.*$//' "$f")
  # The triggers: exactly workflow_dispatch and push (to main), nothing else.
  local triggers; triggers=$(printf '%s\n' "$code" | awk '/^on:/ {on=1; next} on && /^[^[:space:]]/ {on=0} on && /^  [A-Za-z_]+:/ {sub(/^  /, ""); sub(/:.*/, ""); print}' | sort | tr '\n' ' ')
  [ "$triggers" = "push workflow_dispatch " ] || out+="triggers are '$triggers', want 'push workflow_dispatch'"$'\n'
  printf '%s\n' "$code" | grep -q 'pull_request' && out+="a pull_request trigger (or pull_request_target)"$'\n'
  printf '%s\n' "$code" | grep -Eq '^on:.*(pull|\[)' && out+="an inline on: list"$'\n'
  printf '%s\n' "$code" | grep -Eq '^    branches: \[main\]$' || out+="push is not limited to main"$'\n'
  printf '%s\n' "$code" | grep -Eq "^    if: github.ref == 'refs/heads/main'$" || out+="the job doesn't skip itself off main"$'\n'
  printf '%s\n' "$code" | grep -Eq '^    environment: testflight$' || out+="the job isn't in the testflight environment"$'\n'
  # GitHub-hosted macOS only.
  local runs; runs=$(printf '%s\n' "$code" | grep -E '^ +runs-on:' || true)
  [ -n "$runs" ] || out+="no runs-on"$'\n'
  printf '%s\n' "$runs" | grep -Evq '^ +runs-on: macos-[0-9a-z.-]+$' && out+="a runner that isn't GitHub-hosted macOS: $(printf '%s' "$runs" | tr -s ' ')"$'\n'
  # A read-only token: the top-level permissions are contents: read and nothing more.
  local perms; perms=$(printf '%s\n' "$code" | awk '/^permissions:/ {p=1; next} p && /^[^[:space:]]/ {p=0} p && /[^[:space:]]/ {gsub(/^ +| +$/, ""); print}' | tr '\n' ' ')
  [ "$perms" = "contents: read " ] || out+="permissions are '$perms', want 'contents: read'"$'\n'
  printf '%s\n' "$code" | grep -Eq '(^|[^a-z])permissions:.*write|: write$' && out+="a write permission"$'\n'
  # Nothing traced or echoed.
  printf '%s\n' "$code" | grep -Eq 'set -[a-z]*x|set -o xtrace|bash -x' && out+="set -x (traces secrets into the log)"$'\n'
  # (One printf may name the key: the one writing it to its file.)
  printf '%s\n' "$code" | grep -E '(echo|printf)' | grep -E '\$\{?(KEY_P8|KEY_ID|ISSUER_ID|TEAM_ID)' \
    | grep -Evq '^ +printf .%s\\n. "\$KEY_P8" > "\$RUNNER_TEMP/asc-api-key\.p8"$' && out+="a secret printed to the log"$'\n'
  # A secret is read only into a step's env (NAME: \${{ secrets.X }}), never pasted into a script.
  printf '%s\n' "$code" | grep 'secrets\.' | grep -Evq '^ +[A-Z0-9_]+: \$\{\{ secrets\.[A-Z0-9_]+ \}\}$' \
    && out+="a secret used outside a step's env"$'\n'
  # Distribution signing only (cloud-managed, at export): development signing needs a registered device
  # and makes a development certificate on every fresh runner.
  printf '%s\n' "$code" | grep -Eq 'Apple Development|iPhone Developer|iOS Developer' \
    && out+="development signing (an Apple Development identity)"$'\n'
  # A third-party action (anything not actions/*) runs beside the key: pinned to a full commit SHA.
  local unpinned; unpinned=$(printf '%s\n' "$code" | grep -E '^[ -]*uses:' | sed -E 's/^[ -]*uses:[[:space:]]*//; s/[[:space:]]+$//' \
    | grep -Ev '^actions/' | grep -Ev '^[A-Za-z0-9_.-]+/[A-Za-z0-9_./-]+@[0-9a-f]{40}$' || true)
  [ -z "$unpinned" ] || out+="a third-party action not pinned to a commit SHA: $(printf '%s' "$unpinned" | tr '\n' ' ')"$'\n'
  # The key file: written owner-only, deleted in an always() step.
  printf '%s\n' "$code" | grep -q 'umask 077' || out+="the key file isn't written with umask 077"$'\n'
  printf '%s\n' "$code" | grep -B1 -E 'run: rm -f "\$RUNNER_TEMP/asc-api-key\.p8"' | grep -Eq '^ +if: always\(\)$' \
    || out+="the key file isn't deleted in an always() step"$'\n'
  if [ -n "$out" ]; then printf '%s' "$out"; return 1; fi
}

if out=$(problems "$wf"); then echo "ok   testflight.yml keeps every rule"
else echo "FAIL testflight.yml:"; printf '%s\n' "$out" | sed 's/^/       /'; fails=$((fails + 1)); fi

# Each rule, broken on purpose in a copy, must be caught.
broken() { # <name> <sed or awk program applied to the workflow> [awk]
  local name=$1 prog=$2
  if [ "${3:-}" = awk ]; then awk "$prog" "$wf" > "$tmp/wf.yml"; else sed -E "$prog" "$wf" > "$tmp/wf.yml"; fi
  if cmp -s "$wf" "$tmp/wf.yml"; then echo "FAIL $name: the copy is unchanged (the test's edit no longer applies)"; fails=$((fails + 1)); return; fi
  if problems "$tmp/wf.yml" > /dev/null; then echo "FAIL $name: not caught"; fails=$((fails + 1)); else echo "ok   $name: caught"; fi
}
broken "a pull_request trigger" 's/^  workflow_dispatch:$/  workflow_dispatch:\n  pull_request:/'
broken "a pull_request_target trigger" 's/^  workflow_dispatch:$/  workflow_dispatch:\n  pull_request_target:\n    types: [opened]/'
broken "a schedule trigger" "s/^  workflow_dispatch:\$/  workflow_dispatch:\n  schedule:\n    - cron: '0 0 * * *'/"
broken "push from any branch" 's/^    branches: \[main\]$/    branches: ["**"]/'
broken "no main-only guard" "/^    if: github.ref == 'refs\/heads\/main'\$/d"
broken "no environment" '/^    environment: testflight$/d'
broken "another environment" 's/^    environment: testflight$/    environment: staging/'
broken "a self-hosted runner" 's/^    runs-on: macos-.*$/    runs-on: self-hosted/'
broken "a write token" 's/^  contents: read$/  contents: write/'
broken "an extra permission" 's/^  contents: read$/  contents: read\n  id-token: write/'
broken "set -x" 's/^          umask 077$/          set -x\n          umask 077/'
broken "a secret echoed" 's/^          umask 077$/          echo "$KEY_ID"\n          umask 077/'
broken "a secret in a script" 's/^          umask 077$/          k="${{ secrets.APP_STORE_CONNECT_API_KEY_P8 }}"\n          umask 077/'
broken "no umask" '/^          umask 077$/d'
broken "cleanup not always" '/^        if: always\(\)$/d'
broken "development signing" 's/CODE_SIGNING_ALLOWED=NO DEVELOPMENT_TEAM=/CODE_SIGNING_ALLOWED=YES CODE_SIGN_IDENTITY="Apple Development" DEVELOPMENT_TEAM=/'
broken "setup-gradle on a tag" 's/^(      - uses: gradle\/actions\/setup-gradle)@[0-9a-f]{40}.*$/\1@v5/'
broken "setup-gradle on a short SHA" 's/^(      - uses: gradle\/actions\/setup-gradle@[0-9a-f]{7})[0-9a-f]{33}(.*)$/\1\2/'
broken "another third-party action on a tag" 's/^(      - uses: actions\/checkout@v7)$/      - uses: someone\/some-action@v1\n\1/'

echo
if [ "$fails" -gt 0 ]; then echo "$fails failed"; exit 1; fi
echo "all passed"
