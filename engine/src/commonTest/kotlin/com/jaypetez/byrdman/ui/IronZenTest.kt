package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.core.TargetTimes
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** Iron stages, time stars and Zen mode in the menus, the save and the goals. */
class IronZenTest {
    private val content = Content.default

    /** 16:9 and 4:3 phones and tablets. */
    private val sizes = listOf(1920f to 1080f, 1440f to 1080f, 2400f to 1080f, 1024f to 768f, 1280f to 720f, 2960f to 1440f) + PlatformLayoutTest.TABLETS

    /** A clear of [id] with [stars] stars, in [ticks] (the target by default), maybe Iron or assisted. */
    private fun clear(id: String, stars: Int = 3, ticks: Int = TargetTimes.ticksFor(id, powerUps = false), iron: Boolean = false, assisted: Boolean = false) =
        StageResult(
            id, ticks, 0, if (stars >= 2) 3 else 0, 3, if (stars == 3) 0 else 1, 0, 0, assisted,
            iron = iron, targetTicks = TargetTimes.ticksFor(id, powerUps = false),
        )

    private fun threeStars(vararg ids: String) = Progress().apply { for (id in ids) record(clear(id, ticks = TargetTimes.ticksFor(id, powerUps = false) + 1)) }

    private fun assertFits(what: String, all: List<Button>, w: Float, h: Float) {
        for (b in all) assertTrue("$what: ${b.id} on screen at ${w}x$h", b.top >= 0 && b.bottom <= h && b.left >= 0 && b.right <= w)
        for (i in all.indices) for (j in i + 1 until all.size) {
            val b = all[i]
            val o = all[j]
            assertFalse("$what: ${b.id} overlaps ${o.id} at ${w}x$h", b.left < o.right && o.left < b.right && b.top < o.bottom && o.top < b.bottom)
        }
    }

    // ------------------------------------------------------------------ unlocking

    @Test
    fun `Iron opens per stage at 3 stars and only there`() {
        val p = Progress().apply {
            record(clear("1-1", stars = 3, ticks = 99_999))
            record(clear("1-2", stars = 2))
        }
        val m = Menu(content, p, Settings(tutorialDone = true))
        m.press("play")
        assertEquals(Screen.WorldMap(1), m.screen)
        val ids = m.buttons(1920f, 1080f).map { it.id }
        assertTrue(ids.toString(), "iron:1-1" in ids)
        assertFalse(ids.toString(), "iron:1-2" in ids)
        m.press("iron:1-2") // not open: nothing happens
        assertEquals(Screen.WorldMap(1), m.screen)
        m.press("iron:1-1")
        assertEquals(Screen.Playing("1-1", iron = true), m.screen)
        m.press("pause")
        m.press("restart")
        assertEquals("restart keeps Iron", Screen.Playing("1-1", iron = true), m.screen)
        m.finished(clear("1-1", iron = true))
        m.press("again")
        assertEquals("again keeps Iron", Screen.Playing("1-1", iron = true), m.screen)
        m.finished(clear("1-1", iron = true))
        m.press("continue")
        m.press("stage:1-1")
        assertEquals("the plain stage is still there", Screen.Playing("1-1"), m.screen)
    }

    @Test
    fun `an unassisted Iron clear earns the badge an assisted one or a plain clear doesn't`() {
        val p = threeStars("1-1", "1-2")
        assertFalse(p.record(clear("1-1", iron = true, assisted = true, ticks = 99_999)))
        assertFalse(p.hasIron("1-1"))
        p.record(clear("1-1", ticks = 99_999))
        assertFalse(p.hasIron("1-1"))
        assertTrue(p.record(clear("1-2", iron = true, ticks = 99_999)))
        assertTrue(p.hasIron("1-2"))
        assertFalse("a second Iron clear changes nothing", p.record(clear("1-2", iron = true, ticks = 99_999)))
        assertEquals(setOf("1-2"), p.ironBadges)
    }

    @Test
    fun `a time star needs the target beaten unassisted with 3 stars`() {
        val p = Progress()
        // Under the target, but only 2 stars: no time star yet.
        assertTrue(p.record(clear("1-1", stars = 2)))
        assertFalse(p.hasTimeStar("1-1"))
        // The run that brings the third star counts.
        assertTrue(p.record(clear("1-1", stars = 3)))
        assertTrue(p.hasTimeStar("1-1"))
        val q = threeStars("1-2")
        q.record(clear("1-2", ticks = TargetTimes.ticksFor("1-2", powerUps = false) + 1))
        assertFalse("a tick too slow", q.hasTimeStar("1-2"))
        q.record(clear("1-2", assisted = true, stars = 1))
        assertFalse("assisted", q.hasTimeStar("1-2"))
        assertTrue("an Iron clear can earn it too", q.record(clear("1-2", iron = true)))
        assertTrue(q.hasTimeStar("1-2") && q.hasIron("1-2"))
    }

    @Test
    fun `a demo or void stage finish records no stars Iron badge or time star`() {
        val p = threeStars("1-1")
        val m = Menu(content, p, Settings(tutorialDone = true))
        m.finished(clear("1-1", iron = true), demo = true)
        assertFalse(p.hasIron("1-1") || p.hasTimeStar("1-1"))
        assertEquals(Screen.Results(clear("1-1", iron = true), false), m.screen)
        m.finished(clear("1-2"), demo = true)
        assertEquals("no stars from a demo", 0, p.starsFor("1-2"))
        // A void run: progress was reset while it ran.
        val game = Game.stage("0-1")
        p.goals.record(emptyList(), game, p)
        p.clear()
        val bot = com.jaypetez.byrdman.core.Autopilot()
        var t = 0
        while (game.result == null && t++ < 60 * 60 * 3) game.step(bot.decide(game))
        m.finishedRun(game)
        assertEquals("no stars from a void run", 0, p.starsFor("0-1"))
        assertTrue(p.timeStars.isEmpty() && p.ironBadges.isEmpty())
    }

    @Test
    fun `results say Iron badge and Time star only when this run earned them`() {
        val p = threeStars("1-1")
        val m = Menu(content, p, Settings(tutorialDone = true))
        m.finished(clear("1-1", iron = true))
        val first = m.screen as Screen.Results
        assertTrue(first.newIron && first.newTimeStar)
        m.finished(clear("1-1", iron = true))
        val again = m.screen as Screen.Results
        assertFalse("already earned: no note", again.newIron || again.newTimeStar)
    }

    // ------------------------------------------------------------------ the save

    @Test
    fun `badges and time stars save and load old saves load junk is dropped and reset clears them`() {
        val p = threeStars("1-1", "1-2", "2-1")
        p.record(clear("1-1", iron = true))
        p.record(clear("2-1"))
        val text = p.encode()
        assertTrue(text, text.startsWith("v=${Progress.VERSION};") && Progress.VERSION >= 5)
        assertTrue(text, ";iron=1-1;" in text && ";time=1-1,2-1;" in text)
        val back = Progress.decode(text)
        assertEquals(setOf("1-1"), back.ironBadges)
        assertEquals(setOf("1-1", "2-1"), back.timeStars)
        assertEquals(text, back.encode())

        // A version 4 save (no iron or time keys) loads with none.
        val old = Progress.decode("v=4;endless=50;1-1=3;wallet=40")
        assertEquals(3, old.starsFor("1-1"))
        assertTrue(old.ironBadges.isEmpty() && old.timeStars.isEmpty())
        assertTrue(old.ironUnlocked("1-1"))

        // Junk ids and badges on stages without 3 stars are dropped.
        val junk = Progress.decode("v=5;1-1=3;1-2=2;iron=1-1,x,,9-9-9,1-2;time=;time2=1-1")
        assertEquals(setOf("1-1"), junk.ironBadges)
        assertTrue(junk.timeStars.isEmpty())
        assertEquals(junk.encode(), Progress.decode(junk.encode()).encode())

        back.clear()
        assertTrue(back.ironBadges.isEmpty() && back.timeStars.isEmpty())
        assertTrue(Progress.decode(back.encode()).ironBadges.isEmpty())
    }

    @Test
    fun `reset progress from settings clears badges and time stars`() {
        val p = threeStars("1-1")
        p.record(clear("1-1", iron = true))
        val m = Menu(content, p, Settings(tutorialDone = true))
        m.press("settings")
        m.press("set:reset")
        m.answerGate()
        assertTrue(p.ironBadges.isEmpty() && p.timeStars.isEmpty() && p.totalStars() == 0)
    }

    // ------------------------------------------------------------------ achievements

    @Test
    fun `Iron Will and Speedster keep their badge bits and unlock from the progress`() {
        val ids = Goals.ACHIEVEMENTS.map { it.id }
        // A badge's bit is its place in the list: batch 16's two stay where they were, after the older ones.
        assertEquals(listOf("hawk", "iron", "time10"), ids.subList(17, 20))
        val stageIds = content.stages.map { it.id }.filter { !it.startsWith("0-") }.take(10)
        val p = threeStars(*stageIds.toTypedArray())
        val goals = p.goals
        val game = Game.stage("1-1")
        goals.record(emptyList(), game, p)
        assertFalse(goals.unlocked("iron"))
        assertFalse(goals.unlocked("time10"))
        p.record(clear("1-1", iron = true))
        for (id in stageIds) p.record(clear(id))
        assertEquals(10, p.timeStars.size)
        assertTrue(goals.record(emptyList(), game, p))
        assertTrue(goals.unlocked("iron"))
        assertTrue(goals.unlocked("time10"))
    }

    // ------------------------------------------------------------------ Zen

    @Test
    fun `Zen opens with Endless from the title and restart and quit keep to it`() {
        val locked = Menu(content, Progress(), Settings(tutorialDone = true))
        assertFalse(locked.buttons(1920f, 1080f).single { it.id == "zen" }.enabled)
        val p = Progress().apply { for (s in content.stages.filter { Progress.worldOf(it.id) == 1 }) record(clear(s.id, stars = 1)) }
        val m = Menu(content, p, Settings(tutorialDone = true))
        assertTrue(m.buttons(1920f, 1080f).single { it.id == "zen" }.enabled)
        m.press("zen")
        assertEquals(Screen.Playing(null, zen = true), m.screen)
        m.press("pause")
        m.press("restart")
        assertEquals(Screen.Playing(null, zen = true), m.screen)
        m.press("pause")
        m.press("quit")
        assertEquals(Screen.Title, m.screen)
    }

    @Test
    fun `a Zen run earns nothing - no stats missions coins badges or best`() {
        val p = Progress()
        val goals = p.goals
        val before = goals.encode()
        val zen = Game.zen(3)
        repeat(3000) { t ->
            zen.step(Input(jumpHeld = t % 40 < 10, throwSeed = t % 40 == 20))
            assertFalse(goals.record(zen.events, zen, p))
        }
        assertTrue(zen.coinsCollected > 0 || GameEvent.JUMP in zen.events || zen.distance > 0f)
        assertFalse(goals.leftRun(zen))
        assertEquals(before, goals.encode())
        assertEquals(0, zen.recordScore)
    }

    // ------------------------------------------------------------------ layout

    @Test
    fun `the title with Zen and a map with Iron buttons fit at 16 by 9 and 4 by 3`() {
        val p = threeStars(*content.stages.map { it.id }.toTypedArray())
        val m = Menu(content, p, Settings(tutorialDone = true))
        for ((w, h) in sizes) {
            assertFits("title", m.buttons(w, h), w, h)
            val endless = m.buttons(w, h).single { it.id == "endless" }
            val zen = m.buttons(w, h).single { it.id == "zen" }
            assertEquals("side by side", endless.top, zen.top, 0.01f)
            assertTrue("Zen is wide enough to tap", zen.right - zen.left >= 0.18f * h)
            m.press("play")
            for (world in m.worlds) {
                while ((m.screen as Screen.WorldMap).world > world) m.press("prevWorld")
                while ((m.screen as Screen.WorldMap).world < world) m.press("nextWorld")
                val bs = m.buttons(w, h)
                assertEquals(m.stagesIn(world).size, bs.count { it.id.startsWith("iron:") })
                assertFits("map $world", bs, w, h)
                // The target time is drawn under each Iron button: still on screen.
                for (b in bs.filter { it.id.startsWith("iron:") }) assertTrue(b.bottom + 6 * h / 100f <= h)
            }
            m.back()
            assertEquals(Screen.Title, m.screen)
        }
    }
}
