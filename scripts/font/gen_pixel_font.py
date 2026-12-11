"""Bakes Pixel Operator (Jayvee Enaguas, CC0 1.0; docs/research/FONT.md) into Kotlin source for :engine (#31).

Each glyph of PixelOperator.ttf and PixelOperator-Bold.ttf is rasterised at the font's native size, 16 px
an em (1600 units an em: one pixel is 100 units, every outline point is on that grid), by sampling the
outline at each pixel's centre. The result is pixel-exact, needs no hinting and no FreeType, and is the
same on every machine. It writes engine/src/commonMain/kotlin/com/jaypetez/byrdman/draw/PixelOperatorData.kt:
per face, one line a glyph, `CODEPOINT ADVANCE LEFT TOP WIDTH HEIGHT ROWS`, all in pixels (hex code
point, decimal numbers; TOP is the ink's top row above the baseline, positive up; ROWS is one hex
bitmask a row, leftmost pixel the highest bit, rows joined by '.'). PixelFont.kt reads it.

The TTFs are not in the repository (#31 review: their metadata carries the author's contact details, and
only the generated glyph data ships). Download the release and unzip it (FONT.md says where, with the
zip's SHA-256), then point the script at the folder holding PixelOperator.ttf and PixelOperator-Bold.ttf,
as an argument or in PIXEL_OPERATOR_DIR. Needs fontTools (pip install fontTools). From the repo root:
    python -I scripts/font/gen_pixel_font.py <folder>
    PIXEL_OPERATOR_DIR=<folder> python -I scripts/font/gen_pixel_font.py
(-I keeps the user's site-packages off sys.path: the script adds them back for fontTools only.)
It checks the TTFs' SHA-256 against the ones recorded in FONT.md before it reads them, and stops with a
message when a file is missing or its hash differs."""
import hashlib
import os
import site
import sys

sys.path.append(site.getusersitepackages())
from fontTools.pens.pointInsidePen import PointInsidePen  # noqa: E402
from fontTools.ttLib import TTFont  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
ENV = "PIXEL_OPERATOR_DIR"
OUT = os.path.join(ROOT, "engine", "src", "commonMain", "kotlin", "com", "jaypetez", "byrdman", "draw", "PixelOperatorData.kt")

# The files used, from the 2018.10.04-1 release (dafont.com's pixel_operator.zip), as FONT.md records.
FACES = [
    ("REGULAR", "PixelOperator.ttf", "8d805274eaf227855147153182a96a86ff395ddbc7d2d378095af8831b764a3e"),
    ("BOLD", "PixelOperator-Bold.ttf", "c1963fa21043a357212e0a9e8ae1986bc375c1759e68bd3533c4f71b164614b0"),
]
PX = 100  # font units a pixel


def sha256(path):
    with open(path, "rb") as fh:
        return hashlib.sha256(fh.read()).hexdigest()


def bake(path):
    font = TTFont(path)
    assert font["head"].unitsPerEm == 16 * PX, "not a 16 px font"
    gs = font.getGlyphSet()
    hmtx = font["hmtx"]
    glyf = font["glyf"]
    lines = []
    for cp, name in sorted(font.getBestCmap().items()):
        adv, _ = hmtx[name]
        assert adv % PX == 0, (hex(cp), adv)
        g = glyf[name]
        if g.numberOfContours == 0:
            lines.append("%04X %d 0 0 0 0 " % (cp, adv // PX))
            continue
        g.recalcBounds(glyf)
        x0, y0, x1, y1 = g.xMin // PX, g.yMin // PX, -(-g.xMax // PX), -(-g.yMax // PX)
        rows = []
        for y in range(y1 - 1, y0 - 1, -1):
            bits = 0
            for x in range(x0, x1):
                pen = PointInsidePen(gs, ((x + 0.5) * PX, (y + 0.5) * PX))
                gs[name].draw(pen)
                bits = (bits << 1) | (1 if pen.getResult() else 0)
            rows.append(bits)
        # Trim empty rows and columns, so the box is the ink's.
        while rows and rows[0] == 0:
            rows.pop(0)
            y1 -= 1
        while rows and rows[-1] == 0:
            rows.pop()
            y0 += 1
        w = x1 - x0
        if not rows:
            lines.append("%04X %d 0 0 0 0 " % (cp, adv // PX))
            continue
        both = 0
        for r in rows:
            both |= r
        right = 0
        while both and not (both >> right) & 1:
            right += 1
        left = 0
        while not (both >> (w - 1 - left)) & 1:
            left += 1
        w2 = w - left - right
        rows = [(r >> right) & ((1 << w2) - 1) for r in rows]
        lines.append("%04X %d %d %d %d %d %s" % (cp, adv // PX, x0 + left, y1, w2, len(rows), ".".join("%x" % r for r in rows)))
    return lines


def font_dir(argv):
    """The folder holding the release's TTFs: the one argument, else PIXEL_OPERATOR_DIR."""
    if len(argv) > 2 or (len(argv) == 2 and argv[1] in ("-h", "--help")):
        sys.exit("usage: python -I scripts/font/gen_pixel_font.py [<folder with PixelOperator.ttf and PixelOperator-Bold.ttf>]\n"
                 "       (or set %s to that folder; docs/research/FONT.md says where to download it)" % ENV)
    d = argv[1] if len(argv) == 2 else os.environ.get(ENV)
    if not d:
        sys.exit("No font folder: pass the folder you unzipped the Pixel Operator release into, or set %s.\n"
                 "The TTFs are not in the repository; docs/research/FONT.md says where to download them." % ENV)
    if not os.path.isdir(d):
        sys.exit("%s is not a folder." % d)
    return d


def main():
    fonts = font_dir(sys.argv)
    out = [
        "package com.jaypetez.byrdman.draw",
        "",
        "// Generated by scripts/font/gen_pixel_font.py from Pixel Operator 2018.10.04-1 by Jayvee Enaguas",
        "// (CC0 1.0). The TTFs are not in the repository: docs/research/FONT.md says where to get them, their",
        "// SHA-256 and how to run the generator. Do not edit by hand: change the script and run it again.",
        "",
        "/**",
        " * Pixel Operator's glyphs at 16 px an em (#31), one line a glyph:",
        " * `CODEPOINT ADVANCE LEFT TOP WIDTH HEIGHT ROWS` (see the generator; [PixelFont] reads it).",
        " */",
        "internal object PixelOperatorData {",
    ]
    for const, fn, want in FACES:
        path = os.path.join(fonts, fn)
        if not os.path.isfile(path):
            sys.exit("%s: not found in %s (unzip the release there; docs/research/FONT.md)" % (fn, fonts))
        got = sha256(path)
        if got != want:
            sys.exit("%s: SHA-256 %s, FONT.md records %s" % (fn, got, want))
        lines = bake(path)
        out.append("    const val %s: String =" % const)
        for k, ln in enumerate(lines):
            out.append('        "%s\\n"%s' % (ln, " +" if k < len(lines) - 1 else ""))
        out.append("")
    out[-1] = "}"
    with open(OUT, "w", encoding="utf-8", newline="\n") as fh:
        fh.write("\n".join(out) + "\n")
    print("wrote", OUT)


if __name__ == "__main__":
    main()
