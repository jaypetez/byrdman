package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.core.TargetTimes
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** #291: the target time on the stage card is the one a normal run of that stage is judged against. */
class CardTargetTest {
    @Test
    fun `beating the time printed on the card earns the time star`() {
        val id = "1-3"
        // A normal stage run, built as GameView.newGame builds it (fresh save: no upgrades bought).
        val progress = Progress()
        // What the stage card prints (GameRenderer draws StageCard.targetTicks, formatted).
        val cardTicks = StageCard.targetTicks(id)
        val card = TargetTimes.format(cardTicks)
        val game = Game.stage(id, powerUps = progress.upgrades.powerUps())
        val bot = Autopilot()
        var t = 0
        while (t++ < 60 * 60 * 5 && game.phase != Phase.FINISHED && game.phase != Phase.GAME_OVER) game.step(bot.decide(game))
        val run = requireNotNull(game.result) { "the autopilot finished $id" }
        // The child finishes 1 s inside the card's time, with 3 stars (the time star is open).
        val r: StageResult = run.copy(ticks = cardTicks - 60, heartsLost = 0, deaths = 0, assisted = false)
        assertTrue("finish is under the card's $card", r.ticks < cardTicks)
        // ...and the run earns the time star.
        assertTrue("beat the card's $card in ${TargetTimes.format(r.ticks)} but targetTicks=${r.targetTicks}", r.beatTarget)
        // The results quote the card's target...
        assertEquals("Time ${TargetTimes.format(r.ticks)} (target $card)", ResumeRules.timeNote(r, timeStarOpen = true))
        // ...and a finish just over it misses the star: the card's time is the line, both ways.
        assertFalse("a finish over the card's $card", r.copy(ticks = cardTicks + 1).beatTarget)
    }
}
