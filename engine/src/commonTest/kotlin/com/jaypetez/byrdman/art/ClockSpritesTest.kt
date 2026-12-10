package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Tile
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import com.jaypetez.byrdman.testing.format
import kotlin.test.Test

/** World 10's art (batch 39): the Clockwork Tower's sprites, the skies, floors and scenery they are seen against, its theme and its backdrops. */
class ClockSpritesTest {
    private fun opaque(rows: List<String>) = ClockSprites.pixels(rows).filter { it ushr 24 == 255 }

    /** World 10's stages and its bonus stage. */
    private val stages by lazy { (Content.default.stages + Content.default.bonus).filter { it.id.startsWith("10-") } }

    @Test
    fun `the tower's theme is dull brass over dark oak nothing grows on it and it draws its own things`() {
        val m = TileArt.CLOCK
        assertEquals(m, TileArt.forWorld(10))
        assertEquals(0, m.decor.size)
        assertTrue((0 until 1000).all { TileArt.decor(m, it) == -1 })
        assertTrue(m.ground === TileArt.BRASS)
        // Snow comes out a dull brass, the earth a dark oak: both darker than the hazards' bright fills.
        val top = TileArt.applyMatrix(TileArt.BRASS, 0xFFFFFFFF.toInt())
        val earth = TileArt.applyMatrix(TileArt.BRASS, 0xFFCB815E.toInt())
        assertTrue("warm: ${top.toUInt().toString(16)}", (top shr 16 and 255) > (top and 255) + 50)
        assertTrue(ByrdmanSprites.luminance(top) < 0.35 && ByrdmanSprites.luminance(earth) < 0.12)
        for (k in listOf(EntityKind.GEAR, EntityKind.PENDULUM, EntityKind.BELL, EntityKind.CUCKOO, EntityKind.BEETLE, EntityKind.PISTON, EntityKind.DRUMMER, EntityKind.CROW_KING)) {
            assertTrue("$k", TileArt.clockSprite(k))
        }
        assertTrue(TileArt.clockSprite(Tile.CONVEYOR_BACK) && TileArt.clockSprite(Tile.CONVEYOR_FORWARD))
        assertFalse(TileArt.clockSprite(EntityKind.COIN) || TileArt.clockSprite(Tile.SOLID))
    }

    @Test
    fun `every tower sprite is a clean rectangle in its palette every hazard outlined the bell not`() {
        for ((name, rows) in ClockSprites.ALL) {
            val px = ClockSprites.pixels(rows) // fails on a ragged row or an unknown colour
            assertEquals(name, rows[0].length * rows.size, px.size)
            assertTrue("$name is not empty", px.any { it != 0 })
        }
        for (name in ClockSprites.HAZARDS) assertTrue("$name has the hazards' outline", ClockSprites.ALL.getValue(name).any { 'K' in it })
        // The bell only helps: no hazard outline, and no hazard wears its gold.
        for (b in listOf(ClockSprites.BELL, ClockSprites.BELL_RESTING)) assertFalse(b.any { 'K' in it })
        for (name in ClockSprites.HAZARDS) assertFalse("$name is the bell's gold", ClockSprites.ALL.getValue(name).any { 'P' in it })
        // A resting bell looks tarnished: none of the ringing bell's gold.
        assertFalse(ClockSprites.BELL_RESTING.any { 'P' in it })
    }

    @Test
    fun `the art matches the hit boxes`() {
        fun size(rows: List<String>, scale: Int = 1) = rows[0].length * scale to rows.size * scale
        assertEquals(Config.BEETLE_W.toInt() to Config.BEETLE_H.toInt(), size(ClockSprites.BEETLE_1))
        assertEquals(size(ClockSprites.BEETLE_1), size(ClockSprites.BEETLE_2))
        assertEquals(Config.CUCKOO_W.toInt() to Config.CUCKOO_H.toInt(), size(ClockSprites.CUCKOO))
        assertEquals(Config.DRUMMER_W.toInt() to Config.DRUMMER_H.toInt(), size(ClockSprites.DRUMMER_1))
        assertEquals(size(ClockSprites.DRUMMER_1), size(ClockSprites.DRUMMER_2))
        assertEquals(Config.CORK_SIZE.toInt() to Config.CORK_SIZE.toInt(), size(ClockSprites.CORK))
        assertEquals(Config.GEAR_SAW_SIZE.toInt() to Config.GEAR_SAW_SIZE.toInt(), size(ClockSprites.GEAR_SAW))
        assertEquals(Config.GEAR_SPIN_SIZE.toInt() to Config.GEAR_SPIN_SIZE.toInt(), size(ClockSprites.GEAR_SPIN))
        assertEquals(Config.KING_BELL_SIZE.toInt() to Config.KING_BELL_SIZE.toInt(), size(ClockSprites.BELL))
        // The King is drawn bigger than his box (batch 15, #224), one size in every phase and pose, and each phase looks its own.
        val kings = listOf(ClockSprites.KING_1A, ClockSprites.KING_1B, ClockSprites.KING_2A, ClockSprites.KING_2B, ClockSprites.KING_3A, ClockSprites.KING_3B)
        for (k in kings) assertEquals(size(ClockSprites.KING_1A), size(k))
        assertTrue(ClockSprites.KING_1A[0].length * ClockSprites.BIG_SCALE > Config.BOSS_W && ClockSprites.KING_1A.size * ClockSprites.BIG_SCALE > Config.BOSS_H)
        assertTrue(ClockSprites.KING_1A != ClockSprites.KING_2A && ClockSprites.KING_2A != ClockSprites.KING_3A)
        // Phase 3's eyes glow red: only phase 3 has the glowing colour.
        assertTrue(ClockSprites.KING_3A.any { 'H' in it })
        assertFalse(ClockSprites.KING_1A.any { 'H' in it } || ClockSprites.KING_2A.any { 'H' in it })
        // The cuckoo's bird is at its front (left), where it pokes out of its door at the right end.
        assertTrue(ClockSprites.CUCKOO.all { r -> r.indexOf('C').let { it < 0 || it < 12 } })
    }

    /** What a tower hazard is seen against: every World 10 stage's sky (top and horizon) and its floor's rim, tinted for its time. */
    private val backgrounds: List<Pair<String, Int>> by lazy {
        val out = ArrayList<Pair<String, Int>>()
        for (time in stages.map { it.look.time }.distinct()) {
            val sky = StageLooks.sky(time)
            out += "sky top at $time" to sky.top
            out += "horizon at $time" to sky.bottom
            // The floor's brass rim, which a critter stands on (the oak below the floor line is never behind one).
            out += "floor at $time" to sky.tiles.apply(TileArt.applyMatrix(TileArt.BRASS, 0xFFFFFFFF.toInt()))
        }
        out
    }

    private val bands: List<Pair<String, Double>> by lazy {
        stages.map { s -> "${s.id} (${s.backdrop} at ${s.look.time})" to BackdropArt.critterBand(s.backdrop, s.look.time) }
    }

    @Test
    fun `every hazard reads at 3 to 1 or better against every tower sky floor and stage's scenery`() {
        fun contrastLum(a: Double, b: Double) = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
        assertEquals(6, stages.size)
        for (name in ClockSprites.HAZARDS) {
            val px = opaque(ClockSprites.ALL.getValue(name))
            val outline = ClockSprites.PALETTE.getValue('K')
            val colours = px.toSet()
            for ((what, bg) in backgrounds) {
                // The outline or a fill colour that covers a good share of it.
                val best = colours.filter { c -> c == outline || px.count { it == c } >= px.size / 6 }.maxOf { ByrdmanSprites.contrast(it, bg) }
                assertTrue("$name against $what: ${"%.2f".format(best)}", best >= 3.0)
            }
            // The King and his gears are met only in his own stage (10-5); the rest anywhere in the tower.
            val king = name.startsWith("king") || name.startsWith("gear")
            for ((what, band) in bands.filter { !king || it.first.startsWith("10-5") }) {
                val lum = colours.associateWith { ByrdmanSprites.luminance(it) }
                val share = px.count { contrastLum(lum.getValue(it), band) >= 3.0 }.toDouble() / px.size
                assertTrue("$name against $what: ${"%.0f".format(share * 100)}% at 3:1", share >= 0.3)
            }
        }
    }

    @Test
    fun `the piston the belts and the teeth are drawn in colours that read on the tower's dark scenery`() {
        // Drawn by hand in the painter: the piston's steel rod and its dark outline, the belts' gold
        // chevrons, a tooth's brass. Each at 3:1 or better against every tower stage's band.
        val rod = 0xFFE2E8F0.toInt()
        val chevron = 0xFFFFC846.toInt()
        val tooth = 0xFFD6AA54.toInt()
        for ((what, band) in bands) {
            for ((n, c) in listOf("rod" to rod, "chevron" to chevron, "tooth" to tooth)) {
                val l = ByrdmanSprites.luminance(c)
                assertTrue("$n against $what", (maxOf(l, band) + 0.05) / (minOf(l, band) + 0.05) >= 3.0)
            }
        }
    }

    @Test
    fun `nothing flashes - every tell holds a third of a second or more and the King's stagger is long and steady`() {
        // The painter changes a tell's picture once as it starts and once as it ends, and the King's
        // wings and the crow's wings every 10 ticks (under 3 Hz); the tells last far longer than 20 ticks.
        assertTrue(Config.CUCKOO_TELL_TICKS >= 20 && Config.DRUM_TELL_TICKS >= 20 && Config.PISTON_STEAM_TICKS >= 20)
        assertTrue(Config.KING_STAGGER_TICKS >= 60)
        // The King's wing frames differ only by the wing plates: no flare of colour between them.
        for ((a, b) in listOf(ClockSprites.KING_1A to ClockSprites.KING_1B, ClockSprites.KING_3A to ClockSprites.KING_3B)) {
            assertEquals(a.joinToString("").toSet() - 'K' - '.', b.joinToString("").toSet() - 'K' - '.')
        }
    }

    @Test
    fun `the tower's backdrops are dark brass and wood each stage its own with gears and a great dial`() {
        val names = listOf("clock_gardens", "gear_works", "pendulum_hall", "bell_tower_top", "clock_face")
        for (s in Content.default.stages.filter { it.id.startsWith("10-") }) assertTrue(s.backdrop in names)
        assertTrue(BackdropArt.of("gear_works").layers.any { it.kind == BackdropArt.Kind.GEARWORK })
        assertTrue(BackdropArt.of("clock_face").layers.any { it.kind == BackdropArt.Kind.CLOCKFACE })
        assertTrue(BackdropArt.of("pendulum_hall").layers.any { it.kind == BackdropArt.Kind.CLOCKFACE })
        // Kept dark: where the critters stand, every tower stage's scenery is dim.
        for ((what, band) in bands) assertTrue("$what: $band", band < 0.12)
    }
}
