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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Bosses: waking, the chase, their attacks, seeds as the only weapon, and the gate. */
class BossTest {
    private val t = Config.TILE

    /** Flat ground [width] wide; [boss] waits at column [col], row 4; [extra] lists (column, char) on row 2. */
    private fun arena(width: Int = 400, boss: Char = 'W', col: Int = 20, gate: Int? = null, vararg extra: Pair<Int, Char>, low: Boolean = boss == '9'): Game {
        val rows = Array(15) { CharArray(width) { '.' } }
        for (c in 0 until width) { rows[0][c] = '#'; rows[1][c] = '#' }
        rows[4][col] = boss
        for ((c, ch) in extra) rows[2][c] = ch
        if (gate != null) for (r in 2 until 15) rows[r][gate] = 'L'
        rows[2][width - 5] = 'F'
        // The UFO is fought on the Moon (batch 38): under its low gravity, as in its stage.
        return Game.custom(Level.fromRows(*(14 downTo 0).map { String(rows[it]) }.toTypedArray()).also { if (low) it.addLowGravity() })
    }

    /** The fight tick of [g]. */
    private fun fightTick(g: Game) = g.tick - g.bossStart

    /** Takes every enemy shot but [keep] out of [g]: test surgery, to meet one attack alone (no probe to bounce off, no beam to drag). */
    private fun onlyShot(g: Game, keep: EnemyShot) {
        (g.enemyShots as MutableList<EnemyShot>).retainAll { it === keep }
    }

    /** A UFO fight played (dodging, no throws) up to its first [shot], and that shot. */
    private fun ufoFirst(shot: Motion.BossShot, pick: (EnemyShot) -> Boolean): Pair<Game, EnemyShot> {
        val beat = Motion.UFO.shots.filterValues { shot in it }.keys.min()
        val g = ufoFight()
        val bot = Autopilot(allowThrow = false)
        while (fightTick(g) < beat) g.step(bot.decide(g))
        return g to g.enemyShots.single(pick)
    }

    @Test
    fun `a boss waits at its spot, wakes as you near, then keeps ahead of you`() {
        val g = arena().started()
        val e = g.level.entities.single { it.kind == EntityKind.CROW }
        assertNull(g.boss)
        g.until { GameEvent.BOSS_START in events }
        assertEquals(e, g.boss)
        assertEquals(Config.CROW_HP, g.bossHp)
        assertTrue(abs(g.player.centerX + Config.BOSS_LEAD - (e.x + t / 2)) < Config.RUN_SPEED + 0.01f, "woke as the chase reached its spot")
        // While hovering (before the first swoop) it stays exactly BOSS_LEAD ahead.
        repeat(Motion.CROW.swoopAt - 5) {
            g.step(Input.NONE)
            val b = g.bossBox(e)
            assertEquals(g.player.centerX + Config.BOSS_LEAD, b.x + b.w / 2, 0.01f)
        }
    }

    @Test
    fun `the boss path never jumps, swoops at slide height and flies back above any jump`() {
        for (kind in listOf(EntityKind.CROW, EntityKind.OWL, EntityKind.HAWK, EntityKind.VULTURE, EntityKind.PHOENIX, EntityKind.STORM_EAGLE, EntityKind.BAT, EntityKind.CRAB)) {
            val e = Entity(0, kind, 0f, 4 * t)
            val p = Motion.pattern(kind)
            val px = 500f
            var last = Motion.bossBox(e, 0, px)
            for (tick in 1 until p.period * 2) {
                val b = Motion.bossBox(e, tick, px)
                assertTrue(abs(b.x - last.x) < 14f && abs(b.y - last.y) < 14f, "$kind jumped at $tick: $last -> $b")
                last = b
            }
            // Every swoop (the bat has two a beat).
            for (swoopAt in p.swoops) {
                val bottom = Motion.bossBox(e, swoopAt + Config.BOSS_SWOOP_TICKS / 2, px)
                val slideTop = GROUND_TOP + Config.SLIDE_H
                val standTop = GROUND_TOP + Config.PLAYER_H
                assertTrue(bottom.y + Config.HAZARD_INSET > slideTop, "$kind: a slide passes under the swoop at $swoopAt")
                assertTrue(bottom.y + Config.HAZARD_INSET < standTop, "$kind: a standing runner is hit in the swoop at $swoopAt")
                // Coming back it passes over the player higher than a double jump reaches (about 7.5 tiles).
                val returnStart = swoopAt + Config.BOSS_SWOOP_TICKS
                for (tick in returnStart until returnStart + Config.BOSS_RETURN_TICKS) {
                    val b = Motion.bossBox(e, tick, px)
                    if (b.x < px + Config.PLAYER_W && b.right > px - Config.PLAYER_W) assertTrue(b.y > GROUND_TOP + 8.5f * t, "$kind at $tick: $b")
                }
            }
        }
    }

    @Test
    fun `its shots and its swoop hurt a runner who does nothing`() {
        val g = arena().started()
        g.until { boss != null }
        g.until(Motion.CROW.period) { GameEvent.HURT in events }
        assertTrue(g.enemyShots.any { it.kind == EntityKind.CROW && it.box.overlaps(g.player.box) }, "hit by the crow's shot")
        val start = g.copy()
        // Past the shots' invincibility, the swoop hits a standing runner.
        g.until(Motion.CROW.period) { invincibleTicks == 0 && fightTick(this) > Motion.CROW.swoopAt }
        g.until(Config.BOSS_SWOOP_TICKS) { GameEvent.HURT in events }
        assertTrue(g.player.box.overlaps(g.bossBox(g.boss!!)))
        assertEquals(Config.CROW_HP, g.bossHp, "running into a boss doesn't hurt it")
        assertEquals(Config.CROW_HP, start.bossHp)
    }

    @Test
    fun `a slide passes under the swoop`() {
        val g = arena().started()
        g.until { boss != null }
        // Dodge the shots (no seeds) up to the swoop, then just slide.
        val bot = Autopilot(allowThrow = false)
        while (fightTick(g) < Motion.CROW.swoopAt + 10) g.step(bot.decide(g))
        assertEquals(0, g.heartsLost)
        repeat(50) { g.step(Input.SLIDE) }
        assertEquals(0, g.heartsLost)
        assertTrue(g.bossBox(g.boss!!).x + Config.BOSS_W < g.player.x, "it went past")
    }

    @Test
    fun `the slide that passes under a swoop picks up a pouch on the ground`() {
        // So a pouch an arena puts where you reach it mid-swoop is still yours (ContentTest relies on this).
        val g = arena().started()
        g.until { boss != null }
        val bot = Autopilot(allowThrow = false)
        while (fightTick(g) < Motion.CROW.swoopAt + 10) g.step(bot.decide(g))
        // A fresh game the same: with a pouch just ahead of where the slide is.
        val col = Level.col(g.player.x) + 3
        val h = arena(400, 'W', 20, null, col to 'a').started()
        h.until { boss != null }
        val bot2 = Autopilot(allowThrow = false)
        while (fightTick(h) < Motion.CROW.swoopAt + 10) h.step(bot2.decide(h))
        val seeds = h.seeds
        repeat(50) { h.step(Input.SLIDE) }
        assertEquals(0, h.heartsLost, "under the swoop")
        assertTrue(h.isTaken(h.level.entities.single { it.kind == EntityKind.SEEDS }), "the slide took the pouch")
        assertTrue(h.seeds > seeds)
    }

    @Test
    fun `only seeds hurt it, a heart a hit, and seeds bounce off while it flashes`() {
        // Rapid fire: a seed every few ticks, far quicker than the flash.
        val g = arena(400, 'W', 20, null, 4 to 'r').started()
        g.until { boss != null }
        val hits = ArrayList<Int>()
        var thrown = 0
        while (g.bossHp > 2 && g.tick < 3000) {
            g.step(Input.THROW)
            if (GameEvent.THROW in g.events) thrown++
            if (GameEvent.BOSS_HIT in g.events) hits += g.tick
            if (g.rapidTicks == 0) break
        }
        assertTrue(hits.size >= 2, "$hits")
        assertEquals(Config.CROW_HP - hits.size, g.bossHp)
        assertTrue(hits.zipWithNext().all { (a, b) -> b - a >= Config.BOSS_HURT_TICKS }, "$hits")
        assertTrue(thrown > hits.size * 2, "most seeds bounced off ($thrown thrown, ${hits.size} hits)")
        assertEquals(0, g.enemiesDefeated)
    }

    @Test
    fun `beating the boss opens the gate, scores, and the stage can be finished`() {
        val pouches = (30..200 step 25).map { it to 'a' }.toTypedArray()
        val g = arena(260, 'W', 20, 240, *pouches)
        val gate = g.level.tile(240, 5)
        assertEquals(Tile.GATE, gate)
        assertEquals(Tile.GATE, g.tileAt(240, 5))
        assertTrue(g.tileAt(240, 5).solid)
        val rec = playOut(g, limit = 60 * 60)
        val r = g.result
        assertNotNull(r, "not finished: ${g.phase}\n${AsciiRenderer.render(g)}\n${rec.replay().encode()}")
        assertEquals(1, g.bossesDefeated)
        assertTrue(g.gateOpen)
        assertEquals(Tile.EMPTY, g.tileAt(240, 5))
        assertTrue(g.isDefeated(g.level.entities.single { it.kind == EntityKind.CROW }))
        assertNull(g.boss)
        assertEquals(0, r.deaths)
        assertTrue(r.score >= Config.BOSS_VALUE)
    }

    @Test
    fun `with the boss alive the gate holds, and a gate with no boss never opens`() {
        val g = arena(200, 'W', 20, 120)
        val bot = Autopilot(allowThrow = false)
        g.started()
        // Issue #214: the fight goes on at the gate, with no clock: he is never killed there as STUCK
        // (checked every tick: a respawn clears deathCause).
        var stuck = 0
        repeat(60 * 60) {
            g.step(bot.decide(g))
            if (GameEvent.DIED in g.events && g.deathCause == DeathCause.STUCK) stuck++
        }
        assertTrue(g.phase != Phase.FINISHED)
        assertFalse(g.gateOpen)
        assertTrue(g.player.x < 120 * t)
        assertEquals(0, stuck, "died stuck at the gate")
        assertTrue(g.boss != null)

        val noBoss = TestLevels.flat(60, "..........L", "..........L", "..........L", "..........L", "..........L", "..........L").started()
        noBoss.run(400)
        assertTrue(noBoss.player.x < 10 * t)
        assertFalse(noBoss.gateOpen)
    }

    @Test
    fun `a death resets a boss not yet beaten to full strength`() {
        val g = arena(400, 'W', 20, null, 4 to 'r').started()
        g.until { boss != null }
        var n = 0
        while (g.bossHp == Config.CROW_HP && n++ < 600) g.step(Input.THROW)
        assertTrue(g.bossHp < Config.CROW_HP)
        // Stand there: the attacks take every heart.
        g.until(3000) { phase == Phase.RESPAWNING }
        g.until(200) { phase == Phase.RUNNING }
        assertNull(g.boss, "back at its spot")
        g.until { GameEvent.BOSS_START in events }
        assertEquals(Config.CROW_HP, g.bossHp)
    }

    @Test
    fun `a copy mid-fight plays out exactly like the original`() {
        for (boss in listOf('Y', 'J', 'V', 'N', 'E', '8')) copyMidFight(boss)
    }

    private fun copyMidFight(boss: Char) {
        val g = arena(400, boss, 20, null, 4 to 'r').started()
        g.until { boss != null }
        var n = 0
        while (!(g.bossFlashing && g.enemyShots.isNotEmpty()) && n++ < 600) g.step(Input.THROW)
        assertTrue(g.bossFlashing && g.enemyShots.isNotEmpty(), "mid-fight: hit, with shots flying")
        val c = g.copy()
        assertEquals(g.fingerprint(), c.fingerprint())
        val inputs = (0 until 400).map { Input(jumpHeld = it % 37 < 9, throwSeed = it % 11 == 0) }
        for (i in inputs) { g.step(i); c.step(i) }
        assertEquals(g.fingerprint(), c.fingerprint())
        assertTrue("boss=" in g.fingerprint())
    }

    @Test
    fun `after a death the pouches past the checkpoint are back, the coins are not`() {
        // Checkpoint, a pouch, a power-up and a coin, then a pit to fall in.
        val rows = Array(15) { CharArray(120) { '.' } }
        for (c in 0 until 120) if (c !in 40..43) { rows[0][c] = '#'; rows[1][c] = '#' }
        rows[2][8] = 'K'; rows[2][15] = 'a'; rows[2][18] = 'r'; rows[2][21] = 'o'; rows[2][110] = 'F'
        val g = Game.custom(Level.fromRows(*(14 downTo 0).map { String(rows[it]) }.toTypedArray())).started()
        val pouch = g.level.entities.single { it.kind == EntityKind.SEEDS }
        val rapid = g.level.entities.single { it.kind == EntityKind.RAPID }
        val coin = g.level.entities.single { it.kind == EntityKind.COIN }
        g.until { isTaken(coin) }
        assertTrue(g.isTaken(pouch) && g.isTaken(rapid))
        g.until(600) { phase == Phase.RESPAWNING }
        g.until(300) { phase == Phase.RUNNING }
        assertFalse(g.isTaken(pouch), "the pouch is back")
        assertFalse(g.isTaken(rapid), "the power-up is back")
        assertTrue(g.isTaken(coin), "coins are not paid twice")
        g.until { isTaken(pouch) }
    }

    @Test
    fun `the owl and the hawk can still be beaten after dying mid-fight`() {
        retryAfterDeath("2-5", Motion.OWL)
        retryAfterDeath("3-5", Motion.HAWK)
        retryAfterDeath("4-5", Motion.VULTURE)
        retryAfterDeath("5-5", Motion.PHOENIX)
        retryAfterDeath("6-5", Motion.STORM_EAGLE)
    }

    private fun retryAfterDeath(stage: String, pattern: Motion.BossPattern) {
        val g = Game.stage(stage)
        val bot = Autopilot()
        // Fight until the boss is hurt.
        var n = 0
        while (n++ < 60 * 300 && !(g.boss != null && g.bossHp in 1..pattern.hp - 2)) g.step(bot.decide(g))
        assertTrue(g.boss != null && g.bossHp in 1..pattern.hp - 2, "$stage mid-fight (hp=${g.bossHp} seeds=${g.seeds})")
        // Stand there and take the hits.
        g.until(60 * 60) { phase == Phase.RESPAWNING }
        bot.reset()
        n = 0
        while (n++ < 60 * 300 && g.phase != Phase.FINISHED) g.step(bot.decide(g))
        assertEquals(Phase.FINISHED, g.phase, "$stage finished on the retry")
        assertEquals(1, g.bossesDefeated)
        assertTrue(g.result!!.deaths >= 1)
    }

    @Test
    fun `every boss arena holds enough seeds to win with every other throw missing`() {
        val content = Content.load()
        val bosses = content.stages.map { it.id }.filter { id -> Game.stage(id).level.entities.any { it.kind.boss } }
        assertEquals(listOf("1-5", "2-5", "3-5", "4-5", "5-5", "6-5", "7-5", "8-5", "9-5", "10-5"), bosses)
        for (id in bosses) {
            val g = Game.stage(id)
            g.level.buildTo(Float.MAX_VALUE)
            val boss = g.level.entities.single { it.kind.boss }
            val checkpoint = g.level.entities.filter { it.kind == EntityKind.CHECKPOINT && it.x < boss.x }.maxOf { it.x }
            val pouches = g.level.entities.count { it.kind == EntityKind.SEEDS && it.x > checkpoint }
            // After a death you come back here with at least START_SEEDS, and the pouches are back.
            val ammo = Config.START_SEEDS + pouches * Config.SEED_PICKUP
            val hp = Motion.pattern(boss.kind).hp
            assertTrue(ammo >= 2 * hp, "$id: $ammo seeds for a boss with $hp HP")
        }
    }

    @Test
    fun `a boss stays on screen for its whole fight`() {
        for (ch in listOf('W', 'Y', 'J', 'V', 'N', 'E', 'A', '8', '9', '/')) staysOnScreen(ch)
    }

    private fun staysOnScreen(ch: Char) {
        val g = arena(600, ch, 20).started()
        g.until { GameEvent.BOSS_START in events }
        val boss = g.boss!!
        val dodger = Autopilot(allowThrow = false)
        var n = 0
        while (g.boss != null && n++ < 1500) {
            g.step(dodger.decide(g))
            if (g.phase != Phase.RUNNING) break
            val camX = g.player.x - 90f
            assertTrue(boss in g.entitiesToDraw(camX - 8 * t - g.level.widestEntity, camX + 480f + 8 * t), "$ch drawn at tick $n")
            // The frame under the status line (whose numbers could hold the crab's '8').
            assertTrue(AsciiRenderer.render(g).substringAfter('\n').contains(ch), "$ch in the ASCII frame at tick $n")
        }
        assertTrue(n > 400, "$ch: the fight went on long enough to leave its spot far behind ($n ticks)")
    }

    @Test
    fun `the owl is tougher than the crow`() {
        assertTrue(Motion.OWL.hp > Motion.CROW.hp)
        assertTrue(Motion.OWL.period < Motion.CROW.period)
        assertTrue(Motion.OWL.shots.values.sumOf { it.size } > Motion.CROW.shots.values.sumOf { it.size })
    }

    @Test
    fun `the hawk is tougher than the owl`() {
        assertEquals(EntityKind.HAWK, EntityKind.of('J'))
        assertTrue(EntityKind.HAWK.boss && !EntityKind.HAWK.enemy)
        assertTrue(Motion.HAWK.hp > Motion.OWL.hp)
        assertTrue(Motion.HAWK.period < Motion.OWL.period)
        assertTrue(Motion.HAWK.bob < Motion.OWL.bob)
        assertTrue(Motion.HAWK.shots.values.sumOf { it.size } > Motion.OWL.shots.values.sumOf { it.size })
        for (p in listOf(Motion.CROW, Motion.OWL, Motion.HAWK)) {
            // Each beat ends just as the return flight does, so the path loops without a jump...
            assertEquals(p.period, p.swoopAt + Config.BOSS_SWOOP_TICKS + Config.BOSS_RETURN_TICKS)
            // ...and every shot is fired while it hovers, before the swoop.
            assertTrue(p.shots.keys.all { it < p.swoopAt })
        }
    }

    @Test
    fun `the vulture is tougher than the hawk and attacks its own way`() {
        assertEquals(EntityKind.VULTURE, EntityKind.of('V'))
        assertTrue(EntityKind.VULTURE.boss && !EntityKind.VULTURE.enemy)
        val p = Motion.VULTURE
        assertTrue(p.hp > Motion.HAWK.hp)
        // It soars: a slower bob than any other boss.
        assertTrue(listOf(Motion.CROW, Motion.OWL, Motion.HAWK).all { p.bob > it.bob })
        // Its bones are its own: no other boss drops anything.
        val drops = p.shots.filterValues { Motion.BossShot.DROP in it }.keys
        assertTrue(drops.size >= 2, "$drops")
        for (other in listOf(Motion.CROW, Motion.OWL, Motion.HAWK)) assertTrue(other.shots.values.none { Motion.BossShot.DROP in it })
        assertEquals(p.period, p.swoopAt + Config.BOSS_SWOOP_TICKS + Config.BOSS_RETURN_TICKS)
        assertTrue(p.shots.keys.all { it < p.swoopAt })
        // A bone lands BOSS_LEAD ahead, so the runner reaches it that long after the drop: every
        // bone is passed a good while before the swoop, so a slide under the swoop never meets one.
        val reach = (Config.BOSS_LEAD / Config.RUN_SPEED).toInt()
        for (d in drops) assertTrue(d + reach + 20 < p.swoopAt, "bone at $d reached at ${d + reach}, swoop at ${p.swoopAt}")
    }

    @Test
    fun `the vulture's bones fall, lie on the ground ahead, trip a runner who does nothing, and are hopped`() {
        val g = arena(400, 'V', 20).started()
        g.until { boss != null }
        assertEquals(Config.VULTURE_HP, g.bossHp)
        g.until(Motion.VULTURE.period) { enemyShots.any { it.falling } }
        val bone = g.enemyShots.single { it.falling }
        assertEquals(0f, bone.vx)
        val x = bone.x
        g.until(60) { !bone.falling }
        assertEquals(GROUND_TOP, bone.y, "it lies on the ground")
        assertEquals(x, bone.x, "straight down")
        assertTrue(bone.x - g.player.x > 5 * t, "well ahead of the runner")
        // Do nothing: it trips you.
        val idle = g.copy()
        idle.until(120) { GameEvent.HURT in events }
        assertTrue(idle.player.box.overlaps(idle.enemyShots.first { it.kind == EntityKind.VULTURE && it.vx == 0f }.box))
        // The dodging autopilot hops every bone (and dodges everything else) for two whole beats.
        val dodger = Autopilot(allowThrow = false)
        repeat(Motion.VULTURE.period * 2) { g.step(dodger.decide(g)) }
        assertEquals(0, g.heartsLost)
        // Over a pit a bone is lost: it falls out of the level and is gone. The first bone lands
        // about column 22 (BOSS_LEAD ahead of where the fight starts), so the pit is there.
        val pit = Game.custom(Level.fromRows(*(14 downTo 0).map { r -> String(CharArray(200) { c -> if (r < 2 && c !in 18..30) '#' else if (r == 4 && c == 20) 'V' else '.' }) }.toTypedArray())).started()
        pit.until { boss != null }
        pit.until(Motion.VULTURE.period) { enemyShots.any { it.falling } }
        val lost = pit.enemyShots.single { it.falling }
        assertTrue(Level.col(lost.x) in 19..29, "the bone drops over the pit (column ${Level.col(lost.x)})")
        pit.until(60) { lost !in enemyShots }
        assertTrue(lost.y < 0f, "it fell into the pit (y ${lost.y}) rather than landing")
        assertTrue(lost.falling, "it never landed")
    }

    @Test
    fun `the vulture wakes at full strength and is beaten with seeds alone`() {
        val pouches = (30..290 step 20).map { it to 'a' }.toTypedArray()
        val g = arena(340, 'V', 20, 320, *pouches).started()
        g.until { GameEvent.BOSS_START in events }
        assertEquals(Config.VULTURE_HP, g.bossHp)
        val rec = playOut(g, limit = 60 * 120)
        assertNotNull(g.result, "not finished: ${g.phase}\n${AsciiRenderer.render(g)}\n${rec.replay().encode()}")
        assertEquals(1, g.bossesDefeated)
        assertTrue(g.isDefeated(g.level.entities.single { it.kind == EntityKind.VULTURE }))
        assertEquals(0, g.result!!.deaths)
    }

    @Test
    fun `the hawk wakes at full strength and is beaten with seeds alone`() {
        val pouches = (30..230 step 20).map { it to 'a' }.toTypedArray()
        val g = arena(300, 'J', 20, 280, *pouches).started()
        g.until { GameEvent.BOSS_START in events }
        assertEquals(Config.HAWK_HP, g.bossHp)
        val rec = playOut(g, limit = 60 * 90)
        assertNotNull(g.result, "not finished: ${g.phase}\n${AsciiRenderer.render(g)}\n${rec.replay().encode()}")
        assertEquals(1, g.bossesDefeated)
        assertTrue(g.isDefeated(g.level.entities.single { it.kind == EntityKind.HAWK }))
        assertEquals(0, g.result!!.deaths)
    }

    // ------------------------------------------------------------------ the phoenix (world 5)

    private val arcs = setOf(Motion.BossShot.ARC, Motion.BossShot.ARC_FAR)

    @Test
    fun `the phoenix is tougher than the vulture and throws fire its own way`() {
        assertEquals(EntityKind.PHOENIX, EntityKind.of('N'))
        assertTrue(EntityKind.PHOENIX.boss && !EntityKind.PHOENIX.enemy)
        val p = Motion.PHOENIX
        assertTrue(p.hp > Motion.VULTURE.hp)
        // Its fireballs are its own: a near and a far one together, and more later; no other boss throws any.
        assertTrue(p.shots.values.any { Motion.BossShot.ARC in it && Motion.BossShot.ARC_FAR in it })
        assertTrue(p.shots.values.sumOf { s -> s.count { it in arcs } } >= 3)
        for (other in listOf(Motion.CROW, Motion.OWL, Motion.HAWK, Motion.VULTURE, Motion.STORM_EAGLE)) assertTrue(other.shots.values.none { s -> s.any { it in arcs } })
        assertEquals(p.period, p.swoopAt + Config.BOSS_SWOOP_TICKS + Config.BOSS_RETURN_TICKS)
        assertTrue(p.shots.keys.all { it < p.swoopAt })
        // Wherever the bob has it when it throws, every fireball lands well ahead of the runner and
        // is run past a good while before the swoop, so a slide under the swoop never meets one.
        val e = Entity(0, EntityKind.PHOENIX, 0f, 4 * t)
        var checked = 0
        for (lap in 0 until 8) for ((beat, shots) in p.shots) for (s in shots) {
            if (s !in arcs) continue
            val fightTick = lap * p.period + beat
            val px = 500f + Config.RUN_SPEED * fightTick
            val box = Motion.bossBox(e, fightTick, px)
            val land = Motion.fireLandX(s, Motion.fireStartX(box), Motion.fireStartY(box))
            assertTrue(land - px > 8 * t, "lap $lap beat $beat $s lands ${(land - px) / t} tiles ahead")
            val passed = beat + (land + Config.FIRE_SIZE + Config.PLAYER_W / 2 - px) / Config.RUN_SPEED
            assertTrue(passed + 20 < p.swoopAt, "lap $lap beat $beat $s passed at $passed, swoop at ${p.swoopAt}")
            checked++
        }
        assertEquals(8 * 3, checked)
    }

    @Test
    fun `the phoenix's fireballs arc ahead, land where foreseen, burn a while, trip a runner who does nothing, and are hopped`() {
        val g = arena(400, 'N', 20).started()
        g.until { boss != null }
        assertEquals(Config.PHOENIX_HP, g.bossHp)
        g.until(Motion.PHOENIX.period) { enemyShots.any { it.falling } }
        // Thrown this tick, a near one and a far one, from under the phoenix.
        val box = g.bossBox(g.boss!!)
        val near = g.enemyShots.single { it.falling && it.vx == Config.FIRE_VX_NEAR }
        val far = g.enemyShots.single { it.falling && it.vx == Config.FIRE_VX_FAR }
        val x0 = near.x
        val y0 = near.y
        var top = y0
        g.until(120) { top = maxOf(top, near.y); !near.falling }
        assertTrue(top > y0 + 10f, "thrown up first: from $y0 to $top")
        assertTrue(near.x > x0 + 2 * t, "it arcs on along the run: $x0 to ${near.x}")
        assertEquals(GROUND_TOP, near.y, "it lands on the ground")
        assertEquals(Motion.fireLandX(Motion.BossShot.ARC, Motion.fireStartX(box), Motion.fireStartY(box)), near.x, 0.001f)
        assertTrue(near.burning && near.x - g.player.x > 3 * t, "it burns well ahead of the runner (${(near.x - g.player.x) / t} tiles)")
        g.until(120) { !far.falling }
        val landed = g.tick
        assertEquals(Motion.fireLandX(Motion.BossShot.ARC_FAR, Motion.fireStartX(box), Motion.fireStartY(box)), far.x, 0.001f)
        assertTrue(far.x - near.x > 2 * t, "the far one lands further on")
        // Do nothing: it trips you.
        val idle = g.copy()
        idle.until(120) { GameEvent.HURT in events }
        assertTrue(idle.enemyShots.any { it.burning && idle.player.box.overlaps(it.box) }, "tripped on a fireball")
        // The dodging autopilot hops every fireball (and dodges the rest) for two whole beats, and
        // the far one goes out where it lies, FIRE_BURN_TICKS after it landed, not left behind.
        val dodger = Autopilot(allowThrow = false)
        var out = -1
        repeat(Motion.PHOENIX.period * 2) {
            g.step(dodger.decide(g))
            if (out < 0 && far !in g.enemyShots) {
                out = g.tick
                assertTrue(far.x + far.size >= g.player.x - Config.CULL_SHOTS, "it went out, it wasn't culled")
            }
        }
        assertEquals(Config.FIRE_BURN_TICKS + 1, out - landed)
        assertEquals(0, g.heartsLost)
        // Into lava a fireball is lost: it falls through and is gone, never burning. Both of the
        // first pair come down over this pool, long before the runner reaches it.
        val pool = Game.custom(Level.fromRows(*(14 downTo 0).map { r -> String(CharArray(200) { c -> if (r < 2) (if (c in 22..34) 'l' else '#') else if (r == 4 && c == 20) 'N' else '.' }) }.toTypedArray())).started()
        pool.until { boss != null }
        pool.until(Motion.PHOENIX.period) { enemyShots.any { it.falling } }
        val lost = pool.enemyShots.filter { it.falling }
        assertEquals(2, lost.size)
        var lowest = Float.MAX_VALUE
        pool.until(120) { lowest = minOf(lowest, lost.minOf { it.y }); lost.none { it in enemyShots } }
        assertEquals(Phase.RUNNING, pool.phase, "the runner hasn't reached the pool yet")
        assertTrue(lost.all { it.falling && Level.col(it.x) in 22..34 }, "both fell into the lava: ${lost.map { Level.col(it.x) }}")
        assertTrue(lowest < 0f, "below the ground: $lowest")
    }

    @Test
    fun `the phoenix wakes at full strength and is beaten with seeds alone`() {
        val pouches = (30..330 step 20).map { it to 'a' }.toTypedArray()
        val g = arena(380, 'N', 20, 360, *pouches).started()
        g.until { GameEvent.BOSS_START in events }
        assertEquals(Config.PHOENIX_HP, g.bossHp)
        val rec = playOut(g, limit = 60 * 150)
        assertNotNull(g.result, "not finished: ${g.phase}\n${AsciiRenderer.render(g)}\n${rec.replay().encode()}")
        assertEquals(1, g.bossesDefeated)
        assertTrue(g.isDefeated(g.level.entities.single { it.kind == EntityKind.PHOENIX }))
        assertEquals(0, g.result!!.deaths)
    }

    // ------------------------------------------------------------------ the storm eagle (world 6)

    private val strikes = listOf(Motion.BossShot.STRIKE_NEAR, Motion.BossShot.STRIKE_MID, Motion.BossShot.STRIKE_FAR)

    @Test
    fun `the storm eagle is the toughest yet and strikes its own way, every bolt well ahead of the runner`() {
        assertEquals(EntityKind.STORM_EAGLE, EntityKind.of('E'))
        assertTrue(EntityKind.STORM_EAGLE.boss && !EntityKind.STORM_EAGLE.enemy)
        val p = Motion.STORM_EAGLE
        assertTrue(p.hp > Motion.PHOENIX.hp)
        // Its strikes are its own: three marked at once; no other boss strikes.
        assertTrue(p.shots.values.any { it.containsAll(strikes) })
        for (other in listOf(Motion.CROW, Motion.OWL, Motion.HAWK, Motion.VULTURE, Motion.PHOENIX)) {
            assertTrue(other.shots.values.none { s -> s.any(Motion::isStrike) })
        }
        assertEquals(p.period, p.swoopAt + Config.BOSS_SWOOP_TICKS + Config.BOSS_RETURN_TICKS)
        assertTrue(p.shots.keys.all { it < p.swoopAt })
        // Run at the stage speed from where each spot is marked: the warning is long (most of a
        // second at least), the spot is on screen when it is marked, the bolt never comes down
        // within two tiles of the runner's front, and the crackle is passed well before the swoop.
        val ahead = 480f - Config.PLAYER_SCREEN_X - Config.PLAYER_W / 2 // the view ahead of the runner's centre
        var checked = 0
        for ((beat, shots) in p.shots) for (s in shots) {
            if (!Motion.isStrike(s)) continue
            val warn = Motion.strikeWarn(s)
            assertTrue(warn >= 45, "$s: a warning of $warn ticks")
            val px = 500f
            val x = Motion.strikeX(s, px)
            assertTrue(x + Config.STRIKE_W - px < ahead, "$s: marked on screen (${(x - px) / t} tiles ahead)")
            for (age in warn until warn + Config.STRIKE_BOLT_TICKS) {
                val front = px + Config.RUN_SPEED * age + Config.PLAYER_W / 2
                assertTrue(x - front >= 2 * t, "$s: its bolt at age $age is ${(x - front) / t} tiles ahead")
            }
            val passed = (x + Config.STRIKE_W + Config.PLAYER_W / 2 - px) / Config.RUN_SPEED
            assertTrue(passed < warn + Config.STRIKE_BOLT_TICKS + Config.STRIKE_CHARGE_TICKS, "$s: still crackling when you reach it")
            assertTrue(beat + passed + 20 < p.swoopAt, "$s passed at ${beat + passed}, swoop at ${p.swoopAt}")
            checked++
        }
        assertEquals(3, checked)
    }

    @Test
    fun `a faster runner gets the eagle's spots further out, so no bolt ever comes down on him`() {
        // At the stage speed, a full tailwind, a rocket (1.5x), a speed strip (1.6x) and Endless's
        // top speed: keeping that speed from the mark, his front is two tiles or more short of
        // every spot for the whole of its bolt.
        val px = 500f
        for (speed in listOf(Config.RUN_SPEED, Config.RUN_SPEED + Config.WIND_SPEED, Config.RUN_SPEED * 1.5f, Config.RUN_SPEED * Config.BOOST_FACTOR, Config.ENDLESS_MAX_SPEED)) {
            for (s in strikes) {
                val x = Motion.strikeX(s, px, speed)
                for (age in Motion.strikeWarn(s) until Motion.strikeWarn(s) + Config.STRIKE_BOLT_TICKS) {
                    val front = px + speed * age + Config.PLAYER_W / 2
                    assertTrue(x - front >= 2 * t, "$s at speed $speed: its bolt at age $age is ${(x - front) / t} tiles ahead")
                }
            }
        }
        // At the stage speed nothing moved: the spots are where the arena checks expect them.
        for (s in strikes) assertEquals(px + Motion.strikeLead(s) - Config.STRIKE_W / 2, Motion.strikeX(s, px), 0f)
        // In a fight run at 1.5x and 1.6x, the dodging autopilot gets through two whole beats untouched.
        for (factor in listOf(1.5f, Config.BOOST_FACTOR)) {
            val level = Level.fromRows(*(14 downTo 0).map { r -> String(CharArray(500) { c -> if (r < 2) '#' else if (r == 4 && c == 20) 'E' else '.' }) }.toTypedArray())
            val g = Game.custom(level, speed = Config.RUN_SPEED * factor).started()
            g.until { boss != null }
            val dodger = Autopilot(allowThrow = false)
            var bolts = 0
            repeat(Motion.STORM_EAGLE.period * 2) {
                g.step(dodger.decide(g))
                if (g.enemyShots.any { it.strike && Motion.strikePhase(it) == Motion.Strike.BOLT }) bolts++
            }
            assertTrue(bolts > 0, "bolts came down at ${factor}x")
            assertEquals(0, g.heartsLost, "at ${factor}x")
        }
    }

    @Test
    fun `a strike warns, then its bolt hurts the whole column, then it crackles low on the ground`() {
        val s = EnemyShot(EntityKind.STORM_EAGLE, 100f, GROUND_TOP, 0f, Config.STRIKE_W, delay = 60)
        assertTrue(s.strike)
        val standing = Box(100f, GROUND_TOP, Config.PLAYER_W, Config.PLAYER_H)
        val high = Box(100f, GROUND_TOP + 5 * t, Config.PLAYER_W, Config.PLAYER_H)
        val over = Box(100f, GROUND_TOP + Config.STRIKE_CHARGE_H, Config.PLAYER_W, Config.PLAYER_H)
        val beside = Box(100f + Config.STRIKE_W, GROUND_TOP, Config.PLAYER_W, Config.PLAYER_H)
        fun at(age: Int) = s.also { it.travelled = age.toFloat() }
        // Marked: nothing hurts.
        assertEquals(Motion.Strike.WARN, Motion.strikePhase(at(59)))
        assertFalse(listOf(standing, high, over).any { Motion.strikeHurts(at(59), it) })
        // The bolt: anywhere in its column, at any height; never beside it.
        assertEquals(Motion.Strike.BOLT, Motion.strikePhase(at(60)))
        assertTrue(Motion.strikeHurts(at(60), standing) && Motion.strikeHurts(at(60), high) && Motion.strikeHurts(at(60), over))
        assertFalse(Motion.strikeHurts(at(60), beside))
        // Then it crackles on the ground: a hop clears it.
        val charged = 60 + Config.STRIKE_BOLT_TICKS
        assertEquals(Motion.Strike.CHARGED, Motion.strikePhase(at(charged)))
        assertTrue(Motion.strikeHurts(at(charged), standing))
        assertFalse(Motion.strikeHurts(at(charged), high) || Motion.strikeHurts(at(charged), over))
        assertEquals(Motion.Strike.OVER, Motion.strikePhase(at(charged + Config.STRIKE_CHARGE_TICKS)))
        // Over a pit there is nothing to crackle: it is over once its bolt has gone.
        val lost = EnemyShot(EntityKind.STORM_EAGLE, 100f, Config.FALL_DEATH_Y, 0f, Config.STRIKE_W, delay = 60)
        lost.travelled = charged.toFloat()
        assertEquals(Motion.Strike.OVER, Motion.strikePhase(lost))
    }

    @Test
    fun `the eagle's strikes land where marked, trip a runner who does nothing, are hopped, and are lost over a pit`() {
        val g = arena(400, 'E', 20).started()
        g.until { boss != null }
        assertEquals(Config.EAGLE_HP, g.bossHp)
        g.until(Motion.STORM_EAGLE.period) { enemyShots.any { it.strike } }
        val marked = g.enemyShots.filter { it.strike }
        assertEquals(3, marked.size)
        // Where they were marked, on the ground, from the runner's centre then.
        for ((s, kind) in marked.zip(strikes)) {
            assertEquals(Motion.strikeX(kind, g.player.centerX), s.x, 0.001f)
            assertEquals(GROUND_TOP, s.y)
            assertEquals(Motion.strikeWarn(kind), s.delay)
        }
        val xs = marked.map { it.x }
        // Do nothing: a crackle trips you.
        val idle = g.copy()
        idle.until(400) { GameEvent.HURT in events }
        assertTrue(idle.enemyShots.any { it.strike && Motion.strikePhase(it) == Motion.Strike.CHARGED && idle.player.box.overlaps(it.box) }, "tripped on a crackle")
        // The dodging autopilot gets past every strike (and the rest) for two whole beats, and they never move.
        val dodger = Autopilot(allowThrow = false)
        repeat(Motion.STORM_EAGLE.period * 2) {
            g.step(dodger.decide(g))
            for ((s, x) in marked.zip(xs)) assertEquals(x, s.x)
        }
        assertEquals(0, g.heartsLost)
        // Over a pit a strike is lost: its bolt comes down, and nothing is left to crackle.
        val pit = Game.custom(Level.fromRows(*(14 downTo 0).map { r -> String(CharArray(200) { c -> if (r < 2) (if (c in 27..42) '.' else '#') else if (r == 4 && c == 20) 'E' else '.' }) }.toTypedArray())).started()
        pit.until { boss != null }
        pit.until(Motion.STORM_EAGLE.period) { enemyShots.any { it.strike } }
        val lost = pit.enemyShots.filter { it.strike }
        assertEquals(3, lost.size)
        assertTrue(lost.all { it.y < 0f }, "struck over the pit: ${lost.map { it.y }}")
        // The nearest is gone the tick its bolt ends (the runner not at the pit yet), never crackling.
        val near = lost.minBy { it.x }
        while (near in pit.enemyShots) {
            assertTrue(lost.none { it in pit.enemyShots && Motion.strikePhase(it) == Motion.Strike.CHARGED })
            pit.step(Input.NONE)
        }
        assertEquals(Phase.RUNNING, pit.phase, "the runner hasn't reached the pit yet")
        assertEquals((near.delay + Config.STRIKE_BOLT_TICKS).toFloat(), near.travelled)
    }

    @Test
    fun `the storm eagle wakes at full strength and is beaten with seeds alone`() {
        val pouches = (30..330 step 20).map { it to 'a' }.toTypedArray()
        val g = arena(380, 'E', 20, 360, *pouches).started()
        g.until { GameEvent.BOSS_START in events }
        assertEquals(Config.EAGLE_HP, g.bossHp)
        val rec = playOut(g, limit = 60 * 150)
        assertNotNull(g.result, "not finished: ${g.phase}\n${AsciiRenderer.render(g)}\n${rec.replay().encode()}")
        assertEquals(1, g.bossesDefeated)
        assertTrue(g.isDefeated(g.level.entities.single { it.kind == EntityKind.STORM_EAGLE }))
        assertEquals(0, g.result!!.deaths)
    }
    // ------------------------------------------------------------------ the giant bat (world 7)

    private val rings = setOf(Motion.BossShot.RING, Motion.BossShot.RING_LOW)

    @Test
    fun `the bat is the toughest boss and attacks its own way, two dives a beat and sonic rings`() {
        assertEquals(EntityKind.BAT, EntityKind.of('A'))
        assertTrue(EntityKind.BAT.boss && !EntityKind.BAT.enemy)
        val p = Motion.BAT
        for (other in listOf(Motion.CROW, Motion.OWL, Motion.HAWK, Motion.VULTURE, Motion.PHOENIX, Motion.STORM_EAGLE)) {
            assertTrue(p.hp >= other.hp) // the most hits, with the storm eagle
            // No other boss screeches rings or dives twice.
            assertTrue(other.shots.values.none { s -> s.any { it in rings } })
            assertEquals(1, other.swoops.size)
            assertEquals(other.swoopAt, other.swoops.single())
        }
        assertEquals(2, p.swoops.size)
        assertEquals(p.swoopAt, p.swoops.first())
        // Rings only, high and low, and both dives fit the beat, one after the other.
        assertTrue(p.shots.values.all { s -> s.all { it in rings } })
        assertTrue(Motion.BossShot.RING in p.shots.values.flatten() && Motion.BossShot.RING_LOW in p.shots.values.flatten())
        val len = Config.BOSS_SWOOP_TICKS + Config.BOSS_RETURN_TICKS
        assertTrue(p.swoops[0] + len <= p.swoops[1] && p.swoops[1] + len <= p.period, "the dives don't overlap: ${p.swoops.toList()}")
        // Every ring is fired while it hovers, and has passed the runner (about 34 ticks on) well
        // before the next dive comes down (its first 21 ticks are still high above).
        for (beat in p.shots.keys) {
            assertEquals(-1, Motion.swoopStart(p, beat), "ring at $beat fired mid-dive")
            val next = p.swoops.filter { it > beat }.minOrNull() ?: (p.period + p.swoops[0])
            assertTrue(beat + 40 + 20 <= next + 21, "ring at $beat passes before the dive at $next")
        }
    }

    @Test
    fun `a high ring hits a standing runner and passes over a slide, a low one is hopped`() {
        // Fly each ring at a runner who does nothing, and one who slides (high) or hops (low).
        fun fight(): Game {
            val g = arena(400, 'A', 20).started()
            g.until { boss != null }
            return g
        }
        val idle = fight()
        idle.until(Motion.BAT.period) { enemyShots.isNotEmpty() }
        val high = idle.enemyShots.single()
        assertEquals(GROUND_TOP + Config.RING_HEIGHT, high.y)
        assertEquals(Config.RING_SIZE, high.size)
        idle.until(80) { GameEvent.HURT in events }
        assertTrue(high.box.overlaps(idle.player.box), "the high ring hit him standing")
        // Slide under it.
        val slider = fight()
        slider.until(Motion.BAT.period) { enemyShots.isNotEmpty() }
        val first = slider.enemyShots.single()
        repeat(60) { slider.step(if (first.x - slider.player.x < 40f) Input.SLIDE else Input.NONE) }
        assertEquals(0, slider.heartsLost, "slid under the high ring")
        assertTrue(first.x + first.size < slider.player.x || first !in slider.enemyShots, "it went past")
        // The low one, along the roof (the high one dodged first): a slide meets it, a hop clears it.
        val low = fight()
        val dodge = Autopilot(allowThrow = false)
        var n = 0
        while (low.enemyShots.none { it.y == GROUND_TOP } && n++ < Motion.BAT.period) low.step(dodge.decide(low))
        assertEquals(0, low.heartsLost)
        assertEquals(0, low.invincibleTicks, "not blinking when the low ring comes")
        val ring = low.enemyShots.single { it.y == GROUND_TOP }
        assertEquals(Config.RING_SIZE, ring.size)
        val sliding = low.copy()
        var hurt = false
        repeat(60) { sliding.step(Input.SLIDE); hurt = hurt || GameEvent.HURT in sliding.events }
        assertTrue(hurt, "a slide runs into the low ring")
        val dodger = Autopilot(allowThrow = false)
        repeat(80) { low.step(dodger.decide(low)) }
        assertEquals(0, low.heartsLost, "hopped")
    }

    @Test
    fun `a slide passes under both of the bat's dives`() {
        val g = arena(600, 'A', 20).started()
        g.until { boss != null }
        val bot = Autopilot(allowThrow = false)
        for (swoopAt in Motion.BAT.swoops) {
            while (fightTick(g) < swoopAt + 10) g.step(bot.decide(g))
            assertEquals(0, g.heartsLost)
            repeat(50) { g.step(Input.SLIDE) }
            assertEquals(0, g.heartsLost, "under the dive at $swoopAt")
            assertTrue(g.bossBox(g.boss!!).x + Config.BOSS_W < g.player.x, "it went past")
        }
        // Standing in the second dive is a hit.
        val h = arena(600, 'A', 20).started()
        h.until { boss != null }
        val bot2 = Autopilot(allowThrow = false)
        while (fightTick(h) < Motion.BAT.swoops[1]) h.step(bot2.decide(h))
        h.until(Config.BOSS_SWOOP_TICKS) { GameEvent.HURT in events }
        assertTrue(h.player.box.overlaps(h.bossBox(h.boss!!)))
    }

    @Test
    fun `the bat wakes at full strength and is beaten with seeds alone`() {
        val pouches = (30..330 step 20).map { it to 'a' }.toTypedArray()
        val g = arena(380, 'A', 20, 360, *pouches).started()
        g.until { GameEvent.BOSS_START in events }
        assertEquals(Config.BAT_HP, g.bossHp)
        val rec = playOut(g, limit = 60 * 150)
        assertNotNull(g.result, "not finished: ${g.phase}\n${AsciiRenderer.render(g)}\n${rec.replay().encode()}")
        assertEquals(1, g.bossesDefeated)
        assertTrue(g.isDefeated(g.level.entities.single { it.kind == EntityKind.BAT }))
        assertEquals(0, g.result!!.deaths)
    }

    @Test
    fun `a copy mid-dive with a ring in flight plays out exactly, and a death brings the bat back whole`() {
        val g = arena(600, 'A', 20).started()
        g.until { boss != null }
        val bot = Autopilot()
        while (!(Motion.swoopStart(Motion.BAT, fightTick(g) % Motion.BAT.period) == Motion.BAT.swoops[1] && g.enemyShots.isNotEmpty())) g.step(bot.decide(g))
        val c = g.copy()
        assertEquals(g.fingerprint(), c.fingerprint())
        repeat(600) { val i = bot.decide(g); g.step(i); c.step(i) }
        assertEquals(g.fingerprint(), c.fingerprint())
        // Do nothing until he dies: the bat waits at its spot at full strength again, its rings gone.
        g.until(3000) { phase == Phase.RESPAWNING }
        g.until { phase == Phase.RUNNING }
        assertNull(g.boss)
        assertTrue(g.enemyShots.isEmpty())
        g.until { boss != null }
        assertEquals(Config.BAT_HP, g.bossHp)
    }

    // ------------------------------------------------------------------ the giant crab (world 8)

    private val crabShots = setOf(Motion.BossShot.CLAW_LOW, Motion.BossShot.CLAW_HIGH, Motion.BossShot.BUBBLE, Motion.BossShot.CORAL)

    @Test
    fun `the crab is tougher than the bat and fights its own way, on foot, never swooping`() {
        assertEquals(EntityKind.CRAB, EntityKind.of('8'))
        assertTrue(EntityKind.CRAB.boss && !EntityKind.CRAB.enemy)
        val p = Motion.CRAB
        assertEquals(17, p.hp)
        for (other in listOf(Motion.CROW, Motion.OWL, Motion.HAWK, Motion.VULTURE, Motion.PHOENIX, Motion.STORM_EAGLE, Motion.BAT)) {
            assertTrue(p.hp > other.hp, "more hits than every boss before it")
            assertFalse(other.walks)
            assertTrue(other.shots.values.none { s -> s.any { it in crabShots } }, "no other boss snaps, blows bubbles or tosses coral")
        }
        assertTrue(p.walks)
        assertEquals(0, p.swoops.size, "it never swoops")
        // Its own attacks only, every one of them.
        assertTrue(p.shots.values.all { s -> s.all { it in crabShots } })
        assertEquals(crabShots, p.shots.values.flatten().toSet())
        // On the ground the whole fight, BOSS_LEAD ahead of the runner, and on the ground at its spot before it.
        val e = Entity(0, EntityKind.CRAB, 50 * t, 2 * t)
        for (tick in 0 until p.period * 2) {
            val b = Motion.bossBox(e, tick, 500f)
            assertEquals(GROUND_TOP, b.y)
            assertEquals(500f + Config.BOSS_LEAD, b.x + b.w / 2, 0.01f)
        }
        assertEquals(GROUND_TOP, Motion.bossBox(e, null, 0f).y)
        assertEquals(e.x + t / 2, Motion.bossBox(e, null, 0f).let { it.x + it.w / 2 })
    }

    @Test
    fun `every claw snap is told by that claw raised for 40 ticks first, and only then`() {
        val p = Motion.CRAB
        for (claw in listOf(Motion.BossShot.CLAW_LOW, Motion.BossShot.CLAW_HIGH)) {
            val snaps = p.shots.filterValues { claw in it }.keys
            assertTrue(snaps.isNotEmpty())
            for (tick in 0 until p.period * 3) {
                val beat = tick % p.period
                val telling = snaps.any { s -> Math.floorMod(s - beat, p.period) in 1..Config.CLAW_TELL_TICKS }
                assertEquals(telling, Motion.clawRaised(p, tick, claw), "$claw at $tick")
            }
            // A full tell before every snap, the first one included (no snap in the fight's first 40 ticks).
            for (s in snaps) assertTrue(s > Config.CLAW_TELL_TICKS, "$claw at $s")
        }
        assertFalse(Motion.clawRaised(p, -1, Motion.BossShot.CLAW_LOW))
        // Nothing flashes: a claw goes up once per snap and stays up for its whole tell.
        for (claw in listOf(Motion.BossShot.CLAW_LOW, Motion.BossShot.CLAW_HIGH)) {
            val ups = (0 until p.period).map { Motion.clawRaised(p, p.period + it, claw) }
            val changes = (1 until ups.size).count { ups[it] != ups[it - 1] }
            assertTrue(changes <= 2 * p.shots.values.count { claw in it }, "$claw changes $changes times a beat")
        }
    }

    /** A crab fight on flat ground: the runner has just woken it. */
    private fun crabFight(width: Int = 400): Game {
        val g = arena(width, '8', 20).started()
        g.until { boss != null }
        return g
    }

    @Test
    fun `a low snap runs along the sand (hop it), a high one at head height (slide under it)`() {
        for (claw in listOf(Motion.BossShot.CLAW_LOW, Motion.BossShot.CLAW_HIGH)) {
            val beat = Motion.CRAB.shots.filterValues { claw in it }.keys.min()
            val g = crabFight()
            val bot = Autopilot(allowThrow = false)
            while (fightTick(g) < beat) g.step(bot.decide(g))
            assertEquals(0, g.heartsLost)
            val shot = g.enemyShots.single { it.size == Config.CLAW_SIZE }
            assertEquals(Motion.crabShotY(claw), shot.y)
            assertEquals(-Config.BOSS_SHOT_SPEED, shot.vx)
            // Doing nothing, it hits him.
            val idle = g.copy()
            val idleShot = idle.enemyShots.single { it.size == Config.CLAW_SIZE }
            var hit = false
            repeat(80) { idle.step(Input.NONE); hit = hit || (GameEvent.HURT in idle.events && idleShot.box.overlaps(idle.player.box)) }
            assertTrue(hit, "$claw hits a runner who does nothing")
            // The answer: a hop over the low one, a slide under the high one.
            val answer = g.copy()
            val s = answer.enemyShots.single { it.size == Config.CLAW_SIZE }
            var hurt = false
            repeat(60) {
                val near = s in answer.enemyShots && s.x - (answer.player.x + Config.PLAYER_W) in 0f..14f
                answer.step(if (!near) Input.NONE else if (claw == Motion.BossShot.CLAW_LOW) Input.JUMP else Input.SLIDE)
                hurt = hurt || (GameEvent.HURT in answer.events && s.box.overlaps(answer.player.box))
            }
            assertFalse(hurt, "$claw dodged")
        }
    }

    @Test
    fun `the crab's bubbles drift slowly at head height, over a slide and through a standing runner`() {
        val beat = Motion.CRAB.shots.filterValues { Motion.BossShot.BUBBLE in it }.keys.min()
        val g = crabFight()
        val bot = Autopilot(allowThrow = false)
        while (fightTick(g) < beat) g.step(bot.decide(g))
        val bubble = g.enemyShots.single { it.size == Config.CRAB_BUBBLE_SIZE }
        assertEquals(GROUND_TOP + Config.CANNONBALL_HEIGHT, bubble.y)
        assertEquals(-Config.CRAB_BUBBLE_SPEED, bubble.vx)
        assertTrue(Config.CRAB_BUBBLE_SPEED < Config.RING_SPEED, "slower than the bat's rings")
        // A slide's top is under it (as the game hits it: a pixel in); a standing runner's head is in it.
        assertTrue(GROUND_TOP + Config.SLIDE_H < bubble.y + 1f)
        assertTrue(GROUND_TOP + Config.PLAYER_H > bubble.y + 1f)
    }

    @Test
    fun `coral chunks arc down ahead of the runner where foreseen, lie on the sand until he is past, and are hopped`() {
        val g = crabFight()
        g.until(Motion.CRAB.period) { enemyShots.any { it.falling } }
        val coral = g.enemyShots.single { it.falling }
        assertEquals(Config.CORAL_SIZE, coral.size)
        val box = g.bossBox(g.boss!!)
        // Tossed this tick from over its shell.
        assertEquals(Motion.coralStartX(box), coral.x, 0.01f)
        assertEquals(Motion.coralStartY(box), coral.y, 0.01f)
        val foreseen = Motion.coralLandX(Motion.coralStartX(box), Motion.coralStartY(box))
        g.until(200) { !coral.falling }
        assertEquals(foreseen, coral.x, 0.01f)
        assertEquals(GROUND_TOP, coral.y)
        assertEquals(0f, coral.vx)
        // Well ahead of him when it lands: about five tiles.
        assertTrue(coral.x - (g.player.x + Config.PLAYER_W) > 4 * t, "landed ${coral.x - g.player.x} ahead")
        // It lies there: a runner who does nothing trips on it; a hop clears it.
        val x = coral.x
        // It lies there until he has passed it (a shot on the ground hurts like any enemy shot).
        val idle = g.copy()
        idle.until(200) { player.x > x + Config.CORAL_SIZE }
        val still = idle.enemyShots.single { it.size == Config.CORAL_SIZE && it.x == x }
        assertEquals(GROUND_TOP, still.y)
        val hop = g.copy()
        var hurt = false
        repeat(120) {
            val near = x - (hop.player.x + Config.PLAYER_W) in 0f..10f
            hop.step(if (near) Input.JUMP else Input.NONE)
            hurt = hurt || (GameEvent.HURT in hop.events && hop.player.box.overlaps(Box(x, GROUND_TOP, Config.CORAL_SIZE, Config.CORAL_SIZE)))
        }
        assertFalse(hurt, "hopped")
    }

    @Test
    fun `the crab wakes at full strength and is beaten with seeds alone`() {
        val pouches = (30..330 step 20).map { it to 'a' }.toTypedArray()
        val g = arena(380, '8', 20, 360, *pouches).started()
        g.until { GameEvent.BOSS_START in events }
        assertEquals(Config.CRAB_HP, g.bossHp)
        val rec = playOut(g, limit = 60 * 150)
        assertNotNull(g.result, "not finished: ${g.phase}\n${AsciiRenderer.render(g)}\n${rec.replay().encode()}")
        assertEquals(1, g.bossesDefeated)
        assertTrue(g.isDefeated(g.level.entities.single { it.kind == EntityKind.CRAB }))
        assertEquals(0, g.result!!.deaths)
    }

    @Test
    fun `a copy with snaps, bubbles and coral about plays out exactly, and a death brings the crab back whole`() {
        val g = crabFight(600)
        val bot = Autopilot(allowThrow = false)
        var n = 0
        while (!(g.enemyShots.any { !it.falling && it.vx == 0f } && g.enemyShots.size >= 2) && n++ < 2000) g.step(bot.decide(g))
        assertTrue(g.enemyShots.size >= 2, "coral lying and a shot in flight")
        val c = g.copy()
        assertEquals(g.fingerprint(), c.fingerprint())
        repeat(600) { val i = bot.decide(g); g.step(i); c.step(i) }
        assertEquals(g.fingerprint(), c.fingerprint())
        g.until(3000) { phase == Phase.RESPAWNING }
        g.until { phase == Phase.RUNNING }
        assertNull(g.boss)
        assertTrue(g.enemyShots.isEmpty())
        g.until { boss != null }
        assertEquals(Config.CRAB_HP, g.bossHp)
    }

    // ------------------------------------------------------------------ the giant UFO (world 9)

    private val ufoShots = setOf(Motion.BossShot.BEAM, Motion.BossShot.PROBE, Motion.BossShot.RAY)

    @Test
    fun `the UFO is tougher than the crab and fights its own way, beam, probes and ray`() {
        assertEquals(EntityKind.UFO, EntityKind.of('9'))
        assertTrue(EntityKind.UFO.boss && !EntityKind.UFO.enemy)
        val p = Motion.UFO
        assertEquals(18, p.hp)
        for (other in listOf(Motion.CROW, Motion.OWL, Motion.HAWK, Motion.VULTURE, Motion.PHOENIX, Motion.STORM_EAGLE, Motion.BAT, Motion.CRAB)) {
            assertTrue(p.hp > other.hp, "more hits than every boss before it")
            assertTrue(other.shots.values.none { s -> s.any { it in ufoShots } }, "no other boss beams, drops probes or fires rays")
        }
        assertFalse(p.walks, "it hovers")
        assertEquals(1, p.swoops.size)
        assertTrue(p.shots.values.all { s -> s.all { it in ufoShots } })
        assertEquals(ufoShots, p.shots.values.flatten().toSet())
        // No attack lands in its swoop: every shot is fired, and every beam and probe told, outside it.
        val swoop = p.swoopAt until p.swoopAt + Config.BOSS_SWOOP_TICKS + Config.BOSS_RETURN_TICKS
        for (beat in p.shots.keys) assertTrue(beat !in swoop, "a shot at $beat is fired in the swoop")
    }

    @Test
    fun `every probe and ray is told by a glow for 30 ticks first, and only then, and the beam by its ring`() {
        val p = Motion.UFO
        for (shot in listOf(Motion.BossShot.PROBE, Motion.BossShot.RAY)) {
            val beats = p.shots.filterValues { shot in it }.keys
            assertTrue(beats.isNotEmpty())
            for (tick in 0 until p.period * 3) {
                val beat = tick % p.period
                val telling = beats.any { s -> Math.floorMod(s - beat, p.period) in 1..Config.UFO_TELL_TICKS }
                assertEquals(telling, Motion.ufoTell(p, tick, shot), "$shot at $tick")
            }
            for (s in beats) assertTrue(s > Config.UFO_TELL_TICKS, "a full tell before the first $shot too ($s)")
            // Nothing flashes: a glow comes on once per shot and stays on for its whole tell (never above 3 Hz).
            val on = (0 until p.period).map { Motion.ufoTell(p, p.period + it, shot) }
            val changes = (1 until on.size).count { on[it] != on[it - 1] }
            assertTrue(changes <= 2 * beats.size, "$shot glow changes $changes times a beat")
            assertTrue(Config.UFO_TELL_TICKS >= 20, "a glow lasts at least a third of a second")
        }
        assertFalse(Motion.ufoTell(p, -1, Motion.BossShot.RAY))
        // The beam's ring shows a while before it beams.
        assertEquals(Motion.Beam.TELL, Motion.beamPhase(0))
        assertEquals(Motion.Beam.TELL, Motion.beamPhase(Config.BEAM_TELL_TICKS - 1))
        assertEquals(Motion.Beam.ON, Motion.beamPhase(Config.BEAM_TELL_TICKS))
        assertEquals(Motion.Beam.OVER, Motion.beamPhase(Config.BEAM_TELL_TICKS + Config.BEAM_ON_TICKS))
    }

    /** A UFO fight on flat Moon ground: the runner has just woken it. */
    private fun ufoFight(width: Int = 400, low: Boolean = true): Game {
        val g = arena(width, '9', 20, low = low).started()
        g.until { boss != null }
        return g
    }

    @Test
    fun `the tractor beam is marked ahead, rings harmlessly, then drags the runner back, and never hurts`() {
        val beat = Motion.UFO.shots.filterValues { Motion.BossShot.BEAM in it }.keys.min()
        val g = ufoFight()
        val bot = Autopilot(allowThrow = false)
        while (fightTick(g) < beat) g.step(bot.decide(g))
        val beam = g.enemyShots.single { it.beam }
        assertEquals(Motion.beamX(g.player.centerX), beam.x, 0.01f)
        assertEquals(GROUND_TOP, beam.y)
        assertEquals(Config.BEAM_W, beam.size)
        assertTrue(beam.x - (g.player.x + Config.PLAYER_W) > 6 * t, "marked well ahead")
        // Dodging the rest (no throws): he runs into it as it beams, is dragged slower, comes out the far side unhurt.
        val idle = g.copy()
        val dodger = Autopilot(allowThrow = false)
        var slowest = Float.MAX_VALUE
        var dragged = 0
        var n = 0
        val idleBeam = idle.enemyShots.single { it.beam }
        while (idle.player.x < beam.x + beam.size + 2 * t && n++ < 400) {
            val x0 = idle.player.x
            idle.step(dodger.decide(idle))
            val inBeam = idle.player.x < beam.x + beam.size && idle.player.x + Config.PLAYER_W > beam.x
            if (inBeam && Motion.beamPhase(idleBeam) == Motion.Beam.ON) dragged++
            slowest = minOf(slowest, idle.player.x - x0)
            assertTrue(GameEvent.HURT !in idle.events, "not hurt in the beam")
        }
        assertTrue(dragged > 10, "he was in it while it beamed ($dragged ticks)")
        assertTrue(slowest < Config.RUN_SPEED - Config.BEAM_PULL / 2, "it dragged him back to ${"%.2f".format(slowest)} a tick")
        assertTrue(slowest > 0f, "but never stopped him: he keeps running out of it")
        // Gone once its time is up.
        idle.until(400) { idleBeam !in enemyShots }
    }

    @Test
    fun `a runner held in the beam from its ring to its end is never hurt by it`() {
        // Kept in its middle every tick (the drag alone can't hold him there), with every other shot taken out.
        val (g, beam) = ufoFirst(Motion.BossShot.BEAM) { it.beam }
        var on = 0
        var n = 0
        while (beam in g.enemyShots && n++ < 400) {
            onlyShot(g, beam)
            g.player.x = beam.x + (beam.size - Config.PLAYER_W) / 2
            g.step(Input.NONE)
            if (beam in g.enemyShots && Motion.beamPhase(beam) == Motion.Beam.ON) on++
            assertFalse(GameEvent.HURT in g.events, "hurt in the beam at its age ${beam.travelled}")
        }
        assertTrue(beam !in g.enemyShots, "it ended")
        assertTrue(on >= Config.BEAM_ON_TICKS - 1, "he stood in it while it beamed ($on ticks)")
        assertEquals(0, g.heartsLost)
    }

    @Test
    fun `a runner who does nothing runs through the whole first beam unhurt`() {
        // A runner doing nothing is dragged through the first beam: every hit he takes in it is a
        // probe's or a ray's (the first probe lies near its far end), never the beam's.
        val g = ufoFight()
        g.until(Motion.UFO.period) { enemyShots.any { it.beam } }
        val beam = g.enemyShots.single { it.beam }
        var beamed = 0
        var hurtByBeamAlone = 0
        g.until(600) {
            val inIt = player.x < beam.x + beam.size && player.x + Config.PLAYER_W > beam.x
            if (inIt && Motion.beamPhase(beam) == Motion.Beam.ON) beamed++
            val other = enemyShots.any { s -> !s.beam && Box(s.x + 1f, s.y + 1f, s.size - 2f, s.size - 2f).overlaps(player.box) } ||
                bossBox(boss!!).overlaps(player.box)
            if (GameEvent.HURT in events && inIt && !other) hurtByBeamAlone++
            player.x > beam.x + beam.size
        }
        assertTrue(beamed > 10, "he ran through it while it beamed ($beamed ticks)")
        assertEquals(0, hurtByBeamAlone, "hurt by the beam")
    }

    @Test
    fun `the beam's ring drags nothing - a runner fast enough to reach it before it beams keeps his speed`() {
        // At a faster run he reaches the marked spot while it is still only its ring (the tell).
        val rows = Array(15) { CharArray(400) { '.' } }
        for (c in 0 until 400) { rows[0][c] = '#'; rows[1][c] = '#' }
        rows[4][20] = '9'
        val level = Level.fromRows(*(14 downTo 0).map { String(rows[it]) }.toTypedArray()).also { it.addLowGravity() }
        val g = Game.custom(level, speed = 4.4f).started()
        g.until { boss != null }
        g.until(Motion.UFO.period) { enemyShots.any { it.beam } }
        val beam = g.enemyShots.single { it.beam }
        var inRing = 0
        g.until(300) {
            val inIt = player.x < beam.x + beam.size && player.x + Config.PLAYER_W > beam.x
            if (inIt && Motion.beamPhase(beam) == Motion.Beam.TELL) {
                inRing++
                assertEquals(0f, player.drift, "dragged by the ring alone")
            }
            player.x > beam.x + beam.size || Motion.beamPhase(beam) != Motion.Beam.TELL
        }
        assertTrue(inRing > 3, "he stood in the ring ($inRing ticks)")
    }

    @Test
    fun `the beam drags him only once he is in it - a tile in front of it he keeps the run speed`() {
        // Held three tiles short of it through its ring, then let run into it while it beams, alone (no other shot).
        val (g, beam) = ufoFirst(Motion.BossShot.BEAM) { it.beam }
        var n = 0
        while (Motion.beamPhase(beam) == Motion.Beam.TELL && n++ < 400) {
            onlyShot(g, beam)
            g.player.x = beam.x - 3 * t - Config.PLAYER_W
            g.step(Input.NONE)
        }
        assertEquals(Motion.Beam.ON, Motion.beamPhase(beam))
        var inFront = 0
        var inIt = 0
        while (Motion.beamPhase(beam) == Motion.Beam.ON && g.player.x < beam.x + beam.size) {
            onlyShot(g, beam)
            // The drag is decided from where he stands as the tick starts.
            val front = g.player.x + Config.PLAYER_W
            val overlaps = g.player.x < beam.x + beam.size && front > beam.x
            g.step(Input.NONE)
            if (!overlaps && front > beam.x - t) {
                inFront++
                assertEquals(0f, g.player.drift, "dragged ${beam.x - front} short of the beam")
            }
            if (overlaps) {
                inIt++
                assertTrue(g.player.drift < 0f, "not dragged in it")
            }
        }
        assertTrue(inFront > 3, "he ran the last tile up to it while it beamed ($inFront ticks)")
        assertTrue(inIt > 10, "and on into it ($inIt ticks)")
    }

    @Test
    fun `probes drop from the hatch, sink slowly, lie ahead of the runner, trip him if he does nothing, and are hopped`() {
        val g = ufoFight()
        val bot = Autopilot(allowThrow = false)
        while (g.enemyShots.none { it.falling }) g.step(bot.decide(g))
        val probe = g.enemyShots.single { it.falling }
        assertEquals(Config.PROBE_SIZE, probe.size)
        val box = g.bossBox(g.boss!!)
        assertEquals(Motion.probeStartX(box), probe.x, 0.01f)
        // It sinks slower than a vulture's bone.
        assertTrue(Config.PROBE_GRAVITY < Config.ROCK_GRAVITY)
        var ticks = 0
        while (probe.falling) { g.step(bot.decide(g)); ticks++ }
        assertTrue(ticks > 15, "it sank for $ticks ticks")
        assertEquals(GROUND_TOP, probe.y)
        assertTrue(probe.x - (g.player.x + Config.PLAYER_W) > 3 * t, "landed ${(probe.x - g.player.x) / t} tiles ahead")
        val x = probe.x
        val idle = g.copy()
        var hit = false
        idle.until(300) { hit = hit || (GameEvent.HURT in events && player.box.overlaps(Box(x, GROUND_TOP, Config.PROBE_SIZE, Config.PROBE_SIZE))); player.x > x + Config.PROBE_SIZE }
        assertTrue(hit, "a runner who does nothing trips on it")
        val hop = g.copy()
        var hurt = false
        repeat(150) {
            val near = x - (hop.player.x + Config.PLAYER_W) in 0f..8f && hop.player.onGround
            hop.step(if (near) Input.JUMP else Input.NONE)
            hurt = hurt || (GameEvent.HURT in hop.events && hop.player.box.overlaps(Box(x, GROUND_TOP, Config.PROBE_SIZE, Config.PROBE_SIZE)))
        }
        assertFalse(hurt, "hopped")
    }

    @Test
    fun `the ray flies slowly at head height, through a standing runner and over a slide`() {
        val beat = Motion.UFO.shots.filterValues { Motion.BossShot.RAY in it }.keys.min()
        val g = ufoFight()
        val bot = Autopilot(allowThrow = false)
        while (fightTick(g) < beat) g.step(bot.decide(g))
        val ray = g.enemyShots.single { it.size == Config.RAY_SIZE }
        assertEquals(Motion.RAY_Y, ray.y)
        assertEquals(-Config.RAY_SPEED, ray.vx)
        assertTrue(Config.RAY_SPEED < Config.BOSS_SHOT_SPEED, "slower than a boss's usual shot")
        assertTrue(GROUND_TOP + Config.SLIDE_H < ray.y + 1f)
        assertTrue(GROUND_TOP + Config.PLAYER_H > ray.y + 1f)
        // It goes through a standing runner wherever it meets him (its box a pixel in, as the game tests
        // it): a runner who does nothing is spared only because each ray follows a probe, whose hit
        // bounces him up over it (the pair is the fight's timing). A slide as it comes passes under it.
        val standing = Box(ray.x - 4f, GROUND_TOP, Config.PLAYER_W, Config.PLAYER_H)
        assertTrue(Box(ray.x + 1f, ray.y + 1f, ray.size - 2f, ray.size - 2f).overlaps(standing), "the ray goes through a standing runner")
        // Alone (no probe to bounce him over it, no beam to slow him), it hurts a runner who does nothing...
        fun hitBox(s: EnemyShot) = Box(s.x + 1f, s.y + 1f, s.size - 2f, s.size - 2f)
        val idle = g.copy()
        val ir = idle.enemyShots.single { it.size == Config.RAY_SIZE }
        var met = false
        var idleHurt = false
        var n = 0
        while (!idleHurt && ir in idle.enemyShots && n++ < 120) {
            onlyShot(idle, ir)
            idle.step(Input.NONE)
            met = met || hitBox(ir).overlaps(idle.player.box)
            if (GameEvent.HURT in idle.events) {
                assertFalse(idle.bossBox(idle.boss!!).overlaps(idle.player.box), "hurt by the UFO, not its ray")
                idleHurt = true
            }
        }
        assertTrue(met && idleHurt, "alone, the ray hits a runner who does nothing")
        // ...and a slide as it comes passes under it: on no tick does it touch him.
        val slide = g.copy()
        val r = slide.enemyShots.single { it.size == Config.RAY_SIZE }
        var passed = false
        n = 0
        while (r in slide.enemyShots && !passed && n++ < 120) {
            onlyShot(slide, r)
            val near = r.x - (slide.player.x + Config.PLAYER_W) in 0f..12f
            slide.step(if (near) Input.SLIDE else Input.NONE)
            assertFalse(hitBox(r).overlaps(slide.player.box), "the ray touched the sliding runner")
            assertFalse(GameEvent.HURT in slide.events, "hurt under the ray")
            passed = r.x + r.size < slide.player.x
        }
        assertTrue(passed, "the ray went by him")
    }

    @Test
    fun `the UFO wakes at full strength and is beaten with seeds alone, under the Moon's gravity`() {
        val pouches = (30..390 step 20).map { it to 'a' }.toTypedArray()
        val g = arena(440, '9', 20, 420, *pouches).started()
        assertTrue(g.level.lowGravity)
        g.until { GameEvent.BOSS_START in events }
        assertEquals(Config.UFO_HP, g.bossHp)
        val rec = playOut(g, limit = 60 * 180)
        assertNotNull(g.result, "not finished: ${g.phase}\n${AsciiRenderer.render(g)}\n${rec.replay().encode()}")
        assertEquals(1, g.bossesDefeated)
        assertTrue(g.isDefeated(g.level.entities.single { it.kind == EntityKind.UFO }))
        assertEquals(0, g.result!!.deaths)
    }

    @Test
    fun `a copy with a beam, a probe and a ray about plays out exactly, and a death brings the UFO back whole`() {
        val g = ufoFight(700)
        val bot = Autopilot(allowThrow = false)
        var n = 0
        while (!(g.enemyShots.any { it.beam } && g.enemyShots.any { it.size == Config.PROBE_SIZE } && g.enemyShots.any { it.size == Config.RAY_SIZE }) && n++ < 3000) g.step(bot.decide(g))
        assertTrue(g.enemyShots.any { it.beam }, "a beam, a probe and a ray at once")
        val c = g.copy()
        assertEquals(g.fingerprint(), c.fingerprint())
        assertTrue("beam(" in g.fingerprint())
        repeat(600) { val i = bot.decide(g); g.step(i); c.step(i) }
        assertEquals(g.fingerprint(), c.fingerprint())
        g.until(4000) { phase == Phase.RESPAWNING }
        g.until { phase == Phase.RUNNING }
        assertNull(g.boss)
        assertTrue(g.enemyShots.isEmpty())
        g.until { boss != null }
        assertEquals(Config.UFO_HP, g.bossHp)
    }

    // ------------------------------------------------------------------ the Mecha Crow King (world 10)

    /** Seed pouches every 20 columns along a King's test arena (as his own arena has them every 16), up to column [to]. */
    private fun pouches(to: Int) = (40 until to - 20 step 20).map { it to 'a' }.toTypedArray()

    /** A Crow King fight on flat ground, [width] wide (no gate), with pouches up to column [pouchesTo], the runner having just woken him. */
    private fun kingFight(width: Int = 1600, pouchesTo: Int = width): Game {
        val g = arena(width, '/', 20, null, *pouches(pouchesTo)).started()
        g.until { boss != null }
        return g
    }

    /** Plays [g] with the autopilot (throwing) until the King's fight reaches [phase]; fails after [limit] ticks. */
    private fun toPhase(g: Game, phase: Int, limit: Int = 60 * 90) {
        val bot = Autopilot()
        var n = 0
        while (g.bossPhase < phase) {
            check(n++ < limit) { "phase $phase not reached: ${g.bossPhase}, hp ${g.bossHp}\n${AsciiRenderer.render(g)}" }
            g.step(bot.decide(g))
        }
    }

    private val ownGears = setOf(Motion.BossShot.GEAR_SAW, Motion.BossShot.GEAR_SPIN)

    @Test
    fun `the Mecha Crow King fights in three phases, old foes' attacks then his own, the most hits of all`() {
        assertEquals(EntityKind.CROW_KING, EntityKind.of('/'))
        assertTrue(EntityKind.CROW_KING.boss && !EntityKind.CROW_KING.enemy)
        val p = Motion.CROW_KING
        assertEquals(listOf(Motion.KING_1, Motion.KING_2, Motion.KING_3), p.phases)
        assertEquals(p.phases.sumOf { it.hp }, p.hp)
        for (other in listOf(Motion.CROW, Motion.OWL, Motion.HAWK, Motion.VULTURE, Motion.PHOENIX, Motion.STORM_EAGLE, Motion.BAT, Motion.CRAB, Motion.UFO)) {
            assertTrue(p.hp > other.hp, "more hits than every boss before him")
            assertTrue(other.phases.isEmpty(), "no other boss fights in phases")
            assertTrue(other.shots.values.none { s -> s.any { it in ownGears } }, "no other boss throws gears")
        }
        // Phase 1: the vulture's bones and the phoenix's fireballs, with a ground shot.
        assertEquals(setOf(Motion.BossShot.DROP, Motion.BossShot.ARC, Motion.BossShot.ARC_FAR, Motion.BossShot.LOW), Motion.KING_1.shots.values.flatten().toSet())
        // Phase 2: the eagle's lightning and the bat's rings (and the eagle's gust), on the bat's two-dive beat.
        assertEquals(setOf(Motion.BossShot.STRIKE_NEAR, Motion.BossShot.STRIKE_MID, Motion.BossShot.STRIKE_FAR, Motion.BossShot.RING, Motion.BossShot.RING_LOW, Motion.BossShot.HIGH), Motion.KING_2.shots.values.flatten().toSet())
        assertEquals(2, Motion.KING_2.swoops.size)
        // Phase 3: his own gear-saws and spinning gears, and a dive.
        assertEquals(ownGears, Motion.KING_3.shots.values.flatten().toSet())
        assertEquals(1, Motion.KING_3.swoops.size)
        for (q in p.phases) {
            // Every swoop ends inside its beat, and no shot is fired in one (the swoop's dodge is a slide).
            for (s in q.swoops) {
                assertTrue(s + Config.BOSS_SWOOP_TICKS + Config.BOSS_RETURN_TICKS <= q.period, "a swoop at $s runs past the beat of ${q.period}")
                for (beat in q.shots.keys) assertTrue(beat !in s until s + Config.BOSS_SWOOP_TICKS + Config.BOSS_RETURN_TICKS, "a shot at $beat in the swoop at $s")
            }
        }
        // The old foes' attacks are made as theirs, his own as his.
        assertEquals(EntityKind.VULTURE, Motion.shotKind(EntityKind.CROW_KING, Motion.BossShot.DROP))
        assertEquals(EntityKind.PHOENIX, Motion.shotKind(EntityKind.CROW_KING, Motion.BossShot.ARC_FAR))
        assertEquals(EntityKind.STORM_EAGLE, Motion.shotKind(EntityKind.CROW_KING, Motion.BossShot.STRIKE_MID))
        assertEquals(EntityKind.BAT, Motion.shotKind(EntityKind.CROW_KING, Motion.BossShot.RING_LOW))
        assertEquals(EntityKind.CROW_KING, Motion.shotKind(EntityKind.CROW_KING, Motion.BossShot.GEAR_SAW))
        assertEquals(EntityKind.UFO, Motion.shotKind(EntityKind.UFO, Motion.BossShot.RAY))
    }

    @Test
    fun `in the real fight his phase-1 bones and fireballs fly as the vulture's and the phoenix's, phase 2's strikes and rings as the eagle's and the bat's`() {
        val g = kingFight()
        // Each shot as it is made, by the phase that made it (a bone of phase 1 may still lie there in phase 2).
        val seen = HashSet<String>()
        val made = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<EnemyShot, Boolean>())
        val bot = Autopilot()
        var n = 0
        while (g.bossPhase < 2 && n++ < 60 * 60) {
            g.step(bot.decide(g))
            for (s in g.enemyShots) if (made.add(s)) seen += "${g.bossPhase}:${s.kind}:${if (s.strike) "strike" else if (s.falling) "falling" else "flying"}"
        }
        assertTrue(g.bossPhase == 2, "phase 3 reached")
        for (want in listOf("0:VULTURE:falling", "0:PHOENIX:falling", "0:CROW_KING:flying", "1:STORM_EAGLE:strike", "1:BAT:flying")) assertTrue(want in seen, "$want in $seen")
        // Nothing of phase 2's in phase 1, nor the other way round.
        assertTrue(seen.none { it.startsWith("0:STORM_EAGLE") || it.startsWith("0:BAT") || it.startsWith("1:VULTURE") }, "$seen")
    }

    @Test
    fun `a beaten phase staggers him into the next, no attacks and seeds bouncing off, his path never jumping, and its hearts full`() {
        val g = kingFight()
        val king = g.boss!!
        toPhase(g, 1)
        assertTrue(GameEvent.BOSS_PHASE in g.events)
        assertEquals(Config.KING_HP_2, g.bossHp)
        assertEquals(1, g.phaseReached)
        assertTrue(g.bossStaggering)
        // No new attack while he staggers, and a seed thrown into him then takes no heart.
        val shotsBefore = g.enemyShots.size
        var staggerTicks = 0
        var last = g.bossBox(king)
        var met = 0
        while (g.bossStaggering) {
            // Seeds at him the whole stagger (past his hit flash), some of them meeting him as he bobs low.
            // A seed gone short of its range in the open air met him (and bounced off: no heart taken).
            val flying = g.seedsInFlight.filter { it.travelled < Config.SEED_RANGE - 10f }.toSet()
            g.step(if (!g.bossFlashing && g.seedCooldown == 0 && g.seeds > 0) Input.THROW else Input.NONE)
            if (flying.any { it !in g.seedsInFlight }) met++
            staggerTicks++
            assertTrue(GameEvent.SHOT !in g.events, "no attack in the stagger")
            assertEquals(Config.KING_HP_2, g.bossHp, "seeds bounce off a staggering King")
            val b = g.bossBox(king)
            assertTrue(abs(b.x - last.x) < 14f && abs(b.y - last.y) < 14f, "he jumped at stagger tick $staggerTicks: $last -> $b")
            last = b
        }
        assertTrue(g.enemyShots.size <= shotsBefore, "nothing new flies")
        assertTrue(met > 0, "a seed met him in the stagger (and bounced off)")
        assertTrue(staggerTicks >= Config.KING_STAGGER_TICKS, "about 2 s ($staggerTicks ticks)")
        assertTrue(staggerTicks <= Config.KING_STAGGER_TICKS + Config.BOSS_SWOOP_TICKS + Config.BOSS_RETURN_TICKS)
        // Out of it, his path goes on without a jump into the next phase's beat.
        repeat(60) {
            g.step(Input.NONE)
            val b = g.bossBox(king)
            assertTrue(abs(b.x - last.x) < 14f && abs(b.y - last.y) < 14f, "he jumped leaving the stagger: $last -> $b")
            last = b
        }
    }

    @Test
    fun `his path never jumps through every phase and every stagger, whatever tick it starts`() {
        val e = Entity(0, EntityKind.CROW_KING, 0f, 4 * t)
        val px = 500f
        val p = Motion.CROW_KING
        for (phase in 1 until p.phases.size) for (at in 0 until p.phases[phase - 1].period step 7) {
            var last = Motion.bossBox(e, at, px, phase - 1, -1)
            for (tick in at until at + 500) {
                val b = Motion.bossBox(e, tick, px, phase, at)
                assertTrue(abs(b.x - last.x) < 14f && abs(b.y - last.y) < 14f, "phase $phase staggering at $at jumped at $tick: $last -> $b")
                last = b
            }
        }
    }

    @Test
    fun `a death in a later phase brings him back in that phase, its hearts full, and the runner back with every seed`() {
        for (phase in 1..2) {
            // Pouches only as far as the fight needs to reach the phase (about column 120 for phase 2, 250 for 3): none
            // where he runs on undodging to his death, so the respawn's top-up has something to do.
            val g = kingFight(pouchesTo = if (phase == 1) 130 else 260)
            toPhase(g, phase)
            // Spend the seeds into the stagger (they bounce off).
            while (g.bossStaggering && g.seeds > 1) g.step(if (g.seedCooldown == 0) Input.THROW else Input.NONE)
            assertTrue(g.seeds < Config.START_SEEDS, "${g.seeds} seeds left")
            // Stop dodging: his attacks take the hearts.
            g.until(60 * 60) { this.phase == Phase.RESPAWNING }
            assertEquals(phase, g.phaseReached)
            assertTrue(g.seeds < Config.START_SEEDS, "${g.seeds} seeds at the death")
            g.until(200) { this.phase == Phase.RUNNING }
            assertEquals(Config.MAX_SEEDS, g.seeds, "every seed for the phase")
            assertEquals(-1, g.bossStaggerAt)
            g.until { boss != null }
            assertEquals(phase, g.bossPhase, "back in phase ${phase + 1}")
            assertEquals(Motion.CROW_KING.phases[phase].hp, g.bossHp)
            assertFalse(g.bossStaggering, "no stagger on waking again")
        }
        // A death in phase 1 is the plain rule: he comes back at phase 1, the seeds as for any boss.
        val g = kingFight()
        g.until(60 * 60) { this.phase == Phase.RESPAWNING }
        assertEquals(0, g.phaseReached)
        val had = g.seeds
        g.until(200) { this.phase == Phase.RUNNING }
        assertEquals(maxOf(had, Config.START_SEEDS), g.seeds)
    }

    @Test
    fun `a respawn in each later phase still leaves 6 s of runway before 10-5's gate`() {
        // The arena rule for every phase: dying in phase 2 or 3 brings you back at the arena's flag, and
        // the autopilot then wins that phase and the rest with at least 6 s of the clock face to spare.
        for (phase in 1..2) {
            val g = Game.practice("10-5", 2)
            val bot = Autopilot()
            while (g.bossPhase < phase) g.step(bot.decide(g))
            g.until(60 * 60) { this.phase == Phase.RESPAWNING }
            g.until(200) { this.phase == Phase.RUNNING }
            val fresh = Autopilot()
            while (g.boss == null) g.step(fresh.decide(g))
            val woke = g.player.x
            val gate = (Level.col(woke) until g.level.widthTiles).first { c -> (0 until Config.VIEW_ROWS).any { g.level.tile(c, it) == Tile.GATE } }
            val runway = ((gate * t - Config.PLAYER_W - woke) / Config.RUN_SPEED).toInt()
            var fight = 0
            while (GameEvent.BOSS_DEFEATED !in g.events) {
                g.step(fresh.decide(g))
                fight++
                check(fight < 60 * 120) { "not beaten" }
            }
            assertEquals(0, g.deaths - 1, "no second death")
            assertTrue(runway - fight >= 6 * 60, "phase ${phase + 1}: a ${fight}-tick fight with $runway ticks of runway")
        }
    }

    @Test
    fun `a copy mid-stagger plays out exactly, and only a fight in phases writes its phase into the fingerprint`() {
        val g = kingFight()
        toPhase(g, 1)
        g.run(30)
        assertTrue(g.bossStaggering)
        assertTrue(" phase=1/1 stagger=" in g.fingerprint(), g.fingerprint())
        val c = g.copy()
        assertEquals(g.fingerprint(), c.fingerprint())
        val bot1 = Autopilot()
        val bot2 = Autopilot()
        repeat(600) { g.step(bot1.decide(g)); c.step(bot2.decide(c)) }
        assertEquals(g.fingerprint(), c.fingerprint())
        // An older boss's fight writes nothing new: its fingerprint has no phase.
        val crow = arena().started()
        crow.until { boss != null }
        crow.run(100)
        assertFalse(" phase=" in crow.fingerprint())
        assertEquals(0, crow.bossPhase)
        assertEquals(crow.bossHp, crow.bossHeartsLeft)
    }

    @Test
    fun `his phase-3 bell hangs over him only in his last phase, and a ring really halves his beat`() {
        val g = kingFight()
        assertFalse(g.kingBellUp, "no bell in phase 1")
        toPhase(g, 2)
        g.until(400) { !bossStaggering }
        assertTrue(g.kingBellUp)
        // A double jump and a throw at its top reach the bell (as a person would); found by trying the timings.
        val r = assertNotNull(ringKingBell(g), "a double jump and a throw ring it")
        assertEquals(Config.BELL_SLOW_TICKS, r.slowTicks)
        assertTrue(r.bellResting(r.bossId))
        // His beat runs at half speed while the slow lasts: 90 fight ticks in 180, and he throws fewer gears
        // in them than he does in the same 180 ticks unslowed (counted as they are made).
        fun thrown(h: Game): Int {
            var n = 0
            repeat(Config.BELL_SLOW_TICKS) { h.step(Input.NONE); if (GameEvent.SHOT in h.events) n++ }
            return n
        }
        val f0 = r.fightTick
        val rungShots = thrown(r)
        assertEquals(Config.BELL_SLOW_TICKS / 2, r.fightTick - f0)
        // Without the ring, the same 180 ticks are 180 of his beat (from the same point of it).
        val plain = g.copy()
        while (plain.fightTick < f0) plain.step(Input.NONE)
        val p0 = plain.fightTick
        val plainShots = thrown(plain)
        assertEquals(Config.BELL_SLOW_TICKS, plain.fightTick - p0)
        assertTrue(rungShots < plainShots, "$rungShots shots slowed, $plainShots not")
        // A standing throw never reaches it (the autopilot's throws can't ring it by chance).
        assertTrue(Motion.kingBellBox(0f).y > GROUND_TOP + 10f + Config.SEED_SIZE + 4.5f * t, "over a full jump's throw")
    }

    @Test
    fun `in phases 1 and 2 a seed through where the bell hangs rings nothing`() {
        val g = kingFight()
        // The very double-jump throws that ring it in phase 3 (see the test before): in phase 1 none rings anything...
        assertNull(ringKingBell(g))
        assertEquals(0, g.slowTicks)
        // ...nor in phase 2, out of its opening stagger, as in phase 3's test.
        toPhase(g, 1)
        g.until(400) { !bossStaggering }
        assertEquals(1, g.bossPhase)
        assertFalse(g.kingBellUp, "no bell in phase 2")
        assertNull(ringKingBell(g), "nothing rings in phase 2")
        assertEquals(0, g.slowTicks)
    }

    /**
     * Tries every double jump and throw at its top (first jump held [10..24], the second held [0..12],
     * the throw [4..30] ticks after) from [g], each on a copy, and returns the first copy that rang a
     * bell, or null.
     */
    private fun ringKingBell(g: Game): Game? {
        for (first in 10..24 step 2) for (wait in 0..12 step 2) for (throwAt in 4..30 step 2) {
            val h = g.copy()
            repeat(first) { h.step(Input.JUMP) }
            repeat(2) { h.step(Input.NONE) }
            h.step(Input.JUMP)
            repeat(wait) { h.step(Input.JUMP) }
            repeat(throwAt) { h.step(Input.NONE) }
            h.step(Input.THROW)
            repeat(30) {
                h.step(Input.NONE)
                if (GameEvent.BELL in h.events) return h
            }
        }
        return null
    }

    @Test
    fun `his gear-saws roll along the ground bouncing (hop them), his spinning gears fly at head height (slide under them)`() {
        val g = kingFight()
        toPhase(g, 2)
        val bot = Autopilot(allowThrow = false)
        while (g.enemyShots.none { it.rolling }) g.step(bot.decide(g))
        val saw = g.enemyShots.first { it.rolling }
        assertEquals(EntityKind.CROW_KING, saw.kind)
        assertEquals(GROUND_TOP, saw.y, "it starts on the ground")
        // It bounces: up to GEAR_SAW_HOP over the ground, back down to it, as it rolls.
        val ys = (0..200).map { Motion.gearSawY(it.toFloat()) }
        assertEquals(GROUND_TOP + Config.GEAR_SAW_HOP, ys.max(), 0.5f)
        assertEquals(GROUND_TOP, ys.min(), 0.01f)
        // Met alone (no other shot), a runner who does nothing is hit; the autopilot hops it clean.
        val idle = g.copy().also { onlyShot(it, it.enemyShots.first { s -> s.rolling }) }
        idle.until(200) { GameEvent.HURT in events }
        val hop = g.copy().also { onlyShot(it, it.enemyShots.first { s -> s.rolling }) }
        val dodger = Autopilot(allowThrow = false)
        val x0 = hop.enemyShots.single().x
        while (hop.enemyShots.isNotEmpty() && hop.enemyShots.first().x > hop.player.x - 2 * t && hop.player.x < x0 + 10 * t) {
            hop.step(dodger.decide(hop))
            assertTrue(GameEvent.HURT !in hop.events, "hopped")
        }
        // The spinning gear: at head height, over a slide, through a standing runner.
        while (g.enemyShots.none { it.kind == EntityKind.CROW_KING && !it.rolling }) g.step(bot.decide(g))
        val spin = g.enemyShots.first { it.kind == EntityKind.CROW_KING && !it.rolling }
        assertEquals(Motion.GEAR_SPIN_Y, spin.y)
        assertTrue(spin.y + 1f > GROUND_TOP + Config.SLIDE_H, "over a slide")
        assertTrue(spin.y + 1f < GROUND_TOP + Config.PLAYER_H, "into a standing head")
        val slide = g.copy().also { onlyShot(it, it.enemyShots.first { s -> s.kind == EntityKind.CROW_KING && !s.rolling }) }
        var n = 0
        while (slide.enemyShots.isNotEmpty() && n++ < 200) {
            slide.step(Input.SLIDE)
            assertTrue(GameEvent.HURT !in slide.events, "slid under it")
        }
    }

    @Test
    fun `the Crow King is beaten with seeds alone, all three phases, and his defeat opens the gate`() {
        val g = arena(900, '/', 20, 800, *pouches(780)).started()
        val bot = Autopilot()
        var phases = 0
        var n = 0
        while (g.phase != Phase.FINISHED && n++ < 60 * 150) {
            g.step(bot.decide(g))
            if (GameEvent.BOSS_PHASE in g.events) phases++
        }
        assertEquals(Phase.FINISHED, g.phase)
        assertEquals(2, phases, "two staggers: three phases")
        assertTrue(g.gateOpen)
        assertEquals(1, g.bossesDefeated)
        assertEquals(0, g.deaths)
    }
}
