#!/usr/bin/env bash
# Remakes store/graphics/icon-512.png and feature-1024x500.png from the game's own art (#141).
# Run from the repo root: bash store/graphics/tools/render.sh
# Not part of the app build: it compiles the app's Kotlin, then runs StoreGraphics.java against those classes.
# The title is set in the committed Roboto Bold (tools/fonts, Apache-2.0); StoreGraphics fails without it.
set -euo pipefail
cd "$(dirname "$0")/../../.."
# On Windows, default to the SDK's usual place; elsewhere Gradle reads local.properties.
if [ -z "${ANDROID_HOME:-}" ] && [ -n "${LOCALAPPDATA:-}" ]; then
  export ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"
fi
./gradlew -q :androidApp:compileDebugKotlin
app=androidApp/build/intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes
core=core/build/classes/kotlin/main
# The Kotlin standard library at the project's Kotlin version, from Gradle's download cache.
kotlin=$(sed -n 's/^kotlin = "\(.*\)"/\1/p' gradle/libs.versions.toml)
stdlib=$(find "${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2" -name "kotlin-stdlib-$kotlin.jar" | head -1)
[ -n "$stdlib" ] || { echo "kotlin-stdlib-$kotlin.jar is not in the Gradle cache" >&2; exit 1; }
sep=":"
case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";"; stdlib=$(cygpath -w "$stdlib");; esac
java -cp "$app$sep$core$sep$stdlib" store/graphics/tools/StoreGraphics.java \
  androidApp/src/main/res androidApp/src/main/assets/kenney/tiles.png store/graphics store/graphics/tools/fonts/Roboto-Bold.ttf
