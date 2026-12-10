package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.GROUND_TOP
import com.jaypetez.byrdman.core.TestLevels.playOut
import com.jaypetez.byrdman.core.TestLevels.run
import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** World 8's coral reef: swim sections, currents, air bubbles, jellyfish and pufferfish. */
class ReefTest {
    private val t = Config.TILE

    /**
     * Flat ground [width] wide with a water section from column [from] to column [to] (its `$` and
     * `!` markers on row 2), and [above] placed over the ground rows (top first, padded).
     */
    private fun pool(width: Int = 200, from: Int = 10, to: Int = 150, vararg above: String, startTick: Int = 0): Game {
        val rows = above.map { it.padEnd(width, '.') }.toMutableList()
        val marks = CharArray(width) { '.' }
        marks[from] = '$'
        marks[to] = '!'
        val markRow = (marks).concatToString()
        // Merge the markers into row 2 (the last of [above], or a new one).
        if (rows.isEmpty()) rows += markRow else rows[rows.size - 1] = (CharArray(width) { c -> if (marks[c] != '.') marks[c] else rows.last()[c] }).concatToString()
        rows += "#".repeat(width)
        rows += "#".repeat(width)
        return Game.custom(Level.fromRows(*rows.toTypedArray()), startTick = startTick)
    }

    // ------------------------------------------------------------------ the water

    @Test
    fun `a water section runs from its marker to the next end marker up to the surface`() {
        assertEquals(EntityKind.WATER, EntityKind.of('$'))
        assertTrue(EntityKind.WATER.marker)
        val g = pool(200, 10, 60)
        val water = g.level.sections.single()
        assertEquals(SectionKind.WATER, water.kind)
        assertEquals(10 * t, water.from)
        assertEquals(60 * t, water.to)
        assertTrue(g.level.wet && g.level.waterAt(10 * t) && g.level.waterAt(59.9f * t))
        assertFalse(g.level.waterAt(9.9f * t) || g.level.waterAt(60 * t))
        assertFalse(Level.fromRows(".....", "#####", "#####").wet)
    }

    @Test
    fun `running into the water is a splash and he swims while his middle is under the surface`() {
        val g = pool(200, 10, 60).started()
        assertFalse(g.swimming)
        var splashes = 0
        while (g.player.x < 30 * t) {
            g.step(Input.NONE)
            if (GameEvent.SPLASH in g.events) splashes++
        }
        assertEquals(1, splashes)
        assertTrue(g.swimming)
        // Out the far side, on dry ground again.
        g.until(2000) { player.x > 62 * t }
        assertFalse(g.swimming)
    }

    @Test
    fun `under water he sinks slowly never faster than a slow drift`() {
        // Stroke up off the floor, then let go: the sink speed settles slowly and stays small.
        val g = pool(200, 4, 190).started()
        g.until { swimming }
        g.step(Input.JUMP)
        g.step(Input.NONE)
        var fastestSink = 0f
        var n = 0
        while (!g.player.onGround && n++ < 400) {
            g.step(Input.NONE)
            fastestSink = minOf(fastestSink, g.player.vy)
        }
        assertTrue(g.player.onGround, "back on the sea floor")
        assertTrue(fastestSink > -0.6f && fastestSink < -0.3f, "sinks at most about 0.45 a tick: $fastestSink")
        assertEquals(GROUND_TOP, g.player.y)
    }

    @Test
    fun `a press is a stroke up about two tiles and taps climb never a jump or double jump`() {
        val g = pool(200, 4, 190).started()
        g.until { swimming && player.onGround }
        g.step(Input.JUMP)
        assertTrue(GameEvent.SWIM in g.events && GameEvent.JUMP !in g.events)
        var top = g.player.y
        repeat(60) { g.step(Input.NONE); top = maxOf(top, g.player.y) }
        val one = top - GROUND_TOP
        assertTrue(one > 1.2f * t && one < 2.4f * t, "one stroke rises $one")
        // Holding is no stronger than a tap: only a press strokes.
        val h = pool(200, 4, 190).started()
        h.until { swimming && player.onGround }
        var held = h.player.y
        repeat(60) { h.step(Input.JUMP); held = maxOf(held, h.player.y) }
        assertEquals(top, held, 0.001f)
        // Tapping keeps climbing, up to the surface, and never jumps or double jumps.
        val c = pool(200, 4, 190).started()
        c.until { swimming && player.onGround }
        var high = 0f
        var jumps = 0
        repeat(400) { i ->
            c.step(if (i % 16 == 0) Input.JUMP else Input.NONE)
            high = maxOf(high, c.player.y)
            if (GameEvent.JUMP in c.events || GameEvent.DOUBLE_JUMP in c.events) jumps++
        }
        assertEquals(0, jumps)
        assertTrue(high + Config.PLAYER_H / 2 > Config.WATER_SURFACE, "climbed to the surface: $high")
        // At the surface he bobs out and drops back in: the air above the water is no place to stay.
        assertTrue(high < Config.WATER_SURFACE + 2 * t, "no leap out of the water: $high")
    }

    @Test
    fun `a swipe down dives on the sea floor it is the usual slide`() {
        val g = pool(200, 4, 190).started()
        g.until { swimming && player.onGround }
        repeat(3) { g.step(if (it == 0) Input.JUMP else Input.NONE) }
        val y = g.player.y
        g.step(Input.SLIDE)
        assertTrue(g.player.vy <= -Config.SWIM_DIVE * Config.SWIM_DRAG_DOWN + 0.01f, "diving: ${g.player.vy}")
        assertTrue(g.player.y < y)
        g.until { player.onGround }
        g.step(Input.SLIDE)
        assertTrue(g.player.sliding && GameEvent.SLIDE in g.events)
    }

    @Test
    fun `leaving the water hands back the double jump bobbing at the surface does not`() {
        // Climb to the surface and bob: no double jump above the water.
        val g = pool(200, 4, 190).started()
        g.until { swimming }
        var doubles = 0
        repeat(600) { i ->
            g.step(if (i % 6 == 0) Input.JUMP else Input.NONE)
            if (GameEvent.DOUBLE_JUMP in g.events) doubles++
        }
        assertEquals(0, doubles)
        // Swim out of a section mid-water: in the air past it, the double jump is his again.
        val h = pool(200, 4, 40).started()
        h.until { swimming }
        var i = 0
        while (h.player.x < 40 * t) h.step(if (i++ % 20 == 0) Input.JUMP else Input.NONE)
        h.until { !swimming }
        assertFalse(h.player.onGround)
        assertFalse(h.player.airJumpUsed)
        h.step(Input.NONE)
        h.step(Input.JUMP)
        assertTrue(GameEvent.DOUBLE_JUMP in h.events)
    }

    @Test
    fun `there is no air to run out of a whole minute on the sea floor costs nothing`() {
        val g = pool(2000, 4, 1990).started()
        g.run(60 * 60)
        assertEquals(Phase.RUNNING, g.phase)
        assertEquals(0, g.heartsLost)
        assertTrue(g.swimming)
    }

    // ------------------------------------------------------------------ currents

    @Test
    fun `a current pushes the swimmer along or holds him back and its push fades after it`() {
        assertEquals(Tile.CURRENT_BACK, Tile.of('('))
        assertEquals(Tile.CURRENT_FORWARD, Tile.of(')'))
        fun through(ch: Char): Game {
            val col = ".".repeat(30) + ch.toString().repeat(20)
            val g = pool(200, 4, 190, col, col, col).started()
            g.until(3000) { player.x > 60 * t }
            return g
        }
        val plain = pool(200, 4, 190).started().also { it.until(3000) { player.x > 60 * t } }
        val back = through('(')
        val forward = through(')')
        assertTrue(back.tick > plain.tick + 30, "held back: ${back.tick} vs ${plain.tick}")
        assertTrue(forward.tick < plain.tick - 30, "pushed on: ${forward.tick} vs ${plain.tick}")
    }

    @Test
    fun `past a current its push fades in the water quickly much sooner than in the air`() {
        // A tall current, so a swimmer stroking off the sea floor stays in it all the way across.
        val col = ".".repeat(30) + ")".repeat(20)
        val g = pool(200, 4, 190, *Array(8) { col }).started()
        g.until { swimming }
        // A stroke each time he sinks below 5 tiles: he bobs well off the floor and under the
        // surface, so only the water's grip slows the push.
        var last = Input.NONE
        fun stroke() {
            last = if (last == Input.NONE && g.player.vy <= 0f && g.player.y < 5 * t) Input.JUMP else Input.NONE
            g.step(last)
        }
        while (g.player.y < 4 * t) stroke()
        while (g.player.x < 50 * t) {
            stroke()
            assertTrue(g.swimming && !g.player.onGround, "in the current at x=${g.player.x}, y=${g.player.y}")
        }
        assertEquals(Config.CURRENT_SPEED, g.player.drift, 0.01f)
        // The last column of the current is behind him once his back clears it.
        while (g.player.x < 50 * t + 1f) stroke()
        repeat(5) { stroke() }
        assertTrue(g.player.drift > 0f, "the water holds the push a little after the current")
        repeat(35) {
            stroke()
            assertTrue(g.swimming && !g.player.onGround, "off the floor past the current, y=${g.player.y}")
        }
        // WATER_GRIP drops it in about 25 ticks; the air's drag would take about 200.
        assertEquals(0f, g.player.drift, "still drifting ${g.player.drift} 40 ticks past the current")
    }

    // ------------------------------------------------------------------ air bubbles

    @Test
    fun `an air bubble pops and lifts the swimmer and comes back after a respawn`() {
        assertEquals(EntityKind.AIR_BUBBLE, EntityKind.of('@'))
        assertTrue(EntityKind.AIR_BUBBLE.pickup && !EntityKind.AIR_BUBBLE.powerUp)
        val g = pool(200, 4, 190, ".".repeat(30) + "@").started()
        val bubble = g.level.entities.single { it.kind == EntityKind.AIR_BUBBLE }
        g.until { GameEvent.AIR_BUBBLE in events }
        assertTrue(g.isTaken(bubble))
        assertTrue(g.player.vy > Config.SWIM_STROKE, "lifted: ${g.player.vy}")
        val y = g.player.y
        repeat(20) { g.step(Input.NONE) }
        assertTrue(g.player.y > y + t, "carried up")
        assertEquals(0, g.coinsCollected, "a bubble is no coin")
    }

    // ------------------------------------------------------------------ jellyfish and pufferfish

    @Test
    fun `a jellyfish pulses up and drifts back down on its beat never jumping`() {
        assertEquals(EntityKind.JELLYFISH, EntityKind.of('x'))
        assertTrue(EntityKind.JELLYFISH.enemy && EntityKind.JELLYFISH.defeatable)
        val e = pool(200, 4, 190, ".".repeat(30) + "x", ".", ".", ".").level.entities.single { it.kind == EntityKind.JELLYFISH }
        val lifts = (0 until Config.JELLY_PERIOD * 2).map { Motion.jellyLift(e, it) }
        assertEquals(0f, lifts.min(), 0.01f)
        assertEquals(Config.JELLY_RISE, lifts.max(), 0.5f)
        for (i in 1 until lifts.size) assertTrue(kotlin.math.abs(lifts[i] - lifts[i - 1]) < 2.5f, "jumped at $i")
        // Up fast, down slow.
        assertEquals(Config.JELLY_PULSE_TICKS, (0 until Config.JELLY_PERIOD).count { Motion.jellyPulsing(e, it) })
    }

    @Test
    fun `a pufferfish swells - the tell - before it puffs up big and only puffed is it big`() {
        assertEquals(EntityKind.PUFFER, EntityKind.of('*'))
        assertTrue(EntityKind.PUFFER.enemy && EntityKind.PUFFER.defeatable)
        val e = pool(200, 4, 190, ".".repeat(30) + "*", ".", ".").level.entities.single { it.kind == EntityKind.PUFFER }
        val states = (0 until Config.PUFFER_PERIOD * 2).map { Motion.pufferState(e, it) }
        assertEquals(Config.PUFFER_PUFF_TICKS * 2, states.count { it == Motion.Puffer.PUFFED })
        for (i in 1 until states.size) {
            if (states[i] == Motion.Puffer.PUFFED && states[i - 1] != Motion.Puffer.PUFFED) {
                assertTrue((1..Config.PUFFER_SWELL_TICKS).all { states[i - it] == Motion.Puffer.SWELL }, "a puff at $i without its swell")
            }
        }
        for (tick in 0 until Config.PUFFER_PERIOD) {
            val b = Motion.enemyBox(e, tick, null)
            val big = Motion.pufferState(e, tick) == Motion.Puffer.PUFFED
            assertEquals(if (big) Config.PUFFER_BIG else Config.PUFFER_SMALL_W, b.w)
        }
    }

    @Test
    fun `jellyfish and pufferfish hurt a swimmer who does nothing and seeds beat them`() {
        // A puffer at head height on the sea floor's swimming line, met at every point of its beat.
        var hurt = 0
        for (start in 0 until Config.PUFFER_PERIOD step 20) {
            val g = pool(200, 4, 190, ".".repeat(40) + "*", ".", startTick = start).started()
            g.until(3000) { player.x > 45 * t || GameEvent.HURT in events }
            if (g.heartsLost > 0) hurt++
        }
        assertTrue(hurt > 0, "a puffer in the way hurts")
        // A seed thrown at a jellyfish ahead beats it.
        val g = pool(200, 4, 190, ".".repeat(25) + "x").started()
        g.until { swimming && player.onGround }
        var n = 0
        while (GameEvent.DEFEAT !in g.events && n++ < 200) g.step(Input.THROW)
        assertTrue(g.isDefeated(g.level.entities.single { it.kind == EntityKind.JELLYFISH }))
    }

    @Test
    fun `the autopilot swims past jellyfish and pufferfish without a hit without throwing at every arrival`() {
        val rows = arrayOf(
            ".".repeat(28) + "x" + ".".repeat(14) + "*" + ".".repeat(16) + "x",
            ".".repeat(60),
            ".".repeat(36) + "*" + ".".repeat(20) + "*",
            ".".repeat(60),
            ".".repeat(48) + "x",
            ".".repeat(60),
            ".".repeat(60),
        )
        for (start in 0 until 200 step 25) {
            val g = pool(110, 4, 90, *rows, startTick = start)
            val bot = Autopilot(allowThrow = false)
            var n = 0
            while (g.phase == Phase.READY || (g.phase == Phase.RUNNING && g.player.x < 100 * t && n++ < 4000)) g.step(bot.decide(g))
            assertEquals(0, g.heartsLost, "arriving at $start")
        }
    }

    // ------------------------------------------------------------------ state

    @Test
    fun `swim state is copied and written in the fingerprint only while swimming`() {
        val g = pool(200, 20, 60).started()
        assertFalse(" swim" in g.fingerprint())
        g.until { swimming }
        assertTrue(g.fingerprint().endsWith(" swim") || " swim " in g.fingerprint())
        val c = g.copy()
        assertEquals(g.fingerprint(), c.fingerprint())
        val bot = Autopilot()
        repeat(400) { val i = bot.decide(g); g.step(i); c.step(i) }
        assertEquals(g.fingerprint(), c.fingerprint())
        g.until(3000) { !swimming && player.x > 61 * t }
        assertFalse(" swim" in g.fingerprint())
        // A level with no water never writes it.
        val dry = Game.fromRows(".".repeat(60), "#".repeat(60), "#".repeat(60)).started()
        repeat(100) { dry.step(Input.NONE) }
        assertFalse(" swim" in dry.fingerprint())
    }

    @Test
    fun `a replay of a swim plays back exactly`() {
        val g = pool(200, 10, 150, ".".repeat(40) + "x", ".".repeat(70) + "@", ".".repeat(55) + "*")
        val rec = playOut(g, limit = 3000)
        val again = pool(200, 10, 150, ".".repeat(40) + "x", ".".repeat(70) + "@", ".".repeat(55) + "*")
        rec.replay().playOn(again)
        assertEquals(g.fingerprint(), again.fingerprint())
    }
}
