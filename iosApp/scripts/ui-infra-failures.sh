#!/bin/bash
# Decides whether a failed iOS test run (#63) failed only because the simulator could not launch or
# terminate the app, never because a test's own check failed. Reads the summary JSON that
# `xcrun xcresulttool get test-results summary` writes for one device's run.
#
# Usage: ui-infra-failures.sh <summary.json> <expected-test-count> [ledger]
# Exit 0 and print the failed tests, one `Target/Class/testName` per line (for `-only-testing:`), when
# every failure is one of the simulator errors below; exit 1 (printing nothing) otherwise.
#
# Retryable, each raised by XCUIApplication's `app.launch()` (the UI tests' first step) before the app runs:
#   - launch: "Failed to launch <...com.jaypetez.byrdman...> via Xcode: Timed out while launching application
#     via Xcode." (run 48930766480, iPad 13-inch)
#   - terminate: "Failed to terminate com.jaypetez.byrdman:N" (run 48929187786, iPad 11-inch; launch() ends
#     the previous instance first)
#   - assertion: "Failed to get background assertion for target app with pid N". Its text names no app,
#     and `activate()` mid-test could raise it too, so it counts only as the aftermath of a launch or
#     terminate failure in the same run (run 48930766480: the test after the launch timeout).
# Anything else fails the run: an assertion, a crash, a missing, skipped or unlisted test, a unit-test
# (ByrdmanTests) failure, one test with a simulator error and another failure, or a background
# assertion failure with no launch or terminate failure beside it.
#
# A test with an expected failure (a late rotation, see ui-run-passed.sh, #127) counts as run and not failed.
#
# [ledger] is a file shared by the devices of one CI run: one `test<TAB>kind` line per retried failure.
# If a test fails with the same kind of simulator error as on an earlier device, the run is not retried:
# a test that keeps failing to launch is more likely an app that hangs at startup than a slow simulator.
# On a retry, this script appends the current failures to the ledger.
set -euo pipefail

summary=$1
expected=$2
ledger=${3:-}
seen=""
if [ -n "$ledger" ] && [ -f "$ledger" ]; then seen=$(tr -d '\r' < "$ledger"); fi

if ! out=$(jq -er --argjson expected "$expected" --arg seen "$seen" '
  def kind:
    if test("^Failed to launch <XCUIApplicationImpl: [^<>]* com\\.jaypetez\\.byrdman at [^<>]*> via Xcode: Timed out while launching application via Xcode\\.?$") then "launch"
    elif test("^Failed to terminate com\\.jaypetez\\.byrdman:[0-9]+:") then "terminate"
    elif test("^Failed to get background assertion for target app with pid [0-9]+:") then "assertion"
    else "other" end;
  (.testFailures // []) as $f
  | ($f | map(.testIdentifierString) | unique) as $tests
  | ($f | map(if (.failureText | type) == "string" then (.failureText | kind) else "other" end)) as $kinds
  | ([range(0; $f | length) | "\($f[.].testIdentifierString)\t\($kinds[.])"] | unique) as $pairs
  | ($seen | split("\n") | map(select(length > 0))) as $before
  | if .result == "Failed"
       and (.totalTestCount // 0) == $expected
       and (.skippedTests // 0) == 0
       and ($f | length) > 0
       and (.failedTests // 0) == ($tests | length)
       and ((.passedTests // 0) + (.failedTests // 0) + (.expectedFailures // 0)) == $expected
       and all($f[]; .targetName == "ByrdmanUITests"
                     and (.testIdentifierString | test("^[A-Za-z0-9_]+/test[A-Za-z0-9_]+\\(\\)$")))
       and all($kinds[]; . != "other")
       and (($kinds | index("assertion")) == null or ($kinds | index("launch")) != null or ($kinds | index("terminate")) != null)
       and all($pairs[]; . as $p | ($before | any(. == $p)) | not)
    then ($tests | map("ByrdmanUITests/" + rtrimstr("()")) | .[]), ($pairs | map("LEDGER\t" + .) | .[])
    else error("not only simulator launch or terminate errors")
    end
' "$summary" 2>/dev/null); then
  exit 1
fi
out=${out//$'\r'/}
if [ -n "$ledger" ]; then printf '%s\n' "$out" | awk -F'\t' '$1 == "LEDGER" { print $2 "\t" $3 }' >> "$ledger"; fi
printf '%s\n' "$out" | grep -v '^LEDGER' || true
