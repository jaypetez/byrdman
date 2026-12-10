# Byrdman

[![ci](https://github.com/jaypetez/byrdman/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/jaypetez/byrdman/actions/workflows/ci.yml)

A side-scrolling platformer for phones: Byrdman, a round bird in a red scarf who can't quite fly,
runs through ten worlds of tile-built stages and their bosses.

- **Android:** on Google Play (free to try; one in-app purchase, "Full Flight", unlocks the rest).
- **iOS and iPad:** in progress. The game simulation and a new shared engine (menus, rules, art)
  become Kotlin Multiplatform, drawn on iOS by a small Swift and Metal app. See
  `docs/research/IOS.md` and issue #25.

## Layout

| Path | What it is |
|---|---|
| `core` | The game itself: a pure, deterministic, headless Kotlin simulation, plus all its tests. No Android code. |
| `engine` | What the Android and iOS apps share on top of `core`: menus and their rules, saves, the grown-up check, Full Flight's rules, art as text, touch and key input. Kotlin Multiplatform, no Android code. |
| `androidApp` | The Android app: drawing (Canvas), audio, the activity, saved files and Play Billing. |
| `docs/DESIGN.md` | Design decisions. |
| `docs/ROADMAP.md` | Batches of work, with checkboxes. |
| `docs/research/` | Research notes behind each decision. |
| `docs/README.md` | How the game plays, the code layout, the tests, the art and audio. |
| `store/` | The Play listing text, graphics and screenshots. |
| `scripts/` | Release helpers and the licence-page generator. |
| `.claude/` | The Claude Code agents, skills and hooks used to build the game. See `CLAUDE.md`. |

## Build and test

You need JDK 21 and the Android SDK. From the repo root:

```sh
./gradlew :core:jvmTest :engine:jvmTest :androidApp:testDebugUnitTest :androidApp:assembleDebug :androidApp:lintDebug
```

Release builds need the maintainer's upload key and Play licence key, which are not in this repo.
Debug builds use a fake store and never contact Google Play.

## History

This repo starts from a fresh history. Earlier development, including the issues and pull
requests that `#123`-style references in the code and docs point to, happened in a private
repository. A `#N` here before this repo's first commit does **not** mean this repo's issue N.

## Licence

- **Code:** GNU General Public License v3.0 or later (`LICENSE`). This includes the pixel art,
  which is drawn in code.
- **Name and brand:** "Byrdman", the logo, the launcher icon and the store graphics are not
  licensed for reuse. If you ship a fork, give it a different name and icon. See `NOTICE.md`.
- **Third-party assets:** Kenney's art and the music and sound packs are CC0. The store graphic's
  font is under Apache-2.0. See `docs/CREDITS.md`.

Contributions are welcome. Please read `CONTRIBUTING.md` first: each commit needs a
`Signed-off-by:` line. Everyone taking part follows the `CODE_OF_CONDUCT.md`. Report security
or privacy problems privately, as `SECURITY.md` describes, not in a public issue.
