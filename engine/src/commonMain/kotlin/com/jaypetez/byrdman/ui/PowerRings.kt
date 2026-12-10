package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Game
import kotlin.math.pow

/**
 * The HUD's power-up timer rings, as pure Kotlin (tests check the layout and the contrast on the
 * JVM): one ring per power-up running, in a row under the coin count, each a dark disc with the
 * power-up's icon and a coloured arc that empties as its time runs out. Nothing pulses or
 * flashes, ever (reduced motion needs nothing special): the arc only shrinks.
 *
 * Sizes are in the HUD's units (world units times the renderer's scale), like the hearts row.
 */
object PowerRings {
    /** A ring kind, its arc colour (opaque RGB), in the order they line up. */
    enum class Ring(r: Int, g: Int, b: Int) {
        MAGNET(255, 120, 120),
        MEGA(255, 210, 70),
        ROCKET(110, 210, 255),
        RAPID(255, 160, 80),
        ;

        val color: Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** Every ring, in order (one array, so drawing never allocates). */
    val RINGS: Array<Ring> = Ring.entries.toTypedArray()

    /** The disc's radius, the arc's width, and the gap between rings. */
    const val RADIUS = 9f
    const val ARC = 2.4f
    const val GAP = 4f

    /** The HUD's left margin and icon size (as the hearts, seeds and coins rows use them). */
    const val PAD = 6f
    const val ICON = 12f

    /** The disc behind each ring: near-black, nearly opaque, so the arc and icon read on any sky. */
    val DISC: Int = argb(230, 16, 14, 24)

    /** The empty part of the track: a faint white. */
    val TRACK: Int = argb(70, 255, 255, 255)

    /** The icon colour. */
    val ICON_COLOR: Int = rgb(255, 255, 255)

    /** Ticks left on [ring] in [g] (0: not running). */
    fun left(g: Game, ring: Ring): Int = when (ring) {
        Ring.MAGNET -> g.magnetTicks
        Ring.MEGA -> g.megaTicks
        Ring.ROCKET -> g.rocketTicks
        Ring.RAPID -> g.rapidTicks
    }

    /** How long [ring] lasts in full in [g] (its upgrade level included). */
    fun total(g: Game, ring: Ring): Int = when (ring) {
        Ring.MAGNET -> g.powerUps.magnetTicks
        Ring.MEGA -> g.powerUps.megaTicks
        Ring.ROCKET -> g.powerUps.rocketTicks
        Ring.RAPID -> Config.RAPID_TICKS
    }

    /** The share of the arc still drawn, 0 to 1. */
    fun fraction(left: Int, total: Int): Float = if (total <= 0) 0f else (left.toFloat() / total).coerceIn(0f, 1f)

    /** The centre of the [i]th ring showing (0 is leftmost). */
    fun centerX(i: Int): Float = PAD + RADIUS + i * (2 * RADIUS + GAP)

    /** The row's centre: under the coin count (Zen, with no hearts or coins, right under the seeds). */
    fun centerY(zen: Boolean): Float = (if (zen) PAD + ICON else PAD + 2 * (ICON + 3f) + ICON) + 4f + RADIUS

    /** The top of what the HUD draws above the rings (the coin row's bottom, or the seeds' in Zen). */
    fun rowAbove(zen: Boolean): Float = if (zen) PAD + ICON else PAD + 2 * (ICON + 3f) + ICON

    // ------------------------------------------------------------------ colour maths (WCAG 2)

    fun rgb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    fun argb(a: Int, r: Int, g: Int, b: Int): Int = (a shl 24) or (r shl 16) or (g shl 8) or b

    /** [fg] (with its alpha) laid over the opaque [bg]. */
    fun over(fg: Int, bg: Int): Int {
        val a = (fg ushr 24) / 255f
        fun ch(shift: Int) = ((fg shr shift and 0xFF) * a + (bg shr shift and 0xFF) * (1 - a)).toInt().coerceIn(0, 255)
        return rgb(ch(16), ch(8), ch(0))
    }

    /** WCAG relative luminance of an opaque colour. */
    fun luminance(c: Int): Double {
        fun lin(v: Int): Double = (v / 255.0).let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * lin(c shr 16 and 0xFF) + 0.7152 * lin(c shr 8 and 0xFF) + 0.0722 * lin(c and 0xFF)
    }

    /** The WCAG contrast ratio of two opaque colours (1 to 21). */
    fun contrast(a: Int, b: Int): Double {
        val x = luminance(a)
        val y = luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }
}
