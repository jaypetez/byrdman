#!/bin/bash
# Picks the simulators the iOS app's CI job (#33) runs on, from the newest iOS runtime installed: an
# iPhone (a Pro if there is one), an 11-inch and a 13-inch iPad Pro. Writes `iphone=`, `ipad11=` and
# `ipad13=` (UDIDs) and their names to $GITHUB_OUTPUT (or stdout).
set -euo pipefail

json=$(xcrun simctl list devices available -j)

pick() {
  echo "$json" | jq -r --arg re "$1" '
    [.devices | to_entries[] | select(.key | test("SimRuntime.iOS")) | .key as $rt
     | .value[] | select(.name | test($re)) | {rt: $rt, udid, name}]
    | sort_by(.rt) | last | if . == null then "" else "\(.udid)|\(.name)" end'
}

iphone=$(pick '^iPhone [0-9]+ Pro$')
[ -n "$iphone" ] || iphone=$(pick '^iPhone')
ipad11=$(pick '^iPad Pro 11-inch')
ipad13=$(pick '^iPad Pro 13-inch')

out=${GITHUB_OUTPUT:-/dev/stdout}
for v in iphone ipad11 ipad13; do
  val=${!v}
  if [ -z "$val" ]; then
    echo "no simulator for $v" >&2
    xcrun simctl list devices available >&2
    exit 1
  fi
  echo "$v=${val%%|*}" >> "$out"
  echo "${v}_name=${val#*|}" >> "$out"
  echo "$v: ${val#*|} (${val%%|*})" >&2
done
