package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.ui.DailyLayout
import com.jaypetez.byrdman.ui.FullFlightRules
import com.jaypetez.byrdman.ui.GoalsLayout
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.ParentGate
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.SafeArea
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.SeasonEvent
import com.jaypetez.byrdman.ui.Settings
import com.jaypetez.byrdman.ui.SupporterRules
import com.jaypetez.byrdman.ui.TextFit
import com.jaypetez.byrdman.ui.TextSize
import com.jaypetez.byrdman.ui.Words
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * #31: in the pixel font every line of text is drawn at whole-pixel sizes, so a layout made for the
 * system font can crowd. On the title (with its daily card), the paywall, the results banners, a
 * stage's results screen, the Goals missions and every achievements page, at 854 x 480 (#76), 4:3, 16:9 and 20:9 and
 * every TEXT SIZE, the lines drawn ([Canvas.textLog], their ink boxes with the rim) never overlap one
 * another, never leave the screen, and stay inside the card they sit on (the daily card, a badge).
 */
class TextLayoutTest {
    /** An 854 x 480 phone whose status bar counts as an inset (#147): what is left of its height. */
    private val short = listOf(854 to 456, 854 to 444)

    private val sizes = listOf(854 to 456, 854 to 444, 854 to 480, 960 to 720, 960 to 540, 1920 to 1080, 2400 to 1080)
    private val today = LocalDate(2026, 3, 3)

    private fun menu(t: TextSize, upTo: String = "3-5", price: String? = "$4.99"): Menu {
        val p = Progress()
        for (s in Content.default.stages) {
            p.record(StageResult(s.id, 1000, 40, 0, 3, 1, 0, 0))
            if (s.id == upTo) break
        }
        val m = Menu(Content.default, p, Settings(tutorialDone = true, textSize = t), { 0L }, { today })
        m.setFullFlight(false, Entitlement.NONE, price)
        return m
    }

    private fun paywall(t: TextSize, price: String? = "$4.99"): Menu {
        val m = menu(t, "2-5", price)
        m.press("play")
        m.press("stage:3-2")
        val gate = m.screen as Screen.ParentGate
        for (ch in gate.question.answer.toString()) m.press(ParentGate.id(ch.toString()))
        m.press(ParentGate.id(ParentGate.OK))
        check(m.screen is Screen.Paywall) { "paywall: ${m.screen}" }
        m.tick(5)
        return m
    }

    /** The grown-up check in front of the paywall (a locked world's stage tapped). */
    private fun gate(t: TextSize): Menu {
        val m = menu(t, "2-5")
        m.press("play")
        m.press("stage:3-2")
        check(m.screen is Screen.ParentGate) { "gate: ${m.screen}" }
        return m
    }

    private fun finished(g: Game, limit: Int = 60 * 600): Game {
        val bot = Autopilot()
        var n = 0
        while (g.phase != Phase.FINISHED && g.phase != Phase.GAME_OVER && n++ < limit) g.step(bot.decide(g))
        repeat(200) { if (g.phase == Phase.FINISHED || g.phase == Phase.GAME_OVER) g.step(Input()) }
        return g
    }

    /** An endless run lost: the GAME OVER banner and its lines. */
    private fun lost(): Game {
        val g = Game.endless(7L)
        var n = 0
        // A tap starts the run; then nothing: the first hazard ends it.
        while (g.phase != Phase.GAME_OVER && n++ < 60 * 600) g.step(Input(jumpHeld = n % 40 < 2 && g.phase == Phase.READY))
        repeat(200) { g.step(Input()) }
        return g
    }

    private val stageClear by lazy { finished(Game.stage("1-1")) }
    private val gameOver by lazy { lost() }

    private class Shot(val name: String, val boxes: List<Canvas.TextBox>, val w: Int, val h: Int, val cards: List<RectF>, val images: List<RectF> = emptyList())

    /** A menu with every stage up to [lastWorld] cleared (3 stars), Full Flight owned or not ([ff]), at text size [t], after pressing [ids]. [earned]: every badge too (recording stages alone earns none, #192). */
    private fun cleared(t: TextSize, lastWorld: Int, ff: Boolean, vararg ids: String, earned: Boolean = false): Menu {
        val all = (1L shl com.jaypetez.byrdman.ui.Goals.ACHIEVEMENTS.size) - 1
        val progress = if (earned) Progress.decode("v=6;ach=$all") else Progress()
        if (earned) assertEquals(com.jaypetez.byrdman.ui.Goals.ACHIEVEMENTS.size, progress.goals.unlockedCount, "every badge earned")
        val m = Menu(Content.default, progress, Settings(tutorialDone = true, textSize = t), { 0L }, { today })
        for (s in Content.default.stages.filter { Progress.worldOf(it.id) <= lastWorld }) m.progress.record(StageResult(s.id, 100, 0, 3, 3, 0, 0, 0))
        m.setFullFlight(ff, if (ff) Entitlement.OWNED else Entitlement.NONE, "$4.99")
        for (id in ids) m.press(id)
        return m
    }

    /** A results screen for stage 1-2 with one big coin of three (stars 1 and 3 lit, 2 dim). */
    private fun results(t: TextSize): Menu = cleared(t, 1, false, "play", "stage:1-2").apply { finished(StageResult("1-2", 1800, 24, 1, 3, 0, 0, 500)) }

    private fun shoot(name: String, t: TextSize, w: Int, h: Int, cards: List<RectF>, safe: SafeArea = SafeArea.NONE, draw: (GameRenderer, Canvas) -> Unit): Shot {
        val r = GameRenderer(JvmImages)
        r.textScale = t.scale
        r.safe = safe
        val c = Canvas()
        c.begin(w, h)
        val log = ArrayList<Canvas.TextBox>()
        val images = ArrayList<RectF>()
        c.textLog = log
        c.imageLog = images
        draw(r, c)
        return Shot("$name ${w}x$h $t", log, w, h, cards, images)
    }

    private fun rect(b: com.jaypetez.byrdman.ui.Button) = RectF(b.left, b.top, b.right, b.bottom)

    /**
     * The title with [m], its daily card the card its lines must stay in: the card as drawn (#76 review: it widens
     * when a line needs it), checked to lie within [DailyLayout.widest] (with the safe area's insets).
     */
    private fun titleShot(name: String, t: TextSize, w: Int, h: Int, m: Menu, safe: SafeArea = SafeArea.NONE): Shot {
        val card = RectF()
        val s = shoot(name, t, w, h, emptyList(), safe) { r, c ->
            r.dailyCardDrawn.set(0f, 0f, 0f, 0f)
            r.drawMenu(c, m)
            card.set(r.dailyCardDrawn)
        }
        assertTrue(card.right > card.left, "${s.name}: the daily card was drawn")
        val most = m.safe.toScreen(DailyLayout.widest(m.safe.height(h.toFloat()), m.safe.width(w.toFloat())))
        assertTrue(card.left >= most.left - 0.01f && card.right <= most.right + 0.01f && card.top >= most.top - 0.01f && card.bottom <= most.bottom + 0.01f, "${s.name}: the card within its space")
        return Shot(s.name, s.boxes, w, h, listOf(card), s.images)
    }

    /**
     * The Goals screens: the missions tab and every achievements page, with Full Flight and without (its
     * badges then carry the LOCKED tag), each badge a card its lines must stay in.
     */
    private fun goalsShots(sizes: List<Pair<Int, Int>>): List<Shot> {
        val out = ArrayList<Shot>()
        for ((w, h) in sizes) for (t in TextSize.entries) {
            out += shoot("missions", t, w, h, GoalsLayout.cells("missions", w.toFloat(), h.toFloat()).map(::rect)) { r, c -> r.drawMenu(c, cleared(t, 3, false, "goals")) }
            for (ff in listOf(false, true)) for (earned in listOf(false, true)) {
                val m = cleared(t, 10, ff, "goals", "goals:achievements", earned = earned)
                for (page in GoalsLayout.ACHIEVEMENT_PAGES.indices) {
                    val cells = GoalsLayout.cells("achievements", w.toFloat(), h.toFloat(), page).map(::rect)
                    out += shoot("badges ${page + 1}${if (ff) "" else " locked"}${if (earned) " earned" else ""}", t, w, h, cells) { r, c -> r.drawMenu(c, m) }
                    m.press(GoalsLayout.NEXT)
                }
            }
            out += shoot("results", t, w, h, emptyList()) { r, c -> r.drawMenu(c, results(t)) }
        }
        return out
    }

    private fun shots(): List<Shot> {
        val out = ArrayList<Shot>()
        for ((w, h) in sizes) for (t in TextSize.entries) {
            out += titleShot("title", t, w, h, menu(t).also { it.tick(30) })
            out += shoot("paywall", t, w, h, emptyList()) { r, c -> r.drawMenu(c, paywall(t)) }
            out += shoot("gate", t, w, h, emptyList()) { r, c -> r.drawMenu(c, gate(t)) }
            // #31 review: a shop card's name and its tag (WEARING, a price) never run into each other.
            out += shoot("shop", t, w, h, emptyList()) { r, c -> r.drawMenu(c, menu(t).also { it.press("shop") }) }
            if (t == TextSize.NORMAL) {
                // The banners keep the HUD's own size: TEXT SIZE doesn't change them.
                out += shoot("stage clear", t, w, h, emptyList()) { r, c -> r.draw(c, stageClear, demo = false) }
                out += shoot("game over", t, w, h, emptyList()) { r, c -> r.draw(c, gameOver, demo = false) }
            }
        }
        return out
    }

    /** [boxes] with each line's rim, fill and shadow (the same words, overlapping) merged into one box. */
    private fun lines(boxes: List<Canvas.TextBox>): List<Canvas.TextBox> {
        val out = ArrayList<Canvas.TextBox>()
        for (b in boxes) {
            val i = out.indexOfFirst { it.text == b.text && overlap(it, b) > 0f }
            if (i < 0) out += b else {
                val a = out[i]
                out[i] = Canvas.TextBox(a.text, minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom), a.size)
            }
        }
        return out
    }

    private fun overlap(a: Canvas.TextBox, b: Canvas.TextBox): Float {
        val x = minOf(a.right, b.right) - maxOf(a.left, b.left)
        val y = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
        return if (x > 0f && y > 0f) x * y else 0f
    }

    /** Every problem in [s]: lines that overlap, leave the screen, or leave the daily card. */
    private fun problems(s: Shot): List<String> {
        val bad = ArrayList<String>()
        val ls = lines(s.boxes)
        for (b in ls) {
            if (b.left < -0.5f || b.top < -0.5f || b.right > s.w + 0.5f || b.bottom > s.h + 0.5f) bad += "${s.name}: '${b.text}' leaves the screen (${b.left},${b.top},${b.right},${b.bottom})"
            val cx = (b.left + b.right) / 2
            val cy = (b.top + b.bottom) / 2
            for (card in s.cards) {
                if (card.contains(cx, cy) && (b.left < card.left || b.right > card.right || b.top < card.top || b.bottom > card.bottom)) bad += "${s.name}: '${b.text}' leaves its card"
            }
        }
        for (i in ls.indices) for (j in i + 1 until ls.size) {
            if (overlap(ls[i], ls[j]) > 0f) bad += "${s.name}: '${ls[i].text}' overlaps '${ls[j].text}'"
        }
        return bad
    }

    @Test
    fun noTwoLinesOverlapOrLeaveTheScreen() {
        val all = shots()
        assertTrue(all.all { it.boxes.isNotEmpty() }, "every shot drew text")
        assertEquals(Phase.FINISHED, stageClear.phase, "stage clear")
        assertEquals(Phase.GAME_OVER, gameOver.phase, "game over")
        assertEquals(emptyList(), all.flatMap(::problems))
    }

    /**
     * The title on each event's first day (#115): the event card's lines, which wrap and grow with TEXT SIZE,
     * never overlap and stay inside the card, with Full Flight and without. The card
     * always names the event, its missions' count and its hat; on screens 720 pixels tall or more it also
     * shows every other line, none cut short (but for the birthday's hint).
     */
    @Test
    fun theEventCardsLinesFitItOnEveryEvent() {
        val bad = ArrayList<String>()
        var cards = 0
        for (event in SeasonEvent.entries) for ((w, h) in sizes + (2560 to 1600)) for (t in TextSize.entries) for (ff in listOf(false, true)) {
            val day = LocalDate(2027, event.start.month, event.start.day)
            val m = Menu(Content.default, Progress(), Settings(tutorialDone = true, textSize = t), { 0L }, { day })
            m.setFullFlight(ff, if (ff) Entitlement.OWNED else Entitlement.NONE, "$4.99")
            m.tick(30)
            val key = m.eventNow()
            assertEquals(event, key?.event, "the event on $day")
            val card = rect(Menu.eventCard(w.toFloat(), h.toFloat()))
            val s = shoot("title ${event.id} ff=$ff", t, w, h, listOf(card)) { r, c -> r.drawMenu(c, m) }
            bad += problems(s)
            cards++
            val drawn = lines(s.boxes).filter { card.contains((it.left + it.right) / 2, (it.top + it.bottom) / 2) }.joinToString(" ") { it.text }
            val want = m.eventCardLines(key!!)
            val missions = m.eventMissionsShown // with or without Full Flight, while events are open to everyone
            // Below 720 pixels a long name is cut short at the text floor, and the two spare lines may be left out.
            if (h >= 720) {
                // The birthday's hat wraps ("Birthday cake"), which leaves no room for the hint on a phone.
                val noHint = event == SeasonEvent.BIRTHDAY && missions && drawn == want.dropLast(1).joinToString(" ")
                if (drawn != want.joinToString(" ") && !noHint) bad += "${s.name}: the card shows '$drawn', not $want"
            } else {
                if (!drawn.startsWith(want[0].take(3))) bad += "${s.name}: no event name in '$drawn'"
                if (missions && "0 / 3" !in drawn) bad += "${s.name}: no mission count in '$drawn'"
                if (missions && want[3].take(3) !in drawn) bad += "${s.name}: no hat in '$drawn'"
            }
        }
        assertEquals(SeasonEvent.entries.size * (sizes.size + 1) * TextSize.entries.size * 2, cards)
        assertTrue(bad.isEmpty(), "${bad.size} problems:\n" + bad.take(40).joinToString("\n"))
    }

    /**
     * The Goals EVENT tab between events (#117): the heading and every event of the calendar, in order, none cut
     * short, no two lines overlapping (they ran into each other where they wrapped) and none outside the panel.
     * On screens 720 pixels tall or more a bigger TEXT SIZE draws them bigger.
     */
    @Test
    fun theEventCalendarsLinesFitItsPanel() {
        val bad = ArrayList<String>()
        var panels = 0
        for ((w, h) in sizes + (1280 to 720) + (2560 to 1600)) {
            var normal = 0f
            for (t in TextSize.entries) {
                val m = Menu(Content.default, Progress(), Settings(tutorialDone = true, textSize = t), { 0L }, { LocalDate(2027, 5, 20) })
                m.press("goals")
                m.press("goals:event")
                assertEquals(null, m.eventNow(), "no event on")
                val cells = GoalsLayout.cells("event", w.toFloat(), h.toFloat())
                val panel = RectF()
                val s = shoot("calendar", t, w, h, listOf(panel)) { r, c ->
                    r.drawMenu(c, m)
                    panel.set(r.eventCalendarPanel.left, r.eventCalendarPanel.top, r.eventCalendarPanel.right, r.eventCalendarPanel.bottom)
                    if (r.eventCalendarDrawn) panels++
                }
                bad += problems(s)
                // As wide as the cards, but for the short screens (#189), where it still keeps the screen's margins.
                if ((w to h) !in short && (panel.left != cells.first().left || panel.right != cells.first().right)) bad += "${s.name}: the panel is $panel"
                if (panel.top != cells.first().top || panel.bottom != cells.last().bottom) bad += "${s.name}: the panel is $panel"
                if (panel.left < 3.9f * h / 100 || panel.right > w - 3.9f * h / 100) bad += "${s.name}: the panel reaches the screen's margin"
                val inPanel = lines(s.boxes).filter { panel.contains((it.left + it.right) / 2, (it.top + it.bottom) / 2) }.sortedBy { it.top }
                val drawn = inPanel.joinToString(" ") { it.text }
                val want = Words.eventCalendar(null)
                if (drawn != want.joinToString(" ")) bad += "${s.name}: the panel shows '$drawn', not $want"
                val size = inPanel.minOf { it.size }
                if (t == TextSize.NORMAL) normal = size else if (h >= 720 && size <= normal) bad += "${s.name}: drawn at $size, no bigger than NORMAL's $normal"
            }
        }
        assertTrue(bad.isEmpty(), "${bad.size} problems:\n" + bad.take(40).joinToString("\n"))
        assertEquals((sizes.size + 2) * TextSize.entries.size, panels)
    }

    /** #189 review: the calendar is laid out again when only the screen's width changes (a split screen dragged wider or narrower). */
    @Test
    fun theEventCalendarFollowsTheScreensWidth() {
        val m = Menu(Content.default, Progress(), Settings(tutorialDone = true), { 0L }, { LocalDate(2027, 5, 20) })
        m.press("goals")
        m.press("goals:event")
        fun panel(r: GameRenderer, w: Int): List<Float> {
            val c = Canvas()
            c.begin(w, 444)
            r.drawMenu(c, m)
            return r.eventCalendarPanel.let { listOf(it.left, it.top, it.right, it.bottom) }
        }
        val kept = GameRenderer(JvmImages)
        for (w in listOf(854, 640, 800, 854)) assertEquals(panel(GameRenderer(JvmImages), w), panel(kept, w), "$w wide")
    }

    /**
     * The title with each event's hat earned (#116): the tick after its name never touches a line of text (it
     * covered the last letter of the longer names) and stays inside the card's edge, the card's lines still fit
     * it, and a name that is whole before it is earned is whole after. Also with a status bar's inset, where the
     * card is a little shorter than the sizes above and the longest names only just fit (#138 review).
     */
    @Test
    fun anEarnedHatsTickNeverCoversItsName() {
        val bad = ArrayList<String>()
        var ticks = 0
        val screens = (sizes + (1280 to 720) + (2560 to 1600)).map { it to SafeArea.NONE } + listOf(63f, 130f, 200f).map { (2400 to 1080) to SafeArea(0f, it, 0f, 0f) }
        for (event in SeasonEvent.entries) for ((screen, safe) in screens) for (t in TextSize.entries) {
            val (w, h) = screen
            val day = LocalDate(2027, event.start.month, event.start.day)
            val tick = RectF()
            // What the card shows, before the hat is earned and after.
            val (before, after) = listOf("", event.hat).map { hats ->
                val m = Menu(Content.default, Progress.decode("v=6;ev.hats=$hats"), Settings(tutorialDone = true, textSize = t), { 0L }, { day })
                m.safe = safe
                m.setFullFlight(true, Entitlement.OWNED, "$4.99")
                m.tick(30)
                val card = rect(safe.toScreen(Menu.eventCard(safe.width(w.toFloat()), safe.height(h.toFloat()))))
                val s = shoot("title ${event.id} hats='$hats' top=${safe.top}", t, w, h, listOf(card), safe) { r, c ->
                    r.drawMenu(c, m)
                    tick.set(r.hatTickDrawn)
                }
                bad += problems(s)
                if (hats.isEmpty()) {
                    if (tick.right > tick.left) bad += "${s.name}: a tick, not earned"
                } else if (tick.right <= tick.left) {
                    bad += "${s.name}: no tick"
                } else {
                    ticks++
                    val u = safe.height(h.toFloat()) / 100
                    val edge = 0.3f * u
                    if (tick.left < card.left + edge || tick.right > card.right - edge || tick.top < card.top + edge || tick.bottom > card.bottom - edge) bad += "${s.name}: the tick leaves the card"
                    if (tick.width() < 1.9f * u) bad += "${s.name}: the tick is only ${tick.width()} across"
                    for (b in lines(s.boxes)) if (overlap(b, Canvas.TextBox("tick", tick.left, tick.top, tick.right, tick.bottom, 0f)) > 0f) bad += "${s.name}: the tick covers '${b.text}'"
                }
                val name = m.eventCardLines(m.eventNow()!!)[3]
                name in lines(s.boxes).filter { card.contains((it.left + it.right) / 2, (it.top + it.bottom) / 2) }.joinToString(" ") { it.text }
            }
            if (before && !after) bad += "${event.id} ${w}x$h top=${safe.top} $t: the hat's name is whole only until it is earned"
        }
        assertTrue(bad.isEmpty(), "${bad.size} problems:\n" + bad.take(40).joinToString("\n"))
        assertEquals(SeasonEvent.entries.size * screens.size * TextSize.entries.size, ticks)
    }

    /**
     * Every kind of results screen with no goals, two and three completed by the run (#140): its lines stood at fixed
     * steps, so at a bigger TEXT SIZE they were drawn over each other. No two overlap, none touches a button, and every
     * goal is either on the screen or counted by "+N more: see GOALS".
     */
    @Test
    fun theResultsLinesNeverOverlap() {
        val bad = ArrayList<String>()
        var seen = 0
        // The longest mission, an event hat (its descenders under the line) and a plain one.
        val goals = listOf("Mission: Finish a stage without damage (one run, no assists) (+60)", "Event hat earned: Birthday cake", "Achievement: First Flight (+50)")
        for ((w, h) in sizes + (1280 to 720) + (2560 to 1600)) for (t in TextSize.entries) for (count in listOf(0, 2, 3)) {
            for (e in com.jaypetez.byrdman.ui.EveryScreen.all(textSize = t)) {
                if (!e.name.startsWith("results")) continue
                val m = e.open()
                val run = m.progress.goals.lastRun
                run.completed.clear()
                run.completed += goals.take(count)
                val buttons = m.buttons(w.toFloat(), h.toFloat()).map(::rect)
                val s = shoot("${e.name} goals=$count", t, w, h, buttons) { r, c -> r.drawMenu(c, m) }
                seen++
                bad += problems(s)
                val ls = lines(s.boxes)
                for (b in ls) for (k in buttons) {
                    if (k.contains((b.left + b.right) / 2, (b.top + b.bottom) / 2)) continue // its own label
                    if (overlap(b, Canvas.TextBox("", k.left, k.top, k.right, k.bottom, 0f)) > 0f) bad += "${s.name}: '${b.text}' runs into a button"
                }
                if ("practice" in e.name) continue // nothing is recorded, so no goals are shown
                val all = ls.sortedBy { it.top }.joinToString(" ") { it.text }
                val shown = run.completed.count { it.substringBefore(" (").take(20) in all }
                val more = Regex("\\+(\\d+) more: see GOALS").find(all)?.groupValues?.get(1)?.toInt() ?: 0
                if (shown + more != count) bad += "${s.name}: $shown goals shown and $more counted: '$all'"
                if (h >= 720 && count == 2 && shown != 2) bad += "${s.name}: only $shown of 2 goals shown"
            }
        }
        assertTrue(bad.isEmpty(), "${bad.size} problems:\n" + bad.take(60).joinToString("\n"))
        assertTrue(seen >= 7 * 3 * 3 * 7, "only $seen results screens drawn")
    }

    /**
     * The results' layout is kept from frame to frame (#140): one renderer drawing screen after screen, each twice, at
     * small and large sizes in turn (a goal with no room, then room again), shows what a new renderer shows.
     */
    @Test
    fun theResultsKeptLayoutIsNeverStale() {
        val kept = GameRenderer(JvmImages)
        val counts = HashSet<Int>()
        fun texts(r: GameRenderer, m: Menu, t: TextSize, w: Int, h: Int): List<Canvas.TextBox> {
            r.textScale = t.scale
            val c = Canvas()
            c.begin(w, h)
            val log = ArrayList<Canvas.TextBox>()
            c.textLog = log
            r.drawMenu(c, m)
            return lines(log)
        }
        for (t in TextSize.entries) for (e in com.jaypetez.byrdman.ui.EveryScreen.all(textSize = t)) {
            if (!e.name.startsWith("results")) continue
            val m = e.open()
            val run = m.progress.goals.lastRun
            for ((w, h) in listOf(854 to 480, 1920 to 1080, 960 to 540)) for (count in listOf(2, 1, 3)) {
                run.completed.clear()
                run.completed += listOf("Mission: Finish a stage without damage (one run, no assists) (+60)", "Event hat earned: Birthday cake", "Achievement: First Flight (+50)").take(count)
                val want = texts(GameRenderer(JvmImages), m, t, w, h).map { listOf(it.text, it.left, it.top, it.right, it.bottom) }
                for (frame in 1..2) {
                    val got = texts(kept, m, t, w, h).map { listOf(it.text, it.left, it.top, it.right, it.bottom) }
                    assertEquals(want, got, "${e.name} ${w}x$h goals=$count frame $frame")
                }
                counts += want.count { "Event hat" in it[0].toString() }
            }
        }
        assertEquals(setOf(0, 1), counts, "the second goal both shown and left out")
    }

    /**
     * Every menu screen but the results ([theResultsLinesNeverOverlap]) at every size and TEXT SIZE (#142): no two
     * lines overlap or leave the screen. The REMIX menu's and the practice screen's line under the title, the
     * missions' cards and the Supporter Pack's screen all did. On those screens no line touches a button either.
     */
    @Test
    fun noMenuScreensLinesOverlap() {
        val bad = ArrayList<String>()
        val seen = HashSet<String>()
        for ((w, h) in sizes + (1280 to 720) + (2560 to 1600)) for (t in TextSize.entries) for (e in com.jaypetez.byrdman.ui.EveryScreen.all(textSize = t)) {
            if (e.name.startsWith("results")) continue
            val m = e.open()
            val s = shoot(e.name, t, w, h, emptyList()) { r, c -> r.drawMenu(c, m) }
            if (s.boxes.isNotEmpty()) seen += e.name
            bad += problems(s)
            if (listOf("practice", "remix", "support").any { e.name.startsWith(it) }) bad += intoButtons(s, m)
        }
        assertTrue(bad.isEmpty(), "${bad.size} problems:\n" + bad.take(80).joinToString("\n"))
        assertTrue(seen.size >= 100, "only ${seen.size} screens drew text")
    }

    /**
     * The REMIX menu with a best (#142), its course's line at its longest (a wide seed, every world open): no two
     * lines overlap, and none touches a button. Also on screens as narrow and as short as a notch can leave (#142 review).
     */
    @Test
    fun theRemixMenusLinesNeverOverlapWithABest() {
        val bad = ArrayList<String>()
        for ((w, h) in sizes + (1280 to 720) + (2560 to 1600) + (800 to 480) + (1616 to 786) + (2400 to 1017)) for (t in TextSize.entries) {
            val m = cleared(t, 10, true, "remix")
            val pieces = (m.screen as Screen.RemixMenu).pieces
            m.progress.remix.record(com.jaypetez.byrdman.core.Remix.Course.of(888_888, pieces, m.remixWorlds()), StageResult(com.jaypetez.byrdman.core.Remix.STAGE_ID, 5000, 40, 0, 0, 0, 0, 0))
            val s = shoot("remix menu with a best", t, w, h, emptyList()) { r, c -> r.drawMenu(c, m) }
            bad += problems(s) + intoButtons(s, m)
            val ls = lines(s.boxes)
            assertTrue(ls.any { "888888" in it.text }, "${s.name}: the best's course is shown: ${ls.map { it.text }}")
        }
        assertTrue(bad.isEmpty(), "${bad.size} problems:\n" + bad.take(40).joinToString("\n"))
    }

    /**
     * The Supporter Pack's screen (#142) with its price known, with it not known yet (offline: the longer line saying the
     * store will show it, #149), and once it is owned: no line touches another or a button.
     */
    @Test
    fun theSupporterScreensLinesNeverOverlap() {
        val bad = ArrayList<String>()
        for ((w, h) in sizes + (1280 to 720) + (2560 to 1600)) for (t in TextSize.entries) for (state in listOf(Entitlement.NONE, Entitlement.OWNED)) for (price in listOf("$2.99", null)) {
            val m = com.jaypetez.byrdman.ui.EveryScreen.all(textSize = t).first { it.name.startsWith("support") }.open()
            m.setSupporter(state, price)
            val s = shoot("support $state ${price ?: "no price"}", t, w, h, emptyList()) { r, c -> r.drawMenu(c, m) }
            assertTrue(lines(s.boxes).any { "SUPPORTER PACK" in it.text }, "${s.name}: the screen is drawn")
            bad += problems(s) + intoButtons(s, m)
            // What it costs, as drawn (#149 review): real money, not coins, once, a grown-up first, and the price line whole.
            if (state == Entitlement.NONE) {
                val drawn = lines(s.boxes).joinToString(" ") { it.text }
                for (need in listOf(SupporterRules.COST_LINE, SupporterRules.priceLine(price))) if (need !in drawn) bad += "${s.name}: '$need' not drawn whole: $drawn"
            }
        }
        assertTrue(bad.isEmpty(), "${bad.size} problems:\n" + bad.take(40).joinToString("\n"))
    }

    /**
     * Every mission in the pool, on its first lap and three later ones (by the fifth a reward can be "+100"), one tick short of its goal (#142 review): on the
     * missions tab no two lines overlap, each stays in its card, clear of the progress bar, and none is cut short. The
     * long ones wrapped out of the top of their card, a four-digit count into the bar, and "+100" was "+…".
     */
    @Test
    fun everyMissionFitsItsCard() {
        val bad = ArrayList<String>()
        val seen = HashSet<Int>()
        val laps = listOf(0, 1, 2, 4)
        val pool = com.jaypetez.byrdman.ui.Goals.POOL
        val n = pool.size
        for (lap in laps) for (first in 0 until n step 3) {
            val ids = listOf(first, (first + 1) % n, (first + 2) % n)
            val save = ids.withIndex().joinToString(";") { (i, k) ->
                val seq = lap * n + k
                "m$i=$seq;mp$i=${com.jaypetez.byrdman.ui.ActiveMission(seq, 0).goal - 1}"
            }
            for ((w, h) in sizes + (1280 to 720) + (2560 to 1600)) for (t in TextSize.entries) {
                val p = Progress.decode(cleared(t, 10, true).progress.encode().replace(Regex("(^|;)mp?[0-2]=\\d+"), "") + ";" + save)
                val m = Menu(Content.default, p, Settings(tutorialDone = true, textSize = t), { 0L }, { today })
                m.setFullFlight(true, Entitlement.OWNED, "$4.99")
                m.press("goals")
                m.press("goals:missions")
                for (a in p.goals.missions) if (a.lap == lap) seen += a.seq
                val cells = GoalsLayout.cells("missions", w.toFloat(), h.toFloat())
                val s = shoot("missions ${p.goals.missions.map { it.seq }}", t, w, h, cells.map(::rect)) { r, c -> r.drawMenu(c, m) }
                bad += problems(s)
                val u = h / 100f
                for (b in lines(s.boxes)) {
                    if (b.text.endsWith(TextFit.ELLIPSIS)) bad += "${s.name}: '${b.text}' cut short"
                    // A descender may reach the bar, as it always has: a whole line may not.
                    for (k in cells) if (b.left >= k.left && b.right <= k.right && b.top < k.bottom - 6 * u && b.bottom > k.bottom - 4.5f * u) bad += "${s.name}: '${b.text}' runs into the bar"
                }
            }
        }
        assertTrue(bad.isEmpty(), "${bad.size} problems:\n" + bad.take(60).joinToString("\n"))
        assertTrue(seen.size >= laps.size * (n - 1), "only ${seen.size} of ${laps.size * n} missions shown")
    }

    /** The practice screen for the longest stage names, Iron and not (#142 review): no line touches another or a button, BACK included. */
    @Test
    fun thePracticeScreensLinesNeverOverlap() {
        val bad = ArrayList<String>()
        for ((w, h) in sizes + (1280 to 720) + (2560 to 1600) + (2160 to 1620)) for (t in TextSize.entries) for (stage in listOf("1-1", "10-1")) {
            val m = cleared(t, 10, true, "play")
            while ((m.screen as Screen.WorldMap).world > Progress.worldOf(stage)) m.press("prevWorld")
            while ((m.screen as Screen.WorldMap).world < Progress.worldOf(stage)) m.press("nextWorld")
            m.press("practice:$stage")
            for (iron in listOf(false, true)) {
                if (iron) m.press("piron")
                assertEquals(iron, (m.screen as Screen.PracticeStart).iron, "Iron")
                val s = shoot("practice $stage iron=$iron", t, w, h, emptyList()) { r, c -> r.drawMenu(c, m) }
                bad += problems(s) + intoButtons(s, m)
            }
        }
        assertTrue(bad.isEmpty(), "${bad.size} problems:\n" + bad.take(40).joinToString("\n"))
    }

    /** Every line of [s] that runs into a button of [m] it does not belong to. */
    private fun intoButtons(s: Shot, m: Menu): List<String> {
        val bad = ArrayList<String>()
        for (b in lines(s.boxes)) for (k in m.buttons(s.w.toFloat(), s.h.toFloat()).map(::rect)) {
            if (k.contains((b.left + b.right) / 2, (b.top + b.bottom) / 2)) continue // its own label
            if (overlap(b, Canvas.TextBox("", k.left, k.top, k.right, k.bottom, 0f)) > 0f) bad += "${s.name}: '${b.text}' runs into a button"
        }
        return bad
    }

    /**
     * Goals' event tab in every event (#142), its hat earned and not: no two lines overlap, each stays in its card and
     * is whole, and what the three missions earn is always named. The third card's note wrapped at every size.
     */
    @Test
    fun theEventMissionsLinesNeverOverlap() {
        val bad = ArrayList<String>()
        for (event in SeasonEvent.entries) for ((w, h) in sizes + (1280 to 720) + (2560 to 1600)) for (t in TextSize.entries) for (hats in listOf("", event.hat)) {
            val day = LocalDate(2027, event.start.month, event.start.day)
            val m = Menu(Content.default, Progress.decode("v=6;ev.hats=$hats"), Settings(tutorialDone = true, textSize = t), { 0L }, { day })
            m.setFullFlight(true, Entitlement.OWNED, "$4.99")
            m.press("goals")
            m.press("goals:event")
            assertTrue(m.eventMissionsShown, "${event.id}: the missions are shown")
            val s = shoot("event ${event.id} hats='$hats'", t, w, h, GoalsLayout.cells("event", w.toFloat(), h.toFloat()).map(::rect)) { r, c -> r.drawMenu(c, m) }
            bad += problems(s)
            val ls = lines(s.boxes).map { it.text }
            for (l in ls) if (l.endsWith(TextFit.ELLIPSIS)) bad += "${s.name}: '$l' cut short"
            val hat = com.jaypetez.byrdman.art.Cosmetics.hat(event.hat)!!.name
            if (ls.none { hat in it }) bad += "${s.name}: $hat is not named on one row: $ls"
        }
        assertTrue(bad.isEmpty(), "${bad.size} problems:\n" + bad.take(60).joinToString("\n"))
    }

    /** Settings' ASSIST tab with assists on (#140): the note's two lines never overlap each other or the row above. */
    @Test
    fun theAssistNotesLinesNeverOverlap() {
        val bad = ArrayList<String>()
        for ((w, h) in sizes + (1280 to 720) + (2560 to 1600)) for (t in TextSize.entries) {
            val m = Menu(Content.default, Progress(), Settings(tutorialDone = true, textSize = t, extraHearts = 1), { 0L }, { today })
            m.press("settings")
            m.press("tab:assist")
            assertTrue(m.settings.assisted, "assists on")
            val rows = m.buttons(w.toFloat(), h.toFloat()).filter { !it.info }.map(::rect)
            val s = shoot("settings assist", t, w, h, rows) { r, c -> r.drawMenu(c, m) }
            bad += problems(s)
            // Each on one row: wrapped, the note took three and ran into the row above.
            for (line in Words.assistNote(true)) if (lines(s.boxes).none { it.text == line }) bad += "${s.name}: '$line' is not on one row"
            for (b in lines(s.boxes)) for (k in rows) {
                if (k.contains((b.left + b.right) / 2, (b.top + b.bottom) / 2)) continue
                if (overlap(b, Canvas.TextBox("", k.left, k.top, k.right, k.bottom, 0f)) > 0f) bad += "${s.name}: '${b.text}' runs into a row"
            }
        }
        assertTrue(bad.isEmpty(), "${bad.size} problems:\n" + bad.take(40).joinToString("\n"))
    }

    /**
     * The Goals screens (#31): on the missions tab and every achievements page, with and without Full
     * Flight, no two lines overlap and every badge's lines stay in the badge (the description wrapped at
     * the floor once ran into the reward and the tag strip); on screens 720 pixels tall or more no badge
     * line is cut short (on 960x540 the floor's whole step is 4.6 units, and the longest still are);
     * and a mission's coin never runs into its reward (it stood at a fixed spot a whole-pixel "+20"
     * reached into).
     */
    @Test
    fun theGoalsScreensFitTheirCards() {
        val all = goalsShots(goalsSizes)
        assertTrue(all.all { it.boxes.isNotEmpty() }, "every shot drew text")
        val bad = all.flatMap(::problems).toMutableList()
        for (s in all) {
            if (s.name.startsWith("badges") && s.h >= 720) for (b in s.boxes) if (b.text.endsWith(TextFit.ELLIPSIS)) bad += "${s.name}: '${b.text}' cut short"
            if (s.name.startsWith("missions")) for (b in lines(s.boxes)) if (b.text.startsWith("+")) {
                // Icons only: the sky and scenery are bitmaps too, behind everything.
                for (img in s.images.filter { it.right - it.left <= 6 * s.h / 100f && it.bottom - it.top <= 6 * s.h / 100f }) {
                    val across = minOf(img.right, b.right) - maxOf(img.left, b.left)
                    val down = minOf(img.bottom, b.bottom) - maxOf(img.top, b.top)
                    if (across > 0f && down > 0f) bad += "${s.name}: '${b.text}' runs into an icon"
                }
            }
        }
        assertEquals(emptyList(), bad.distinct())
    }

    /**
     * A stage's results screen (#202, #31): each star's caption is one whole line under its star, at every
     * TEXT SIZE (wrapped, its second line ran into the stats line and its first up into the star).
     */
    @Test
    fun theResultsStarCaptionsStayOnOneLine() {
        val bad = ArrayList<String>()
        for (s in goalsShots(goalsSizes).filter { it.name.startsWith("results") }) {
            bad += problems(s)
            val texts = lines(s.boxes).map { it.text }
            for (caption in Words.STAR_CAPTIONS) if (caption !in texts) bad += "${s.name}: '$caption' not one line: $texts"
        }
        assertEquals(emptyList(), bad)
    }

    /**
     * Each world's map with its secret bonus card still locked (#31): the hint, one line under the title,
     * stays in the card (the longest wrapped over the title and out of the card's foot).
     */
    @Test
    fun theBonusHintFitsItsCard() {
        val bad = ArrayList<String>()
        var cards = 0
        for ((w, h) in goalsSizes) for (t in TextSize.entries) {
            // Every stage cleared, no feather found: every bonus card shown, locked, with its hint.
            val m = cleared(t, 10, true, "play")
            while (m.buttons(w.toFloat(), h.toFloat()).any { it.id == "prevWorld" }) m.press("prevWorld")
            while (true) {
                val world = (m.screen as Screen.WorldMap).world
                val bonus = m.buttons(w.toFloat(), h.toFloat()).filter { it.id.startsWith("bonus:") }.map(::rect)
                cards += bonus.size
                val s = shoot("map $world", t, w, h, bonus) { r, c -> r.drawMenu(c, m) }
                bad += problems(s)
                if (m.buttons(w.toFloat(), h.toFloat()).none { it.id == "nextWorld" }) break
                m.press("nextWorld")
            }
        }
        assertTrue(cards >= 10 * goalsSizes.size * TextSize.entries.size, "bonus cards drawn: $cards")
        assertEquals(emptyList(), bad)
    }

    /**
     * #31's device check: no line is cut short with an ellipsis on the title's daily card (its streak,
     * "Streak 0 days" or "Streak 12 days", was "Streak 0…" at every size, with the render AVD's insets
     * too, where the floor is big for the safe area's units), on a world map's stage cards
     * (their target time was "1:…" on 4:3), or on the credits flight's results (its credits line was cut at
     * both ends on 4:3, and with the Supporter Pack's thank-you on 16:9 too). Every other line still fits,
     * and the credits line stays under the buttons.
     */
    @Test
    fun theDailyStreakTargetTimesAndCreditsAreNeverCutShort() {
        val bad = ArrayList<String>()
        val shots = ArrayList<Shot>()
        // The credits results' FLY AGAIN and CONTINUE, as the menu lays them out, by shot.
        val creditsButtons = HashMap<Shot, List<RectF>>()
        for ((w, h) in goalsSizes) for (t in TextSize.entries) {
            for (streak in listOf(0, 12)) for (inset in listOf(false, true)) {
                val m = menu(t)
                val day = today.toEpochDays().toLong()
                for (d in streak - 1 downTo 0) m.progress.daily.record(day - d, StageResult(com.jaypetez.byrdman.core.Daily.STAGE_ID, 500, 10, 0, 0, 0, 0, 0))
                // The render AVD's landscape insets (a cutout and the bars): the menus' units shrink, the floor doesn't.
                val k = h / 1080f
                if (inset) m.safe = SafeArea(80 * k, 72 * k, 80 * k, 50 * k)
                m.tick(30)
                shots += titleShot("title streak $streak${if (inset) " inset" else ""}", t, w, h, m, m.safe)
            }
            for (world in listOf(1, 3, 10)) for (found in listOf(false, true)) for (inset in listOf(false, true)) {
                // #76 review: with feathers found (the feather row's pips lit), and, at 854 x 480, with a safe area
                // 479 pixels tall, which puts the cards' tops between pixels.
                if (inset && w != 854) continue
                val m = cleared(t, 10, true, "play")
                if (found) for (st in Content.default.stages.filter { Progress.worldOf(it.id) == world }) {
                    m.progress.feathers.record(StageResult(st.id, 1000, 40, 0, 3, 1, 0, 0, featherTier = 1, feathers = 1))
                }
                if (inset) m.safe = SafeArea(0f, 0.5f, 0f, 0.5f)
                while ((m.screen as Screen.WorldMap).world > world) m.press("prevWorld")
                val cards = m.buttons(w.toFloat(), h.toFloat()).filter { it.id.startsWith("stage:") }.map(::rect)
                shots += shoot("map $world${if (found) " feathers" else ""}${if (inset) " inset" else ""}", t, w, h, cards, m.safe) { r, c -> r.drawMenu(c, m) }
            }
            for (owner in listOf(false, true)) {
                val m = cleared(t, 10, true)
                if (owner) m.setSupporter(Entitlement.OWNED)
                m.finished(StageResult(com.jaypetez.byrdman.core.Credits.STAGE_ID, 900, 30, 0, 0, 0, 0, 0))
                val s = shoot("credits${if (owner) " supporter" else ""}", t, w, h, emptyList()) { r, c -> r.drawMenu(c, m) }
                val pair = m.buttons(w.toFloat(), h.toFloat()).filter { it.id == "again" || it.id == "continue" }.map(::rect)
                assertEquals(2, pair.size, "${s.name}: FLY AGAIN and CONTINUE")
                creditsButtons[s] = pair
                shots += s
            }
        }
        for (s in shots) {
            bad += problems(s)
            // #76 review: a stage card's target time ("1:16") and its name ("1-2") never touch: a font pixel apart at least.
            if (s.name.startsWith("map")) {
                val ls = lines(s.boxes)
                for (time in ls.filter { it.text.matches(Regex("\\d+:\\d\\d")) }) for (name in ls.filter { it.text.matches(Regex("\\d+-\\d+")) }) {
                    if (time.right <= name.left || name.right <= time.left || name.top < time.top) continue
                    val pixel = minOf(PixelFont.scaleOf(name.size), PixelFont.scaleOf(time.size))
                    if (name.top - time.bottom < pixel) bad += "${s.name}: '${time.text}' ends ${name.top - time.bottom} px above '${name.text}'"
                }
            }
            // With the Supporter Pack's thank-you (not on sale in 1.0) a 4:3 screen would need a fourth line,
            // and under the buttons there is room for three: there it may still be cut short. So may it at 854 x 480
            // (#76), even in the narrower Regular face.
            val narrow = s.w * 3 < s.h * 4 + 1 || s.h <= 480
            if (!(s.name.startsWith("credits supporter") && narrow)) {
                for (b in lines(s.boxes)) if (b.text.endsWith(TextFit.ELLIPSIS)) bad += "${s.name}: '${b.text}' cut short"
            }
            // No line of text, the credits line's included, runs into FLY AGAIN or CONTINUE as the menu lays them
            // out (#76 review: their real rects, no slack); their own labels sit inside them.
            for (btn in creditsButtons[s].orEmpty()) for (b in lines(s.boxes)) {
                if (b.text == "FLY AGAIN" || b.text == "CONTINUE") continue
                if (b.right > btn.left && b.left < btn.right && b.bottom > btn.top && b.top < btn.bottom) bad += "${s.name}: '${b.text}' runs into a button"
            }
        }
        assertTrue(shots.all { it.boxes.isNotEmpty() }, "every shot drew text")
        assertEquals(emptyList(), bad.distinct())
        assertTrue(shots.filter { it.name.startsWith("title streak 12") }.all { s -> s.boxes.any { "12" in it.text } }, "the 12-day streak is shown")
    }

    /**
     * #31 review, an owner decision: a parent sees everything before buying, so the paywall draws all three
     * fine-print lines (what Full Flight holds, what stays free, the order worlds open in) in full, never cut
     * short, at every size and TEXT SIZE (at the floor it used to drop the order line, then the first), with
     * no two lines overlapping; and a bigger TEXT SIZE never draws the fine print smaller.
     */
    @Test
    fun thePaywallKeepsAllThreeFinePrintLines() {
        val parts = listOf(FullFlightRules.WHAT_LINE, FullFlightRules.freeLine(), FullFlightRules.ORDER_LINE)
        val all3 = parts.joinToString(" ")
        val bad = ArrayList<String>()
        for ((w, h) in sizes) {
            val fineStep = HashMap<TextSize, Int>()
            for (t in TextSize.entries) {
            val s = shoot("paywall", t, w, h, emptyList()) { r, c -> r.drawMenu(c, paywall(t)) }
            bad += problems(s)
            val drawn = lines(s.boxes)
            val all = drawn.joinToString(" ") { it.text }.replace(Regex(" +"), " ")
            for (p in parts) if (p.replace(Regex(" +"), " ") !in all) bad += "${s.name}: not all drawn: '$p'"
            for (b in drawn) if (b.text.endsWith(TextFit.ELLIPSIS)) bad += "${s.name}: '${b.text}' cut short"
            fineStep[t] = drawn.filter { it.text.length > 3 && it.text in all3 }.minOf { PixelFont.scaleOf(it.size) }
            }
            for ((a, b) in TextSize.entries.zipWithNext()) {
                if (fineStep.getValue(b) < fineStep.getValue(a)) bad += "paywall ${w}x$h: fine print x${fineStep[b]} at $b, x${fineStep[a]} at $a"
            }
        }
        assertEquals(emptyList(), bad)
    }

    /**
     * #161: "N MORE WORLDS" is left out only on the short screens, where nothing fits with it. There every world is
     * still named, and RESTORE's caption is drawn whole beside its button; everywhere else the heading is drawn.
     */
    @Test
    fun onlyAShortScreenLeavesOutThePaywallsHeading() {
        val heading = Text.format("paywall_more_worlds", FullFlightRules.moreWorlds(paywall(TextSize.NORMAL).worlds))
        val names = paywall(TextSize.NORMAL).worlds.filter(FullFlightRules::needsFullFlight).map(paywall(TextSize.NORMAL)::worldName)
        val bad = ArrayList<String>()
        for ((w, h) in sizes) for (t in TextSize.entries) for (price in listOf("$4.99", "IDR 1.234.567,00", null)) {
            val s = shoot("paywall $price", t, w, h, emptyList()) { r, c -> r.drawMenu(c, paywall(t, price)) }
            val drawn = lines(s.boxes)
            val headed = drawn.any { it.text == heading }
            if (headed == ((w to h) in short)) bad += "${s.name}: heading drawn: $headed"
            val listed = drawn.flatMap { it.text.split("  \u2022  ") }
            if (!listed.containsAll(names)) bad += "${s.name}: worlds not named: ${names - listed.toSet()}"
            val caption = drawn.filter { it.text.length > 3 && it.text in FullFlightRules.RESTORE_CAPTION }
            if (caption.joinToString(" ") { it.text } != FullFlightRules.RESTORE_CAPTION) bad += "${s.name}: caption ${caption.map { it.text }}"
            val restore = paywall(t, price).buttons(w.toFloat(), h.toFloat()).first { it.id == "restore" }
            // Under the button (every other screen) its rim may touch the button's foot.
            if (!headed) for (b in caption) if (b.right > restore.left && b.left < restore.right && b.bottom > restore.top && b.top < restore.bottom) {
                bad += "${s.name}: '${b.text}' runs into RESTORE"
            }
        }
        assertEquals(emptyList(), bad.distinct())
    }

    /** Screens narrower than [short] or as low: an 854 x 480 phone with a navigation bar at its side too, and 800 x 480 (#177). */
    private val narrow = listOf(782 to 444, 782 to 456, 782 to 480, 800 to 480, 800 to 444, 720 to 480)

    /** Unfolded phones, nearly square. */
    private val unfolded = listOf(2208 to 1840, 2176 to 1812, 2160 to 1856)

    /**
     * #177 review: a price that arrives while the paywall is open never turns a two-page paywall into one page, where BUY
     * is in the spot page one has NOT NOW: a finger on its way up from it would buy.
     */
    @Test
    fun aPriceArrivingNeverBringsBuyToWhereNotNowWas() {
        val bad = ArrayList<String>()
        var paged = 0
        for (h in listOf(444, 456, 480, 540, 720, 1080, 1600, 1840, 2220)) for (tenth in 100..240 step 2) for (t in TextSize.entries) {
            val w = h * tenth / 100f
            fun pages(price: String?) = paywall(t, price).paywallPlan(w, h.toFloat()).pages
            if (pages(null) == null) continue
            paged++
            for (price in listOf("$4.99", "IDR 1.234.567,00")) if (pages(price) == null) bad += "${w}x$h $t $price"
        }
        assertEquals(emptyList(), bad)
        assertTrue(paged > 0, "no size took two pages")
    }

    /**
     * #177: English takes one page wherever it did. Where one page can't hold the paywall, two do: between them they
     * draw every world, all three fine-print lines, the ASK line, the price line and RESTORE's caption whole, none
     * overlapping or running into a button; and BUY is only on the page with the ASK line and the price.
     */
    @Test
    fun aPaywallTooLongForOnePageTakesTwo() {
        val m0 = paywall(TextSize.NORMAL)
        val names = m0.worlds.filter(FullFlightRules::needsFullFlight).map(m0::worldName)
        val bad = ArrayList<String>()
        var twos = 0
        for ((w, h) in sizes + narrow + unfolded + listOf(1440 to 1080, 1920 to 1200, 2560 to 1600, 1280 to 800)) for (t in TextSize.entries) {
            for (price in listOf("$4.99", "IDR 1.234.567,00", null)) {
                val m = paywall(t, price)
                val where = "$price ${w}x$h $t"
                val fw = w.toFloat()
                val fh = h.toFloat()
                if (m.paywallPlan(fw, fh).pages == null) {
                    // What it draws on one page is the other paywall tests' to check, but for these screens.
                    if ((w to h) in narrow + unfolded) bad += problems(shoot("paywall $price", t, w, h, emptyList()) { r, c -> r.drawMenu(c, m) })
                    continue
                }
                twos++
                if ((w to h) !in narrow) bad += "$where: two pages, where one was enough"
                assertEquals(2, m.paywallPlan(fw, fh).pages!!.size, "$where: English takes two at most")
                val pages = (0..1).map { page ->
                    if (page == 1) m.press(Menu.PAYWALL_NEXT)
                    val buttons = m.buttons(fw, fh)
                    if (buttons.any { it.id == "buy" } != (page == 1)) bad += "$where page $page: BUY"
                    val s = shoot("paywall page $page $price", t, w, h, emptyList()) { r, c -> r.drawMenu(c, m) }
                    bad += problems(s)
                    val words = m.paywallPlan(fw, fh).pages!![page].map { it.text }
                    val drawn = lines(s.boxes)
                    for (b in drawn.filter { it.text in words }) for (btn in buttons) {
                        if (b.right > btn.left && b.left < btn.right && b.bottom > btn.top && b.top < btn.bottom) bad += "${s.name}: '${b.text}' runs into ${btn.id}"
                    }
                    if (!drawn.map { it.text }.containsAll(words)) bad += "${s.name}: not drawn: ${words - drawn.map { it.text }.toSet()}"
                    if (words.any { TextFit.ELLIPSIS in it }) bad += "${s.name}: cut short"
                    words
                }
                val all = pages.flatten().joinToString(" ")
                for (p in listOf(FullFlightRules.WHAT_LINE, FullFlightRules.freeLine(), FullFlightRules.ORDER_LINE)) if (p !in all) bad += "$where: '$p' isn't whole"
                for (n in names) if (n !in pages[0].joinToString(" ")) bad += "$where: $n isn't on page one"
                val second = pages[1].joinToString(" ")
                for (p in listOf(FullFlightRules.ORDER_LINE, FullFlightRules.ASK_LINE, FullFlightRules.priceLine(price), FullFlightRules.RESTORE_CAPTION)) if (p !in second) bad += "$where: '$p' isn't whole on BUY's page"
            }
        }
        assertEquals(emptyList(), bad.distinct())
        assertTrue(twos > 0, "no screen took two pages")
    }

    /**
     * Delta review of #31: what the renderer records drawing a line ([GameRenderer.fits], the device tests'
     * overlap check) has the same top and bottom as the ink the canvas logs for it, the dark rim of a rimmed
     * line included (it was measured with the fill paint, a font pixel short all round). The paywall's lines
     * are rimmed; a locked badge's tag is not.
     */
    @Test
    fun aRecordedLineHasTheDrawnInkBox() {
        val bad = ArrayList<String>()
        var checked = 0
        for ((w, h) in sizes) {
            var fits: List<GameRenderer.DrawnLine> = emptyList()
            val s = shoot("paywall", TextSize.NORMAL, w, h, emptyList()) { r, c ->
                r.recordFits = true
                r.drawMenu(c, paywall(TextSize.NORMAL))
                fits = r.fits.toList()
            }
            val drawn = lines(s.boxes)
            for (f in fits) {
                val b = drawn.firstOrNull { it.text == f.text } ?: continue
                checked++
                if (f.top != b.top || f.bottom != b.bottom) bad += "${s.name}: '${f.text}' recorded ${f.top}..${f.bottom}, drawn ${b.top}..${b.bottom}"
            }
        }
        assertTrue(checked >= 20, "lines checked: $checked")
        assertEquals(emptyList(), bad)
    }

    /**
     * #209 and the #31 review: the world list is never shrunk to make room. At every size and TEXT SIZE, with
     * the price and offline, each list line is drawn at least at the list's NORMAL step (a bigger TEXT SIZE may
     * give back only what it added, so the fine print can grow), on 16:10 and 4:3 tablets too.
     */
    @Test
    fun theWorldListIsNeverShrunk() {
        val names = paywall(TextSize.NORMAL).worlds.filter(FullFlightRules::needsFullFlight).map(paywall(TextSize.NORMAL)::worldName)
        val bad = ArrayList<String>()
        for ((w, h) in sizes + listOf(1440 to 1080, 1920 to 1200, 2560 to 1600, 1280 to 800)) for (t in TextSize.entries) for (price in listOf("$4.99", null)) {
            val s = shoot("paywall $price", t, w, h, emptyList()) { r, c -> r.drawMenu(c, paywall(t, price)) }
            val u = h / 100f
            val own = PixelFont.scaleOf(TextFit.scaled(FullFlightRules.WORLD_LIST_SIZE * u, 1f, u))
            val list = lines(s.boxes).filter { b -> b.text.split("  \u2022  ").all { it in names } }
            if (list.flatMap { it.text.split("  \u2022  ") } != names) bad += "${s.name}: list ${list.map { it.text }}"
            for (b in list) if (PixelFont.scaleOf(b.size) < own) bad += "${s.name}: '${b.text}' x${PixelFont.scaleOf(b.size)} under the list's x$own"
        }
        assertEquals(emptyList(), bad.distinct())
    }

    /**
     * #31 review (legal): the price line is never drawn smaller than the fine print. It wraps onto two lines
     * rather than shrink (at 1440x1080 it shrank from x4 to x3 to stay on one line); only a 540-pixel screen,
     * with no room for two lines, may step it down (checked on every taller one), and then the fine print steps
     * with it. With the usual
     * price, a long local one and the offline text, at every size and TEXT SIZE, it is drawn whole, at least
     * the fine print's step, above the buttons, and the ASK line breaks only at a sentence's end.
     */
    @Test
    fun thePriceLineIsNeverSmallerThanTheFinePrint() {
        val fineText = listOf(FullFlightRules.WHAT_LINE, FullFlightRules.freeLine(), FullFlightRules.ORDER_LINE).joinToString(" ")
        val ask = FullFlightRules.ASK_LINE
        val bad = ArrayList<String>()
        // The short screens too (#161).
        for ((w, h) in sizes + (1440 to 1080)) for (t in TextSize.entries) for (price in listOf("$4.99", "IDR 1.234.567,00", null)) {
            val s = shoot("paywall $price", t, w, h, emptyList()) { r, c -> r.drawMenu(c, paywall(t, price)) }
            bad += problems(s)
            val drawn = lines(s.boxes)
            val priceText = FullFlightRules.priceLine(price)
            val priceLines = drawn.filter { it.text.length > 3 && it.text in priceText && it.text !in fineText && it.text !in ask }
            if (priceLines.joinToString(" ") { it.text } != priceText) bad += "${s.name}: price line not drawn whole: ${priceLines.map { it.text }}"
            val fine = drawn.filter { it.text.length > 3 && it.text in fineText }
            val priceStep = priceLines.minOfOrNull { PixelFont.scaleOf(it.size) } ?: 0
            val fineStep = fine.maxOfOrNull { PixelFont.scaleOf(it.size) } ?: 0
            if (priceStep < fineStep) bad += "${s.name}: price line x$priceStep under the fine print's x$fineStep"
            val asked = PixelFont.scaleOf(TextFit.scaled(4.2f * h / 100f, t.scale, h / 100f))
            if (h > 540 && priceStep < asked) bad += "${s.name}: price line shrunk to x$priceStep from x$asked (it wraps instead)"
            for (b in priceLines) if (b.bottom > 80 * h / 100f) bad += "${s.name}: '${b.text}' runs into the buttons"
            val askLines = drawn.filter { it.text.length > 3 && it.text in ask && it.text !in fineText }
            if (askLines.joinToString(" ") { it.text } != ask) bad += "${s.name}: ASK line not drawn whole: ${askLines.map { it.text }}"
            for (b in askLines) if (!b.text.endsWith(".")) bad += "${s.name}: ASK line broken mid-sentence: '${b.text}'"
        }
        assertEquals(emptyList(), bad.distinct())
    }

    /**
     * #31 review: the grown-up check's keypad is one group of identical keys, so every key (the digits,
     * DEL and OK) draws at one size at every size and TEXT SIZE (DEL, too wide at a bigger size, took
     * its row of 1 to 5 down a step while 6 to 0 stayed big).
     */
    @Test
    fun theGateKeysShareOneSize() {
        val keys = (0..9).map { it.toString() } + listOf("DEL", "OK")
        val bad = ArrayList<String>()
        for ((w, h) in sizes) for (t in TextSize.entries) {
            val s = shoot("gate", t, w, h, emptyList()) { r, c -> r.drawMenu(c, gate(t)) }
            val drawn = lines(s.boxes).filter { it.text in keys }
            val missing = keys.filter { k -> drawn.none { it.text == k } }
            if (missing.isNotEmpty()) bad += "${s.name}: keys not drawn: $missing"
            val steps = drawn.groupBy { PixelFont.scaleOf(it.size) }.mapValues { (_, v) -> v.map { it.text } }
            if (steps.size != 1) bad += "${s.name}: keys at ${steps.size} sizes: $steps"
        }
        assertEquals(emptyList(), bad)
    }

    /**
     * #31 review: the grown-up check's explanation grows with TEXT SIZE. On 20:9 the bigger line shrank back
     * to one line at NORMAL's step (a shrunk line above the floor stays one line); it wraps instead. It is
     * never smaller at a bigger TEXT SIZE, and on the 16:9 and 20:9 screens 1080 pixels tall LARGEST draws it
     * a whole step bigger than NORMAL. (On 4:3, and at 720 pixels and under, NORMAL already wraps it onto two
     * lines at the floor's step, and the next step needs three, which don't fit between the title and the
     * question.)
     */
    @Test
    fun theGateExplanationGrowsWithTextSize() {
        val why = ParentGate.why(ParentGate.For.FULL_FLIGHT)
        val bad = ArrayList<String>()
        for ((w, h) in sizes + (1440 to 1080)) {
            val step = TextSize.entries.associateWith { t ->
                val s = shoot("gate", t, w, h, emptyList()) { r, c -> r.drawMenu(c, gate(t)) }
                bad += problems(s)
                val parts = lines(s.boxes).filter { it.text.isNotBlank() && it.text in why && it.text.length > 8 }
                if (parts.joinToString(" ") { it.text } != why) bad += "${s.name}: the explanation isn't drawn whole: ${parts.map { it.text }}"
                parts.minOfOrNull { PixelFont.scaleOf(it.size) } ?: 0
            }
            val n = step.getValue(TextSize.NORMAL)
            if (step.getValue(TextSize.LARGE) < n) bad += "${w}x$h: LARGE x${step[TextSize.LARGE]} under NORMAL x$n"
            if (step.getValue(TextSize.LARGEST) < step.getValue(TextSize.LARGE)) bad += "${w}x$h: LARGEST x${step[TextSize.LARGEST]} under LARGE x${step[TextSize.LARGE]}"
            if (h >= 1080 && w * 9 >= h * 16 && step.getValue(TextSize.LARGEST) <= n) bad += "${w}x$h: LARGEST x${step[TextSize.LARGEST]} not bigger than NORMAL x$n"
        }
        assertEquals(emptyList(), bad)
    }

    /**
     * The smallest supported screen, 854 x 480 (#16), where the pixel font's 3 unit floor rounds up to 25 px
     * and lines that fitted before wrap: on the screens #16 laid out for it (the Goals missions and stats,
     * every world's bonus card, locked and open, the shop's power-ups, event and feathers tabs and the
     * birds, each with its preview), at every TEXT SIZE, no two lines overlap or leave the screen, and each
     * line stays in its card (a mission, a stat row, the bonus card, an item or bird card, the preview).
     * (Every other screen here runs at 854 x 480 too, #76.) Also with that screen's status bar taken off (#189).
     */
    @Test
    fun theSmallestScreenStacksWrappedLines() {
        for ((w, h) in listOf(854 to 480) + short) stacksWrappedLines(w, h)
    }

    private fun stacksWrappedLines(w: Int, h: Int) {
        val fw = w.toFloat()
        val fh = h.toFloat()
        val screens = listOf("goals missions", "goals stats", "map world 1 bonus open", "shop power-ups", "shop event", "shop feathers", "birds") +
            (1..10).map { "map world $it" }
        val bad = ArrayList<String>()
        // What was shot, by text size and screen: the ids selected (or the screen's own name).
        val shot = HashMap<TextSize, HashMap<String, MutableSet<String>>>()
        val want = HashMap<String, Set<String>>()
        for (t in TextSize.entries) {
            val suffix = if (t == TextSize.NORMAL) "" else " (${t.name.lowercase()})"
            for (e in com.jaypetez.byrdman.ui.EveryScreen.all(textSize = t).filter { it.name.removeSuffix(suffix) in screens }) {
                val m = e.open()
                val name = e.name.removeSuffix(suffix)
                val picker = name.startsWith("shop") || name == "birds"
                fun shootIt(what: String) {
                    val cards = when {
                        name == "goals missions" -> GoalsLayout.cells("missions", fw, fh)
                        name == "goals stats" -> GoalsLayout.cells("stats", fw, fh)
                        else -> m.buttons(fw, fh).filter { b -> listOf("bonus:", "item:", "bird:").any { b.id.startsWith(it) } } +
                            if (picker) listOf(com.jaypetez.byrdman.ui.ShopLayout.preview(fw, fh)) else emptyList()
                    }.map(::rect)
                    assertTrue(cards.isNotEmpty(), "$what: no cards")
                    val s = shoot(what, t, w, h, cards) { r, c -> r.drawMenu(c, m) }
                    assertTrue(s.boxes.isNotEmpty(), "$what drew text")
                    bad += problems(s)
                    shot.getOrPut(t) { HashMap() }.getOrPut(name) { HashSet() } += what.removePrefix(name).trim().ifEmpty { name }
                }
                if (!picker) {
                    shootIt(name)
                    want[name] = setOf(name)
                    continue
                }
                // Every item of the tab's shelf (every page), or every bird, must be shot.
                want[name] = when (val sc = m.screen) {
                    is Screen.Shop -> if (sc.tab == "power-ups") com.jaypetez.byrdman.ui.Upgrade.entries.map { "item:${it.id}" }.toSet() else m.shelf(sc.kind).map { "item:${it.id}" }.toSet()
                    else -> com.jaypetez.byrdman.core.Bird.entries.map { "bird:${it.id}" }.toSet()
                }
                // An empty shelf would make the check above pass with nothing shot (#16 review).
                assertTrue(want.getValue(name).isNotEmpty(), "$name $t: nothing to select")
                // #16 review: the preview shows what is selected, so each item (on every page of a paged shelf) and
                // each bird is selected in turn (MEGA's and the rocket's blurbs wrap where the magnet's doesn't).
                do {
                    for (id in m.buttons(fw, fh).map { it.id }.filter { it.startsWith("item:") || it.startsWith("bird:") }) {
                        m.press(id)
                        shootIt("$name $id")
                    }
                    if (m.buttons(fw, fh).none { it.id == "shopPage" }) break
                    m.press("shopPage")
                } while ((m.screen as Screen.Shop).page != 0)
            }
        }
        assertTrue("item:mega" in want.getValue("shop power-ups") && "item:rocket" in want.getValue("shop power-ups"), "power-ups: ${want["shop power-ups"]}")
        assertEquals(screens.toSet(), want.keys, "screens opened")
        for (t in TextSize.entries) for (name in screens) assertEquals(want.getValue(name), shot[t]?.get(name).orEmpty(), "$name $t: what was shot")
        assertEquals(emptyList(), bad)
    }

    /**
     * The power-up preview's ring (#16 review): when its lines move up it shrinks, and below 1.5 units
     * it isn't drawn rather than drawn as a dot. That is only the magnet at 854 x 480 (four rows of
     * details; it was a 2.3 px ring), and the rocket too under a status bar there (#189: its name, blurb and details
     * take two rows each); the selected card still shows the ring. Every other power-up, screen and TEXT SIZE keeps a ring at least
     * 1.5 units across the radius.
     */
    @Test
    fun thePowerUpPreviewKeepsARingOrNone() {
        val bad = ArrayList<String>()
        for ((w, h) in listOf(854 to 480, 960 to 540) + sizes + goalsSizes) for (t in TextSize.entries) {
            val suffix = if (t == TextSize.NORMAL) "" else " (${t.name.lowercase()})"
            for (up in com.jaypetez.byrdman.ui.Upgrade.entries) {
                val m = com.jaypetez.byrdman.ui.EveryScreen.all(textSize = t).first { it.name == "shop power-ups$suffix" }.open()
                m.press("item:${up.id}")
                var ring = -1f
                shoot("ring", t, w, h, emptyList()) { r, c -> r.drawMenu(c, m); ring = r.previewRing }
                val none = w == 854 && (up == com.jaypetez.byrdman.ui.Upgrade.MAGNET || h < 480 && up == com.jaypetez.byrdman.ui.Upgrade.ROCKET)
                if (none && ring != 0f) bad += "${w}x$h $t ${up.id}: ring $ring, want none"
                if (!none && ring < 1.5f * h / 100f) bad += "${w}x$h $t ${up.id}: ring $ring under 1.5 units"
            }
        }
        assertEquals(emptyList(), bad)
    }

    /**
     * #76 review: no badge loses its "how to earn it" line. On every achievements page, at every size and TEXT
     * SIZE, with Full Flight and without (the LOCKED tag), nothing earned and everything earned, every badge
     * draws at least one line of its description (at 854 x 480 fifteen locked badges once dropped it).
     */
    @Test
    fun everyBadgeKeepsADescriptionLine() {
        val bad = ArrayList<String>()
        var drawn = 0
        for ((w, h) in goalsSizes) for (t in TextSize.entries) for (ff in listOf(false, true)) for (worlds in listOf(0, 10)) {
            val m = cleared(t, worlds, ff, "goals", "goals:achievements", earned = worlds == 10)
            val r = GameRenderer(JvmImages)
            r.textScale = t.scale
            for (page in GoalsLayout.ACHIEVEMENT_PAGES.indices) {
                r.badgeLinesDrawn.fill(-1)
                val c = Canvas()
                c.begin(w, h)
                r.drawMenu(c, m)
                for (id in GoalsLayout.ACHIEVEMENT_PAGES[page]) {
                    drawn++
                    val n = r.badgeLinesDrawn[id]
                    if (n < 1) bad += "${w}x$h $t ${if (ff) "" else "locked "}worlds $worlds: ${com.jaypetez.byrdman.ui.Goals.ACHIEVEMENTS[id].name} drew $n description lines"
                }
                m.press(GoalsLayout.NEXT)
            }
        }
        assertTrue(drawn >= com.jaypetez.byrdman.ui.Goals.ACHIEVEMENTS.size * goalsSizes.size * TextSize.entries.size * 4, "badges drawn: $drawn")
        assertEquals(emptyList(), bad)
    }

    /**
     * #192: an earned badge's tick is inside its card, big enough to see, and no line of text touches it: on every
     * achievements page, at every size (nearly square ones too) and TEXT SIZE, with Full Flight and without, in English
     * and in the longer test language. An earned badge never says LOCKED.
     */
    @Test
    fun noLineOfABadgeCoversItsTick() {
        val bad = ArrayList<String>()
        val screens = goalsSizes + listOf(1280 to 720, 960 to 540, 2208 to 1840, 2176 to 1812, 2160 to 1856, 2152 to 2076)
        val table = Text.strings
        try {
            for (strings in listOf(table, com.jaypetez.byrdman.text.PseudoLocale)) {
                Text.strings = strings
                var ticks = 0
                // Whether each reward line says DONE, by screen and TEXT SIZE.
                val done = HashMap<String, MutableSet<Boolean>>()
                val rewards = com.jaypetez.byrdman.ui.Goals.ACHIEVEMENTS.map { it.reward }.toSet()
                    .flatMap { r -> listOf(true, false).map { FullFlightRules.achievementReward(r, it) to it } }.toMap()
                for ((w, h) in screens) for (t in TextSize.entries) for (ff in listOf(false, true)) {
                    val m = cleared(t, 10, ff, "goals", "goals:achievements", earned = true)
                    for (page in GoalsLayout.ACHIEVEMENT_PAGES.indices) {
                        val drawn = HashMap<Int, RectF>()
                        val s = shoot("badges ${page + 1}${if (ff) "" else " locked"}", t, w, h, emptyList()) { r, c ->
                            r.drawMenu(c, m)
                            drawn.putAll(r.badgeTicksDrawn)
                        }
                        val texts = lines(s.boxes)
                        for (b in texts) rewards[b.text]?.let { done.getOrPut("${w}x$h $t") { HashSet() } += it }
                        if (texts.any { it.text == FullFlightRules.BADGE_TAG }) bad += "${s.name}: an earned badge says LOCKED"
                        val cards = GoalsLayout.cells("achievements", w.toFloat(), h.toFloat(), page).associateBy { it.id.substringAfter(':').toInt() }
                        for ((i, tick) in drawn) {
                            ticks++
                            val name = "${s.name}: ${com.jaypetez.byrdman.ui.Goals.ACHIEVEMENTS[i].name}"
                            val card = cards.getValue(i)
                            if (tick.left < card.left || tick.right > card.right || tick.top < card.top || tick.bottom > card.bottom) bad += "$name: the tick leaves the card"
                            if (tick.width() < 1.9f * h / 100) bad += "$name: the tick is only ${tick.width()} across"
                            for (b in texts) if (overlap(b, Canvas.TextBox("tick", tick.left, tick.top, tick.right, tick.bottom, 0f)) > 0f) bad += "$name: '${b.text}' touches the tick"
                        }
                        m.press(GoalsLayout.NEXT)
                    }
                }
                assertEquals(screens.size * TextSize.entries.size * 2 * com.jaypetez.byrdman.ui.Goals.ACHIEVEMENTS.size, ticks)
                if (strings === table) {
                    assertTrue(done.values.all { it.size == 1 }, "some badges say DONE and some don't: ${done.filterValues { it.size > 1 }.keys}")
                    assertEquals(setOf(true), done["1920x1080 NORMAL"]?.toSet(), "room for DONE")
                    assertEquals(setOf(false), done["854x480 NORMAL"]?.toSet(), "no room for DONE")
                }
            }
        } finally {
            Text.strings = table
        }
        assertTrue(bad.isEmpty(), "${bad.size} problems:\n" + bad.take(40).joinToString("\n"))
    }

    /**
     * #76: [com.jaypetez.byrdman.ui.StageCard.TIME_WIDE], what a stage card's width at the floor is made from, holds
     * every target time a card prints, in the Bold face at every whole scale.
     */
    @Test
    fun everyTargetTimeFitsTheCardsTimeWidth() {
        val r = GameRenderer(JvmImages)
        val bad = ArrayList<String>()
        val ids = Content.default.stages.map { it.id }.filter { com.jaypetez.byrdman.ui.StageCard.targetTicks(it) > 0 }
        assertTrue(ids.size >= 40, "stages with a target time: ${ids.size}")
        for (id in ids) for (scale in 1..4) {
            val time = com.jaypetez.byrdman.core.TargetTimes.format(com.jaypetez.byrdman.ui.StageCard.targetTicks(id))
            val wide = r.menuTextWidth(time, PixelFont.sizeOf(scale), bold = true)
            if (wide > com.jaypetez.byrdman.ui.StageCard.TIME_WIDE * scale) bad += "$id '$time' x$scale: $wide"
        }
        assertEquals(emptyList(), bad)
    }

    /** The Goals screens' sizes: an 854-wide phone, also under its status bar (#189), a 4:3 phone at 720 and at 1080 pixels, 16:9, 20:9 and a 16:10 tablet. */
    private val goalsSizes = listOf(854 to 456, 854 to 444, 854 to 480, 960 to 720, 1440 to 1080, 1920 to 1080, 2400 to 1080, 2560 to 1600)

    @Test
    fun theCheckSeesAnOverlap() {
        val a = Canvas.TextBox("A", 0f, 0f, 10f, 10f, 10f)
        val b = Canvas.TextBox("B", 5f, 5f, 15f, 15f, 10f)
        assertEquals(1, problems(Shot("probe", listOf(a, b), 100, 100, emptyList())).size)
        assertEquals(1, lines(listOf(a, Canvas.TextBox("A", 1f, 1f, 11f, 11f, 10f))).size)
    }
}
