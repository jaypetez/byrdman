package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.TimeOfDay
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertNotEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.math.abs
import kotlin.math.pow
import kotlin.test.Test

/** Batch 27: the feathers read on every backdrop, tell their tiers apart, and never flash. */
class FeatherArtTest {
    private fun lum(c: Int): Double {
        fun ch(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255)
    }

    private fun contrast(a: Int, b: Int) = (maxOf(lum(a), lum(b)) + 0.05) / (minOf(lum(a), lum(b)) + 0.05)

    @Test
    fun `each tier's sprite is a clean outlined feather that fits its cell`() {
        for (t in 1..3) {
            val rows = FeatherArt.rows(t)
            val px = FeatherArt.pixels(t) // fails on a ragged row or an unknown colour
            assertEquals(FeatherArt.WIDTH * FeatherArt.HEIGHT, px.size)
            assertTrue(FeatherArt.WIDTH <= Config.TILE && FeatherArt.HEIGHT <= Config.TILE)
            assertTrue("tier $t is outlined", rows.first().contains('K') && rows.last().contains('K'))
            // Its stripes: tier n has n dark bands across the vane.
            assertEquals("tier $t stripes", t, rows.count { r -> r.count { it == '2' } >= 4 })
        }
        assertNotEquals(FeatherArt.rows(1), FeatherArt.rows(2))
        assertNotEquals(FeatherArt.rows(2), FeatherArt.rows(3))
    }

    @Test
    fun `every tier reads against every sky and against its own outline`() {
        val skies = TimeOfDay.entries.flatMap { t -> listOf(0f, 0.5f, 1f).map { StageLooks.skyAt(t, it) } }
        for (t in 1..3) {
            val c = FeatherArt.colors(t)
            assertTrue("tier $t fill vs outline", contrast(c.fill, FeatherArt.OUTLINE) >= 7.0)
            assertTrue("tier $t stripes vs outline", contrast(c.shade, FeatherArt.OUTLINE) >= 2.0)
            for (sky in skies) {
                // On a bright sky the dark outline reads, on a dark one the light fill: WCAG 1.4.11 asks 3:1 of graphics.
                val best = maxOf(contrast(c.fill, sky), contrast(FeatherArt.OUTLINE, sky))
                assertTrue("tier $t on ${sky.toUInt().toString(16)}: $best", best >= 3.0)
            }
        }
    }

    @Test
    fun `the tiers' colours differ clearly and none is a coin's gold`() {
        val gold = 0xFFD641
        val fills = (1..3).map { FeatherArt.colors(it).fill and 0xFFFFFF }
        for (i in fills.indices) for (j in fills.indices) if (i < j) {
            val d = abs((fills[i] shr 16 and 255) - (fills[j] shr 16 and 255)) +
                abs((fills[i] shr 8 and 255) - (fills[j] shr 8 and 255)) + abs((fills[i] and 255) - (fills[j] and 255))
            assertTrue("tiers ${i + 1} and ${j + 1}: $d", d >= 120)
        }
        assertTrue(fills.none { it == gold })
    }

    @Test
    fun `feathers never flash - a slow small bob that stops with reduced motion`() {
        assertTrue("a bob of 3 s or slower", FeatherArt.BOB_TICKS >= 3 * Config.TICKS_PER_SECOND)
        for (t in 0 until 400) {
            assertEquals(0f, FeatherArt.bob(t, 2, reducedMotion = true))
            assertTrue(abs(FeatherArt.bob(t, 2, reducedMotion = false)) <= 1.5f)
            assertTrue("smooth", abs(FeatherArt.bob(t + 1, 2, false) - FeatherArt.bob(t, 2, false)) < 0.1f)
        }
        assertTrue("found ones are faint, never blinking", FeatherArt.FOUND_ALPHA in 40..140)
    }

    @Test
    fun `every feather hat is coloured like its tier and dresses the bird`() {
        for ((i, hat) in Cosmetics.FEATHER_HATS.withIndex()) {
            assertEquals(i + 1, Cosmetics.featherHatTier(hat.id))
            assertEquals(FeatherArt.colors(i + 1).fill, hat.colors.getValue('1'))
            assertTrue(hat.id in Cosmetics.ALL_HATS.map { it.id })
            assertEquals(0, hat.price)
        }
        assertEquals(0, Cosmetics.featherHatTier("cap"))
    }
}
