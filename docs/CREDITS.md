# Credits

The third-party art, music and sound packs below are **CC0** (public domain dedication): no
attribution is required, but it is given gladly. The game's font, Pixel Operator, is CC0 too; the one font
used only for store graphics (Roboto, under Fonts) is under the Apache License 2.0. The CC0 note covers those packs and Pixel Operator only: Byrdman's own
pixel art (listed under Art) is the game's own and is not CC0. The open-source code libraries the
game ships are listed, with their licences, on the in-game licences page (`androidApp/src/main/assets/licences.txt`,
Settings > ABOUT > OPEN-SOURCE LICENCES). Thank you all.

## Art

- **Kenney, Pixel Platformer** (CC0) — tiles, items, enemies and backgrounds.
  https://kenney.nl/assets/pixel-platformer — licence in `androidApp/src/main/assets/kenney/License.txt`.
- **Our own pixel art** (made for this game, drawn in code; no outside licence). Byrdman himself,
  his birds and every skin and hat (`art/ByrdmanSprites.kt`, `art/Cosmetics.kt`, the gold Byrdman
  of batch 40 among them), and each world's own pieces:
  - the bosses of Worlds 1 to 3: the crow, the owl and the hawk (`art/BossSprites.kt`, batch 15, #164);
  - the desert's scorpion, tumbleweed, cacti, vulture, bones and quicksand (`art/DesertSprites.kt`);
  - the volcano's lava, fire spouts, fire bats, phoenix, fireballs and crumbling basalt (`art/VolcanoSprites.kt`);
  - the sky castle's bouncy clouds, ramparts, storm clouds, storm eagle, gust and crackling strikes (`art/SkySprites.kt`);
  - the night city's rooftops, chimneys, street lamps, pigeons and giant bat (`art/NightSprites.kt`),
    its neon signs, smoke and sonic rings (`NightPainter.kt`) and its skylines and bell tower (`art/BackdropArt.kt`);
  - **v5:** the coral reef's water, currents, bubbles, jellyfish, pufferfish, coral and giant hermit
    crab (`art/ReefSprites.kt`, `ReefPainter.kt`); the Moon's dust, crystals, fuel cans, meteors,
    rovers and giant UFO with its beam, probes and rays (`art/MoonSprites.kt`, `MoonPainter.kt`);
    the Clockwork Tower's belts, gears, pendulums, bells, cuckoos, beetles, pistons, drummers and
    the Mecha Crow King (`art/ClockSprites.kt`, `ClockPainter.kt`); the v5 backdrops (`art/BackdropArt.kt`);
  - the finale (batch 40): the five wordless ending panels (`EndingPainter.kt`) and the credits
    flight, which reuses every world's backdrop and the meadow's music (no new file).

## Fonts

- **Pixel Operator** (Regular and Bold), release 2018.10.04-1, by Jayvee Enaguas (HarvettFox96) (CC0 1.0).
  https://www.dafont.com/pixel-operator.font — every word in the game is drawn in it (#31). The game ships
  it baked into its own glyph atlas (`engine/.../draw/PixelOperatorData.kt`), not as font files; the TTFs
  are not in this repository (the CC0 text is, in `scripts/font/pixel-operator/LICENSE.txt`). Sources, checksums and licence evidence:
  `docs/research/FONT.md`. The `→` arrow is ours, drawn in its style.
- **Roboto Bold**, v2.138, designed by Christian Robertson (Apache License 2.0), whose own notice
  reads "Copyright 2011 Google Inc. All Rights Reserved.", from
  googlefonts/roboto's `roboto-unhinted.zip` release asset (https://github.com/googlefonts/roboto/releases/tag/v2.138).
  Used only for the "Byrdman" title on the Play feature graphic (`store/graphics/feature-1024x500.png`);
  the file and its licence are in `store/graphics/tools/fonts/` (`Roboto-Bold.ttf`,
  `store/graphics/tools/fonts/LICENSE-Roboto.txt`). The app ships no font file: Pixel Operator is baked into the engine
  as glyph data, and no system font draws text.

## Music

All under `androidApp/src/main/assets/audio/`. Each track was decoded, loudness-matched and re-encoded
as OGG Vorbis (stereo, about 128 kbps). Nothing was cut, so each track loops as its author made it.
The night city's two (batch 26) were levelled to -16.0 dBFS RMS over the whole track, the same
measure the volcano's and the desert's read -16.02 on. `boss_bat.ogg`'s source was already Vorbis
(about 455 kbps), so it is a high-quality re-encode of a lossy file. Both licences were checked on
the source pages; the wording is recorded in `research/AUDIO-LICENCES.md`.

| File | Plays on | Title | Author | Source | Licence |
|---|---|---|---|---|---|
| `music/title.ogg` | title, map, settings, results | "Stage Select" from *4 Chiptunes (Adventure)* | Juhani Junkala | https://opengameart.org/content/4-chiptunes-adventure | CC0 |
| `music/snow.ogg` | World 3 (Snowy Peaks) | "Stage 2" from *4 Chiptunes (Adventure)* | Juhani Junkala | https://opengameart.org/content/4-chiptunes-adventure | CC0 |
| `music/desert.ogg` | World 4 (Desert canyon) | "Stage 1" from *4 Chiptunes (Adventure)* (file `Juhani Junkala [Chiptune Adventures] 1. Stage 1.wav`) | Juhani Junkala | https://opengameart.org/content/4-chiptunes-adventure | CC0 |
| `music/volcano.ogg` | World 5 (Volcano) | "Level 2" from *5 Action Chiptunes* (file `Juhani Junkala [Retro Game Music Pack] Level 2.wav`) | Juhani Junkala | https://opengameart.org/content/5-chiptunes-action | CC0 |
| `music/sky.ogg` | World 6 (Sky castle) | "Level 1" from *5 Action Chiptunes* (file `Juhani Junkala [Retro Game Music Pack] Level 1.wav`) | Juhani Junkala | https://opengameart.org/content/5-chiptunes-action | CC0 |
| `music/boss.ogg` | the other boss fights (not the giant bat's or the giant UFO's), the giant crab's included | "Boss Fight" from *4 Chiptunes (Adventure)* | Juhani Junkala | https://opengameart.org/content/4-chiptunes-adventure | CC0 |
| `music/night.ogg` | World 7 (Night city) | "Ending" from *5 Action Chiptunes* (file `Juhani Junkala [Retro Game Music Pack] Ending.wav`) | Juhani Junkala | https://opengameart.org/content/5-chiptunes-action | CC0 |
| `music/boss_bat.ogg` | the giant bat's fight (7-5) | "8-bit - Slay The Evil" (file `8-bit_slay_the_evil.ogg`) | HydroGene | https://opengameart.org/content/8-bit-slay-the-evil | CC0 |
| `music/reef.ogg` | World 8 (Coral reef) | "Underwater chiptunes" (track "deepsea", file `deepsea_0.mp3`) | Guy G. Gamerson | https://opengameart.org/content/underwater-chiptunes | CC0 |
| `music/moon.ogg` | World 9 (Moon) | "8-Bit Space Adventure Theme" (its loop section, file `space_quest_looped_section.wav`) | emanresU | https://opengameart.org/content/8-bit-space-adventure-theme | CC0 |
| `music/boss_ufo.ogg` | the giant UFO's fight (9-5) | "Boss Battle #6 [8-bit]" (file `Boss Battle 6 V1.wav`) | nene | https://opengameart.org/content/boss-battle-6-8-bit | CC0 |
| `music/clockwork.ogg` | World 10 (Clockwork Tower) | "8-bit Mechanical Complex" (file `8-bit_mechanical_complex_0.mp3`) | HydroGene | https://opengameart.org/content/8-bit-mechanical-complex | CC0 |
| `music/boss_final.ogg` | the Mecha Crow King's phases 1 and 2 (10-5) | "Boss Battle #8 [Retro]" (file `boss_battle_8_retro_01_loop.wav`) | nene | https://opengameart.org/content/boss-battle-8-retro | CC0 |
| `music/boss_final2.ogg` | the Mecha Crow King's phase 3 (10-5) | "Boss Battle #8 [Retro]" (version 02, file `boss_battle_8_retro_02_loop.wav`, sped up 10%) | nene | https://opengameart.org/content/boss-battle-8-retro | CC0 |
| `music/meadow.ogg` | World 1 (and Training), and the finale: the ending panels and the credits flight (batch 40) | "Flowerbed Fields [Loop]" | Zane Little | https://opengameart.org/content/flowerbed-fields-loop | CC0 |
| `music/forest.ogg` | World 2 | "Forest Stage" | MintoDog | https://opengameart.org/node/168830 | CC0 |
| `music/endless.ogg` | Endless | "Level 3" from *5 Action Chiptunes* | Juhani Junkala | https://opengameart.org/content/5-chiptunes-action | CC0 |

## Sound effects

Mono OGG Vorbis, trailing silence trimmed and levels evened out. Sources:

- **512** = *The Essential Retro Video Game Sound Effects Collection [512 sounds]* by Juhani
  Junkala, posted by SubspaceAudio — https://opengameart.org/content/512-sound-effects-8-bit-style (CC0)
- **Interface** = Kenney, *Interface Sounds* — https://kenney.nl/assets/interface-sounds (CC0)
- **Jingles** = Kenney, *Music Jingles* — https://kenney.nl/assets/music-jingles (CC0)
- **Digital** = Kenney, *Digital Audio* — https://kenney.nl/assets/digital-audio (CC0)

| File | Plays on | Original file | Pack | Licence |
|---|---|---|---|---|
| `sfx/jump.ogg` | jump | `sfx_movement_jump3.wav` | 512 | CC0 |
| `sfx/double_jump.ogg` | double jump | `sfx_movement_jump2.wav` | 512 | CC0 |
| `sfx/coin.ogg` | coin | `sfx_coin_single3.wav` | 512 | CC0 |
| `sfx/big_coin.ogg` | big coin | `sfx_coin_cluster1.wav` | 512 | CC0 |
| `sfx/seeds.ogg` | seed pouch | `sfx_sounds_powerup5.wav` | 512 | CC0 |
| `sfx/hurt.ogg` | lose a heart | `sfx_damage_hit10.wav` | 512 | CC0 |
| `sfx/death.ogg` | death | `sfx_sounds_falling5.wav` | 512 | CC0 |
| `sfx/slide.ogg` | slide | `phaserDown2.ogg` | Digital | CC0 |
| `sfx/throw.ogg` | throw a seed | `sfx_wpn_sword3.wav` | 512 | CC0 |
| `sfx/break.ogg` | breakable wall | `sfx_exp_shortest_hard4.wav` | 512 | CC0 |
| `sfx/defeat.ogg` | enemy defeated | `sfx_exp_shortest_soft7.wav` | 512 | CC0 |
| `sfx/spring.ogg` | spring | `phaseJump1.ogg` | Digital | CC0 |
| `sfx/boost.ogg` | speed strip | `phaserUp1.ogg` | Digital | CC0 |
| `sfx/shield.ogg` | shield power-up | `sfx_sounds_powerup2.wav` | 512 | CC0 |
| `sfx/magnet.ogg` | magnet power-up | `sfx_sounds_powerup13.wav` | 512 | CC0 |
| `sfx/rapid.ogg` | rapid-fire power-up | `sfx_sounds_powerup8.wav` | 512 | CC0 |
| `sfx/heart.ogg` | extra heart | `sfx_sounds_powerup14.wav` | 512 | CC0 |
| `sfx/shield_break.ogg` | shield breaks | `glass_001.ogg` | Interface | CC0 |
| `sfx/checkpoint.ogg` | checkpoint | `sfx_sounds_fanfare1.wav` | 512 | CC0 |
| `sfx/crumble.ogg` | crumbling platform | `scratch_001.ogg` | Interface | CC0 |
| `sfx/boss_start.ogg` | boss wakes | `sfx_alarm_loop4.wav` (played once) | 512 | CC0 |
| `sfx/boss_hit.ogg` | boss hit | `sfx_sounds_impact8.wav` | 512 | CC0 |
| `sfx/boss_defeated.ogg` | boss defeated | `sfx_exp_medium3.wav` | 512 | CC0 |
| `sfx/stage_clear.ogg` | stage finished | `jingles_NES12.ogg` (8-Bit jingles) | Jingles | CC0 |
| `sfx/game_over.ogg` | Endless run over | `jingles_NES00.ogg` (8-Bit jingles) | Jingles | CC0 |
| `sfx/click.ogg` | menu tap | `click_001.ogg` | Interface | CC0 |

## Testers

Jude and Otto
