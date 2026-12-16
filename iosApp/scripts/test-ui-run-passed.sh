#!/bin/bash
# Tests for ui-run-passed.sh (#127): an expected failure counts as run, and nothing else is let through.
# Run by the build-test job on Linux.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
fails=0

check() { # <name> <want exit> <expected count> <result> <total> <passed> <failed> <skipped> <expected failures>
  local code=0
  printf '{"result":"%s","totalTestCount":%s,"passedTests":%s,"failedTests":%s,"skippedTests":%s,"expectedFailures":%s}\n' \
    "$4" "$5" "$6" "$7" "$8" "$9" > "$tmp/s.json"
  bash "$here/ui-run-passed.sh" "$tmp/s.json" "$3" > "$tmp/out" || code=$?
  if [ "$code" != "$2" ]; then echo "FAIL $1: exit $code (want $2)"; fails=$((fails + 1)); else echo "ok   $1"; fi
}

check "all passed" 0 43 Passed 43 43 0 0 0
if [ -s "$tmp/out" ]; then echo "FAIL a clean pass warns"; fails=$((fails + 1)); fi
# Run 49643870403, attempt 1, the 11-inch iPad.
check "one expected failure" 0 43 Passed 43 42 0 0 1
if ! grep -q '^::warning::.* 1 test' "$tmp/out"; then echo "FAIL an expected failure is not posted"; fails=$((fails + 1)); fi
check "a failed test" 1 43 Failed 43 42 1 0 0
check "a failed test beside an expected failure" 1 43 Failed 43 41 1 0 1
check "a failed test in a run called passed" 1 43 Passed 43 42 1 0 0
check "a skipped test" 1 43 Passed 43 42 0 1 0
check "a skipped test beside an expected failure" 1 43 Passed 43 41 0 1 1
check "a missing test" 1 43 Passed 42 42 0 0 0
check "a missing test beside an expected failure" 1 43 Passed 42 41 0 0 1
check "a test not accounted for" 1 43 Passed 43 42 0 0 0
check "more tests than expected" 1 43 Passed 44 44 0 0 0
check "0 tests" 1 43 Passed 0 0 0 0 0
check "0 tests, 0 expected" 1 0 Passed 0 0 0 0 0
# A retry often holds one test, and its turn can be late too.
check "a retry of one, with an expected failure" 0 1 Passed 1 0 0 0 1
echo 'not json' > "$tmp/bad.json"
for f in bad.json none.json; do
  if bash "$here/ui-run-passed.sh" "$tmp/$f" 43 > /dev/null; then echo "FAIL $f passed"; fails=$((fails + 1)); else echo "ok   $f"; fi
done

# The one expected failure the gate accepts is turnDevice()'s: another would hide a real one.
uses=$(grep -rn 'XCTExpectFailure' "$here/.." --include='*.swift' || true)
if [ "$(printf '%s\n' "$uses" | grep -c .)" != 1 ] || ! printf '%s' "$uses" | grep -q 'Rotation.swift:.*may not confirm a turn in time'; then
  echo "FAIL XCTExpectFailure is used outside turnDevice():"; echo "$uses"; fails=$((fails + 1))
else
  echo "ok   turnDevice() has the only XCTExpectFailure"
fi

# The UI tests start no audio hardware (#128): each place that launches the app passes -silent.
# Counted per file, comments left out: as many `.launch()` calls as `launchArguments = [... "-silent" ...]` lines.
silent() { # <dir of Swift files>
  local f code launches args any=0
  for f in "$1"/*.swift; do
    code=$(sed 's,//.*,,' "$f")
    launches=$(printf '%s\n' "$code" | grep -c '\.launch()' || true)
    args=$(printf '%s\n' "$code" | grep -c 'launchArguments = .*"-silent"' || true)
    if [ "$launches" != "$args" ]; then echo "$f: $launches launches, $args with -silent"; return 1; fi
    any=$((any + launches))
  done
  [ "$any" -gt 0 ]
}
if silent "$here/../ByrdmanUITests"; then echo "ok   every UI test launch is -silent"
else echo "FAIL a UI test launches the app without -silent"; fails=$((fails + 1)); fi
mkdir "$tmp/ui"
for bad in 'a.launch()' 'a.launchArguments += ["-silent"]; a.launch()' 'a.launchArguments = ["-x"] // "-silent"
a.launch()'; do
  printf '%s\n' "$bad" > "$tmp/ui/T.swift"
  if silent "$tmp/ui" > /dev/null; then echo "FAIL the -silent guard misses: $bad"; fails=$((fails + 1)); else echo "ok   the -silent guard sees: $bad"; fi
done

if [ "$fails" -ne 0 ]; then echo "$fails failed"; exit 1; fi
echo "all passed"
