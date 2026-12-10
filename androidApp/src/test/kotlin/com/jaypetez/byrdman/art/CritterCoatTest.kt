package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Weather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Issue #206: a dark-coated cannon or squirrel keeps its own detail (its pale barrel, its face) on
 * a bright band, instead of the near-black box the fixed coat of 45 made of it, and still stands
 * 3:1 off the band (issue #99).
 */
class CritterCoatTest {
    private val sheet = javax.imageio.ImageIO.read(
        listOf(File("src/main/assets/kenney/characters.png"), File("androidApp/src/main/assets/kenney/characters.png")).first { it.isFile },
    )

    private fun cell(index: Int): IntArray =
        sheet.getRGB((index % TileArt.CHAR_COLUMNS) * 24, (index / TileArt.CHAR_COLUMNS) * 24, 24, 24, null, 0, 24)

    private val pixels = CritterCoat.critterPixels(::cell)

    /** The band each stage's ground critters stand in front of, fog's lift included, as the renderer works it out. */
    private val darkCoatStages: List<Pair<String, Double>> by lazy {
        val ground = setOf(EntityKind.SCORPION, EntityKind.SQUIRREL, EntityKind.CANNON)
        Content.default.stages.filter { s -> Game.stage(s.id).level.entities.any { it.kind in ground } }
            .map { s -> s.id to BackdropArt.critterBand(s.backdrop, s.look.time) + if (s.look.weather == Weather.FOG) CritterCoat.FOG_LIFT else 0.0 }
            .filter { it.second >= CritterCoat.BRIGHT_BAND }
    }

    /**
     * Luminance levels of [cellPixels] under the coat [mul]: each distinct coated colour's
     * luminance with its share of the opaque pixels.
     */
    private fun levels(cellPixels: IntArray, mul: Int): List<Pair<Double, Double>> {
        val opaque = cellPixels.filter { (it ushr 24) != 0 }
        return opaque.groupBy { CritterCoat.coated(it, mul) and 0xFFFFFF }
            .map { (c, list) -> ByrdmanSprites.luminance(c or (0xFF shl 24)) to list.size.toDouble() / opaque.size }
    }

    /** The detail a coat leaves: the contrast of the darkest and lightest levels that each cover 3% of the sprite or more. */
    private fun detail(cellPixels: IntArray, mul: Int): Double {
        val big = levels(cellPixels, mul).filter { it.second >= 0.03 }.map { it.first }
        return CritterCoat.ratio(big.max(), big.min())
    }

    @Test
    fun `on 3-3's snow and 3-2's ice a dark-coated cannon and squirrel keep their barrel and face`() {
        // 2:1 between the outline and the pale parts: two levels a child tells apart. The old coat
        // of 45 left 1.4:1 (a black box).
        for (id in listOf("3-3", "3-2", "3-1")) {
            val band = darkCoatStages.single { it.first == id }.second
            val mul = CritterCoat.mul(band, pixels)
            for (kind in listOf(EntityKind.CANNON, EntityKind.SQUIRREL)) {
                for (frame in TileArt.character(kind)) {
                    val d = detail(cell(frame), mul)
                    assertTrue("$id $kind frame $frame, coat $mul: detail ${"%.2f".format(d)}:1", d >= 2.0)
                }
            }
        }
        // The old coat fails it: the check can see the bug.
        assertTrue(detail(cell(TileArt.character(EntityKind.CANNON)[0]), 45) < 2.0)
    }

    @Test
    fun `every dark-coated critter still stands 3 to 1 off its band`() {
        assertTrue("dark-coat stages found: $darkCoatStages", darkCoatStages.size >= 8)
        for ((id, band) in darkCoatStages) {
            val mul = CritterCoat.mul(band, pixels)
            val r = CritterCoat.ratio(band, CritterCoat.meanLuminance(pixels, mul))
            assertTrue("$id: band ${"%.3f".format(band)}, coat $mul, ${"%.2f".format(r)}:1", r >= 3.0)
            assertTrue(mul in CritterCoat.DARKEST..CritterCoat.BRIGHTEST)
        }
    }

    @Test
    fun `a brighter band gets a brighter coat, never darker than the old one`() {
        val coats = listOf(0.17, 0.25, 0.35, 0.5, 0.7).map { CritterCoat.mul(it, pixels) }
        assertEquals("never darker as the band brightens: $coats", coats.sorted(), coats)
        assertTrue("the brightest bands get the brightest coat: $coats", coats.last() == CritterCoat.BRIGHTEST)
        assertTrue("brighter than the old 45 on 3-3's snow: $coats", coats[3] > 45)
        // A band too dim for 3:1 at all keeps the darkest coat.
        assertEquals(CritterCoat.DARKEST, CritterCoat.mul(0.05, pixels))
    }

    @Test
    fun `the coat multiplies each channel as LightingColorFilter does`() {
        assertEquals(0xFF000000.toInt(), CritterCoat.coated(0xFF000000.toInt(), 150))
        assertEquals(0xFF969696.toInt(), CritterCoat.coated(0xFFFFFFFF.toInt(), 150))
        assertEquals(0x80102030, CritterCoat.coated(0x80204060.toInt(), 128).toLong() and 0xFFFFFFFFL)
    }
}
