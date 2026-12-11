#!/bin/bash
# Frame times on the simulator (#33): installs a Release build of the app (built with TEST_HOOKS for its
# -timing switch) on simulator $1 and plays each of the busiest stages for $SECONDS_EACH seconds,
# appending one JSON line per stage to $2. $3 names the GC the framework was built with, $4 is the app.
# $5 is the mode: "replay" (the autopilot's inputs worked out before the run and played back, so the
# frames measure the host, the sim and the renderer alone) or "live" (the autopilot deciding each tick,
# its look-ahead included). Each line carries the GC's collections during the measured frames.
# Simulator numbers: a Mac's CPU and GPU, not an iPhone's. Device numbers come with #34.
# Exits 1 if any stage gave no result.
set -uo pipefail

udid=$1
out=$2
gc=$3
app=$4
mode=${5:-live}
seconds=${SECONDS_EACH:-20}
# The bosses, the Night city (World 7) and the Reef (World 8).
stages=${STAGES:-"3-5:boss 6-5:boss 10-5:boss 7-2 7-4 8-2 8-4"}
replay=()
[ "$mode" = replay ] && replay=(-replay)
missing=0

xcrun simctl boot "$udid" 2>/dev/null || true
xcrun simctl bootstatus "$udid" -b
xcrun simctl install "$udid" "$app"

# One run of stage $1: prints its JSON line, or nothing (the log goes to stderr).
run_stage() {
  local log line
  log=$(mktemp)
  xcrun simctl launch --console --terminate-running-process "$udid" com.jaypetez.byrdman \
    -timing "$1" -seconds "$seconds" -gc "$gc" ${replay[@]+"${replay[@]}"} > "$log" 2>&1 &
  local pid=$!
  # The run takes $seconds after a second of warm-up (and the boss fast-forward): allow plenty.
  for _ in $(seq 1 $((seconds * 4 + 120))); do
    kill -0 "$pid" 2>/dev/null || break
    sleep 1
  done
  kill "$pid" 2>/dev/null || true
  line=$(grep -o 'FRAMETIMES .*' "$log" | head -1 | sed 's/^FRAMETIMES //; s/} status=.*/}/')
  # The console can lose the app's last line as it exits: the app writes it to a file too.
  if [ -z "$line" ]; then
    local data
    data=$(xcrun simctl get_app_container "$udid" com.jaypetez.byrdman data 2>/dev/null || true)
    [ -n "$data" ] && [ -f "$data/Documents/frametimes.json" ] && line=$(head -1 "$data/Documents/frametimes.json")
  fi
  if [ -z "$line" ]; then
    echo "$1 ($gc, $mode): no frame times; log:" >&2
    tail -20 "$log" >&2
  fi
  rm -f "$log"
  echo "$line"
}

for s in $stages; do
  line=$(run_stage "$s")
  # One retry, logged: a simulator launch sometimes fails on a busy runner.
  if [ -z "$line" ]; then
    echo "$s ($gc, $mode): retrying once" >&2
    line=$(run_stage "$s")
  fi
  if [ -n "$line" ]; then
    echo "$line" >> "$out"
    echo "$s ($gc, $mode): $line"
  else
    echo "{\"stage\":\"$s\",\"gc\":\"$gc\",\"mode\":\"$mode\",\"error\":\"no result\"}" >> "$out"
    missing=$((missing + 1))
  fi
done

if [ "$missing" -gt 0 ]; then
  echo "::error::$missing stage(s) gave no frame times ($gc GC, $mode)"
  exit 1
fi
