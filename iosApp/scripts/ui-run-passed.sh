#!/bin/bash
# Decides whether one device's iOS test run passed (#127). Reads the summary JSON that
# `xcrun xcresulttool get test-results summary` writes.
#
# Usage: ui-run-passed.sh <summary.json> <expected-test-count>
# Exit 0 when every expected test ran and none failed or was skipped; exit 1 otherwise. 0 tests never pass.
#
# A test that recorded an expected failure counts as run and not failed, though Xcode leaves it out of
# `passedTests`. The only one is the late rotation in PlayThroughUITests.turn() (#63), where the window-shape
# poll after it is the real check. test-ui-run-passed.sh keeps it the only one: an XCTExpectFailure
# anywhere else fails there. Each one accepted here is posted as a warning.
set -euo pipefail

summary=$1
expected=$2

known=$(jq -er --argjson expected "$expected" '
  (.expectedFailures // 0) as $known
  | if $expected > 0
       and .result == "Passed"
       and (.totalTestCount // 0) == $expected
       and (.failedTests // 0) == 0
       and (.skippedTests // 0) == 0
       and (.passedTests // 0) > 0
       and ((.passedTests // 0) + $known) == $expected
    then $known
    else error("not every test passed")
    end
' "$summary" 2>/dev/null) || exit 1
if [ "$known" -gt 0 ]; then
  echo "::warning::$(basename "$summary"): $known test(s) passed with the expected late-rotation failure (#63, #127)"
fi
