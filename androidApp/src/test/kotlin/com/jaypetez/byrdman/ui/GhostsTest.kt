package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Assist
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.Recorder
import com.jaypetez.byrdman.core.Replay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class GhostsTest {
    @get:Rule val tmp = TemporaryFolder()

    private val dir get() = File(tmp.root, "ghosts")
    private fun store() = GhostStore(dir)

    /**
     * Plays [game] to the finish with the autopilot (after [wait] idle ticks), recording it.
     * Ticks in [idle] get no input at all (a worse run).
     */
    private fun finish(game: Game, wait: Int = 0, idle: IntRange = IntRange.EMPTY): Recorder {
        val rec = Recorder(game)
        repeat(wait) { rec.step(Input.NONE) }
        val bot = Autopilot()
        var n = 0
        while (game.phase != Phase.FINISHED && n < 60 * 60 * 5) {
            val decided = bot.decide(game)
            rec.step(if (n in idle) Input.NONE else decided)
            n++
        }
        assertEquals(Phase.FINISHED, game.phase)
        return rec
    }

    @Test
    fun `a finished run saves, loads back exactly and replays to the same end`() {
        val s = store()
        val game = Game.stage("1-1")
        val rec = finish(game, wait = 20)
        val r = game.result!!
        assertTrue(s.offer(GhostStore.stageKey("1-1"), r, rec.replay()))
        assertEquals(listOf("1-1"), s.keys())
        val g = s.load("1-1")!!
        assertEquals(rec.replay(), g.replay)
        assertEquals(r.score, g.score)
        assertEquals(r.ticks, g.ticks)
        assertEquals(Ghost.stampOf(game), g.stamp)
        assertEquals(game.fingerprint(), g.replay.play().fingerprint())
    }

    @Test
    fun `a ghost run stepped in lockstep finishes identical to the original, even when the player starts late`() {
        val game = Game.stage("1-2")
        val rec = finish(game, wait = 30)
        val run = GhostRun(Ghost(game.result!!.score, game.result!!.ticks, 0L, rec.replay()))
        val player = Game.stage("1-2")
        // The player waits longer than the ghost did: the ghost waits with him.
        repeat(90) {
            player.step(Input.NONE)
            run.follow(player)
        }
        assertEquals(Phase.READY, run.game.phase)
        assertEquals(0, run.index)
        player.step(Input(jumpHeld = true))
        run.follow(player)
        assertEquals(player.tick, run.game.tick)
        val lag = run.lag
        assertEquals(90L + 1 - run.index, lag)
        // From here on, one ghost tick per player tick, whatever the player does (here: nothing,
        // he dies and respawns, and the ghost doesn't wait for him).
        var n = 0
        var respawned = false
        while (!run.gone && n++ < 60 * 60 * 5) {
            player.step(Input.NONE)
            run.follow(player)
            respawned = respawned || player.phase == Phase.RESPAWNING
            if (!run.gone) assertEquals(lag, player.steps - run.index)
        }
        assertTrue("the player died on the way", respawned)
        assertTrue(run.gone)
        assertEquals(game.fingerprint(), run.game.fingerprint())
        assertEquals(game.result, run.game.result)
    }

    @Test
    fun `a ghost that arrives after the player started is caught up into lockstep`() {
        val game = Game.stage("1-1")
        val rec = finish(game, wait = 12)
        val ghost = Ghost(game.result!!.score, game.result!!.ticks, 0L, rec.replay())
        // On time: started together.
        val onTime = GhostRun(ghost)
        val p1 = Game.stage("1-1")
        repeat(5) { p1.step(Input.NONE); onTime.follow(p1) }
        p1.step(Input(jumpHeld = true)); onTime.follow(p1)
        val startedAt = p1.steps
        repeat(40) { p1.step(Input.NONE); onTime.follow(p1) }
        // Late: loaded 40 ticks after the start, then caught up.
        val late = GhostRun(ghost)
        late.catchUp(p1, startedAt)
        assertEquals(onTime.index, late.index)
        assertEquals(onTime.lag, late.lag)
        assertEquals(onTime.game.fingerprint(), late.game.fingerprint())
    }

    @Test
    fun `only a better unassisted run replaces the ghost, and the run must be what it claims`() {
        val s = store()
        val bestGame = Game.stage("1-1")
        val best = finish(bestGame)
        val worseGame = Game.stage("1-1")
        val worse = finish(worseGame, idle = 30..1500)
        val rb = bestGame.result!!
        val rw = worseGame.result!!
        val g = Ghost(rw.score, rw.ticks, 0L, worse.replay())
        assertTrue("the two runs differ ($rb / $rw)", g.beatenBy(rb.score, rb.ticks))
        assertTrue(s.offer("1-1", rw, worse.replay()))
        // The same run again (a tie on score and time) keeps the old one.
        assertFalse(s.offer("1-1", rw, worse.replay()))
        assertTrue(s.offer("1-1", rb, best.replay()))
        assertEquals(rb.score, s.load("1-1")!!.score)
        assertFalse(s.offer("1-1", rw, worse.replay()))
        // A result its replay doesn't reach is refused.
        assertFalse(s.offer("1-2", rb.copy(score = rb.score + 5), best.replay()))
        // Assisted runs never become ghosts.
        assertFalse(s.offer("1-2", rb.copy(assisted = true), best.replay()))
        assertFalse(s.offer("1-2", rb, best.replay().copy(assist = Assist(extraHearts = 1))))
        assertNull(s.load("1-2"))
    }

    @Test
    fun `a run offered under another stage's or day's key is refused`() {
        val s = store()
        val game = Game.stage("1-1")
        val rec = finish(game)
        assertFalse(s.offer("1-2", game.result!!, rec.replay()))
        assertFalse(s.offer(GhostStore.dailyKey(LocalDate.of(2026, 11, 26)), game.result!!, rec.replay()))
        assertEquals(emptyList<String>(), s.keys())
        val day = LocalDate.of(2026, 11, 26)
        val daily = Game.daily(DailyRecord.seedFor(day))
        val drec = finish(daily)
        assertFalse(s.offer(GhostStore.dailyKey(day.plusDays(1)), daily.result!!, drec.replay()))
        assertFalse(s.offer("1-1", daily.result!!, drec.replay()))
        assertTrue(s.offer(GhostStore.dailyKey(day), daily.result!!, drec.replay()))
    }

    @Test
    fun `Ghost rule is score first, then time`() {
        val g = Ghost(100, 500, 0L, Replay(Mode.STAGE, 0, "1-1", List(600) { 0 }))
        assertTrue(g.beatenBy(101, 900))
        assertTrue(g.beatenBy(100, 499))
        assertFalse(g.beatenBy(100, 500))
        assertFalse(g.beatenBy(99, 10))
    }

    private fun offerDaily(s: GhostStore, d: LocalDate): Boolean {
        val game = Game.daily(DailyRecord.seedFor(d))
        val rec = finish(game)
        return s.offer(GhostStore.dailyKey(d), game.result!!, rec.replay())
    }

    @Test
    fun `daily ghosts are keyed by date and only the latest few saved are kept`() {
        val s = store()
        val days = (0L..4L).map { LocalDate.of(2026, 11, 20).plusDays(it) }
        for ((i, d) in days.withIndex()) {
            assertTrue(offerDaily(s, d))
            File(dir, GhostStore.dailyKey(d) + ".txt").setLastModified(1_000_000_000_000L + i * 60_000L)
        }
        assertEquals("daily-20261124", GhostStore.dailyKey(days.last()))
        assertEquals(days.takeLast(GhostStore.KEEP_DAILIES).map(GhostStore::dailyKey), s.keys())
        val g = s.load(GhostStore.dailyKey(days.last()))!!
        assertEquals(DailyRecord.seedFor(days.last()), g.replay.seed)
        // A ghost filed under the wrong day doesn't play on that day.
        File(dir, "daily-20261123.txt").copyTo(File(dir, "daily-20261101.txt"))
        assertNull(s.load("daily-20261101"))
    }

    @Test
    fun `days from a wrong clock never push out the day just saved`() {
        val s = store()
        // Saved earlier while the phone's clock was years ahead.
        val future = (0L..3L).map { LocalDate.of(2099, 1, 1).plusDays(it) }
        for (d in future) {
            assertTrue(offerDaily(s, d))
            File(dir, GhostStore.dailyKey(d) + ".txt").setLastModified(1_000_000_000_000L)
        }
        val today = LocalDate.of(2026, 11, 26)
        assertTrue(offerDaily(s, today))
        assertNotNull("today's ghost is kept", s.load(GhostStore.dailyKey(today)))
        assertEquals(GhostStore.KEEP_DAILIES, s.keys().size)
    }

    @Test
    fun `reset deletes every ghost`() {
        val s = store()
        val game = Game.stage("0-1")
        val rec = finish(game)
        assertTrue(s.offer("0-1", game.result!!, rec.replay()))
        s.clear()
        assertEquals(emptyList<String>(), s.keys())
        assertNull(s.load("0-1"))
    }

    @Test
    fun `damaged or mismatched ghost files are ignored and removed`() {
        val s = store()
        dir.mkdirs()
        val bad = listOf(
            "", "garbage", "ghost2;score=x;ticks=1;end=0\nbyrdman2:stage:1-1:a5",
            "ghost2;score=10;ticks=5;end=0\nbyrdman2:stage:1-1:z9", "ghost2;score=10;ticks=50;end=0\nbyrdman2:stage:1-1:a5",
            "ghost2;score=10;ticks=5;end=0\nbyrdman2:stage:1-1:a9:h1",
            "ghost2;score=10;ticks=5\nbyrdman2:stage:1-1:a9",
            // A ghost of another stage saved under this name.
            "ghost2;score=10;ticks=5;end=0\nbyrdman2:stage:1-2:a9",
            // Well formed, but its inputs don't reach the finish it claims.
            "ghost2;score=10;ticks=5;end=0\nbyrdman2:stage:1-1:a9",
        )
        for (text in bad) {
            File(dir, "1-1.txt").writeText(text)
            assertNull(text, s.load("1-1"))
            assertFalse(File(dir, "1-1.txt").exists())
        }
        // A missing folder is no ghost too, and a damaged file doesn't block saving a new one.
        assertNull(GhostStore(File(tmp.root, "nothing")).load("1-1"))
        File(dir, "1-1.txt").writeText("garbage")
        val g2 = Game.stage("1-1")
        val rec = finish(g2)
        assertTrue(s.offer("1-1", g2.result!!, rec.replay()))
        assertNotNull(s.load("1-1"))
    }

    @Test
    fun `a ghost the game no longer plays the same way (content stamp) is dropped`() {
        val s = store()
        val game = Game.stage("1-1")
        val rec = finish(game)
        assertTrue(s.offer("1-1", game.result!!, rec.replay()))
        val f = File(dir, "1-1.txt")
        val text = f.readText()
        // The same run, but the stage (or physics) changed since: its end state no longer matches.
        f.writeText(text.replace(Regex("end=[0-9a-f]+"), "end=123abc"))
        assertNull(s.load("1-1"))
        assertFalse(f.exists())
        // And a stage whose chunks changed (the same inputs under another stage's name, same score claims).
        val other = Game.stage("1-2")
        val orec = finish(other)
        assertTrue(s.offer("1-2", other.result!!, orec.replay()))
        val f2 = File(dir, "1-2.txt")
        f2.writeText(f2.readText().replace("stage:1-2", "stage:1-1"))
        f2.copyTo(File(dir, "1-1.txt"))
        assertNull(s.load("1-1"))
    }

    @Test
    fun `huge or impossibly long ghost files are dropped without expanding them`() {
        val s = store()
        dir.mkdirs()
        // A tiny file that would expand to 2e9 inputs.
        val longRun = "ghost2;score=1;ticks=5;end=0\nbyrdman2:stage:1-1:" + "a9999999".repeat(200)
        File(dir, "1-1.txt").writeText(longRun)
        assertNull(s.load("1-1"))
        assertFalse(File(dir, "1-1.txt").exists())
        // Over the size limit: not even read, though it is a real ghost underneath the padding.
        val game = Game.stage("1-2")
        val rec = finish(game)
        assertTrue(s.offer("1-2", game.result!!, rec.replay()))
        val f = File(dir, "1-2.txt")
        f.appendText(" ".repeat(GhostStore.MAX_FILE_BYTES.toInt()))
        assertNull(s.load("1-2"))
        assertFalse(f.exists())
    }

    @Test
    fun `the keeper does every read and write on its executor, in order`() {
        val jobs = ArrayDeque<Runnable>()
        val keeper = GhostKeeper(store(), { jobs.addLast(it) })
        val game = Game.stage("1-1")
        val rec = finish(game)
        keeper.save("1-1", game.result!!, rec.replay())
        assertFalse("nothing written on the caller's thread", File(dir, "1-1.txt").exists())
        var loaded: Ghost? = null
        var called = false
        keeper.load("1-1") { loaded = it; called = true }
        assertFalse("nothing read on the caller's thread", called)
        keeper.clear()
        jobs.removeFirst().run()
        assertTrue(File(dir, "1-1.txt").exists())
        assertEquals(1, keeper.saved)
        jobs.removeFirst().run()
        assertTrue(called)
        assertNotNull(loaded)
        jobs.removeFirst().run()
        assertFalse("reset after the save erases it", File(dir, "1-1.txt").exists())
        assertTrue(jobs.isEmpty())
    }

    @Test
    fun `the ghost setting is a feel row that toggles and is saved`() {
        val m = Menu(Content.default, Progress(), Settings())
        val row = m.settingRows("feel").single { it.id == "ghost" }
        assertEquals("SHOW MY BEST RUN: ON", row.label(m.settings))
        val off = row.change(m.settings)
        assertFalse(off.ghost)
        assertEquals("SHOW MY BEST RUN: OFF", row.label(off))
        assertFalse(Settings.decode(off.encode()).ghost)
        assertTrue(Settings.decode("").ghost)
        assertNotEquals(off, m.settings)
    }
}
