package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.started
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * PR #67 finding A: a bird still sliding as it drops off a two-row ledge lands on a spring at the
 * ledge's foot (column 20), with a speed strip one row up in the next column (21, row 3). The
 * spring ends the slide; the strip must be judged by the box the bird had when the scan began
 * (as on main), so the boost is not refreshed on the spring's tick.
 */
class SpringBoostSlideFallTest {
    @Test
    fun `a spring that ends a slide does not widen the strip scan on the same tick`() {
        val w = 60
        fun row(vararg at: Pair<Int, Char>, ledge: Boolean) = StringBuilder(".".repeat(w)).apply {
            if (ledge) for (c in 0 until 20) setCharAt(c, '#')
            for ((c, ch) in at) setCharAt(c, ch)
        }.toString()
        val g = Game.fromRows(
            row(ledge = false), row(ledge = false),
            row(21 to '>', ledge = true),
            row(20 to 'S', ledge = true),
            "#".repeat(w), "#".repeat(w),
        ).started()
        val trace = StringBuilder()
        repeat(150) {
            val x = g.player.x
            g.step(Input(slide = x > 16 * Config.TILE && x < 21 * Config.TILE))
            if (g.tick in 134..142) trace.append("t=${g.tick} x=${g.player.x} y=${g.player.y} sl=${g.player.sliding} boostTicks=${g.boostTicks} ev=${g.events}\n")
        }
        println(trace)
        val spring = trace.lines().first { "SPRING" in it }
        // On main the strip is not touched on the spring's tick: boostTicks goes 90 -> 89 there.
        assertEquals("boostTicks=89", Regex("boostTicks=\\d+").find(spring)!!.value, "spring tick: $spring")
    }
}
