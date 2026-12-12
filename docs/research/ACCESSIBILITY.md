# Accessibility audit for Launch 1.0 (batch 17: #145, #146, #147, #208)

Done 2026-12-03, at `origin/main` 9c55095. The decisions are in DESIGN.md, "Accessibility".

## Method
- **Colour (#145):** a code read of every world's hazard art, the pickups, the power-ups, the
  telegraphs and the menu states, plus render-test frames of the menus and of a stage in each world
  run through colour-vision-deficiency simulation (Machado, Oliveira and Fernandes 2009, severity
  1.0, in linear RGB): deuteranopia, protanopia and tritanopia [S1].
- **Contrast (#147):** WCAG 2.x relative luminance and contrast ratio; small text needs 4.5:1 [S2].
  The menu-sky samples come from the polish pass (#147 comment: (114,130,140) and (146,144,152)).
- **Touch targets (#147):** Android's 48 x 48 dp minimum [S3], checked at the smallest supported
  screen, 854 x 480 at hdpi (1.5).
- **Text size (#146):** 12 sp as the smallest comfortable body text [S4].
- **Motion (#208):** Android's Remove animations sets `Settings.Global.ANIMATOR_DURATION_SCALE` to 0 [S5].

## Colour-only pairs found, and the fix
| Pair | Was | Now |
| --- | --- | --- |
| Giant UFO's tells (World 9): probe coming vs ray coming | 4 hatch pixels grey to yellow, 2 eye pixels grey to red; the hatch yellow matches the rim lights | The hatch drops open (a nub below the saucer), the eye grows a pixel taller: each tell has its own silhouette |
| Selected vs unselected shop, power-up and bird cards | A warmer brown and a thin orange edge | A thick pale edge and a tick in the corner |
| Open vs other settings, goals and shop tabs | Orange vs dark (a brightness gap, kept) | Plus a thick pale edge |
| Greyed vs live buttons and stage cards | A see-through grey (lockable modes had a lock since #230) | A dashed edge, and an opaque dark fill (contrast) |
| Earned vs unearned badges | Orange vs grey, the unearned text dimmed | A tick on earned ones (unearned already had a lock); full-white rimmed text on both |
| A price the wallet can pay vs one it can't | The number dimmed to alpha 140 | A lock in place of the coin, full-white number |
| An event hat earned vs not | Green vs yellow name | A tick after the name when earned |

## Checked, already told apart by more than colour
Shield, rapid and heart bubbles (each its own icon); magnet, mega and rocket rings (horseshoe,
star, rocket); coin vs big coin (round vs gem); full vs empty hearts; fire spout sputter vs flame;
lightning ring vs bolt; storm cloud vs bouncy cloud (dark vs pale, spring coil); the meteor's
shadow; crumbling tiles (shake, or still cracks with reduced motion); crusher calm vs angry face;
the enemies' tells (pose changes); reef air bubble vs crab bubble (outline and size); conveyors
and currents (chevrons); stars earned vs not (brightness). Hazards never share a silhouette with
ground decor (the later worlds have no ground decor).

## Contrast measured
- Greyed button, white on the old fill over the sky: 2.7:1. The new opaque fill (90,82,98): over 7:1.
- Results, daily, remix, bonus lines and notes: plain white over the dimmed sky, 3.2 to 4.0:1. Now
  rimmed dark, like every other menu line.
- White labels on the orange buttons were about 2.8:1. They are now drawn rimmed (white over the
  dark rim reads at 17.9:1).

## Contrast audit of every menu screen (#16, 2026-12-11)
Done at `origin/main` 5a9567e. `MenuContrastTest` (engine, JVM) draws each of the 53 screens in
`EveryScreen` (the title, every world's map, a new player's map, a map with its bonus card open,
practice, pause, each kind of results, the ending, the glimpse, every settings, goals and shop
tab, the birds, the licences, the grown-up check, the Full Flight panel and the Supporter Pack's
screen) at every TEXT SIZE (NORMAL, LARGE, LARGEST) at the smallest supported screen, 854 x 480 at
hdpi, with the reference backend. Before each piece of text is drawn it reads the pixels under it, and takes the text's
colour over each of them as a WCAG contrast ratio [S2]. The 10th percentile (the darkest tenth
of what is behind the word, not one stray pixel) must reach 4.5:1, or 3:1 for large text (14 pt
bold, 18.66 sp: the menu font is bold). Text over a dark rim is measured against the rim.

On 5a9567e, at NORMAL, it measured 811 pieces of text; 19 were under. All are fixed (with the
review's added screens and sizes it now measures 2553, all at or over the line):

| Screen | Text | Was | Now | Fix |
| --- | --- | --- | --- | --- |
| Results (stage, finale) | Star captions ("All big coins", "Finished", "No hits or falls"), 9.6 sp | 2.07 to 3.15:1 | 11.7 to 17.9:1 | Rimmed |
| Results (bonus) | "First clear!" notes line, 11.2 sp | 4.01:1 | 17.9:1 | Rimmed |
| Shop skins and hats, birds | WEARING and PLAYING tags (green on the selected card), 9.6 sp | 3.37:1 | 8.35:1 | Rimmed |
| World maps 1, 2, 9, 10 | The locked bonus card's feather hint, 10.2 sp | 2.77:1 | 13.6:1 | It wrapped onto two lines and the second ran onto the card's orange edge: the card is 12 units tall (was 10) and the title and hint are laid out as one block by how many lines they take |
| Shop power-ups | The magnet's "Lasts ..." and "Pulls coins from ..." lines, 10.2 sp | 1.00:1 | 11.4:1 | Both wrapped and drew over each other: laid out as one block under the pips; when the four lines don't fit, the ring, name, blurb and pips move up by what is over |

The last two were layout faults the contrast check found: text over text, and text over a
card's edge. The title and hint (and the magnet's two lines) are one block: at LARGE and LARGEST
TEXT SIZE a title over a wrapped hint is taller than the card, so the block shrinks what is above
the 3 unit floor just enough to fit (`BonusCardLayoutTest`: every line inside the card on every
world, locked and open, at every size). The magnet's panel moves its ring, name, blurb and pips up
by what its wrapped lines need, the ring shrinking by half of it. The layouts use `FixedTextMeasurer` here (the golden frames' measure, and iOS's until
#31); real fonts may wrap less, and the block layout is right either way.

## Touch targets on every screen (#16)
The 48 dp checks of #147 (`AccessibilityTest`) now walk the same 53 screens, not 11. Every enabled
button already took taps over at least 48 dp each way at 854 x 480 hdpi: nothing new to fix. The
smallest drawn buttons there are BACK (18 x 12 units: 58 x 38 dp) and the world arrows; their
touch targets grow to 48 dp ([`ui/TouchTargets`](../../engine/src/commonMain/kotlin/com/jaypetez/byrdman/ui/TouchTargets.kt)).
On iOS the same rule uses 48 pt, more than Apple's 44 pt.

## Pre-launch report
The 1.0.0 closed-test upload (2026-12-04) has no pre-launch report read yet (`PUBLISHING.md`'s
upload table says "Not read yet"), so there are no Play findings to copy. The game is one
`SurfaceView`, so Play's scanner sees one view, not the canvas buttons: the audits above check
the canvas instead. Read the next upload's report and record its accessibility findings here.

## Sources
- [S1] Machado, Oliveira, Fernandes, "A Physiologically-based Model for Simulation of Color Vision Deficiency", IEEE TVCG 15(6), 2009.
- [S2] W3C, WCAG 2.2, Success Criterion 1.4.3 Contrast (Minimum): https://www.w3.org/TR/WCAG22/#contrast-minimum
- [S3] Android Developers, "Make apps more accessible", touch target size: https://developer.android.com/guide/topics/ui/accessibility/apps#large-controls
- [S4] Material Design type scale (body small 12 sp): https://m3.material.io/styles/typography/type-scale-tokens
- [S5] Android `Settings.Global.ANIMATOR_DURATION_SCALE`: https://developer.android.com/reference/android/provider/Settings.Global#ANIMATOR_DURATION_SCALE
