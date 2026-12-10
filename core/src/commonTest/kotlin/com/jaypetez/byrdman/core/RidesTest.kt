package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.GROUND_TOP
import com.jaypetez.byrdman.core.TestLevels.run
import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Rides (batch 31): glider, mine cart, snowboard and bubble. */
class RidesTest {
    private val t = Config.TILE
    private val top = Config.VIEW_ROWS * Config.TILE - Config.PLAYER_H

    /**
     * Flat ground [width] tiles long with a ride marker [marker] at column [from] and its end at
     * column [to] (row 2), [extra] cells (column to char, row 2) and [pits] (columns with no ground).
     */
    private fun rideLevel(
        marker: Char, from: Int = 6, to: Int = 150, width: Int = 200,
        extra: Map<Int, Char> = emptyMap(), pits: IntRange = IntRange.EMPTY,
    ): Level {
        val row2 = CharArray(width) { c -> if (c == from) marker else if (c == to) '0' else extra[c] ?: '.' }
        val ground = (CharArray(width) { c -> if (c in pits) '.' else '#' }).concatToString()
        return Level.fromRows((row2).concatToString(), ground, ground)
    }

    private fun game(level: Level, iron: Boolean = false, zen: Boolean = false) = Game.custom(level, iron = iron, zen = zen)

    /** Runs with no input until the bird is on a ride. */
    private fun Game.mounted(): Game = apply { started(); until { ride != null } }

    // ------------------------------------------------------------------ glider

    @Test
    fun `a glider rises while held sinks when let go and stops under the top of the level`() {
        val g = game(rideLevel('1', to = 190, width = 240)).mounted()
        assertEquals(RideKind.GLIDER, g.ride)
        val y0 = g.player.y
        g.run(20, Input.JUMP)
        assertEquals(Config.GLIDER_MAX_RISE, g.player.vy, 0.001f)
        assertTrue(g.player.y > y0 + 20f, "it climbs: ${g.player.y}")
        val high = g.player.y
        g.run(40)
        assertEquals(-Config.GLIDER_MAX_SINK, g.player.vy, 0.001f)
        assertTrue(g.player.y < high, "it sinks")
        // Held long enough it reaches the top and stays there.
        g.run(200, Input.JUMP)
        assertEquals(top, g.player.y, 0.001f)
        assertEquals(RideKind.GLIDER, g.ride)
        // A glider has no gravity of its own: speed along the run is the glider's.
        val x = g.player.x
        g.run(10, Input.JUMP)
        assertEquals(10 * Config.RUN_SPEED * Config.GLIDER_SPEED, g.player.x - x, 0.01f)
    }

    @Test
    fun `past its end a glider comes down whatever you press and the bird steps off on the ground`() {
        val g = game(rideLevel('1', to = 40)).mounted()
        g.run(200, Input.JUMP)
        assertEquals(top, g.player.y, 0.001f)
        g.until { player.x >= 40 * t }
        g.step(Input.JUMP)
        assertTrue(g.rideLanding)
        assertEquals(RideKind.GLIDER, g.ride, "still on it in the air")
        assertEquals(-Config.GLIDER_LAND_SINK, g.player.vy, 0.001f)
        var dismounted = false
        var n = 0
        while (!dismounted && n++ < 200) {
            g.step(if (n % 2 == 0) Input.JUMP else Input.NONE)
            dismounted = GameEvent.DISMOUNT in g.events
        }
        assertTrue(dismounted)
        assertTrue(g.player.onGround)
        assertNull(g.ride)
        assertEquals(GROUND_TOP, g.player.y)
    }

    // ------------------------------------------------------------------ mine cart

    /** The highest the bird gets from a press now, holding [hold] ticks, until he lands. */
    private fun peak(g: Game, hold: Int): Float {
        var best = g.player.y
        var n = 0
        while ((n < hold || !g.player.onGround) && n < 200) {
            g.step(if (n++ < hold) Input.JUMP else Input.NONE)
            best = maxOf(best, g.player.y)
        }
        return best - GROUND_TOP
    }

    @Test
    fun `a cart's jump is always the same height held or tapped and it has no double jump`() {
        val tap = peak(game(rideLevel('2')).mounted().apply { run(5) }, 1)
        val held = peak(game(rideLevel('2')).mounted().apply { run(5) }, 30)
        assertEquals(tap, held, 0.001f)
        val expected = Config.CART_JUMP * Config.CART_JUMP / (2 * Config.GRAVITY)
        assertEquals(expected, held, Config.CART_JUMP)
        // On foot, holding jumps far higher than a tap: the cart really is different.
        val runTap = peak(TestLevels.flat(200).started().apply { run(5) }, 1)
        val runHeld = peak(TestLevels.flat(200).started().apply { run(5) }, 30)
        assertTrue(runHeld > runTap + 30f, "run $runTap vs $runHeld")
        // A second press in the air does nothing.
        val g = game(rideLevel('2')).mounted()
        g.run(5)
        g.step(Input.JUMP)
        g.step(Input.NONE)
        g.run(8)
        val vy = g.player.vy
        g.step(Input.JUMP)
        assertFalse(GameEvent.JUMP in g.events)
        assertEquals(vy - Config.GRAVITY, g.player.vy, 0.001f)
    }

    @Test
    fun `a glider mounted mid-jump takes over at its own climb not the jump's`() {
        val g = game(rideLevel('1', from = 10, to = 190, width = 240)).started()
        g.until { player.x >= 10 * t - 3 * Config.RUN_SPEED }
        g.step(Input.JUMP)
        assertTrue(GameEvent.JUMP in g.events)
        g.until { ride != null }
        assertTrue(g.player.vy <= Config.GLIDER_MAX_RISE, "mounted rising at ${g.player.vy}")
        g.step(Input.NONE)
        assertTrue(g.player.vy < Config.GLIDER_MAX_RISE, "let go, it heads for its sink: ${g.player.vy}")
    }

    @Test
    fun `a speed strip doesn't boost a ride during it or after`() {
        val g = game(rideLevel('2', to = 40, extra = (20..23).associateWith { '>' })).mounted()
        g.until { player.x > 25 * t }
        assertEquals(0, g.boostTicks)
        g.until { GameEvent.DISMOUNT in events }
        val x = g.player.x
        g.step(Input.NONE)
        assertEquals(Config.RUN_SPEED, g.player.x - x, 0.01f, "running pace, no boost")
    }

    @Test
    fun `a respawn back on a ride makes no MOUNT`() {
        val g = game(pitLevel(20)).mounted()
        g.until { GameEvent.DIED in events }
        g.until { GameEvent.RESPAWNED in events }
        assertEquals(RideKind.CART, g.ride)
        assertFalse(GameEvent.MOUNT in g.events)
    }

    @Test
    fun `quicksand doesn't sink a ride`() {
        val w = 200
        val row2 = (CharArray(w) { c -> if (c == 6) '2' else if (c == 150) '0' else '.' }).concatToString()
        val sand = (CharArray(w) { c -> if (c in 20..140) 's' else '#' }).concatToString()
        val g = game(Level.fromRows(row2, sand, "#".repeat(w))).mounted()
        g.until { player.x > 21 * t }
        var deepest = 0
        var n = 0
        while (g.player.x < 139 * t && g.deaths == 0 && n++ < 2000) {
            g.step(Input.NONE)
            deepest = maxOf(deepest, g.player.sink)
        }
        assertEquals(0, deepest)
        assertEquals(0, g.deaths)
        assertEquals(RideKind.CART, g.ride)
    }

    @Test
    fun `slide and throw do nothing while riding`() {
        val g = game(rideLevel('2')).mounted()
        g.run(3)
        val seeds = g.seeds
        g.step(Input.SLIDE)
        assertFalse(g.player.sliding)
        g.step(Input.THROW)
        assertEquals(seeds, g.seeds)
        assertFalse(GameEvent.THROW in g.events)
        assertTrue(g.seedsInFlight.isEmpty())
        // Off the ride the same inputs work.
        val plain = TestLevels.flat(100).started()
        plain.step(Input.SLIDE)
        assertTrue(plain.player.sliding)
    }

    @Test
    fun `a cart rolls faster than a run a board faster still a bubble slower`() {
        for ((ch, speed) in listOf('2' to Config.CART_SPEED, '3' to Config.BOARD_SPEED, '4' to Config.BUBBLE_SPEED, '1' to Config.GLIDER_SPEED)) {
            val g = game(rideLevel(ch)).mounted()
            g.run(2)
            val x = g.player.x
            g.run(20)
            assertEquals(20 * Config.RUN_SPEED * speed, g.player.x - x, 0.01f, "ride $ch")
        }
    }

    // ------------------------------------------------------------------ snowboard

    /** A high bank (rows 2-7) to the board's marker and past it, then a drop to the ground: a long time in the air. */
    private fun bankLevel(bank: Int = 7, checkpoint: Boolean = false, groundTo: Int = 200, checkpointCol: Int = 3): Level {
        val w = 200
        val rows = (14 downTo 0).map { r ->
            CharArray(w) { c ->
                when {
                    r == bank + 1 && c == 4 -> '3'
                    checkpoint && r == bank + 1 && c == checkpointCol -> 'K'
                    r == 2 && c == 150 -> '0'
                    r <= 1 && c < groundTo -> '#'
                    r <= bank && c < 40 -> '#'
                    else -> '.'
                }
            }.concatToString()
        }
        return Level.fromRows(*rows.toTypedArray())
    }

    /** Jumps off the end of the bank, holding 20 ticks, then presses again (a flip) once [flipWhen] holds. */
    private fun flipOff(g: Game = game(bankLevel()).mounted(), flipWhen: Game.() -> Boolean): Game {
        g.until { player.x > 37 * t }
        g.run(20, Input.JUMP)
        g.step(Input.NONE)
        g.until { flipWhen() }
        g.step(Input.JUMP)
        assertTrue(GameEvent.FLIP in g.events, "a press in the air flips")
        assertTrue(g.flipTicks > 0)
        g.step(Input.NONE)
        g.until { player.onGround }
        return g
    }

    @Test
    fun `a landed flip pays its coins one landed mid-flip pays nothing and does no harm`() {
        val landed = flipOff { true }
        assertTrue(GameEvent.TRICK in landed.events)
        assertEquals(1, landed.flips)
        assertEquals(Config.FLIP_COINS, landed.coinsCollected)
        assertEquals(0, landed.flipTicks)
        assertTrue(" flips=1" in landed.fingerprint())

        val wobble = flipOff { player.vy < 0f && player.y < GROUND_TOP + 30f }
        assertFalse(GameEvent.TRICK in wobble.events)
        assertEquals(0, wobble.flips)
        assertEquals(0, wobble.coinsCollected)
        assertEquals(0, wobble.flipTicks)
        assertEquals(0, wobble.heartsLost)
        assertEquals(RideKind.BOARD, wobble.ride)
    }

    @Test
    fun `dying and riding the same section again pays no more flip coins`() {
        // A checkpoint just before the board's marker, and the ground gives out at column 100 (mid-ride): a death loop.
        val g = game(bankLevel(checkpoint = true, groundTo = 100)).mounted()
        flipOff(g) { true }
        assertEquals(Config.FLIP_COINS, g.coinsCollected)
        g.until { GameEvent.DIED in events }
        g.until { phase == Phase.RUNNING }
        assertNull(g.ride, "back before the marker")
        g.until { ride != null }
        assertTrue(" nopay" in g.fingerprint())
        val again = flipOff(g) { true }
        assertEquals(Config.FLIP_COINS, again.coinsCollected, "the second ride's flip pays nothing")
        assertEquals(1, again.flips)
        assertEquals(again.fingerprint(), again.copy().fingerprint())
    }

    @Test
    fun `a run resumed after a section paid its flips doesn't pay them again - issue 246`() {
        val g = game(bankLevel(checkpoint = true)).mounted()
        flipOff(g) { true }
        assertEquals(Config.FLIP_COINS, g.coinsCollected)
        val p = g.resumePoint()!!
        assertEquals(1, p.start, "the checkpoint before the board's marker")
        assertEquals(listOf(g.level.entities.single { it.kind.ride == RideKind.BOARD }.id), p.paidRides)
        val r = Game.resumeCustom(bankLevel(checkpoint = true), p)!!.mounted()
        assertTrue(" nopay" in r.fingerprint())
        val again = flipOff(r) { true }
        assertEquals(Config.FLIP_COINS, again.coinsCollected, "the re-ride's flip pays nothing")
    }

    @Test
    fun `a run resumed at a checkpoint inside a paid board section pays no flips there either - issue 246`() {
        // Not in shipped content (checkpoints stay out of rides), but a resume must agree with a respawn.
        fun level() = bankLevel(checkpoint = true, checkpointCol = 6)
        val l = level()
        val marker = l.entities.single { it.kind.ride == RideKind.BOARD }
        val p = ResumePoint("1-1", 1, l.entities.size, 0, 0, 0, 0, 0, paidRides = listOf(marker.id))
        val r = Game.resumeCustom(level(), p)!!
        assertEquals(RideKind.BOARD, r.ride, "waiting on the board at the checkpoint inside it")
        assertTrue(" nopay" in r.fingerprint(), "the section already paid: ${r.fingerprint()}")
    }

    @Test
    fun `a long fall pays at most FLIP_MAX_PAID flips`() {
        val g = game(bankLevel(bank = 13)).mounted()
        g.until { player.x > 37 * t }
        g.run(20, Input.JUMP)
        var most = 0
        while (!g.player.onGround) {
            // Flip on until one more than is paid, then come down level (not mid-flip).
            g.step(if (g.flipTicks == 0 && g.airFlips <= Config.FLIP_MAX_PAID) Input.JUMP else Input.NONE)
            most = maxOf(most, g.airFlips)
            g.step(Input.NONE)
            most = maxOf(most, g.airFlips)
        }
        assertTrue(most > Config.FLIP_MAX_PAID, "the fall is long enough for $most flips")
        assertEquals(Config.FLIP_MAX_PAID, g.flips)
        assertEquals(Config.FLIP_MAX_PAID * Config.FLIP_COINS, g.coinsCollected)
    }

    @Test
    fun `a rock falls by the board's own speed so it lands as early before you as on foot`() {
        val w = 200
        val rows = (8 downTo 0).map { r ->
            CharArray(w) { c ->
                when {
                    r == 8 && c == 60 -> 'R'
                    r == 2 && c == 6 -> '3'
                    r == 2 && c == 150 -> '0'
                    r <= 1 -> '#'
                    else -> '.'
                }
            }.concatToString()
        }
        val g = game(Level.fromRows(*rows.toTypedArray())).mounted()
        g.until { GameEvent.ROCK_FALL in events }
        val gap = 60 * t - g.player.x
        assertTrue(gap <= Config.ROCK_LEAD_TICKS * Config.RUN_SPEED * Config.BOARD_SPEED, "falls $gap away")
        assertTrue(gap > Config.ROCK_LEAD_TICKS * Config.RUN_SPEED + t, "at the board's speed, not the run's: $gap")
    }

    // ------------------------------------------------------------------ bubble

    @Test
    fun `a bubble rises on its own a press dodges ahead and the next waits out the cooldown`() {
        val g = game(rideLevel('4')).mounted()
        g.run(2)
        val y = g.player.y
        val x = g.player.x
        g.run(30)
        assertEquals(y + 30 * Config.BUBBLE_RISE, g.player.y, 0.01f)
        assertEquals(30 * Config.RUN_SPEED * Config.BUBBLE_SPEED, g.player.x - x, 0.01f)
        val slow = Config.RUN_SPEED * Config.BUBBLE_SPEED
        g.step(Input.JUMP)
        assertTrue(GameEvent.DODGE in g.events)
        var x1 = g.player.x
        g.step(Input.NONE)
        assertEquals(slow + Config.BUBBLE_DASH_SPEED, g.player.x - x1, 0.01f)
        // Too soon: no dodge.
        g.run(5)
        g.step(Input.JUMP)
        assertFalse(GameEvent.DODGE in g.events)
        g.step(Input.NONE)
        g.run(Config.BUBBLE_DASH_TICKS)
        x1 = g.player.x
        g.step(Input.NONE)
        assertEquals(slow, g.player.x - x1, 0.01f, "the dash is over")
        g.run(Config.BUBBLE_DASH_COOLDOWN)
        g.step(Input.JUMP)
        assertTrue(GameEvent.DODGE in g.events, "after the cooldown it dodges again")
    }

    // ------------------------------------------------------------------ entry and exit

    @Test
    fun `a ride starts at its marker and ends only on the ground past its end`() {
        val g = game(rideLevel('2', from = 10, to = 40)).started()
        g.until { player.x >= 9 * t }
        assertNull(g.ride)
        g.until { ride != null }
        assertTrue(GameEvent.MOUNT in g.events)
        assertTrue(g.player.x >= 10 * t && g.player.x < 10 * t + Config.RUN_SPEED * Config.CART_SPEED + 0.01f)
        // Jump just before the end: still on the cart in the air past it.
        g.until { player.x >= 39 * t }
        g.step(Input.JUMP)
        g.step(Input.NONE)
        g.until { player.x > 41 * t }
        assertFalse(g.player.onGround)
        assertEquals(RideKind.CART, g.ride)
        assertTrue(g.rideLanding)
        g.until { GameEvent.DISMOUNT in events }
        assertTrue(g.player.onGround)
        assertNull(g.ride)
        val x = g.player.x
        g.step(Input.NONE)
        assertEquals(Config.RUN_SPEED, g.player.x - x, 0.01f, "back to running pace")
    }

    // ------------------------------------------------------------------ deaths, respawns, practice

    /** A cart ride from column 6 to 150, a pit too wide for its jump at 40..49, and a checkpoint at [checkpoint]. */
    private fun pitLevel(checkpoint: Int) = rideLevel('2', extra = mapOf(checkpoint to 'K'), pits = 40..49)

    @Test
    fun `a respawn at a checkpoint inside a ride is back on it one before the ride is not`() {
        val inside = game(pitLevel(20)).mounted()
        inside.until { GameEvent.DIED in events }
        inside.until { phase == Phase.RUNNING }
        assertEquals(RideKind.CART, inside.ride)
        assertTrue(inside.player.x < 21 * t)

        val before = game(pitLevel(3)).mounted()
        before.until { GameEvent.DIED in events }
        before.until { phase == Phase.RUNNING }
        assertNull(before.ride)
        before.until { ride != null }
        assertEquals(RideKind.CART, before.ride, "and on again at the marker")
    }

    @Test
    fun `a practice start at a checkpoint inside a ride is on it at once and a flag restores it exactly`() {
        val g = Game.custom(pitLevel(20), practice = true, start = 1)
        assertEquals(RideKind.CART, g.ride)
        assertTrue(g.events.isEmpty())
        assertTrue(" ride=CART" in g.fingerprint())
        assertNull(Game.custom(pitLevel(3), practice = true, start = 1).ride)
        val session = Practice(g)
        g.started()
        g.run(30)
        assertTrue(session.drop(g))
        val back = session.retry()
        assertEquals(g.fingerprint(), back.fingerprint())
        repeat(40) { g.step(Input.NONE); back.step(Input.NONE) }
        assertEquals(g.fingerprint(), back.fingerprint())
    }

    @Test
    fun `copy and replay reproduce a run with rides exactly and a rideless run has no ride text`() {
        for (ch in "1234") {
            val level = rideLevel(ch, to = 60, width = 120)
            val rec = Recorder(game(level))
            val bot = Autopilot()
            var copy: Game? = null
            var n = 0
            while (n++ < 3000 && rec.game.phase != Phase.FINISHED && rec.game.phase != Phase.GAME_OVER) {
                if (n == 120) copy = rec.game.copy().also { assertEquals(rec.game.fingerprint(), it.fingerprint()) }
                val input = bot.decide(rec.game)
                rec.step(input)
                copy?.step(input)
            }
            assertEquals(rec.game.fingerprint(), copy!!.fingerprint(), "ride $ch")
            val back = Replay.decode(rec.replay().encode()).playOn(game(level))
            assertEquals(rec.game.fingerprint(), back.fingerprint(), "ride $ch")
        }
        val mid = game(rideLevel('3')).mounted()
        assertTrue(" ride=BOARD" in mid.fingerprint())
        val plain = TestLevels.flat(100).started().apply { run(200) }
        assertFalse("ride" in plain.fingerprint())
        assertFalse("flips" in plain.fingerprint())
    }

    @Test
    fun `in Iron a fall from a ride ends the run and the restart is off the ride`() {
        val g = game(pitLevel(20), iron = true).mounted()
        g.until { GameEvent.DIED in events }
        assertEquals(Phase.GAME_OVER, g.phase)
        g.run(Config.RESTART_DELAY_TICKS)
        g.step(Input.JUMP)
        assertEquals(Phase.RUNNING, g.phase)
        assertNull(g.ride)
        assertTrue(g.player.x < 6 * t)
    }

    @Test
    fun `in Zen a fall during a ride goes back before the ride off it`() {
        val g = game(pitLevel(20), zen = true).mounted()
        g.until { GameEvent.DIED in events }
        g.until { phase == Phase.RUNNING }
        assertNull(g.ride)
        assertTrue(g.safeX < 6 * t, "the last safe spot was before the ride: ${g.safeX}")
        assertNotEquals(0, g.deaths)
    }

    // ------------------------------------------------------------------ power-ups (batch 30)

    @Test
    fun `a mega or rocket met while riding is left where it is and taken once the ride is over`() {
        for (c in listOf('g', 'y')) {
            val lvl = rideLevel('2', from = 6, to = 60, width = 200, extra = mapOf(30 to c, 120 to c))
            val g = Game.custom(lvl, powerUps = PowerUps.ON).mounted()
            assertTrue(g.ridesIgnore)
            g.until { player.x > 32 * t }
            val inRide = lvl.entities.first { it.kind.timed && it.x < 40 * t }
            assertFalse(g.isTaken(inRide), "$c inside the ride is left")
            assertEquals(0, g.megaTicks)
            assertEquals(0, g.rocketTicks)
            g.until { GameEvent.DISMOUNT in events }
            assertFalse(g.ridesIgnore)
            g.until { megaTicks > 0 || rocketTicks > 0 }
            val after = lvl.entities.first { it.kind.timed && it.x > 100 * t }
            assertTrue(g.isTaken(after), "$c after the ride works as usual")
        }
    }

    @Test
    fun `getting on a ride ends a running mega or rocket with the usual blink`() {
        for (c in listOf('g', 'y')) {
            val g = Game.custom(rideLevel('2', from = 20, to = 100, extra = mapOf(12 to c)), powerUps = PowerUps.ON).started()
            g.until { megaTicks > 0 || rocketTicks > 0 }
            g.until { ride != null }
            assertEquals(RideKind.CART, g.ride)
            assertTrue(GameEvent.POWER_END in g.events && GameEvent.MOUNT in g.events, "$c: ${g.events}")
            assertEquals(0, g.megaTicks)
            assertEquals(0, g.rocketTicks)
            assertTrue(g.invincibleTicks > 0, "$c ends with a blink")
            // The cart then rides on as if neither had been picked up: its own pace, back on the ground.
            g.until { player.onGround }
            val x = g.player.x
            g.step(Input.NONE)
            assertEquals(Config.RUN_SPEED * RideKind.CART.speed, g.player.x - x, 0.01f)
            assertEquals(0, g.deaths)
        }
    }
}
