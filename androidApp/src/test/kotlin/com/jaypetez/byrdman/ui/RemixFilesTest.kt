package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.Recorder
import com.jaypetez.byrdman.core.Remix
import java.io.File
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** RemixTest's ghost-file check: it saves and loads real files ([FileGhostDir]), so JVM only. */
class RemixFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    private val content = Content.default
    private val c5 = Remix.Course(482913, 5, listOf(1, 2))
    private val c10 = Remix.Course(1234, 10, listOf(1, 2, 3))

    private fun <T> nn(x: T?): T {
        assertNotNull(x)
        return x!!
    }

    private fun finish(game: Game): Recorder {
        val rec = Recorder(game)
        val bot = Autopilot()
        var n = 0
        while (game.phase != Phase.FINISHED && n++ < 60 * 60 * 3) rec.step(bot.decide(game))
        assertEquals(Phase.FINISHED, game.phase)
        return rec
    }

    @Test
    fun `a ghost per length - saved, loaded, faster replaces it, shown only on its own course`() {
        val store = GhostStore(File(tmp.root, "ghosts"))
        val a = Game.remix(c5)
        val rec = finish(a)
        assertEquals("remix-5", GhostStore.keyFor(a, LocalDate(2026, 11, 28)))
        assertEquals("remix-10", GhostStore.keyFor(Game.remix(c10), LocalDate(2026, 11, 28)))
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
