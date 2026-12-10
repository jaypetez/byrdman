package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Bird
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Replay
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** BirdsShopTest's checks that read files (Menu.kt's source, ghost files), so JVM only. */
class BirdsShopFilesTest {
    @Test
    fun `a ghost saved for one bird never shows for another`() {
        val dir = java.nio.file.Files.createTempDirectory("ghosts").toFile()
        try {
            val store = GhostStore(dir)
            val game = Game.stage("0-1", bird = Bird.GLIDER)
            val rec = playOut(game)
            val key = GhostStore.keyFor(game, LocalDate(2026, 11, 28))!!
            assertTrue(store.offer(key, game.result!!, rec))
            assertEquals(listOf("0-1.glider"), store.keys())
            assertEquals(Bird.GLIDER, store.load("0-1.glider")!!.replay.bird)
            assertNull("the standard bird's key has no ghost", store.load("0-1"))
            assertFalse("a glider run isn't offered as the standard bird's", store.offer("0-1", game.result!!, rec))
        } finally {
            dir.deleteRecursively()
        }
    }
}

/** Plays [game] with the autopilot to its finish, recording it. */
private fun playOut(game: Game): Replay {
    val rec = com.jaypetez.byrdman.core.Recorder(game)
    val bot = com.jaypetez.byrdman.core.Autopilot()
    var t = 0
    while (t++ < 60 * 60 * 5 && game.phase != com.jaypetez.byrdman.core.Phase.FINISHED) rec.step(bot.decide(game))
    return rec.replay()
}
