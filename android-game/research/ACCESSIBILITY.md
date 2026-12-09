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
- Kept for later: white labels on the orange buttons are about 2.8:1. They are 5 units (large text,
  3:1 target) and drawn on a dark edge; rimming the label was left out of this batch because
  batch 16 (#259) reworks button label drawing.

## Pre-launch report
No closed-test upload has run yet (#143), so there are no Play findings to copy. The game is one
`SurfaceView`, so Play's scanner sees one view, not the canvas buttons. #147 stays open until the
first pre-launch report is read.

## Sources
- [S1] Machado, Oliveira, Fernandes, "A Physiologically-based Model for Simulation of Color Vision Deficiency", IEEE TVCG 15(6), 2009.
- [S2] W3C, WCAG 2.2, Success Criterion 1.4.3 Contrast (Minimum): https://www.w3.org/TR/WCAG22/#contrast-minimum
- [S3] Android Developers, "Make apps more accessible", touch target size: https://developer.android.com/guide/topics/ui/accessibility/apps#large-controls
- [S4] Material Design type scale (body small 12 sp): https://m3.material.io/styles/typography/type-scale-tokens
- [S5] Android `Settings.Global.ANIMATOR_DURATION_SCALE`: https://developer.android.com/reference/android/provider/Settings.Global#ANIMATOR_DURATION_SCALE
