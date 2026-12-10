package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.playOut
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Whole games played through the same inputs a person uses (tap, hold, swipe down, swipe
 * right), start to finish. No mocks and no shortcuts into the game's state.
 */
class EndToEndTest {
    private val minute = 60 * Config.TICKS_PER_SECOND

    @Test
    fun `autopilot plays three minutes of Endless on 60 seeds without a hit`() {
        for (seed in 1L..60L) {
            val rec = Recorder(Game.endless(seed))
            val bot = Autopilot()
            var lastScore = 0
            repeat(3 * minute) { t ->
                rec.step(bot.decide(rec.game))
                val g = rec.game
                if (g.phase == Phase.GAME_OVER || g.heartsLost > 0) {
                    fail("seed $seed: ${g.deathCause ?: "hit"} at tick ${g.tick}\n${AsciiRenderer.render(g)}\nreplay: ${rec.replay().encode()}")
                }
                assertTrue(g.score >= lastScore, "score went down at $t")
                lastScore = g.score
            }
            val g = rec.game
            assertEquals(Config.ENDLESS_MAX_SPEED, g.speed, "seed $seed reached top speed")
            assertTrue(g.coinsCollected > 30, "seed $seed: coins ${g.coinsCollected}")
        }
    }

    @Test
    fun `the training stage is finished flawless and the replay reproduces it`() {
        val game = Game.stage("0-1")
        val rec = playOut(game)
        val r = game.result ?: fail("not finished\n${AsciiRenderer.render(game)}")
        assertTrue(r.flawless, "$r")
        assertTrue(r.stars >= 2)
        val text = rec.replay().encode()
        assertTrue(text.length < 1000, "replay is compact: ${text.length} chars")
        val again = Replay.decode(text).play()
        assertEquals(game.fingerprint(), again.fingerprint())
        assertEquals(r, again.result)
    }

    @Test
    fun `scripted taps - jumping blindly every second does not get through Endless`() {
        val g = Game.endless(3)
        g.step(Input.JUMP)
        var t = 0
        while (g.phase == Phase.RUNNING && t < 10 * minute) {
            g.step(Input(jumpHeld = t % 60 < 12))
            t++
        }
        assertTrue(g.phase == Phase.GAME_OVER || g.player.blocked, "blind jumping should fail: ${g.phase}")
    }
}
