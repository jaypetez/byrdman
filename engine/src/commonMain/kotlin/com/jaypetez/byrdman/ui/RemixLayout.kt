package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.core.Remix

/** Where the remix buttons go: on the title (right side, between SETTINGS and SHOP) and on the remix screen. */
object RemixLayout {
    /** The title's REMIX button, on the right, mirroring the daily card's height on the left. */
    fun titleButton(w: Float, u: Float, enabled: Boolean) = Button("remix", w - 30 * u, 58 * u, w - 4 * u, 70 * u, enabled, label = Text["remix_title"])

    /** Half the ghost switch's width (units of h/100): wide enough for its Settings label at full size. */
    const val GHOST_HALF = 36f

    /**
     * The title's REMIX button without Full Flight, drawn as a locked door (issue #220), like a
     * locked stage card: "REMIX" at the standard [ButtonText.labelSize] in the top part, and along its foot a
     * dark strip ([Door.tag]) with a lock (#32: no words; "FULL FLIGHT" until then). A tap asks a grown-up.
     */
    class Door(val label: GoalsLayout.Line, val tag: Button, val tagText: GoalsLayout.Line)

    fun door(b: Button, u: Float): Door {
        val tag = Button("tag", b.left + 1.2f * u, b.bottom - 5.2f * u, b.right - 1.2f * u, b.bottom - 1f * u, enabled = false)
        return Door(
            label = GoalsLayout.Line(b.top + 5.6f * u, ButtonText.labelSize(b, u)),
            tag = tag,
            tagText = GoalsLayout.Line(tag.bottom - 0.9f * u, 2.8f * u),
        )
    }

    /** The line under the length picker where the best is written (baseline, in units of h/100). */
    const val BEST_Y = 46f
    /** The line under it: the worlds a new course draws from. */
    const val WORLDS_Y = 52f

    /**
     * The remix screen: BACK, a 5 / 10 picker, NEW COURSE and RACE BEST (greyed with
     * no best yet at this length), and the ghost switch (the same setting as Settings, Feel).
     * Without Full Flight ([open] false: refunded while a remix was on) both play buttons are greyed.
     */
    fun buttons(hasBest: Boolean, ghost: Boolean, w: Float, h: Float, open: Boolean = true): List<Button> {
        val u = h / 100f
        val tabW = 30 * u
        val gap = 4 * u
        val tabsLeft = w / 2 - (Remix.LENGTHS.size * tabW + (Remix.LENGTHS.size - 1) * gap) / 2
        val tabs = Remix.LENGTHS.mapIndexed { i, n ->
            val x = tabsLeft + i * (tabW + gap)
            Button("pieces:$n", x, 26 * u, x + tabW, 36 * u, label = Text.format("remix_pieces", n))
        }
        val half = minOf(40 * u, (w - 12 * u) / 2)
        return listOf(Button("back", 4 * u, 4 * u, 22 * u, 16 * u)) + tabs + listOf(
            Button("remixNew", w / 2 - 2 * u - half, 60 * u, w / 2 - 2 * u, 74 * u, enabled = open, label = Text["remix_new_course"]),
            Button("remixBest", w / 2 + 2 * u, 60 * u, w / 2 + 2 * u + half, 74 * u, enabled = open && hasBest, label = Text["remix_race_best"]),
            Button("remixGhost", w / 2 - GHOST_HALF * u, 80 * u, w / 2 + GHOST_HALF * u, 90 * u, label = Words.ghostSwitch(ghost)),
        )
    }
}
