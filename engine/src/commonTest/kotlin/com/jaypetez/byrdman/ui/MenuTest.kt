package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

class MenuTest {
    private val content = Content.parse(
        "=== start\n#\n=== finish\nF\n#\n",
        """
        === 1-1 One
        start finish
        === 1-2 Two
        start finish
        === 2-1 Three
        start finish
        """.trimIndent(),
    )
    private val w = 1920f
    private val h = 1080f

    private fun result(id: String, stars: Int) = StageResult(id, 100, 0, if (stars >= 2) 3 else 0, 3, if (stars == 3) 0 else 1, 0, 0)

    private fun Menu.tapButton(id: String) {
        val b = buttons(w, h).single { it.id == id }
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
    }

    @Test
    fun `title - play opens the map endless is locked until world 1 is done`() {
        val m = Menu(content, Progress())
        assertFalse(m.buttons(w, h).single { it.id == "endless" }.enabled)
        assertEquals("a locked button only says how to open it (#230)", Menu.HINT + "endless", m.tap(w / 2, 75 * h / 100, w, h))
        assertEquals(Screen.Title, m.screen)
        m.tapButton("play")
        assertEquals(Screen.WorldMap(1), m.screen)
    }

    @Test
    fun `stages unlock in order and worlds unlock after the last stage`() {
        val p = Progress()
        val stages = content.stages
        assertTrue(p.unlocked(stages[0], stages))
        assertFalse(p.unlocked(stages[1], stages))
        assertFalse(p.unlocked(stages[2], stages))
        p.record(result("1-1", 1))
        assertTrue(p.unlocked(stages[1], stages))
        assertFalse(p.unlocked(stages[2], stages))
        p.record(result("1-2", 2))
        assertTrue(p.unlocked(stages[2], stages))
        assertTrue(p.endlessUnlocked(stages))
    }

    @Test
    fun `play a stage finish see results and the stars are kept`() {
        val m = Menu(content, Progress())
        m.tapButton("play")
        m.tapButton("stage:1-1")
        assertEquals(Screen.Playing("1-1"), m.screen)
        m.finished(result("1-1", 2))
        val r = m.screen as Screen.Results
        assertTrue(r.improved)
        assertEquals(2, m.progress.starsFor("1-1"))
        m.tapButton("continue")
        assertEquals(Screen.WorldMap(1), m.screen)
        assertTrue(m.buttons(w, h).single { it.id == "stage:1-2" }.enabled)
        // A worse result never lowers the stars.
        m.tapButton("stage:1-1")
        m.finished(result("1-1", 1))
        assertFalse((m.screen as Screen.Results).improved)
        assertEquals(2, m.progress.starsFor("1-1"))
    }

    @Test
    fun `pause - resume restart quit and the back button`() {
        val m = Menu(content, Progress())
        m.press("stage:1-1")
        m.tapButton("pause")
        assertEquals(Screen.Playing("1-1", paused = true), m.screen)
        m.tapButton("resume")
        assertEquals(Screen.Playing("1-1"), m.screen)
        m.back()
        assertTrue((m.screen as Screen.Playing).paused)
        m.tapButton("quit")
        assertEquals(Screen.WorldMap(1), m.screen)
        m.back()
        assertEquals(Screen.Title, m.screen)
    }

    @Test
    fun `world arrows move between worlds`() {
        val p = Progress().apply { record(result("1-1", 1)); record(result("1-2", 1)) }
        val m = Menu(content, p)
        m.tapButton("play")
        assertEquals(Screen.WorldMap(2), m.screen) // opens on the furthest unlocked world
        m.tapButton("prevWorld")
        assertEquals(Screen.WorldMap(1), m.screen)
        assertTrue(m.buttons(w, h).none { it.id == "prevWorld" })
    }

    @Test
    fun `buttons fit on screen at common sizes and don't overlap`() {
        val m = Menu(content, Progress().apply { record(result("1-1", 1)); record(result("1-2", 1)) })
        for ((sw, sh) in listOf(1920f to 1080f, 2400f to 1080f, 1280f to 720f, 2960f to 1440f) + PlatformLayoutTest.TABLETS) {
            for (id in listOf<String?>(null, "play", "stage:1-1", "pause")) {
                if (id != null) m.press(id)
                val bs = m.buttons(sw, sh)
                for (b in bs) assertTrue("$b on ${sw}x$sh", b.left >= 0 && b.top >= 0 && b.right <= sw && b.bottom <= sh)
                for (a in bs) for (b in bs) if (a !== b) {
                    assertFalse("$a overlaps $b", a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom)
                }
            }
            if ((m.screen as? Screen.Playing)?.paused == false) m.back() // pause first
            if (m.screen is Screen.Playing) m.press("quit")
            if (m.screen is Screen.WorldMap) m.back()
            assertEquals(Screen.Title, m.screen)
        }
    }

    @Test
    fun `world 4 is the Desert Canyon opens only after the Snow Hawk and the map pages to it`() {
        // The real content: ten worlds and training.
        val real = Menu(Content.default, Progress())
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10), real.worlds)
        assertEquals("Desert Canyon", real.worldName(4))
        assertEquals((1..5).map { "4-$it" }, real.stagesIn(4).map { it.id })
        val p = real.progress
        val stages = Content.default.stages
        val first4 = stages.single { it.id == "4-1" }
        for (id in (1..3).flatMap { w -> (1..5).map { "$w-$it" } }) {
            assertFalse("4-1 locked before $id", p.unlocked(first4, stages))
            p.record(result(id, 1))
        }
        assertTrue(p.unlocked(first4, stages))
        assertFalse(p.unlocked(stages.single { it.id == "4-2" }, stages))
        // Play opens the newest world; the arrows page from Snowy Peaks to it and back.
        real.tapButton("play")
        assertEquals(Screen.WorldMap(4), real.screen)
        real.tapButton("prevWorld")
        assertEquals(Screen.WorldMap(3), real.screen)
        real.tapButton("nextWorld")
        assertEquals(Screen.WorldMap(4), real.screen)
    }

    @Test
    fun `world 5 is the Volcano opens only after the Vulture and the map pages to it`() {
        val real = Menu(Content.default, Progress())
        assertEquals("Mount Magma", real.worldName(5))
        assertEquals((1..5).map { "5-$it" }, real.stagesIn(5).map { it.id })
        val p = real.progress
        val stages = Content.default.stages
        val first5 = stages.single { it.id == "5-1" }
        for (id in (1..4).flatMap { w -> (1..5).map { "$w-$it" } }) {
            assertFalse("5-1 locked before $id", p.unlocked(first5, stages))
            p.record(result(id, 1))
        }
        assertTrue(p.unlocked(first5, stages))
        assertFalse(p.unlocked(stages.single { it.id == "5-2" }, stages))
        // Play opens the newest world; the arrows page from the desert to it and back (and on to the locked sky castle).
        // Play opens the newest world; the arrows page from the desert to it and back.
        real.tapButton("play")
        assertEquals(Screen.WorldMap(5), real.screen)
        real.tapButton("prevWorld")
        assertEquals(Screen.WorldMap(4), real.screen)
        real.tapButton("nextWorld")
        assertEquals(Screen.WorldMap(5), real.screen)
        assertTrue(real.buttons(1920f, 1080f).any { it.id == "nextWorld" })
    }

    @Test
    fun `world 6 is the Sky Castle opens only after the Phoenix and the map pages to it`() {
        val real = Menu(Content.default, Progress())
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10), real.worlds)
        assertEquals("Sky Castle", real.worldName(6))
        assertEquals((1..5).map { "6-$it" }, real.stagesIn(6).map { it.id })
        val p = real.progress
        val stages = Content.default.stages
        val first6 = stages.single { it.id == "6-1" }
        for (id in (1..5).flatMap { w -> (1..5).map { "$w-$it" } }) {
            assertFalse("6-1 locked before $id", p.unlocked(first6, stages))
            p.record(result(id, 1))
        }
        assertTrue(p.unlocked(first6, stages))
        assertFalse(p.unlocked(stages.single { it.id == "6-2" }, stages))
        // Play opens the newest world; the arrows page from the volcano to it and back, and no further.
        real.tapButton("play")
        assertEquals(Screen.WorldMap(6), real.screen)
        real.tapButton("prevWorld")
        assertEquals(Screen.WorldMap(5), real.screen)
        real.tapButton("nextWorld")
        assertEquals(Screen.WorldMap(6), real.screen)
        assertTrue("the Night City follows it", real.buttons(1920f, 1080f).any { it.id == "nextWorld" })
    }

    @Test
    fun `world 7 is the Night City opening after the boss of the world before it the Coral Reef after it`() {
        val real = Menu(Content.default, Progress())
        assertEquals("Night City", real.worldName(7))
        assertEquals((1..5).map { "7-$it" }, real.stagesIn(7).map { it.id })
        assertEquals(10, real.worlds.last())
        val p = real.progress
        val stages = Content.default.stages
        val first7 = stages.single { it.id == "7-1" }
        // Every world before it in turn (World 6, the Sky castle, when it is there), boss last.
        val before = real.worlds.filter { it in 1 until 7 }
        for (id in before.flatMap { w -> real.stagesIn(w).map { it.id } }) {
            assertFalse("7-1 locked before $id", p.unlocked(first7, stages))
            p.record(result(id, 1))
        }
        assertTrue(p.unlocked(first7, stages))
        assertFalse(p.unlocked(stages.single { it.id == "7-2" }, stages))
        real.tapButton("play")
        assertEquals(Screen.WorldMap(7), real.screen)
        assertTrue("the Coral Reef follows it", real.buttons(1920f, 1080f).any { it.id == "nextWorld" })
        real.tapButton("prevWorld")
        assertEquals(Screen.WorldMap(before.last()), real.screen)
    }

    @Test
    fun `world 10 is the Clockwork Tower the last world opening only after the Giant UFO`() {
        val real = Menu(Content.default, Progress())
        assertEquals("Clockwork Tower", real.worldName(10))
        assertEquals((1..5).map { "10-$it" }, real.stagesIn(10).map { it.id })
        assertEquals(10, real.worlds.last())
        val p = real.progress
        val stages = Content.default.stages
        val first10 = stages.single { it.id == "10-1" }
        for (id in real.worlds.filter { it in 1 until 10 }.flatMap { w -> real.stagesIn(w).map { it.id } }) {
            assertFalse("10-1 locked before $id", p.unlocked(first10, stages))
            p.record(result(id, 1))
        }
        assertTrue("open once the UFO (9-5) is beaten", p.unlocked(first10, stages))
        assertFalse(p.unlocked(stages.single { it.id == "10-2" }, stages))
        real.tapButton("play")
        assertEquals(Screen.WorldMap(10), real.screen)
        assertFalse("the last world: no page after it", real.buttons(1920f, 1080f).any { it.id == "nextWorld" })
        real.tapButton("prevWorld")
        assertEquals(Screen.WorldMap(9), real.screen)
    }

    @Test
    fun `world 9 is the Moon opening only after the Giant Crab the Clockwork Tower after it`() {
        val real = Menu(Content.default, Progress())
        assertEquals("Moonbeam Craters", real.worldName(9))
        assertEquals((1..5).map { "9-$it" }, real.stagesIn(9).map { it.id })
        val p = real.progress
        val stages = Content.default.stages
        val first9 = stages.single { it.id == "9-1" }
        for (id in real.worlds.filter { it in 1 until 9 }.flatMap { w -> real.stagesIn(w).map { it.id } }) {
            assertFalse("9-1 locked before $id", p.unlocked(first9, stages))
            p.record(result(id, 1))
        }
        assertTrue("open once the crab (8-5) is beaten", p.unlocked(first9, stages))
        assertFalse(p.unlocked(stages.single { it.id == "9-2" }, stages))
        real.tapButton("play")
        assertEquals(Screen.WorldMap(9), real.screen)
        assertTrue("the Clockwork Tower follows it", real.buttons(1920f, 1080f).any { it.id == "nextWorld" })
        real.tapButton("prevWorld")
        assertEquals(Screen.WorldMap(8), real.screen)
    }

    @Test
    fun `world 8 is the Coral Reef opening only after the Giant Bat the Moon after it`() {
        val real = Menu(Content.default, Progress())
        assertEquals("Bubble Reef", real.worldName(8))
        assertEquals((1..5).map { "8-$it" }, real.stagesIn(8).map { it.id })
        val p = real.progress
        val stages = Content.default.stages
        val first8 = stages.single { it.id == "8-1" }
        for (id in real.worlds.filter { it in 1 until 8 }.flatMap { w -> real.stagesIn(w).map { it.id } }) {
            assertFalse("8-1 locked before $id", p.unlocked(first8, stages))
            p.record(result(id, 1))
        }
        assertTrue("open once the bat (7-5) is beaten", p.unlocked(first8, stages))
        assertFalse(p.unlocked(stages.single { it.id == "8-2" }, stages))
        real.tapButton("play")
        assertEquals(Screen.WorldMap(8), real.screen)
        assertTrue("the Moon follows it", real.buttons(1920f, 1080f).any { it.id == "nextWorld" })
        real.tapButton("prevWorld")
        assertEquals(Screen.WorldMap(7), real.screen)
    }

    @Test
    fun `a world opens after the boss of the nearest world before it a gap in the worlds or not`() {
        fun content(worlds: List<Int>) = Content.parse(
            "=== start\n#\n=== finish\nF\n#\n",
            worlds.flatMap { w -> (1..5).map { "=== $w-$it Stage\nstart finish" } }.joinToString("\n"),
        )
        // With no World 6, World 7 opens after 5-5.
        val gap = content(listOf(1, 5, 7))
        val p = Progress()
        val first7 = gap.stages.single { it.id == "7-1" }
        for (id in (1..5).map { "5-$it" }) {
            assertFalse(p.unlocked(first7, gap.stages))
            p.record(result(id, 1))
        }
        assertTrue(p.unlocked(first7, gap.stages))
        // With World 6 there, only after 6-5.
        val full = content(listOf(1, 5, 6, 7))
        val q = Progress()
        for (id in (1..5).map { "5-$it" }) q.record(result(id, 1))
        val first7b = full.stages.single { it.id == "7-1" }
        assertFalse("not after 5-5 when World 6 is there", q.unlocked(first7b, full.stages))
        assertTrue(q.unlocked(full.stages.single { it.id == "6-1" }, full.stages))
        for (id in (1..5).map { "6-$it" }) q.record(result(id, 1))
        assertTrue(q.unlocked(first7b, full.stages))
    }

    @Test
    fun `only the first real clear of the last world's boss is the finale`() {
        fun finale(m: Menu) = (m.screen as Screen.Results).finale
        val m = Menu(Content.default, Progress())
        // The last world's boss: the Mecha Crow King, World 10's (#114; #115 replaces what plays there).
        assertEquals("10-5", m.finalStage)
        assertTrue("worked out once", m.finalStage === m.finalStage)
        // Another stage, even a boss, is no finale.
        m.finished(result("5-5", 3))
        assertFalse(finale(m))
        m.finished(result("9-5", 3))
        assertFalse("the UFO, no longer the last boss", finale(m))
        m.finished(result("10-4", 3))
        assertFalse(finale(m))
        // Not the demo, practice or an Iron clear, and none of them use up the first clear.
        m.finished(result("10-5", 3), demo = true)
        assertFalse("the demo", finale(m))
        m.finished(result("10-5", 3).copy(practice = true))
        assertFalse("practice", finale(m))
        m.finished(result("10-5", 3).copy(iron = true))
        assertFalse("an Iron clear", finale(m))
        // The Iron clear was a real clear: a fresh save's first normal clear is the one.
        val n = Menu(Content.default, Progress())
        n.finished(result("10-5", 1))
        assertTrue("the first clear", finale(n))
        n.finished(result("10-5", 3))
        assertFalse("a replay, even with more stars", finale(n))
    }

    @Test
    fun `a world once played stays open when a world is added before it`() {
        fun content(worlds: List<Int>) = Content.parse(
            "=== start\n#\n=== finish\nF\n#\n",
            worlds.flatMap { w -> (1..5).map { "=== $w-$it Stage\nstart finish" } }.joinToString("\n"),
        )
        // Played World 7 (opened by 5-5) before World 6 was built...
        val p = Progress()
        for (id in (1..5).map { "5-$it" } + "7-1") p.record(result(id, 1))
        // ...then World 6 arrives: 7-1 and 7-2 stay open, though 6-5 isn't beaten.
        val full = content(listOf(1, 5, 6, 7))
        assertFalse(p.finished("6-5"))
        assertTrue(p.unlocked(full.stages.single { it.id == "7-1" }, full.stages))
        assertTrue(p.unlocked(full.stages.single { it.id == "7-2" }, full.stages))
        assertFalse("the rest of the world still opens in turn", p.unlocked(full.stages.single { it.id == "7-3" }, full.stages))
    }

    @Test
    fun `world 3 is Snowy Peaks and opens after the Forest's boss endless still after world 1`() {
        val worlds = Content.parse(
            "=== start\n#\n=== finish\nF\n#\n",
            (1..3).flatMap { w -> (1..5).map { "=== $w-$it Stage\nstart finish" } }.joinToString("\n"),
        )
        val m = Menu(worlds, Progress())
        assertEquals(listOf(1, 2, 3), m.worlds)
        assertEquals("Snowy Peaks", m.worldName(3))
        assertEquals("Whispering Woods", m.worldName(2))
        val p = m.progress
        val stages = worlds.stages
        val first3 = stages.single { it.id == "3-1" }
        for (id in (1..2).flatMap { w -> (1..5).map { "$w-$it" } }) {
            assertFalse("3-1 locked before $id", p.unlocked(first3, stages))
            p.record(result(id, 1))
            if (id == "1-5") assertTrue(p.endlessUnlocked(stages))
        }
        assertTrue(p.unlocked(first3, stages))
        assertFalse(p.unlocked(stages.single { it.id == "3-2" }, stages))
        m.tapButton("play")
        assertEquals(Screen.WorldMap(3), m.screen)
    }

    @Test
    fun `replay tutorial on the data tab turns the tutorial back on and says when it runs`() {
        val m = Menu(content, Progress(), Settings(tutorialDone = true))
        m.tapButton("settings")
        m.tapButton("tab:data")
        val row = m.buttons(w, h).single { it.id == "set:replayTutorial" }
        assertEquals("REPLAY TUTORIAL", row.label)
        assertTrue("above reset", row.top < m.buttons(w, h).single { it.id == "set:reset" }.top)
        m.tapButton("set:replayTutorial")
        assertFalse(m.settings.tutorialDone)
        // #153: no stage code ("0-1"). (A second tap goes to Training: CopyPassTest; this content has none.)
        assertEquals(Menu.TUTORIAL_ON, m.buttons(w, h).single { it.id == "set:replayTutorial" }.label)
        m.tapButton("set:replayTutorial")
        assertFalse("tapping again keeps it on", m.settings.tutorialDone)
        assertTrue("no Training here: it stays in Settings", m.screen is Screen.Settings)
        assertEquals("progress untouched", 0, m.progress.totalStars())
        // Finishing the tutorial (the view does this) marks it done again.
        m.updateSettings { it.copy(tutorialDone = true) }
        assertEquals("REPLAY TUTORIAL", m.buttons(w, h).single { it.id == "set:replayTutorial" }.label)
    }

    @Test
    fun `a skip button shows only while the tutorial runs and the stage is unpaused`() {
        val m = Menu(content, Progress())
        m.press("stage:1-1")
        assertTrue(m.buttons(w, h).none { it.id == "skip" })
        m.tutorialOn = true
        val skip = m.buttons(w, h).single { it.id == "skip" }
        assertEquals("SKIP TUTORIAL", skip.label)
        m.tapButton("skip")
        assertEquals("skip leaves the stage running", Screen.Playing("1-1"), m.screen)
        m.tapButton("pause")
        assertTrue("not on the pause menu", m.buttons(w, h).none { it.id == "skip" })
        for ((sw, sh) in listOf(1920f to 1080f, 2400f to 1080f, 1280f to 720f, 1440f to 1080f) + PlatformLayoutTest.TABLETS) {
            m.press("resume")
            val bs = m.buttons(sw, sh)
            val b = bs.single { it.id == "skip" }
            assertTrue("$b on ${sw}x$sh", b.left >= 0 && b.right <= sw && b.bottom <= sh)
            val p = bs.single { it.id == "pause" }
            assertFalse("skip and pause apart", b.left < p.right && p.left < b.right && b.top < p.bottom && p.top < b.bottom)
            // Up in the top band beside pause, out of where a thumb taps to jump (the lower part,
            // and the right-hand side below the HUD) and above the prompt panel (from 15%).
            assertTrue("$b in the top band", b.bottom <= 0.15f * sh && b.top >= 0f)
            assertEquals("level with pause", p.top, b.top, 0.01f)
            assertTrue("$b just right of pause", b.left >= p.right && b.left - p.right < 0.05f * sh)
            m.press("pause")
        }
    }

    @Test
    fun `a new player's map opens on Training where 0-1 is`() {
        val withTraining = Content.parse(
            "=== start\n#\n=== finish\nF\n#\n",
            "=== 0-1 Training\nstart finish\n=== 1-1 One\nstart finish\n",
        )
        val m = Menu(withTraining, Progress())
        m.tapButton("play")
        assertEquals(Screen.WorldMap(0), m.screen)
        // Once the tutorial is done, or there are stars, it opens on the furthest world as before.
        val done = Menu(withTraining, Progress(), Settings(tutorialDone = true))
        done.tapButton("play")
        assertEquals(Screen.WorldMap(1), done.screen)
        val played = Menu(withTraining, Progress().apply { record(result("1-1", 1)) })
        played.tapButton("play")
        assertEquals(Screen.WorldMap(1), played.screen)
    }

    @Test
    fun `progress saves and loads and survives junk`() {
        val p = Progress().apply { record(result("1-1", 3)); record(result("2-1", 1)); recordEndless(500) }
        val again = Progress.decode(p.encode())
        assertEquals(p.stars, again.stars)
        assertEquals(500, again.endlessPowerBest)
        assertEquals("a power-up run never sets the classic best", 0, again.endlessBest)
        val junk = Progress.decode("endless=x;1-1=3;;nope;2-1=9;1-2=2")
        assertEquals(mapOf("1-1" to 3, "1-2" to 2), junk.stars)
        assertEquals(0, Progress.decode(null).totalStars())
    }
}
