#!/bin/bash
# Decides whether a failed iOS test run (#63) failed only because the simulator could not launch or
# terminate the app, never because a test's own check failed. Reads the summary JSON that
# `xcrun xcresulttool get test-results summary` writes for one device's run.
#
# Usage: ui-infra-failures.sh <summary.json> <expected-test-count>
# Exit 0 and print the failed tests, one `Target/Class/testName` per line (for `-only-testing:`), when
# every failure is one of the simulator errors below; exit 1 (printing nothing) otherwise.
#
# Retryable, each raised by XCUIApplication's `app.launch()` (the UI tests' first step) before the app runs:
#   - "Failed to launch <...com.jaypetez.byrdman...> via Xcode: Timed out while launching application via Xcode."
#     (run 48930766480, iPad 13-inch)
#   - "Failed to get background assertion for target app with pid N" (the same run, the next test)
#   - "Failed to terminate com.jaypetez.byrdman:N" (run 48929187786, iPad 11-inch; launch() ends the
#     previous instance first)
# Anything else fails the run: an assertion, a crash, a missing, skipped or unlisted test, a unit-test
# (ByrdmanTests) failure, or one test with a simulator error and another failure.
set -euo pipefail

summary=$1
expected=$2

if ! out=$(jq -er --argjson expected "$expected" '
  def infra:
    test("^Failed to launch <XCUIApplicationImpl: [^<>]* com\\.jaypetez\\.byrdman at [^<>]*> via Xcode: Timed out while launching application via Xcode\\.?$")
    or test("^Failed to get background assertion for target app with pid [0-9]+:")
    or test("^Failed to terminate com\\.jaypetez\\.byrdman:[0-9]+:");
  (.testFailures // []) as $f
  | ($f | map(.testIdentifierString) | unique) as $tests
  | if .result == "Failed"
       and (.totalTestCount // 0) == $expected
       and (.skippedTests // 0) == 0
       and (.expectedFailures // 0) == 0
       and ($f | length) > 0
       and (.failedTests // 0) == ($tests | length)
       and ((.passedTests // 0) + (.failedTests // 0)) == $expected
       and all($f[]; .targetName == "ByrdmanUITests" and (.failureText | type) == "string" and (.failureText | infra)
                     and (.testIdentifierString | test("^[A-Za-z0-9_]+/test[A-Za-z0-9_]+\\(\\)$")))
    then $tests | map("ByrdmanUITests/" + rtrimstr("()")) | .[]
    else error("not only simulator launch or terminate errors")
    end
' "$summary" 2>/dev/null); then
  exit 1
fi
printf '%s\n' "${out//$'\r'/}"
