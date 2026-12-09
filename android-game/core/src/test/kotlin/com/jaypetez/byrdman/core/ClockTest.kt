package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.GROUND_TOP
import com.jaypetez.byrdman.core.TestLevels.playOut
import com.jaypetez.byrdman.core.TestLevels.run
import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * World 10's Clockwork Tower: conveyor belts, turning gears, swinging pendulums, time-slow bells,
 * cuckoos, wind-up beetles, steam pistons and toy-soldier drummers. (The Mecha Crow King is in [BossTest].)
 */
class ClockTest {
    private val t = Config.TILE

    /** Flat ground [width] wide with [above] over the two ground rows (top first, padded), and a finish flag near its end. */
    private fun flat(width: Int = 120, vararg above: String, startTick: Int = 0, bird: Bird = Bird.STANDARD, powerUps: PowerUps = PowerUps.NONE): Game {
        val lines = (if (above.isEmpty()) listOf("") else above.toList()).map { it.padEnd(width, '.') }.toMutableList()
        lines[lines.size - 1] = lines.last().substring(0, width - 4) + "F" + lines.last().substring(width - 3)
        val rows = lines + "#".repeat(width) + "#".repeat(width)
        return Game.custom(Level.fromRows(*rows.toTypedArray()), startTick = startTick, bird = bird, powerUps = powerUps)
    }

    /** Runs [g] on until he is [tiles] short of column [col] (in a seed's reach of it), then throws. */
    private fun throwAt(g: Game, col: Int, tiles: Int = 7) {
        g.until { player.x >= (col - tiles) * t }
        g.step(Input.THROW)
    }

    @Test
    fun `World 10 writes its things with its own share of the level-text characters`() {
        assertEquals(Tile.CONVEYOR_BACK, Tile.of('['))
        assertEquals(Tile.CONVEYOR_FORWARD, Tile.of(']'))
        val kinds = mapOf(
            ':' to EntityKind.GEAR, '\'' to EntityKind.PENDULUM, '"' to EntityKind.BELL, '<' to EntityKind.CUCKOO,
            ',' to EntityKind.BEETLE, '\\' to EntityKind.PISTON, '`' to EntityKind.DRUMMER, '/' to EntityKind.CROW_KING,
        )
        for ((ch, k) in kinds) assertEquals(k, EntityKind.of(ch), "'$ch'")
        assertTrue(EntityKind.CROW_KING.boss)
        for (k in listOf(EntityKind.CUCKOO, EntityKind.BEETLE, EntityKind.DRUMMER)) assertTrue(k.enemy && k.defeatable, "$k")
        for (k in listOf(EntityKind.GEAR, EntityKind.PENDULUM, EntityKind.BELL, EntityKind.PISTON)) assertFalse(k.enemy || k.pickup || k.boss, "$k")
    }

    // ------------------------------------------------------------------ conveyors

    /** Over a belt of [belt] from column 10 to 90: how far he runs in 60 ticks on it, and his drift then. */
    private fun belted(belt: Char): Pair<Float, Float> {
        val g = Game.fromRows(".".repeat(100), "#".repeat(10) + belt.toString().repeat(80) + "#".repeat(10), "#".repeat(100)).started()
        g.until { player.x >= 15 * t }
        val x0 = g.player.x
        g.run(60)
        return g.player.x - x0 to g.player.drift
    }

    @Test
    fun `a conveyor belt drives you while you stand on it, forward or back, and it is solid ground`() {
        assertTrue(Tile.CONVEYOR_BACK.solid && Tile.CONVEYOR_FORWARD.solid && Tile.CONVEYOR_FORWARD.standable)
        val (plain, plainDrift) = belted('#')
        val (forward, forwardDrift) = belted(']')
        val (back, backDrift) = belted('[')
        assertEquals(0f, plainDrift)
        assertEquals(Config.CONVEYOR_SPEED, forwardDrift, 0.001f)
        assertEquals(-Config.CONVEYOR_SPEED, backDrift, 0.001f)
        // About 30% of the run speed, either way.
        assertEquals(0.3f, Config.CONVEYOR_SPEED / Config.RUN_SPEED, 0.01f)
        assertTrue(forward > plain + 30f && back < plain - 30f, "forward $forward, plain $plain, back $back")
        // A seed stops at a belt's edge, as at any wall.
        val g = Game.fromRows(".".repeat(60), ".".repeat(20) + "]" + ".".repeat(39), "#".repeat(60), "#".repeat(60)).started()
        g.step(Input.THROW)
        g.until(200) { seedsInFlight.isEmpty() }
        assertTrue(g.seedsInFlight.isEmpty())
    }

    @Test
    fun `a belt drives only a bird standing on it, not one jumping over it, and its push fades off it`() {
        // A full jump over a short belt, and a low hop over a long one: never driven in the air over it,
        // however close over it he is.
        for ((belt, hold) in listOf(3 to 40, 12 to 5)) {
            val g = Game.fromRows(*Array(6) { ".".repeat(100) }, "#".repeat(20) + "]".repeat(belt) + "#".repeat(80 - belt), "#".repeat(100)).started()
            g.until { player.x >= 18 * t }
            g.step(Input.JUMP)
            var over = 0
            var n = 0
            while (!g.player.onGround) {
                g.step(if (++n < hold) Input.JUMP else Input.NONE)
                if (g.player.centerX in 20 * t..(20 + belt) * t) { over++; assertEquals(0f, g.player.drift, "in the air over the belt at ${g.player.x / t}") }
            }
            assertTrue(over > 5, "in the air over the belt ($over ticks)")
        }
        // Run back onto a belt (a fresh game), then off it: on the plain ground after, the push fades to nothing.
        val h = Game.fromRows(".".repeat(100), "#".repeat(10) + "]".repeat(20) + "#".repeat(70), "#".repeat(100)).started()
        h.until { player.x >= 28 * t }
        assertTrue(h.player.drift > 0.5f)
        h.until { player.x >= 40 * t }
        assertEquals(0f, h.player.drift, "faded on the ground past it")
    }

    // ------------------------------------------------------------------ gears

    @Test
    fun `a gear's teeth turn round its hub, clockwise, smoothly, a lap every GEAR_PERIOD`() {
        val e = Entity(0, EntityKind.GEAR, 30 * t, 5 * t)
        val hubX = e.x + t / 2
        val hubY = e.y + t / 2
        for (k in 0 until Config.GEAR_TEETH) {
            for (tick in 0 until Config.GEAR_PERIOD step 7) {
                val cx = Motion.gearToothX(e, tick, k) + Config.GEAR_TOOTH_W / 2
                val cy = Motion.gearToothTop(e, tick, k)
                assertEquals(Config.GEAR_RADIUS, kotlin.math.hypot(cx - hubX, cy - hubY), 0.01f, "tooth $k at $tick on its circle")
                assertEquals(cx, Motion.gearToothX(e, tick + Config.GEAR_PERIOD, k) + Config.GEAR_TOOTH_W / 2, 0.01f)
            }
        }
        // The tooth at the top moves along the run (clockwise), and the one at the back rises.
        val top = (0 until Config.GEAR_TEETH).maxBy { Motion.gearToothTop(e, 0, it) }
        assertTrue(Motion.gearToothX(e, 5, top) > Motion.gearToothX(e, 0, top), "the top goes forward")
        val back = (0 until Config.GEAR_TEETH).minBy { Motion.gearToothX(e, 0, it) }
        assertTrue(Motion.gearToothTop(e, 5, back) > Motion.gearToothTop(e, 0, back), "the back rises")
        // Smooth: under a unit a tick.
        for (tick in 1 until Config.GEAR_PERIOD) {
            assertTrue(abs(Motion.gearToothX(e, tick, 0) - Motion.gearToothX(e, tick - 1, 0)) < 1f)
            assertTrue(abs(Motion.gearToothTop(e, tick, 0) - Motion.gearToothTop(e, tick - 1, 0)) < 1f)
        }
    }

    /** Ground to column 20, a pit to column [gapTo], ground after, and a gear's hub at column 26, row [hubRow], over it. */
    private fun gearGap(gapTo: Int = 34, hubRow: Int = 4, startTick: Int = 0, powerUps: PowerUps = PowerUps.NONE, extra: (Array<CharArray>) -> Unit = {}): Game {
        val w = 70
        val rows = Array(15) { CharArray(w) { '.' } }
        for (c in 0 until w) if (c < 20 || c >= gapTo) { rows[0][c] = '#'; rows[1][c] = '#' }
        rows[hubRow][26] = ':'
        rows[2][w - 4] = 'F'
        extra(rows)
        return Game.custom(Level.fromRows(*(14 downTo 0).map { String(rows[it]) }.toTypedArray()), startTick = startTick, powerUps = powerUps)
    }

    @Test
    fun `a bird standing on a gear's tooth is carried round with it, and a gear crosses a gap at every arrival`() {
        for (start in 0 until Config.GEAR_PERIOD step 12) {
            val g = gearGap(startTick = start).started()
            val gear = g.level.entities.single { it.kind == EntityKind.GEAR }
            val bot = Autopilot()
            var rode = 0
            var n = 0
            while (g.phase == Phase.RUNNING && n++ < 60 * 20) {
                g.step(bot.decide(g))
                if (g.player.platform == gear.id && g.player.onGround) {
                    rode++
                    // On a tooth: his feet on its top, the tooth under him.
                    val k = (0 until Config.GEAR_TEETH).minBy { abs(Motion.gearToothTop(gear, g.hazardTick, it) - g.player.y) }
                    assertEquals(Motion.gearToothTop(gear, g.hazardTick, k), g.player.y, 0.01f)
                }
            }
            assertTrue(assertNotNull(g.result, "arriving at $start: ${g.phase}").flawless, "arriving at $start")
            assertTrue(rode > 0, "stood on a tooth arriving at $start")
        }
    }

    @Test
    fun `standing still on a tooth, he moves exactly as it does, on top of his own run`() {
        // On a tooth, a tick with no input moves him the run speed plus exactly the tooth's own move.
        var checked = 0
        for (start in 0 until Config.GEAR_PERIOD step 12) {
            val g = gearGap(startTick = start).started()
            val gear = g.level.entities.single { it.kind == EntityKind.GEAR }
            val bot = Autopilot()
            var n = 0
            while (g.phase == Phase.RUNNING && n++ < 60 * 20 && checked < 40) {
                if (g.player.platform == gear.id && g.player.onGround) {
                    val k = (0 until Config.GEAR_TEETH).minBy { abs(Motion.gearToothTop(gear, g.hazardTick, it) - g.player.y) }
                    val toothDx = Motion.gearToothX(gear, g.hazardTick + 1, k) - Motion.gearToothX(gear, g.hazardTick, k)
                    val c = g.copy()
                    val x0 = c.player.x
                    c.step(Input.NONE)
                    if (c.player.platform == gear.id && !c.player.blocked && abs(toothDx) > 0.2f) {
                        assertEquals(Config.RUN_SPEED + toothDx, c.player.x - x0, 0.05f, "on tooth $k at ${g.hazardTick}")
                        checked++
                    }
                }
                g.step(bot.decide(g))
            }
        }
        assertTrue(checked > 5, "checked $checked ticks on a moving tooth")
    }

    @Test
    fun `the gear's gap can't be crossed without it`() {
        // The same gap with no gear: every jump and double jump falls short.
        val g = gearGap { rows -> for (r in 0 until 15) for (c in 0 until rows[r].size) if (rows[r][c] == ':') rows[r][c] = '.' }.started()
        playOut(g, limit = 60 * 20)
        assertTrue(g.result == null && g.deaths + (if (g.phase == Phase.RESPAWNING) 1 else 0) > 0 || g.result?.deaths != 0, "no jump crosses it: ${g.phase} ${g.result}")
    }

    @Test
    fun `a ride and a rocket keep their own movement past a gear's teeth`() {
        // A tooth carries a bird on foot only: a rocket comes down through the teeth to the ground (its
        // landing ticks come down right over this gear, at every turn of it).
        var rocketOnTooth = 0
        var landedNear = 0
        for (start in 0 until Config.GEAR_PERIOD step 15) {
            val g = gearGap(startTick = start, powerUps = PowerUps.ON) { rows ->
                for (c in 0 until rows[0].size) { rows[0][c] = '#'; rows[1][c] = '#' }
                rows[4][26] = '.'
                rows[3][30] = ':'
                rows[2][6] = 'y'
            }.started()
            val gear = g.level.entities.single { it.kind == EntityKind.GEAR }
            var n = 0
            while (g.phase == Phase.RUNNING && n++ < 600 && (g.rocketTicks > 0 || n < 60)) {
                g.step(Input.NONE)
                if (g.rocketTicks > 0 && g.player.platform == gear.id) rocketOnTooth++
                if (g.rocketTicks in 1..Config.ROCKET_LAND_TICKS && abs(g.player.centerX - gear.x) < Config.GEAR_RADIUS + t) landedNear++
            }
        }
        assertTrue(landedNear > 0, "rockets came down by the gear")
        assertEquals(0, rocketOnTooth, "a rocket never stands on a tooth")
        // A glider ride over the gear passes its teeth by, at every height it flies and every turn of the gear.
        var met = 0
        var stood = 0
        for (start in 0 until Config.GEAR_PERIOD step 30) for (height in 3..7) {
            val r = gearGap(startTick = start) { rows -> rows[2][16] = '1'; rows[2][40] = '0' }.started()
            val (m, s) = comesDownThrough(r, r.level.entities.single { it.kind == EntityKind.GEAR }, height * t)
            met += m
            stood += s
        }
        assertTrue(met > 0, "a glider came down through a tooth ($met ticks)")
        assertEquals(0, stood, "a glider never stands on a tooth")
    }

    /**
     * Flies [g]'s glider at about [height] (holding under it, letting go over it), and counts the ticks
     * it (or a rocket) came down across a top of [e] (a gear's tooth or a pendulum's bob): its feet at
     * or over the top a tick ago, at or under it now, over it. Returns those, and the ticks it stood on [e].
     */
    private fun comesDownThrough(g: Game, e: Entity, height: Float = 0f, limit: Int = 900): Pair<Int, Int> {
        fun tops(h: Int): List<Triple<Float, Float, Float>> = if (e.kind == EntityKind.GEAR) {
            (0 until Config.GEAR_TEETH).map { Triple(Motion.gearToothX(e, h, it), Config.GEAR_TOOTH_W, Motion.gearToothTop(e, h, it)) }
        } else {
            Motion.platformBox(e, h).let { listOf(Triple(it.x, it.w, it.top)) }
        }
        var met = 0
        var stood = 0
        var n = 0
        while (g.phase == Phase.RUNNING && n++ < limit) {
            val wasOffFoot = g.ride != null || g.rocketTicks > 0
            val y0 = g.player.y
            val was = tops(g.hazardTick)
            g.step(if (g.ride != null && g.player.y < height) Input.JUMP else Input.NONE)
            if (!wasOffFoot || (g.ride == null && g.rocketTicks == 0)) continue
            if (g.player.platform == e.id) stood++
            val now = tops(g.hazardTick)
            for (k in now.indices) {
                val (x, w, top) = now[k]
                val over = g.player.x < x + w && g.player.x + Config.PLAYER_W > x
                if (over && y0 >= was[k].third - 0.01f && g.player.y <= top + 0.01f) met++
            }
        }
        return met to stood
    }

    // ------------------------------------------------------------------ pendulums

    @Test
    fun `a pendulum swings its bob on the run's clock, a one-way platform that never hurts`() {
        assertTrue(EntityKind.PENDULUM.platform)
        val e = Entity(0, EntityKind.PENDULUM, 30 * t, 9 * t)
        val boxes = (0 until Config.PENDULUM_PERIOD).map { Motion.platformBox(e, it) }
        val pivotX = e.x + t / 2
        val pivotY = e.y + t / 2
        // Its bob stays on its rod's arc, swinging PENDULUM_SWING either side, lowest straight under the pivot.
        for (b in boxes) assertEquals(Config.PENDULUM_LENGTH, kotlin.math.hypot(b.x + b.w / 2 - pivotX, b.top - pivotY), 0.01f)
        val reach = Config.PENDULUM_LENGTH * kotlin.math.sin(Config.PENDULUM_SWING)
        assertEquals(pivotX + reach, boxes.maxOf { it.x + it.w / 2 }, 0.5f)
        assertEquals(pivotX - reach, boxes.minOf { it.x + it.w / 2 }, 0.5f)
        assertEquals(pivotY - Config.PENDULUM_LENGTH, boxes.minOf { it.top }, 0.05f)
        assertEquals(Config.PENDULUM_BOB_W, boxes[0].w)
        for (k in 1 until boxes.size) assertTrue(abs(boxes[k].x - boxes[k - 1].x) < 2f && abs(boxes[k].top - boxes[k - 1].top) < 2f, "smooth at $k")
        // Walking through its rod and under its bob hurts nothing.
        val g = flat(80, *Array(4) { "" }, ".".repeat(20) + "'").started()
        while (g.player.x < 60 * t) {
            g.step(Input.NONE)
            assertTrue(GameEvent.HURT !in g.events)
        }
    }

    /** Ground to column 20, a pit to column 32, ground after, a pendulum's pivot at column 26, row [pivotRow], over it. */
    private fun pendulumGap(startTick: Int = 0, bird: Bird = Bird.STANDARD, pivotRow: Int = 8, pendulum: Boolean = true, powerUps: PowerUps = PowerUps.NONE, extra: (Array<CharArray>) -> Unit = {}): Game {
        val w = 70
        val rows = Array(15) { CharArray(w) { '.' } }
        for (c in 0 until w) if (c < 20 || c >= 33) { rows[0][c] = '#'; rows[1][c] = '#' }
        if (pendulum) rows[pivotRow][26] = '\''
        rows[2][w - 4] = 'F'
        extra(rows)
        return Game.custom(Level.fromRows(*(14 downTo 0).map { String(rows[it]) }.toTypedArray()), startTick = startTick, bird = bird, powerUps = powerUps)
    }

    @Test
    fun `a pendulum carries a bird across its gap at every arrival, the slowest bird too, and nothing jumps it`() {
        for (bird in listOf(Bird.STANDARD, Bird.TOUGH)) for (start in 0 until Config.PENDULUM_PERIOD step 10) {
            val g = pendulumGap(start, bird).started()
            val pend = g.level.entities.single { it.kind == EntityKind.PENDULUM }
            val bot = Autopilot()
            var rode = 0
            var n = 0
            while (g.phase == Phase.RUNNING && n++ < 60 * 20) {
                g.step(bot.decide(g))
                if (g.player.platform == pend.id && g.player.onGround) {
                    rode++
                    assertEquals(Motion.platformBox(pend, g.hazardTick).top, g.player.y, 0.01f)
                }
            }
            assertTrue(assertNotNull(g.result, "$bird arriving at $start: ${g.phase}").flawless, "$bird arriving at $start")
            assertTrue(rode > 0, "$bird rode the bob arriving at $start")
        }
        // Without it the gap is a fall: the autopilot can't cross it.
        val g = pendulumGap(pendulum = false).started()
        playOut(g, limit = 60 * 20)
        assertTrue(g.deaths > 0 || g.phase != Phase.FINISHED, "a 13-tile gap is not jumped")
    }

    @Test
    fun `a rocket and a ride keep their own movement past a pendulum's bob`() {
        // The pendulum twin of the gear's: a bob carries a bird on foot only, so a rocket comes down
        // through it to the ground, and a glider passes it by, at every swing of it.
        var met = 0
        var stood = 0
        for (start in 0 until Config.PENDULUM_PERIOD step 10) {
            val g = pendulumGap(startTick = start, pivotRow = 7, powerUps = PowerUps.ON) { rows ->
                for (c in 0 until rows[0].size) { rows[0][c] = '#'; rows[1][c] = '#' }
                rows[2][6] = 'y'
            }.started()
            val (m, s) = comesDownThrough(g, g.level.entities.single { it.kind == EntityKind.PENDULUM }, limit = 600)
            met += m
            stood += s
        }
        assertTrue(met > 0, "a rocket came down through the bob ($met ticks)")
        assertEquals(0, stood, "a rocket never stands on a bob")
        met = 0
        for (start in 0 until Config.PENDULUM_PERIOD step 20) for (height in 3..7) {
            val r = pendulumGap(startTick = start) { rows -> rows[2][16] = '1'; rows[2][40] = '0' }.started()
            val (m, s) = comesDownThrough(r, r.level.entities.single { it.kind == EntityKind.PENDULUM }, height * t)
            met += m
            stood += s
        }
        assertTrue(met > 0, "a glider came down through the bob ($met ticks)")
        assertEquals(0, stood, "a glider never stands on a bob")
    }

    // ------------------------------------------------------------------ bells

    /** A bell at column 12, row 3 (its rope at a thrown seed's height), and a fire spout at column 60. */
    private fun belfry(startTick: Int = 0): Game = flat(200, ".".repeat(12) + "\"", ".".repeat(60) + "f", startTick = startTick)

    @Test
    fun `a seed rings a bell, and for 180 ticks every hazard runs at half speed, the bird at full`() {
        val g = belfry().started()
        val spout = g.level.entities.single { it.kind == EntityKind.FIRE_SPOUT }
        g.step(Input.THROW)
        g.until(120) { GameEvent.BELL in events }
        assertEquals(Config.BELL_SLOW_TICKS, g.slowTicks)
        val h0 = g.hazardTick
        val beat0 = Motion.spoutBeat(spout, g.hazardTick)
        val x0 = g.player.x
        g.run(Config.BELL_SLOW_TICKS)
        // Half the beat passed (a spout's beat went on 90 ticks in 180), and the runner ran his full 180.
        assertEquals(Config.BELL_SLOW_TICKS / 2, g.hazardTick - h0)
        assertEquals(Math.floorMod(beat0 + Config.BELL_SLOW_TICKS / 2, Config.SPOUT_PERIOD), Motion.spoutBeat(spout, g.hazardTick))
        assertEquals(Config.RUN_SPEED * Config.BELL_SLOW_TICKS, g.player.x - x0, 0.5f)
        assertEquals(0, g.slowTicks)
        // Then full speed again, a tick a tick, the clock left where the slow left it.
        val h1 = g.hazardTick
        g.run(30)
        assertEquals(h1 + 30, g.hazardTick)
        assertEquals(Config.BELL_SLOW_TICKS / 2, g.clockLag)
    }

    @Test
    fun `a ring really halves a hazard's beat, its flame lasting twice as long`() {
        // The same spout, met with and without a ring: rung, each of its flames burns twice the ticks.
        // Arriving so the bell rings just before a flame (its sputter's last 10 ticks): the whole flame inside the slow.
        val flameAt = Config.SPOUT_PERIOD - Config.SPOUT_FLAME_TICKS
        val start = (0 until Config.SPOUT_PERIOD).first { s ->
            val g = belfry(s).started()
            g.step(Input.THROW)
            g.until(120) { GameEvent.BELL in events }
            Motion.spoutBeat(g.level.entities.single { it.kind == EntityKind.FIRE_SPOUT }, g.hazardTick) in flameAt - 10 until flameAt
        }
        fun flameTicks(ring: Boolean): Int {
            val g = belfry(start).started()
            val spout = g.level.entities.single { it.kind == EntityKind.FIRE_SPOUT }
            g.step(if (ring) Input.THROW else Input.NONE)
            g.until(120) { GameEvent.BELL in events || (!ring && Motion.spoutBeat(spout, hazardTick) >= flameAt - 10) }
            g.until(400) { Motion.spoutState(spout, hazardTick) == Motion.Spout.FLAME }
            var n = 0
            while (Motion.spoutState(spout, g.hazardTick) == Motion.Spout.FLAME) { g.step(Input.NONE); n++ }
            return n
        }
        val plain = flameTicks(false)
        assertEquals(Config.SPOUT_FLAME_TICKS, plain)
        val rung = flameTicks(true)
        assertTrue(rung >= 2 * Config.SPOUT_FLAME_TICKS - 2, "a flame of $plain ticks lasts $rung rung")
    }

    @Test
    fun `a bell rings again only 300 ticks after it rang, and a resting one just stops the seed`() {
        val g = belfry().started()
        g.step(Input.THROW)
        g.until(120) { GameEvent.BELL in events }
        val rungAt = g.tick
        assertTrue(g.bellResting(g.level.entities.single { it.kind == EntityKind.BELL }.id))
        // He has run past it: a fresh game stands under it again, to try a second ring soon after.
        val h = Game.custom(Level.fromRows(*(listOf(".".repeat(12) + "\"" + ".".repeat(27) + "\"") + listOf("#".repeat(300), "#".repeat(300))).map { it.padEnd(300, '.') }.toTypedArray())).started()
        val bells = h.level.entities.filter { it.kind == EntityKind.BELL }
        h.step(Input.THROW)
        h.until(120) { GameEvent.BELL in events }
        assertTrue(h.bellResting(bells[0].id) && !h.bellResting(bells[1].id))
        throwAt(h, 40)
        var rang = false
        repeat(150) { h.step(Input.NONE); if (GameEvent.BELL in h.events) rang = true }
        assertTrue(rang, "the second bell rings (each bell rests on its own)")
        assertTrue(g.tick - rungAt < Config.BELL_REARM_TICKS)
        g.run(Config.BELL_REARM_TICKS)
        assertFalse(g.bellResting(g.level.entities.single { it.kind == EntityKind.BELL }.id), "rested 300 ticks: it rings again")
    }

    @Test
    fun `a resting bell can't be rung again before its 300 ticks`() {
        // Two seeds at the same bell, the second while it rests: one ring, one slow.
        val g = flat(200, ".".repeat(12) + "\"").started()
        var rings = 0
        g.step(Input.THROW)
        repeat(Config.SEED_COOLDOWN_TICKS) { g.step(Input.NONE); if (GameEvent.BELL in g.events) rings++ }
        g.step(Input.THROW)
        repeat(150) { g.step(Input.NONE); if (GameEvent.BELL in g.events) rings++ }
        assertEquals(1, rings)
        assertTrue(g.slowTicks > 0 && g.slowTicks < Config.BELL_SLOW_TICKS, "the first ring's slow runs on, not restarted")
    }

    @Test
    fun `a bell is kept exactly by a copy and a replay, and a run without one keeps its fingerprint`() {
        val g = belfry().started()
        g.step(Input.THROW)
        g.until(120) { GameEvent.BELL in events }
        g.run(17)
        val c = g.copy()
        assertEquals(g.fingerprint(), c.fingerprint())
        assertTrue(" slow=" in g.fingerprint() && " bells=" in g.fingerprint())
        repeat(400) { g.step(Input.NONE); c.step(Input.NONE) }
        assertEquals(g.fingerprint(), c.fingerprint())
        // No bell rung, nothing new in the fingerprint.
        val plain = flat(80).started()
        plain.run(50)
        assertFalse(" slow=" in plain.fingerprint() || " bells=" in plain.fingerprint() || " phase=" in plain.fingerprint())
        assertEquals(plain.tick, plain.hazardTick)
    }

    @Test
    fun `a death ends a bell's slow and every bell can ring again, the hazard clock left where it was`() {
        // A pit at column 25, which he runs into while the slow is still on.
        val ground = "#".repeat(25) + ".".repeat(8) + "#".repeat(67)
        val g = Game.fromRows(".".repeat(12) + "\"", "", ground, ground).started()
        g.step(Input.THROW)
        g.until(120) { GameEvent.BELL in events }
        g.until(200) { phase == Phase.RESPAWNING }
        assertTrue(g.slowTicks > 0, "he fell while the slow was on")
        val lag = g.clockLag
        g.until(200) { phase == Phase.RUNNING }
        assertEquals(0, g.slowTicks)
        assertFalse(g.bellResting(g.level.entities.single { it.kind == EntityKind.BELL }.id))
        assertEquals(lag, g.clockLag)
    }

    // ------------------------------------------------------------------ cuckoos

    @Test
    fun `a cuckoo is in, then its door cracks open, then it is out at head height, on its beat`() {
        val e = Entity(0, EntityKind.CUCKOO, 20 * t, 2 * t)
        val states = (0 until Config.CUCKOO_PERIOD * 2).map { Motion.cuckooState(e, it) }
        assertEquals(2 * Config.CUCKOO_OUT_TICKS, states.count { it == Motion.Cuckoo.OUT })
        assertEquals(2 * Config.CUCKOO_TELL_TICKS, states.count { it == Motion.Cuckoo.TELL })
        // Always the tell before it is out.
        for (k in 1 until states.size) if (states[k] == Motion.Cuckoo.OUT && states[k - 1] != Motion.Cuckoo.OUT) assertEquals(Motion.Cuckoo.TELL, states[k - 1])
        val b = Motion.enemyBox(e, 0, null)
        assertTrue(b.y > GROUND_TOP + Config.SLIDE_H - Config.HAZARD_INSET, "over a slide")
        assertTrue(b.y + Config.HAZARD_INSET < GROUND_TOP + Config.PLAYER_H, "into a standing head")
    }

    /** Arriving at [start] of a cuckoo's beat, with [input] every tick: was he hurt passing it? */
    private fun pastCuckoo(start: Int, input: (Game) -> Input): Boolean {
        val g = flat(80, ".".repeat(30) + "<", startTick = start).started()
        var hurt = false
        while (g.player.x < 34 * t && g.phase == Phase.RUNNING) {
            g.step(input(g))
            if (GameEvent.HURT in g.events) hurt = true
        }
        return hurt
    }

    @Test
    fun `a cuckoo hurts a standing runner only while it is out, and a slide passes under it`() {
        var hurtSome = false
        var cleanSome = false
        for (start in 0 until Config.CUCKOO_PERIOD step 5) {
            val hurt = pastCuckoo(start) { Input.NONE }
            if (hurt) hurtSome = true else cleanSome = true
            // Sliding under it is always safe.
            assertFalse(pastCuckoo(start) { g -> if (g.player.x > 26 * t && g.player.x < 33 * t) Input.SLIDE else Input.NONE }, "a slide under it arriving at $start")
        }
        assertTrue(hurtSome && cleanSome, "standing, it hurts only some arrivals (out), not others (in)")
    }

    @Test
    fun `a seed stops a cuckoo only while it is out, for the rest of the run, and it is back after a respawn`() {
        // A game arriving 7 tiles short of it where it stays [state] for the next 30 ticks (a seed's flight).
        fun arriving(state: Motion.Cuckoo, row: String = ".".repeat(30) + "<"): Game = (0 until Config.CUCKOO_PERIOD).asSequence().map { s ->
            val g = flat(120, row, startTick = s).started()
            g.until { player.x >= 23 * t }
            g
        }.first { g ->
            val e = g.level.entities.single { it.kind == EntityKind.CUCKOO }
            (0..30).all { Motion.cuckooState(e, g.hazardTick + it) == state }
        }
        // Thrown while it is in, the seed flies through its door.
        val g = arriving(Motion.Cuckoo.IN)
        val e = g.level.entities.single { it.kind == EntityKind.CUCKOO }
        g.step(Input.THROW)
        g.run(20)
        assertFalse(g.isDefeated(e), "a seed passes a cuckoo that is in")
        assertTrue(g.seedsInFlight.isNotEmpty() && g.seedsInFlight.first().x > e.x + t, "the seed flew on past its door")
        // While it is out, one stops it for good.
        val h = arriving(Motion.Cuckoo.OUT, ".".repeat(30) + "<" + ".".repeat(29) + "^".repeat(40))
        val c = h.level.entities.single { it.kind == EntityKind.CUCKOO }
        h.step(Input.THROW)
        h.until(30) { isDefeated(c) }
        // Past it, no harm at any beat; then a death on the spikes, and it is back in its clock.
        h.until(800) { phase == Phase.RESPAWNING }
        h.until(100) { phase == Phase.RUNNING }
        assertFalse(h.isDefeated(c), "back after a respawn")
    }

    // ------------------------------------------------------------------ beetles

    @Test
    fun `a wind-up beetle paces along the ground, hurts when met, and a hop or a seed deals with it`() {
        val e = Entity(0, EntityKind.BEETLE, 20 * t, 2 * t)
        val xs = (0 until Config.BEETLE_PERIOD).map { Motion.beetleX(e, it) }
        assertEquals(e.x + (t - Config.BEETLE_W) / 2 + Config.BEETLE_RANGE, xs.max(), 0.5f)
        assertEquals(e.x + (t - Config.BEETLE_W) / 2 - Config.BEETLE_RANGE, xs.min(), 0.5f)
        // Its key slows to nothing as it turns round (the tell), and spins fastest mid-stride.
        val turn = (0 until Config.BEETLE_PERIOD).first { Motion.beetleFacing(e, it) != Motion.beetleFacing(e, it + 1) }
        assertTrue(Motion.beetlePace(e, turn) < 0.1f, "slow at the turn: ${Motion.beetlePace(e, turn)}")
        assertTrue((0 until Config.BEETLE_PERIOD).any { Motion.beetlePace(e, it) > 0.95f })
        // Run into one: hurt. Hop it (the autopilot) or seed it: clean.
        val hit = flat(80, ".".repeat(30) + ",").started()
        hit.until(400) { GameEvent.HURT in events || player.x > 36 * t }
        assertTrue(GameEvent.HURT in hit.events, "running into a beetle hurts")
        val hop = Game.custom(flat(80, ".".repeat(30) + ",").level)
        playOut(hop, limit = 60 * 30)
        assertTrue(assertNotNull(hop.result).flawless)
        val seed = flat(80, ".".repeat(30) + ",").started()
        val b = seed.level.entities.single { it.kind == EntityKind.BEETLE }
        throwAt(seed, 30, 6)
        seed.until(40) { isDefeated(b) }
    }

    // ------------------------------------------------------------------ pistons

    @Test
    fun `a floor piston steams first, then shoots up and hurts only while out, and a held jump clears it`() {
        val e = Entity(0, EntityKind.PISTON, 20 * t, 2 * t)
        val states = (0 until Config.PISTON_PERIOD).map { Motion.pistonState(e, it) }
        assertEquals(Config.PISTON_OUT_TICKS, states.count { it == Motion.Spout.FLAME })
        assertEquals(Config.PISTON_STEAM_TICKS, states.count { it == Motion.Spout.SPUTTER })
        for (k in 1 until states.size) if (states[k] == Motion.Spout.FLAME && states[k - 1] != Motion.Spout.FLAME) assertEquals(Motion.Spout.SPUTTER, states[k - 1])
        val level = flat(80, ".".repeat(30) + "\\").level
        val p = level.entities.single { it.kind == EntityKind.PISTON }
        assertFalse(Motion.pistonFromCeiling(level, p), "on the ground: a floor piston")
        // Running into it hurts only while it is out (arriving at every third tick of its beat).
        var hurtWhileOut = 0
        var hurtOtherwise = 0
        for (start in 0 until Config.PISTON_PERIOD step 3) {
            val g = Game.custom(level, startTick = start).started()
            g.until { player.x >= 29.6f * t }
            val state = Motion.pistonState(p, g.hazardTick + 3)
            var hurt = false
            repeat(3) { g.step(Input.NONE); if (GameEvent.HURT in g.events) hurt = true }
            if (hurt && state == Motion.Spout.FLAME) hurtWhileOut++
            if (hurt && state != Motion.Spout.FLAME) hurtOtherwise++
        }
        assertTrue(hurtWhileOut > 0)
        assertEquals(0, hurtOtherwise)
        // The autopilot clears it at every arrival.
        for (start in 0 until Config.PISTON_PERIOD step 9) {
            val g = Game.custom(level, startTick = start)
            playOut(g, limit = 60 * 30)
            assertTrue(assertNotNull(g.result).flawless, "arriving at $start")
        }
    }

    @Test
    fun `a ceiling piston shoots down to over a slide, standing under it hurts, sliding passes`() {
        // A ceiling over rows 5 up, the piston written under it at row 4.
        val rows = arrayOf(".".repeat(60), ".".repeat(25) + "##########", ".".repeat(30) + "\\", "", "")
        val level = flat(80, *rows).level
        val p = level.entities.single { it.kind == EntityKind.PISTON }
        assertTrue(Motion.pistonFromCeiling(level, p))
        val bottom = Motion.pistonY(p, true) + Config.HAZARD_INSET
        assertTrue(bottom > GROUND_TOP + Config.SLIDE_H, "a slide passes under it")
        assertTrue(bottom < GROUND_TOP + Config.PLAYER_H, "a standing runner is hit")
        fun pass(start: Int, slide: Boolean): Boolean {
            val g = Game.custom(level, startTick = start).started()
            g.until { player.x >= 27 * t }
            var hurt = false
            while (g.player.x < 32 * t) {
                g.step(if (slide) Input.SLIDE else Input.NONE)
                if (GameEvent.HURT in g.events) hurt = true
            }
            return hurt
        }
        val starts = 0 until Config.PISTON_PERIOD step 3
        assertTrue(starts.any { pass(it, slide = false) }, "standing under it while it is out hurts")
        assertTrue(starts.none { pass(it, slide = true) }, "a slide passes under it at every arrival")
    }

    // ------------------------------------------------------------------ drummers

    @Test
    fun `a drummer lifts its arm, then fires a slow cork at head height on its beat`() {
        val g = flat(120, ".".repeat(40) + "`").started()
        val d = g.level.entities.single { it.kind == EntityKind.DRUMMER }
        g.until(400) { enemyShots.isNotEmpty() }
        val cork = g.enemyShots.single()
        assertEquals(EntityKind.DRUMMER, cork.kind)
        assertEquals(GROUND_TOP + Config.CANNONBALL_HEIGHT, cork.y)
        assertEquals(-Config.CORK_SPEED, cork.vx)
        assertTrue(Config.CORK_SPEED < Config.CANNONBALL_SPEED, "slower than a cannonball")
        // The tick before it fired, its arm was up, and had been for its whole tell.
        for (k in 1..Config.DRUM_TELL_TICKS) assertTrue(Motion.drummerTell(d, g.hazardTick - k), "$k before")
        assertFalse(Motion.drummerTell(d, g.hazardTick - Config.DRUM_TELL_TICKS - 1))
        // Corks clear a slide, and hit a standing head.
        assertTrue(cork.y + 1f > GROUND_TOP + Config.SLIDE_H && cork.y + 1f < GROUND_TOP + Config.PLAYER_H)
    }

    @Test
    fun `a drummer's cork rolls off the end of its ledge, so it never flies over the ground below`() {
        // A drummer at column 44 on a ledge (row 2, from column 40): its corks fly at the ledge's head height
        // and are gone past the ledge's back end, never over the lower ground a runner comes up from (he
        // stands against the ledge here, in range, until he is pinned there).
        val g = Game.fromRows(".".repeat(44) + "`" + ".".repeat(35), ".".repeat(40) + "#".repeat(40), "#".repeat(80), "#".repeat(80)).started()
        var seen = 0
        var n = 0
        while (g.phase == Phase.RUNNING && n++ < 400) {
            g.step(Input.NONE)
            for (s in g.enemyShots) {
                seen++
                assertTrue(s.x + s.size / 2 >= 40 * t, "a cork over the lower ground at ${s.x / t}")
            }
        }
        assertTrue(seen > 0, "it fired")
        // On level ground the same cork flies on to the runner.
        val flat = flat(80, ".".repeat(36) + "`").started()
        flat.until(300) { enemyShots.any { it.x < 30 * t } }
    }

    @Test
    fun `a seed knocks a drummer out, and it fires no more`() {
        val g = flat(120, ".".repeat(16) + "`").started()
        val d = g.level.entities.single { it.kind == EntityKind.DRUMMER }
        throwAt(g, 16, 6)
        g.until(40) { isDefeated(d) }
        g.enemyShots.toList().let { (g.enemyShots as MutableList<EnemyShot>).clear() }
        repeat(Config.DRUM_PERIOD * 2) { g.step(Input.NONE); assertTrue(g.enemyShots.isEmpty()) }
        // Unlike a cannon, which only stops the seed.
        val c = flat(120, ".".repeat(16) + "c").started()
        throwAt(c, 16, 6)
        c.run(40)
        assertFalse(c.isDefeated(c.level.entities.single { it.kind == EntityKind.CANNON }))
    }

    @Test
    fun `a ring holds a drummer's beat back too, and it fires once a beat, never twice on a held tick`() {
        // A drummer in range all through the slow, met at every point of its beat.
        var once = 0
        for (start in 0 until Config.DRUM_PERIOD step 6) {
            val g = flat(400, ".".repeat(12) + "\"", ".".repeat(28) + "`", startTick = start).started()
            g.step(Input.THROW)
            g.until(120) { GameEvent.BELL in events }
            var fired = 0
            val fireTicks = ArrayList<Int>()
            repeat(Config.BELL_SLOW_TICKS) { g.step(Input.NONE); if (GameEvent.SHOT in g.events) { fired++; fireTicks += g.tick } }
            // 90 hazard ticks in the slow: one beat of 90 at most, and never two corks on two ticks of one held beat.
            assertTrue(fireTicks.zipWithNext().none { (a, b) -> b - a < 3 }, "arriving at $start: corks at $fireTicks")
            assertTrue(fired <= 2, "arriving at $start: $fired corks")
            if (fired >= 1) once++
        }
        assertTrue(once > 3, "the drummer fired in the slow ($once arrivals)")
    }

    // ------------------------------------------------------------------ everything together

    @Test
    fun `the clockwork replays exactly, and a copy plays out like the original through a ring and a respawn`() {
        fun level(): Game = flat(
            500,
            ".".repeat(150) + ":",
            "", "",
            ".".repeat(22) + "\"" + ".".repeat(60) + "\"",
            ".".repeat(30) + "<" + ".".repeat(20) + "," + ".".repeat(20) + "\\" + ".".repeat(20) + "`" + ".".repeat(30) + "^^^",
        )
        val r = java.util.Random(39)
        var held = false
        val inputs = List(4000) { i ->
            if (r.nextInt(9) == 0) held = !held
            when {
                i == 0 -> Input.JUMP
                i == 2 -> Input.THROW // the first bell
                i < 60 -> Input.NONE
                else -> Input(held, slide = r.nextInt(50) == 0, throwSeed = r.nextInt(30) == 0)
            }
        }
        val rec = Recorder(level())
        var copy: Game? = null
        var copyAt = -1
        var rang = false
        inputs.forEachIndexed { i, input ->
            rec.step(input)
            val g = rec.game
            if (GameEvent.BELL in g.events) rang = true
            // After a death, with the hazard clock behind the run's: a copy there.
            if (copy == null && g.deaths >= 1 && g.phase == Phase.RUNNING && g.clockLag > 0) {
                copy = g.copy()
                copyAt = i
                assertEquals(g.fingerprint(), copy!!.fingerprint())
            }
        }
        assertTrue(rang, "a bell rang")
        assertTrue(rec.game.deaths >= 1)
        val c = assertNotNull(copy)
        inputs.drop(copyAt + 1).forEach(c::step)
        assertEquals(rec.game.fingerprint(), c.fingerprint(), "copy diverged")
        assertEquals(rec.game.fingerprint(), Replay.decode(rec.replay().encode()).playOn(level()).fingerprint(), "replay diverged")
    }
}
