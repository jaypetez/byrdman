package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.flat
import com.jaypetez.byrdman.core.TestLevels.run
import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

/** Practice mode: start points, frozen flags ([Game.copy]) and instant retries. */
class PracticeTest {
    private val t = Config.TILE

    /** Plays [g] with the autopilot for [ticks] ticks (or until it stops running) and returns the inputs it took. */
    private fun autopilot(g: Game, ticks: Int): List<Input> {
        val bot = Autopilot()
        val inputs = ArrayList<Input>()
        repeat(ticks) {
            if (g.phase == Phase.FINISHED || g.phase == Phase.GAME_OVER) return inputs
            val i = bot.decide(g)
            inputs += i
            g.step(i)
        }
        return inputs
    }

    /** Plays on with the autopilot until the bird stands on something, then drops a flag there (a flag needs the ground). */
    private fun flagOnGround(g: Game, session: Practice) {
        val bot = Autopilot()
        var n = 0
        while (!g.player.onGround) {
            g.step(bot.decide(g))
            check(n++ < 600) { "never landed" }
        }
        assertTrue(session.drop(g), "a flag on the ground")
    }

    /** Plays [inputs] onto [g], returning its fingerprint after every tick. */
    private fun prints(g: Game, inputs: List<Input>): List<String> = inputs.map { g.step(it); g.fingerprint() }

    /** A scripted, input-rich sequence (jumps, holds, slides, throws), so a replay covers every input path. */
    private fun busyInputs(n: Int) = List(n) { i ->
        when (i % 37) {
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12 -> Input.JUMP
            20 -> Input(slide = true)
            28 -> Input(throwSeed = true)
            else -> Input.NONE
        }
    }

    // ------------------------------------------------------------------ the snapshot

    @Test
    fun `a flag dropped mid-run replays exactly same inputs and same fingerprint every tick`() {
        for (id in listOf("1-1", "1-4", "2-2")) {
            val g = Game.practice(id)
            val session = Practice(g)
            autopilot(g, 900)
            assertEquals(Phase.RUNNING, g.phase, "$id still running at the flag")
            flagOnGround(g, session)
            assertTrue(session.flagged)
            val atFlag = g.fingerprint()
            // Carry on from the flag with the autopilot, recording what it pressed.
            val after = ArrayList<String>()
            val bot = Autopilot()
            val inputs = ArrayList<Input>()
            repeat(1200) {
                if (g.phase == Phase.FINISHED) return@repeat
                val i = bot.decide(g)
                inputs += i
                g.step(i)
                after += g.fingerprint()
            }
            val retry = session.retry()
            assertNotSame(g, retry)
            assertEquals(atFlag, retry.fingerprint(), "$id: the retry is the flag")
            assertEquals(after, prints(retry, inputs), "$id: the retry plays out exactly as the run did")
            // And a second retry is the flag again, untouched by the first one's play.
            assertEquals(atFlag, session.retry().fingerprint())
        }
    }

    @Test
    fun `a flag survives the run it came from going on dying and being retried many times`() {
        val g = Game.practice("1-2")
        val session = Practice(g)
        autopilot(g, 600)
        flagOnGround(g, session)
        val atFlag = g.fingerprint()
        val script = busyInputs(800)
        val first = prints(session.retry(), script)
        repeat(3) { assertEquals(first, prints(session.retry(), script), "retry ${it + 2}") }
        assertEquals(atFlag, session.retry().fingerprint())
        assertEquals(5, session.retries)
    }

    @Test
    fun `practice from the start plays exactly like the stage and only its fingerprint says practice`() {
        val plain = Game.stage("1-3")
        val practice = Game.practice("1-3")
        val bot = Autopilot()
        var n = 0
        while (plain.phase != Phase.FINISHED && n++ < 60 * 60 * 3) {
            val i = bot.decide(plain)
            plain.step(i)
            practice.step(i)
            assertEquals(plain.fingerprint() + " practice", practice.fingerprint().replace(", practice=true", ""))
        }
        assertEquals(Phase.FINISHED, practice.phase)
        val r = practice.result!!
        assertTrue(r.practice)
        assertFalse(plain.result!!.practice)
        assertEquals(plain.result, r.copy(practice = false))
        assertFalse("practice" in plain.fingerprint(), "other runs keep their fingerprint (and ghost stamps)")
    }

    @Test
    fun `a stage result prints as it always did unless it is practice`() {
        val r = StageResult("1-1", 100, 2, 3, 3, 0, 0, 50, targetTicks = 90)
        assertEquals(
            "StageResult(stageId=1-1, ticks=100, coins=2, bigCoins=3, totalBigCoins=3, heartsLost=0, deaths=0, score=50, " +
                "assisted=false, iron=false, targetTicks=90)",
            r.toString(),
        )
        assertEquals(r.toString().dropLast(1) + ", practice=true)", r.copy(practice = true).toString())
    }

    // ------------------------------------------------------------------ retry

    @Test
    fun `a death goes straight back to the flag with no respawn delay`() {
        // Flat ground, then a pit at column 40.
        val g = Game.custom(
            Level.fromRows(
                ".".repeat(80),
                "#".repeat(40) + ".".repeat(6) + "#".repeat(34),
                "#".repeat(40) + ".".repeat(6) + "#".repeat(34),
            ),
            practice = true,
        )
        val session = Practice(g)
        g.started()
        g.until { player.x > 10 * t }
        assertTrue(session.drop(g))
        val atFlag = g.fingerprint()
        // Run on into the pit without jumping: the tick it dies, step hands back the flag.
        var cur = g
        var ticks = 0
        while (cur === g) {
            cur = session.step(cur, Input.NONE)
            check(ticks++ < 600)
        }
        assertTrue(GameEvent.DIED in g.events, "the old run died")
        assertEquals(Phase.RESPAWNING, g.phase, "a plain stage would wait to respawn")
        assertEquals(atFlag, cur.fingerprint(), "the new run is the flag, at once")
        assertEquals(Phase.RUNNING, cur.phase)
        assertEquals(0, cur.deaths)
        assertEquals(1, session.retries)
        // And it plays on from there: the same death comes at the same tick.
        var again = cur
        var ticks2 = 0
        while (again === cur) {
            again = session.step(again, Input.NONE)
            ticks2++
        }
        assertEquals(ticks, ticks2)
    }

    @Test
    fun `without a flag a retry goes back to the chosen start waiting for a tap`() {
        val g = Game.practice("1-1")
        val session = Practice(g)
        val start = g.fingerprint()
        autopilot(g, 500)
        assertFalse(session.flagged)
        val r = session.retry()
        assertEquals(start, r.fingerprint())
        assertEquals(Phase.READY, r.phase)
    }

    @Test
    fun `an Iron practice death goes back to the flag not to the start`() {
        val g = Game.practice("1-1", iron = true)
        val session = Practice(g)
        autopilot(g, 400)
        flagOnGround(g, session)
        val atFlag = g.fingerprint()
        var cur = g
        var n = 0
        // Hold slide forever: the run hits something or stalls, and dies.
        while (cur === g) {
            cur = session.step(cur, Input(slide = true))
            check(n++ < 60 * 60) { "never died" }
        }
        assertEquals(Phase.GAME_OVER, g.phase)
        assertEquals(atFlag, cur.fingerprint())
        assertTrue(cur.iron)
    }

    @Test
    fun `a flag can't be dropped while dying after the finish or from another run`() {
        val g = Game.custom(
            Level.fromRows(".".repeat(60), "#".repeat(20) + ".".repeat(6) + "#".repeat(34), "#".repeat(20) + ".".repeat(6) + "#".repeat(34)),
            practice = true,
        )
        val session = Practice(g)
        assertTrue(session.drop(g), "waiting at the start is fine")
        g.started()
        g.until { phase == Phase.RESPAWNING }
        assertFalse(session.drop(g), "not while dying")
        assertFalse(session.drop(Game.practice("1-1")), "not from another stage")
        assertFalse(session.drop(Game.stage("1-1")), "not from a plain run")
        assertFailsWith<IllegalArgumentException> { Practice(Game.stage("1-1")) }
        val done = Game.practice("1-1")
        val s2 = Practice(done)
        autopilot(done, 60 * 60 * 3)
        assertEquals(Phase.FINISHED, done.phase)
        assertFalse(s2.drop(done), "not after the finish")
    }

    // ------------------------------------------------------------------ start points

    @Test
    fun `a practice run can wait at any checkpoint and only real ones`() {
        val level = Content.default.levelFor(Content.default.stage("0-2"))
        val points = Game.startPoints(level)
        assertEquals(3, points, "0-2: the start and two checkpoints")
        val flags = level.entities.filter { it.kind == EntityKind.CHECKPOINT }.sortedBy { it.x }
        for (k in 1 until points) {
            val g = Game.practice("0-2", start = k)
            val e = flags[k - 1]
            assertEquals(Phase.READY, g.phase)
            assertEquals(e.x + (t - Config.PLAYER_W) / 2f, g.player.x)
            assertEquals(e.y, g.player.y)
            assertEquals(g.player.x, g.checkpointX)
            assertTrue(flags.take(k).all { g.isTaken(it) } && flags.drop(k).none { g.isTaken(it) })
            // The first tap starts it there, and a death in it comes back there.
            g.step(Input.JUMP)
            assertEquals(Phase.RUNNING, g.phase)
            assertTrue(g.player.x >= e.x)
        }
        assertFailsWith<IllegalArgumentException> { Game.practice("0-2", start = points) }
        assertFailsWith<IllegalArgumentException> { Game.practice("0-2", start = -1) }
        assertEquals(Game.practice("0-2").fingerprint(), Game.practice("0-2", start = 0).fingerprint())
    }

    @Test
    fun `every stage boss included can be finished in practice from its last checkpoint`() {
        for (s in Content.default.stages) {
            val points = Game.startPoints(Content.default.levelFor(s))
            val g = Game.practice(s.id, start = points - 1)
            val session = Practice(g)
            var cur = g
            val bot = Autopilot()
            var n = 0
            while (cur.phase != Phase.FINISHED && n++ < 60 * 60 * 4) cur = session.step(cur, bot.decide(cur))
            assertEquals(Phase.FINISHED, cur.phase, "${s.id} from start point ${points - 1}")
            assertTrue(cur.result!!.practice)
        }
    }

    // ------------------------------------------------------------------ gimmicks

    @Test
    fun `a flag inside a rising flood brings the water back to where it was`() {
        val g = Game.custom(
            Level.fromRows(*(List(3) { ".".repeat(400) } + (".".repeat(10) + "%" + ".".repeat(369) + "!") + "#".repeat(400) + "#".repeat(400)).toTypedArray()),
            practice = true,
        )
        val session = Practice(g)
        g.started()
        g.until { floodTick >= 0 }
        g.run(40)
        val top = g.floodTop
        assertTrue(top > 0f)
        session.drop(g)
        // Stand still in it (holding a slide keeps him low) until the water has him.
        var cur = g
        var n = 0
        while (cur === g) {
            cur = session.step(cur, Input.NONE)
            check(n++ < 60 * 60) { "the flood never got him" }
        }
        assertEquals(top, cur.floodTop, "the water is back where the flag was")
        assertEquals(g.floodFrom, cur.floodFrom)
        assertEquals(g.floodTo, cur.floodTo)
        assertEquals(cur.fingerprint(), session.retry().fingerprint())
        assertTrue(" flood=" in cur.fingerprint())
    }

    @Test
    fun `a flag in a chase brings the wall back to where it was`() {
        val wall = ".".repeat(60) + "#"
        val g = Game.custom(
            Level.fromRows(wall, wall, wall, wall, wall, wall, ".".repeat(10) + "&" + ".".repeat(79) + "!", "#".repeat(100), "#".repeat(100)),
            practice = true,
        )
        val session = Practice(g)
        g.started()
        g.until { chasing }
        g.run(20)
        val chaseX = g.chaseX
        session.drop(g)
        var cur = g
        var n = 0
        while (cur === g) {
            cur = session.step(cur, Input.NONE)
            check(n++ < 60 * 60) { "the wall never caught him" }
        }
        assertEquals(DeathCause.CAUGHT, g.deathCause)
        assertTrue(cur.chasing)
        assertEquals(chaseX, cur.chaseX)
    }

    @Test
    fun `flags in the real flood and chase stages replay exactly`() {
        for ((id, inSection) in listOf<Pair<String, (Game) -> Boolean>>("2-3" to { it.floodTick >= 0 }, "3-3" to { it.chasing })) {
            val g = Game.practice(id)
            val session = Practice(g)
            val bot = Autopilot()
            var n = 0
            while (!inSection(g)) {
                g.step(bot.decide(g))
                check(n++ < 60 * 60 * 3) { "$id: never reached its gimmick" }
            }
            flagOnGround(g, session)
            val inputs = autopilot(g, 600)
            val end = g.fingerprint()
            val retry = session.retry()
            assertTrue(inSection(retry), "$id: the retry is inside the gimmick")
            prints(retry, inputs)
            assertEquals(end, retry.fingerprint(), "$id: same inputs from the flag, same game")
        }
    }

    // ------------------------------------------------------------------ doomed flags and the way back

    @Test
    fun `a flag from a run that is not this session's stage or Iron or bird is refused`() {
        val session = Practice(Game.practice("1-1"))
        val own = Game.practice("1-1").started()
        assertEquals(null, session.refusal(own), "the session's own run, standing at the start")
        // Each of these differs from the session's run in one way: none may become its retry point.
        val others = mapOf(
            "another stage" to Game.practice("1-2"),
            "a plain run" to Game.stage("1-1"),
            "an Iron practice" to Game.practice("1-1", iron = true),
            "another bird" to Game.practice("1-1", bird = Bird.HOPPER),
        )
        for ((what, g) in others) {
            g.started()
            assertTrue(g.player.onGround, what)
            assertEquals(Practice.NoFlag.NOT_NOW, session.refusal(g), what)
            assertFalse(session.drop(g), what)
        }
        assertFalse(session.flagged)
        assertEquals("1-1", session.retry().stageId)
        assertFalse(session.retry().iron)
        assertEquals(Bird.STANDARD, session.retry().bird)
    }

    @Test
    fun `a flag in mid-air is refused so a retry can never be a doomed fall`() {
        // Flat ground, then a wide pit at column 40 nothing can clear.
        val g = Game.custom(
            Level.fromRows(".".repeat(120), "#".repeat(40) + ".".repeat(40) + "#".repeat(40), "#".repeat(40) + ".".repeat(40) + "#".repeat(40)),
            practice = true,
        )
        val session = Practice(g)
        g.started()
        g.until { player.x > 41 * t }
        // Over the pit, falling, the air jump spent: a doomed spot.
        g.step(Input.JUMP)
        g.step(Input.NONE)
        g.until { player.vy < 0f && player.y < 20f }
        assertFalse(g.player.onGround)
        assertFalse(session.canDrop(g))
        assertFalse(session.drop(g), "no flag in mid-fall")
        assertFalse(session.flagged)
        // So the death goes back to the start, not into the fall again.
        var cur = g
        var n = 0
        while (cur === g) {
            cur = session.step(cur, Input.NONE)
            check(n++ < 600)
        }
        assertEquals(Phase.READY, cur.phase)
        assertEquals(1, session.deaths)
        // A jump's arc is refused too, even a safe one; the ground is fine.
        val h = Game.custom(Level.fromRows(".".repeat(120), "#".repeat(120), "#".repeat(120)), practice = true)
        val s2 = Practice(h)
        h.started()
        h.run(5)
        h.step(Input.JUMP)
        h.step(Input.JUMP)
        assertFalse(h.player.onGround)
        assertFalse(s2.drop(h))
        h.until { player.onGround }
        assertTrue(s2.drop(h))
    }

    @Test
    fun `back to start forgets the flag and deaths count every death but not RETRY taps`() {
        val g = Game.practice("0-2", start = 1)
        val session = Practice(g)
        val start = g.fingerprint()
        autopilot(g, 200)
        flagOnGround(g, session)
        assertTrue(session.flagged)
        assertNotEquals(start, session.retry().fingerprint())
        session.backToStart()
        assertFalse(session.flagged)
        assertEquals(start, session.retry().fingerprint(), "back at the chosen checkpoint, waiting")
        assertEquals(0, session.deaths)
        // Three deaths (never jumping), each straight back to the start.
        var cur = session.retry()
        cur.step(Input.JUMP)
        var n = 0
        while (session.deaths < 3) {
            val before = cur
            cur = session.step(cur, Input.NONE)
            if (cur !== before) cur.step(Input.JUMP)
            check(n++ < 60 * 60) { "never died 3 times" }
        }
        assertEquals(3, session.deaths)
        assertEquals(6, session.retries)
    }

    // ------------------------------------------------------------------ World 4, the desert

    /**
     * Plays the stages [ids] with the autopilot until [cond] holds with the bird on the ground, drops a
     * flag there, plays on, and checks a retry replays the same inputs to the same game. Returns
     * the stage it was found on.
     */
    private fun stageFlag(what: String, ids: List<String>, cond: (Game) -> Boolean): String {
        for (id in ids) {
            val g = Game.practice(id)
            val session = Practice(g)
            val bot = Autopilot()
            var n = 0
            while (g.phase != Phase.FINISHED && n++ < 60 * 60 * 4 && !(cond(g) && session.canDrop(g))) g.step(bot.decide(g))
            if (!(cond(g) && session.canDrop(g))) continue
            assertTrue(session.drop(g))
            val inputs = autopilot(g, 600)
            val end = g.fingerprint()
            val retry = session.retry()
            assertTrue(cond(retry), "$id: the retry has the $what again")
            prints(retry, inputs)
            assertEquals(end, retry.fingerprint(), "$id: from a flag with the $what, same inputs, same game")
            return id
        }
        error("no stage of $ids reached $what with the bird on the ground")
    }

    private val desert = Content.default.stages.map { it.id }.filter { it.startsWith("4-") }

    @Test
    fun `desert flags bring quicksand rolling tumbleweeds and the vulture back exactly`() {
        assertEquals(listOf("4-1", "4-2", "4-3", "4-4", "4-5"), desert)
        stageFlag("quicksand sink", desert) { it.player.sink > 0 }
        stageFlag("rolling tumbleweeds", desert) { "rolls=" in it.fingerprint() }
        stageFlag("vulture fight", listOf("4-5")) { it.bossId >= 0 && it.bossHp > 0 }
    }

    @Test
    fun `every desert stage can start at each checkpoint and a death there comes back there`() {
        for (id in desert) {
            val points = Game.startPoints(Content.default.levelFor(Content.default.stage(id)))
            for (k in 0 until points) {
                val g = Game.practice(id, start = k)
                val session = Practice(g)
                val start = g.fingerprint()
                var cur = g
                cur.step(Input.JUMP)
                var n = 0
                while (session.deaths == 0) {
                    cur = session.step(cur, Input.NONE)
                    check(n++ < 60 * 60) { "$id from $k: never died" }
                }
                assertEquals(start, cur.fingerprint(), "$id from $k")
            }
        }
    }

    // ------------------------------------------------------------------ World 5, the volcano

    private val volcano = Content.default.stages.map { it.id }.filter { it.startsWith("5-") }

    @Test
    fun `volcano flags bring rising lava crumbling basalt burning fireballs and the phoenix back exactly`() {
        assertEquals(listOf("5-1", "5-2", "5-3", "5-4", "5-5"), volcano)
        // Rising lava (the flood) already up off the bottom, so its height has to come back too.
        stageFlag("rising lava", volcano) { it.floodTick >= 0 && it.floodTop > 10f }
        // A crumbling basalt slab under way (its start tick has to come back).
        stageFlag("crumbling basalt", volcano) { "crumble={}" !in it.fingerprint() }
        // The phoenix's fight, with a fireball burning on the ground ahead.
        stageFlag("phoenix fight with a burning fireball", listOf("5-5")) { g -> g.bossId >= 0 && g.bossHp > 0 && g.enemyShots.any { it.burning } }
        // And with one still arcing through the air.
        stageFlag("phoenix fireball in flight", listOf("5-5")) { g -> g.bossId >= 0 && g.enemyShots.any { it.kind == EntityKind.PHOENIX && it.falling } }
    }

    @Test
    fun `every volcano stage can start at each checkpoint and a death there comes back there`() {
        for (id in volcano) {
            val points = Game.startPoints(Content.default.levelFor(Content.default.stage(id)))
            assertEquals(3, points, id)
            for (k in 0 until points) {
                val g = Game.practice(id, start = k)
                val session = Practice(g)
                val start = g.fingerprint()
                var cur = g
                cur.step(Input.JUMP)
                var n = 0
                while (session.deaths == 0) {
                    cur = session.step(cur, Input.NONE)
                    check(n++ < 60 * 60) { "$id from $k: never died" }
                }
                assertEquals(start, cur.fingerprint(), "$id from $k")
            }
        }
    }

    // ------------------------------------------------------------------ World 6, the sky castle

    private val sky = Content.default.stages.map { it.id }.filter { it.startsWith("6-") }

    /** A bouncy cloud in [g]'s level within [tiles] tiles ahead of the bird. */
    private fun cloudAhead(g: Game, tiles: Int) = (1..tiles).any { d ->
        val c = Level.col(g.player.x) + d
        (0 until Config.VIEW_ROWS).any { r -> g.tileAt(c, r) == Tile.CLOUD }
    }

    /** Lightning within [tiles] tiles ahead of the bird, in [state]. */
    private fun lightningAhead(g: Game, tiles: Int, state: Motion.Lightning) =
        g.level.entitiesIn(g.player.x, g.player.x + tiles * Config.TILE).any { it.kind == EntityKind.LIGHTNING && Motion.lightningState(it, g.tick) == state }

    @Test
    fun `sky flags bring bounces lightning on its beat and the eagle's strikes back exactly`() {
        assertEquals(listOf("6-1", "6-2", "6-3", "6-4", "6-5"), sky)
        // A bouncy cloud just ahead: the retry bounces off it exactly as the run did.
        stageFlag("bouncy cloud ahead", sky) { cloudAhead(it, 2) }
        // Lightning glowing its warning just ahead, and lightning striking: its beat comes back with the clock.
        stageFlag("lightning warning", sky) { lightningAhead(it, 6, Motion.Lightning.WARN) }
        stageFlag("lightning strike", sky) { lightningAhead(it, 6, Motion.Lightning.STRIKE) }
        // The eagle's fight with its spots marked (and with one crackling): every strike comes back where it was.
        stageFlag("eagle's marked spots", listOf("6-5")) { g -> g.bossId >= 0 && g.enemyShots.any { it.strike && Motion.strikePhase(it) == Motion.Strike.WARN } }
        stageFlag("eagle's crackling spot", listOf("6-5")) { g -> g.bossId >= 0 && g.enemyShots.any { it.strike && Motion.strikePhase(it) == Motion.Strike.CHARGED } }
    }

    @Test
    fun `every sky stage can start at each checkpoint and a death there comes back there`() {
        for (id in sky) {
            val points = Game.startPoints(Content.default.levelFor(Content.default.stage(id)))
            assertEquals(3, points, id)
            for (k in 0 until points) {
                val g = Game.practice(id, start = k)
                val session = Practice(g)
                val start = g.fingerprint()
                var cur = g
                cur.step(Input.JUMP)
                var n = 0
                while (session.deaths == 0) {
                    cur = session.step(cur, Input.NONE)
                    check(n++ < 60 * 60) { "$id from $k: never died" }
                }
                assertEquals(start, cur.fingerprint(), "$id from $k")
            }
        }
    }

    // ------------------------------------------------------------------ World 7, the night city

    private val night = Content.default.stages.map { it.id }.filter { it.startsWith("7-") }

    @Test
    fun `night flags bring the dark a drifting sign a pigeon in the air and the bat with its rings back exactly`() {
        assertEquals(listOf("7-1", "7-2", "7-3", "7-4", "7-5"), night)
        // In a lamplit dark stretch, with a pigeon up in the air near by.
        stageFlag("lamplit dark with a pigeon aloft", night) { g ->
            g.level.darkAt(g.player.x) && g.level.entitiesIn(g.player.x, g.player.x + 10 * Config.TILE).any { it.kind == EntityKind.PIGEON && Motion.pigeonLift(it, g.tick) > 0f }
        }
        // Just after landing from a neon sign (a flag needs the ground, the sign keeps moving).
        stageFlag("neon sign drifting just behind", night) { g ->
            g.level.entitiesIn(g.player.x - 12 * Config.TILE, g.player.x).any { it.kind == EntityKind.NEON } && g.player.platform < 0
        }
        // The bat's fight with a ring in flight, in either dive's beat.
        stageFlag("bat fight with a ring in flight", listOf("7-5")) { g -> g.bossId >= 0 && g.bossHp > 0 && g.enemyShots.any { it.kind == EntityKind.BAT } }
        stageFlag("bat's second dive", listOf("7-5")) { g ->
            g.bossId >= 0 && Motion.swoopStart(Motion.BAT, (g.tick - g.bossStart) % Motion.BAT.period) == Motion.BAT.swoops[1]
        }
    }

    @Test
    fun `every night stage can start at each checkpoint and a death there comes back there`() {
        for (id in night) {
            val points = Game.startPoints(Content.default.levelFor(Content.default.stage(id)))
            assertEquals(3, points, id)
            for (k in 0 until points) {
                val g = Game.practice(id, start = k)
                val session = Practice(g)
                val start = g.fingerprint()
                var cur = g
                cur.step(Input.JUMP)
                var n = 0
                while (session.deaths == 0) {
                    cur = session.step(cur, Input.NONE)
                    check(n++ < 60 * 60) { "$id from $k: never died" }
                }
                assertEquals(start, cur.fingerprint(), "$id from $k")
            }
        }
    }

    // ------------------------------------------------------------------ World 8, the coral reef

    private val reef = Content.default.stages.map { it.id }.filter { it.startsWith("8-") }

    @Test
    fun `reef flags bring a swim a puffed pufferfish a pulsing jellyfish and the crab with its snaps and coral back exactly`() {
        assertEquals(listOf("8-1", "8-2", "8-3", "8-4", "8-5"), reef)
        // On the sea floor in the water (a flag needs the ground: the floor is ground), swimming.
        stageFlag("on the sea floor, swimming", reef) { g -> g.swimming }
        // In the water with a pufferfish puffed up, and a jellyfish pulsing, just ahead.
        stageFlag("a puffed pufferfish ahead", reef) { g ->
            g.swimming && g.level.entitiesIn(g.player.x, g.player.x + 10 * Config.TILE).any { it.kind == EntityKind.PUFFER && Motion.pufferState(it, g.tick) == Motion.Puffer.PUFFED }
        }
        stageFlag("a jellyfish pulsing ahead", reef) { g ->
            g.swimming && g.level.entitiesIn(g.player.x, g.player.x + 10 * Config.TILE).any { it.kind == EntityKind.JELLYFISH && Motion.jellyPulsing(it, g.tick) }
        }
        // The crab's fight with a snap in flight, and with a coral chunk lying on the sand.
        stageFlag("crab fight with a snap in flight", listOf("8-5")) { g -> g.bossId >= 0 && g.bossHp > 0 && g.enemyShots.any { it.kind == EntityKind.CRAB && it.size == Config.CLAW_SIZE } }
        stageFlag("crab fight with coral lying", listOf("8-5")) { g -> g.bossId >= 0 && g.enemyShots.any { it.kind == EntityKind.CRAB && !it.falling && it.vx == 0f } }
    }

    @Test
    fun `every reef stage can start at each checkpoint and a death there comes back there`() {
        for (id in reef) {
            val points = Game.startPoints(Content.default.levelFor(Content.default.stage(id)))
            assertEquals(3, points, id)
            for (k in 0 until points) {
                val g = Game.practice(id, start = k)
                val session = Practice(g)
                val start = g.fingerprint()
                var cur = g
                cur.step(Input.JUMP)
                var n = 0
                while (session.deaths == 0) {
                    cur = session.step(cur, Input.NONE)
                    check(n++ < 60 * 60) { "$id from $k: never died" }
                }
                assertEquals(start, cur.fingerprint(), "$id from $k")
            }
        }
    }

    // ------------------------------------------------------------------ World 9, the Moon

    private val moon = Content.default.stages.map { it.id }.filter { it.startsWith("9-") }

    @Test
    fun `Moon flags bring low gravity a falling meteor a rover and the UFO with its beam and probes back exactly`() {
        assertEquals(listOf("9-1", "9-2", "9-3", "9-4", "9-5"), moon)
        // Anywhere on the Moon: a flag keeps its low gravity (the level's, so a retry is under it too).
        stageFlag("low gravity", moon) { g -> g.moon && " moon" in g.fingerprint() }
        // A meteor falling (its shadow growing) just ahead, and a rover driving just ahead.
        stageFlag("a meteor falling ahead", moon) { g ->
            g.level.entitiesIn(g.player.x, g.player.x + 8 * Config.TILE).any { it.kind == EntityKind.METEOR && Motion.meteorState(it, g.tick) == Motion.Meteor.FALLING }
        }
        stageFlag("a rover ahead", moon) { g -> g.level.entitiesIn(g.player.x, g.player.x + 8 * Config.TILE).any { it.kind == EntityKind.ROVER && !g.isDefeated(it) } }
        // The UFO's fight with its beam beaming, and with a probe lying on the dust.
        stageFlag("UFO fight with the beam on", listOf("9-5")) { g -> g.bossId >= 0 && g.enemyShots.any { it.beam && Motion.beamPhase(it) == Motion.Beam.ON } }
        stageFlag("UFO fight with a probe lying", listOf("9-5")) { g -> g.bossId >= 0 && g.enemyShots.any { it.size == Config.PROBE_SIZE && !it.falling } }
    }

    @Test
    fun `every Moon stage can start at each checkpoint under low gravity and a death there comes back there`() {
        for (id in moon) {
            val points = Game.startPoints(Content.default.levelFor(Content.default.stage(id)))
            assertEquals(3, points, id)
            for (k in 0 until points) {
                val g = Game.practice(id, start = k)
                assertTrue(g.level.lowGravityAt(g.player.centerX), "$id from $k is on the Moon")
                val session = Practice(g)
                val start = g.fingerprint()
                var cur = g
                cur.step(Input.JUMP)
                var n = 0
                while (session.deaths == 0) {
                    cur = session.step(cur, Input.NONE)
                    check(n++ < 60 * 60) { "$id from $k: never died" }
                }
                assertEquals(start, cur.fingerprint(), "$id from $k")
            }
        }
    }
}
