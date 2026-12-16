#!/bin/bash
# Tests for ui-infra-failures.sh (#63): only a run whose every failure is a simulator launch or
# terminate error may be retried; a real test failure never is. Run by CI's build-test job (needs jq).
set -euo pipefail

here=$(cd "$(dirname "$0")" && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
fails=0

LAUNCH='Failed to launch <XCUIApplicationImpl: 0x10285db00 com.jaypetez.byrdman at /Users/runner/work/byrdman/byrdman/build/dd/Build/Products/Debug-iphonesimulator/Byrdman.app> via Xcode: Timed out while launching application via Xcode.'
ASSERTION='Failed to get background assertion for target app with pid 42311: No failure details provided'
TERMINATE='Failed to terminate com.jaypetez.byrdman:16466: Failed to terminate com.jaypetez.byrdman:0'
REAL='XCTAssertTrue failed - never saw paused=1 in 30s; app state: 4; status: screen=Playing stage=1-2 paused=0'
CRASH='Application com.jaypetez.byrdman crashed in Byrdman.GameViewController.status()'

# failure <target> <test> <text>: one testFailures entry.
failure() { jq -n --arg t "$1" --arg id "$2" --arg x "$3" '{targetName: $t, testIdentifierString: $id, testName: ($id | split("/")[1]), failureText: $x}'; }

# summary <file> <result> <total> <passed> <failed> <skipped> [failure-json...]; $EXPECTED: expected failures (0)
summary() {
  local f=$1 result=$2 total=$3 passed=$4 failed=$5 skipped=$6; shift 6
  printf '%s\n' "$@" | jq -s --arg r "$result" --argjson t "$total" --argjson p "$passed" --argjson fl "$failed" --argjson s "$skipped" --argjson e "${EXPECTED:-0}" \
    '{result: $r, totalTestCount: $t, passedTests: $p, failedTests: $fl, skippedTests: $s, expectedFailures: $e, testFailures: .}' > "$tmp/$f"
}

# check <name> <file> <expected-count> <want-exit> [want-output]
check() {
  local name=$1 file=$2 n=$3 want=$4 wantOut=${5:-} out code=0
  out=$(bash "$here/ui-infra-failures.sh" "$tmp/$file" "$n") || code=$?
  if [ "$code" != "$want" ] || [ "$out" != "$wantOut" ]; then
    echo "FAIL $name: exit $code (want $want), output [$out] (want [$wantOut])"
    fails=$((fails + 1))
  else
    echo "ok   $name"
  fi
}

# Run 48930766480, iPad 13-inch: a launch timeout, then no background assertion. Both retryable.
summary r1.json Failed 7 5 2 0 \
  "$(failure ByrdmanUITests 'PlayThroughUITests/testA21x9WindowLaysOutTheTitle()' "$LAUNCH")" \
  "$(failure ByrdmanUITests 'PlayThroughUITests/testAResizeMidRunKeepsTheRun()' "$ASSERTION")"
check "launch timeout and background assertion" r1.json 7 0 \
  "$(printf '%s\n' ByrdmanUITests/PlayThroughUITests/testA21x9WindowLaysOutTheTitle ByrdmanUITests/PlayThroughUITests/testAResizeMidRunKeepsTheRun)"

# Run 48929187786, iPad 11-inch: the previous instance would not terminate. Retryable.
summary r2.json Failed 7 6 1 0 "$(failure ByrdmanUITests 'PlayThroughUITests/testFullAndTallWindowsLayOutTheMap()' "$TERMINATE")"
check "terminate failure" r2.json 7 0 ByrdmanUITests/PlayThroughUITests/testFullAndTallWindowsLayOutTheMap

# A tolerated late rotation (#127) in another test doesn't stop the retry; it doesn't excuse a real failure or a missing test.
EXPECTED=1 summary late.json Failed 7 5 1 0 "$(failure ByrdmanUITests 'PlayThroughUITests/testA21x9WindowLaysOutTheTitle()' "$LAUNCH")"
check "launch timeout beside an expected failure" late.json 7 0 ByrdmanUITests/PlayThroughUITests/testA21x9WindowLaysOutTheTitle
EXPECTED=1 summary late-real.json Failed 7 5 1 0 "$(failure ByrdmanUITests 'PlayThroughUITests/testLosingFocusPausesTheRun()' "$REAL")"
check "assertion failure beside an expected failure" late-real.json 7 1
EXPECTED=1 summary late-missing.json Failed 7 4 1 0 "$(failure ByrdmanUITests 'PlayThroughUITests/testA21x9WindowLaysOutTheTitle()' "$LAUNCH")"
check "a test not accounted for beside an expected failure" late-missing.json 7 1

# A real assertion failure is never retried.
summary real.json Failed 7 6 1 0 "$(failure ByrdmanUITests 'PlayThroughUITests/testLosingFocusPausesTheRun()' "$REAL")"
check "assertion failure" real.json 7 1

# A crash is never retried.
summary crash.json Failed 7 6 1 0 "$(failure ByrdmanUITests 'PlayThroughUITests/testLosingFocusPausesTheRun()' "$CRASH")"
check "crash" crash.json 7 1

# A simulator error alongside a real failure: the whole device fails, nothing is retried.
summary mixed.json Failed 7 5 2 0 \
  "$(failure ByrdmanUITests 'PlayThroughUITests/testA21x9WindowLaysOutTheTitle()' "$LAUNCH")" \
  "$(failure ByrdmanUITests 'PlayThroughUITests/testLosingFocusPausesTheRun()' "$REAL")"
check "simulator error with a real failure" mixed.json 7 1

# One test with a simulator error and a second failure of its own.
summary same.json Failed 7 6 1 0 \
  "$(failure ByrdmanUITests 'PlayThroughUITests/testA21x9WindowLaysOutTheTitle()' "$TERMINATE")" \
  "$(failure ByrdmanUITests 'PlayThroughUITests/testA21x9WindowLaysOutTheTitle()' "$REAL")"
check "one test, simulator error and a real failure" same.json 7 1

# A test missing from the run (6 of 7) is not made up by a retry.
summary missing.json Failed 6 5 1 0 "$(failure ByrdmanUITests 'PlayThroughUITests/testA21x9WindowLaysOutTheTitle()' "$LAUNCH")"
check "a test missing" missing.json 7 1

# A skipped test is not made up by a retry.
summary skipped.json Failed 7 5 1 1 "$(failure ByrdmanUITests 'PlayThroughUITests/testA21x9WindowLaysOutTheTitle()' "$LAUNCH")"
check "a test skipped" skipped.json 7 1

# A failed test with no failure listed: unknown cause, not retried.
summary unlisted.json Failed 7 5 2 0 "$(failure ByrdmanUITests 'PlayThroughUITests/testA21x9WindowLaysOutTheTitle()' "$LAUNCH")"
check "a failed test with no failure listed" unlisted.json 7 1

# The unit-test bundle (golden frames) launches no app through XCUIApplication: never retried.
summary unit.json Failed 7 6 1 0 "$(failure ByrdmanTests 'GoldenFrameTests/testEveryGoldenSceneMatchesTheReferenceWithinTolerance()' "$LAUNCH")"
check "unit-test bundle" unit.json 7 1

# Another app's launch timeout is not ours.
summary other.json Failed 7 6 1 0 "$(failure ByrdmanUITests 'PlayThroughUITests/testA21x9WindowLaysOutTheTitle()' "${LAUNCH//com.jaypetez.byrdman/com.apple.Preferences}")"
check "another app" other.json 7 1

# A passing run has nothing to retry.
summary pass.json Passed 7 7 0 0
check "passed run" pass.json 7 1

# A missing summary file is not retried.
check "no summary" nothing.json 7 1

# A background-assertion failure names no app and `activate()` could raise it mid-test: alone, it is not
# a simulator launch error, so it is not retried (review 6313328012).
summary bga.json Failed 7 6 1 0 "$(failure ByrdmanUITests 'PlayThroughUITests/testLosingFocusPausesTheRun()' "$ASSERTION")"
check "background assertion alone" bga.json 7 1

# ...but beside a terminate failure in the same run it is that failure's aftermath.
summary bgt.json Failed 7 5 2 0 \
  "$(failure ByrdmanUITests 'PlayThroughUITests/testFullAndTallWindowsLayOutTheMap()' "$TERMINATE")" \
  "$(failure ByrdmanUITests 'PlayThroughUITests/testLosingFocusPausesTheRun()' "$ASSERTION")"
check "background assertion after a terminate failure" bgt.json 7 0 \
  "$(printf '%s\n' ByrdmanUITests/PlayThroughUITests/testFullAndTallWindowsLayOutTheMap ByrdmanUITests/PlayThroughUITests/testLosingFocusPausesTheRun)"

# checkl <name> <file> <ledger> <want-exit> [want-output]: as check, with a ledger shared across devices.
checkl() {
  local name=$1 file=$2 led=$3 want=$4 wantOut=${5:-} out code=0
  out=$(bash "$here/ui-infra-failures.sh" "$tmp/$file" 7 "$tmp/$led") || code=$?
  if [ "$code" != "$want" ] || [ "$out" != "$wantOut" ]; then
    echo "FAIL $name: exit $code (want $want), output [$out] (want [$wantOut])"
    fails=$((fails + 1))
  else
    echo "ok   $name"
  fi
}
want() { # <ledger> <expected contents>
  local got; got=$(tr -d '\r' < "$tmp/$1")
  if [ "$got" != "$2" ]; then echo "FAIL ledger $1: [$got] (want [$2])"; fails=$((fails + 1)); else echo "ok   ledger $1"; fi
}
TAB=$'\t'

# The first device's retry is recorded in the ledger.
checkl "first device, launch timeout" r1.json led1 0 \
  "$(printf '%s\n' ByrdmanUITests/PlayThroughUITests/testA21x9WindowLaysOutTheTitle ByrdmanUITests/PlayThroughUITests/testAResizeMidRunKeepsTheRun)"
want led1 "PlayThroughUITests/testA21x9WindowLaysOutTheTitle()${TAB}launch
PlayThroughUITests/testAResizeMidRunKeepsTheRun()${TAB}assertion"

# The same test with the same error on a second device in the run: not retried, and the ledger is unchanged.
summary again.json Failed 7 6 1 0 "$(failure ByrdmanUITests 'PlayThroughUITests/testA21x9WindowLaysOutTheTitle()' "${LAUNCH//0x10285db00/0x20000aa00}")"
checkl "same test, same error, second device" again.json led1 1
want led1 "PlayThroughUITests/testA21x9WindowLaysOutTheTitle()${TAB}launch
PlayThroughUITests/testAResizeMidRunKeepsTheRun()${TAB}assertion"

# Another test, or the same test with another kind of error, on a second device is retried.
checkl "another test, second device" r2.json led1 0 ByrdmanUITests/PlayThroughUITests/testFullAndTallWindowsLayOutTheMap
summary other-kind.json Failed 7 6 1 0 "$(failure ByrdmanUITests 'PlayThroughUITests/testA21x9WindowLaysOutTheTitle()' "$TERMINATE")"
checkl "same test, another error, second device" other-kind.json led1 0 ByrdmanUITests/PlayThroughUITests/testA21x9WindowLaysOutTheTitle

# A run that is not retried adds nothing to the ledger.
checkl "real failure with a ledger" real.json led2 1
if [ -s "$tmp/led2" ]; then echo "FAIL ledger led2 written"; fails=$((fails + 1)); else echo "ok   ledger led2 empty"; fi

if [ "$fails" -ne 0 ]; then echo "$fails failed"; exit 1; fi
echo "all passed"
