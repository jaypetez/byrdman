package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Game
import org.junit.Assert.assertTrue

/**
 * Issue #70 (photosensitivity) on real frames: records which frame of a two-frame flicker a
 * painter draws on each tick, and checks it never swaps faster than 3 full cycles a second
 * (WCAG 2.3.1). It is measured independently of `Flashes`: a frame must hold at least
 * ceil(60 / 6) = 10 ticks between swaps, at most 6 swaps in any second.
 */
object FlickerCheck {
    private val bmp = Bitmap.createBitmap(480, 270, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bmp)

    /**
     * Draws [g] every tick for [ticks] (playing on with the autopilot), and returns what [frameOf]
     * says was drawn on each (null: nothing of the flicker on screen that tick).
     */
    fun record(renderer: GameRenderer, g: Game, ticks: Int, frameOf: () -> String?): List<String?> {
        val bot = Autopilot()
        return List(ticks) {
            renderer.draw(canvas, g, demo = false)
            val frame = frameOf()
            g.step(bot.decide(g))
            renderer.onTick(g)
            frame
        }
    }

    /** [frames] swap at 3 Hz at most: each hold between two swaps lasts 10+ ticks, and it does swap. */
    fun assertAtMost3Hz(what: String, frames: List<String?>) {
        val minHold = (Config.TICKS_PER_SECOND + 5) / 6
        var swaps = 0
        var runStart = -1 // the tick the current run began on a swap (-1: it began at a gap or the start)
        for (i in 1 until frames.size) {
            val a = frames[i - 1]
            val b = frames[i]
            if (b == null || a == null) {
                runStart = -1
                continue
            }
            if (a != b) {
                swaps++
                if (runStart >= 0) {
                    val hold = i - runStart
                    assertTrue("$what: held $a only $hold ticks (at tick $i): ${frames.joinToString(",") { it ?: "-" }}", hold >= minHold)
                }
                runStart = i
            }
        }
        assertTrue("$what: it flickers ($swaps swaps): ${frames.joinToString(",") { it ?: "-" }}", swaps >= 2)
        val changes = IntArray(frames.size) { if (it > 0 && frames[it] != null && frames[it - 1] != null && frames[it] != frames[it - 1]) 1 else 0 }
        val worst = (0..maxOf(0, frames.size - 60)).maxOf { from -> (from until minOf(frames.size, from + 60)).sumOf { changes[it] } }
        assertTrue("$what: $worst swaps in a second", worst <= 6)
    }
}
