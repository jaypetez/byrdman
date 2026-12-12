#!/bin/bash
# The game's sounds for iOS (#36). iOS can't decode Ogg Vorbis, so the Ogg files in Android's assets (the
# source: they stay the only committed copy) are converted at build time into iosApp/build/audio, which
# the app bundle carries as `audio/`:
#   music  audio/music/<name>.caf  AAC-LC in CAF, stereo, 44.1 kHz, 96 kbit/s (constrained VBR): about a
#                                  tenth of Apple Lossless's size (124 MB). AAC adds encoder priming at the
#                                  start and padding at the end; afconvert records both in the CAF's packet
#                                  table ('pakt'), and AVAudioFile drops them when it decodes, so the decoded
#                                  file holds exactly as many samples as the Ogg, starting where the Ogg starts,
#                                  and the loop point stays gapless (#158). AudioTests checks both.
#   sfx    audio/sfx/<id>.caf      16-bit PCM in CAF, mono, 44.1 kHz: decoded once into memory at launch,
#                                  played with no decoder delay.
# Decoding needs oggdec (Homebrew's vorbis-tools) or ffmpeg; encoding needs afconvert (macOS). CI's ios-app
# job installs vorbis-tools and runs this before generating the project; the app target runs it again as
# its first build phase, which only converts what is missing or older than its Ogg (or made in another
# format: a stamp beside the output folder, `.audio-<kind>.format`, names the format its files were made in).
#
# Usage: convert-audio.sh [out-dir]   (default: iosApp/build/audio)
set -euo pipefail
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"

here="$(cd "$(dirname "$0")" && pwd)"
repo="$(cd "$here/../.." && pwd)"
src="$repo/androidApp/src/main/assets/audio"
out="${1:-$repo/iosApp/build/audio}"
[ -d "$src/music" ] && [ -d "$src/sfx" ] || { echo "error: no Ogg sources in $src" >&2; exit 1; }
mkdir -p "$out/music" "$out/sfx"

decoder=""
if command -v oggdec >/dev/null 2>&1; then decoder=oggdec
elif command -v ffmpeg >/dev/null 2>&1; then decoder=ffmpeg
fi

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

# decode <in.ogg> <out.wav>: 16-bit PCM WAV, every sample the Ogg holds and no more.
decode() {
  case "$decoder" in
    oggdec) oggdec --quiet --bits 16 --output "$2" "$1" ;;
    ffmpeg) ffmpeg -nostdin -v error -y -i "$1" -c:a pcm_s16le "$2" ;;
    *) echo "error: $1 needs converting and neither oggdec (brew install vorbis-tools) nor ffmpeg is on PATH" >&2; exit 1 ;;
  esac
}

converted=0
kept=0
# convert <kind> <afconvert options...>: each <kind>/<name>.ogg into <kind>/<name>.caf.
convert() {
  local kind="$1" ogg name caf wav stamp format
  shift
  format="$*"
  # Kept beside the output folder, not in it: the bundle copies that folder as it is.
  stamp="$(dirname "$out")/.$(basename "$out")-$kind.format"
  # Files made in another format (an older build of this script) are all made again.
  if [ "$(cat "$stamp" 2>/dev/null || true)" != "$format" ]; then
    rm -f "$out/$kind"/*.caf "$out/$kind"/*.caf.part
    printf '%s\n' "$format" > "$stamp"
  fi
  for ogg in "$src/$kind"/*.ogg; do
    name="$(basename "$ogg" .ogg)"
    caf="$out/$kind/$name.caf"
    if [ -f "$caf" ] && [ "$caf" -nt "$ogg" ]; then kept=$((kept + 1)); continue; fi
    wav="$tmp/$name.wav"
    decode "$ogg" "$wav"
    afconvert "$@" "$wav" "$caf.part"
    mv -f "$caf.part" "$caf"
    rm -f "$wav"
    converted=$((converted + 1))
  done
  # A file whose Ogg is gone goes too: the bundle carries only what the game can play.
  for caf in "$out/$kind"/*.caf; do
    [ -e "$caf" ] || continue
    [ -f "$src/$kind/$(basename "$caf" .caf).ogg" ] || { rm -f "$caf"; echo "removed $caf (no Ogg)"; }
  done
}

# -s 2: constrained VBR (about -b on average). The packet table afconvert writes into the CAF carries the
# priming and remainder frames, which is what keeps the decoded length exact.
convert music -f caff -d aac@44100 -c 2 -b 96000 -s 2
convert sfx -f caff -d LEI16@44100 -c 1
echo "iOS audio: $converted converted, $kept up to date, in $out ($(du -sh "$out" | cut -f1))"
