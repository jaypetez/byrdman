package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.PixelFont
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

class GoalsScreenTest {
    /** 16:9 and 4:3 phones and tablets. */
    private val sizes = listOf(1920f to 1080f, 1440f to 1080f, 2400f to 1080f, 1024f to 768f) + PlatformLayoutTest.TABLETS
    /** A day outside every seasonal event (Events.kt), so the title has no event card (#106). */
    private val NO_EVENT_DAY = LocalDate(2026, 3, 3)

    private fun Menu.tapButton(id: String, w: Float = 1920f, h: Float = 1080f) {
        val b = buttons(w, h).single { it.id == id }
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
    }

    private fun assertFits(what: String, all: List<Button>, w: Float, h: Float) {
        for (b in all) assertTrue("$what: ${b.id} on screen at ${w}x$h", b.top >= 0 && b.bottom <= h && b.left >= 0 && b.right <= w)
        for (i in all.indices) for (j in i + 1 until all.size) {
            val b = all[i]
            val o = all[j]
            assertFalse("$what: ${b.id} overlaps ${o.id} at ${w}x$h", b.left < o.right && o.left < b.right && b.top < o.bottom && o.top < b.bottom)
        }
    }

    @Test
    fun `goals opens from the title switches tabs and back returns to the title`() {
        val m = Menu(Content.default, Progress(), clock = { NO_EVENT_DAY })
        m.tapButton("goals")
        assertEquals(Screen.Goals("missions"), m.screen)
        for (t in GoalsLayout.TABS) {
            m.tapButton("goals:$t")
            assertEquals(Screen.Goals(t), m.screen)
        }
        m.tapButton("back")
        assertEquals(Screen.Title, m.screen)
        m.tapButton("goals")
        m.back()
        assertEquals("the Android back button too", Screen.Title, m.screen)
    }

    @Test
    fun `the title still fits with the goals button`() {
        for ((w, h) in sizes) {
            val m = Menu(Content.default, Progress(), clock = { NO_EVENT_DAY })
            assertFits("title", m.buttons(w, h), w, h)
        }
    }

    @Test
    fun `every goals tab fits on 16 by 9 and 4 by 3 cards and buttons apart`() {
        // And an 854 x 480 phone under its status bar, where the stats and badges start higher (#189).
        for ((w, h) in sizes + (854f to 456f) + (854f to 444f)) {
            val m = Menu(Content.default, Progress(), clock = { NO_EVENT_DAY })
            m.tapButton("goals", w, h)
            for (t in GoalsLayout.TABS) {
                m.tapButton("goals:$t", w, h)
                val cells = GoalsLayout.cells(t, w, h)
                val want = when (t) {
                    "missions", "event" -> 3
                    "achievements" -> GoalsLayout.ACHIEVEMENT_PAGES.first().size
                    else -> Stat.entries.size
                }
                assertEquals(t, want, cells.size)
                assertTrue("$t cards are labels", cells.none { it.enabled })
                assertFits(t, m.buttons(w, h) + cells, w, h)
                // Big enough to read: at least 4% of the height tall (the badges' text is checked line by line below).
                for (c in cells) assertTrue("$t ${c.id} tall enough", c.bottom - c.top >= 0.04f * h)
            }
        }
    }

    /** Phones (16:9, 20:9, 4:3) and tablets (16:10). */
    private val badgeSizes = listOf(1920f to 1080f, 1440f to 1080f, 2400f to 1080f, 1024f to 768f, 1280f to 800f, 2560f to 1600f)

    @Test
    fun `every badge's lines sit inside its own card apart on every page and screen - issue 133`() {
        for ((w, h) in badgeSizes) for (page in GoalsLayout.ACHIEVEMENT_PAGES.indices) {
            val m = Menu(Content.default, Progress(), clock = { NO_EVENT_DAY })
            m.press("goals")
            m.press("goals:achievements")
            repeat(page) { m.tapButton(GoalsLayout.NEXT, w, h) }
            assertEquals(Screen.Goals("achievements", page), m.screen)
            val cells = GoalsLayout.cells("achievements", w, h, page)
            assertFits("page $page", m.buttons(w, h) + cells, w, h)
            for (card in cells) {
                val s = GoalsLayout.badgeSlots(card)
                val where = "${w}x$h page $page ${card.id}"
                fun top(l: GoalsLayout.Line) = l.baseline - GoalsLayout.ASCENT * l.size
                fun bottom(l: GoalsLayout.Line) = l.baseline + GoalsLayout.DESCENT * l.size
                for (l in s.lines) assertTrue("$where: a line ($l) inside the card ${card.top}..${card.bottom}", top(l) >= card.top && bottom(l) <= card.bottom)
                // Top to bottom without touching: name, two description lines, the tag strip, the reward.
                val above = listOf(s.name) + s.description
                for (k in 1 until above.size) assertTrue("$where: line $k clear of the one above", top(above[k]) >= bottom(above[k - 1]))
                assertTrue("$where: the description clear of the tag", bottom(s.description.last()) <= s.tag.top)
                assertTrue("$where: the tag's words in its strip", top(s.tagText) >= s.tag.top && bottom(s.tagText) <= s.tag.bottom)
                assertTrue("$where: the reward under the tag, not on it (#233 left FULL FLIGHT on it)", top(s.reward) >= s.tag.bottom)
                assertTrue("$where: the tag inside the card", s.tag.left >= card.left && s.tag.right <= card.right)
                // Readable: the name at 3u or more, the rest at 2.6u or more (was 2.4u).
                val u = h / 100
                assertTrue("$where: name size", s.name.size >= 3 * u)
                for (l in s.description + s.reward + s.tagText) assertTrue("$where: text size ${l.size / u}u", l.size >= 2.6f * u)
            }
        }
    }

    @Test
    fun `38 badges make 5 pages of at most 8 each badge once with the arrows only where there is a page to go to - issue 133`() {
        val pages = GoalsLayout.ACHIEVEMENT_PAGES
        assertEquals(5, pages.size)
        for (p in pages) assertTrue("a page of ${p.size}", p.size in 1..GoalsLayout.PAGE_SIZE)
        assertEquals(Goals.ACHIEVEMENTS.indices.toList(), pages.flatten().sorted())
        val m = Menu(Content.default, Progress(), clock = { NO_EVENT_DAY })
        m.tapButton("goals")
        m.tapButton("goals:achievements")
        fun ids() = m.buttons(1920f, 1080f).map { it.id }
        assertFalse("no < on page 1", GoalsLayout.PREV in ids())
        assertEquals("1 / 5", GoalsLayout.pagerLabel(0))
        for (p in 1 until pages.size) {
            m.tapButton(GoalsLayout.NEXT)
            assertEquals(Screen.Goals("achievements", p), m.screen)
            assertTrue("< from page ${p + 1}", GoalsLayout.PREV in ids())
        }
        assertFalse("no > on the last page", GoalsLayout.NEXT in ids())
        assertEquals("5 / 5", GoalsLayout.pagerLabel(pages.size - 1))
        m.tapButton(GoalsLayout.PREV)
        assertEquals(Screen.Goals("achievements", pages.size - 2), m.screen)
        // Another tab, and back: page 1 again. Other tabs have no pager.
        m.tapButton("goals:stats")
        assertEquals(Screen.Goals("stats"), m.screen)
        assertTrue(ids().none { it == GoalsLayout.PREV || it == GoalsLayout.NEXT })
        m.tapButton("goals:achievements")
        assertEquals(Screen.Goals("achievements", 0), m.screen)
        // The cards say which badge they show, page by page.
        for (p in pages.indices) assertEquals(pages[p].map { "achievement:$it" }, GoalsLayout.cells("achievements", 1920f, 1080f, p).map { it.id })
    }

    @Test
    fun `a world's badges share a page general ones first - issue 133`() {
        val pages = GoalsLayout.ACHIEVEMENT_PAGES
        fun pageOf(id: String) = pages.indexOfFirst { p -> p.any { Goals.ACHIEVEMENTS[it].id == id } }
        val byWorld = Goals.ACHIEVEMENTS.filter { it.id in GoalsLayout.ACHIEVEMENT_WORLD }.groupBy { GoalsLayout.ACHIEVEMENT_WORLD.getValue(it.id) }
        assertEquals("Training and every world 1 to 10", (0..10).toList(), byWorld.keys.sorted())
        for ((world, badges) in byWorld) {
            assertEquals("world $world on one page", 1, badges.map { pageOf(it.id) }.distinct().size)
        }
        // Each world's pair together: its 3-star badge and its boss.
        assertEquals(pageOf("peak3"), pageOf("hawk"))
        assertEquals(pageOf("clock10"), pageOf("golden"))
        // General badges before any world's, worlds in order.
        val order = pages.flatten().map { Goals.ACHIEVEMENTS[it].id }
        val firstWorld = order.indexOfFirst { it in GoalsLayout.ACHIEVEMENT_WORLD }
        assertTrue(order.drop(firstWorld).all { it in GoalsLayout.ACHIEVEMENT_WORLD })
        val worlds = order.drop(firstWorld).map { GoalsLayout.ACHIEVEMENT_WORLD.getValue(it) }
        assertEquals(worlds.sorted(), worlds)
    }

    @Test
    fun `a badge's description wraps between words into its two lines`() {
        val measure = { s: String -> s.length * 10f }
        assertEquals(listOf("Finish a stage"), GoalsLayout.wrap("Finish a stage", 200f, 2, measure))
        assertEquals(listOf("3 stars on every", "Snowy Peaks stage"), GoalsLayout.wrap("3 stars on every Snowy Peaks stage", 180f, 2, measure))
        // Too long for two: the second line takes the rest (the renderer shrinks it).
        assertEquals(listOf("one two", "three four five six"), GoalsLayout.wrap("one two three four five six", 80f, 2, measure))
        // A single word longer than the room stays whole.
        assertEquals(listOf("Supercalifragilistic"), GoalsLayout.wrap("Supercalifragilistic", 50f, 2, measure))
    }

    @Test
    fun `every achievement says something of its own - issue 216`() {
        val texts = Goals.ACHIEVEMENTS.map { it.text }
        assertEquals("duplicates: ${texts.groupBy { it }.filter { it.value.size > 1 }.keys}", texts.size, texts.toSet().size)
        assertEquals(Goals.ACHIEVEMENTS.size, Goals.ACHIEVEMENTS.map { it.name }.toSet().size)
    }

    @Test
    fun `THE END results - the coins line sits a line above the wallet line under the bird - issue 172`() {
        val coinsBottom = EndingRules.COINS_Y + GoalsLayout.DESCENT * EndingRules.COINS_SIZE
        val headerTop = GoalsLayout.RUN_HEADER_Y - GoalsLayout.ASCENT * GoalsLayout.RUN_HEADER_SIZE
        assertTrue("coins line ($coinsBottom) clear of the wallet line ($headerTop)", coinsBottom <= headerTop)
        val lineHeight = maxOf(EndingRules.COINS_SIZE, GoalsLayout.RUN_HEADER_SIZE) * (GoalsLayout.ASCENT + GoalsLayout.DESCENT)
        assertTrue("baselines a line apart", GoalsLayout.RUN_HEADER_Y - EndingRules.COINS_Y >= lineHeight)
        // The bird jumps with his feet at 50: the coins line's glyphs start below them.
        assertTrue(EndingRules.COINS_Y - GoalsLayout.ASCENT * EndingRules.COINS_SIZE >= 50f)
    }

    @Test
    fun `cards can't be tapped`() {
        val m = Menu(Content.default, Progress(), clock = { NO_EVENT_DAY })
        m.tapButton("goals")
        val card = GoalsLayout.cells("missions", 1920f, 1080f).first()
        assertEquals(null, m.tap((card.left + card.right) / 2, (card.top + card.bottom) / 2, 1920f, 1080f))
        assertEquals(Screen.Goals("missions"), m.screen)
    }

    @Test
    fun `a toast never covers a button - title map play pause results at any width`() {
        val result = com.jaypetez.byrdman.core.StageResult("0-1", 100, 3, 1, 3, 0, 0, 30)
        val screens = listOf<(Menu) -> Unit>(
            {},
            { it.press("play") },
            { it.press("play"); it.press("stage:0-1") },
            { it.press("play"); it.press("stage:0-1"); it.press("pause") },
            { it.finished(result) },
        )
        for ((w, h) in sizes) for (open in screens) {
            // A fixed day outside every seasonal event: the real date made this fail from 15 Dec (#106).
            val m = Menu(Content.default, Progress(mapOf("0-1" to 1)), clock = { NO_EVENT_DAY })
            open(m)
            val s = m.screen
            assertTrue(GoalsLayout.toastShown(s, tutorialOn = false))
            val playing = s is Screen.Playing && !s.paused
            for (toastW in listOf(40 * h / 100, w / 2, w)) {
                val t = GoalsLayout.toastBox(GoalsLayout.toastAvoids(m, w, h), w, h, toastW, playing)
                assertTrue("toast on screen", t.top >= 0 && t.bottom <= h && t.left >= 0 && t.right <= w)
                for (b in GoalsLayout.toastAvoids(m, w, h)) {
                    assertFalse("toast on $s covers ${b.id} at ${w}x$h (toast $toastW wide)", t.left < b.right && b.left < t.right && t.top < b.bottom && b.top < t.bottom)
                }
            }
        }
    }

    @Test
    fun `on every event's first day a title toast covers no button nor the wallet - issue 106`() {
        // The event card (right edge, down to 56u) leaves a phone-sized title no free full-width row:
        // the toast once fell back to 88u, over the wallet. Pinned to each event's first day.
        val days = SeasonEvent.entries.map { e -> LocalDate(2027, e.start.month, e.start.day) }
        val failures = ArrayList<String>()
        for (day in days) {
            assertTrue("$day starts an event", Events.at(day) != null)
            for ((w, h) in sizes) {
                val m = Menu(Content.default, Progress(mapOf("0-1" to 1)), clock = { day })
                assertTrue("$day: the event card is on the title", m.layout(w, h).any { it.id == "event" })
                val avoids = GoalsLayout.toastAvoids(m, w, h)
                for (toastW in listOf(40 * h / 100, w / 2, w)) {
                    val t = GoalsLayout.toastBox(avoids, w, h, toastW, playing = false)
                    if (!(t.top >= 0 && t.bottom <= h && t.left >= 0 && t.right <= w)) failures += "$day title ${w}x$h: off screen (toast $toastW)"
                    for (b in avoids) {
                        if (t.left < b.right && b.left < t.right && t.top < b.bottom && b.top < t.bottom) failures += "$day title ${w}x$h: covers ${b.id} (toast $toastW)"
                    }
                }
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `a narrowed title toast still holds its whole line - issue 106`() {
        // As the renderer draws it: asked at 3.6u, the box as wide as the line plus 6u, at most w - 8u,
        // then the text fitted to the box it got. Long lines, so the event-day toast is narrowed;
        // a line too long for every gap keeps its full-width spot: the box is never narrower than
        // the line at the font's smallest step. Three lines in one is too long even for full width
        // at some sizes: only that the box doesn't narrow past it is checked.
        val event = "Byrdman's Birthday mission: Double jump 40 times  +30"
        val messages = listOf(event, "$event  -  $event", "$event  -  $event  -  $event")
        val day = LocalDate(2027, 12, 15)
        var narrowed = 0
        for ((w, h) in sizes) for (message in messages) {
            val u = h / 100
            val m = Menu(Content.default, Progress(mapOf("0-1" to 1)), clock = { day })
            val paint = Paint().apply { isFakeBoldText = true; textSize = 3.6f * u }
            val asked = paint.textSize
            val measured = paint.measureText(message)
            val toastW = minOf(measured + 6 * u, w - 8 * u)
            val minW = GoalsLayout.toastMinWidth(asked, measured, u)
            val t = GoalsLayout.toastBox(GoalsLayout.toastAvoids(m, w, h), w, h, toastW, playing = false, minW)
            val boxW = t.right - t.left
            if (boxW < toastW) narrowed++
            assertTrue("${w}x$h: a $boxW-wide toast is narrower than its line needs: $minW", boxW >= minOf(minW, toastW) - 0.01f)
            if (minW > w - 8 * u) continue
            paint.textSize = GoalsLayout.toastTextSize(asked, measured, toastW, t, u)
            val drawn = paint.measureText(message)
            assertTrue("${w}x$h: a $drawn-wide line in a $boxW-wide toast", drawn <= boxW - 6 * u)
        }
        assertTrue("some toasts are narrowed", narrowed > 0)
    }

    /**
     * Every toast line a player can see, as [Goals] words them: each mission at four times its goal
     * and reward (a late lap's longer numbers), each achievement, each event's missions and hat,
     * the purchase lines and the grown-up check's wrong answer (the #112 review probed these).
     */
    private fun realToasts(): List<String> {
        val out = ArrayList<String>()
        out += Counts.plusCoins(5)
        for (m in Goals.POOL) out += "Mission done: ${m.text(m.goal * 4)}  +${m.reward * 4}"
        for (a in Goals.ACHIEVEMENTS) out += "Achievement: ${a.name}  +${a.reward}"
        for (e in SeasonEvent.entries) {
            for (m in e.missions) out += "${e.title} mission: ${m.text(m.goal)}  +${m.reward}"
            out += "Event hat earned: ${com.jaypetez.byrdman.art.Cosmetics.hat(e.hat)?.name ?: e.hat}"
        }
        out += listOf(Menu.LAPSED, Menu.GATE_WRONG, com.jaypetez.byrdman.billing.FullFlight.INFO.thanks, com.jaypetez.byrdman.billing.SupporterPack.INFO.thanks)
        return out
    }

    /** A toast as GameRenderer.drawToast places and sizes it for [message] on [m]'s screen. */
    private class DrawnToast(val asked: Float, val measured: Float, val toastW: Float, val minW: Float, val box: Button, val size: Float)

    private fun drawnToast(m: Menu, message: String, w: Float, h: Float): DrawnToast {
        val u = h / 100
        val paint = Paint().apply { isFakeBoldText = true; textSize = TextFit.scaled(3.6f * u, 1f, u) }
        val asked = paint.textSize
        val measured = paint.measureText(message)
        val toastW = minOf(measured + 6 * u, w - 8 * u)
        val minW = GoalsLayout.toastMinWidth(asked, measured, u)
        val box = GoalsLayout.toastBox(GoalsLayout.toastAvoids(m, w, h), w, h, toastW, playing = false, minW)
        return DrawnToast(asked, measured, toastW, minW, box, GoalsLayout.toastTextSize(asked, measured, toastW, box, u))
    }

    @Test
    fun `a toast that is not narrowed keeps the text size main drew - 112 review`() {
        // The box is built as w/2 - tw/2 to w/2 + tw/2, a hair narrower than tw in floats: fitted
        // to that, "+5 coins" at 1024x768 dropped from 27.6 to 12.5. Main fitted it to tw - 6u.
        val failures = ArrayList<String>()
        val screens = listOf(1024f to 768f, 2048f to 1536f, 2732f to 2048f, 768f to 1024f, 1170f to 2532f, 360f to 640f, 854f to 480f) + sizes
        for ((w, h) in screens) for (message in realToasts()) {
            val u = h / 100
            val m = Menu(Content.default, Progress(mapOf("0-1" to 1)), clock = { NO_EVENT_DAY })
            val t = drawnToast(m, message, w, h)
            val main = PixelFont.fit(t.asked, t.measured, t.toastW - 6 * u)
            if (t.size != main) failures += "${w}x$h \"$message\": ${t.size}, main drew $main"
        }
        assertTrue("${failures.size} differ:\n" + failures.take(20).joinToString("\n"), failures.isEmpty())
    }

    /** The event-day title at 854x480 (and under its status bar, #189) and up: landscape phones, a square screen, tablets and the iPads. */
    private val eventSizes = listOf(854f to 444f, 854f to 456f, 854f to 480f, 960f to 540f, 1280f to 720f, 1920f to 1080f, 2400f to 1080f, 3200f to 1440f, 1440f to 1080f, 1080f to 1080f, 1024f to 768f) +
        PlatformLayoutTest.TABLETS

    @Test
    fun `every real toast line on an event-day title covers nothing at 854x480 and up - 112 review`() {
        // The renderer's path: real lines, the real minimum width. 800x480 and 640x480 are the known
        // exceptions (GoalsLayout.toastBox's KDoc): a line or three too long for every gap there.
        val failures = ArrayList<String>()
        var narrowed = 0
        for (e in SeasonEvent.entries) {
            val day = LocalDate(2027, e.start.month, e.start.day)
            for ((w, h) in eventSizes) for (message in realToasts()) {
                val m = Menu(Content.default, Progress(mapOf("0-1" to 1)), clock = { day })
                val t = drawnToast(m, message, w, h)
                val box = t.box
                if (box.right - box.left < t.toastW - 1f) narrowed++
                if (!(box.top >= 0 && box.bottom <= h && box.left >= 0 && box.right <= w)) failures += "$day ${w}x$h \"$message\": off screen"
                for (b in GoalsLayout.toastAvoids(m, w, h)) {
                    if (box.left < b.right && b.left < box.right && box.top < b.bottom && b.top < box.bottom) failures += "$day ${w}x$h \"$message\": covers ${b.id}"
                }
            }
        }
        assertTrue("${failures.size} failures:\n" + failures.take(20).joinToString("\n"), failures.isEmpty())
        assertTrue("some toasts are narrowed", narrowed > 0)
    }

    @Test
    fun `a narrowed toast drops below the text floor only when no clear gap holds it there - 112 review`() {
        // Square and near-square screens, where long lines on an event-day title are narrowed most.
        // Below TextFit.MIN_UNITS is allowed only when no clear box at the floor's width exists in
        // any row toastBox tries: checked here by brute force over every gap's left edge.
        val tries = listOf(88f, 2f, 15f) + (0..13).map { it * 7f }
        val failures = ArrayList<String>()
        var below = 0
        val day = LocalDate(2027, 12, 15)
        for ((w, h) in listOf(1080f to 1080f, 1440f to 1080f, 2208f to 1840f)) for (message in realToasts()) {
            val u = h / 100
            val m = Menu(Content.default, Progress(mapOf("0-1" to 1)), clock = { day })
            val t = drawnToast(m, message, w, h)
            if (t.size >= PixelFont.atLeast(TextFit.MIN_UNITS * u)) continue
            below++
            val floorW = GoalsLayout.toastFloorWidth(t.asked, t.measured, u)
            val avoids = GoalsLayout.toastAvoids(m, w, h)
            for (top in tries) {
                val y0 = top * u
                val y1 = (top + 7) * u
                if (y1 > h) continue
                for (x in listOf(4 * u) + avoids.map { it.right }) {
                    if (x < 4 * u || x + floorW > w - 4 * u) continue
                    if (avoids.none { b -> x < b.right && b.left < x + floorW && y0 < b.bottom && b.top < y1 }) {
                        failures += "${w}x$h \"$message\": drawn at ${t.size / u}u, but a $floorW-wide box fits at $x, $y0"
                    }
                }
            }
        }
        assertTrue("${failures.size} failures:\n" + failures.take(20).joinToString("\n"), failures.isEmpty())
        // The reviewers' 1080x1080 case: a long achievement has no gap at the floor's width.
        assertTrue("some toasts go below the floor on a square screen", below > 0)
    }

    @Test
    fun `the results toast never covers the goals footer - issue 94`() {
        // The renderer draws "+N more: see GOALS" at RESULTS_FOOTER_Y (RESULTS_FOOTER_SIZE text),
        // centred, as wide as the line needs; the finale's credits go on the 97 line under it.
        val result = com.jaypetez.byrdman.core.StageResult("1-1", 100, 3, 1, 3, 0, 0, 30)
        for ((w, h) in sizes + listOf(1920f to 1080f, 2400f to 1080f)) {
            val m = Menu(Content.default, Progress(mapOf("0-1" to 3)), clock = { NO_EVENT_DAY })
            m.finished(result)
            assertTrue(m.screen is Screen.Results)
            val u = h / 100
            val textTop = (GoalsLayout.RESULTS_FOOTER_Y - GoalsLayout.RESULTS_FOOTER_SIZE) * u
            val textBottom = 98 * u
            val textHalf = 30 * u // "+12 more: see GOALS" at 3u is about 32u wide
            for (toastW in listOf(20 * u, 40 * u, w / 2, w)) {
                val t = GoalsLayout.toastBox(GoalsLayout.toastAvoids(m, w, h), w, h, toastW, playing = false)
                val covers = t.left < w / 2 + textHalf && w / 2 - textHalf < t.right && t.top < textBottom && textTop < t.bottom
                assertFalse("${w}x$h: a $toastW-wide toast (${t.top}..${t.bottom}) covers the footer ($textTop..$textBottom)", covers)
            }
        }
    }

    @Test
    fun `the pause menu's buttons keep clear of the HUD behind the dim - issue 95`() {
        for ((w, h) in sizes + listOf(2960f to 1440f, 1280f to 720f)) for (practice in listOf(false, true)) {
            val m = Menu(Content.default, Progress(mapOf("0-1" to 1)), Settings(tutorialDone = true), clock = { NO_EVENT_DAY })
            m.press("play")
            if (practice) {
                m.press("practice:0-1")
                m.press("pstart:0")
            } else {
                m.press("stage:0-1")
            }
            m.press("pause")
            val s = m.screen
            assertTrue("paused: $s", s is Screen.Playing && s.paused && s.practice == practice)
            val u = h / 100
            val hud = listOf(HudLayout.rightColumn(w, h), HudLayout.leftColumn(w, h))
            val buttons = m.buttons(w, h)
            assertTrue("SETTINGS in the pause menu", buttons.any { it.id == "settings" })
            for (b in buttons) for (c in hud) {
                val near = b.left < c.right + 2 * u && c.left - 2 * u < b.right && b.top < c.bottom + 2 * u && c.top - 2 * u < b.bottom
                assertFalse("${w}x$h${if (practice) " practice" else ""}: ${b.id} within 2u of the HUD's ${c.id}", near)
            }
        }
    }

    @Test
    fun `a pause toast of any width keeps clear of the HUD and the buttons - 4 by 3 16 by 9 20 by 9`() {
        for ((w, h) in listOf(1440f to 1080f, 1024f to 768f, 1920f to 1080f, 2400f to 1080f, 3200f to 1440f)) for (practice in listOf(false, true)) {
            val m = Menu(Content.default, Progress(mapOf("0-1" to 1)), Settings(tutorialDone = true), clock = { NO_EVENT_DAY })
            m.press("play")
            if (practice) {
                m.press("practice:0-1")
                m.press("pstart:0")
            } else {
                m.press("stage:0-1")
            }
            m.press("pause")
            val u = h / 100
            val hud = listOf(HudLayout.leftColumn(w, h), HudLayout.rightColumn(w, h))
            // The longest toasts: as wide as the screen allows (toastBox caps them at w - 8u).
            for (toastW in listOf(60 * u, w / 2, w - 30 * u, w)) {
                val t = GoalsLayout.toastBox(GoalsLayout.toastAvoids(m, w, h), w, h, toastW, playing = false)
                for (b in hud + m.buttons(w, h)) {
                    assertFalse(
                        "${w}x$h${if (practice) " practice" else ""}: a $toastW-wide pause toast (${t.top / u}..${t.bottom / u}u) covers ${b.id}",
                        t.left < b.right && b.left < t.right && t.top < b.bottom && b.top < t.bottom,
                    )
                }
            }
        }
    }

    @Test
    fun `toasts are hidden over goals settings and a tutorial prompt`() {
        assertFalse(GoalsLayout.toastShown(Screen.Goals("missions"), false))
        assertFalse(GoalsLayout.toastShown(Screen.Settings("audio", Screen.Title), false))
        assertFalse(GoalsLayout.toastShown(Screen.Shop("skins", "classic"), false))
        assertFalse(GoalsLayout.toastShown(Screen.Playing("0-1"), tutorialOn = true))
        assertTrue(GoalsLayout.toastShown(Screen.Playing("0-1"), tutorialOn = false))
    }

    @Test
    fun `the pinned day is outside every seasonal event`() {
        // The layout tests here pin their date to it (#106): an event moved onto it would put its card on the title.
        assertEquals(null, Events.at(NO_EVENT_DAY))
    }
}
