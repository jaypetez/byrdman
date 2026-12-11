#!/bin/bash
# Frame times on the simulator (#33): installs a Release build of the app (built with TEST_HOOKS for its
# -timing switch) on simulator $1 and plays each of the busiest stages with the autopilot for $SECONDS_EACH
# seconds, appending one JSON line per stage to $2. $3 names the GC the framework was built with.
# Simulator numbers: a Mac's CPU and GPU, not an iPhone's. Device numbers come with #34.
set -uo pipefail

udid=$1
out=$2
gc=$3
app=$4
seconds=${SECONDS_EACH:-20}
# The bosses, the Night city (World 7) and the Reef (World 8).
stages=${STAGES:-"3-5:boss 6-5:boss 10-5:boss 7-2 7-4 8-2 8-4"}

xcrun simctl boot "$udid" 2>/dev/null || true
xcrun simctl bootstatus "$udid" -b
xcrun simctl install "$udid" "$app"

for s in $stages; do
  log=$(mktemp)
  xcrun simctl launch --console --terminate-running-process "$udid" com.jaypetez.byrdman \
    -timing "$s" -seconds "$seconds" -gc "$gc" > "$log" 2>&1 &
  pid=$!
  # The run takes $seconds after a second of warm-up (and the boss fast-forward): allow plenty.
  for _ in $(seq 1 $((seconds * 4 + 120))); do
    kill -0 "$pid" 2>/dev/null || break
    sleep 1
  done
  kill "$pid" 2>/dev/null || true
  line=$(grep -o 'FRAMETIMES .*' "$log" | head -1 | sed 's/^FRAMETIMES //; s/} status=.*/}/')
  if [ -n "$line" ]; then
    echo "$line" >> "$out"
    echo "$s ($gc): $line"
  else
    echo "$s ($gc): no frame times; log:" >&2
    tail -20 "$log" >&2
    echo "{\"stage\":\"$s\",\"gc\":\"$gc\",\"error\":\"no result\"}" >> "$out"
  fi
  rm -f "$log"
done
