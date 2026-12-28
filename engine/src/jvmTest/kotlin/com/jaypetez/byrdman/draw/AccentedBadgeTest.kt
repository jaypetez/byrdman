package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.text.PseudoLocale
import com.jaypetez.byrdman.ui.Button
import com.jaypetez.byrdman.ui.GoalsLayout
import com.jaypetez.byrdman.ui.TextMeasure
import com.jaypetez.byrdman.ui.TextSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * #169: a badge card's lines in a language with accented capitals (en-XA's `É`, `Ñ`, `Ó` reach three font
 * pixels above a capital, `Ç` a descender below) stack clear of each other and stay on the card. They were
 * stacked a capital and a descender apart, as English is, and a two-line name ran into itself at 854 x 480.
 */
class AccentedBadgeTest {
    private val boldPaint = Paint().apply { isFakeBoldText = true }
    private val regularPaint = Paint()
    private val bold = TextMeasure { s, size -> boldPaint.textSize = size; boldPaint.measureText(s) }
    private val light = TextMeasure { s, size -> regularPaint.textSize = size; regularPaint.measureText(s) }

    /** [s]'s ink with its rim, centred on [x] at baseline [y], as the canvas logs it: left, top, right, bottom. */
    private fun ink(s: String, x: Float, y: Float, size: Float, isBold: Boolean): FloatArray? {
        val p = Paint().apply {
            isFakeBoldText = isBold
            textSize = size
            style = Paint.Style.STROKE
            textAlign = Paint.Align.CENTER
        }
        val out = FloatArray(4)
        return if (PixelFont.box(s.toCharArray(), 0, s.length, x, y, p, out)) out else null
    }

    private fun overlap(a: FloatArray, b: FloatArray) =
        minOf(a[2], b[2]) > maxOf(a[0], b[0]) && minOf(a[3], b[3]) > maxOf(a[1], b[1])

    @Test
    fun aBadgeCardsAccentedLinesStackClearOfEachOtherAndStayOnTheCard() {
        val bad = ArrayList<String>()
        var cards = 0
        for ((w, h) in listOf(854 to 444, 854 to 456, 854 to 480, 960 to 720, 1920 to 1080, 2560 to 1600)) for (t in TextSize.entries) {
            val u = h / 100f
            val cell = GoalsLayout.cells("achievements", w.toFloat(), h.toFloat()).first()
            val card = Button("badge", 0f, 0f, cell.right - cell.left, cell.bottom - cell.top, enabled = false)
            for ((name, text) in BADGES) {
                val b = GoalsLayout.badgeCard(card, u, t.scale, name, text, null, "+100", bold, light)
                val cx = card.right / 2
                val lines = b.nameLines.indices.map { b.nameLines[it] to ink(b.nameLines[it], cx, b.nameBaseline + b.nameDrops[it], b.nameSize, b.nameBold) } +
                    b.lines.indices.map { b.lines[it] to ink(b.lines[it], cx, b.baseline + b.drops[it], b.size, b.bold) } +
                    listOf(b.reward to ink(b.reward, b.rewardX, b.rewardBaseline, b.rewardSize, true))
                val where = "${w}x$h ${t.name} '$name'"
                for ((s, box) in lines) {
                    if (box == null) continue
                    if (box[1] < card.top || box[3] > card.bottom) bad += "$where: '$s' leaves the card (${box[1]} to ${box[3]} of ${card.bottom})"
                }
                for (i in lines.indices) for (j in i + 1 until lines.size) {
                    val a = lines[i].second ?: continue
                    val c = lines[j].second ?: continue
                    if (overlap(a, c)) bad += "$where: '${lines[i].first}' overlaps '${lines[j].first}'"
                }
                cards++
            }
        }
        assertEquals(6 * TextSize.entries.size * BADGES.size, cards)
        assertTrue(bad.isEmpty(), "${bad.size} problems:\n" + bad.take(20).joinToString("\n"))
    }

    /**
     * The locked tag of a badge in a world that needs Full Flight, in en-XA (`[LÖÇKÉD ÓÑÉ]`: `É` over a capital,
     * `Ç` under the line): its strip is as tall as its ink, so the words stay inside it and clear of the name,
     * the description and the reward; where the words don't fit, the strip holds its lock alone (#169 review).
     */
    @Test
    fun anAccentedLockedTagStaysInsideItsStrip() {
        val tag = assertNotNull(PseudoLocale.lookup("full_flight_badge_tag"))
        val bad = ArrayList<String>()
        var words = 0
        for ((w, h) in listOf(854 to 444, 854 to 456, 854 to 480, 960 to 720, 1024 to 600, 1280 to 800, 1920 to 1080, 2560 to 1600)) for (t in TextSize.entries) {
            val u = h / 100f
            val cell = GoalsLayout.cells("achievements", w.toFloat(), h.toFloat()).first()
            val card = Button("badge", 0f, 0f, cell.right - cell.left, cell.bottom - cell.top, enabled = false)
            for ((name, text) in BADGES) {
                val b = GoalsLayout.badgeCard(card, u, t.scale, name, text, tag, "+100", bold, light)
                val strip = assertNotNull(b.tag, "a strip")
                val cx = card.right / 2
                val where = "${w}x$h ${t.name} '$name'"
                val lines = b.nameLines.indices.map { b.nameLines[it] to ink(b.nameLines[it], cx, b.nameBaseline + b.nameDrops[it], b.nameSize, b.nameBold) } +
                    b.lines.indices.map { b.lines[it] to ink(b.lines[it], cx, b.baseline + b.drops[it], b.size, b.bold) } +
                    listOf(b.reward to ink(b.reward, b.rewardX, b.rewardBaseline, b.rewardSize, true))
                val stripBox = floatArrayOf(strip.left, strip.top, strip.right, strip.bottom)
                for ((s, box) in lines) {
                    if (box == null) continue
                    if (box[1] < card.top || box[3] > card.bottom) bad += "$where: '$s' leaves the card"
                    if (overlap(box, stripBox)) bad += "$where: '$s' runs into the tag's strip"
                }
                if (strip.top < card.top || strip.bottom > card.bottom) bad += "$where: the strip leaves the card"
                if (!b.tagWords) continue
                // As drawBadge: the lock, its gap, then the words, the three centred in the strip; no rim.
                val lock = (strip.bottom - strip.top) * GoalsLayout.TAG_LOCK
                val room = strip.right - strip.left - lock - GoalsLayout.TAG_LOCK_GAP * u - 2 * GoalsLayout.TAG_SIDE * u
                boldPaint.textSize = b.tagSize
                val wide = boldPaint.measureText(tag)
                if (wide > room + 0.5f) bad += "$where: the tag's words, $wide px, in $room"
                val left = (strip.left + strip.right) / 2 - (lock + GoalsLayout.TAG_LOCK_GAP * u + minOf(wide, room)) / 2 + lock + GoalsLayout.TAG_LOCK_GAP * u
                val p = Paint().apply { isFakeBoldText = true; textSize = b.tagSize; textAlign = Paint.Align.LEFT }
                val box = FloatArray(4)
                if (PixelFont.box(tag.toCharArray(), 0, tag.length, left, b.tagBaseline, p, box)) {
                    if (box[1] < strip.top || box[3] > strip.bottom) bad += "$where: the tag's ink ${box[1]} to ${box[3]} leaves its strip ${strip.top} to ${strip.bottom}"
                    words++
                }
            }
        }
        assertTrue(words > 0, "no tag drew its words")
        assertTrue(bad.isEmpty(), "${bad.size} problems:\n" + bad.take(20).joinToString("\n"))
    }

    private companion object {
        /** Badges as en-XA says them (`PseudoLocale`): names in capitals, as the card draws them. */
        val BADGES = listOf(
            "[ÜÑTÓÚÇHÁBLÉ ÓÑÉ]" to "[Fíñísh á bóss stágé wíthóút dámágé, ñó ássísts óñé twó thréé fóúr fívé]",
            "[BÓÚÑÇÝ ÓÑÉ]" to "[Júmp 500 tímés óñé twó]",
            "[STÁR ÇÓLLÉÇTÓR ÓÑÉ TWÓ]" to "[Éárñ 30 stárs óñé twó]",
            "[ÎRÓÑ WÍLL ÓÑÉ]" to "[Çléár áñý stágé íñ Îróñ, ñó ássísts óñé twó thréé]",
        )
    }
}
