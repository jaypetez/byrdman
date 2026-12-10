package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Level
import com.jaypetez.byrdman.core.PowerUps
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** Batch 30: the HUD's power-up timer rings (layout, contrast and what they show). */
class PowerRingsTest {
    /** The HUD's view is [Config.VIEW_ROWS] tiles high; at 16:9 and 4:3 it is this wide, in HUD units. */
    private val viewH = Config.VIEW_ROWS * Config.TILE
    private val widths = listOf(viewH * 16f / 9f, viewH * 4f / 3f, viewH * 20f / 9f)

    @Test
    fun `all four rings fit in a row under the coins clear of the pause button and the practice badge`() {
        for (zen in listOf(false, true)) {
            val cy = PowerRings.centerY(zen)
            val top = cy - PowerRings.RADIUS
            assertTrue("under the row above (zen=$zen)", top >= PowerRings.rowAbove(zen) + 2f)
            for (w in widths) {
                val last = PowerRings.centerX(PowerRings.RINGS.size - 1) + PowerRings.RADIUS
                // The pause button and the PRACTICE badge left of it (Menu: from w/2 - 34u, u = a hundredth of the height).
                val u = viewH / 100f
                // The pause button (w/2 - 6u) always; the badge (practice: stages only, never Zen) too.
                assertTrue("clear of pause at width $w", last < w / 2 - 6 * u || top > 13 * u)
                if (!zen) assertTrue("clear of the badge at width $w", last < w / 2 - 34 * u || top > 13 * u)
                assertTrue(last < w)
                assertTrue("in the top half, over the sky, not the ground", cy + PowerRings.RADIUS < viewH / 2)
            }
        }
        for (i in 1 until PowerRings.RINGS.size) {
            assertTrue("rings don't touch", PowerRings.centerX(i) - PowerRings.centerX(i - 1) >= 2 * PowerRings.RADIUS + 2f)
        }
    }

    @Test
    fun `every ring's arc and icon stand out from its disc on any sky`() {
        // Bright day, white cloud, sunset, dusk, night, fog, and the menu's dark overlay.
        val skies = listOf(
            PowerRings.rgb(255, 255, 255), PowerRings.rgb(120, 190, 255), PowerRings.rgb(250, 160, 90),
            PowerRings.rgb(90, 70, 120), PowerRings.rgb(10, 12, 30), PowerRings.rgb(200, 205, 210), PowerRings.rgb(0, 0, 0),
        )
        for (sky in skies) {
            val disc = PowerRings.over(PowerRings.DISC, sky)
            for (ring in PowerRings.RINGS) {
                val c = PowerRings.contrast(ring.color, disc)
                assertTrue("$ring arc on sky ${sky.toUInt().toString(16)}: $c", c >= 4.5)
            }
            val icon = PowerRings.contrast(PowerRings.ICON_COLOR, disc)
            assertTrue("icon on sky ${sky.toUInt().toString(16)}: $icon", icon >= 7.0)
            // The empty track is fainter than the arc, so the time left reads at a glance.
            val track = PowerRings.over(PowerRings.TRACK, disc)
            for (ring in PowerRings.RINGS) assertTrue(PowerRings.contrast(ring.color, disc) > PowerRings.contrast(track, disc) + 1.5)
        }
        // The colours tell the power-ups apart.
        assertEquals(PowerRings.RINGS.size, PowerRings.RINGS.map { it.color }.toSet().size)
        // The maths is the WCAG one: black on white is 21, a colour on itself 1.
        assertEquals(21.0, PowerRings.contrast(PowerRings.rgb(0, 0, 0), PowerRings.rgb(255, 255, 255)), 0.01)
        assertEquals(1.0, PowerRings.contrast(PowerRings.Ring.MEGA.color, PowerRings.Ring.MEGA.color), 0.001)
    }

    @Test
    fun `a ring shows the time left of a real power-up emptying as it runs`() {
        val rows = arrayOf("." .repeat(300), "...g" + ".".repeat(296), "#".repeat(300), "#".repeat(300))
        val g = Game.custom(Level.fromRows(*rows), powerUps = PowerUps(on = true, mega = 2))
        g.step(Input.JUMP)
        g.step(Input.NONE)
        var t = 0
        while (GameEvent.MEGA !in g.events) {
            g.step(Input.NONE)
            assertTrue(t++ < 500)
        }
        val ring = PowerRings.Ring.MEGA
        assertEquals(g.powerUps.megaTicks, PowerRings.total(g, ring))
        assertEquals(1f, PowerRings.fraction(PowerRings.left(g, ring), PowerRings.total(g, ring)), 0.001f)
        repeat(g.powerUps.megaTicks / 2) { g.step(Input.NONE) }
        assertEquals(0.5f, PowerRings.fraction(PowerRings.left(g, ring), PowerRings.total(g, ring)), 0.01f)
        assertEquals(0, PowerRings.left(g, PowerRings.Ring.ROCKET))
        while (g.megaTicks > 0) g.step(Input.NONE)
        assertEquals(0f, PowerRings.fraction(PowerRings.left(g, ring), PowerRings.total(g, ring)), 0f)
        assertFalse(PowerRings.RINGS.any { PowerRings.left(g, it) > 0 })
    }

    @Test
    fun `the HUD corner the bosses keep out of holds the seeds and coins counters and the first ring - issue 215`() {
        // The counters: an icon, a gap, then up to three digits of the label's text.
        val counters = PowerRings.PAD + PowerRings.ICON + 3f + 3 * 0.62f * HudLayout.LABEL_SIZE
        assertTrue("counters $counters wide", counters <= Config.HUD_CORNER_W)
        assertTrue("first ring", PowerRings.centerX(0) + PowerRings.RADIUS <= Config.HUD_CORNER_W)
        assertTrue("rings' bottom", PowerRings.centerY(false) + PowerRings.RADIUS <= Config.HUD_CORNER_H)
        assertEquals(PowerRings.PAD, HudLayout.PAD, 0f)
        assertEquals(PowerRings.ICON, HudLayout.ICON, 0f)
    }
}
