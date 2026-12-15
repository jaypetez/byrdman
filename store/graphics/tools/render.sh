#!/usr/bin/env bash
# Remakes store/graphics/icon-512.png and feature-1024x500.png from the game's own art (#141),
# and the iOS app icon iosApp/Byrdman/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png (#103).
# Run from the repo root: bash store/graphics/tools/render.sh
# Not part of the app build: it compiles :core and :engine for the JVM, then runs StoreGraphics.java against those classes.
# The title is set in the committed Roboto Bold (tools/fonts, Apache-2.0); StoreGraphics fails without it.
set -euo pipefail
cd "$(dirname "$0")/../../.."
# On Windows, default to the SDK's usual place; elsewhere Gradle reads local.properties.
if [ -z "${ANDROID_HOME:-}" ] && [ -n "${LOCALAPPDATA:-}" ]; then
  export ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"
fi
# The art and TimeOfDay live in the KMP modules :engine and :core; their JVM classes are enough.
./gradlew -q :core:compileKotlinJvm :engine:compileKotlinJvm
engine=engine/build/classes/kotlin/jvm/main
core=core/build/classes/kotlin/jvm/main
# The Kotlin standard library at the project's Kotlin version, from Gradle's download cache.
kotlin=$(sed -n 's/^kotlin = "\(.*\)"/\1/p' gradle/libs.versions.toml)
stdlib=$(find "${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2" -name "kotlin-stdlib-$kotlin.jar" | head -1)
[ -n "$stdlib" ] || { echo "kotlin-stdlib-$kotlin.jar is not in the Gradle cache" >&2; exit 1; }
sep=":"
case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=";"; stdlib=$(cygpath -w "$stdlib");; esac
java -cp "$engine$sep$core$sep$stdlib" store/graphics/tools/StoreGraphics.java \
  androidApp/src/main/res androidApp/src/main/assets/kenney/tiles.png store/graphics store/graphics/tools/fonts/Roboto-Bold.ttf \
  iosApp/Byrdman/Assets.xcassets/AppIcon.appiconset
