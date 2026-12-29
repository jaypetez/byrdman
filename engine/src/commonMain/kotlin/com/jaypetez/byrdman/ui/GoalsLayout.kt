package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.draw.PixelFont

/**
 * Where things go on the Goals screen (pure Kotlin, so tests can check that everything fits on
 * 16:9 and 4:3 screens). [buttons] are tappable; [cells] are the cards the renderer fills in.
 */
object GoalsLayout {
    /** "event": the seasonal event's three missions (or, between events, when they come). */
    val TABS = listOf("missions", "event", "achievements", "stats")

    /**
     * Whether a toast can be seen on [screen]: not over the Goals, Settings and Shop headers (Goals
     * and the shop show the wallet anyway), nor while a tutorial prompt and its skip button are up.
     * Toasts only age while shown.
     */
    fun toastShown(screen: Screen, tutorialOn: Boolean) =
        screen !is Screen.Goals && screen !is Screen.Settings && screen !is Screen.Shop && !tutorialOn &&
            // The glimpse of World 3 (#277) is a short look, nothing over it: its toasts wait for the next screen.
            screen !is Screen.Glimpse

    /** The title's wallet, bottom right under SHOP: not a button, but toasts keep clear of it too. */
    fun titleWallet(w: Float, h: Float): Button {
        val u = h / 100f
        return Button("wallet", w - 30 * u, 90 * u, w - 2 * u, 98 * u, enabled = false)
    }

    /** The results screen's "+N more: see GOALS" line: its baseline, in units of h/100, and its text size. */
    const val RESULTS_FOOTER_Y = 93f
    const val RESULTS_FOOTER_SIZE = 3f

    /** The results' wallet line ("+N coins  •  wallet W"): its baseline and text size, in units of h/100. */
    const val RUN_HEADER_Y = 60f
    const val RUN_HEADER_SIZE = 3.5f

    /**
     * The results screen's "+N more: see GOALS" line (and the finale's credits under it): not a
     * button, but a toast keeps clear of it (issue #94). From a little above the line's glyphs to
     * the screen's foot (the credits' line at 97), across the screen.
     */
    fun resultsFooter(w: Float, h: Float): Button {
        val u = h / 100f
        return Button("resultsFooter", 4 * u, (RESULTS_FOOTER_Y - RESULTS_FOOTER_SIZE - 0.5f) * u, w - 4 * u, 99 * u, enabled = false)
    }

    /**
     * Everything a toast on [menu]'s screen must not cover: its buttons, on the title the wallet,
     * on the results the "+N more" footer, and, while a stage waits for its first tap, the start
     * screen's title and controls [ready], and while a ride's prompt is up, its panel
     * [ridePrompt] ([RidePrompt.panel]).
     */
    fun toastAvoids(menu: Menu, w: Float, h: Float, ready: ReadyLayout.Ready? = null, ridePrompt: Button? = null): List<Button> =
        menu.layout(w, h) +
            (if (menu.screen == Screen.Title) listOf(titleWallet(w, h)) else emptyList()) +
            (if (menu.screen is Screen.Results) listOf(resultsFooter(w, h)) else emptyList()) +
            // Paused: the HUD stays visible behind the dim (issue #95).
            (if ((menu.screen as? Screen.Playing)?.paused == true) menu.hudUnit(h).let { s -> listOf(HudLayout.leftColumn(w, h, s), HudLayout.rightColumn(w, h, s)) } else emptyList()) +
            (if (ready != null && menu.screen is Screen.Playing) listOf(ready.title, ready.panel) else emptyList()) +
            (if (ridePrompt != null && menu.screen is Screen.Playing) listOf(ridePrompt) else emptyList())

    /**
     * Where a toast [toastW] wide goes: under the pause button while playing, else near the bottom,
     * and in any case clear of every button in [buttons] (the first free spot from a few tries).
     *
     * When no try has room for it at that width (the title on an event day: the event card at the
     * right edge, issue #106), it narrows to the widest gap between the buttons in any try's row
     * (the first such row on a tie, the leftmost gap in a row), centred as near the middle as that
     * gap allows. The box is then narrower than [toastW] and the renderer fits the text to it
     * ([toastTextSize]). The widest gap is taken even when it can't hold the line at the
     * [TextFit.MIN_UNITS] floor ([toastFloorWidth]; square screens such as 1080x1080 and the
     * Fold's 2208x1840 with a long achievement): no clear spot holds more text, and covering the
     * wallet or a button is worse than small text for the few seconds a toast is up. Only a gap
     * narrower than [minW] ([toastMinWidth]: the line at the font's smallest step, below which the
     * text would be cut) is refused; with no gap that wide the toast keeps the old spot at full
     * width, over a button. Of the real toast lines on the event-day title that happens only on
     * screens narrower than 854x480: at 800x480 for [Menu.LAPSED], at 640x480 for three lines.
     *
     * Allocates only the box it returns: the renderer calls it every frame a toast is up.
     */
    fun toastBox(buttons: List<Button>, w: Float, h: Float, toastW: Float, playing: Boolean, minW: Float = 0f): Button {
        val u = h / 100f
        val tw = minOf(toastW, w - 8 * u)
        val tries = if (playing) TRIES_PLAYING else TRIES_MENU
        val left = w / 2 - tw / 2
        val right = w / 2 + tw / 2
        for (top in tries) {
            val y0 = top * u
            val y1 = (top + 7) * u
            if (y1 <= h && clear(buttons, left, y0, right, y1)) return Button("toast", left, y0, right, y1, enabled = false)
        }
        // No row has room at full width: the widest gap in a row, within the screen's 4u margins.
        val lo = 4 * u
        val hi = w - 4 * u
        var bestW = 0f
        var bestFrom = 0f
        var bestEnd = 0f
        var bestTop = 0f
        for (top in tries) {
            val y0 = top * u
            val y1 = (top + 7) * u
            if (y1 > h) continue
            // A gap starts at the left margin or at the right edge of a button in the row, where no
            // other button in the row goes on, and ends at the next left edge (or the right margin).
            for (i in -1 until buttons.size) {
                val from = if (i < 0) lo else buttons[i].let { b -> if (inRow(b, y0, y1)) maxOf(lo, b.right) else -1f }
                if (from < 0f) continue
                var end = hi
                var covered = false
                for (j in buttons.indices) {
                    val b = buttons[j]
                    if (!inRow(b, y0, y1)) continue
                    if (b.left <= from && from < b.right) covered = true
                    if (b.left >= from && b.left < end) end = b.left
                }
                val wide = minOf(tw, end - from)
                if (covered || wide <= 0f) continue
                // Wider wins; on a tie, the earlier row, and in the same row the gap further left.
                if (wide > bestW || (wide == bestW && top == bestTop && from < bestFrom)) {
                    bestW = wide
                    bestFrom = from
                    bestEnd = end
                    bestTop = top
                }
            }
        }
        if (bestW <= 0f || bestW < minW) {
            val top = if (playing) 15f else 88f
            return Button("toast", left, top * u, right, (top + 7) * u, enabled = false)
        }
        val x = maxOf(bestFrom, minOf(w / 2 - bestW / 2, bestEnd - bestW))
        return Button("toast", x, bestTop * u, x + bestW, (bestTop + 7) * u, enabled = false)
    }

    /** The rows a toast tries, in order (units of h/100, its top): while playing, and on the menus. */
    private val TRIES_PLAYING = floatArrayOf(15f, 88f) + FloatArray(14) { it * 7f }
    private val TRIES_MENU = floatArrayOf(88f, 2f, 15f) + FloatArray(14) { it * 7f }

    /** [b] reaches into the row from [y0] to [y1]. */
    private fun inRow(b: Button, y0: Float, y1: Float) = y0 < b.bottom && b.top < y1

    /** No button in [buttons] overlaps the box [left], [top], [right], [bottom]. */
    private fun clear(buttons: List<Button>, left: Float, top: Float, right: Float, bottom: Float): Boolean {
        for (i in buttons.indices) {
            val b = buttons[i]
            if (left < b.right && b.left < right && top < b.bottom && b.top < bottom) return false
        }
        return true
    }

    /**
     * The toast's text size: [asked], or the whole pixel-font step that fits a line [measured] wide
     * at [asked] in the room less 3u of padding each side ([PixelFont.fit]). The room is [toastW],
     * the width the renderer asked for, unless [box] came back narrower ([toastBox] on an event
     * day): a box built as w/2 - tw/2 to w/2 + tw/2 is a hair narrower than tw in floats, and
     * fitting to that dropped a whole step on ordinary screens (1024x768, the iPads; #112 review).
     */
    fun toastTextSize(asked: Float, measured: Float, toastW: Float, box: Button, u: Float): Float {
        val boxW = box.right - box.left
        val room = if (boxW >= toastW - FLOAT_SLACK) toastW else boxW
        return PixelFont.fit(asked, measured, room - 6 * u)
    }

    /** How much narrower than asked a box can come back from float rounding alone, in pixels. */
    private const val FLOAT_SLACK = 0.01f

    /**
     * The narrowest toast that holds a line [measured] wide at [asked] without cutting it: the line
     * at the pixel font's smallest step (its width goes with the step), plus the 3u of padding each side.
     */
    fun toastMinWidth(asked: Float, measured: Float, u: Float): Float =
        measured / PixelFont.scaleOf(asked) + 6 * u

    /**
     * The narrowest toast that holds a line [measured] wide at [asked] at the [TextFit.MIN_UNITS]
     * floor every other fitted line keeps (or at [asked], when that is the floor's step or below),
     * plus the 3u of padding each side. [toastBox] goes below it only when no clear gap holds it.
     */
    fun toastFloorWidth(asked: Float, measured: Float, u: Float): Float {
        val s0 = PixelFont.scaleOf(asked)
        val floor = minOf(s0, PixelFont.scaleOf(PixelFont.atLeast(TextFit.MIN_UNITS * u)))
        return measured * floor / s0 + 6 * u
    }

    /** The GOALS button on the title screen, top left (settings is top right). */
    fun titleButton(u: Float) = Button("goals", 4 * u, 4 * u, 30 * u, 16 * u, label = Text["goals_title"])

    /**
     * BACK, the tabs, and on the achievements tab its pager (issue #133): "<" and ">" in the shop's
     * bottom band, either side of the "n / N" label ([pagerLabel]). "<" is left out on the first
     * page and ">" on the last.
     */
    fun buttons(w: Float, h: Float, tab: String? = null, page: Int = 0, reroll: Boolean = false): List<Button> {
        val u = h / 100f
        val tabGap = 3 * u
        val tabW = minOf(34 * u, (w - 8 * u - (TABS.size - 1) * tabGap) / TABS.size)
        val left = w / 2 - (TABS.size * tabW + (TABS.size - 1) * tabGap) / 2
        val pager = if (tab == "achievements") {
            val p = page.coerceIn(0, ACHIEVEMENT_PAGES.size - 1)
            listOfNotNull(
                if (p > 0) Button(PREV, w / 2 - PAGER_HALF * u, ShopLayout.PAGER_TOP * u, w / 2 - (PAGER_HALF - PAGER_ARROW) * u, ShopLayout.PAGER_BOTTOM * u, label = "<") else null,
                if (p < ACHIEVEMENT_PAGES.size - 1) Button(NEXT, w / 2 + (PAGER_HALF - PAGER_ARROW) * u, ShopLayout.PAGER_TOP * u, w / 2 + PAGER_HALF * u, ShopLayout.PAGER_BOTTOM * u, label = ">") else null,
            )
        } else {
            emptyList()
        }
        return listOf(Button("back", 4 * u, 4 * u, 22 * u, 16 * u)) + TABS.mapIndexed { i, t ->
            val x = left + i * (tabW + tabGap)
            Button("goals:$t", x, 20 * u, x + tabW, 30 * u, label = Text["goals_tab_$t"])
        } + pager + if (tab == "missions" && reroll) rerollButtons(w, h) else emptyList()
    }

    /** The free daily reroll's buttons: "reroll:0" to "reroll:2", each swaps that slot's mission. */
    const val REROLL = "reroll:"

    /** The reroll button's label: short, a verb a child knows. */
    val REROLL_LABEL get() = Text["goals_swap"]

    /** The reroll button's width and its gap from its card, in units of h/100. */
    private const val SWAP_W = 15f
    private const val SWAP_GAP = 2f

    /**
     * The missions tab's cards (with room on their right for the reroll buttons, there or not, so
     * the cards don't move when the day's reroll is used) and the reroll buttons beside them.
     */
    private fun missionRow(w: Float, h: Float): Triple<Float, Float, Float> {
        val u = h / 100f
        val total = minOf((120 + SWAP_GAP + SWAP_W) * u, w - 8 * u)
        val left = w / 2 - total / 2
        val cardW = total - (SWAP_GAP + SWAP_W) * u
        return Triple(left, cardW, u)
    }

    private fun rerollButtons(w: Float, h: Float): List<Button> {
        val (left, cardW, u) = missionRow(w, h)
        return cells("missions", w, h).mapIndexed { i, card ->
            val x = left + cardW + SWAP_GAP * u
            Button("$REROLL$i", x, card.top + 3 * u, x + SWAP_W * u, card.bottom - 3 * u, label = REROLL_LABEL)
        }
    }

    /** The achievements pager's buttons. */
    const val PREV = "goalsPrev"
    const val NEXT = "goalsNext"

    /** The pager's half-width and each arrow's width, in units of h/100: the "n / N" label sits between. */
    private const val PAGER_HALF = 30f
    private const val PAGER_ARROW = 14f

    /** The label between the arrows: "2 / 5". */
    fun pagerLabel(page: Int) = "${page.coerceIn(0, ACHIEVEMENT_PAGES.size - 1) + 1} / ${ACHIEVEMENT_PAGES.size}"

    /** The pager label's baseline and text size (units of h/100), centred between the arrows. */
    const val PAGER_LABEL_Y = 94.6f
    const val PAGER_LABEL_SIZE = 4.5f

    /** Badges on a page of the achievements tab: 4 across, 2 down (owner decision, #133). */
    const val PAGE_COLUMNS = 4
    const val PAGE_ROWS = 2
    const val PAGE_SIZE = PAGE_COLUMNS * PAGE_ROWS

    /**
     * The world a badge belongs to, for grouping pages: [FullFlightRules.WORLD_ACHIEVEMENTS] (World 2
     * and up), plus Training's and World 1's own. A badge with none is a general one.
     */
    val ACHIEVEMENT_WORLD: Map<String, Int> = FullFlightRules.WORLD_ACHIEVEMENTS + mapOf("training3" to 0, "meadow3" to 1, "crow" to 1)

    /**
     * The achievements tab's pages (issue #133): each a list of indices into [Goals.ACHIEVEMENTS],
     * at most [PAGE_SIZE] long. General badges first, in list order; then each world's badges
     * together, world by world, so a world's pair (its 3-star badge and its boss) never splits
     * across pages: a world that doesn't fit on the page starts the next one. Ids, and so save
     * bits, are unchanged: only the order shown is.
     */
    val ACHIEVEMENT_PAGES: List<List<Int>> by lazy {
        val all = Goals.ACHIEVEMENTS.withIndex()
        val general = all.filter { it.value.id !in ACHIEVEMENT_WORLD }.map { listOf(it.index) }
        val worlds = all.filter { it.value.id in ACHIEVEMENT_WORLD }
            .groupBy { ACHIEVEMENT_WORLD.getValue(it.value.id) }
            .toSorted().values.map { group -> group.map { it.index } }
        val pages = ArrayList<MutableList<Int>>()
        for (group in general + worlds) {
            val last = pages.lastOrNull()
            if (last == null || last.size + group.size > PAGE_SIZE) pages += group.toMutableList() else last += group
        }
        pages
    }

    /**
     * Where a badge card's lines go (issue #133), worked out from the card's own height so every
     * line sits inside it: the name, the description over up to two lines, the "FULL FLIGHT" tag
     * in a slot of its own ([tag], issue #167 left it on the reward line), and the reward line.
     * Text baselines and sizes are in pixels.
     */
    class BadgeSlots(
        val name: Line,
        val description: List<Line>,
        /** The tag's dark strip (with a small lock and "FULL FLIGHT" in [tagText]). */
        val tag: Button,
        val tagText: Line,
        val reward: Line,
    ) {
        val lines get() = listOf(name) + description + listOf(tagText, reward)
    }

    /**
     * What a badge's own tag strip says ([BadgeSlots.tag]): [FullFlightRules.TAG] for a badge of a world
     * that needs Full Flight, without it ([FullFlightRules.achievementTagged]); null (no strip) otherwise.
     * An earned badge isn't drawn with one (#192).
     */
    fun badgeTag(id: String, fullFlight: Boolean): String? = if (FullFlightRules.achievementTagged(id, fullFlight)) FullFlightRules.BADGE_TAG else null

    /** A line of text: its baseline and its text size, in pixels. */
    data class Line(val baseline: Float, val size: Float)

    /** How far glyphs reach above the baseline and below it, per unit of text size (generous: accents and descenders). */
    const val ASCENT = 0.93f
    const val DESCENT = 0.24f

    fun badgeSlots(card: Button): BadgeSlots {
        val ch = card.bottom - card.top
        fun at(f: Float) = card.top + f * ch
        val inset = 0.04f * ch
        val tag = Button("tag", card.left + inset, at(0.635f), card.right - inset, at(0.8f), enabled = false)
        return BadgeSlots(
            name = Line(at(0.25f), 0.14f * ch),
            description = listOf(Line(at(0.42f), 0.12f * ch), Line(at(0.565f), 0.12f * ch)),
            tag = tag,
            tagText = Line(at(0.765f), 0.11f * ch),
            reward = Line(at(0.94f), 0.12f * ch),
        )
    }

    /**
     * A badge card's lines as drawn (#31), on a card whose top left is (0, 0): the name's [nameLines] (one,
     * or two when it is too wide), the description's [lines], the tag strip [tag] with its words' baseline
     * (null: no tag), and the reward line [reward] centred on [rewardX]. Each group's first baseline, and each
     * line's distance below it ([nameDrops], [drops]): one [pitch] of its size a line, or more where accents
     * reach higher (#169). [nameBold] and [bold]: the Bold face, else the narrower Regular.
     */
    class BadgeCard(
        val nameLines: List<String>, val nameSize: Float, val nameBold: Boolean, val nameBaseline: Float, val nameDrops: List<Float>,
        val lines: List<String>, val size: Float, val bold: Boolean, val baseline: Float, val drops: List<Float>,
        val tag: Button?, val tagSize: Float, val tagBaseline: Float,
        val rewardSize: Float, val rewardBaseline: Float, val rewardX: Float,
        /** The reward line's text, as asked for: kept here so the renderer formats it once per layout, not per frame. */
        val reward: String,
        /** #76: false when the tag strip beside the reward holds only its lock (no room for its word). */
        val tagWords: Boolean = true,
    )

    /** An earned badge's tick: its margin from the card's bottom-left corner (units). */
    const val TICK_MARGIN = 1.2f

    /** The tick's size across, in pixels, where no line is in its way. */
    private fun badgeTickSize(card: Button, u: Float) = minOf((card.bottom - card.top) * Cues.TICK_SHARE, Cues.TICK_MAX * u)

    /**
     * The tick's size across on [card] (its top left at (0, 0)) as [laid] out: smaller where the description's last line
     * reaches down into its corner (nearly square screens, #192). [measure] is the description's face.
     */
    fun badgeTickSize(card: Button, u: Float, laid: BadgeCard, measure: TextMeasure): Float {
        val full = badgeTickSize(card, u)
        val last = laid.lines.lastOrNull() ?: return full
        val pixel = PixelFont.scaleOf(laid.size)
        if ((card.right - measure(last, laid.size)) / 2 - 2 * pixel >= TICK_MARGIN * u + full) return full
        // The line's ink and rim, and a font pixel's gap.
        val foot = laid.baseline + laid.drops.last() + (PixelFont.lineBelow(if (laid.bold) PixelFont.BOLD else PixelFont.REGULAR, last) + 2) * pixel
        return minOf(full, card.bottom - TICK_MARGIN * u - foot)
    }

    /**
     * Whether an earned badge's reward line can say DONE beside its tick (#192): whether the longest one clears it, so
     * a screen's badges all say it or none does. Where none does, the tick alone says it: an 854-wide phone, 4:3, and
     * 1080 pixels at the bigger TEXT SIZEs (measured at the size asked for, though a crowded card may draw it smaller).
     */
    fun doneFits(card: Button, u: Float, scale: Float, bold: TextMeasure): Boolean {
        val size = maxOf(PixelFont.atLeast(TextFit.MIN_UNITS * u), PixelFont.sizeOf(PixelFont.scaleOf(TextFit.scaled(badgeSlots(card).reward.size, scale, u))))
        val wide = Goals.ACHIEVEMENTS.maxOf { bold(FullFlightRules.achievementReward(it.reward, true), size) }
        val tick = card.left + TICK_MARGIN * u + badgeTickSize(card, u)
        return (card.left + card.right - wide) / 2 - 2 * PixelFont.scaleOf(size) >= tick
    }

    /** From one line's baseline to the next at [size] in the pixel font: its drawn height and a font pixel. */
    fun pitch(size: Float): Float = PixelFont.lineHeight(size) + PixelFont.scaleOf(size)

    /** The tag strip's gap above and below its words, and either side of its lock and words (units). */
    const val TAG_PAD = 0.15f
    const val TAG_SIDE = 0.3f

    /** The tag strip's lock, as a share of the strip's height, and its gap from the words (units). */
    const val TAG_LOCK = 0.8f
    const val TAG_LOCK_GAP = 0.6f

    /** The gap between the tag strip and the reward beside it (units). */
    private const val BESIDE_GAP = 0.6f

    /** The card's margin above its first line and below its last (units). */
    private const val CARD_MARGIN = 0.25f

    /**
     * Lays out badge card [card] (#31) as a stack, top to bottom: the [name], the description [text], the
     * tag strip saying [tag] (null: none) and the [reward] line, each line [PixelFont.lineHeight] tall
     * (the rim included) and a font pixel from the next, so no two lines overlap and none leaves the
     * card. Sizes are asked from [badgeSlots] at the menu text [scale] ([TextFit.scaled]), in whole
     * pixel-font steps. When the stack is too tall or a line too wide, in turn: the tag strip moves onto
     * the reward's row, beside it; the description steps down to the floor; everything goes to the floor;
     * the description, then the name too, takes the narrower Regular face ([light]); a world's name
     * (joined by [Words.NO_BREAK]) may break; and last, the description keeps the lines there is room
     * for, the last cut short with an ellipsis; and when not even one line fits (#76: a locked badge with a
     * two-line name at 854 x 480), the tag strip beside the reward holds its lock alone ([BadgeCard.tagWords]).
     * Each line is as tall as its own ink ([PixelFont.lineHeight] of the line): an English line a capital and a
     * descender, a line with accented capitals taller (#169), so a translation's lines stack clear of each other too.
     */
    fun badgeCard(card: Button, u: Float, scale: Float, name: String, text: String, tag: String?, reward: String, bold: TextMeasure, light: TextMeasure): BadgeCard {
        val slots = badgeSlots(card)
        val floor = PixelFont.atLeast(TextFit.MIN_UNITS * u)
        fun whole(size: Float) = maxOf(floor, PixelFont.sizeOf(PixelFont.scaleOf(TextFit.scaled(size, scale, u))))
        val room = card.right - card.left - 2 * u
        val cx = (card.left + card.right) / 2
        val top = card.top + CARD_MARGIN * u
        val avail = card.bottom - CARD_MARGIN * u - top
        val nameAsked = whole(slots.name.size)
        val descAsked = whole(slots.description.first().size)
        val tagAsked = whole(slots.tagText.size)
        val rewardAsked = whole(slots.reward.size)

        fun lines(s: String, size: Float, m: TextMeasure, most: Int): List<String> = wrap(s, room, most) { m(it, size) }
        fun fits(ls: List<String>, size: Float, m: TextMeasure) = ls.all { m(it, size) <= room }
        fun face(b: Boolean) = if (b) PixelFont.BOLD else PixelFont.REGULAR
        // Lines stacked a font pixel apart, each as tall as its ink: n lines of English are n line heights.
        fun height(ls: List<String>, size: Float, b: Boolean): Float {
            if (ls.isEmpty()) return 0f
            var sum = (ls.size - 1) * PixelFont.scaleOf(size).toFloat()
            for (l in ls) sum += PixelFont.lineHeight(face(b), l, size)
            return sum
        }
        // The first line's ink (the rim included) above its baseline: a capital's for English.
        fun rise(ls: List<String>, size: Float, b: Boolean) =
            ((PixelFont.lineAbove(face(b), ls.firstOrNull() ?: "") + 1) * PixelFont.scaleOf(size)).toFloat()
        // Each line's distance below the first's baseline: one [pitch] a line for English, more where accents reach higher.
        fun drops(ls: List<String>, size: Float, b: Boolean): List<Float> {
            val s = PixelFont.scaleOf(size)
            val out = ArrayList<Float>(ls.size)
            var d = 0
            for (i in ls.indices) {
                if (i > 0) d += (PixelFont.lineBelow(face(b), ls[i - 1]) + 1 + 1 + PixelFont.lineAbove(face(b), ls[i]) + 1) * s
                out += d.toFloat()
            }
            return out
        }
        // The strip as tall as its words' ink (a capital's for English; more for an accented tag, #169).
        fun stripHeight(size: Float) = PixelFont.lineHeight(PixelFont.BOLD, tag ?: "", size) + 2 * TAG_PAD * u
        fun stripWidth(size: Float, iconOnly: Boolean = false) =
            if (iconOnly) TAG_LOCK * stripHeight(size) + 2 * TAG_SIDE * u else TAG_LOCK * stripHeight(size) + TAG_LOCK_GAP * u + bold(tag ?: "", size) + 2 * TAG_SIDE * u
        fun tagCap(size: Float) = ((PixelFont.lineAbove(PixelFont.BOLD, tag ?: "") + 1) * PixelFont.scaleOf(size)).toFloat()

        // One try: null when a line is too wide or the stack too tall ([cut]: the description is cut to fit instead).
        fun attempt(nameSize: Float, nameBold: Boolean, size: Float, descBold: Boolean, breakNames: Boolean, tagSize: Float, rewardSize: Float, besideReward: Boolean, cut: Boolean, iconOnly: Boolean = false, drop: Boolean = false): BadgeCard? {
            val nm = if (nameBold) bold else light
            val dm = if (descBold) bold else light
            var names = lines(name, nameSize, nm, 2)
            if (!fits(names, nameSize, nm)) {
                if (!cut) return null
                names = names.map { TextFit.cut(it, nameSize, room, nm) }
            }
            val rewardWide = bold(reward, rewardSize)
            // The reward's ink above its baseline, the rim included: a capital's for English.
            val rewardCap = ((PixelFont.lineAbove(PixelFont.BOLD, reward) + 1) * PixelFont.scaleOf(rewardSize)).toFloat()
            // The tag beside the reward: the two side by side, centred.
            if (tag != null && besideReward && stripWidth(tagSize, iconOnly) + BESIDE_GAP * u + rewardWide > room) return null
            // A strip across the card whose words don't fit it (#169: a longer language) holds its lock alone instead.
            if (tag != null && !besideReward && !iconOnly) {
                val inset = 0.04f * (card.bottom - card.top)
                val words = card.right - card.left - 2 * inset - TAG_LOCK * stripHeight(tagSize) - TAG_LOCK_GAP * u - 2 * TAG_SIDE * u
                if (bold(tag, tagSize) > words + 0.5f) return null
            }
            val tagRow = if (tag == null || besideReward) 0f else stripHeight(tagSize)
            val rewardTall = PixelFont.lineHeight(PixelFont.BOLD, reward, rewardSize)
            val lastRow = if (tag != null && besideReward) maxOf(stripHeight(tagSize), rewardTall) else rewardTall
            val fixed = height(names, nameSize, nameBold) + tagRow + lastRow
            var groups = if (tag != null && !besideReward) 4 else 3
            // Each gap between groups at least a font pixel of the biggest size.
            val gap = PixelFont.scaleOf(maxOf(nameSize, size, rewardSize, tagSize)).toFloat()
            val words = if (breakNames) text.replace(Words.NO_BREAK, ' ') else text
            var desc = lines(words, size, dm, 8)
            if (cut) {
                // The description's first [n] lines, the last cut short when there is more.
                fun kept(n: Int): List<String> {
                    if (n >= desc.size) return desc.map { TextFit.cut(it, size, room, dm) }
                    val k = lines(words, size, dm, n)
                    return (k.take(n - 1) + TextFit.cut(k[n - 1], size, room, dm)).map { TextFit.cut(it, size, room, dm) }
                }
                var n = desc.size
                while (n > 1 && fixed + (groups - 1) * gap + height(kept(n), size, descBold) > avail) n--
                desc = kept(n)
                // #76: not even one line fits: another layout is tried (the tag's lock alone beside the reward). Only
                // the very last resort, [drop], lets the description go (no badge needs it: `TextLayoutTest`).
                if (fixed + (groups - 1) * gap + height(desc.take(1), size, descBold) > avail) {
                    if (!drop) return null
                    desc = emptyList()
                    groups--
                }
            } else if (!fits(desc, size, dm)) return null
            val used = fixed + (groups - 1) * gap + if (desc.isEmpty()) 0f else height(desc, size, descBold)
            if (used > avail && !cut) return null
            // What room is left, shared out evenly above, between and below the groups.
            val spare = maxOf(0f, avail - used) / (groups + 1)
            var y = top + spare
            val nameBase = y + rise(names, nameSize, nameBold)
            y += height(names, nameSize, nameBold) + gap + spare
            val descBase = y + rise(desc, size, descBold)
            if (desc.isNotEmpty()) y += height(desc, size, descBold) + gap + spare
            var strip: Button? = null
            var tagBase = 0f
            var rewardX = cx
            val rewardBase: Float
            if (tag != null && besideReward) {
                val sw = stripWidth(tagSize, iconOnly)
                val left = cx - (sw + BESIDE_GAP * u + rewardWide) / 2
                val sTop = y + (lastRow - stripHeight(tagSize)) / 2
                strip = Button("tag", left, sTop, left + sw, sTop + stripHeight(tagSize), enabled = false)
                tagBase = sTop + TAG_PAD * u + tagCap(tagSize)
                rewardX = left + sw + BESIDE_GAP * u + rewardWide / 2
                rewardBase = y + (lastRow - rewardTall) / 2 + rewardCap
            } else {
                if (tag != null) {
                    val inset = 0.04f * (card.bottom - card.top)
                    strip = Button("tag", card.left + inset, y, card.right - inset, y + stripHeight(tagSize), enabled = false)
                    tagBase = y + TAG_PAD * u + tagCap(tagSize)
                    y += stripHeight(tagSize) + gap + spare
                }
                rewardBase = y + rewardCap
            }
            return BadgeCard(names, nameSize, nameBold, nameBase, drops(names, nameSize, nameBold), desc, size, descBold, descBase, drops(desc, size, descBold), strip, tagSize, tagBase, rewardSize, rewardBase, rewardX, reward, !iconOnly)
        }

        fun either(nameSize: Float, nameBold: Boolean, size: Float, descBold: Boolean, breakNames: Boolean, tagSize: Float, rewardSize: Float, cut: Boolean = false) =
            attempt(nameSize, nameBold, size, descBold, breakNames, tagSize, rewardSize, false, cut)
                ?: if (tag != null) attempt(nameSize, nameBold, size, descBold, breakNames, tagSize, rewardSize, true, cut) else null

        // The last resort: cut to fit, the tag beside the reward when it goes there (a row saved), else on its own;
        // else (#76: a two-line name at 854 x 480) the tag's lock alone beside the reward, so a description line stays.
        fun cutDown(nameBold: Boolean): BadgeCard? =
            (if (tag != null) attempt(floor, nameBold, floor, false, true, floor, floor, true, true) else null)
                ?: attempt(floor, nameBold, floor, false, true, floor, floor, false, true)
                ?: if (tag != null) attempt(floor, nameBold, floor, false, true, floor, floor, true, true, iconOnly = true) else null

        var size = descAsked
        while (true) {
            either(nameAsked, true, size, true, false, tagAsked, rewardAsked)?.let { return it }
            if (size <= floor) break
            size = maxOf(floor, PixelFont.sizeOf(PixelFont.scaleOf(size) - 1))
        }
        return either(floor, true, floor, true, false, floor, floor)
            ?: either(floor, true, floor, false, false, floor, floor)
            ?: either(floor, true, floor, false, true, floor, floor)
            ?: either(floor, false, floor, false, true, floor, floor)
            ?: cutDown(true)?.takeIf { it.nameLines.none { l -> l.endsWith(TextFit.ELLIPSIS) } }
            ?: cutDown(false)
            // The very last resort: no description; the tag beside the reward, or its lock alone, before a row of its own.
            ?: (if (tag != null) attempt(floor, false, floor, false, true, floor, floor, true, true, drop = true) else null)
            ?: (if (tag != null) attempt(floor, false, floor, false, true, floor, floor, true, true, iconOnly = true, drop = true) else null)
            ?: attempt(floor, false, floor, false, true, floor, floor, false, true, drop = true)
            ?: attempt(floor, false, floor, false, true, floor, floor, false, true, iconOnly = true, drop = true)!!
    }

    /**
     * [text] split into at most [lines] lines of at most [room] pixels each, as [measure] measures
     * them, breaking between words: as few lines as fit. When even [lines] lines can't hold it, the
     * last line takes the rest (the renderer shrinks that one to fit).
     */
    fun wrap(text: String, room: Float, lines: Int, measure: (String) -> Float): List<String> {
        if (lines <= 1 || measure(text) <= room) return listOf(text)
        val words = text.split(' ')
        val out = ArrayList<String>()
        var i = 0
        while (i < words.size && out.size < lines - 1) {
            var line = words[i]
            i++
            while (i < words.size && measure("$line ${words[i]}") <= room) {
                line += " " + words[i]
                i++
            }
            out += line
        }
        if (i < words.size) out += words.subList(i, words.size).joinToString(" ")
        return out
    }

    /** Missions whose first part is too long on the smallest card (854x480 less a status bar, #147): their two parts. */
    private val SHORT_MISSIONS = listOf("mission_flawless", "mission_feather_set")

    /**
     * A mission's [text] in two parts, for a card too narrow for it on one row (#142): what to do, and the rest for the
     * note over the bar: "Get every big coin in a stage" and "one run"; "Finish 3 stages" and "in Buttercup
     * Meadows". [once]: all in one run, which the note always says.
     */
    fun missionParts(text: String, once: Boolean): Pair<String, String> {
        for (key in SHORT_MISSIONS) if (text == Text[key]) return Text["${key}_short"] to Text["${key}_note"]
        val paren = text.indexOf(" (")
        if (paren > 0) return text.substring(0, paren) to text.substring(paren + 2).removeSuffix(")")
        val place = text.lastIndexOf(" in ")
        if (place <= 0) return text to Text[if (once) "goal_one_run" else "goal_many_runs"]
        val rest = text.substring(place + 1)
        return text.substring(0, place) to if (once && Text["mission_one_run"] !in rest) Text.format("mission_note_one_run", rest) else rest
    }

    /**
     * The cards on [tab], in order: mission i, achievement i, or stat i. They are labels, not
     * buttons ([Button.enabled] is false), and their ids say what they show ("mission:0"). The
     * achievements tab shows the badges of [page] ([ACHIEVEMENT_PAGES]), each id naming its index
     * in [Goals.ACHIEVEMENTS] ("achievement:17").
     */
    fun cells(tab: String, w: Float, h: Float, page: Int = 0): List<Button> {
        val u = h / 100f
        val top = 34 * u
        val bottom = 95 * u
        val low = low(u)
        return when (tab) {
            "missions", "event" -> {
                val gap = 3 * u
                val cardH = (bottom - top - 2 * gap) / 3
                // Missions leave room on the right for the daily reroll (#156); the event tab is centred.
                val (left, cardW) = if (tab == "missions") missionRow(w, h).let { it.first to it.second } else minOf(120 * u, w - 8 * u).let { w / 2 - it / 2 to it }
                (0 until 3).map { i ->
                    val y = top + i * (cardH + gap)
                    Button("${if (tab == "event") "eventMission" else "mission"}:$i", left, y, left + cardW, y + cardH, enabled = false)
                }
            }
            "achievements" -> {
                // Always sized for a full page (two rows), above the pager's band.
                val ids = ACHIEVEMENT_PAGES[page.coerceIn(0, ACHIEVEMENT_PAGES.size - 1)]
                (if (low) grid("achievement", PAGE_SIZE, PAGE_COLUMNS, w, u, 31 * u, ShopLayout.PAGED_BOTTOM * u, 2 * u, byColumn = false, rowGap = u, most = w)
                else grid("achievement", PAGE_SIZE, PAGE_COLUMNS, w, u, top, ShopLayout.PAGED_BOTTOM * u, 2 * u, byColumn = false))
                    .take(ids.size)
                    .mapIndexed { k, b -> b.copy(id = "achievement:${ids[k]}") }
            }
            "stats" -> grid("stat", Stat.entries.size, 2, w, u, if (low) 31 * u else top, bottom, STAT_GAP * u, byColumn = true, rowGap = statRowGap(u))
            else -> emptyList()
        }
    }

    /**
     * On a phone 417 to 471 pixels tall (854 x 480 less its status bar, #189) the smallest text takes so much of a
     * card that a badge's name on two rows left none for its description, and a stat's row was lower than its line:
     * the badges take the room beside and over them, and the stats the room over them.
     */
    private fun low(u: Float) = PixelFont.atLeast(TextFit.MIN_UNITS * u) > 5.3f * u

    /** The gap between the stats tab's columns, and between its rows but on a [low] screen, in units of h/100. */
    private const val STAT_GAP = 0.6f

    /** The gap between the stats tab's rows, in pixels. */
    fun statRowGap(u: Float): Float = if (low(u)) STAT_GAP * u / 2 else STAT_GAP * u

    private fun grid(prefix: String, count: Int, cols: Int, w: Float, u: Float, top: Float, bottom: Float, gap: Float, byColumn: Boolean, rowGap: Float = gap, most: Float = 150 * u): List<Button> {
        val rows = (count + cols - 1) / cols
        val areaW = minOf(most, w - 8 * u)
        val cellW = (areaW - (cols - 1) * gap) / cols
        val cellH = (bottom - top - (rows - 1) * rowGap) / rows
        val left = w / 2 - areaW / 2
        return (0 until count).map { i ->
            // A list (stats) reads down each column; badges read across each row.
            val col = if (byColumn) i / rows else i % cols
            val row = if (byColumn) i % rows else i / cols
            val x = left + col * (cellW + gap)
            val y = top + row * (cellH + rowGap)
            Button("$prefix:$i", x, y, x + cellW, y + cellH, enabled = false)
        }
    }
}
