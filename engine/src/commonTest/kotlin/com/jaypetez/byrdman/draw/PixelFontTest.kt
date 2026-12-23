package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.billing.PriceText
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import com.jaypetez.byrdman.ui.TextFit
import kotlin.test.Test

/** The pixel font (#31): its glyphs, sizes in whole-pixel steps, what it covers, and text as sprites. */
class PixelFontTest {
    @Test
    fun theFontHasTheGlyphsTheGameNeeds() {
        for (f in listOf(PixelFont.REGULAR, PixelFont.BOLD)) {
            for (c in 0x20..0x7E) assertTrue("U+${c.toString(16)}", f.has(c))
            for (ch in "$€£¥×•…–©é ") assertTrue("$ch", f.has(ch.code))
            // The arrow is ours, drawn as a glyph of the atlas.
            assertTrue("arrow", f.has(PixelFont.ARROW.code))
        }
        // Real bold: a heavier I, not the Regular one stroked.
        assertEquals(1, PixelFont.REGULAR.inkWidth('I'.code))
        assertEquals(2, PixelFont.BOLD.inkWidth('I'.code))
        // Kids' legibility: O and 0 differ, and so do I, l and 1.
        for (f in listOf(PixelFont.REGULAR, PixelFont.BOLD)) {
            assertFalse("O/0", same(f, 'O', '0'))
            assertFalse("I/l", same(f, 'I', 'l'))
            assertFalse("l/1", same(f, 'l', '1'))
        }
    }

    private fun same(f: PixelFont.Face, a: Char, b: Char): Boolean {
        if (f.inkWidth(a.code) != f.inkWidth(b.code) || f.inkHeight(a.code) != f.inkHeight(b.code)) return false
        for (y in 0 until f.inkHeight(a.code)) for (x in 0 until f.inkWidth(a.code)) if (f.pixel(a.code, x, y) != f.pixel(b.code, x, y)) return false
        return true
    }

    @Test
    fun sizesAreWholePixelSteps() {
        assertEquals(1, PixelFont.scaleOf(1f))
        assertEquals(1, PixelFont.scaleOf(12.5f))
        assertEquals(3, PixelFont.scaleOf(32.4f))
        assertEquals(4, PixelFont.scaleOf(45f))
        assertEquals(8, PixelFont.scaleOf(100f))
        // The floor rounds up (never drawn under it), the ceiling down.
        assertEquals(37.5f, PixelFont.atLeast(32.4f), 0f)
        assertEquals(37.5f, PixelFont.atLeast(37.5f), 0f)
        assertEquals(25f, PixelFont.atMost(37f), 0f)
        // Width is the advances times the scale, exactly.
        val p = Paint().apply { isFakeBoldText = true; textSize = PixelFont.sizeOf(3) }
        assertEquals(3f * PixelFont.advance(PixelFont.BOLD, "PLAY", 0, 4), p.measureText("PLAY"), 0f)
    }

    @Test
    fun shrinkingStepsDownWholeScalesUntilItFits() {
        val p = Paint().apply { isFakeBoldText = true }
        val line = "SKIP TUTORIAL"
        for (room in listOf(60f, 150f, 333f, 700f)) {
            p.textSize = 100f
            val fitted = PixelFont.fit(100f, p.measureText(line), room)
            p.textSize = fitted
            assertTrue("room $room", p.measureText(line) <= room || fitted == PixelFont.sizeOf(1))
            assertEquals(fitted, PixelFont.sizeOf(PixelFont.scaleOf(fitted)), 0f)
        }
        // TextFit with the real measure: fits, and at the floor (rounded up to a step) or more.
        val u = 10.8f
        val measure = com.jaypetez.byrdman.ui.TextMeasure { s, size -> p.textSize = size; p.measureText(s) }
        for (room in listOf(200f, 400f, 900f)) {
            val fit = TextFit.fit("Buying Full Flight costs real money.", 6f * u, room, TextFit.MIN_UNITS * u, measure)
            assertTrue("$room ${fit.size}", fit.size >= TextFit.MIN_UNITS * u)
            assertTrue("$room", measure(fit.first, fit.size) <= room * 1.001f)
        }
    }

    @Test
    fun charactersMapToGlyphsOrStandIns() {
        assertEquals(' '.code, PixelFont.map(' '))
        assertEquals(' '.code, PixelFont.map(' '))
        assertEquals(-1, PixelFont.map('‏'))
        assertEquals('-'.code, PixelFont.map('−'))
        assertEquals(PixelFont.FALLBACK.code, PixelFont.map('Ж'))
        assertTrue(PixelFont.covers("Score 12 • ×2 … –  $4.99 → ©"))
        assertFalse(PixelFont.covers("₹420"))
    }

    @Test
    fun pricesTheFontLacksAreWrittenWithTheirCode() {
        assertEquals("$4.99", PriceText.forFont("$4.99", "USD", 4_990_000))
        assertEquals("4,99 €", PriceText.forFont("4,99 €", "EUR", 4_990_000))
        assertEquals("£3.99", PriceText.forFont("£3.99", "GBP", 3_990_000))
        assertEquals("¥700", PriceText.forFont("¥700", "JPY", 700_000_000))
        assertEquals("4,99\u202FPLN", PriceText.forFont("4,99\u202Fzł", "PLN", 4_990_000))
        assertEquals("INR 420.00", PriceText.forFont("₹420.00", "INR", 420_000_000))
        assertEquals("KRW 5,900", PriceText.forFont("₩5,900", "KRW", 5_900_000_000))
        assertEquals("R$ 24,99", PriceText.forFont("R$ 24,99", "BRL", 24_990_000))
        // Another script's digits: the code and the amount, in ASCII.
        assertEquals("SAR 18.99", PriceText.forFont("‏١٨٫٩٩ ر.س.‏", "SAR", 18_990_000))
        assertEquals("199 UAH", PriceText.forFont("199 ₴", "UAH", 199_000_000))
        assertEquals(null, PriceText.forFont(null, "USD", 0))
        for (p in listOf("₹420.00", "4,99 zł", "١٨٫٩٩ ر.س.", "₩5,900", "₫25.000", "₺34,99", "₱249.00", "₪18.90", "฿99.00"))
            assertTrue(p, PixelFont.covers(PriceText.forFont(p, "XYZ", 1_000_000)!!))
    }

    @Test
    fun pricesWithNoCodeOrAmountAreWrittenWithASCIIDigitsAndTheSignsCode() {
        // #90: StoreKit's displayPrice reaches the shared path as text alone (no code, no amount).
        assertEquals("$4.99", PriceText.forFont("$4.99", null))
        assertEquals("4,99 €", PriceText.forFont("4,99 €", null))
        assertEquals("INR 499.00", PriceText.forFont("₹499.00", null))
        assertEquals("KRW 5,900", PriceText.forFont("₩5,900", null))
        assertEquals("4,99 PLN", PriceText.forFont("4,99 zł", null))
        // Arabic-Indic digits, with the Arabic decimal separator, and with and without bidi marks.
        assertEquals("18.99 SAR", PriceText.forFont("١٨٫٩٩ ر.س.", null))
        assertEquals("‏18.99 SAR", PriceText.forFont("‏١٨٫٩٩ ر.س.‏", null))
        assertEquals("1,234.50 AED", PriceText.forFont("١٬٢٣٤٫٥٠ د.إ.", null))
        // Eastern Arabic (Persian) and Devanagari digits.
        assertEquals("499", PriceText.forFont("۴۹۹", null))
        assertEquals("INR 499.00", PriceText.forFont("₹४९९.००", null))
        // An unknown sign is dropped; the amount stays.
        assertEquals("249.00", PriceText.forFont("₨249.00", null))
        // A code given still wins over the sign's own.
        assertEquals("XYZ 499.00", PriceText.forFont("₹499.00", "XYZ"))
    }

    @Test
    fun japansFullWidthYenIsTheYenSign() {
        // CLDR ja-JP writes the yen as U+FFE5 (full-width), which the font lacks; it is the same sign as U+00A5.
        assertEquals("¥500", PriceText.forFont("￥500", null))
        assertEquals("¥500", PriceText.forFont("￥500", "JPY", 500_000_000))
    }

    @Test
    fun everyArabicSignIsKeyedInCldrOrder() {
        // CLDR ar-IQ (JDK 21): amount, no-break space, then U+062F . U+0639 . U+200F (dal, then ayn).
        assertEquals("5,000.000\u00A0IQD", PriceText.forFont("‏٥٬٠٠٠٫٠٠٠ د.ع.‏", null).orEmpty().trimStart('‏'))
        assertEquals("IQD 5000", PriceText.forFont("د.ع.‏ 5000", null))
    }

    @Test
    fun forFontTwiceIsForFontOnce() {
        // #90: Play's price is made drawable in PlayStore and again in OneTimeProduct.loadPrice; the second pass must change nothing.
        val play = listOf(
            Triple("$4.99", "USD", 4_990_000L), Triple("4,99 €", "EUR", 4_990_000L), Triple("4,99 zł", "PLN", 4_990_000L),
            Triple("₹420.00", "INR", 420_000_000L), Triple("₩5,900", "KRW", 5_900_000_000L), Triple("R$ 24,99", "BRL", 24_990_000L),
            Triple("‏١٨٫٩٩ ر.س.‏", "SAR", 18_990_000L), Triple("199 ₴", "UAH", 199_000_000L), Triple("₨249.00", "PKR", 249_000_000L),
        )
        for ((text, code, micros) in play) {
            val once = PriceText.forFont(text, code, micros)
            assertEquals(text, once, PriceText.forFont(once, null))
            assertEquals(text, once, PriceText.forFont(once, code, micros))
        }
        for (p in listOf("₹499.00", "١٨٫٩٩ ر.س.", "۴۹۹ ریال", "₫25.000", "₨249.00", "Ж")) {
            val once = PriceText.forFont(p, null)
            if (once != null) assertTrue(p, PixelFont.covers(once))
            assertEquals(p, once, PriceText.forFont(once, null))
        }
    }

    @Test
    fun textIsGlyphSpritesNotText() {
        val c = Canvas()
        c.begin(200, 100)
        val p = Paint().apply { isFakeBoldText = true; textSize = PixelFont.sizeOf(2); color = Color.RED }
        c.drawText("Hi!", 10f, 50f, p)
        val l = c.list
        assertEquals(3, l.opCount)
        for (k in 0 until l.opCount) assertEquals(DrawList.BITMAP, l.ops[k])
        // From the atlas, a mask, in the paint's colour, without smoothing.
        val atlas = l.refs[l.ints[0]] as Bitmap
        assertTrue(atlas.isMask && atlas === PixelFont.atlas)
        val row = l.ints[6]
        assertEquals(Color.RED, l.paintInts[row * DrawList.PI_STRIDE + DrawList.PI_COLOR])
        assertEquals(1, (l.paintInts[row * DrawList.PI_STRIDE + DrawList.PI_TRI_FLAGS] shr Paint.FILTER_SHIFT) and 3)
        // Each sprite is its glyph's box times the whole scale: 'H' is 6 x 9 font pixels in Bold.
        assertEquals(12f, l.floats[2] - l.floats[0], 0f)
        assertEquals(18f, l.floats[3] - l.floats[1], 0f)
        // Centred text is centred on its measured width; a rim is the glyph a pixel bigger all round.
        c.begin(200, 100)
        p.textAlign = Paint.Align.CENTER
        p.style = Paint.Style.STROKE
        c.drawText("H", 100f, 50f, p)
        assertEquals(16f, l.floats[2] - l.floats[0], 0f)
        assertEquals(100f - p.measureText("H") / 2 + (PixelFont.BOLD.inkLeft('H'.code) - 1) * 2, l.floats[0], 0f)
    }

    /** #169: how far a line's ink reaches past the baseline, so a layout can keep an accent or a cedilla clear of the next line. */
    @Test
    fun inkAboveAndBelowFollowTheLettersDrawn() {
        val f = PixelFont.BOLD
        assertEquals(PixelFont.CAP, PixelFont.above(f, "CAP 100"))
        assertEquals(0, PixelFont.below(f, "CAP 100"))
        assertEquals(12, PixelFont.above(f, "[ÇÁP"))
        assertEquals(13, PixelFont.above(f, "Å"))
        assertEquals(3, PixelFont.below(f, "[ÇÁP"))
        assertEquals(0, PixelFont.above(f, "   "))
        assertEquals(0, PixelFont.below(f, ""))
    }

    /** #169: a line as the Goals layouts stack it: never shorter than a capital and a descender, so English lays out as before. */
    @Test
    fun aLinesHeightIsAtLeastACapitalAndADescender() {
        val f = PixelFont.BOLD
        assertEquals(PixelFont.CAP, PixelFont.lineAbove(f, "Coins collected"))
        assertEquals(PixelFont.DESCENT, PixelFont.lineBelow(f, "Coins collected"))
        assertEquals(PixelFont.lineHeight(25f), PixelFont.lineHeight(f, "Coins collected", 25f))
        assertEquals(PixelFont.CAP, PixelFont.lineAbove(f, ""))
        assertEquals(12, PixelFont.lineAbove(f, "[ÇÁP"))
        assertEquals(((12 + 1 + 3 + 1) * 2).toFloat(), PixelFont.lineHeight(f, "[ÇÁP", 25f))
    }
}
