package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageResult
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
    /**
     * Widths per pixel of text size, a little over what the menu paint's measureText gives on the
     * device ("FULL" 2.28, "FLIGHT" 3.34, "FULL FLIGHT" 5.87), so the test errs towards "doesn't fit".
     * The letters of "ASK A GROWN-UP" (#32) are a little over Roboto Bold's advance widths
     * (A 0.67, S 0.62, K 0.64, R 0.64, O 0.70, W 0.89, N 0.71, - 0.35, P 0.63).
     */
    private val em = mapOf(
        'F' to 0.57f, 'U' to 0.65f, 'L' to 0.54f, ' ' to 0.25f, 'I' to 0.28f, 'G' to 0.70f, 'H' to 0.70f, 'T' to 0.60f,
        'A' to 0.70f, 'S' to 0.64f, 'K' to 0.68f, 'R' to 0.68f, 'O' to 0.74f, 'W' to 0.92f, 'N' to 0.72f, '-' to 0.40f, 'P' to 0.66f,
    )
    private val measure: (String, Float) -> Float = { s, size -> s.sumOf { (em[it] ?: 0.7f).toDouble() }.toFloat() * size }

    /** Fake bold draws each glyph's outline stroked by up to 1/24 of the size (Skia), past what measureText says. */
    private val bold = 1f / 24f

    /**
     * Caps' height and the room kept under the baseline, per pixel of size, from Roboto's own
     * metrics rather than LockedTag's: a capital is 1456/2048 = 0.711 tall, plus half the fake-bold
     * stroke (1/48); the room under it is the renderer's recorded-box 0.2.
     */
    private val cap = 1456f / 2048f + bold / 2
    private val descent = 0.2f

    @Test
    fun theFakeBoldAllowanceCoversSkiasStroke() {
        // Review of #294: the renderer's allowance must never drop under the stroke this test assumes.
        assertTrue("FAKE_BOLD_EM ${TextFit.FAKE_BOLD_EM} under $bold", TextFit.FAKE_BOLD_EM >= bold)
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
        assertTrue("4:3 card is $width units", width < 18f)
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
                val l = LockedTag.layout(card, u, t.scale, measure, stars)
                val where = "${w.toInt()}x${h.toInt()} ${card.id} ${t.name}${if (stars) " stars" else ""} (card ${(card.right - card.left) / u}u)"
                val tag = l.tag
                if (tag.left < card.left || tag.right > card.right || tag.bottom > card.bottom || tag.top < card.top) bad += "$where: tag outside the card"
                if (l.size < TextFit.MIN_UNITS * u - 0.01f) bad += "$where: words at ${l.size / u}u, under the floor"
                if (l.lines.joinToString(" ") != FullFlightRules.TAG) bad += "$where: says ${l.lines}"
                for ((i, line) in l.lines.withIndex()) {
                    val wide = measure(line, l.size) + bold * l.size
                    val x0 = l.textX - wide / 2
                    val x1 = l.textX + wide / 2
                    val y = l.baselines[i]
                    if (wide > l.room) bad += "$where: '$line' $wide wide in ${l.room}"
                    if (x0 < tag.left || x1 > tag.right) bad += "$where: '$line' runs past the tag's side"
                    if (y - cap * l.size < tag.top) bad += "$where: '$line' pokes above the tag (${(tag.top - (y - cap * l.size)) / u}u)"
                    if (y + descent * l.size > tag.bottom) bad += "$where: '$line' hangs below the tag (${(y + descent * l.size - tag.bottom) / u}u)"
                    // The small lock sits beside the first line: a line at its height must clear it.
                    val besideLock = y - cap * l.size < l.lockTop + l.lock && y + descent * l.size > l.lockTop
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
     * since #32). It goes through fitText, which wraps at the floor about the baseline: it must
     * never get there, and its one line must sit inside the strip. (The title's REMIX door shows
     * only its lock since #32: no words to fit.)
     */
    @Test
    fun theOtherFullFlightTagsStayOnOneLineInsideTheirStrips_289() {
        val inked: (String, Float) -> Float = { s, size -> measure(s, size) + bold * size }
        val bad = ArrayList<String>()
        for ((w, h) in screens) {
            val u = h / 100f
            fun check(what: String, strip: Button, room: Float, line: GoalsLayout.Line, scale: Float) {
                val asked = TextFit.scaled(line.size, scale, u)
                val fit = TextFit.fit(FullFlightRules.BADGE_TAG, asked, room, TextFit.MIN_UNITS * u, inked)
                val where = "${w.toInt()}x${h.toInt()} $what x$scale"
                if (fit.second != null || fit.cut) bad += "$where: wraps (${fit.first} / ${fit.second})"
                if (inked(fit.first, fit.size) > room) bad += "$where: ${inked(fit.first, fit.size)} wide in $room"
                if (line.baseline - cap * fit.size < strip.top) bad += "$where: pokes above its strip"
                if (line.baseline + descent * fit.size > strip.bottom) bad += "$where: hangs below its strip"
            }
            for (t in TextSize.entries) {
                for (cell in GoalsLayout.cells("achievements", w, h)) {
                    val slots = GoalsLayout.badgeSlots(cell)
                    val strip = slots.tag
                    // As drawBadge: the strip less its lock (0.8 of its height) and 2 units.
                    val room = strip.right - strip.left - (strip.bottom - strip.top) * 0.8f - 2 * u
                    check("badge ${cell.id}", strip, room, slots.tagText, t.scale)
                }
            }
        }
        assertTrue("${bad.size} problems:\n" + bad.distinct().take(30).joinToString("\n"), bad.isEmpty())
    }
}
