package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * Issue #289: the tag on a locked stage card ("ASK A GROWN-UP" since #32, "FULL FLIGHT" before).
 * On a phone its words were too big for the tag: they didn't fit at the smallest text size, so
 * they wrapped onto two lines about the old baseline, one above the tag and one below it. Here
 * every card the stage grid makes, on every screen shape and TEXT SIZE, must keep its words inside
 * its tag, at the floor size or more, with a lock always shown.
 */
class LockedTagTest {
    /** The menus' paint: the pixel font's Bold (#31), measured as it draws. */
    private val paint = com.jaypetez.byrdman.draw.Paint().apply { isFakeBoldText = true }
    private val measure: TextMeasure = TextMeasure { s, size -> paint.textSize = size; paint.measureText(s) }
    private val regular = com.jaypetez.byrdman.draw.Paint()
    private val light: TextMeasure = TextMeasure { s, size -> regular.textSize = size; regular.measureText(s) }

    /** The pixel font's advances already hold the rim (a glyph's box sits a pixel inside its advance). */
    private val bold = 0f

    /** How far a capital reaches above the baseline as drawn: its 9 font pixels and the rim's one, at the size's whole scale. */
    private fun capPx(size: Float) = (com.jaypetez.byrdman.draw.PixelFont.CAP + 1) * com.jaypetez.byrdman.draw.PixelFont.scaleOf(size).toFloat()
    /** How far the rim reaches under the baseline as drawn (capitals have no descent): one font pixel. */
    private fun descentPx(size: Float) = com.jaypetez.byrdman.draw.PixelFont.scaleOf(size).toFloat()

    @Test
    fun theRimFitsInsideTheAdvances() {
        // #31: inked() is the bare width, so every capital, digit and hyphen keeps a pixel each side for the rim.
        val f = com.jaypetez.byrdman.draw.PixelFont.BOLD
        for (ch in ('A'..'Z') + ('0'..'9') + '-') {
            val i = ch.code
            assertTrue("$ch", f.inkLeft(i) >= 1 && f.inkLeft(i) + f.inkWidth(i) + 1 <= f.advanceOf(i))
        }
        assertEquals(10f, TextFit.inked(10f, 40f), 0f)
    }

    /** 16:9, 20:9 phones, 16:10, 3:2 and the narrowest screen the menus are made for, 4:3. */
    private val screens = listOf(1920f to 1080f, 2400f to 1080f, 2560f to 1600f, 2160f to 1440f, 1440f to 1080f)

    /** World 3's locked cards: Worlds 1 and 2 cleared, no Full Flight, PLAY. */
    private fun lockedCards(w: Float, h: Float): List<Button> {
        val m = Menu(Content.default, Progress(), Settings(tutorialDone = true))
        for (s in Content.default.stages.filter { Progress.worldOf(it.id) <= 2 }) m.progress.record(StageResult(s.id, 100, 0, 3, 3, 0, 0, 0))
        m.setFullFlight(false)
        m.press("play")
        return m.buttons(w, h).filter { it.id.startsWith("stage:") && it.fullFlight }
    }

    @Test
    fun theSmallestCardIsTheNarrowScreens() {
        // The 4:3 screen's cards are narrower than 20 units: the case the phone's tag already failed in.
        val narrow = lockedCards(1440f, 1080f)
        assertTrue("World 3 has locked cards", narrow.isNotEmpty())
        val width = narrow.minOf { it.right - it.left } / 10.8f
        assertTrue("4:3 card is $width units", width < 20f)
    }

    @Test
    fun theWordsFitInsideTheTag_onEveryCardAndTextSize_289() {
        val bad = ArrayList<String>()
        var checked = 0
        for ((w, h) in screens) {
            val u = h / 100f
            val cards = lockedCards(w, h)
            assertTrue("${w}x$h: locked cards", cards.isNotEmpty())
            for (card in cards) for (t in TextSize.entries) for (stars in listOf(false, true)) {
                val l = LockedTag.layout(card, u, t.scale, measure, stars, light)
                val where = "${w.toInt()}x${h.toInt()} ${card.id} ${t.name}${if (stars) " stars" else ""} (card ${(card.right - card.left) / u}u)"
                val tag = l.tag
                if (tag.left < card.left || tag.right > card.right || tag.bottom > card.bottom || tag.top < card.top) bad += "$where: tag outside the card"
                if (l.size < TextFit.MIN_UNITS * u - 0.01f) bad += "$where: words at ${l.size / u}u, under the floor"
                if (l.lines.joinToString(" ") != FullFlightRules.TAG) bad += "$where: says ${l.lines}"
                for ((i, line) in l.lines.withIndex()) {
                    val wide = (if (l.bold) measure else light)(line, l.size) + bold * l.size
                    val x0 = l.textX - wide / 2
                    val x1 = l.textX + wide / 2
                    val y = l.baselines[i]
                    if (wide > l.room) bad += "$where: '$line' $wide wide in ${l.room}"
                    if (x0 < tag.left || x1 > tag.right) bad += "$where: '$line' runs past the tag's side"
                    if (y - capPx(l.size) < tag.top) bad += "$where: '$line' pokes above the tag (${(tag.top - (y - capPx(l.size))) / u}u)"
                    if (y + descentPx(l.size) > tag.bottom) bad += "$where: '$line' hangs below the tag (${(y + descentPx(l.size) - tag.bottom) / u}u)"
                    // The small lock sits beside the first line: a line at its height must clear it.
                    val besideLock = y - capPx(l.size) < l.lockTop + l.lock && y + descentPx(l.size) > l.lockTop
                    if (l.lock > 0f && besideLock && x0 < l.lockLeft + l.lock) bad += "$where: '$line' runs into the tag's lock"
                }
                // Top to bottom: the stage number, the big lock (or the stars), the tag.
                if (l.numberBaseline < card.top + LockedTag.NUMBER_MIN_BASELINE * u - 0.01f) bad += "$where: the number is pushed up to ${(l.numberBaseline - card.top) / u}u"
                if (l.markTop < l.numberBaseline + 0.3f * u) bad += "$where: the big lock or stars run into the number"
                if (l.mark > 0f && l.markTop + l.mark > tag.top) bad += "$where: the big lock or stars run into the tag"
                if (tag.top < l.numberBaseline + LockedTag.GAP * u) bad += "$where: the tag runs up into the stage number"
                // The small lock stays inside the tag.
                if (l.lock > 0f && (l.lockLeft < tag.left || l.lockTop < tag.top || l.lockTop + l.lock > tag.bottom)) bad += "$where: the tag's lock pokes out of it"
                // Every locked card shows a lock: the big one, or the tag's own (review of #294).
                val bigLockShown = l.bigLock && !stars && l.mark >= TextFit.MIN_UNITS * u
                if (!bigLockShown && l.lock < 2.5f * u) bad += "$where: no lock shown (big ${l.bigLock}, mark ${l.mark / u}u, tag lock ${l.lock / u}u)"
                // Earned stars keep a readable size (review of #294: 4:3 left them under 2 units).
                if (stars && l.mark < LockedTag.STAR_MIN * u - 0.01f) bad += "$where: stars only ${l.mark / u}u"
                // A phone (16:9 or wider) at the normal size: the words under the big lock (#32: two lines, ASK A over GROWN-UP).
                if (!stars && t == TextSize.NORMAL && w / h >= 16f / 9f - 0.01f && (!l.bigLock || l.mark < TextFit.MIN_UNITS * u)) bad += "$where: a phone's card has no big lock (${l.lines}, mark ${l.mark / u}u)"
                checked++
            }
        }
        assertTrue("${bad.size} problems:\n" + bad.distinct().take(30).joinToString("\n"), bad.isEmpty())
        assertTrue("cards checked: $checked", checked >= screens.size * 4 * TextSize.entries.size * 2)
    }

    /**
     * The other locked tags (#289 siblings): a badge's strip ([FullFlightRules.BADGE_TAG], "LOCKED"
     * since #32). Since #31 a badge is laid out as a stack ([GoalsLayout.badgeCard]) whose strip is sized
     * to its words: at every TEXT SIZE the words stay one line, inside the strip as drawn, never above or
     * under it. (It used to be checked against [GoalsLayout.badgeSlots]' fixed strip, which the renderer no
     * longer draws: a bigger TEXT SIZE's whole step outgrew that strip, not the one on screen.)
     */
    @Test
    fun theOtherFullFlightTagsStayOnOneLineInsideTheirStrips_289() {
        val bad = ArrayList<String>()
        var checked = 0
        for ((w, h) in screens) {
            val u = h / 100f
            for (t in TextSize.entries) {
                for (cell in GoalsLayout.cells("achievements", w, h)) {
                    val card = Button("badge", 0f, 0f, cell.right - cell.left, cell.bottom - cell.top, enabled = false)
                    val b = GoalsLayout.badgeCard(card, u, t.scale, "HIGH FLYER", "Clear every stage in a world without a fall.", FullFlightRules.BADGE_TAG, "+50", measure, light)
                    val where = "${w.toInt()}x${h.toInt()} badge ${cell.id} ${t.name}"
                    // drawBadge draws the card's own reward text (PR #93): it is the line asked for, unchanged.
                    if (b.reward != "+50") bad += "$where: reward drawn as '${b.reward}'"
                    val strip = b.tag ?: continue
                    // As drawBadge: the strip less its lock, the lock's gap and the sides.
                    val room = strip.right - strip.left - (strip.bottom - strip.top) * GoalsLayout.TAG_LOCK - GoalsLayout.TAG_LOCK_GAP * u - 2 * GoalsLayout.TAG_SIDE * u
                    if (measure(FullFlightRules.BADGE_TAG, b.tagSize) > room + 0.5f) bad += "$where: ${measure(FullFlightRules.BADGE_TAG, b.tagSize)} wide in $room"
                    if (b.tagBaseline - capPx(b.tagSize) < strip.top) bad += "$where: pokes above its strip"
                    if (b.tagBaseline + descentPx(b.tagSize) > strip.bottom) bad += "$where: hangs below its strip"
                    if (b.tagSize < TextFit.MIN_UNITS * u - 0.01f) bad += "$where: under the floor"
                    checked++
                }
            }
        }
        assertTrue("${bad.size} problems:\n" + bad.distinct().take(30).joinToString("\n"), bad.isEmpty())
        assertTrue("strips checked: $checked", checked > 0)
    }
}
