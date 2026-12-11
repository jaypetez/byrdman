#!/bin/bash
# The game's sounds for iOS (#36). iOS can't decode Ogg Vorbis, so the Ogg files in Android's assets (the
# source: they stay the only committed copy) are converted at build time into iosApp/build/audio, which
# the app bundle carries as `audio/`:
#   music  audio/music/<name>.caf  Apple Lossless (ALAC) in CAF, stereo, 44.1 kHz. Lossless and with no
#                                  encoder priming or padding: the file holds exactly the Ogg's samples,
#                                  so a loop point is gapless (#158), as AAC's priming would not be.
#   sfx    audio/sfx/<id>.caf      16-bit PCM in CAF, mono, 44.1 kHz: decoded once into memory at launch,
#                                  played with no decoder delay.
# Decoding needs oggdec (Homebrew's vorbis-tools) or ffmpeg; encoding needs afconvert (macOS). CI's ios-app
# job installs vorbis-tools and runs this before generating the project; the app target runs it again as
# its first build phase, which only converts what is missing or older than its Ogg.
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
# convert <kind> <afconvert data format> <channels>
convert() {
  local kind="$1" format="$2" channels="$3" ogg name caf wav
  for ogg in "$src/$kind"/*.ogg; do
    name="$(basename "$ogg" .ogg)"
    caf="$out/$kind/$name.caf"
    if [ -f "$caf" ] && [ "$caf" -nt "$ogg" ]; then kept=$((kept + 1)); continue; fi
    wav="$tmp/$name.wav"
    decode "$ogg" "$wav"
    afconvert -f caff -d "$format" -c "$channels" "$wav" "$caf.part"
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

convert music "alac@44100" 2
convert sfx "LEI16@44100" 1
echo "iOS audio: $converted converted, $kept up to date, in $out ($(du -sh "$out" | cut -f1))"
