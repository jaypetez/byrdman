package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Launch 1.0's boss-fight fixes: no clock at the gate (#214), the crab's shell guard (#177), shots
 * bursting with their boss (#190), the Crow King's hearts by phase (#198), and every boss keeping
 * out of the HUD's corner (#215).
 */
class BossFairnessTest {
    private val t = Config.TILE

    /** Practice from stage [id]'s last checkpoint: its arena. */
    private fun arenaOf(id: String, iron: Boolean = false): Game {
        val level = Game.stage(id).level.also { it.buildTo(Float.MAX_VALUE) }
        return Game.practice(id, Game.startPoints(level) - 1, iron = iron)
    }

    /** How a fight went for a child who dodges perfectly and throws every [every] ticks. */
    private class Fight(val game: Game, val woke: Int, val beaten: Int, val deaths: List<DeathCause>, val atGate: Int, val shotsAtWin: Int, val heartsAtWin: Int) {
        val seconds get() = (beaten - woke) / 60f
    }

    private fun mash(g: Game, every: Int, limit: Int = 60 * 240): Fight {
        val bot = Autopilot(allowThrow = false)
        var woke = -1
        var beaten = -1
        val deaths = ArrayList<DeathCause>()
        var atGate = 0
        var shotsAtWin = -1
        var heartsAtWin = -1
        var n = 0
        while (n++ < limit && g.phase != Phase.FINISHED && g.phase != Phase.GAME_OVER) {
            var i = bot.decide(g)
            // A throw now and then, whatever the dodge (nothing in a fight is spared for it).
            if (g.phase == Phase.RUNNING && g.tick % every == 0) i = i.copy(throwSeed = true)
            g.step(i)
            if (GameEvent.BOSS_START in g.events && woke < 0) woke = g.tick
            if (GameEvent.BOSS_DEFEATED in g.events) {
                beaten = g.tick
                shotsAtWin = g.enemyShots.size
                heartsAtWin = g.hearts
            }
            if (GameEvent.DIED in g.events) deaths += g.deathCause!!
            if (g.heldAtGate) atGate++
        }
        return Fight(g, woke, beaten, deaths, atGate, shotsAtWin, heartsAtWin)
    }

    // ------------------------------------------------------------------ #214: no clock at the gate

    @Test
    fun `a child throwing once a second beats 7-5 9-5 and 10-5 the fight going on at the gate`() {
        var waited = 0
        for (id in listOf("7-5", "9-5", "10-5")) {
            val f = mash(arenaOf(id), 60)
            assertEquals(Phase.FINISHED, f.game.phase, "$id: finished (deaths ${f.deaths})")
            assertTrue(f.beaten >= 0, "$id: boss beaten")
            assertFalse(DeathCause.STUCK in f.deaths, "$id: never stuck at the gate (${f.deaths})")
            waited = maxOf(waited, f.atGate)
        }
        // At least one of them runs out its runway and is fought on at the gate, past the old 3 s clock.
        assertTrue(waited > Config.STUCK_TICKS, "the fight went on at the gate for $waited ticks")
    }

    @Test
    fun `held at a closed gate with the boss alive the bird never dies stuck and never runs dry of seeds`() {
        // A crow (7 hearts), a short runway to its gate, no pouches: he is at the gate with seeds to spend.
        val rows = Array(15) { CharArray(120) { '.' } }
        for (c in 0 until 120) { rows[0][c] = '#'; rows[1][c] = '#' }
        rows[4][20] = 'W'
        for (r in 2 until 15) rows[r][40] = 'L'
        rows[2][110] = 'F'
        val g = Game.custom(Level.fromRows(*(14 downTo 0).map { (rows[it]).concatToString() }.toTypedArray())).started()
        val bot = Autopilot(allowThrow = false)
        while (!g.heldAtGate) g.step(bot.decide(g)).also { check(g.tick < 3000) }
        assertTrue(g.boss != null && !g.gateOpen)
        // Spend every seed (into the boss or not), then wait well past the old STUCK clock.
        var n = 0
        while (g.seeds > 0 && n++ < 600) g.step(bot.decide(g).copy(throwSeed = true))
        var refilled = false
        repeat(Config.STUCK_TICKS * 4) {
            g.step(bot.decide(g))
            if (GameEvent.SEEDS in g.events) refilled = true
            assertNotEquals(DeathCause.STUCK, g.deathCause, "stuck at the gate at ${g.tick}")
        }
        assertTrue(refilled && g.seeds > 0, "seeds topped up at the gate (${g.seeds})")
        // ...and the fight is still winnable there: seeds through the gate's bars beat it.
        val beat = mash(g, 20, 60 * 120)
        assertTrue(beat.beaten >= 0 && g.gateOpen, "beaten at the gate")
    }

    @Test
    fun `a wall elsewhere still kills as stuck and so does a gate with no fight on`() {
        val wall = TestLevels.flat(60, "..........#", "..........#", "..........#", "..........#", "..........#", "..........#").started()
        wall.until(Config.STUCK_TICKS + 200) { phase == Phase.RESPAWNING }
        assertEquals(DeathCause.STUCK, wall.deathCause)
        val gate = TestLevels.flat(60, "..........L", "..........L", "..........L", "..........L", "..........L", "..........L").started()
        gate.until(Config.STUCK_TICKS + 200) { phase == Phase.RESPAWNING }
        assertEquals(DeathCause.STUCK, gate.deathCause)
    }

    // ------------------------------------------------------------------ #177: the crab's shell guard

    @Test
    fun `a masher throwing twice a second needs 25 s or more to beat the crab`() {
        val f = mash(arenaOf("8-5"), 30)
        assertTrue(f.beaten >= 0, "beaten")
        assertTrue(f.seconds >= 25f, "a ${f.seconds} s crab fight")
    }

    @Test
    fun `a seed bounces off the crab's shell while it guards and lands while it attacks`() {
        val p = Motion.CRAB
        assertTrue(p.guards.isNotEmpty())
        // Its attacks are never guarded: each is an opening.
        for (beat in p.shots.keys) assertFalse(Motion.guarding(p, 0, beat), "guarded as it attacks at $beat")
        for (k in listOf(Motion.CROW, Motion.BAT, Motion.UFO, Motion.CROW_KING)) for (c in 0 until 600) assertFalse(Motion.guarding(k, 0, c))
        // In a real fight: a seed meeting it in a guard window takes no heart.
        val rows = Array(15) { CharArray(400) { '.' } }
        for (c in 0 until 400) { rows[0][c] = '#'; rows[1][c] = '#' }
        rows[2][20] = '8'
        val g = Game.custom(Level.fromRows(*(14 downTo 0).map { (rows[it]).concatToString() }.toTypedArray())).started()
        g.until { boss != null }
        g.until { bossGuarding }
        val hp = g.bossHp
        var hits = 0
        while (g.bossGuarding) {
            g.step(if (g.seedCooldown == 0) Input.THROW else Input.NONE)
            if (GameEvent.BOSS_HIT in g.events) hits++
            if (g.phase != Phase.RUNNING) break
        }
        assertEquals(0, hits)
        assertEquals(hp, g.bossHp)
    }

    // ------------------------------------------------------------------ #190: shots burst with the boss

    @Test
    fun `beating any boss bursts its shots so an Iron run is never hurt after the win`() {
        for (id in (1..10).map { "$it-5" }) {
            val f = mash(arenaOf(id, iron = true), 36)
            assertTrue(f.beaten >= 0, "$id: beaten (${f.deaths})")
            assertEquals(0, f.shotsAtWin, "$id: no shot outlives the boss")
            assertEquals(Phase.FINISHED, f.game.phase, "$id: an Iron run that beat the boss finishes (${f.deaths})")
            assertEquals(f.heartsAtWin, f.game.hearts, "$id: no heart lost after the win")
        }
    }

    // ------------------------------------------------------------------ #198: the King's hearts by phase

    @Test
    fun `the Crow King's hearts show every phase and never refill`() {
        val g = arenaOf("10-5")
        val bot = Autopilot()
        var last = Int.MAX_VALUE
        var phases = 0
        var n = 0
        while (n++ < 60 * 240 && g.phase != Phase.FINISHED) {
            g.step(bot.decide(g))
            if (GameEvent.BOSS_PHASE in g.events) phases++
            if (g.boss == null) continue
            assertEquals(3, g.bossPhaseCount)
            val shown = (0 until g.bossPhaseCount).sumOf { g.bossPhaseHearts(it) }
            assertEquals(g.bossHeartsLeft, shown)
            assertTrue(shown <= last, "the hearts shown rose from $last to $shown at ${g.tick}")
            for (k in 0 until g.bossPhaseCount) {
                val full = Motion.phaseOf(Motion.CROW_KING, k).hp
                assertEquals(if (k < g.bossPhase) 0 else if (k > g.bossPhase) full else g.bossHp, g.bossPhaseHearts(k))
            }
            last = shown
        }
        assertEquals(Phase.FINISHED, g.phase)
        assertEquals(2, phases)
        // A boss without phases: one row, its hearts.
        val crow = arenaOf("1-5").started()
        val dodger = Autopilot(allowThrow = false)
        while (crow.boss == null) crow.step(dodger.decide(crow)).also { check(crow.tick < 60 * 120) }
        assertEquals(1, crow.bossPhaseCount)
        assertEquals(crow.bossHp, crow.bossPhaseHearts(0))
    }

    // ------------------------------------------------------------------ #215: clear of the HUD corner

    /**
     * A boss's heart-dot row as `GameRenderer` draws it: the first dot's centre from the box's
     * left edge (null: the row is centred on the box), the spacing, the radius and the row's
     * height over the box's top. Keep in step with the renderer's boss blocks.
     */
    private class DotRow(val from: Float?, val step: Float, val r: Float, val up: Float)

    private fun dotRow(kind: EntityKind): DotRow = when (kind) {
        EntityKind.CROW, EntityKind.OWL, EntityKind.HAWK -> DotRow(3f, 5f, 2f, 8f)
        EntityKind.VULTURE -> DotRow(-4f, 4f, 1.8f, 14f)
        EntityKind.PHOENIX -> DotRow(-6f, 3.4f, 1.6f, 14f)
        EntityKind.STORM_EAGLE -> DotRow(-9f, 3.2f, 1.5f, 14f)
        EntityKind.BAT -> DotRow(null, 3.4f, 1.6f, 10f)
        EntityKind.CRAB -> DotRow(null, 3.2f, 1.5f, 15.5f) // over its bigger shell (batch 15): BossLooks.CRAB_DOTS_UP and CRAB_DOT_R in :androidApp
        else -> DotRow(null, 3.2f, 1.5f, 8f) // the UFO and each of the Crow King's rows
    }

    @Test
    fun `every boss's heart dots at full hearts reach no further past its box than the HUD check allows`() {
        val kinds = listOf(EntityKind.CROW, EntityKind.OWL, EntityKind.HAWK, EntityKind.VULTURE, EntityKind.PHOENIX, EntityKind.STORM_EAGLE, EntityKind.BAT, EntityKind.CRAB, EntityKind.UFO, EntityKind.CROW_KING)
        for (kind in kinds) {
            val p = Motion.pattern(kind)
            val rows = if (p.phases.isEmpty()) listOf(p.hp) else p.phases.map { it.hp }
            val d = dotRow(kind)
            for ((k, hp) in rows.withIndex()) {
                val first = d.from ?: (Config.BOSS_W / 2 - (hp - 1) * d.step / 2)
                val left = -(first - d.r)
                // The Crow King's rows stack 3.4 apart (#198).
                val up = d.up + k * 3.4f + d.r
                assertTrue(left <= Config.BOSS_HEARTS_LEFT, "$kind row $k reaches $left left of its box")
                assertTrue(up <= Config.BOSS_HEARTS_UP, "$kind row $k reaches $up above its box")
            }
        }
    }

    @Test
    fun `no boss its box or its heart dots ever flies into the HUD's top-left corner`() {
        val viewTop = Config.VIEW_ROWS * t
        val kinds = listOf(EntityKind.CROW, EntityKind.OWL, EntityKind.HAWK, EntityKind.VULTURE, EntityKind.PHOENIX, EntityKind.STORM_EAGLE, EntityKind.BAT, EntityKind.CRAB, EntityKind.UFO)
        val px = 500f
        // The camera: the runner's left edge drawn PLAYER_SCREEN_X from the screen's.
        val camX = px - Config.PLAYER_W / 2 - Config.PLAYER_SCREEN_X
        fun clear(kind: EntityKind, b: Box, at: String) {
            val left = b.x - Config.BOSS_HEARTS_LEFT - camX
            val top = b.top + Config.BOSS_HEARTS_UP
            assertFalse(left < Config.HUD_CORNER_W && top > viewTop - Config.HUD_CORNER_H, "$kind in the HUD corner at $at: $b (screen x ${b.x - camX})")
        }
        for (kind in kinds) {
            val p = Motion.pattern(kind)
            for (tick in 0 until 2 * p.period) clear(kind, Motion.bossBox(Entity(0, kind, 0f, 4 * t), tick, px), "$tick")
        }
        for (phase in Motion.CROW_KING.phases.indices) {
            val q = Motion.CROW_KING.phases[phase]
            for (tick in 0 until 2 * q.period) clear(EntityKind.CROW_KING, Motion.bossBox(Entity(0, EntityKind.CROW_KING, 0f, 4 * t), tick, px, phase), "phase $phase tick $tick")
        }
    }
}
