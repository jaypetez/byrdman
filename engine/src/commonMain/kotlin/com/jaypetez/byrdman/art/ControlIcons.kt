package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.ui.Gesture

/**
 * Pixel-art icons for the start screen's controls panel, one per [Gesture]. Every icon is
 * [SIZE]×[SIZE] art pixels. Letters: 'k' outline, 's' skin, 'n' fingernail, 'w' white marks,
 * 'o' orange; '.' is clear. Pure data, so tests can check the shapes.
 */
object ControlIcons {
    const val SIZE = 16

    /** A finger pointing up, its tip at columns 6–7 of row 4 (the marks go above it). */
    private val FINGER = listOf(
        "................",
        "................",
        "................",
        "................",
        "......kk........",
        ".....kssk.......",
        ".....ksnk.......",
        ".....kssk.......",
        ".....ksskkk.....",
        "...kkksskssk....",
        "..ksskssssssk...",
        "..kssssssssssk..",
        "...ksssssssssk..",
        "....ksssssssk...",
        ".....ksssssk....",
        ".....kkkkkkk....",
    )

    /** Little rays over the fingertip: a tap. */
    private val RAYS = listOf(
        "...w..ww..w.....",
        "....w.ww.w......",
    )

    /** A ring round the fingertip: held down. */
    private val RING = listOf(
        ".....oooo.......",
        "...oo....oo.....",
        "..o........o....",
        "..o........o....",
        "..o........o....",
        "..o........o....",
        "...o......o.....",
        "....oo..oo......",
    )

    /** Rays, and a "2" in the corner: tap twice. */
    private val TWICE = listOf(
        "...w..ww..w..www",
        "....w.ww.w.....w",
        ".............www",
        ".............w..",
        ".............www",
    )

    /** A thick arrow pointing down. */
    val DOWN = listOf(
        "................",
        "......oooo......",
        "......oooo......",
        "......oooo......",
        "......oooo......",
        "......oooo......",
        "......oooo......",
        "......oooo......",
        "......oooo......",
        "..oooooooooooo..",
        "...oooooooooo...",
        "....oooooooo....",
        ".....oooooo.....",
        "......oooo......",
        ".......oo.......",
        "................",
    )

    /** The down arrow turned to point right (rows become columns). */
    val RIGHT: List<String> = List(SIZE) { r -> (CharArray(SIZE) { c -> DOWN[c][r] }).concatToString() }

    /** The right arrow mirrored. */
    val LEFT: List<String> = RIGHT.map { it.reversed() }

    /** The finger with [marks] laid over its top rows (the finger wins where they meet). */
    private fun finger(marks: List<String>): List<String> = FINGER.mapIndexed { r, row ->
        (CharArray(SIZE) { c -> if (row[c] != '.') row[c] else marks.getOrNull(r)?.get(c) ?: '.' }).concatToString()
    }

    val TAP = finger(RAYS)
    val HOLD = finger(RING)
    val DOUBLE_TAP = finger(TWICE)

    /** The icon for [gesture]; a left-handed player throws with a swipe to the left. */
    fun of(gesture: Gesture, leftHanded: Boolean): List<String> = when (gesture) {
        Gesture.TAP -> TAP
        Gesture.HOLD -> HOLD
        Gesture.DOUBLE_TAP -> DOUBLE_TAP
        Gesture.SWIPE_DOWN -> DOWN
        Gesture.SWIPE_FORWARD -> if (leftHanded) LEFT else RIGHT
    }
}
