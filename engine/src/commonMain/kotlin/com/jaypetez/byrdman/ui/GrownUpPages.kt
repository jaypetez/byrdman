package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.draw.PixelFont
import com.jaypetez.byrdman.text.Text
import kotlin.concurrent.Volatile
import kotlin.math.floor

/**
 * The grown-up check's and the Support screen's pages (#177, the owner's choice on 2026-12-28): one page, drawn as it
 * always was, wherever it holds every line; else more, with nothing dropped, cut short or under the smallest text size.
 * Pure, so [Menu] (which buttons there are) and the renderer (where the words go) agree.
 */
internal object GrownUpPages {
    private val BOLD = PaywallLayout.BOLD
    private val REGULAR = PaywallLayout.REGULAR

    /** The page number's place on these screens, in units: up at the right, across from BACK. */
    const val PAGE_FROM_RIGHT = 13f
    const val PAGE_Y = 11.5f

    /** How far over its first row's baseline [line], drawn in [rows] rows, reaches, in font pixels: the rim, and "$" is taller than a capital. */
    fun above(face: PixelFont.Face, line: String, rows: Int): Int {
        val end = if (rows == 1) line.length else TextFit.splitAt(line)
        // #169: an accented capital reaches higher still (measured; in English only "$" passes a capital, as allowed here).
        val ink = PixelFont.above(face, line, 0, maxOf(0, end)) + 1
        for (i in 0 until end) if (line[i] == '$') return maxOf(PixelFont.CAP + 3, ink)
        return maxOf(PixelFont.CAP + 1, ink)
    }

    /** How far under its last row's baseline [line], drawn in [rows] rows, reaches, in font pixels: the rim, and descenders when it has any. */
    fun below(face: PixelFont.Face, line: String, rows: Int): Int {
        val start = if (rows == 1) 0 else TextFit.splitAt(line) + 1
        // #169: and a cedilla ("ç", three font pixels down), measured. English ink hangs at most two ("g", "$", "_"),
        // which the rule below already decides, so English is as it was.
        val drop = PixelFont.below(face, line, start, line.length)
        val ink = if (drop >= PixelFont.DESCENT) drop + 1 else 1
        for (i in start until line.length) if (line[i] in "gjpqy,;") return maxOf(PixelFont.DESCENT + 1, ink)
        return ink
    }

    private fun least(u: Float) = PixelFont.atLeast(TextFit.MIN_UNITS * u)

    /** The room for a title clear of BACK's label, as the renderer has it: BACK is alone in its row on these screens. */
    private fun titleRoom(w: Float, u: Float, scale: Float): Float {
        val back = Button("back", 4 * u, 4 * u, 22 * u, 16 * u)
        val label = ButtonText.labelFor(back)
        val end = 13 * u + BOLD(label, ButtonText.fitSize(back, u, label, BOLD, scale)) / 2
        return w - 2 * (end + 0.25f * u)
    }

    /** [f] as the renderer draws a fitted line about baseline [y]: the ink of its rows. */
    private fun rows(f: TextFit.Fit, x: Float, y: Float): List<FloatArray> {
        val second = f.second ?: return listOf(PageLine.inkBox(f.first, f.size, x, y, false))
        val gap = f.size * TextFit.LINE_GAP / 2
        return listOf(PageLine.inkBox(f.first, f.size, x, y - gap, false), PageLine.inkBox(second, f.size, x, y + gap, false))
    }

    /** [paras] on one page between [top] and [bottom], as big as they fit (Bold first, then Regular); null when they don't. */
    private fun page(paras: List<PaywallLayout.Para>, w: Float, u: Float, top: Float, bottom: Float, forced: Boolean = false): List<PageLine>? {
        val floor = least(u)
        val most = maxOf(0, paras.maxOf { PixelFont.scaleOf(it.asked) } - PixelFont.scaleOf(floor))
        for (light in listOf(false, true)) for (down in 0..most) {
            val last = forced && light && down == most
            PaywallLayout.stack(paras, down, floor, if (light) REGULAR else BOLD, light, w, top, bottom, last)?.let { return it }
        }
        return if (forced) emptyList() else null
    }

    private fun para(text: String, units: Float, w: Float, u: Float, scale: Float, tint: PageLine.Tint = PageLine.Tint.WHITE) =
        PaywallLayout.Para(TextFit.scaled(units * u, scale, u), tint) { size, m -> TextFit.wrap(text, size, w - 8 * u, 8, m) }

    // ------------------------------------------------------------------ the grown-up check

    /** The check's explanation on one page: [fit]'s rows from baseline [y], [pitch] apart. */
    class Why(val fit: TextFit.Fit, val y: Float, val pitch: Float)

    /** Where the check's words go. [pages] null: one page. Else page one says why, and the last asks, over the keypad. */
    class Check(val why: Why?, val pages: List<List<PageLine>>?)

    /** The last [Check] made and what for: drawing asks every frame. One reference, swapped whole (two threads ask). */
    class CheckCache {
        private class Made(val w: Float, val h: Float, val scale: Float, val why: String, val question: String, val resting: Boolean, val table: Any, val check: Check)
        @Volatile private var made: Made? = null

        fun get(w: Float, h: Float, scale: Float, why: String, question: String, resting: Boolean): Check {
            val m = made
            if (m != null && m.w == w && m.h == h && m.scale == scale && m.why == why && m.question == question && m.resting == resting && m.table === Text.strings) return m.check
            return check(w, h, scale, why, question, resting).also { made = Made(w, h, scale, why, question, resting, Text.strings, it) }
        }
    }

    /** The grown-up check asking [question] with the explanation [why]; [resting]: its keypad is waiting. */
    fun check(w: Float, h: Float, scale: Float, why: String, question: String, resting: Boolean = false): Check {
        val u = h / 100f
        val room = w - 8 * u
        val placed = placeWhy(w, u, scale, why, question)
        val title = TextFit.fit(Text["gate_title"], 9 * u, titleRoom(w, u, scale), least(u), BOLD)
        val asked = TextFit.fit(question, 7 * u, room, least(u), BOLD)
        val whyFit = placed?.fit ?: TextFit.fit(why, TextFit.scaled(3.6f * u, scale, u), room, least(u), BOLD)
        val titleInk = rows(title, w / 2, 14 * u)
        val whyInk = if (placed == null) rows(whyFit, w / 2, 24 * u) else listOfNotNull(
            PageLine.inkBox(whyFit.first, whyFit.size, w / 2, placed.y, false),
            whyFit.second?.let { PageLine.inkBox(it, whyFit.size, w / 2, placed.y + placed.pitch, false) },
        )
        val questionInk = rows(asked, w / 2, 36 * u)
        val blocks = listOf(titleInk, whyInk, questionInk)
        val clash = blocks.indices.any { i -> (i + 1 until blocks.size).any { j -> blocks[i].any { a -> blocks[j].any { b -> PageLine.overlap(a, b) } } } } ||
            blocks.any { it.size == 2 && PageLine.overlap(it[0], it[1]) } ||
            // Two rows of question reach into the box for the answer.
            asked.second != null && questionInk[1][3] > 40 * u
        if (!clash && !whyFit.cut && !asked.cut) return Check(placed, null)
        val top = titleInk.maxOf { it[3] } + 0.5f * u
        val reason = page(listOf(para(why, 3.6f, w, u, scale)), w, u, top, 79 * u, forced = true)!!
        val ask = page(listOf(para(question, 7f, w, u, scale, PageLine.Tint.GOLD)), w, u, top, 39.5f * u, forced = true)!!
        // Under the keypad (its foot at 80 units).
        val foot = page(listOf(para(Text[if (resting) "gate_resting" else "gate_no_rush"], 3.4f, w, u, scale)), w, u, 80.5f * u, 99.5f * u, forced = true)!!
        return Check(null, listOf(reason, ask + foot))
    }

    /**
     * The check's explanation (#31 review): at the menu text size on baseline 24 units, and on two lines rather than one
     * shrunk back a step ([TextFit.fitTwo]), so a bigger TEXT SIZE really is bigger. The two lines sit between the title
     * (baseline 14 units) and the question's capitals (36 units). Null when it is drawn as any fitted line, about 24 units.
     */
    private fun placeWhy(w: Float, u: Float, scale: Float, why: String, question: String): Why? {
        val asked = TextFit.scaled(3.6f * u, scale, u)
        val room = w - 8 * u
        val min = least(u)
        val face = PixelFont.BOLD
        // The title is capitals: nothing under its baseline but the rim.
        val titleFoot = 14 * u + PixelFont.scaleOf(9 * u)
        val questionTop = 36 * u - (maxOf(PixelFont.CAP, PixelFont.above(face, question)) + 1) * PixelFont.scaleOf(7 * u)
        // Two rows [f] between the title and the question, when they fit there.
        // #169: the letters measured, so an accented capital (over a capital's height) or a cedilla (under the
        // baseline) keeps clear too; in English no letter passes a capital or a descender, so all is as it was.
        fun place(f: TextFit.Fit): Why? {
            val second = f.second ?: return null
            val s = PixelFont.scaleOf(f.size)
            val rise = (maxOf(PixelFont.CAP, PixelFont.above(face, f.first)) + 1) * s
            val drop = (maxOf(PixelFont.DESCENT, PixelFont.below(face, second)) + 1) * s
            // [TextFit.pitch], or more when the first row's descenders and the second's accents need it (#169).
            val inked = (maxOf(PixelFont.DESCENT, PixelFont.below(face, f.first)) + 1 + maxOf(PixelFont.CAP, PixelFont.above(face, second)) + 1) * s
            val pitch = maxOf(TextFit.pitch(f.size), inked.toFloat())
            val y = maxOf(24 * u - pitch / 2, titleFoot + 0.5f * u + rise)
            return if (y <= questionTop - 0.5f * u - drop - pitch) Why(f, y, pitch) else null
        }
        val two = TextFit.fitTwo(why, asked, room, min, BOLD)
        if (two.second == null) return null
        place(two)?.let { return it }
        // What a fitted line would be instead (one line, or two about 24 units). #171 review: where those two rows
        // would run into the title or the question (a longer language), they go between them, a step smaller
        // at a time while they don't fit, down to the floor.
        val fb = TextFit.fit(why, asked, room, min, BOLD)
        val second = fb.second
        if (second == null || fb.cut) return null
        val s0 = PixelFont.scaleOf(fb.size)
        val gap = fb.size * TextFit.LINE_GAP / 2
        val clashes = 24 * u - gap - (maxOf(PixelFont.CAP, PixelFont.above(face, fb.first)) + 1) * s0 < titleFoot ||
            24 * u + gap + (maxOf(PixelFont.DESCENT, PixelFont.below(face, second)) + 1) * s0 > questionTop
        var size = fb.size
        while (clashes) {
            val f = TextFit.Fit(fb.first, second, size, true, false)
            if (BOLD(fb.first, size) <= room && BOLD(second, size) <= room) place(f)?.let { return it }
            if (PixelFont.scaleOf(size) <= PixelFont.scaleOf(min)) break
            size = PixelFont.sizeOf(PixelFont.scaleOf(size) - 1)
        }
        return null
    }

    // ------------------------------------------------------------------ Support Byrdman

    /** The Support screen's four looks: their birds' middle and their names' baseline, in units, on one page and on page one of more. */
    const val BIRD_Y = 50.5f
    const val NAME_Y = 56f
    const val PAGED_BIRD_Y = 65f
    const val PAGED_NAME_Y = 70.5f

    /** The looks' names, as shown. */
    val lookNames: List<String> get() = (SupporterRules.SKINS.map { it.name } + SupporterRules.HATS.map { it.name }).map { it.uppercase() }

    class SupportCache {
        private class Made(val w: Float, val h: Float, val scale: Float, val price: String, val owned: Boolean, val table: Any, val pages: List<List<PageLine>>?)
        @Volatile private var made: Made? = null

        fun get(w: Float, h: Float, scale: Float, price: String, owned: Boolean): List<List<PageLine>>? {
            val m = made
            if (m != null && m.w == w && m.h == h && m.scale == scale && m.price == price && m.owned == owned && m.table === Text.strings) return m.pages
            return support(w, h, scale, price, owned).also { made = Made(w, h, scale, price, owned, Text.strings, it) }
        }
    }

    /**
     * The Support screen's pages, or null for one. Page one: what the pack is and the four looks. The last, with BUY: the
     * pack's name again (legal review: BUY's page says what is bought), that it is looks only, that it is real money and
     * a grown-up is asked, and the price line ([price]). Where that is too much for a page, "looks only" has its own before it.
     */
    fun support(w: Float, h: Float, scale: Float, price: String, owned: Boolean): List<List<PageLine>>? {
        val u = h / 100f
        val title = TextFit.fit(Text["support_title"], 9 * u, titleRoom(w, u, scale), least(u), BOLD)
        val waiting = SupporterRules.priceLine(null)
        // As the paywall: never fewer pages with the price than without it, as it can arrive while a finger is down (a much
        // longer price line could still add one); and the owner's thank-you counts too, so a purchase never lands its
        // buyer back on the first of two.
        val prices = listOf(price, waiting).distinct()
        if (supportFits(w, u, title, price, true) && (owned || prices.all { supportFits(w, u, title, it, false) })) return null
        val top = rows(title, w / 2, 13 * u).maxOf { it[3] } + 0.5f * u
        val bottom = 81.4f * u
        val pack = para(Text["support_pack"], 5.5f, w, u, scale, PageLine.Tint.GOLD)
        val looksOnly = para(Text["support_looks_only"], 3.4f, w, u, scale)
        fun cost(price: String) = if (owned) {
            listOf(para(Text.format("support_thanks", SupporterRules.CREDITS_THANKS), 3.4f, w, u, scale, PageLine.Tint.THANKS))
        } else {
            listOf(para(SupporterRules.COST_LINE, 3.4f, w, u, scale), para(price, 4.2f, w, u, scale, PageLine.Tint.GOLD))
        }
        val one = page(listOf(pack, para(Text["support_contents"], 3.4f, w, u, scale)), w, u, top, (PAGED_BIRD_Y - 11.5f) * u, forced = true)!!
        if (prices.all { page(listOf(pack, looksOnly) + cost(it), w, u, top, bottom) != null }) {
            return listOf(one, page(listOf(pack, looksOnly) + cost(price), w, u, top, bottom)!!)
        }
        return listOf(one, page(listOf(looksOnly), w, u, top, bottom, forced = true)!!, page(listOf(pack) + cost(price), w, u, top, bottom, forced = true)!!)
    }

    /** One page holds the Support screen: its columns fit at the smallest text (they shrink to it before they overlap), and nothing is cut. */
    private fun supportFits(w: Float, u: Float, title: TextFit.Fit, price: String, owned: Boolean): Boolean {
        fun foot(f: TextFit.Fit, line: String, y: Float) =
            floor(y + (f.lines - 1) * f.size * TextFit.LINE_GAP / 2 + 0.5f) + below(PixelFont.BOLD, line, f.lines) * PixelFont.scaleOf(f.size)
        if (title.cut || !columnFits(listOf(Text["support_pack"], Text["support_contents"], Text["support_looks_only"]), foot(title, Text["support_title"], 13 * u), 39 * u, w, u)) return false
        val names = lookNames
        val pitch = minOf(42 * u, (w - 8 * u) / names.size)
        var under = NAME_Y * u
        for (name in names) {
            val f = TextFit.fit(name, 3 * u, pitch, least(u), BOLD)
            if (f.cut) return false
            under = maxOf(under, foot(f, name, NAME_Y * u))
        }
        val cost = if (owned) listOf(Text.format("support_thanks", SupporterRules.CREDITS_THANKS)) else listOf(SupporterRules.COST_LINE, price)
        return columnFits(cost, under, 81.5f * u, w, u)
    }

    /** [lines] stacked up from [last] at the smallest text stay under [first], none cut: as the renderer's columns place them. */
    private fun columnFits(lines: List<String>, first: Float, last: Float, w: Float, u: Float): Boolean {
        val size = least(u)
        val k = PixelFont.scaleOf(size)
        var limit = last
        for (line in lines.reversed()) {
            val f = TextFit.fit(line, size, w - 8 * u, size, BOLD)
            if (f.cut) return false
            val half = (f.lines - 1) * size * TextFit.LINE_GAP / 2
            limit = floor(limit) - below(PixelFont.BOLD, line, f.lines) * k - floor(2 * half + 0.5f) - above(PixelFont.BOLD, line, f.lines) * k
        }
        return limit >= first
    }
}
