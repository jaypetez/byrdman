package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

class TutorialTest {
    private var budget = 0

    /** Steps [g] once; fails a test whose loop runs away instead of hanging the build. */
    private fun stepG(g: Game, input: Input) {
        if (++budget > 100_000) throw AssertionError("a test loop ran away")
        g.step(input)
    }

    /** The right gesture for each prompt, and one that is wrong for it. */
    private fun right(m: Move) = when (m) {
        Move.TAP, Move.DOUBLE_JUMP, Move.HOLD -> Input.JUMP
        Move.SLIDE -> Input.SLIDE
        Move.THROW -> Input.THROW
    }

    private fun wrong(m: Move) = when (m) {
        Move.TAP, Move.DOUBLE_JUMP, Move.HOLD -> Input.SLIDE
        Move.SLIDE, Move.THROW -> Input.JUMP
    }

    /** The highest the player got while holding after the hold prompt. */
    private var peak = 0f

    /**
     * Plays 0-1 as a new player would: the autopilot between prompts, and at each prompt first a
     * wrong gesture, then the right one. A held jump is held for [holdTicks]. With [quickTaps],
     * a tap or double-jump prompt gets a one-tick tap and then no input until the player lands.
     */
    private fun learn(
        tut: Tutorial,
        holdTicks: Int = 24,
        quickTaps: Boolean = false,
        onPrompt: (Game, TutorialStep) -> Unit = { _, _ -> },
    ): Game {
        val g = Game.stage(Tutorial.STAGE)
        val bot = Autopilot()
        var forced = 0
        var hands = false
        peak = 0f
        stepG(g, Input.JUMP) // the first tap starts the run
        var t = 0
        while (g.phase != Phase.FINISHED && t++ < 20_000) {
            val step = tut.current
            val input = if (step != null) {
                onPrompt(g, step)
                val tick = g.tick
                assertFalse("${step.move}: a wrong gesture is ignored", tut.accept(wrong(step.move), holding = false))
                if (step.move == Move.HOLD) assertFalse("a quick tap is not a hold", tut.accept(Input.JUMP, holding = false))
                assertEquals("still waiting on the same stop", step, tut.current)
                assertEquals("the game did not move", tick, g.tick)
                assertTrue("${step.move}: the right gesture goes on", tut.accept(right(step.move), holding = true))
                assertNull(tut.current)
                if (step.move == Move.HOLD) forced = holdTicks
                if (quickTaps && (step.move == Move.TAP || step.move == Move.DOUBLE_JUMP)) hands = true
                bot.reset()
                right(step.move)
            } else if (hands) {
                Input.NONE // hands off: just the tap, wait in the air for the next prompt
            } else if (forced > 0) {
                forced--
                Input.JUMP
            } else if (!tut.done && tut.steps[tut.index].move == Move.DOUBLE_JUMP && !g.player.onGround) {
                Input.NONE // a learner waits for the prompt in the air
            } else {
                bot.decide(g)
            }
            stepG(g, input)
            if (hands && g.player.onGround && input == Input.NONE) hands = false
            if (forced > 0) peak = maxOf(peak, g.player.y)
            tut.check(g)
        }
        return g
    }

    @Test
    fun `every stop sits in 0-1 in order`() {
        val g = Game.stage(Tutorial.STAGE)
        val tut = Tutorial(g.level.chunkStarts)
        assertEquals(Tutorial.TRAINING.size, tut.spots.size)
        assertEquals(listOf(Move.TAP, Move.TAP, Move.DOUBLE_JUMP, Move.HOLD, Move.THROW, Move.SLIDE), tut.steps.map { it.move })
        tut.spots.zipWithNext().forEach { (a, b) -> assertTrue("$a before $b", a.endInclusive <= b.start) }
    }

    @Test
    fun `a learner sees every prompt the game waits at each and 0-1 is finished flawless`() {
        val tut = Tutorial(Game.stage(Tutorial.STAGE).level.chunkStarts)
        val xs = ArrayList<Float>()
        val g = learn(tut) { game, step ->
            xs += game.player.x
            val spot = tut.spots[tut.index]
            assertTrue("${step.move} at ${game.player.x} in $spot", game.player.x in spot)
        }
        assertEquals(listOf(Move.TAP, Move.TAP, Move.DOUBLE_JUMP, Move.HOLD, Move.THROW, Move.SLIDE), tut.shown)
        assertTrue(tut.done)
        assertFalse(tut.skipped)
        val r = g.result!!
        assertTrue("finished flawless: $r", r.flawless)
        assertTrue("the held jump rose over 4 tiles: $peak", peak - 36f > 4 * 18f)
        println("prompts at x = $xs")
    }

    @Test
    fun `one quick tap at each jump prompt is enough to clear both gaps`() {
        val tut = Tutorial(Game.stage(Tutorial.STAGE).level.chunkStarts)
        val g = learn(tut, quickTaps = true)
        assertEquals(listOf(Move.TAP, Move.TAP, Move.DOUBLE_JUMP, Move.HOLD, Move.THROW, Move.SLIDE), tut.shown)
        val r = g.result!!
        assertTrue("finished flawless: $r", r.flawless)
    }

    @Test
    fun `waiting starts only at a stop and a quick hop over the first gap without the prompt lets it go`() {
        val g = Game.stage(Tutorial.STAGE)
        val tut = Tutorial(g.level.chunkStarts)
        stepG(g, Input.JUMP)
        while (g.player.x < tut.spots[0].start - 20) {
            stepG(g, Input.NONE)
            tut.check(g)
            assertFalse("no prompt before the first stop", tut.waiting)
        }
        // Jump early, of their own accord: in the air through the whole window.
        stepG(g, Input.JUMP)
        while (g.player.x <= tut.spots[0].endInclusive) {
            stepG(g, Input.JUMP)
            tut.check(g)
            assertFalse("no tap prompt while already in the air", tut.waiting)
        }
        assertEquals("the first stop was let go", 1, tut.index)
    }

    @Test
    fun `skip ends it and nothing waits after`() {
        val g = Game.stage(Tutorial.STAGE)
        val tut = Tutorial(g.level.chunkStarts)
        stepG(g, Input.JUMP)
        while (!tut.waiting) {
            stepG(g, Input.NONE)
            tut.check(g)
        }
        assertEquals(Move.TAP, tut.current?.move)
        tut.skip()
        assertTrue(tut.done)
        assertTrue(tut.skipped)
        assertNull(tut.current)
        assertTrue("nothing to accept: play goes on", tut.accept(Input.NONE, holding = false))
        repeat(3000) {
            stepG(g, Autopilot().decide(g))
            tut.check(g)
            assertFalse(tut.waiting)
        }
    }

    @Test
    fun `the throw prompt follows the left-handed setting`() {
        val step = Tutorial.TRAINING.single { it.move == Move.THROW }
        assertEquals("SWIPE RIGHT TO THROW", Tutorial.text(step, leftHanded = false))
        assertEquals("SWIPE LEFT TO THROW", Tutorial.text(step, leftHanded = true))
        val tap = Tutorial.TRAINING.first()
        assertEquals("only the throw is mirrored", Tutorial.text(tap, false), Tutorial.text(tap, true))
    }

    @Test
    fun `each prompt takes only its own gesture`() {
        val tut = Tutorial(listOf(0f to "a"), Move.entries.map { TutorialStep(it, "a", 0f, 1000f, "", "") })
        val all = listOf(Input.NONE, Input.JUMP, Input.SLIDE, Input.THROW)
        for (m in Move.entries) {
            // Force the wait with a game standing in the window (any state works for this check).
            val g = Game.fromRows(".".repeat(300), "#".repeat(300), "#".repeat(300))
            stepG(g, Input.JUMP)
            repeat(40) { stepG(g, Input.NONE) }
            while (!tut.waiting) {
                // Moves the double jump needs in the air: get there.
                if (m == Move.DOUBLE_JUMP && g.player.onGround) stepG(g, Input.JUMP) else stepG(g, Input.NONE)
                tut.check(g)
            }
            assertEquals(m, tut.current?.move)
            for (i in all) if (i != right(m)) assertFalse("$m ignores $i", tut.accept(i, holding = true))
            val at = tut.index
            assertTrue(tut.accept(right(m), holding = true))
            // The game plays it; a hold is kept up long enough to count.
            stepG(g, right(m))
            tut.check(g)
            if (m == Move.HOLD) repeat(Tutorial.HOLD_TICKS) { stepG(g, Input.JUMP); tut.check(g) }
            assertTrue("$m answered", tut.answered[at])
        }
        assertTrue(tut.done)
    }

    /** A long flat level with a pit at columns [pitFrom] until [pitTo] (none by default). */
    private fun flat(pitFrom: Int = 400, pitTo: Int = 400): Game {
        val ground = "#".repeat(pitFrom) + ".".repeat(pitTo - pitFrom) + "#".repeat(400 - pitTo)
        // The first press only starts the run (no jump); then the finger is up.
        return Game.fromRows(".".repeat(400), ".".repeat(400), ground, ground).also { it.step(Input.JUMP); it.step(Input.NONE) }
    }

    /** A tutorial of one [move] stop, its window [from]..[to] in world x. */
    private fun oneStop(move: Move, from: Float, to: Float) = Tutorial(listOf(0f to "a"), listOf(TutorialStep(move, "a", from, to, "", "")))

    @Test
    fun `a death brings back the stops not done from the respawn point`() {
        val g = Game.stage(Tutorial.STAGE)
        val tut = Tutorial(g.level.chunkStarts)
        // Keep the finger down the whole way: no jump prompt can show, and the first gap kills.
        stepG(g, Input.JUMP)
        while (GameEvent.RESPAWNED !in g.events) {
            stepG(g, Input.JUMP)
            tut.check(g)
            assertFalse("no prompt while the finger stays down", tut.waiting)
        }
        assertTrue("the first stop was passed unanswered", tut.answered.none { it })
        assertEquals("back to the first stop after respawning at the start", 0, tut.index)
        // Let go: the tap prompt is there again at the first gap.
        while (!tut.waiting) {
            stepG(g, Input.NONE)
            tut.check(g)
        }
        assertEquals(Move.TAP, tut.current?.move)
        assertTrue(g.player.x in tut.spots[0])
    }

    @Test
    fun `a stop answered before a death stays answered`() {
        val x0 = flat().player.x
        val pit = ((x0 + 160f) / 18f).toInt()
        val g = flat(pitFrom = pit, pitTo = pit + 15)
        val tut = Tutorial(
            listOf(0f to "a"),
            listOf(TutorialStep(Move.TAP, "a", x0 + 20f, x0 + 60f, "", ""), TutorialStep(Move.SLIDE, "a", x0 + 3000f, x0 + 3100f, "", "")),
        )
        while (!tut.waiting) { stepG(g, Input.NONE); tut.check(g) }
        assertTrue(tut.accept(Input.JUMP, holding = false))
        stepG(g, Input.JUMP); tut.check(g)
        assertTrue(tut.answered[0])
        // A short hop doesn't clear the pit ahead: die, respawn at the start.
        while (GameEvent.RESPAWNED !in g.events) { stepG(g, Input.NONE); tut.check(g); if (tut.waiting) break }
        assertEquals("the done tap stop is not asked again", 1, tut.index)
    }

    @Test
    fun `the double jump prompt waits out coyote time and counts only a real double jump`() {
        // Walk off a ledge into a pit without jumping.
        val g = flat(pitFrom = 20, pitTo = 30)
        val ledge = 20 * 18f
        val tut = oneStop(Move.DOUBLE_JUMP, ledge - 20f, ledge + 60f)
        while (!tut.waiting) {
            stepG(g, Input.NONE)
            tut.check(g)
            assertTrue("prompted before falling out", g.player.y > 0f)
        }
        assertFalse(g.player.onGround)
        assertEquals("no coyote time left: a tap now is a double jump", 0, g.player.coyote)
        assertTrue(tut.accept(Input.JUMP, holding = false))
        stepG(g, Input.JUMP)
        assertTrue(GameEvent.DOUBLE_JUMP in g.events)
        tut.check(g)
        assertTrue(tut.answered[0])
    }

    @Test
    fun `a gesture accepted but not carried out leaves the stop open`() {
        val g = flat()
        val tut = oneStop(Move.DOUBLE_JUMP, 0f, 2000f)
        stepG(g, Input.JUMP) // in the air
        while (!tut.waiting) { stepG(g, Input.NONE); tut.check(g) }
        assertTrue(tut.accept(Input.JUMP, holding = false))
        // Whatever reached the game, it wasn't a double jump.
        stepG(g, Input.NONE)
        tut.check(g)
        assertFalse(tut.answered[0])
        assertEquals("the stop is still the next one", 0, tut.index)
        assertFalse(tut.done)
    }

    @Test
    fun `the throw prompt waits for the seed cooldown and counts only a seed thrown`() {
        val g = flat()
        val x0 = g.player.x
        val tut = oneStop(Move.THROW, x0 + 60f, x0 + 600f)
        while (g.player.x < x0 + 50f) { stepG(g, Input.NONE); tut.check(g) }
        stepG(g, Input.THROW) // just before the window: the cooldown is still running inside it
        assertTrue(GameEvent.THROW in g.events)
        tut.check(g)
        while (!tut.waiting) { stepG(g, Input.NONE); tut.check(g) }
        assertEquals("prompted only once a swipe can throw", 0, g.seedCooldown)
        assertTrue(tut.accept(Input.THROW, holding = false))
        stepG(g, Input.THROW)
        assertTrue(GameEvent.THROW in g.events)
        tut.check(g)
        assertTrue(tut.answered[0])
    }

    @Test
    fun `a short tap at the hold prompt is not a hold and the prompt comes back`() {
        val g = flat()
        val x0 = g.player.x
        val tut = oneStop(Move.HOLD, x0 + 30f, x0 + 300f)
        while (!tut.waiting) { stepG(g, Input.NONE); tut.check(g) }
        // A normal ~100 ms tap: past the 60 ms hold delay (so it passes as "held" at first), then let go.
        assertTrue(tut.accept(Input.JUMP, holding = true))
        repeat(6) { stepG(g, Input.JUMP); tut.check(g) }
        stepG(g, Input.NONE)
        tut.check(g)
        assertFalse("a hop is not a held jump", tut.answered[0])
        assertFalse(tut.done)
        // It lands inside the window and is asked again; a real hold counts.
        while (!tut.waiting) { stepG(g, Input.NONE); tut.check(g) }
        assertEquals(Move.HOLD, tut.current?.move)
        assertTrue(tut.accept(Input.JUMP, holding = true))
        repeat(Tutorial.HOLD_TICKS) { stepG(g, Input.JUMP); tut.check(g) }
        assertTrue(tut.answered[0])
        assertTrue(tut.done)
    }

    @Test
    fun `a stage without the stop's chunk is refused`() {
        try {
            Tutorial(listOf(0f to "start"))
            throw AssertionError("expected a refusal")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("gap2"))
        }
    }
}
