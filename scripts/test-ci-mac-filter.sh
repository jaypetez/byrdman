#!/bin/bash
# Guard for ci.yml's macOS path filter (#183): the `changes` job on Linux decides, with the same path
# lists the macOS jobs used in their own first step before, and each macOS job waits for it and is
# skipped by a job-level `if` when its paths are untouched (so it takes no macOS runner). Run by the
# build-test job on Linux. `check <file>` checks one workflow file; with no argument it checks ci.yml,
# then checks that broken copies of it fail.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
ci="$here/../.github/workflows/ci.yml"

# The lines of one top-level job, from its `  <name>:` line to the next job.
job() { # <file> <job>
  awk -v j="  $2:" '$0 == j { on = 1; print; next } on && /^  [A-Za-z0-9_-]+:$/ { exit } on { print }' "$1"
}

check() { # <file>: prints each problem, exits 1 if any
  local f=$1 bad=0 changes
  changes=$(job "$f" changes)
  want() { # <text> <block> <what>
    if ! grep -qxF -- "$1" <<< "$2"; then echo "FAIL $3: no line '$1'"; bad=1; fi
  }
  [ -n "$changes" ] || { echo "FAIL no changes job"; return 1; }
  want "    runs-on: ubuntu-latest" "$changes" "changes runs on Linux"
  # The path lists, byte for byte as the macOS jobs had them before #183.
  want "          changed core core gradle '*.gradle.kts' gradle.properties gradlew .github/workflows/ci.yml" "$changes" "core's paths"
  want "          changed engine engine core gradle '*.gradle.kts' gradle.properties gradlew .github/workflows/ci.yml" "$changes" "engine's paths"
  want "          changed app iosApp engine core androidApp/src/main/assets gradle '*.gradle.kts' gradle.properties gradlew .github/workflows/ci.yml" "$changes" "app's paths"
  # A push to main runs all three.
  want '            { echo "core=true"; echo "engine=true"; echo "app=true"; } | tee -a "$GITHUB_OUTPUT"' "$changes" "push runs all three"
  local pair name out block
  for pair in core-ios:core engine-ios:engine ios-app:app; do
    name=${pair%%:*}; out=${pair#*:}
    block=$(job "$f" "$name")
    [ -n "$block" ] || { echo "FAIL no $name job (a required check's name)"; bad=1; continue; }
    want "    outputs:" "$changes" "changes has outputs"
    if ! grep -qF -- "      $out: \${{ steps.paths.outputs.$out }}" <<< "$changes"; then echo "FAIL changes doesn't output $out"; bad=1; fi
    want "    needs: changes" "$block" "$name waits for changes"
    want "    if: \${{ !cancelled() && needs.changes.outputs.$out != 'false' }}" "$block" "$name is skipped by its path filter"
  done
  return $bad
}

if [ $# -gt 0 ]; then check "$1"; exit; fi

fails=0
if check "$ci"; then echo "ok   ci.yml"; else fails=$((fails + 1)); fi

# Each broken copy must fail.
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
broken() { # <name> <sed expression>
  sed "$2" "$ci" > "$tmp/ci.yml"
  if cmp -s "$ci" "$tmp/ci.yml"; then echo "FAIL $1: the sed changed nothing"; fails=$((fails + 1)); return; fi
  if check "$tmp/ci.yml" > /dev/null; then echo "FAIL $1 passed"; fails=$((fails + 1)); else echo "ok   $1 fails"; fi
}
broken "a job without needs" '0,/^    needs: changes$/{/^    needs: changes$/d}'
broken "ios-app without its if" "/outputs.app != 'false'/d"
broken "engine-ios on core's output" "s/outputs.engine != 'false'/outputs.core != 'false'/"
broken "a path dropped from core's list" "s/^          changed core core gradle /          changed core core /"
broken "the assets dropped from the app's list" "s# androidApp/src/main/assets##"
broken "a renamed required check" "s/^  engine-ios:$/  engine-ios-sim:/"
broken "push not running all three" 's/echo "app=true"; //'
broken "changes on macOS" '/^  changes:$/,/runs-on/s/ubuntu-latest/macos-latest/'

[ "$fails" -eq 0 ] || { echo "$fails failed"; exit 1; }
echo "all passed"
