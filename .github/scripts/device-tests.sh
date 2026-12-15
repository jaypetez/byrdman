#!/usr/bin/env bash
# Runs :androidApp's instrumented tests on the one emulator the `device` workflow started, then counts them:
# Gradle can say BUILD SUCCESSFUL after a failed install, so 0 tests run is a failure.
set -uo pipefail

results=androidApp/build/outputs/androidTest-results/connected
mkdir -p build/device
adb logcat -c || true
adb logcat -v threadtime > build/device/logcat.txt &
logcat=$!

status=0
./gradlew --no-daemon :androidApp:connectedDebugAndroidTest \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true || status=$?
kill "$logcat" 2>/dev/null || true

# Sums one attribute over the <testsuite> elements of every result file.
total() {
  find "$results" -name '*.xml' -exec grep -ho '<testsuite [^>]*>' {} + 2>/dev/null \
    | grep -o " $1=\"[0-9]*\"" | grep -o '[0-9]*' | awk '{ n += $1 } END { print n + 0 }'
}
tests=$(total tests) failures=$(total failures) errors=$(total errors) skipped=$(total skipped)
line="device tests run: $tests, failures: $failures, errors: $errors, skipped: $skipped (gradle exit $status)"
echo "$line"
[ -z "${GITHUB_STEP_SUMMARY:-}" ] || echo "$line" >> "$GITHUB_STEP_SUMMARY"

[ "$status" -eq 0 ] && [ "$tests" -gt 0 ] && [ "$failures" -eq 0 ] && [ "$errors" -eq 0 ]
