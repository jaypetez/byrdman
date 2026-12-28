package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.text.PseudoLocale
import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.ui.Events
import com.jaypetez.byrdman.ui.GoalsLayout
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.SeasonEvent
import com.jaypetez.byrdman.ui.Settings
import com.jaypetez.byrdman.ui.Stat
import com.jaypetez.byrdman.ui.TextFit
import com.jaypetez.byrdman.ui.TextSize
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * #169 review: the Goals tabs that fit en-XA still draw English as before, and the event calendar that a
 * longer language can't fit whole lists the right events.
 */
class GoalsFitTest {
    private fun menu(tab: String, t: TextSize, day: LocalDate): Menu =
        Menu(Content.default, Progress(), Settings(tutorialDone = true, textSize = t), { 0L }, { day }).also {
            it.press("goals")
            it.press("goals:$tab")
            it.tick(30)
        }

    /** The lines [m] draws on a [w] x [h] screen at [t], as the canvas logs them. */
    private fun draw(m: Menu, t: TextSize, w: Int, h: Int, r: GameRenderer = GameRenderer(JvmImages)): List<Canvas.TextBox> {
        r.textScale = t.scale
        val c = Canvas()
        c.begin(w, h)
        val log = ArrayList<Canvas.TextBox>()
        c.textLog = log
        r.drawMenu(c, m)
        return log
    }

    /**
     * English stats labels are drawn at the step they always were, on heights the en-XA test doesn't draw: the
     * check that keeps an accented label inside its row once dropped every English label a step at 1280 x 800
     * LARGEST (its capitals 4 px over the row's top, where nothing is drawn).
     */
    @Test
    fun englishStatsLabelsKeepTheirTextSize() {
        val bad = ArrayList<String>()
        for ((screen, t) in listOf((1280 to 800) to TextSize.LARGEST, (1024 to 600) to TextSize.LARGE, (1280 to 800) to TextSize.LARGE, (1024 to 600) to TextSize.LARGEST)) {
            val (w, h) = screen
            val u = h / 100f
            val want = PixelFont.scaleOf(TextFit.scaled(3.4f * u, t.scale, u))
            val log = draw(menu("stats", t, LocalDate(2026, 3, 3)), t, w, h)
            for (st in Stat.entries) {
                val box = log.firstOrNull { it.text == st.label }
                if (box == null) bad += "${w}x$h $t: '${st.label}' not drawn whole"
                else if (PixelFont.scaleOf(box.size) != want) bad += "${w}x$h $t: '${st.label}' at x${PixelFont.scaleOf(box.size)}, not x$want"
            }
        }
        assertTrue(bad.isEmpty(), "${bad.size} problems:\n" + bad.take(20).joinToString("\n"))
    }

    /**
     * en-XA's calendar at 854 x 480 can't list every event (#169): it lists the ones to come, the next first and
     * on round the new year, each one's dates right under its name when they take two rows, and at least one.
     */
    @Test
    fun aCutShortCalendarListsTheEventsToComeInOrder() {
        val before = Text.strings
        Text.strings = PseudoLocale
        try {
            val order = SeasonEvent.CALENDAR
            val lines = Events.CALENDAR_LINES
            val cases = listOf(
                LocalDate(2027, 5, 20) to SeasonEvent.SUMMER, // between Birdwatch and Summer
                LocalDate(2026, 12, 10) to SeasonEvent.WINTER, // the year's last: then on round to January's
                LocalDate(2027, 1, 6) to SeasonEvent.BIRTHDAY, // the year's first
            )
            for ((day, next) in cases) for (t in TextSize.entries) {
                val m = menu("event", t, day)
                assertEquals(null, m.eventNow(), "no event on $day")
                val cells = GoalsLayout.cells("event", 854f, 480f)
                val top = cells.first().top
                val bottom = cells.last().bottom
                val rows = draw(m, t, 854, 480)
                    .filter { (it.top + it.bottom) / 2 in top..bottom }
                    .sortedBy { it.top }.map { it.text }.distinct()
                val where = "$day $t: $rows"
                // The events listed, in order: a whole row, or a name with its dates on the next row.
                val listed = ArrayList<SeasonEvent>()
                var i = 0
                while (i < rows.size) {
                    val k = order.indices.firstOrNull { rows[i] == lines[it] || rows[i] == order[it].title }
                    if (k != null) {
                        listed += order[k]
                        if (rows[i] == order[k].title) {
                            assertEquals(order[k].dates, rows.getOrNull(i + 1), "$where: ${order[k].id}'s dates under its name")
                            i++
                        }
                    }
                    i++
                }
                assertTrue(listed.isNotEmpty(), "$where: no event listed")
                assertTrue(listed.size < order.size, "$where: every event fits; this test wants a cut-short calendar")
                val from = order.indexOf(next)
                assertEquals(listed.indices.map { order[(from + it) % order.size] }, listed, where)
                if (next == SeasonEvent.WINTER) assertTrue(listed.size >= 2, "$where: never on round the new year")
            }
        } finally {
            Text.strings = before
        }
    }

    /** One renderer, two gaps between events (#176 review): the calendar it kept from the first isn't shown in the second. */
    @Test
    fun aCutShortCalendarIsLaidOutAgainOnAnotherDay() {
        val before = Text.strings
        Text.strings = PseudoLocale
        try {
            val r = GameRenderer(JvmImages)
            fun rows(day: LocalDate) = draw(menu("event", TextSize.NORMAL, day), TextSize.NORMAL, 854, 480, r).sortedBy { it.top }.map { it.text }.distinct()
            val may = rows(LocalDate(2027, 5, 20)) // Summer is next
            val december = rows(LocalDate(2026, 12, 10)) // Winter is next
            fun first(rows: List<String>) = SeasonEvent.CALENDAR.indices.minByOrNull { i ->
                rows.indexOfFirst { it == Events.CALENDAR_LINES[i] || it == SeasonEvent.CALENDAR[i].title }.let { if (it < 0) Int.MAX_VALUE else it }
            }?.let { SeasonEvent.CALENDAR[it] }
            assertEquals(SeasonEvent.SUMMER, first(may), "$may")
            assertEquals(SeasonEvent.WINTER, first(december), "$december")
        } finally {
            Text.strings = before
        }
    }
}
