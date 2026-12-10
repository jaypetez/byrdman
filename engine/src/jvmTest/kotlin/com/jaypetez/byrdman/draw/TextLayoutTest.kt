package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.ui.DailyLayout
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.ParentGate
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import com.jaypetez.byrdman.ui.TextSize
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * #31: in the pixel font every line of text is drawn at whole-pixel sizes, so a layout made for the
 * system font can crowd. On the title (with its daily card), the paywall and the results banners,
 * at 4:3, 16:9 and 20:9 and every TEXT SIZE, the lines drawn ([Canvas.textLog], their ink boxes with
 * the rim) never overlap one another, never leave the screen, and the daily card's lines stay in it.
 */
class TextLayoutTest {
    private val sizes = listOf(960 to 720, 960 to 540, 1920 to 1080, 2400 to 1080)
    private val today = LocalDate(2026, 3, 3)

    private fun menu(t: TextSize, upTo: String = "3-5"): Menu {
        val p = Progress()
        for (s in Content.default.stages) {
            p.record(StageResult(s.id, 1000, 40, 0, 3, 1, 0, 0))
            if (s.id == upTo) break
        }
        val m = Menu(Content.default, p, Settings(tutorialDone = true, textSize = t), { 0L }, { today })
        m.setFullFlight(false, Entitlement.NONE, "$4.99")
        return m
    }

    private fun paywall(t: TextSize): Menu {
        val m = menu(t, "2-5")
        m.press("play")
        m.press("stage:3-2")
        val gate = m.screen as Screen.ParentGate
        for (ch in gate.question.answer.toString()) m.press(ParentGate.id(ch.toString()))
        m.press(ParentGate.id(ParentGate.OK))
        check(m.screen is Screen.Paywall) { "paywall: ${m.screen}" }
        m.tick(5)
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

    private class Shot(val name: String, val boxes: List<Canvas.TextBox>, val w: Int, val h: Int, val card: RectF?)

    private fun shots(): List<Shot> {
        val out = ArrayList<Shot>()
        for ((w, h) in sizes) for (t in TextSize.entries) {
            fun shoot(name: String, card: RectF?, draw: (GameRenderer, Canvas) -> Unit) {
                val r = GameRenderer(JvmImages)
                val c = Canvas()
                c.begin(w, h)
                val log = ArrayList<Canvas.TextBox>()
                c.textLog = log
                draw(r, c)
                out += Shot("$name ${w}x$h $t", log, w, h, card)
            }
            val daily = DailyLayout.card(h.toFloat())
            shoot("title", RectF(daily.left, daily.top, daily.right, daily.bottom)) { r, c -> r.drawMenu(c, menu(t).also { it.tick(30) }) }
            shoot("paywall", null) { r, c -> r.drawMenu(c, paywall(t)) }
            if (t == TextSize.NORMAL) {
                // The banners keep the HUD's own size: TEXT SIZE doesn't change them.
                shoot("stage clear", null) { r, c -> r.draw(c, stageClear, demo = false) }
                shoot("game over", null) { r, c -> r.draw(c, gameOver, demo = false) }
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
            val card = s.card
            if (card != null) {
                val cx = (b.left + b.right) / 2
                val cy = (b.top + b.bottom) / 2
                if (card.contains(cx, cy) && (b.left < card.left || b.right > card.right || b.top < card.top || b.bottom > card.bottom)) bad += "${s.name}: '${b.text}' leaves the daily card"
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

    @Test
    fun theCheckSeesAnOverlap() {
        val a = Canvas.TextBox("A", 0f, 0f, 10f, 10f, 10f)
        val b = Canvas.TextBox("B", 5f, 5f, 15f, 15f, 10f)
        assertEquals(1, problems(Shot("probe", listOf(a, b), 100, 100, null)).size)
        assertEquals(1, lines(listOf(a, Canvas.TextBox("A", 1f, 1f, 11f, 11f, 10f))).size)
    }
}
