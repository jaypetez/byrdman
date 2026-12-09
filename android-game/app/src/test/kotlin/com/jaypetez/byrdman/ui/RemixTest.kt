package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Assist
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.Recorder
import com.jaypetez.byrdman.core.Remix
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.audio.SoundMap
import com.jaypetez.byrdman.audio.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

/** Remix in the app: its records, unlock and Full Flight hook, menus and ghosts (DESIGN.md, "Remix mode"). */
class RemixTest {
    @get:Rule val tmp = TemporaryFolder()

    private val content = Content.default
    private val w = 1920f
    private val h = 1080f
    private val c5 = Remix.Course(482913, 5, listOf(1, 2))
    private val c10 = Remix.Course(1234, 10, listOf(1, 2, 3))

    private fun result(ticks: Int, score: Int = 100, assisted: Boolean = false) =
        StageResult(Remix.STAGE_ID, ticks, 3, 0, 0, 0, 0, score, assisted)

    /** Every stage of worlds up to [world] finished with 1 star (so world [world] + 1 is open). */
    private fun cleared(world: Int) = Progress(content.stages.filter { Progress.worldOf(it.id) in 0..world }.associate { it.id to 1 })

    private fun <T> nn(x: T?): T {
        assertNotNull(x)
        return x!!
    }

    private fun Menu.tapButton(id: String) {
        val b = buttons(w, h).single { it.id == id }
        assertTrue("'$id' is enabled", b.enabled)
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
    }

    private fun finish(game: Game): Recorder {
        val rec = Recorder(game)
        val bot = Autopilot()
        var n = 0
        while (game.phase != Phase.FINISHED && n++ < 60 * 60 * 3) rec.step(bot.decide(game))
        assertEquals(Phase.FINISHED, game.phase)
        return rec
    }

    // ------------------------------------------------------------------ records

    private fun par(c: Remix.Course) = content.remixPar(c)
    private fun stamp(c: Remix.Course) = content.remixStamp(c)
    private fun best(ticks: Int, score: Int, c: Remix.Course) = RemixBest(ticks, score, c, par(c), stamp(c))

    @Test
    fun `a best per length, by time over par - slower runs, assisted runs and other lengths leave it alone`() {
        val r = RemixRecord()
        assertNull(r.best(5))
        val p5 = par(c5)
        val first = r.record(c5, result(p5 + 60))
        assertTrue(first.newBest)
        assertEquals(p5, first.par)
        assertEquals(60, first.margin)
        assertEquals(best(p5 + 60, 100, c5), r.best(5))
        assertNull("10 pieces has its own best", r.best(10))
        assertFalse(r.record(c5, result(p5 + 61, score = 999)).newBest)
        assertEquals(p5 + 60, r.best(5)!!.ticks)
        // Assisted: shown, never recorded, even when faster.
        val assisted = r.record(c5, result(p5, assisted = true))
        assertFalse(assisted.newBest)
        assertTrue(assisted.assisted)
        assertEquals(p5 + 60, assisted.best!!.ticks)
        // A tie on margin goes to the higher score.
        assertTrue(r.record(c5, result(p5 + 60, score = 150)).newBest)
        assertTrue(r.record(c10, result(par(c10) + 100)).newBest)
        assertEquals(p5 + 60, r.best(5)!!.ticks)
        // A demo run shows the best as it stands and records nothing.
        assertEquals(RemixOutcome(c5, 10, 100, r.best(5), false, false, p5), r.shown(c5, result(10)))
        assertEquals(p5 + 60, r.best(5)!!.ticks)
    }

    @Test
    fun `courses of different widths compare by their margin over par, not their raw time`() {
        // Two 5-piece courses whose pars differ by at least two seconds.
        val courses = (0L until 300L).map { Remix.Course(it, 5, listOf(1, 2, 3, 4, 5)) }.sortedBy(::par)
        val short = courses.first()
        val long = courses.last()
        assertTrue("pars ${par(short)} and ${par(long)}", par(long) - par(short) > 120)
        val r = RemixRecord()
        // On the short course: fast in raw time, but 90 ticks over par.
        assertTrue(r.record(short, result(par(short) + 90)).newBest)
        // On the long course: far slower in raw time, but only 30 over par. That is the better run.
        val longRun = r.record(long, result(par(long) + 30))
        assertTrue(longRun.newBest)
        assertTrue(longRun.ticks > par(short) + 90)
        assertEquals(long, r.best(5)!!.course)
        // Back on the short course, 60 over par still loses to 30 over par.
        assertFalse(r.record(short, result(par(short) + 60)).newBest)
        assertEquals(30, r.best(5)!!.margin)
        // Par is the clean, flawless time: the autopilot's clean run lands close to it.
        for (c in listOf(short, long, c10)) {
            val g = Game.remix(c)
            finish(g)
            val ticks = g.result!!.ticks
            assertTrue("${c.encode()}: ran $ticks, par ${par(c)}", kotlin.math.abs(ticks - par(c)) <= par(c) / 10)
        }
    }

    @Test
    fun `bests save with the progress (version 6), old saves load without, junk is dropped, reset clears them`() {
        val p = Progress()
        p.remix.record(c5, result(par(c5) + 40, score = 40))
        p.remix.record(c10, result(par(c10) + 70))
        val text = p.encode()
        assertTrue(text, text.startsWith("v=${Progress.VERSION};") && Progress.VERSION >= 6)
        assertTrue(text, ";r.5=${par(c5) + 40}/40/5_12_482913/${par(c5)}/${stamp(c5)};" in text)
        assertTrue(text, ";r.10=${par(c10) + 70}/100/10_123_1234/${par(c10)}/${stamp(c10)}" in text)
        val back = Progress.decode(text)
        assertEquals(p.remix.best(5), back.remix.best(5))
        assertEquals(p.remix.best(10), back.remix.best(10))
        assertEquals(text, back.encode())
        // A version-5 save reads the same, with no remix bests.
        val old = Progress.decode("v=5;endless=12;1-1=3;iron=1-1")
        assertNull(old.remix.best(5))
        assertEquals(3, old.starsFor("1-1"))
        // Damaged values are dropped one by one; nothing else is lost; no remix key reads as a stage.
        val c = Remix.Course(999, 5, listOf(1))
        val good = "${par(c) + 12}/3/5_1_999/${par(c)}/${stamp(c)}"
        val junk = Progress.decode(
            "v=6;1-1=2;r.5=0/1/5_1_1/1/x;r.10=$good;r.7=$good;r.5=x;r.10=10/-1/10_1_1/1/x;r.5=$good",
        )
        assertEquals(best(par(c) + 12, 3, c), junk.remix.best(5))
        assertNull(junk.remix.best(10))
        assertEquals(mapOf("1-1" to 2), junk.stars)
        // A wrong par is dropped too (it would rank the best wrongly).
        assertNull(Progress.decode("v=6;r.5=${par(c) + 12}/3/5_1_999/${par(c) - 50}/${stamp(c)}").remix.best(5))
        p.clear()
        assertNull(p.remix.best(5))
        assertNull(p.remix.best(10))
        // A remix result never counts as a stage.
        assertFalse(p.record(result(100)))
        assertTrue(p.stars.isEmpty())
    }

    @Test
    fun `only r-5 and r-10 are remix keys - any other r-key is left for whoever owns it`() {
        val r = RemixRecord()
        for (key in listOf("r.x", "r.7", "r.", "r.5x", "r.05", "rank", "r.10.1")) assertFalse(key, r.decodeKey(key, "1"))
        assertTrue(r.decodeKey("r.5", "junk"))
        assertTrue(r.decodeKey("r.10", "junk"))
        assertNull(r.best(5))
    }

    @Test
    fun `a saved best whose course no longer builds the same pieces is dropped, and an unbuildable one never crashes`() {
        val c = Remix.Course(77, 5, listOf(1, 2))
        val saved = "${par(c) + 30}/10/${c.encode()}/${par(c)}/${stamp(c)}"
        assertNotNull(RemixRecord().also { it.decodeKey("r.5", saved) }.best(5))
        // The content changed: world 1 now has other pieces, so the same course text builds another level.
        val other = Content.parse(
            "=== start\n..\n##\n##\n=== checkpoint\nK.\n##\n##\n=== finish\nF.\n##\n##\n=== plain\no.\n##\n##\n=== plain2\noo\n##\n##\n",
            "=== 1-1 One\nstart plain plain2 finish\n=== 2-1 Two\nstart plain2 finish\n",
        )
        assertTrue(other.remixBuildable(c))
        val stale = RemixRecord(other)
        stale.decodeKey("r.5", saved)
        assertNull("stamp differs: dropped", stale.best(5))
        // Worlds with no pieces at all (a damaged or downgraded save): dropped on read, never built.
        // (Every world 1-9 has pieces now that the Moon is in: the game without it, batch 38, stands in.)
        val earth = Content(content.chunks, content.stages.filter { !it.id.startsWith("9-") })
        val nine = Remix.Course(1, 5, listOf(9))
        assertFalse(earth.remixBuildable(nine))
        assertEquals(0, earth.remixPar(nine))
        assertEquals("", earth.remixStamp(nine))
        val p = Progress.decode("v=6;1-1=1;1-2=1;1-3=1;1-4=1;1-5=1;r.5=100/1/5_9_1/50/00000000")
        assertNull(p.remix.best(5))
        val m = Menu(earth, p)
        m.press("remix")
        m.press("remixBest")
        assertEquals("RACE BEST with no buildable best does nothing", Screen.RemixMenu(5), m.screen)
    }

    @Test
    fun `the ghost of a length is only loaded for the best's own course`() {
        val r = RemixRecord()
        assertFalse(r.ghostWorthLoading(c5))
        r.record(c5, result(par(c5) + 10))
        assertTrue(r.ghostWorthLoading(c5))
        assertFalse(r.ghostWorthLoading(c5.copy(seed = 1)))
        assertFalse(r.ghostWorthLoading(c5.copy(worlds = listOf(1, 2, 3))))
        assertFalse(r.ghostWorthLoading(c10))
    }

    @Test
    fun `times show minutes, seconds and tenths, rounded up`() {
        assertEquals("0:00.0", RemixRecord.format(0))
        assertEquals("0:00.1", RemixRecord.format(1))
        assertEquals("0:01.0", RemixRecord.format(60))
        assertEquals("0:23.5", RemixRecord.format(23 * 60 + 25))
        assertEquals("1:02.0", RemixRecord.format(62 * 60))
    }

    // ------------------------------------------------------------------ unlock and Full Flight

    @Test
    fun `remix is locked until world 1 is finished, and draws from every unlocked world`() {
        val pieceWorlds = content.remixPool.keys
        assertFalse(RemixRules.available(Progress(), content.stages, fullFlight = true))
        assertFalse(RemixRules.available(cleared(0), content.stages, fullFlight = true))
        assertEquals(listOf(1), RemixRules.worlds(Progress(), content.stages, pieceWorlds))
        assertTrue(RemixRules.available(cleared(1), content.stages, fullFlight = true))
        assertEquals(listOf(1, 2), RemixRules.worlds(cleared(1), content.stages, pieceWorlds))
        assertEquals(listOf(1, 2, 3, 4), RemixRules.worlds(cleared(3), content.stages, pieceWorlds))
        assertEquals(pieceWorlds.toList(), RemixRules.worlds(cleared(9), content.stages, pieceWorlds))
        // A world with no remix pieces (Training, or one not in the content) is never drawn from.
        assertEquals(listOf(1, 2), RemixRules.worlds(cleared(1), content.stages, setOf(1, 2)))
        assertEquals(listOf(2), RemixRules.worlds(cleared(1), content.stages, setOf(0, 2)))

        val m = Menu(content, Progress())
        val locked = m.buttons(w, h).single { it.id == "remix" }
        assertFalse(locked.enabled)
        assertEquals("a locked button only says how to open it (#230)", Menu.HINT + "remix", m.tap((locked.left + locked.right) / 2, (locked.top + locked.bottom) / 2, w, h))
        m.press("remix")
        assertEquals(Screen.Title, m.screen)
    }

    @Test
    fun `remix needs Full Flight - without it REMIX opens the paywall, with it the remix menu`() {
        assertTrue(RemixRules.needsFullFlight)
        assertFalse(RemixRules.available(cleared(1), content.stages, fullFlight = false))
        val m = Menu(content, cleared(1))
        assertTrue("a menu on its own starts open", m.fullFlight && m.remixOpen)
        m.setFullFlight(false)
        assertFalse(m.remixOpen)
        assertTrue("tappable and marked Full Flight", m.buttons(w, h).single { it.id == "remix" }.let { it.enabled && it.fullFlight })
        m.press("remix")
        assertEquals(Screen.Paywall(Screen.Title), m.screen)
        m.press("back")
        m.setFullFlight(true)
        m.tapButton("remix")
        assertEquals(Screen.RemixMenu(5), m.screen)
        // Lost on the remix screen (a refund): no new course starts.
        m.setFullFlight(false)
        m.press("remixNew")
        assertEquals(Screen.RemixMenu(5), m.screen)
    }

    // ------------------------------------------------------------------ menus

    @Test
    fun `the remix screen - pick a length, play a new course, finish, see the best, race it again`() {
        val m = Menu(content, cleared(2))
        var seed = 41L
        m.remixSeeds = { seed++ }
        m.tapButton("remix")
        assertEquals(Screen.RemixMenu(5), m.screen)
        assertFalse("no best yet", m.buttons(w, h).single { it.id == "remixBest" }.enabled)
        m.tapButton("pieces:10")
        assertEquals(Screen.RemixMenu(10), m.screen)
        m.tapButton("pieces:5")
        m.tapButton("remixNew")
        val playing = m.screen as Screen.Playing
        assertEquals(Remix.STAGE_ID, playing.stageId)
        assertEquals(Remix.Course(41, 5, listOf(1, 2, 3)), playing.remix)
        // Each new course has a new seed.
        m.press("pause")
        m.press("quit")
        assertEquals(Screen.RemixMenu(5), m.screen)
        m.tapButton("remixNew")
        assertEquals(42L, (m.screen as Screen.Playing).remix!!.seed)
        // RESTART keeps the course.
        m.press("pause")
        m.press("restart")
        assertEquals(Screen.Playing(Remix.STAGE_ID, remix = Remix.Course(42, 5, listOf(1, 2, 3))), m.screen)

        // Finished: recorded, and the results say so.
        val game = Game.remix((m.screen as Screen.Playing).remix!!)
        finish(game)
        m.finishedRun(game)
        val res = m.screen as Screen.Results
        val outcome = nn(res.remix)
        assertTrue(outcome.newBest && res.improved)
        assertEquals(game.result!!.ticks, m.progress.remix.best(5)!!.ticks)
        assertEquals(game.course, m.progress.remix.best(5)!!.course)
        assertEquals(0, m.progress.totalStars() - cleared(2).totalStars())
        assertEquals("RETRY", m.buttons(w, h).single { it.id == "again" }.label)
        // RETRY plays the same course again; CONTINUE and back go to the remix screen.
        m.tapButton("again")
        assertEquals(Screen.Playing(Remix.STAGE_ID, remix = game.course), m.screen)
        m.finished(game.result!!, course = game.course)
        m.tapButton("continue")
        assertEquals(Screen.RemixMenu(5), m.screen)
        m.finished(game.result!!, course = game.course)
        m.back()
        assertEquals(Screen.RemixMenu(5), m.screen)

        // RACE BEST plays the best's own course, even after more worlds open.
        m.progress.record(StageResult("3-5", 100, 0, 0, 3, 1, 0, 0))
        m.tapButton("remixBest")
        assertEquals(Screen.Playing(Remix.STAGE_ID, remix = game.course), m.screen)
        // ...while a new course now draws from world 4 too.
        m.press("pause")
        m.press("quit")
        m.tapButton("remixNew")
        assertEquals(listOf(1, 2, 3, 4), (m.screen as Screen.Playing).remix!!.worlds)
        // The 10-piece screen opens on its own (no) best, and remembers the length.
        m.press("pause")
        m.press("quit")
        m.tapButton("pieces:10")
        assertFalse(m.buttons(w, h).single { it.id == "remixBest" }.enabled)
        m.back()
        assertEquals(Screen.Title, m.screen)
        m.tapButton("remix")
        assertEquals(Screen.RemixMenu(10), m.screen)
        m.tapButton("back")
        assertEquals(Screen.Title, m.screen)
    }

    @Test
    fun `a demo or assisted remix records nothing, and the ghost switch is the GHOST setting`() {
        val m = Menu(content, cleared(1))
        m.remixSeeds = { 5 }
        m.tapButton("remix")
        m.tapButton("remixNew")
        val game = Game.remix((m.screen as Screen.Playing).remix!!)
        finish(game)
        m.finishedRun(game, demo = true)
        assertFalse(nn((m.screen as Screen.Results).remix).newBest)
        assertNull(m.progress.remix.best(5))
        val assisted = Game.remix(game.course!!, assist = Assist(extraHearts = 1))
        finish(assisted)
        m.finishedRun(assisted)
        assertTrue((m.screen as Screen.Results).remix!!.assisted)
        assertNull(m.progress.remix.best(5))

        m.tapButton("continue")
        assertTrue(m.settings.ghost)
        assertEquals("SHOW MY BEST RUN: ON", m.buttons(w, h).single { it.id == "remixGhost" }.label)
        m.tapButton("remixGhost")
        assertFalse(m.settings.ghost)
        assertEquals("SHOW MY BEST RUN: OFF", m.buttons(w, h).single { it.id == "remixGhost" }.label)
        assertEquals(Screen.RemixMenu(5), m.screen)
        // Music: the title's on the remix screen, the Endless track in a remix.
        assertEquals(Track.TITLE, SoundMap.musicFor(m.screen, game))
        assertEquals(Track.ENDLESS, SoundMap.musicFor(Screen.Playing(Remix.STAGE_ID, remix = game.course), game))
    }

    @Test
    fun `the remix buttons fit every screen without overlapping`() {
        for ((sw, sh) in listOf(1920f to 1080f, 2400f to 1080f, 1440f to 1080f, 800f to 600f) + PlatformLayoutTest.TABLETS) {
            val m = Menu(content, cleared(1))
            val title = m.buttons(sw, sh)
            val remix = title.single { it.id == "remix" }
            for (b in title) if (b !== remix) assertFalse("REMIX overlaps ${b.id} at ${sw}x$sh", overlaps(remix, b))
            assertTrue(remix.left >= 0 && remix.right <= sw)
            m.press("remix")
            val screen = m.buttons(sw, sh)
            for (a in screen) for (b in screen) if (a !== b) assertFalse("${a.id} overlaps ${b.id} at ${sw}x$sh", overlaps(a, b))
            assertTrue(screen.all { it.left >= 0 && it.right <= sw && it.bottom <= sh })
        }
    }

    private fun overlaps(a: Button, b: Button) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    // ------------------------------------------------------------------ ghosts

    @Test
    fun `a ghost per length - saved, loaded, faster replaces it, shown only on its own course`() {
        val store = GhostStore(File(tmp.root, "ghosts"))
        val a = Game.remix(c5)
        val rec = finish(a)
        assertEquals("remix-5", GhostStore.keyFor(a, LocalDate.of(2026, 11, 28)))
        assertEquals("remix-10", GhostStore.keyFor(Game.remix(c10), LocalDate.of(2026, 11, 28)))
        assertTrue(store.offer("remix-5", a.result!!, rec.replay()))
        assertFalse("not a 10-piece run", store.offer("remix-10", a.result!!, rec.replay()))
        val g = nn(store.load("remix-5"))
        assertEquals(Mode.REMIX, g.replay.mode)
        assertEquals(c5, g.replay.course)
        assertEquals(a.fingerprint(), g.replay.play().fingerprint())
        assertNull(store.load("remix-10"))

        // A remix ghost ranks by time over its course's par, like the record: a slower raw time on
        // a longer course replaces it when its margin is smaller.
        val gMargin = g.ticks - content.remixPar(c5)
        val longer = (0L until 200L).asSequence().map { Remix.Course(it, 5, listOf(1, 2)) }
            .filter { content.remixPar(it) > content.remixPar(c5) + 60 }
            .map { c -> c to finish(Game.remix(c)) }
            .first { (c, r) -> r.game.result!!.ticks - content.remixPar(c) < gMargin }
        val longRun = longer.second.game.result!!
        assertTrue("slower in raw time", longRun.ticks > g.ticks)
        assertTrue("but less over par", store.offer("remix-5", longRun, longer.second.replay()))
        assertEquals(longer.first, nn(store.load("remix-5")).replay.course)
        // ...and the first run, now more over par than the ghost, doesn't win it back.
        assertFalse(store.offer("remix-5", a.result!!, rec.replay()))
        assertTrue(store.offer("remix-5", longRun, longer.second.replay()).not())
        File(tmp.root, "ghosts/remix-5.txt").delete()
        assertTrue(store.offer("remix-5", a.result!!, rec.replay()))
        // A stage ghost keeps its score-first rule.
        val stageGhost = Ghost(100, 500, 0, com.jaypetez.byrdman.core.Replay(Mode.STAGE, 0, "1-1", List(500) { 0 }))
        assertTrue(stageGhost.beatenBy(score = 101, ticks = 900))

        // A run that only ties keeps the older ghost.
        val slow = Game.remix(c5)
        val slowRec = Recorder(slow)
        repeat(90) { slowRec.step(Input.NONE) } // waits before the first tap: the same run, later
        val bot = Autopilot()
        var n = 0
        while (slow.phase != Phase.FINISHED && n++ < 60 * 60 * 3) slowRec.step(bot.decide(slow))
        assertEquals(a.result!!.ticks, slow.result!!.ticks)
        assertFalse("a tie", store.offer("remix-5", slow.result!!, slowRec.replay()))

        // Only on its own course: same length, another seed or other worlds, no ghost.
        assertTrue(GhostStore.showsOn(g, Game.remix(c5)))
        assertFalse(GhostStore.showsOn(g, Game.remix(c5.copy(seed = 1))))
        assertFalse(GhostStore.showsOn(g, Game.remix(c5.copy(worlds = listOf(1, 2, 3)))))
        assertTrue(GhostStore.showsOn(stageGhost, Game.stage("1-1")))
        // A file of the wrong length under a key is removed, as for stages.
        File(tmp.root, "ghosts/remix-10.txt").writeText(g.encode())
        assertNull(store.load("remix-10"))
        assertFalse(File(tmp.root, "ghosts/remix-10.txt").exists())
        // Never for a practice or Iron run, and remix keys never look like stage or daily keys.
        assertTrue(GhostStore.fits("remix-5", rec.replay()))
        assertFalse(GhostStore.fits("1-1", rec.replay()))
        assertFalse(GhostStore.fits("remix-5", com.jaypetez.byrdman.core.Replay(Mode.STAGE, 0, "remix-5", emptyList())))
    }
}
