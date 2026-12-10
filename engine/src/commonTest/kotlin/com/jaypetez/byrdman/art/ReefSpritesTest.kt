package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Tile
import com.jaypetez.byrdman.core.TimeOfDay
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import com.jaypetez.byrdman.testing.format
import kotlin.test.Test

/** World 8's art (batch 37): the reef's sprites, the water they are seen against, and the theme. */
class ReefSpritesTest {
    private fun opaque(rows: List<String>) = ReefSprites.pixels(rows).filter { it ushr 24 == 255 }

    /** [over] with [color] laid on it at [alpha] (0..255), as the renderer lays the water over the scenery. */
    private fun blend(color: Int, over: Int, alpha: Int): Int {
        fun ch(s: Int) = ((color shr s and 255) * alpha + (over shr s and 255) * (255 - alpha)) / 255
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /**
     * Every colour the water can be at [time]: its tint laid over the brightest and the darkest
     * the scenery behind it gets at that time (the sky's top and bottom, white and near-black).
     */
    private fun waters(time: TimeOfDay): List<Int> {
        val sky = StageLooks.sky(time)
        return listOf(sky.top, sky.bottom, 0xFFFFFFFF.toInt(), 0xFF101018.toInt()).map { blend(ReefSprites.water(time), it, ReefSprites.WATER_ALPHA) }
    }

    @Test
    fun `the reef theme is its own pale sand and nothing is drawn growing on it`() {
        val r = TileArt.REEF
        assertEquals(r, TileArt.forWorld(8))
        assertEquals(0, r.decor.size)
        assertTrue((0 until 1000).all { TileArt.decor(r, it) == -1 })
        assertTrue(r.ground === TileArt.SEA_SAND)
        // The desert's hot orange sand comes out a pale cream: bright, and no longer orange.
        val sand = TileArt.applyMatrix(TileArt.SEA_SAND, 0xFFF7C382.toInt())
        val red = sand shr 16 and 255
        val blue = sand and 255
        assertTrue("pale: $red/$blue", red > 220 && blue > 170 && red - blue < 60)
        for (k in listOf(EntityKind.AIR_BUBBLE, EntityKind.JELLYFISH, EntityKind.PUFFER, EntityKind.CRAB)) assertTrue("$k", TileArt.reefSprite(k))
        assertTrue(TileArt.reefSprite(Tile.CURRENT_BACK) && TileArt.reefSprite(Tile.CURRENT_FORWARD))
        assertFalse(TileArt.reefSprite(Tile.SOLID))
    }

    @Test
    fun `every reef sprite is a clean rectangle in its palette every hazard outlined`() {
        for ((name, rows) in ReefSprites.ALL) {
            val px = ReefSprites.pixels(rows) // fails on a ragged row or an unknown colour
            assertEquals(name, rows[0].length * rows.size, px.size)
            assertTrue("$name is not empty", px.any { it != 0 })
        }
        for (name in ReefSprites.HAZARDS) assertTrue("$name has the hazards' outline", ReefSprites.ALL.getValue(name).any { 'K' in it })
        // The air bubble helps: it has no hazard outline, and is pale and see-through.
        assertFalse(ReefSprites.AIR_BUBBLE.any { 'K' in it })
        assertFalse("air bubble" in ReefSprites.HAZARDS)
    }

    @Test
    fun `the art matches the hit boxes`() {
        fun size(rows: List<String>, scale: Int = 1) = rows[0].length * scale to rows.size * scale
        assertEquals(Config.JELLY_W.toInt() to Config.JELLY_H.toInt(), size(ReefSprites.JELLY_1))
        assertEquals(size(ReefSprites.JELLY_1), size(ReefSprites.JELLY_2))
        assertEquals(Config.PUFFER_SMALL_W.toInt() to Config.PUFFER_SMALL_H.toInt(), size(ReefSprites.PUFFER_CALM))
        // Swelling (the tell) a little bigger than calm, puffed exactly its big box.
        assertTrue(ReefSprites.PUFFER_SWELL[0].length > ReefSprites.PUFFER_CALM[0].length)
        assertEquals(Config.PUFFER_BIG.toInt() to Config.PUFFER_BIG.toInt(), size(ReefSprites.PUFFER_BIG, ReefSprites.BIG_SCALE))
        // The crab is drawn bigger than its box (batch 15, #224), every pose one size (BossLooksTest checks where).
        for (f in listOf(ReefSprites.CRAB_1, ReefSprites.CRAB_2, ReefSprites.CRAB_LOW, ReefSprites.CRAB_HIGH)) {
            assertEquals(size(ReefSprites.CRAB_1), size(f))
            assertTrue(f[0].length * ReefSprites.BIG_SCALE > Config.BOSS_W && f.size * ReefSprites.BIG_SCALE > Config.BOSS_H)
        }
        // The two tells look different from the crab at rest and from each other.
        assertTrue(ReefSprites.CRAB_LOW != ReefSprites.CRAB_1 && ReefSprites.CRAB_HIGH != ReefSprites.CRAB_1 && ReefSprites.CRAB_LOW != ReefSprites.CRAB_HIGH)
        // The high claw is raised in the top half of the crab, the low one held in the bottom half.
        fun clawRows(rows: List<String>) = rows.indices.filter { 'O' in rows[it] }
        assertTrue(clawRows(ReefSprites.CRAB_HIGH).max() < ReefSprites.CRAB_HIGH.size / 2)
        assertTrue(clawRows(ReefSprites.CRAB_LOW).min() >= ReefSprites.CRAB_LOW.size / 2)
        assertEquals(Config.CORAL_SIZE.toInt() to Config.CORAL_SIZE.toInt(), size(ReefSprites.CORAL_CHUNK))
        assertEquals(Config.CRAB_BUBBLE_SIZE.toInt() to Config.CRAB_BUBBLE_SIZE.toInt(), size(ReefSprites.CRAB_BUBBLE))
        assertEquals(Config.PICKUP_SIZE.toInt() to Config.PICKUP_SIZE.toInt(), size(ReefSprites.AIR_BUBBLE))
        // Coral on the sand fills its tile at the bottom, no taller than the spike that hurts there
        // (plus its outline); an urchin hangs from the top of its tile.
        val t = Config.TILE.toInt()
        assertEquals(t to t, size(ReefSprites.CORAL_HEAD))
        val coralTop = ReefSprites.CORAL_HEAD.indexOfFirst { r -> r.any { it != '.' } }
        assertTrue("coral is ${t - coralTop} tall", t - coralTop <= Config.SPIKE_HEIGHT.toInt() + 2)
        assertTrue(ReefSprites.CORAL_HEAD.last().any { it != '.' })
        val urchinFoot = ReefSprites.URCHIN.indexOfLast { r -> r.any { it != '.' } }
        assertTrue("urchin reaches ${urchinFoot + 1}", urchinFoot + 1 <= Config.SPIKE_HEIGHT.toInt() + 2)
        assertTrue(ReefSprites.URCHIN.first().any { it != '.' })
    }

    @Test
    fun `every hazard reads at 3 to 1 or better against the water at every time of day`() {
        // For each hazard, its outline or its main fill (whichever stands out more) against every
        // colour the water can be: the outline carries it by day, the bright fill by night.
        for (name in ReefSprites.WATER_HAZARDS) {
            val px = opaque(ReefSprites.ALL.getValue(name))
            val counts = px.groupingBy { it }.eachCount()
            val outline = ReefSprites.PALETTE.getValue('K')
            val fill = counts.filterKeys { it != outline }.maxBy { it.value }.key
            for (time in TimeOfDay.entries) for (water in waters(time)) {
                val best = maxOf(ByrdmanSprites.contrast(outline, water), ByrdmanSprites.contrast(fill, water))
                assertTrue("$name at $time on ${water.toUInt().toString(16)}: ${"%.2f".format(best)}", best >= 3.0)
            }
        }
    }

    @Test
    fun `the crab and what it throws read at 3 to 1 or better against its tide pool by night`() {
        // 8-5 is at night, in front of the crab_cove backdrop: the band where it stands, as baked.
        val band = BackdropArt.critterBand("crab_cove", TimeOfDay.NIGHT)
        fun contrast(c: Int) = (maxOf(ByrdmanSprites.luminance(c), band) + 0.05) / (minOf(ByrdmanSprites.luminance(c), band) + 0.05)
        for (name in listOf("crab1", "crab2", "crabLow", "crabHigh", "coralChunk", "crabBubble")) {
            val px = opaque(ReefSprites.ALL.getValue(name))
            val best = px.toSet().maxOf { contrast(it) }
            val share = px.count { contrast(it) >= 3.0 }.toDouble() / px.size
            assertTrue("$name: best ${"%.2f".format(best)}, ${"%.0f".format(share * 100)}% of it at 3:1", best >= 3.0 && share >= 0.3)
        }
    }

    @Test
    fun `the water gets darker towards night and the air bubble is the palest thing in it`() {
        val order = listOf(TimeOfDay.NOON, TimeOfDay.DUSK, TimeOfDay.NIGHT, TimeOfDay.MIDNIGHT)
        val lums = order.map { ByrdmanSprites.luminance(ReefSprites.water(it)) }
        assertEquals(lums.sortedDescending(), lums)
        val rim = ReefSprites.PALETTE.getValue('b')
        for (time in TimeOfDay.entries) assertTrue(ByrdmanSprites.contrast(rim, ReefSprites.water(time)) >= 2.0)
    }
}
