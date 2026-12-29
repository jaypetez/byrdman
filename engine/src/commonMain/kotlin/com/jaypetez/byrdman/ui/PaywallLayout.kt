package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.draw.PixelFont
import com.jaypetez.byrdman.text.Text
import kotlin.concurrent.Volatile
import kotlin.math.floor

/** One line of a paged purchase screen (#177): [text] at [size], centred on [x], its baseline at [y]. */
data class PageLine(val text: String, val size: Float, val x: Float, val y: Float, val light: Boolean, val tint: Tint) {
    enum class Tint { WHITE, GOLD, ASK, THANKS }

    /** The line's ink with its rim, as drawn: left, top, right, bottom. */
    fun box(): FloatArray = inkBox(text, size, x, y, light)

    companion object {
        fun inkBox(text: String, size: Float, x: Float, y: Float, light: Boolean): FloatArray {
            val face = if (light) PixelFont.REGULAR else PixelFont.BOLD
            val k = PixelFont.scaleOf(size)
            val wide = PixelFont.advance(face, text, 0, text.length) * k
            val base = floor(y + 0.5f)
            return floatArrayOf(x - wide / 2f, base - (PixelFont.above(face, text) + 1) * k, x + wide / 2f, base + (PixelFont.below(face, text) + 1) * k)
        }

        fun overlap(a: FloatArray, b: FloatArray): Boolean = minOf(a[2], b[2]) > maxOf(a[0], b[0]) && minOf(a[3], b[3]) > maxOf(a[1], b[1])
    }
}

/** Where the paywall's words go, as [PaywallLayout] works it out. */
class PaywallPlan {
    /** One page holds it all, no line over another. False: [pages] has it on more. */
    var fits = true
    /** The pages' lines (#177), two or more, when one page can't hold them; else null, and the fields below say where all goes. */
    var pages: List<List<PageLine>>? = null
    var squeezed = false
    var caption = TextFit.Fit("", null, 0f, false, false)
    var captionX = 0f
    var captionY = 0f
    var captionPitch = 0f
    var heading = ""
    /** False (#161): no room for the heading, so it isn't drawn. */
    var headed = true
    var headingSize = 0f
    var headingY = 0f
    var list: List<TextFit.Fit> = emptyList()
    var listFirst = 0f
    var listPitch = 0f
    var fine: List<String> = emptyList()
    var fineFirst = 0f
    var fineSize = 0f
    var finePitch = 0f
    var ask = TextFit.Fit("", null, 0f, false, false)
    var askFirst = 0f
    var askLast = 0f
    var priceY = 0f
    var price: List<String> = emptyList()
    var priceSize = 0f
    /** #76: the caption, list, fine print, ASK and price lines in the narrower Regular face, [room] wide. */
    var light = false
    var room = 0f
}

/**
 * The Full Flight paywall's layout: pure, so that [Menu] (which buttons there are) and the renderer (where the words go)
 * agree on whether it takes one page or more.
 *
 * Two pages (#177, the owner's choice on 2026-12-28): only where one page can't hold every line, on a phone narrower or
 * shorter than the ones [onePage] fits, or in a longer language. The first names the worlds and what Full Flight
 * holds, with CONTINUE; BUY is only on the last, with the ASK line and the price, so nothing can be bought before
 * all of it has been shown. No line is dropped, cut short or under the smallest text size.
 */
object PaywallLayout {
    private const val MOST_PAGES = 4

    /** The room for the title, centred, clear of RESTORE's button (34 units in from the right) by a unit. */
    fun titleRoom(w: Float, u: Float): Float = w - 70 * u

    internal val BOLD = TextMeasure { s, size -> (PixelFont.advance(PixelFont.BOLD, s, 0, s.length) * PixelFont.scaleOf(size)).toFloat() }
    internal val REGULAR = TextMeasure { s, size -> (PixelFont.advance(PixelFont.REGULAR, s, 0, s.length) * PixelFont.scaleOf(size)).toFloat() }

    /** The last plan made and what for: drawing asks for it every frame, and only a change makes it again. */
    class Cache {
        private class Made(
            val w: Float, val h: Float, val scale: Float, val names: List<String>, val price: String,
            val table: Any, val plan: PaywallPlan,
        )

        // One reference, swapped whole: the draw thread and the touch thread both ask.
        @Volatile private var made: Made? = null

        fun get(w: Float, h: Float, scale: Float, names: List<String>, price: String): PaywallPlan {
            val was = made
            if (was != null && was.w == w && was.h == h && was.scale == scale && was.price == price && was.names == names && was.table === Text.strings) return was.plan
            return of(w, h, scale, names, price).also { made = Made(w, h, scale, names, price, Text.strings, it) }
        }
    }

    /** The paywall on a [w] x [h] screen, menu text at [scale], selling the worlds [names]; [price] is the price line. */
    fun of(w: Float, h: Float, scale: Float, names: List<String>, price: String): PaywallPlan {
        val u = h / 100f
        val plan = onePage(w, u, scale, names, price)
        fun holds(p: PaywallPlan) = p.fits && !crowded(p, w, u)
        // Two pages for the line shown until the store gives a price means two with the price as well: it can arrive while
        // a finger is on page one's NOT NOW, and one page has BUY in that spot (review of #177).
        val waiting = FullFlightRules.priceLine(null)
        if (!holds(plan) || price != waiting && !holds(onePage(w, u, scale, names, waiting))) {
            plan.fits = false
            // Nor fewer pages with the price than without it: a middle page has NOT NOW where the last has BUY.
            val least = if (price == waiting) 2 else paged(w, u, scale, names, waiting).size
            plan.pages = paged(w, u, scale, names, price, least)
        }
        return plan
    }

    /**
     * True when two lines of [plan]'s one page would touch as drawn. [onePage] measures a line by its capitals, as
     * English needs; a longer language's accents reach higher.
     */
    private fun crowded(plan: PaywallPlan, w: Float, u: Float): Boolean {
        val boxes = ArrayList<FloatArray>()
        fun add(s: String, size: Float, x: Float, y: Float, light: Boolean = plan.light) {
            val box = PageLine.inkBox(s, size, x, y, light)
            // A currency sign or a bracket stands two font pixels over a capital, and [onePage] has always let it: only
            // an accented capital (12) counts.
            val k = PixelFont.scaleOf(size)
            if (PixelFont.above(if (light) PixelFont.REGULAR else PixelFont.BOLD, s) < 12) box[1] = maxOf(box[1], floor(y + 0.5f) - (PixelFont.CAP + 1) * k)
            boxes += box
        }
        fun add(f: TextFit.Fit, x: Float, y: Float, pitch: Float) {
            add(f.first, f.size, x, y)
            f.second?.let { add(it, f.size, x, y + pitch) }
        }
        val title = TextFit.fit(Text["paywall_title"], 9 * u, titleRoom(w, u), PixelFont.atLeast(TextFit.MIN_UNITS * u), BOLD)
        add(title.first, title.size, w / 2, 15 * u, light = false)
        add(plan.caption, plan.captionX, plan.captionY, plan.captionPitch)
        if (plan.headed) add(plan.heading, plan.headingSize, w / 2, plan.headingY, light = false)
        var y = plan.listFirst
        for (f in plan.list) {
            add(f, w / 2, y, plan.listPitch)
            y += f.lines * plan.listPitch
        }
        y = plan.fineFirst
        for (line in plan.fine) {
            add(line, plan.fineSize, w / 2, y)
            y += plan.finePitch
        }
        add(plan.ask.first, plan.ask.size, w / 2, plan.askFirst)
        plan.ask.second?.let { add(it, plan.ask.size, w / 2, plan.askLast) }
        for ((i, line) in plan.price.withIndex()) add(line, plan.priceSize, w / 2, plan.priceY - (plan.price.size - 1 - i) * TextFit.pitch(plan.priceSize))
        for (i in boxes.indices) for (j in i + 1 until boxes.size) if (PageLine.overlap(boxes[i], boxes[j])) return true
        return false
    }

    /** One paragraph of a page: its lines at a size, or null when it can't be broken to fit. */
    internal class Para(val asked: Float, val tint: PageLine.Tint, val lines: (Float, TextMeasure) -> List<String>?)

    /**
     * The pages (#177). Page one: the worlds by name, what they hold and what stays free; the last: "N MORE WORLDS", the
     * order they open in, the ASK line and the price line, over BUY. Fine-print lines that page one has no room for start the next instead. Two pages as big as
     * both fit, stepping down together to the floor, in Bold and only then in the narrower Regular face; a third page
     * only when that isn't enough (en-XA at 854 x 480; never English). Never fewer than [least].
     */
    internal fun paged(w: Float, u: Float, scale: Float, names: List<String>, price: String, least: Int = 2): List<List<PageLine>> {
        val room = w - 2 * u
        val floor = PixelFont.atLeast(TextFit.MIN_UNITS * u)
        fun para(text: String, units: Float, tint: PageLine.Tint = PageLine.Tint.WHITE) =
            Para(TextFit.scaled(units * u, scale, u), tint) { size, m -> TextFit.wrap(text, size, room, 8, m) }
        val list = Para(TextFit.scaled(FullFlightRules.WORLD_LIST_SIZE * u, scale, u), PageLine.Tint.WHITE) { size, m ->
            FullFlightRules.worldListLines(names, room) { m(it, size) }.takeIf { lines -> lines.all { m(it, size) <= room } }
        }
        val fine = listOf(FullFlightRules.WHAT_LINE, FullFlightRules.freeLine()).map { para(it, FullFlightRules.FINE_PRINT_SIZE) }
        val order = para(FullFlightRules.ORDER_LINE, FullFlightRules.FINE_PRINT_SIZE)
        val heading = para(Text.format("paywall_more_worlds", names.size), 6f, PageLine.Tint.GOLD)
        val ask = Para(TextFit.scaled(FullFlightRules.FINE_PRINT_SIZE * u, scale, u), PageLine.Tint.ASK) { size, m ->
            TextFit.sentences(FullFlightRules.ASK_LINE, size, room, 3, m) ?: TextFit.wrap(FullFlightRules.ASK_LINE, size, room, 8, m)
        }
        val cost = para(price, 4.2f, PageLine.Tint.GOLD)
        // Clear of BACK and RESTORE, and of the buttons below.
        val top = 16.5f * u
        // RESTORE's caption, under its button on page two; the page's words start under it.
        val caption = ArrayList<PageLine>()
        var under = top
        for (line in TextFit.wrap(FullFlightRules.RESTORE_CAPTION, floor, 44 * u, 3, REGULAR) ?: listOf(FullFlightRules.RESTORE_CAPTION)) {
            val k = PixelFont.scaleOf(floor)
            val base = floor(under + (PixelFont.lineAbove(PixelFont.REGULAR, line) + 1) * k)
            caption += PageLine(line, floor, w - 23 * u, base, light = true, tint = PageLine.Tint.WHITE)
            under = base + (PixelFont.lineBelow(PixelFont.REGULAR, line) + 2) * k
        }
        val bottom = 79.4f * u
        // Two pages at any size before a third: each of the first as full as it goes with a paragraph left for each after it, the rest on the last, with BUY.
        for (pages in minOf(least, MOST_PAGES)..MOST_PAGES) for (light in listOf(false, true)) {
            val m = if (light) REGULAR else BOLD
            val most = maxOf(0, PixelFont.scaleOf(maxOf(heading.asked, cost.asked, list.asked)) - PixelFont.scaleOf(floor))
            // The order worlds open in is said beside "N MORE WORLDS", with BUY (legal review), wherever that costs no page
            // and no text size; else it goes where there is room.
            for (down in 0..most) for (withBuy in listOf(true, false)) {
                fun page(paras: List<Para>, from: Float, forced: Boolean) = stack(paras, down, floor, m, light, w, from, bottom, forced)
                var rest = if (withBuy) listOf(list) + fine else listOf(list) + fine + order
                val out = ArrayList<List<PageLine>>()
                while (out.size < pages - 1 && rest.isNotEmpty()) {
                    // At least one paragraph is left for each page still to come before the last.
                    val upTo = maxOf(1, rest.size - (pages - 2 - out.size))
                    val kept = (upTo downTo 1).firstOrNull { page(rest.take(it), top, false) != null } ?: break
                    out += page(rest.take(kept), top, false)!!
                    rest = rest.drop(kept)
                }
                // Out of room, and out of ways to make some: smaller than any screen the game supports.
                val forced = pages == MOST_PAGES && light && down == most && !withBuy
                val end = page(listOf(heading) + rest + (if (withBuy) listOf(order) else emptyList()) + ask + cost, under, forced)
                if (end != null && out.size == pages - 1 || forced) return out + listOf(caption + end.orEmpty())
            }
        }
        error("the last try is taken whatever it holds")
    }

    /**
     * [paras] stacked between [top] and [bottom], each [down] steps under its asked size (never under [floor]): the lines
     * a font pixel apart by their real ink, the spare room shared out between paragraphs. Null when they don't fit,
     * unless [forced].
     */
    internal fun stack(
        paras: List<Para>, down: Int, floor: Float, m: TextMeasure, light: Boolean, w: Float, top: Float, bottom: Float, forced: Boolean,
    ): List<PageLine>? {
        class Row(val text: String, val size: Float, val tint: PageLine.Tint, val first: Boolean)
        val rows = ArrayList<Row>()
        for (p in paras) {
            val size = maxOf(floor, PixelFont.sizeOf(maxOf(1, PixelFont.scaleOf(p.asked) - down)))
            val lines = p.lines(size, m) ?: if (forced) continue else return null
            lines.forEachIndexed { i, t -> rows += Row(t, size, p.tint, i == 0) }
        }
        if (rows.isEmpty()) return null
        val face = if (light) PixelFont.REGULAR else PixelFont.BOLD
        val tall = rows.sumOf { PixelFont.lineHeight(face, it.text, it.size).toDouble() }.toFloat() +
            rows.drop(1).sumOf { PixelFont.scaleOf(it.size).toDouble() }.toFloat()
        val spare = bottom - top - tall
        if (spare < 0f && !forced) return null
        // Between paragraphs, and as much above and below them: at most most of a line's height, the rest around the block.
        val breaks = rows.count { it.first } - 1
        val gap = minOf(maxOf(0f, spare) / (breaks + 2), 0.8f * PixelFont.lineHeight(rows.last().size))
        var y = top + maxOf(0f, spare - gap * breaks) / 2
        val out = ArrayList<PageLine>()
        for ((i, r) in rows.withIndex()) {
            val k = PixelFont.scaleOf(r.size)
            if (i > 0) y += k + if (r.first) gap else 0f
            val base = floor(y + (PixelFont.lineAbove(face, r.text) + 1) * k)
            out += PageLine(r.text, r.size, w / 2, base, light, r.tint)
            y = base + (PixelFont.lineBelow(face, r.text) + 1) * k
        }
        return out
    }

    /**
     * Where everything on the paywall goes (#31 review). An owner decision: a parent sees all three fine-print
     * lines (what Full Flight holds, what stays free, the order worlds open in) in full at every TEXT SIZE, so
     * none is ever dropped. The page as designed: the RESTORE caption, "N MORE WORLDS" at 24 units, the
     * world list from 29.5 units, the fine print each line wrapped to the room, then the ASK line over the
     * price line (75 units), above the buttons (their tops at 80 units). The price line keeps its own size,
     * wrapped onto two lines if it must, and the fine print is never bigger than it; the ASK line sits half a
     * line clear of the paragraph, no bigger than the fine print, broken only at a sentence's end (#31 legal
     * review). When that doesn't fit, room is made in this order: the trailer under the fine print goes (it is
     * only drawn when it fits), the ASK line steps down, then the fine print, which then runs on as one paragraph
     * (fewer half-empty lines), the price line comes down to just over the buttons, the lines close up to the
     * font's own line height, the top closes up (the caption at the floor, the heading right under the title,
     * the list right under them), the heading steps down to the floor, and last (a 540-pixel screen at a bigger
     * TEXT SIZE) the price line steps down. Where even that leaves no room (#161: an 854 x 480 phone whose status
     * bar takes some of its height), "N MORE WORLDS" goes, the RESTORE caption moves beside its button
     * ([captionBeside]) and the list, which still names every world, starts right under the title. When
     * even that doesn't fit, [PaywallPlan.fits] is false and the lines overlap: [of] takes two pages instead (#177).
     */
    private fun onePage(w: Float, u: Float, scale: Float, names: List<String>, priceLine: String): PaywallPlan {
        val l = PaywallPlan()
        l.heading = Text.format("paywall_more_worlds", names.size)
        fun menuSize(size: Float) = TextFit.scaled(size, scale, u)
        // #76: when nothing fits in the Bold face, a second pass in the narrower Regular, a unit from each side.
        var light = false
        var room = w - 8 * u
        var m: TextMeasure = BOLD
        val floor = PixelFont.atLeast(TextFit.MIN_UNITS * u)
        val fineAsked = menuSize(FullFlightRules.FINE_PRINT_SIZE * u)
        // The price line (#31 review): at its own size, wrapped onto a second line rather than shrunk. Only when
        // the screen has no room for that does it step down, and never under the fine print (capped to it below).
        var priceSize = menuSize(4.2f * u)
        var price = listOf(priceLine)
        // From the price line's first baseline to its last.
        var priceUp = 0f
        fun priceAt(size: Float) {
            var at = size
            while (true) {
                price = TextFit.wrap(priceLine, at, room, 2, m) ?: listOf(priceLine)
                if (price.all { m(it, at) <= room } || at <= floor) break
                at = maxOf(floor, PixelFont.sizeOf(maxOf(1, PixelFont.scaleOf(at) - 1)))
            }
            priceSize = at
            priceUp = (price.size - 1) * TextFit.pitch(at)
        }
        priceAt(priceSize)
        val worldSize = menuSize(FullFlightRules.WORLD_LIST_SIZE * u)
        var worldLines = emptyList<String>()
        var listTop = worldSize
        fun listAt() {
            worldLines = maxOf(floor, TextFit.scaled(FullFlightRules.WORLD_LIST_SIZE * u, 1f, u)).let { at -> FullFlightRules.worldListLines(names, room) { m(it, at) } }
            listTop = worldSize
            for (line in worldLines) listTop = minOf(listTop, TextFit.fit(line, worldSize, room, floor, m).size)
        }
        listAt()
        val separate = listOf(FullFlightRules.WHAT_LINE, FullFlightRules.freeLine(), FullFlightRules.ORDER_LINE)
        val paragraph = listOf(separate.joinToString(" "))
        val priceHigh = 75 * u
        fun priceLow() = maxOf(priceHigh, 80 * u - 0.6f * u - PixelFont.lineHeight(priceSize) * 4 / 14)
        fun lh(size: Float) = PixelFont.lineHeight(size)
        fun close(size: Float) = lh(size) + PixelFont.scaleOf(size)
        // One try with the world list at [listSize]: true when everything fits (and [l] holds it).
        // #161: the last pass leaves the heading out, its caption beside RESTORE; null in the others.
        var beside: TextFit.Fit? = null
        fun place(listSize: Float): Boolean {
        val list = worldLines.map { TextFit.fit(it, listSize, room, floor, m) }
        val listCount = list.sumOf { it.lines }
        val aside = beside
        for (level in if (aside == null) 0..2 else 2..2) {
            // 1: the top closed up; 2: and the heading at the floor too.
            val squeeze = level > 0
            // The top: the caption under RESTORE, the heading, the world list.
            val caption = if (aside != null) {
                aside
            } else if (squeeze) {
                TextFit.fit(FullFlightRules.RESTORE_CAPTION, floor, 44 * u, floor, m)
            } else {
                TextFit.fit(FullFlightRules.RESTORE_CAPTION, menuSize(2.8f * u), 36 * u, floor, m)
            }
            val captionBottom = 19.5f * u + (caption.lines - 1) * TextFit.pitch(caption.size) + lh(caption.size) * 4 / 14
            val headingSize = if (level == 2) floor else 6 * u
            val headingY = if (squeeze) closedHeadingY(u, headingSize) else 24 * u
            // On a near-square screen (an unfolded phone) the caption reaches the heading: closed up, it is clear (#177 review).
            if (aside == null) {
                val x = if (squeeze) w - 23 * u else w - 19 * u
                val at = TextFit.fit(l.heading, headingSize, w - 8 * u, floor, BOLD)
                val over = PageLine.inkBox(at.first, at.size, w / 2, headingY, false)
                if (PageLine.overlap(over, PageLine.inkBox(caption.first, caption.size, x, 19.5f * u, light)) ||
                    caption.second != null && PageLine.overlap(over, PageLine.inkBox(caption.second, caption.size, x, 19.5f * u + TextFit.pitch(caption.size), light))
                ) continue
            }
            val listPitch = if (squeeze) close(listSize) else maxOf(FullFlightRules.WORLD_LIST_PITCH * u, TextFit.pitch(listSize))
            // Under the title's rim: where the list starts with no heading (#161).
            val titleFoot = 15 * u + PixelFont.scaleOf(9 * u)
            val listFirst = if (aside != null) {
                titleFoot + 0.5f * u + lh(listSize) * 10 / 14
            } else if (squeeze) {
                // The heading is capitals: nothing under its baseline but the rim.
                maxOf(headingY + PixelFont.scaleOf(headingSize), captionBottom) + 0.5f * u + lh(listSize) * 10 / 14
            } else {
                // A caption wrapped onto two lines (#31) may reach the list's first line: the list starts under it.
                maxOf(29.5f * u, (if (caption.second == null) 0f else captionBottom) + lh(worldSize) * 10 / 14 + 0.5f * u)
            }
            val listLast = listFirst + (listCount - 1) * listPitch
            for (tight in listOf(false, true)) {
                for (priceY in listOf(priceHigh, priceLow())) {
                    // The fine print as big as it fits (never over the price line), then the ASK line under it as
                    // big as it fits, up to the fine print's own size.
                    var s = minOf(fineAsked, priceSize)
                    while (true) {
                        val pitch = if (tight) close(s) else maxOf(4.5f * u, TextFit.pitch(s))
                        // As designed, the fine print starts a list's pitch under the list; closed up, a gap under it.
                        val start = if (!squeeze && !tight) {
                            maxOf(39.5f * u, listLast + maxOf(4.5f * u, TextFit.pitch(fineAsked)) + 1f * u)
                        } else {
                            listLast + lh(listSize) * 4 / 14 + 0.5f * u + lh(s) * 10 / 14
                        }
                        var askSize = s
                        while (true) {
                            val ask = askFit(askSize, room, floor, askSize <= floor, m)
                            if (ask != null) {
                                val askPitch = if (tight) close(ask.size) else TextFit.pitch(ask.size)
                                val askLast = minOf(priceY - priceUp - 6.5f * u, priceY - priceUp - lh(priceSize) * 10 / 14 - lh(ask.size) * 4 / 14 - 0.6f * u)
                                val askFirst = askLast - (ask.lines - 1) * askPitch
                                // The last fine line's descenders may come down to the ASK line's tops less a gap: half
                                // a fine line when there is room (closed up, half a unit); the ASK line is tinted apart
                                // too (#31 review).
                                val bottom = askFirst - lh(ask.size) * 10 / 14 - (if (tight) 0.5f * u else maxOf(1f * u, lh(s) / 2))
                                for (parts in listOf(separate, paragraph)) {
                                    val lines = ArrayList<String>()
                                    var whole = true
                                    for (part in parts) {
                                        val wrapped = TextFit.wrap(part, s, room, 8, m)
                                        if (wrapped == null) whole = false else lines += wrapped
                                    }
                                    if (!whole || start + (lines.size - 1) * pitch + lh(s) * 4 / 14 > bottom) continue
                                    l.squeezed = squeeze
                                    l.caption = caption
                                    l.headed = aside == null
                                    if (aside == null) {
                                        l.captionX = if (squeeze) w - 23 * u else w - 19 * u
                                        l.captionY = 19.5f * u
                                        l.captionPitch = TextFit.pitch(caption.size)
                                    } else {
                                        // Its last line's descenders end with the title's rim, above the list.
                                        l.captionPitch = close(caption.size)
                                        l.captionX = w - 35 * u - maxOf(m(caption.first, caption.size), caption.second?.let { m(it, caption.size) } ?: 0f) / 2
                                        l.captionY = titleFoot - lh(caption.size) * 4 / 14 - (caption.lines - 1) * l.captionPitch
                                    }
                                    l.headingSize = headingSize
                                    l.headingY = headingY
                                    l.list = list
                                    l.listFirst = listFirst
                                    l.listPitch = listPitch
                                    l.fine = lines
                                    l.fineFirst = start
                                    l.fineSize = s
                                    l.finePitch = pitch
                                    l.ask = ask
                                    l.askFirst = askFirst
                                    l.askLast = askLast
                                    l.priceY = priceY
                                    l.price = price
                                    l.priceSize = priceSize
                                    l.light = light
                                    l.room = room
                                    return true
                                }
                            }
                            if (askSize <= floor) break
                            askSize = maxOf(floor, PixelFont.sizeOf(maxOf(1, PixelFont.scaleOf(askSize) - 1)))
                        }
                        if (s <= floor) break
                        s = maxOf(floor, PixelFont.sizeOf(maxOf(1, PixelFont.scaleOf(s) - 1)))
                    }
                }
            }
        }
        return false
        }
        // The list as big as it fits, but given back a step at a time when that lets the fine print be bigger
        // (at LARGEST on 20:9 a list a step bigger than at LARGE took the fine print a step under LARGE's), never
        // under the fine print's own step, nor under the list's NORMAL step (#209: the list is never shrunk; a
        // bigger TEXT SIZE may only give back what it added).
        // The price steps down (the fine print with it, never over it) only when nothing fits at its own size.
        // #76: at 854 x 480 nothing fits in Bold at the floor (the floor rounds up to 5.2 units): a second pass in
        // the narrower Regular face, a unit from each side, takes the caption to one line, the world list to two
        // and the ASK line to one, so all three fine-print lines fit above the buttons.
        // #161: a third, in the same face, with no heading.
        for (pass in 0..2) {
        if (pass == 2) beside = captionBeside(w, u, floor, m) ?: break
        if (pass >= 1) {
            light = true
            m = REGULAR
            room = w - 2 * u
            priceAt(menuSize(4.2f * u))
            listAt()
        }
        val listLeast = minOf(PixelFont.scaleOf(listTop), maxOf(PixelFont.scaleOf(floor), PixelFont.scaleOf(TextFit.scaled(FullFlightRules.WORLD_LIST_SIZE * u, 1f, u))))
        while (true) {
            var best = -1
            var bestFine = -1
            var step = PixelFont.scaleOf(listTop)
            while (step >= listLeast) {
                val size = if (step == PixelFont.scaleOf(listTop)) listTop else PixelFont.sizeOf(step)
                if (place(size)) {
                    val fine = PixelFont.scaleOf(l.fineSize)
                    if (fine <= step && fine > bestFine) {
                        bestFine = fine
                        best = step
                    }
                    if (l.fineSize >= minOf(fineAsked, priceSize) || fine >= step) break
                }
                step--
            }
            if (best > 0 && place(if (best == PixelFont.scaleOf(listTop)) listTop else PixelFont.sizeOf(best))) return l
            if (priceSize <= floor) break
            priceAt(maxOf(floor, PixelFont.sizeOf(maxOf(1, PixelFont.scaleOf(priceSize) - 1))))
        }
        }
        val listSize = listTop
        val list = worldLines.map { TextFit.fit(it, listSize, room, floor, m) }
        val listCount = list.sumOf { it.lines }
        // Nothing fits (narrower still than the short screens, as 854 x 480 with a side navigation bar is, or a longer
        // language): closed up all the way, overlapping. [of] takes two pages instead (#177).
        l.fits = false
        l.squeezed = true
        l.caption = TextFit.fit(FullFlightRules.RESTORE_CAPTION, floor, 44 * u, floor, m)
        l.captionX = w - 23 * u
        l.captionY = 19.5f * u
        l.captionPitch = TextFit.pitch(floor)
        l.headed = true
        l.headingSize = floor
        l.headingY = closedHeadingY(u, floor)
        l.list = list
        l.listPitch = close(listSize)
        l.listFirst = maxOf(l.headingY + PixelFont.scaleOf(floor), 19.5f * u + (l.caption.lines - 1) * TextFit.pitch(floor) + lh(floor) * 4 / 14) + 0.5f * u + lh(listSize) * 10 / 14
        l.fineSize = floor
        l.finePitch = close(floor)
        l.fine = separate.flatMap { TextFit.wrap(it, floor, room, 8, m) ?: listOf(it) }
        l.fineFirst = l.listFirst + (listCount - 1) * l.listPitch + lh(listSize) * 4 / 14 + 0.5f * u + lh(floor) * 10 / 14
        l.ask = askFit(floor, room, floor, true, m)!!
        val priceLow = priceLow()
        l.priceY = priceLow
        l.price = price
        l.priceSize = priceSize
        l.askLast = priceLow - priceUp - lh(priceSize) * 10 / 14 - lh(floor) * 4 / 14 - 0.6f * u
        l.askFirst = l.askLast - (l.ask.lines - 1) * close(floor)
        l.light = light
        l.room = room
        return l
    }

    /**
     * The paywall's ASK line at [size] (#31 review): one line when it fits [room], else broken only at sentence
     * ends ("A one-time purchase. Ask a grown-up first." over "No ads, no subscription."); else null, so the
     * caller tries a step smaller, or, when [last], as [TextFit.fit].
     */
    private fun askFit(size: Float, room: Float, floor: Float, last: Boolean, measure: TextMeasure = BOLD): TextFit.Fit? {
        val ask = FullFlightRules.ASK_LINE
        if (measure(ask, size) <= room) return TextFit.Fit(ask, null, size, false, false)
        val lines = TextFit.sentences(ask, size, room, 2, measure)
        if (lines != null && lines.size == 2) return TextFit.Fit(lines[0], lines[1], size, false, false)
        return if (last) TextFit.fit(ask, size, room, floor, measure) else null
    }

    /**
     * RESTORE's caption beside its button (#161): at [size], on one line or two, in the room between the title
     * (centred) and the button's left edge (34 units from the right), a unit clear of each; null when it doesn't fit.
     */
    private fun captionBeside(w: Float, u: Float, size: Float, measure: TextMeasure): TextFit.Fit? {
        val room = w - 35 * u - (w / 2 + BOLD(Text["paywall_title"], 9 * u) / 2 + u)
        val lines = TextFit.wrap(FullFlightRules.RESTORE_CAPTION, size, room, 2, measure) ?: return null
        return TextFit.Fit(lines[0], lines.getOrNull(1), size, false, false)
    }

    /**
     * The paywall's heading closed up under the title (FULL FLIGHT, baseline 15 units), at [size]: both are
     * capitals, so nothing hangs under the title's baseline but its rim.
     */
    private fun closedHeadingY(u: Float, size: Float): Float =
        15 * u + PixelFont.scaleOf(9 * u) + 0.5f * u + PixelFont.lineHeight(size) * 10 / 14
}
