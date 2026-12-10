package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.audio.SoundMap
import com.jaypetez.byrdman.audio.Track
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.Practice
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.core.TargetTimes
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotEquals
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

/** Practice mode in the menus, the save, the goals and the ghosts. */
class PracticeTest {
    private val content = Content.default
    private val sizes = listOf(1920f to 1080f, 1440f to 1080f, 2400f to 1080f, 1024f to 768f, 1280f to 720f, 2960f to 1440f) + PlatformLayoutTest.TABLETS
    private val day = LocalDate(2026, 11, 27)

    private fun clear(id: String, stars: Int = 1) =
        StageResult(id, TargetTimes.ticksFor(id, powerUps = false) + 1, 0, if (stars >= 2) 3 else 0, 3, if (stars == 3) 0 else 1, 0, 0, targetTicks = TargetTimes.ticksFor(id, powerUps = false))

    private fun progress(vararg cleared: Pair<String, Int>) = Progress().apply { for ((id, s) in cleared) record(clear(id, s)) }

    private fun menu(p: Progress, tutorialDone: Boolean = true) = Menu(content, p, Settings(tutorialDone = tutorialDone)) { day }

    private fun Menu.ids(w: Float = 1920f, h: Float = 1080f) = buttons(w, h).map { it.id }

    private fun Menu.openWorld(world: Int) {
        press("play")
        while ((screen as Screen.WorldMap).world > world) press("prevWorld")
        while ((screen as Screen.WorldMap).world < world) press("nextWorld")
    }

    private fun assertFits(what: String, all: List<Button>, w: Float, h: Float) {
        for (b in all) assertTrue("$what: ${b.id} on screen at ${w}x$h", b.top >= 0 && b.bottom <= h && b.left >= 0 && b.right <= w)
        for (i in all.indices) for (j in i + 1 until all.size) {
            val b = all[i]
            val o = all[j]
            assertFalse("$what: ${b.id} overlaps ${o.id} at ${w}x$h", b.left < o.right && o.left < b.right && b.top < o.bottom && o.top < b.bottom)
        }
    }

    // ------------------------------------------------------------------ where it shows

    @Test
    fun `PRACTICE shows under cleared stages only bosses included and Training once the tutorial is done`() {
        val p = progress("1-1" to 1, "1-2" to 3, "1-5" to 1)
        val m = menu(p)
        m.openWorld(1)
        val ids = m.ids()
        assertTrue(ids.toString(), "practice:1-1" in ids && "practice:1-2" in ids)
        assertTrue("a cleared boss stage: $ids", "practice:1-5" in ids)
        assertFalse("not cleared: $ids", "practice:1-3" in ids || "practice:1-4" in ids)
        m.press("practice:1-3")
        assertEquals("an uncleared stage can't be practised", Screen.WorldMap(1), m.screen)
        m.openWorld(0)
        assertTrue("Training, tutorial done: ${m.ids()}", "practice:0-1" in m.ids())

        val fresh = menu(Progress(), tutorialDone = false)
        fresh.openWorld(0)
        assertFalse("before the tutorial: ${fresh.ids()}", fresh.ids().any { it.startsWith("practice:") })
        fresh.openWorld(1)
        assertFalse(fresh.ids().any { it.startsWith("practice:") })
    }

    @Test
    fun `never for the daily Endless or Zen`() {
        val m = menu(progress("1-1" to 1))
        assertFalse(m.ids().any { it.startsWith("practice") })
        for (id in listOf("daily", "endless", "zen")) {
            val before = m.screen
            m.press(id)
            val s = m.screen
            if (s is Screen.Playing) {
                assertFalse("$id is no practice", s.practice)
                assertTrue(m.ids().none { it == "retry" || it == "flag" })
                m.press("pause")
                assertTrue(m.ids().none { it == "retry" || it == "flag" })
                m.press("quit")
            }
            if (m.screen != before) m.back()
        }
    }

    @Test
    fun `practice from World 3 needs Full Flight - without it the practice button is gone and a direct press opens the paywall`() {
        val p = progress("1-1" to 1, "2-1" to 1, "3-1" to 1, "3-2" to 1)
        val m = menu(p)
        assertTrue(m.fullFlight)
        assertTrue(m.canPractice(content.stage("3-2")))
        m.setFullFlight(false)
        assertTrue("World 1 is free", m.canPractice(content.stage("1-1")))
        assertTrue("World 2 is free (#130)", m.canPractice(content.stage("2-1")))
        assertTrue("3-1 is the free taste, practice and all (#277)", m.canPractice(content.stage("3-1")))
        assertFalse("the rest of World 3 needs Full Flight", m.canPractice(content.stage("3-2")))
        m.openWorld(3)
        assertEquals(listOf("practice:3-1"), m.ids().filter { it.startsWith("practice:") })
        m.press("practice:3-2")
        assertEquals("the grown-up check first (#32)", Screen.WorldMap(3), (m.screen as Screen.ParentGate).back)
        assertTrue(PracticeRules.needsFullFlight(7) && !PracticeRules.needsFullFlight(2) && !PracticeRules.needsFullFlight(1) && !PracticeRules.needsFullFlight(0))
    }

    @Test
    fun `the map's PRACTICE IRON and cards fit and never overlap on every screen`() {
        // Every stage cleared, some with 3 stars (Iron and its target line show too).
        val p = progress(*content.stages.map { it.id to (if (it.id.endsWith("1") || it.id.endsWith("3")) 3 else 1) }.toTypedArray())
        val m = menu(p)
        for (world in m.worlds) {
            m.openWorld(world)
            for ((w, h) in sizes) {
                val all = m.buttons(w, h)
                assertFits("world $world", all, w, h)
                for (b in all.filter { it.id.startsWith("practice:") }) {
                    val id = b.id.removePrefix("practice:")
                    val card = all.single { it.id == "stage:$id" }
                    assertEquals("under its card", card.left, b.left)
                    assertTrue(b.top > card.bottom)
                    // Below the Iron button when it shows (the target time is on the card now, #153).
                    all.singleOrNull { it.id == "iron:$id" }?.let { iron ->
                        assertTrue("$id: below IRON (${b.top} vs ${iron.bottom})", b.top >= iron.bottom + 2f * h / 100f)
                    }
                }
            }
            m.back()
        }
    }

    @Test
    fun `practice buttons share one row per world when only some stages have Iron - issue 98`() {
        // Night City and Sky Castle: Iron open on the first two stages only (3 stars), every stage cleared.
        for (world in listOf(6, 7, 1)) {
            val p = progress(*content.stages.filter { Progress.worldOf(it.id) == world }.map { st ->
                st.id to (if (st.id.endsWith("-1") || st.id.endsWith("-2")) 3 else 1)
            }.toTypedArray())
            val m = menu(p)
            m.openWorld(world)
            for ((w, h) in sizes) {
                val all = m.buttons(w, h)
                assertTrue("world $world: some IRON", all.any { it.id.startsWith("iron:") })
                assertTrue("world $world: a card without IRON", all.any { b -> b.id.startsWith("stage:") && all.none { it.id == "iron:" + b.id.removePrefix("stage:") } })
                val practice = all.filter { it.id.startsWith("practice:") }
                assertTrue("world $world: practice under every stage (${practice.size})", practice.size >= 5)
                assertEquals("world $world at ${w}x$h: one PRACTICE row ${practice.map { it.id to it.top }}", 1, practice.map { it.top }.distinct().size)
                assertFits("world $world", all, w, h)
            }
        }
    }

    // ------------------------------------------------------------------ picking a start

    @Test
    fun `the start screen offers the start and every checkpoint and Iron only when it is open`() {
        val m = menu(progress("0-2" to 1, "1-1" to 3))
        m.openWorld(0)
        m.press("practice:0-2")
        assertEquals(Screen.PracticeStart("0-2"), m.screen)
        assertEquals(3, m.startPoints("0-2"))
        assertEquals(listOf("back", "pstart:0", "pstart:1", "pstart:2"), m.ids())
        val labels = m.buttons(1920f, 1080f).drop(1).map { it.label }
        assertEquals(listOf("START", "CHECKPOINT 1", "CHECKPOINT 2"), labels)
        for ((w, h) in sizes) assertFits("start screen", m.buttons(w, h), w, h)
        m.press("piron")
        assertEquals("no Iron at 1 star", Screen.PracticeStart("0-2"), m.screen)
        m.press("pstart:9")
        assertEquals("no such start point", Screen.PracticeStart("0-2"), m.screen)
        m.press("pstart:2")
        assertEquals(Screen.Playing("0-2", practice = true, start = 2), m.screen)

        m.press("pause")
        m.press("quit")
        assertEquals(Screen.WorldMap(0), m.screen)
        m.openWorld(1)
        m.press("practice:1-1")
        assertTrue("3 stars: Iron can be practised", "piron" in m.ids())
        m.press("piron")
        assertEquals(Screen.PracticeStart("1-1", iron = true), m.screen)
        assertEquals("IRON: ON", m.buttons(1920f, 1080f).single { it.id == "piron" }.label)
        m.press("pstart:0")
        assertEquals(Screen.Playing("1-1", iron = true, practice = true), m.screen)
        m.back() // pause
        m.back() // resume
        m.back() // pause
        m.press("quit")
        m.press("practice:1-1")
        m.back()
        assertEquals("back goes to the stage's world", Screen.WorldMap(1), m.screen)
    }

    @Test
    fun `a practice run has RETRY beside pause and its pause menu drops a flag or goes back to it`() {
        val m = menu(progress("1-1" to 1))
        m.openWorld(1)
        m.press("practice:1-1")
        m.press("pstart:0")
        val playing = Screen.Playing("1-1", practice = true)
        assertEquals(playing, m.screen)
        assertEquals(listOf("pause", "retry", "badge"), m.ids())
        for ((w, h) in sizes) assertFits("practice HUD", m.buttons(w, h), w, h)
        m.press("retry")
        assertEquals(playing, m.screen)
        m.press("pause")
        assertEquals(listOf("resume", "retry", "flag", "toStart", "quit", "settings"), m.ids())
        for ((w, h) in sizes) assertFits("practice pause", m.buttons(w, h), w, h)
        m.press("flag")
        assertEquals("dropping a flag plays on", playing, m.screen)
        m.press("pause")
        m.press("retry")
        assertEquals("back to the flag, playing", playing, m.screen)
        // A plain run has neither.
        m.press("pause")
        m.press("quit")
        m.press("stage:1-1")
        assertEquals(listOf("pause"), m.ids())
        m.press("pause")
        assertEquals(listOf("resume", "restart", "quit", "settings"), m.ids())
    }

    // ------------------------------------------------------------------ recording nothing

    /**
     * Plays [game] with the autopilot through the same calls the view makes every tick (goals and
     * toasts each tick; a death in practice back to the flag; at the finish the menu's results,
     * and leaving the run), dying on purpose a few times on the way.
     */
    private fun playThrough(m: Menu, game: Game, session: Practice?): Game {
        var g = game
        val bot = Autopilot()
        var t = 0
        var deaths = 0
        while (g.phase != Phase.FINISHED && t++ < 60 * 60 * 6) {
            // Jump into the first few hazards with no help: deaths, hurts and retries happen.
            val input = if (deaths < 3 && t % 400 in 200..260) Input.NONE else bot.decide(g)
            g.step(input)
            m.progress.goals.tickToasts(true)
            m.progress.goals.record(g.events, g, m.progress)
            if (GameEvent.DIED in g.events) deaths++
            if (session != null && session.died(g)) g = session.retry()
            if (t == 300) session?.drop(g)
        }
        assertEquals(Phase.FINISHED, g.phase)
        m.finishedRun(g)
        m.progress.goals.leftRun(g)
        return g
    }

    @Test
    fun `a practice run through the normal finish records nothing at all`() {
        val p = progress("1-1" to 1, "1-2" to 1)
        val m = menu(p)
        m.openWorld(1)
        m.press("practice:1-2")
        m.press("pstart:0")
        val before = p.encode()
        val g = Game.practice("1-2")
        val session = Practice(g)
        val end = playThrough(m, g, session)
        assertTrue(end.result!!.practice)
        assertEquals("stars, bests, badges, time stars, coins, missions, stats, achievements, wardrobe, daily", before, p.encode())
        assertEquals(0, p.goals.wallet)
        val s = m.screen as Screen.Results
        assertEquals(Screen.Playing("1-2", practice = true), s.practice)
        assertFalse(s.improved || s.newIron || s.newTimeStar)
        assertEquals("RETRY", m.buttons(1920f, 1080f).single { it.id == "again" }.label)
        m.press("again")
        assertEquals("RETRY goes back to practice", Screen.Playing("1-2", practice = true), m.screen)
        // Even straight into the save, a practice result changes nothing.
        val r = end.result!!
        assertFalse(p.record(r.copy(bigCoins = r.totalBigCoins, heartsLost = 0, deaths = 0)))
        assertEquals(before, p.encode())
        assertTrue(p.goals.isVoid(end) && p.goals.isVoid(Game.practice("1-1")))
        assertFalse(p.goals.isVoid(Game.stage("1-1")))
    }


    @Test
    fun `the same run played for real does record - the check above is live`() {
        val p = progress("1-1" to 1, "1-2" to 1)
        val m = menu(p)
        m.openWorld(1)
        m.press("stage:1-2")
        val before = p.encode()
        playThrough(m, Game.stage("1-2"), null)
        assertNotEquals(before, p.encode())
        assertTrue(p.goals.wallet > 0)
    }

    @Test
    fun `practice saves and loads no ghost and plays the stage's music`() {
        assertNull(GhostStore.keyFor(Game.practice("1-1"), day))
        assertNull(GhostStore.keyFor(Game.practice("1-1", iron = true), day))
        assertEquals("1-1", GhostStore.keyFor(Game.stage("1-1"), day))
        // Practice plays the stage's own music, and the menus' on its start screen.
        assertEquals(SoundMap.musicFor(Screen.Playing("2-1"), Game.stage("2-1")), SoundMap.musicFor(Screen.Playing("2-1", practice = true), Game.practice("2-1")))
        assertEquals(Track.TITLE, SoundMap.musicFor(Screen.PracticeStart("2-1"), Game.practice("2-1")))
    }

    @Test
    fun `a practice finish during a daily-dated menu leaves the daily alone`() {
        val p = progress("1-1" to 1)
        val m = menu(p)
        val before = p.daily.encode()
        m.finished(clear("1-1", 3).copy(practice = true))
        assertEquals(before, p.daily.encode())
        assertEquals("still the 1 star it had", 1, p.starsFor("1-1"))
        assertFalse(p.ironUnlocked("1-1"))
        assertEquals(Screen.Playing("1-1", practice = true), (m.screen as Screen.Results).practice)
    }

    // ------------------------------------------------------------------ review fixes

    /** A practice session of 0-2 from its first checkpoint, the menu on that run. */
    private fun practising(): Triple<Menu, Practice, Game> {
        val m = menu(progress("0-2" to 1))
        m.openWorld(0)
        m.press("practice:0-2")
        m.press("pstart:1")
        val g = Game.practice("0-2", start = 1)
        return Triple(m, Practice(g), g)
    }

    @Test
    fun `BACK TO START forgets the flag and restores the chosen start`() {
        val (m, session, g) = practising()
        val start = g.fingerprint()
        val bot = Autopilot()
        repeat(200) { g.step(bot.decide(g)) }
        while (!g.player.onGround) g.step(bot.decide(g))
        val flag = PracticeControl.press("flag", session, g)!!
        assertEquals(PracticeControl.FLAG_SET, flag.note)
        assertTrue(session.flagged)
        assertNotEquals(start, PracticeControl.press("retry", session, g)!!.game.fingerprint())
        m.press("pause")
        val b = m.buttons(1920f, 1080f).single { it.id == "toStart" }
        assertEquals("BACK TO START", b.label)
        assertEquals("toStart", m.tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, 1920f, 1080f))
        assertEquals("playing on", Screen.Playing("0-2", practice = true, start = 1), m.screen)
        val back = PracticeControl.press("toStart", session, g)!!
        assertEquals("the chosen checkpoint, waiting for a tap", start, back.game.fingerprint())
        assertEquals(Phase.READY, back.game.phase)
        assertEquals(PracticeControl.BACK_TO_START, back.note)
        assertFalse(session.flagged)
        assertEquals("and retries go there now", start, PracticeControl.press("retry", session, back.game)!!.game.fingerprint())
    }

    @Test
    fun `no flag in mid-air - the button greys out and a late tap says so`() {
        val (m, session, g) = practising()
        g.step(Input.JUMP)
        g.step(Input.NONE)
        g.step(Input.JUMP)
        assertFalse(g.player.onGround)
        assertFalse(session.canDrop(g))
        m.press("pause")
        m.flagAllowed = session.canDrop(g)
        val b = m.buttons(1920f, 1080f).single { it.id == "flag" }
        assertFalse(b.enabled)
        assertEquals("NO FLAG IN MID-AIR", b.label)
        assertNull("a greyed flag does nothing", m.tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, 1920f, 1080f))
        assertTrue("still paused", (m.screen as Screen.Playing).paused)
        val out = PracticeControl.press("flag", session, g)!!
        assertEquals(PracticeControl.NO_FLAG_HERE, out.note)
        assertTrue(out.game === g)
        assertFalse(session.flagged)
    }

    @Test
    fun `the PRACTICE badge is no button and a tap on it is swallowed not a jump`() {
        val (m, _, _) = practising()
        for ((w, h) in sizes) {
            val badge = m.buttons(w, h).single { it.id == "badge" }
            assertFalse("not a control", badge.enabled)
            val x = (badge.left + badge.right) / 2
            val y = (badge.top + badge.bottom) / 2
            // The view gives a touch to the menu, not the game, when any button is under it.
            assertEquals("badge", m.buttons(w, h).firstOrNull { (x to y) in it }?.id)
            assertNull(m.tap(x, y, w, h))
            assertEquals(Screen.Playing("0-2", practice = true, start = 1), m.screen)
            assertFits("practice HUD", m.buttons(w, h), w, h)
        }
    }

    @Test
    fun `dying 3 times then finishing shows 3 deaths and the hearts of the clearing attempt`() {
        val m = menu(progress("1-1" to 1))
        m.openWorld(1)
        m.press("practice:1-1")
        m.press("pstart:0")
        var g = Game.practice("1-1")
        val session = Practice(g)
        g.step(Input.JUMP)
        var n = 0
        while (session.deaths < 3) {
            val before = g
            g = session.step(g, Input.NONE)
            if (g !== before) g.step(Input.JUMP)
            check(n++ < 60 * 60) { "never died 3 times" }
        }
        val bot = Autopilot()
        while (g.phase != Phase.FINISHED) g = session.step(g, bot.decide(g))
        assertEquals("each copy from the flag starts with no deaths", 0, g.result!!.deaths)
        m.finishedRun(g, practiceDeaths = session.deaths)
        val s = m.screen as Screen.Results
        assertEquals(3, s.practiceDeaths)
        val line = PracticeControl.resultsLine(g.result!!, s.practiceDeaths)
        assertTrue(line, line.endsWith("deaths 3"))
        assertTrue(line, "hearts lost this attempt ${g.result!!.heartsLost}" in line)
    }
}
