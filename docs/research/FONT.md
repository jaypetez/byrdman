# The game's font (#31)

**Decision (owner, 2026-12-09): Pixel Operator by Jayvee Enaguas (HarvettFox96), Regular and Bold, CC0 1.0.**
Every word the game draws is in it, on Android and iOS alike, baked into the engine's atlas; no platform
font draws or measures text.

## Candidates

What was checked, from the font files themselves (licence strings in the TTF `name` table, plus the files bundled with them):

| Font | Licence | Grid | Bold | `→` | Kids' legibility (I/l/1, O/0) |
|---|---|---|---|---|---|
| **Pixel Operator** (chosen) | CC0 1.0 (all 4 TTFs; the zip carries the CC0 text) | 16 px, 8 px | real | no: draw it as a sprite | distinct; the 8 px size is thin, so HUD labels only |
| Cozette | MIT (use the repo LICENSE text verbatim) | 13 px | real, but fills in | yes | clear, but looks like a terminal |
| Monogram Extended | CC0 | 16 ppem | none | yes | fine |
| Pixelify Sans | OFL 1.1 | not on a pixel grid | variable | no | **rejected**: I/l look alike, O/0 are identical |

## Licence record (checked at the source, 2026-12-10)

- Source: the author's release as distributed on DaFont, <https://www.dafont.com/pixel-operator.font>
  (download `https://dl.dafont.com/dl/?f=pixel_operator`). The page's update log says the licence
  became CC0 1.0 with release 2018.10.04-1; older copies elsewhere (onlinewebfonts, fontlibrary.org)
  list the 2016 release under OFL 1.1 or GPL, and DaFont's own category label reads "Public domain / GPL /
  OFL". That label is a site tag: the author note, the update log, the TTF `name` table and `LICENSE.txt`
  all say CC0 1.0 for 2018.10.04-1. We use only the 2018 files below.
- Version: `2018.10.04-1` (TTF `name` ID 5 and ID 3, `PixelOperator:FontForge:2018.10.04-1`).
- `name` table, every face (IDs 13 and 14): `Creative Commons Zero (CC0) 1.0`,
  `https://creativecommons.org/licenses/zero/1.0/`. ID 0 (copyright) says the font is released by
  Jayvee Enaguas (HarvettFox96), licensed under CC0 1.0, (c) 2009-2018. ID 9: Jayvee Enaguas (HarvettFox96).
- The zip carries `LICENSE.txt`: the full *Creative Commons Legal Code, CC0 1.0 Universal* text.
- SHA-256 of what we used (the generator checks the TTFs; only `LICENSE.txt` is in the repository, in
  `scripts/font/pixel-operator/`):

| File | SHA-256 |
|---|---|
| `pixel_operator.zip` (as downloaded) | `95b33667e4884f5714db33d8324472df28f9d5ffed49108824c5819c1a217dad` |
| `PixelOperator.ttf` | `8d805274eaf227855147153182a96a86ff395ddbc7d2d378095af8831b764a3e` |
| `PixelOperator-Bold.ttf` | `c1963fa21043a357212e0a9e8ae1986bc375c1759e68bd3533c4f71b164614b0` |
| `LICENSE.txt` (as in the zip, CRLF) | `f4e7f373b9b996950337e8d41a4a2939c2d90b7725e9baf3d5084a22717ad328` |
| `LICENSE.txt` (our copy, line endings made LF for the repo, text unchanged) | `a2010f343487d3f7618affe54f789f5487602331c0a8d03f49e9a7c547cf0499` |

CC0 waives all rights, so no attribution is required; we credit the author anyway (`docs/CREDITS.md`,
the in-game licences page). The font files are CC0, not GPL, and are not covered by `NOTICE.md`'s
reserved name, icon and store graphics.

**The TTFs are not in the repository (owner decision, PR #57 review, 2026-12-10).** Their `name` table
carries the author's own contact details, and this public repo carries no address but the support one.
Only what the generator makes from them ships: `PixelOperatorData.kt`, glyph bitmaps and metrics with no
metadata strings. `.claude/scripts/check-repo-size.sh` (run in CI, `build-test`) fails on any `.ttf` or
`.otf` outside `store/graphics/tools/fonts/`, the store-graphics tool's Roboto Bold (Apache-2.0, pinned by
hash, never in the APK).

## Regenerating the glyph data

Only to change the font or the generator. With Python 3 and fontTools (`pip install fontTools`):

1. Download the release from DaFont, <https://dl.dafont.com/dl/?f=pixel_operator>, into a new, empty folder
   outside the repository. Check the zip before opening it: `sha256sum pixel_operator.zip` (or
   `certutil -hashfile pixel_operator.zip SHA256` on Windows) must print the zip's SHA-256 in the table above.
   A different hash is a different release: stop, and record the new one here before using it.
2. Unzip it there. `PixelOperator.ttf` and `PixelOperator-Bold.ttf` are the two faces used.
3. From the repo root, give the generator that folder, as an argument or in `PIXEL_OPERATOR_DIR`:
   `python -I scripts/font/gen_pixel_font.py <folder>` or
   `PIXEL_OPERATOR_DIR=<folder> python -I scripts/font/gen_pixel_font.py`.
   It checks both TTFs against the SHA-256 above and stops with a message if either is missing or
   differs, then rewrites `engine/src/commonMain/.../draw/PixelOperatorData.kt`.
4. `git diff` the data: from the same TTFs it is byte for byte the same. Commit only the `.kt`, never the
   TTFs (the hygiene check refuses them).

## How it is built in

- `scripts/font/gen_pixel_font.py` rasterises both TTFs at their native 16 px an em (1600 units an em,
  every point on the 100-unit pixel grid) by sampling each pixel's centre, with fontTools; no FreeType,
  no hinting, the same on every machine. It writes `engine/src/commonMain/.../draw/PixelOperatorData.kt`
  (one line a glyph: advance, ink box, rows as hex bitmasks). Re-run it only to change the font (above).
- `PixelFont` (engine commonMain) packs every glyph, and its rim (the glyph grown one pixel all round,
  for outlined text), into one alpha-mask atlas. `Canvas.drawText` writes each character as a sprite
  (`DrawList.BITMAP`) from it in the paint's colour; the draw list has no text op, so no backend has
  a text engine. `Paint.measureText` uses the same advances.
- Size: a text size T draws each font pixel as `round(T / 12.5)` screen pixels (at least 1), whole
  pixels only, nearest-neighbour. 12.5 puts a capital (9 font pixels) at 0.72 of the text size, the system
  font's height at the same size, so layouts keep their room. Shrink-to-fit steps down whole scales;
  the accessibility floor (#16, `TextFit.MIN_UNITS`) is rounded *up* to a whole scale.
- Shadows are hard: the glyphs again, a whole font pixel down, in the shadow's colour (no blur).
- The 8 px variant is not used: at the game's smallest text (3 hundredths of a 720-1600 px screen) the
  16 px face is already at ×2 or more, and two designs on one screen look mismatched.

## Characters

- Covered (both faces, 238 code points): ASCII 0x20-0x7E; Latin-1 `U+00A0-00FF` except `¤ § ª ¯ ² ³ ¹ º ¼ ½ ¾`
  and the soft hyphen; some Latin Extended-A (`Ĉ Č Ď Ě Ĝ Ĥ ı Ĵ Ň Œ Ř Ŝ Š Ť Ŭ Ů Ÿ Ž` and lower case); `– — ‘ ’ ‚ “ ” „ † ‡ • … ‰ ‹ ›`, `¢ € ₱ ₷`, `℗ ™`, `ˆ ˇ ˘ ˚ ˜`.
  Those the UI draws: `× • … –`, `é ©` (licences page) and the no-break space. Added by us: `→` (U+2192), drawn in the font's style.
- Stand-ins: U+202F (narrow no-break space, in French and other prices), U+2000-200A, U+205F,
  U+3000 and tab draw as a space; U+2010-2012 and U+2212 as `-`; bidi marks and zero-width
  characters draw as nothing. Anything else draws as `?`.
- Prices: Play's `formattedPrice` goes through `PriceText.forFont` (engine `billing/`). A price the
  font covers is kept as is (`$4.99`, `4,99 €`, `£3.99`, `¥700`); a currency sign or word it lacks
  becomes the ISO code (`₹420.00` -> `INR 420.00`, `4,99 zł` -> `4,99 PLN`); digits of another script
  give `CODE amount` in ASCII (`SAR 18.99`).
- `UiCharactersCoveredTest` fails if any string or char literal in the shared code, or the licences
  text, has a character with no glyph or stand-in.

## Scripts the font lacks (#17)

Checked against the TTFs' cmap (238 code points each, identical in both faces): no Greek, Cyrillic,
Armenian, Georgian, Hebrew, Arabic, Devanagari or any other Indic script, Thai, Lao, Khmer,
Myanmar, CJK (Chinese, Japanese kana and kanji, Korean Hangul), Ethiopic, Vietnamese's stacked
diacritics (Latin Extended Additional), most of Latin Extended-A and all of -B (Polish `ł ą ę ś ź ż ń`,
Romanian `ș ț ă`, Turkish `ğ ş İ`, Hungarian `ő ű`, Latvian and Lithuanian letters, Slovak `ĺ ľ ŕ`; Czech
and Esperanto are complete), and no
currency signs beyond `$ ¢ £ ¥ € ₱ ₷` (no `₹ ₩ ₽ ₺ ₪ ₫ ₴ ₦ ฿ ₸ ₼ ₾`). Translating the game (#17)
into any of these needs a second font in the same atlas, or new glyphs drawn for this one.

## Sources

- DaFont, Pixel Operator: <https://www.dafont.com/pixel-operator.font> (update log, licence note, download).
- Font Library, Pixel Operator: <https://fontlibrary.org/en/font/pixel-operator> (older release; on 2026-12-10 the page showed no licence text, so its label is unverified).
- The author's own repository, notabug.org/HarvettFox96/ttf-pixeloperator, returned 404 on 2026-12-10, and the
  author's site (tilde.club/~harvettfox96) has no font page. The embedded `name` strings, `LICENSE.txt` and the
  SHA-256 pins above are the record.
- Creative Commons, CC0 1.0: <https://creativecommons.org/publicdomain/zero/1.0/>.
- Issue #31 (owner decision comment, 2026-12-09) for the candidate table.
