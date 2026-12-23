#!/bin/bash
# A Release archive of the app for a device (#34): the same command for CI's unsigned check (the ios-app
# job in .github/workflows/ci.yml) and the TestFlight upload (.github/workflows/testflight.yml), so a PR
# proves the archive the upload makes still builds.
#
# The build number (CFBundleVersion) is 100 + the workflow's run number: strictly increasing within each
# workflow, and above the 1 that project.yml keeps for every other build (local, simulator, tests). The
# marketing version (CFBundleShortVersionString) stays project.yml's MARKETING_VERSION.
#
# Needs, from the repo root: the device framework (`./gradlew :engine:linkReleaseFrameworkIosArm64`) and
# the generated project (`xcodegen generate` in iosApp/). Extra arguments go to xcodebuild as they are.
# Both workflows archive unsigned (CODE_SIGNING_ALLOWED=NO); the upload adds its team, and its export
# step signs the archive for distribution.
#
# Usage: archive.sh <archive path> <run number> [xcodebuild arguments...]
set -euo pipefail
if [ $# -lt 2 ]; then echo "usage: archive.sh <archive path> <run number> [xcodebuild arguments...]" >&2; exit 2; fi
out=$1 run=$2; shift 2
case $run in ''|*[!0-9]*) echo "::error::run number is not a number: '$run'"; exit 2 ;; esac
build=$((100 + run))

echo "archive: build number $build, into $out"
if ! xcodebuild archive -project iosApp/Byrdman.xcodeproj -scheme Byrdman -configuration Release \
  -destination 'generic/platform=iOS' -archivePath "$out" -derivedDataPath build/archive-dd \
  CURRENT_PROJECT_VERSION="$build" "$@" 2>&1 | tail -n 40; then
  echo "::error::xcodebuild archive failed"; exit 1
fi

app="$out/Products/Applications/Byrdman.app"
[ -d "$app" ] || { echo "::error::$app is missing from the archive"; exit 1; }
plist="$app/Info.plist"
got=$(plutil -extract CFBundleVersion raw -o - "$plist")
[ "$got" = "$build" ] || { echo "::error::CFBundleVersion is '$got', want $build"; exit 1; }
version=$(plutil -extract CFBundleShortVersionString raw -o - "$plist")
[ -n "$version" ] || { echo "::error::no CFBundleShortVersionString"; exit 1; }
[ "$(plutil -extract ITSAppUsesNonExemptEncryption raw -o - "$plist")" = "false" ] \
  || { echo "::error::ITSAppUsesNonExemptEncryption is not NO"; exit 1; }
[ -f "$app/Assets.car" ] || { echo "::error::$app has no Assets.car (no app icon)"; exit 1; }
# A device binary, not a simulator one.
platform=$(plutil -extract DTPlatformName raw -o - "$plist")
[ "$platform" = "iphoneos" ] || { echo "::error::DTPlatformName is '$platform', want iphoneos"; exit 1; }
# The Ogg sounds are dropped from the bundle (iOS plays the CAF files).
if [ -d "$app/assets/audio" ]; then echo "::error::$app still carries the Ogg sounds"; exit 1; fi
echo "archive: Byrdman $version ($build), $(du -sh "$app" | cut -f1)"
