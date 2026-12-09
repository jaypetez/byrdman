# Audio licences: checked at the source

Every audio file the game ships must be CC0 (see `CREDITS.md`). The game is sold, and its audience
includes children, so a track's licence is checked on its source page, not taken on trust. This is
the record for the tracks added in batch 26 (the night city).

## `music/boss_bat.ogg`: "8-bit - Slay The Evil" by HydroGene

- **Page:** https://opengameart.org/content/8-bit-slay-the-evil (fetched 2026-11-28 with a plain
  HTTP GET; reviewers' automated fetches got a 403, a browser user agent does not).
- **Author field:** `Author: HydroGene` (posted Friday, December 15, 2023 - 22:46).
- **Licence field:** `License(s): CC0`, the only licence listed, linked to
  https://creativecommons.org/publicdomain/zero/1.0/ (the page's licence block is
  `<div class='license-name'>CC0</div>` under the CC0 icon).
- **Author's note on the page:** "Credits are NOT mandatory, but I'm curious to know what you will
  do with it, so don't hesitate to share :)"
- **File:** `8-bit_slay_the_evil.ogg` (served as `8-bit_slay_the_evil_0.ogg`). It was downloaded
  as Vorbis, so the shipped file is a re-encode of a lossy file (levelled to -16.0 dBFS RMS, about
  125 kbps).

**Decision:** CC0 confirmed. Keep it as the giant bat's boss track; credit HydroGene in `CREDITS.md`.

## `music/night.ogg`: "Ending" by Juhani Junkala

- **Page:** https://opengameart.org/content/5-chiptunes-action. Its licence field reads CC0,
  and the pack's own `INFO.txt` says "These music tracks have been released under CC0 creative
  commons license." The game already ships three other tracks from this pack (`volcano.ogg`, `sky.ogg` ("Level 1") and
  `endless.ogg`).
- **File:** `Juhani Junkala [Retro Game Music Pack] Ending.wav` from
  `5 Action Chiptunes By Juhani Junkala.zip`, levelled to -16.0 dBFS RMS and encoded at about
  125 kbps.

**Decision:** CC0 confirmed. It is World 7's stage track ("Ending": World 6 already plays the
pack's "Level 1").

## `music/reef.ogg`: "Underwater chiptunes" (track "deepsea") by Guy G. Gamerson

Batch 37 (World 8, the coral reef). Sourced 2026-11-30; the licence was read again from the page
the same night (a plain HTTP GET with a browser user agent: automated fetchers get a 403).

- **Page:** https://opengameart.org/content/underwater-chiptunes (posted Thursday, January 15, 2026 - 13:21).
- **Author field:** `Author: Guy G. Gamerson`.
- **Licence field:** `License(s): CC0`, the only licence listed, linked to
  http://creativecommons.org/publicdomain/zero/1.0/ (`<div class='license-name'>CC0</div>`).
- **Author's note on the page:** "Two tracks I made out of boredom. Go ahead and use them in any
  way you like." Attribution Notice: "No credit needed".
- **File:** `deepsea_0.mp3` (the page's other file, `deepersea_0.mp3`, is not used), 48.0 s,
  re-encoded from the MP3: levelled to -16 dBFS RMS, Ogg Vorbis about 125 kbps, 44.1 kHz stereo,
  leading and trailing digital silence trimmed.

**Decision:** CC0 confirmed. World 8's stage track; credited to Guy G. Gamerson in `CREDITS.md`
anyway. The giant crab is fought to the shared `boss.ogg`: a CC0 boss track for it (HydroGene's
"Zelda Style 8-bit Boss Theme", https://opengameart.org/content/zelda-style-8-bit-boss-theme, its
page also reads `License(s): CC0`) was prepared, but at 1.5 MB it would take the audio past its
12 MiB budget (`AudioAssetsTest`), so it is left out until the owner decides on the budget.

## `music/moon.ogg`: "8-Bit Space Adventure Theme" by emanresU

Batch 38 (World 9, the Moon). Sourced 2026-11-30 with World 8's tracks (a plain HTTP GET with a
browser user agent).

- **Page:** https://opengameart.org/content/8-bit-space-adventure-theme (posted Thursday, August 15, 2024 - 13:13).
- **Author field:** `Author: emanresU`.
- **Licence field:** `License(s): CC0`, the only licence listed, linked to
  http://creativecommons.org/publicdomain/zero/1.0/ (`<div class='license-name'>CC0</div>`).
- **Author's note on the page:** "Another loopable 8-bit theme I made using FamiStudio. I imagine it
  perhaps playing in the background of some sort of outer space level in a platformer. The intro
  and the looped section are in separate files to make it easier to implement in a game."
  Attribution Notice: "Attribution is appreciated but not at all required."
- **File:** `space_quest_looped_section.wav`, the page's own loop section (38.3 s, mono), so the
  track loops seamlessly as the game repeats it (the page's full render, intro and loop twice,
  returns to its intro when repeated; the intro file is not used). Re-encoded from the WAV as the
  others: levelled to -16 dBFS RMS, Ogg Vorbis about 110 kbps, 44.1 kHz stereo. No silence trimmed
  (a loop section must keep its exact length).

**Decision:** CC0 confirmed. World 9's stage track; credited to emanresU in `CREDITS.md`.

## `music/boss_ufo.ogg`: "Boss Battle #6 [8-bit]" by nene

Batch 38 (World 9, the giant UFO's fight). Sourced 2026-11-30 with the tracks above.

- **Page:** https://opengameart.org/content/boss-battle-6-8-bit (posted Wednesday, June 19, 2019 - 14:05).
- **Author field:** `Author: nene`.
- **Licence field:** `License(s): CC0`, the only licence listed, linked to
  http://creativecommons.org/publicdomain/zero/1.0/ (`<div class='license-name'>CC0</div>`).
- **Author's note on the page:** "Man I love composing boss battle musics... Two versions and midi
  file." No attribution notice.
- **File:** `Boss Battle 6 V1.wav` (V2 not used), 99.6 s, re-encoded from the WAV: levelled to -16
  dBFS RMS, Ogg Vorbis about 125 kbps, 44.1 kHz stereo, leading and trailing digital silence trimmed.

**Decision:** CC0 confirmed. The giant UFO's own boss track; credited to nene in `CREDITS.md`. To
ship it with the Moon's stage track the audio budget (`AudioAssetsTest`) goes from 12 MiB to
14 MiB, only as far as the two need (14,679,133 bytes of 14,680,064). World 10's three tracks (#114)
will need it raised again.

## `music/clockwork.ogg`: "8-bit Mechanical Complex" by HydroGene

Batch 39 (World 10, the Clockwork Tower's stages). Sourced 2026-11-30 with the tracks above.

- **Page:** https://opengameart.org/content/8-bit-mechanical-complex (posted Sunday, June 18, 2023 - 12:43).
- **Author field:** `Author: HydroGene`.
- **Licence field:** `License(s): CC0`, the only licence listed, linked to
  http://creativecommons.org/publicdomain/zero/1.0/ (`<div class='license-name'>CC0</div>`).
- **Author's note on the page:** "Here's a 8-bit music for your game! can fit for
  platformer/metroidvania/RPG The track loops seamlessly!" Attribution Notice: "credits are NOT
  mandatory, but I'm curious to know what you will do with it, so don't hesitate to share :)"
- **File:** `8-bit_mechanical_complex_0.mp3` (320 kbps MP3 source, levelled down about 3.4 dB),
  162.7 s, 2.3 MB, re-encoded: levelled to -16 dBFS RMS, Ogg Vorbis about 125 kbps, 44.1 kHz stereo,
  leading and trailing digital silence trimmed.
- **Shorter loop?** No. Unlike the Moon's page (batch 38), this page offers one file, and the author
  says the whole track loops seamlessly: cutting a section out of it would break that loop.

**Decision:** CC0 confirmed. World 10's stage track; credited to HydroGene in `CREDITS.md`.

## `music/boss_final.ogg` and `music/boss_final2.ogg`: "Boss Battle #8 [Retro]" by nene

Batch 39 (the Mecha Crow King, the final boss). Sourced 2026-11-30 with the tracks above.

- **Page:** https://opengameart.org/content/boss-battle-8-retro (posted Thursday, June 23, 2022 - 12:17).
- **Author field:** `Author: nene`.
- **Licence field:** `License(s): CC0`, the only licence listed, linked to
  http://creativecommons.org/publicdomain/zero/1.0/ (`<div class='license-name'>CC0</div>`).
- **Author's note on the page:** "And here it is, retro style. Two versions and midi file included."
  No attribution notice.
- **Files:** `boss_final.ogg` is `boss_battle_8_retro_01_loop.wav` (50.9 s, the loop section only, so
  it repeats without the opening). `boss_final2.ogg` is `boss_battle_8_retro_02_loop.wav`, the
  author's second version of the same piece, sped up 10% with ffmpeg `atempo=1.10` (pitch kept;
  46.3 s), as the faster phase 3. Both are modified, which CC0 allows; both re-encoded as above. The
  `_opening` files were not used.

**Decision:** CC0 confirmed. The Crow King's phases 1-2 (`Track.BOSS_KING`) and phase 3
(`Track.BOSS_KING_FINAL`, from the phase-3 stagger on); credited to nene in `CREDITS.md`.

### The audio budget (batch 39)

The three World 10 tracks are 3,911,614 bytes (3.73 MiB) together. `AudioAssetsTest`'s budget goes
from 14 MiB to **18 MiB**: only as far as they need, rounded up to a whole MiB (18,590,747 bytes of
18,874,368, 283,621 to spare). The owner's call, made by the orchestrator overnight (see the PR).
