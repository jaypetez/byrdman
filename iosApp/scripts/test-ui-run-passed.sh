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

# The UI tests start no audio hardware (#128): launchSilent() (Launch.swift) has the only launch, and the only
# arguments. Comments left out.
silent() { # <dir of Swift files>
  local code
  code=$(for f in "$1"/*.swift; do sed 's,//.*,,' "$f"; done)
  [ "$(printf '%s\n' "$code" | grep -oE '\.launch\(\)' | grep -c .)" = 1 ] &&
    [ "$(printf '%s\n' "$code" | grep -o 'launchArguments' | grep -c .)" = 1 ] &&
    printf '%s\n' "$code" | grep -q 'launchArguments = \["-silent"\] + arguments'
}
if silent "$here/../ByrdmanUITests"; then echo "ok   launchSilent() has the UI tests' only launch"
else echo "FAIL a UI test launches the app without launchSilent()"; fails=$((fails + 1)); fi
mkdir "$tmp/ui"
for bad in 'a.launch()' 'a.launch(); a.launch()' 'a.launchArguments += ["-x"]' 'a.launchArguments = []'; do
  cp "$here/../ByrdmanUITests/Launch.swift" "$tmp/ui/"; printf '%s\n' "$bad" > "$tmp/ui/T.swift"
  if silent "$tmp/ui"; then echo "FAIL the launch guard misses: $bad"; fails=$((fails + 1)); else echo "ok   the launch guard sees: $bad"; fi
done
printf '%s\n' 'a.launch() // a.launchArguments = ["-silent"] + arguments' > "$tmp/ui/Launch.swift"; rm "$tmp/ui/T.swift"
if silent "$tmp/ui"; then echo "FAIL the launch guard takes a comment for an argument"; fails=$((fails + 1)); else echo "ok   the launch guard leaves comments out"; fi

if [ "$fails" -ne 0 ]; then echo "$fails failed"; exit 1; fi
echo "all passed"
