package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertNotEquals
import com.jaypetez.byrdman.testing.assertTrue
import com.jaypetez.byrdman.testing.format
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.test.Test

class CosmeticsTest {
    private val frames = ByrdmanSprites.ALL.mapValues { ByrdmanSprites.trim(it.value) }

    @Test
    fun `about nine skins and eight hats the first of each free prices climbing hats cheaper`() {
        // Batch 37 added the Coral skin and the Starfish hat (the coral reef's coin sink), batch 38 the Lunar skin and the Antennae (the Moon's),
        // batch 39 the Brass skin and the Wind-up Key (the Clockwork Tower's).
        assertEquals(9, Cosmetics.SKINS.size)
        assertEquals("no hat plus eight", 9, Cosmetics.HATS.size)
        assertEquals("classic", Cosmetics.DEFAULT_SKIN.id)
        assertEquals("none", Cosmetics.NO_HAT.id)
        assertEquals(0, Cosmetics.DEFAULT_SKIN.price)
        assertEquals(0, Cosmetics.NO_HAT.price)
        for (list in listOf(Cosmetics.SKINS.map { it.price }, Cosmetics.HATS.map { it.price })) {
            assertEquals("only the first is free: $list", 1, list.count { it == 0 })
            assertEquals("in price order: $list", list.sorted(), list)
            assertTrue("100 to 1500: $list", list.drop(1).all { it in 100..1500 })
        }
        assertTrue("the dearest hat costs less than the dearest skin", Cosmetics.HATS.maxOf { it.price } < Cosmetics.SKINS.maxOf { it.price })
        assertEquals("ids are unique", Cosmetics.SKINS.size + Cosmetics.HATS.size, (Cosmetics.SKINS.map { it.id } + Cosmetics.HATS.map { it.id }).toSet().size)
    }

    @Test
    fun `every skin and hat builds every frame body and feet unchanged widened evenly if at all`() {
        for (skin in Cosmetics.SKINS) for (hat in Cosmetics.ALL_HATS) for ((name, rows) in frames) {
            val dressed = ByrdmanSprites.dress(rows, hat)
            val what = "${skin.id}/${hat.id}/$name"
            val side = ByrdmanSprites.sidePad(rows, hat)
            assertTrue("$what: widened by $side each side", dressed.all { it.length == 16 + 2 * side })
            assertTrue("$what: never shorter", dressed.size >= rows.size)
            // Only blank rows on top and blank columns at the sides: below the hat, the same frame.
            val band = ByrdmanSprites.hatSpot(rows).first
            val edge = ".".repeat(side)
            assertEquals("$what: below the hat nothing changed", rows.drop(band + 1).map { edge + it + edge }, dressed.takeLast(rows.size - band - 1))
            val px = ByrdmanSprites.pixels(dressed, ByrdmanSprites.palette(skin, hat))
            assertEquals(what, dressed[0].length * dressed.size, px.size)
            if (!hat.none) assertTrue("$what: no blank rows on top", dressed.first().any { it != '.' })
        }
    }

    @Test
    fun `skins change the bird's colours keep the eyes`() {
        val classic = ByrdmanSprites.pixels(frames.getValue("run1"))
        for (skin in Cosmetics.SKINS.drop(1)) {
            val px = ByrdmanSprites.pixels(frames.getValue("run1"), ByrdmanSprites.palette(skin, Cosmetics.NO_HAT))
            assertNotEquals("${skin.id} looks different", classic.toList(), px.toList())
            assertTrue("${skin.id} changes the body", 'Y' in skin.colors)
            assertEquals("${skin.id} keeps the white of the eyes", ByrdmanSprites.PALETTE['W'], ByrdmanSprites.palette(skin, Cosmetics.NO_HAT)['W'])
        }
    }

    @Test
    fun `every hat sits on the head in every frame`() {
        for (hat in Cosmetics.ALL_HATS.filter { !it.none }) {
            assertTrue("${hat.id}: rows the same width", hat.rows.all { it.length == hat.width })
            assertTrue("${hat.id}: fits a frame", hat.width <= 16)
            assertTrue("${hat.id}: colours are digits or outline", hat.rows.all { r -> r.all { it == '.' || it == 'K' || it in hat.colors } })
            for ((name, rows) in frames) {
                val what = "${hat.id}/$name"
                val dressed = ByrdmanSprites.dress(rows, hat)
                // Worked out here from the frame, not from dress(): the head's top row and its
                // middle, and the eyes.
                val headTop = rows.indexOfFirst { r -> r.any { it != '.' } }
                val centre = (rows[headTop].indexOfFirst { it != '.' } + rows[headTop].indexOfLast { it != '.' }) / 2
                val eyes = rows.indexOfFirst { 'W' in it }
                val band = eyes - 1
                assertEquals("$what: hatSpot", band to centre, ByrdmanSprites.hatSpot(rows))
                // Where the original frame's (0, 0) landed in the dressed one.
                val dy = dressed.size - rows.size
                val dx = (dressed[0].length - rows[0].length) / 2
                assertEquals("$what: widened evenly", rows[0].length + 2 * dx, dressed[0].length)
                // Every pixel of the hat exactly where it belongs: its bottom row on the row above the
                // eyes, its column CENTER over the middle of the head. No tolerance.
                val top = band - (hat.rows.size - 1)
                for ((i, hatRow) in hat.rows.withIndex()) for ((j, ch) in hatRow.withIndex()) {
                    if (ch == '.') continue
                    val y = top + i + dy
                    val x = centre - Cosmetics.CENTER + j + dx
                    assertTrue("$what: hat pixel ($j,$i) in the frame", y >= 0 && x >= 0 && x < dressed[0].length)
                    assertEquals("$what: hat pixel ($j,$i) at ($x,$y)", ch, dressed[y][x])
                }
                // Everything that isn't hat is the bird as it was (shifted by the padding).
                for (y in dressed.indices) for (x in dressed[0].indices) {
                    val i = y - dy - top
                    val j = x - dx - centre + Cosmetics.CENTER
                    if (i in hat.rows.indices && j in 0 until hat.width && hat.rows[i][j] != '.') continue
                    val oy = y - dy
                    val ox = x - dx
                    val was = if (oy in rows.indices && ox in rows[0].indices) rows[oy][ox] else '.'
                    assertEquals("$what: not hat at ($x,$y)", was, dressed[y][x])
                }
                // The hat stands on the head: head under the middle of its band, and it reaches
                // above the head's top row. The eyes still show.
                for (x in (centre - 2)..(centre + 2)) assertTrue("$what: head under column $x", rows[band + 1][x] != '.')
                assertTrue("$what: hat on top", top < headTop)
                assertTrue("$what: eyes visible", 'W' in dressed[eyes + dy])
            }
        }
    }

    @Test
    fun `no hat changes nothing`() {
        for ((_, rows) in frames) assertEquals(rows, ByrdmanSprites.dress(rows, Cosmetics.NO_HAT))
    }

    /** WCAG relative luminance of an ARGB colour. */
    private fun luminance(c: Int): Double {
        fun ch(v: Int): Double = (v / 255.0).let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch(c shr 16 and 0xFF) + 0.7152 * ch(c shr 8 and 0xFF) + 0.0722 * ch(c and 0xFF)
    }

    private fun contrast(a: Int, b: Int): Double {
        val (hi, lo) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test
    fun `every Supporter Pack skin stands out at least 3 to 1 on the shop's cards and the Support screen`() {
        // The shop card, the picked shop card, and Support Byrdman's darkened background.
        val backgrounds = listOf(0x3E2731, 0x78483C, 0x181425)
        for (skin in Cosmetics.SUPPORTER_SKINS) {
            val palette = ByrdmanSprites.palette(skin, Cosmetics.NO_HAT)
            for (bg in backgrounds) {
                // The silhouette shows if the body or its outline does.
                val best = maxOf(contrast(palette.getValue('Y'), bg), contrast(palette.getValue('K'), bg))
                assertTrue("${skin.id} on #%06X: %.2f:1".format(bg, best), best >= 3.0)
            }
        }
    }

    @Test
    fun `the Supporter Pack's skins and hats - two of each never for coins every frame builds the skins recolour the bird`() {
        assertEquals(2, Cosmetics.SUPPORTER_SKINS.size)
        assertEquals(2, Cosmetics.SUPPORTER_HATS.size)
        assertTrue((Cosmetics.SUPPORTER_SKINS.map { it.supporter } + Cosmetics.SUPPORTER_HATS.map { it.supporter }).all { it })
        assertTrue("not for coins", (Cosmetics.SUPPORTER_SKINS.map { it.price } + Cosmetics.SUPPORTER_HATS.map { it.price }).all { it == 0 })
        assertTrue("the coin shop's lists don't hold them", Cosmetics.SKINS.none { it.supporter } && Cosmetics.HATS.none { it.supporter })
        for (hat in Cosmetics.SUPPORTER_HATS) assertTrue("${hat.id} is among every hat", hat in Cosmetics.ALL_HATS)
        val classic = ByrdmanSprites.pixels(frames.getValue("run1"))
        for (skin in Cosmetics.SUPPORTER_SKINS) {
            assertEquals(skin, Cosmetics.skin(skin.id))
            val px = ByrdmanSprites.pixels(frames.getValue("run1"), ByrdmanSprites.palette(skin, Cosmetics.NO_HAT))
            assertNotEquals("${skin.id} looks different", classic.toList(), px.toList())
            assertEquals("${skin.id} keeps the white of the eyes", ByrdmanSprites.PALETTE['W'], ByrdmanSprites.palette(skin, Cosmetics.NO_HAT)['W'])
            for (hat in Cosmetics.ALL_HATS) for ((_, rows) in frames) {
                val dressed = ByrdmanSprites.dress(rows, hat)
                assertEquals(dressed[0].length * dressed.size, ByrdmanSprites.pixels(dressed, ByrdmanSprites.palette(skin, hat)).size)
            }
        }
    }

    @Test
    fun `the Gold Byrdman's body is a gold you can tell from the classic yellow`() {
        // #173: it was #FFD23F against the classic #FFD541, the same yellow to the eye.
        fun dist(a: Int, b: Int): Double {
            val dr = (a shr 16 and 255) - (b shr 16 and 255)
            val dg = (a shr 8 and 255) - (b shr 8 and 255)
            val db = (a and 255) - (b and 255)
            return sqrt((dr * dr + dg * dg + db * db).toDouble())
        }
        val classic = ByrdmanSprites.PALETTE.getValue('Y')
        val gold = Cosmetics.GOLD_BYRDMAN.colors.getValue('Y')
        assertTrue("gold %06x vs classic %06x: %.0f apart".format(gold and 0xFFFFFF, classic and 0xFFFFFF, dist(gold, classic)), dist(gold, classic) >= 60.0)
        // Its shade too, and it stays apart from the coin shop's Sunbeam and Brass.
        assertTrue(dist(Cosmetics.GOLD_BYRDMAN.colors.getValue('y'), ByrdmanSprites.PALETTE.getValue('y')) >= 40.0)
        for (id in listOf("golden", "brass")) {
            val other = Cosmetics.SKINS.first { it.id == id }.colors.getValue('Y')
            assertTrue("gold vs ", dist(gold, other) >= 40.0)
        }
    }
}
