package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** What the menus say: greyed buttons that tell how to open them (#230), and counted words (#210). */
class MenuWordsTest {
    private val w = 1920f
    private val h = 1080f

    private fun Menu.tapOn(id: String): String? {
        val b = buttons(w, h).single { it.id == id }
        return tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h)
    }

    @Test
    fun `a tap on a locked ENDLESS ZEN or DAILY says how to open it once and changes nothing - issue 230`() {
        val m = Menu(Content.default, Progress())
        for (id in listOf("endless", "zen")) {
            assertTrue("$id greyed on a fresh save", !m.buttons(w, h).single { it.id == id }.enabled)
            assertEquals(Menu.HINT + id, m.tapOn(id))
            assertEquals(Screen.Title, m.screen)
        }
        val endless = "Beat the Giant Crow in Buttercup Meadows to open Endless and Zen"
        assertEquals(endless, m.progress.goals.toast)
        assertEquals("ENDLESS then ZEN: one toast, not two of the same", 1, m.progress.goals.toasts.count { it == endless })
        assertEquals(Menu.HINT + "daily", m.tapOn("daily"))
        assertEquals("Finish the tutorial first", m.progress.goals.toasts.last())
        // Once open, the same tap plays.
        val open = Menu(Content.default, Progress(Content.default.stages.filter { Progress.worldOf(it.id) <= 1 }.associate { it.id to 1 }), Settings(tutorialDone = true))
        assertEquals("endless", open.tapOn("endless"))
        assertTrue(open.screen is Screen.Playing)
    }

    @Test
    fun `a greyed stage card says which stage opens it - issue 230`() {
        val m = Menu(Content.default, Progress(), Settings(tutorialDone = true))
        m.press("play")
        val s = m.screen as Screen.WorldMap
        val first = Content.default.stages.filter { Progress.worldOf(it.id) == s.world }
        val greyed = m.buttons(w, h).first { it.id == "stage:${first[1].id}" }
        assertTrue(!greyed.enabled)
        assertEquals(Menu.HINT + greyed.id, m.tapOn(greyed.id))
        assertEquals("Clear ${first[0].id} first", m.progress.goals.toast)
        assertEquals(s, m.screen)
        // A world's first stage: the last stage of the world before it.
        assertEquals("Clear 1-5 first", m.lockedHint("stage:2-1"))
        // Labels and greyed buttons with nothing to say stay silent.
        assertNull(m.lockedHint("mission:0"))
        assertNull(m.lockedHint("shopAction"))
    }

    @Test
    fun `one star one coin one day - and every other count plural - issue 210`() {
        assertEquals("1 star", Counts.stars(1))
        assertEquals("0 stars", Counts.stars(0))
        assertEquals("159 stars", Counts.stars(159))
        assertEquals("+1 coin", Counts.plusCoins(1))
        assertEquals("+2 coins", Counts.plusCoins(2))
        assertEquals("1 day", Counts.days(1))
        assertEquals("3 tiles", Counts.of(3, "tile"))

        // The title: a new player's first star.
        val one = Progress(mapOf("0-1" to 1))
        assertEquals("1 star  •  Endless best 0", EndlessBests.titleLines(one).first)
        // The results' coin line and the coin toast.
        val p = Progress()
        p.goals.payCredits(1)
        assertEquals("+1 coin", p.goals.toast)
        assertEquals("+1 coin  •  wallet 1", p.goals.lastRun.header(p.goals.wallet))
        p.goals.payCredits(1)
        assertEquals("+2 coins  •  wallet 2", p.goals.lastRun.header(p.goals.wallet))
        // A bonus stage's card line.
        assertEquals("1 coin to grab!", BonusRules.bestLine(1, null))
        assertEquals("All 1 coin!", BonusRules.bestLine(1, 1))
        assertEquals("Best 0 / 1 coin", BonusRules.bestLine(1, 0))
        assertEquals("20 coins to grab!", BonusRules.bestLine(20, null))
    }

    @Test
    fun `hints leave no backlog - one waits at a time and an earned toast is never pushed out - review`() {
        val m = Menu(Content.default, Progress())
        // An earned toast waiting (as after a results screen), then a child taps greyed buttons in turn.
        m.progress.goals.payCredits(5)
        val earned = m.progress.goals.toast!!
        repeat(4) {
            m.tapOn("endless")
            m.tapOn("daily")
        }
        val toasts = m.progress.goals.toasts.toList()
        assertEquals("the earned toast still first: $toasts", earned, toasts.first())
        assertEquals("one hint waiting: $toasts", 2, toasts.size)
        // A full queue of earned toasts: a hint waits rather than push one out.
        val full = Menu(Content.default, Progress())
        repeat(Goals.MAX_TOASTS) { full.progress.goals.notice("earned $it") }
        full.tapOn("endless")
        assertEquals((0 until Goals.MAX_TOASTS).map { "earned $it" }, full.progress.goals.toasts.toList())
    }

    @Test
    fun `a hint tap clicks an empty tap is silent and a greyed mode's label is its plain name with a lock that fits - issue 230`() {
        val m = Menu(Content.default, Progress())
        val hint = m.tapOn("endless")
        assertEquals(com.jaypetez.byrdman.audio.SoundMap.CLICK, ButtonText.tapSound(hint))
        assertNull(ButtonText.tapSound(m.tap(1f, h - 1f, w, h)))
        // About 0.6 of the text size per character: a wide bold estimate.
        // The pixel font's Bold, measured as it draws (#31).
        val paint = com.jaypetez.byrdman.draw.Paint().apply { isFakeBoldText = true }
        val measure = TextMeasure { s: String, size: Float -> paint.textSize = size; paint.measureText(s) }
        for ((sw, sh) in listOf(1920f to 1080f, 1440f to 1080f, 1024f to 768f, 1280f to 800f)) {
            val u = sh / 100
            for (b in Menu(Content.default, Progress()).buttons(sw, sh).filter { it.id in ButtonText.LOCKABLE && !it.enabled }) {
                val name = b.label ?: b.id.uppercase()
                val l = ButtonText.locked(b, u, name, measure)
                assertEquals("${b.id}: the plain name, no \"(locked)\"", name, l.text)
                assertTrue("${b.id} at ${sw}x$sh: lock and name inside", l.lockLeft >= b.left + ButtonText.PAD * u - 0.01f && l.textLeft + l.textWidth <= b.right - ButtonText.PAD * u + 0.01f)
                // #31: whole pixel-font steps; at least the floor, rounded up to a whole step as drawn.
                assertTrue("${b.id} at ${sw}x$sh: readable (${l.size / u}u)", l.size >= com.jaypetez.byrdman.draw.PixelFont.atLeast(TextFit.MIN_UNITS * u))
            }
        }
        // Too wide for its button: the name shrinks so the lock, the gap and the name still fit.
        val u = 10f
        val narrow = Button("endless", 0f, 0f, 20 * u, 12 * u, enabled = false)
        val l = ButtonText.locked(narrow, u, "ENDLESS", measure)
        assertTrue("shrunk: ${l.size / u}u", l.size < ButtonText.labelSize(narrow, u))
        assertTrue("lock inside", l.lockLeft >= narrow.left + ButtonText.PAD * u - 0.01f)
        // #31: shrunk in whole pixel-font steps: they fit the room (#162: 3u clear each side), and one step bigger would not.
        assertTrue("lock, gap and name inside", l.textLeft + l.textWidth <= narrow.right - ButtonText.PAD * u + 0.01f)
        val bigger = com.jaypetez.byrdman.draw.PixelFont.sizeOf(com.jaypetez.byrdman.draw.PixelFont.scaleOf(l.size) + 1)
        assertTrue("the biggest step that fits", l.lock + 1f * u + measure("ENDLESS", bigger) > narrow.right - narrow.left - 2 * ButtonText.PAD * u)
    }
}
