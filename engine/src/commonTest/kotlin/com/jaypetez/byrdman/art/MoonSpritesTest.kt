package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.TimeOfDay
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import com.jaypetez.byrdman.testing.format
import kotlin.test.Test

/** World 9's art (batch 38): the Moon's sprites, the space and dust they are seen against, its theme and its backdrops. */
class MoonSpritesTest {
    private fun opaque(rows: List<String>) = MoonSprites.pixels(rows).filter { it ushr 24 == 255 }

    @Test
    fun `the Moon theme is pale lunar dust over grey rock and nothing grows on it`() {
        val m = TileArt.MOON
        assertEquals(m, TileArt.forWorld(9))
        assertEquals(0, m.decor.size)
        assertTrue((0 until 1000).all { TileArt.decor(m, it) == -1 })
        assertTrue(m.ground === MoonSprites.DUST)
        // Snow comes out a pale, cool grey; the orange earth a mid grey: no colour left in either.
        val snow = TileArt.applyMatrix(MoonSprites.DUST, 0xFFFFFFFF.toInt())
        val earth = TileArt.applyMatrix(MoonSprites.DUST, 0xFFCB815E.toInt())
        for (c in listOf(snow, earth)) {
            val r = c shr 16 and 255
            val b = c and 255
            assertTrue("grey: ${c.toUInt().toString(16)}", kotlin.math.abs(r - b) <= 8)
        }
        assertTrue(ByrdmanSprites.luminance(snow) > 0.8 && ByrdmanSprites.luminance(earth) < 0.35)
        for (k in listOf(EntityKind.FUEL, EntityKind.METEOR, EntityKind.ROVER, EntityKind.UFO)) assertTrue("$k", TileArt.moonSprite(k))
        assertFalse(TileArt.moonSprite(EntityKind.COIN))
    }

    @Test
    fun `every Moon sprite is a clean rectangle in its palette every hazard outlined the fuel can not`() {
        for ((name, rows) in MoonSprites.ALL) {
            val px = MoonSprites.pixels(rows) // fails on a ragged row or an unknown colour
            assertEquals(name, rows[0].length * rows.size, px.size)
            assertTrue("$name is not empty", px.any { it != 0 })
        }
        for (name in MoonSprites.HAZARDS) assertTrue("$name has the hazards' outline", MoonSprites.ALL.getValue(name).any { 'K' in it })
        // The fuel can only helps: no hazard outline, and nothing else on the Moon is its pale green.
        assertFalse(MoonSprites.FUEL.any { 'K' in it })
        assertFalse("fuel" in MoonSprites.HAZARDS)
        for (name in MoonSprites.HAZARDS) assertFalse("$name is the fuel's green", MoonSprites.ALL.getValue(name).any { 'F' in it })
    }

    @Test
    fun `the art matches the hit boxes`() {
        fun size(rows: List<String>, scale: Int = 1) = rows[0].length * scale to rows.size * scale
        assertEquals(Config.ROVER_W.toInt() to Config.ROVER_H.toInt(), size(MoonSprites.ROVER_1))
        assertEquals(size(MoonSprites.ROVER_1), size(MoonSprites.ROVER_2))
        assertEquals(Config.PICKUP_SIZE.toInt() to Config.PICKUP_SIZE.toInt(), size(MoonSprites.FUEL))
        assertEquals(Config.PROBE_SIZE.toInt() to Config.PROBE_SIZE.toInt(), size(MoonSprites.PROBE))
        assertEquals(Config.RAY_SIZE.toInt() to Config.RAY_SIZE.toInt(), size(MoonSprites.RAY))
        // The saucer is drawn bigger than its box (batch 15, #224), every pose one size; its tells differ from it at rest and from each other.
        for (f in listOf(MoonSprites.UFO_1, MoonSprites.UFO_2, MoonSprites.UFO_HATCH, MoonSprites.UFO_EYE)) {
            assertEquals(size(MoonSprites.UFO_1), size(f))
            assertTrue(f[0].length * MoonSprites.BIG_SCALE > Config.BOSS_W && f.size * MoonSprites.BIG_SCALE > Config.BOSS_H)
        }
        assertTrue(MoonSprites.UFO_HATCH != MoonSprites.UFO_1 && MoonSprites.UFO_EYE != MoonSprites.UFO_1 && MoonSprites.UFO_HATCH != MoonSprites.UFO_EYE)
        // The hatch glows underneath (the bottom rows), the eye on its front (the left edge).
        assertTrue(MoonSprites.UFO_HATCH.indices.filter { 'H' in MoonSprites.UFO_HATCH[it] }.min() >= MoonSprites.UFO_HATCH.size * 3 / 4)
        assertTrue(MoonSprites.UFO_EYE.all { r -> r.indexOf('R').let { it < 0 || it <= 2 || it >= 10 } })
        assertTrue(MoonSprites.UFO_EYE.any { it.take(2).contains('R') })
        // Colour-blind safe (#145): each tell changes the saucer's silhouette, not only a few pixels' colours.
        fun shape(f: List<String>) = f.flatMapIndexed { y, r -> r.indices.filter { r[it] != '.' }.map { it to y } }.toSet()
        assertTrue("the hatch tell has its own shape", shape(MoonSprites.UFO_HATCH) != shape(MoonSprites.UFO_1))
        assertTrue("the eye tell has its own shape", shape(MoonSprites.UFO_EYE) != shape(MoonSprites.UFO_1))
        assertTrue("the two tells differ in shape", shape(MoonSprites.UFO_HATCH) != shape(MoonSprites.UFO_EYE))
        // Crystals fill their tile at the bottom, no taller than the spike that hurts there (plus the outline).
        val t = Config.TILE.toInt()
        assertEquals(t to t, size(MoonSprites.CRYSTAL))
        val top = MoonSprites.CRYSTAL.indexOfFirst { r -> r.any { it != '.' } }
        assertTrue("a crystal is ${t - top} tall", t - top <= Config.SPIKE_HEIGHT.toInt() + 2)
        val foot = MoonSprites.CRYSTAL_DOWN.indexOfLast { r -> r.any { it != '.' } }
        assertTrue(foot + 1 <= Config.SPIKE_HEIGHT.toInt() + 2)
    }

    /** What a hazard on the Moon is seen against: the black of space at every time, the dust, and each Moon stage's scenery band where critters stand. */
    private val backgrounds: List<Pair<String, Int>> by lazy {
        val out = ArrayList<Pair<String, Int>>()
        for (time in TimeOfDay.entries) {
            out += "space top at $time" to MoonSprites.spaceTop(time)
            out += "space horizon at $time" to MoonSprites.spaceBottom(time)
        }
        for (c in MoonSprites.DUST_COLORS) out += "dust" to c
        out
    }

    private val bands: List<Pair<String, Double>> by lazy {
        (Content.default.stages + Content.default.bonus).filter { it.id.startsWith("9-") }.map { s ->
            "${s.id} (${s.backdrop} at ${s.look.time})" to BackdropArt.critterBand(s.backdrop, s.look.time)
        }
    }

    @Test
    fun `every hazard reads at 3 to 1 or better against space the dust and every Moon stage's scenery`() {
        fun contrastLum(a: Double, b: Double) = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
        for (name in MoonSprites.HAZARDS) {
            val px = opaque(MoonSprites.ALL.getValue(name))
            val outline = MoonSprites.PALETTE.getValue('K')
            val colours = px.toSet()
            for ((what, bg) in backgrounds) {
                // The outline or a fill colour that covers a good share of it.
                val best = colours.filter { c -> c == outline || px.count { it == c } >= px.size / 6 }.maxOf { ByrdmanSprites.contrast(it, bg) }
                assertTrue("$name against $what: ${"%.2f".format(best)}", best >= 3.0)
            }
            // The UFO and what it fires are met only in its own stage (9-5); the rest anywhere on the Moon.
            val ufo = name.startsWith("ufo") || name == "probe" || name == "ray"
            for ((what, band) in bands.filter { !ufo || it.first.startsWith("9-5") }) {
                val lum = colours.associateWith { ByrdmanSprites.luminance(it) }
                val share = px.count { contrastLum(lum.getValue(it), band) >= 3.0 }.toDouble() / px.size
                assertTrue("$name against $what: ${"%.0f".format(share * 100)}% at 3:1", share >= 0.3)
            }
        }
    }

    @Test
    fun `nothing flashes - the saucer's rim lights step round no faster than once every 20 ticks`() {
        // The two rest frames differ by one rim light, and the painter changes frame every 20 ticks at
        // most (a third of a second each: under 3 Hz); the tells come on once and stay for 30 ticks.
        val diff = MoonSprites.UFO_1.indices.sumOf { y -> MoonSprites.UFO_1[y].indices.count { x -> MoonSprites.UFO_1[y][x] != MoonSprites.UFO_2[y][x] } }
        assertTrue("$diff pixels differ", diff in 1..4)
        assertTrue(Config.UFO_TELL_TICKS >= 20)
    }

    @Test
    fun `the Moon's skies are the black of space at every time of day and its backdrops are space sets`() {
        for (time in TimeOfDay.entries) {
            assertTrue("$time", ByrdmanSprites.luminance(MoonSprites.spaceTop(time)) < 0.02)
            assertTrue("$time", ByrdmanSprites.luminance(MoonSprites.spaceBottom(time)) < 0.08)
        }
        for (name in listOf("earthrise", "star_fields", "crater_plains", "lunar_base", "ufo_sky")) {
            val set = BackdropArt.of(name)
            assertTrue(name, set.space)
            assertTrue("$name has craters", set.layers.any { it.kind == BackdropArt.Kind.CRATERS })
        }
        assertTrue(BackdropArt.of("lunar_base").layers.any { it.kind == BackdropArt.Kind.DOMES })
        assertTrue(BackdropArt.SETS.values.filter { it.space }.all { it.name in listOf("earthrise", "star_fields", "crater_plains", "lunar_base", "ufo_sky") })
    }
}
