# Notice: licence, name and brand

Copyright (C) 2026 Jayson Petersen.

## Code

The source code in this repository, including the pixel art drawn in code (`engine/src/commonMain/kotlin/com/jaypetez/byrdman/art/` and the `*Painter.kt` files in `androidApp/src/main/kotlin/com/jaypetez/byrdman/`), is licensed under the GNU General Public License, version 3 or (at your option) any later version. The full text is in `LICENSE`.

## Name and brand (not licensed)

The GPL covers copyright in the code. It grants no rights to the following, which remain all rights reserved:

- the name **"Byrdman"** used as the name of a game, an app or a store listing;
- the logo, the launcher icon (`androidApp/src/main/res/drawable/ic_launcher_*.xml`), the iOS app icon (`iosApp/Byrdman/Assets.xcassets/AppIcon.appiconset/`), the launcher icon's picture on the iOS launch screen (`iosApp/Byrdman/Assets.xcassets/LaunchIcon.imageset/`) and the store graphics and screenshots (`store/graphics/`, `store/screenshots/`).

A fork may use, change and share the code under the GPL, but it must ship under a different name and icon and must not suggest that it is the official Byrdman game.

## Third-party material

Third-party art, music and sound are CC0, and so is the game's font, Pixel Operator by Jayvee Enaguas (the font files are CC0 and not in this repository, its CC0 text is in `scripts/font/pixel-operator/LICENSE.txt`; the glyph data baked from them, `PixelOperatorData.kt`, is derived from that CC0 font, we add no rights over it, and it is neither GPL nor part of the reserved name, icon and store graphics above; the `→` glyph in `PixelFont.kt` is ours, under the GPL). One font used only for store graphics is under the Apache License 2.0. Each is listed with its source in `docs/CREDITS.md`. The open-source libraries the app ships are listed in `androidApp/src/main/assets/licences.txt`.
