#!/bin/bash
# Picks the simulators the iOS app's CI job (#33) runs on, from the newest iOS $IOS_MAJOR runtime
# installed (26 unless set; runtimes compared as version numbers, so iOS 26.10 is newer than 26.2): an
# iPhone (a Pro if there is one), an 11-inch and a 13-inch iPad Pro; plus `storekit`, an iPhone on the
# exact runtime $STOREKIT_IOS (e.g. 26-2) for the StoreKitTest cases (#35), or on the newest if unset.
# Writes `iphone=`, `ipad11=`, `ipad13=` and `storekit=` (UDIDs), their names and `runtime=` to
# $GITHUB_OUTPUT (or stdout).
set -euo pipefail

major=${IOS_MAJOR:-26}
only=${STOREKIT_IOS:-}

json=$(xcrun simctl list devices available -j)

pick() {
  echo "$json" | jq -r --arg re "$1" --arg major "$major" --arg only "${2:-}" '
    [.devices | to_entries[]
     | select(if $only == "" then (.key | test("SimRuntime\\.iOS-" + $major + "(-|$)")) else (.key | endswith("SimRuntime.iOS-" + $only)) end)
     | .key as $rt
     | ($rt | capture("iOS-(?<v>[0-9-]+)$").v | split("-") | map(tonumber)) as $ver
     | .value[] | select(.name | test($re)) | {rt: $rt, ver: $ver, udid, name}]
    | sort_by(.ver) | last | if . == null then "" else "\(.udid)|\(.name)|\(.rt)" end'
}

iphone=$(pick '^iPhone [0-9]+ Pro$')
[ -n "$iphone" ] || iphone=$(pick '^iPhone')
ipad11=$(pick '^iPad Pro 11-inch')
ipad13=$(pick '^iPad Pro 13-inch')
storekit=$(pick '^iPhone [0-9]+ Pro$' "$only")
[ -n "$storekit" ] || storekit=$(pick '^iPhone' "$only")

out=${GITHUB_OUTPUT:-/dev/stdout}
for v in iphone ipad11 ipad13 storekit; do
  val=${!v}
  if [ -z "$val" ]; then
    echo "no simulator for $v" >&2
    xcrun simctl list devices available >&2
    exit 1
  fi
  udid=${val%%|*}
  rest=${val#*|}
  name=${rest%%|*}
  rt=${rest#*|}
  echo "$v=$udid" >> "$out"
  echo "${v}_name=$name" >> "$out"
  echo "$v: $name ($udid) on ${rt##*.}" >&2
  if [ "$v" = iphone ]; then echo "runtime=${rt##*.}" >> "$out"; fi
done
