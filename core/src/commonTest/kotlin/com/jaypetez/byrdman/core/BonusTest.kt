package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.playOut
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Secret bonus stages (batch 28): one per world, short, coin-rich, in the world's look, and finishable with every coin in reach. */
class BonusTest {
    private val content = Content.default

    /** How many runs [coinRoute] keeps at each tick. */
    private val BEAM = 24

    private fun world(id: String) = id.substringBefore('-').toInt()

    /** The world stages (1-1 to 7-5). */
    private val worldStages get() = content.stages.filter { world(it.id) >= 1 }

    private val worlds get() = worldStages.map { world(it.id) }.distinct().sorted()

    /** A bonus stage's own chunks (not the shared start, checkpoint and finish). */
    private fun own(s: StageDef) = s.chunks.filter { it !in setOf("start", "checkpoint", "finish") }

    @Test
    fun `every world has one bonus stage "1-B" to "10-B" and none is a stage of the stage list`() {
        assertEquals((1..10).toList(), worlds)
        assertEquals(worlds.map { "$it-B" }, content.bonus.map { it.id })
        for (w in worlds) assertEquals(Bonus.id(w), content.bonusFor(w)?.id)
        assertEquals(null, content.bonusFor(0), "Training has none")
        assertTrue(content.stages.none { Bonus.isBonus(it.id) }, "bonus stages stay out of the stage list (world unlocks, stars, feathers)")
        assertEquals(53, content.stages.size)
        // Found by id like any stage (the game and the app's looks use it).
        assertEquals("Petal Skyway", content.stage("1-B").name)
        assertTrue(content.bonus.all { it.name.isNotBlank() })
        assertTrue(Bonus.isBonus("7-B") && !Bonus.isBonus("7-5") && !Bonus.isBonus("B") && !Bonus.isBonus(null))
        assertEquals(3, Bonus.worldOf("3-B"))
        assertEquals(null, Bonus.worldOf("3-3"))
    }

    @Test
    fun `isBonus answers as the bonus id pattern did, without a regex (#58)`() {
        val pattern = Regex("""(\d+)-B""")
        val ids = listOf(
            "1-B", "10-B", "0-B", "007-B", "123456-B", "-B", "B", "1-b", "1-BB", "1B", "1--B", "a-B", "1a-B",
            " 1-B", "1-B ", "1-5", "endless", "", "x", "credits", "1-B-B", "9-", "1 -B",
        ) + content.stages.map { it.id } + content.bonus.map { it.id }
        for (id in ids) assertEquals(pattern.matches(id), Bonus.isBonus(id), "'$id'")
        assertEquals(false, Bonus.isBonus(null))
    }

    @Test
    fun `bonus stages are short start and finish like a stage with one checkpoint and no big coins or bosses`() {
        for (s in content.bonus) {
            assertEquals("start", s.chunks.first(), s.id)
            assertEquals("finish", s.chunks.last(), s.id)
            val level = content.levelFor(s)
            assertEquals(1, level.entities.count { it.kind == EntityKind.FINISH }, s.id)
            assertEquals(1, level.entities.count { it.kind == EntityKind.CHECKPOINT }, s.id)
            assertEquals(0, level.entities.count { it.kind == EntityKind.BIG_COIN }, "${s.id}: no stars to earn, so no big coins")
            assertTrue(level.entities.none { it.kind.boss }, s.id)
            val seconds = level.widthTiles * Config.TILE / Config.RUN_SPEED / Config.TICKS_PER_SECOND
            assertTrue(seconds in 20f..35f, "${s.id}: ${level.widthTiles} tiles = $seconds s")
        }
    }

    @Test
    fun `bonus stages are coin-rich at least twice as dense as any world stage`() {
        fun density(level: Level) = Bonus.coins(level) * 100f / level.widthTiles
        val densest = worldStages.maxOf { density(content.levelFor(it)) }
        for (s in content.bonus) {
            val level = content.levelFor(s)
            assertTrue(Bonus.coins(level) >= 100, "${s.id}: ${Bonus.coins(level)} coins")
            assertTrue(density(level) >= 2 * densest, "${s.id}: ${density(level)} coins per 100 tiles vs $densest")
        }
    }

    @Test
    fun `each bonus stage has its own layout on chunks no other stage or mode uses`() {
        val used = content.bonus.flatMap(::own)
        assertEquals(used.size, used.toSet().size, "no chunk in two bonus stages (or twice in one)")
        val elsewhere = content.stages.flatMap { it.chunks }.toSet()
        for (s in content.bonus) {
            assertTrue(own(s).size >= 3, "${s.id}: ${s.chunks}")
            for (name in own(s)) {
                assertTrue(name.startsWith("bonus_"), name)
                assertFalse(name in elsewhere, "$name is in a world stage")
                assertTrue("endless" !in content.chunk(name).tags, "$name is tagged endless")
            }
        }
        // Every bonus_ chunk is in a bonus stage (none left lying about).
        assertEquals(content.chunks.keys.filter { it.startsWith("bonus_") }.toSet(), used.toSet())
    }

    @Test
    fun `bonus chunks are never in Endless the daily or a remix`() {
        val bonusChunks = content.bonus.flatMap(::own).toSet()
        assertTrue(content.endlessPool.none { it.name in bonusChunks })
        assertTrue(content.remixPool.values.flatten().none { it.name in bonusChunks })
        for (day in 20261101..20261130) assertTrue(content.dailyChunks(Daily.seed(day)).none { it.name in bonusChunks }, "$day")
        for (seed in 0L until 40L) {
            val course = Remix.Course.of(seed, 10, worlds)
            assertTrue(content.remixChunks(course).none { it.name in bonusChunks }, "remix $seed")
        }
    }

    @Test
    fun `each bonus stage wears its world's look a backdrop and weather of the world but its own sky`() {
        for (s in content.bonus) {
            val stages = worldStages.filter { world(it.id) == world(s.id) }
            assertTrue(s.backdrop in stages.map { it.backdrop }, "${s.id}: backdrop ${s.backdrop} is not one of its world's")
            assertTrue(s.look.weather in stages.map { it.look.weather }, "${s.id}: weather ${s.look.weather} is not one of its world's")
            assertTrue(s.look !in stages.map { it.look }, "${s.id}: ${s.look} is a stage's look already")
            assertEquals(s.look, content.lookFor(s.id, 0L))
            assertEquals(s.backdrop, content.backdropFor(s.id, 0L))
        }
        // Ten different looks.
        assertEquals(10, content.bonus.map { it.look to it.backdrop }.toSet().size)
    }

    /** What a level holds of each world's gimmicks. */
    private fun gimmicks(level: Level): Set<String> {
        val tiles = (0 until level.widthTiles).flatMap { c -> (0 until Config.VIEW_ROWS).map { r -> level.tile(c, r) } }.toSet()
        val kinds = level.entities.map { it.kind }.toSet()
        return buildSet {
            if (Tile.WIND_FORWARD in tiles || Tile.WIND_BACK in tiles) add("wind")
            if (Tile.UPDRAFT in tiles) add("updraft")
            if (Tile.SPRING in tiles) add("spring")
            if (level.sections.any { it.kind == SectionKind.FLOOD }) add("flood")
            if (Tile.ICE in tiles) add("ice")
            if (Tile.QUICKSAND in tiles) add("quicksand")
            if (Tile.LAVA in tiles) add("lava")
            if (Tile.CRUMBLE in tiles) add("crumble")
            if (EntityKind.FIRE_SPOUT in kinds) add("spout")
            if (Tile.CLOUD in tiles) add("cloud")
            if (Tile.RAMPART in tiles) add("rampart")
            if (EntityKind.NEON in kinds) add("neon")
            if (Tile.CHIMNEY in tiles) add("chimney")
            if (level.dark) add("dark")
            // The coral reef's (batch 37).
            if (level.wet) add("water")
            if (Tile.CURRENT_FORWARD in tiles || Tile.CURRENT_BACK in tiles) add("current")
            if (EntityKind.AIR_BUBBLE in kinds) add("bubble")
            // The Moon's (batch 38).
            if (level.lowGravity) add("low gravity")
            if (EntityKind.FUEL in kinds) add("fuel")
            // The Clockwork Tower's (batch 39).
            if (Tile.CONVEYOR_FORWARD in tiles || Tile.CONVEYOR_BACK in tiles) add("conveyor")
            if (EntityKind.GEAR in kinds) add("gear")
            if (EntityKind.BELL in kinds) add("bell")
        }
    }

    @Test
    fun `each bonus stage has its world's gimmicks`() {
        val expected = mapOf(
            1 to setOf("wind", "updraft", "spring"),
            2 to setOf("flood"),
            3 to setOf("ice"),
            4 to setOf("quicksand", "wind"),
            5 to setOf("lava", "crumble", "spout"),
            6 to setOf("cloud", "rampart", "wind"),
            7 to setOf("neon", "chimney", "dark"),
            8 to setOf("water", "current", "bubble"),
            9 to setOf("low gravity", "fuel"),
            10 to setOf("conveyor", "gear", "bell"),
        )
        for (s in content.bonus) {
            val has = gimmicks(content.levelFor(s))
            val want = expected.getValue(world(s.id))
            assertTrue(has.containsAll(want), "${s.id}: has $has, wants $want")
        }
    }

    @Test
    fun `no ride feather or power-up slot in a bonus stage`() {
        for (s in content.bonus) {
            val level = content.levelFor(s, powerUps = true)
            assertTrue(level.rides.isEmpty(), "${s.id}: a ride")
            assertTrue((1..Feathers.TIERS).all { level.feathersOf(it).isEmpty() }, "${s.id}: feathers")
            assertTrue(level.entities.none { it.kind.powerUp && it.kind != EntityKind.SHIELD && it.kind != EntityKind.HEART }, "${s.id}: ${level.entities.filter { it.kind.powerUp }}")
            assertFalse(s.id in content.feathers, "${s.id} in feathers.txt")
            assertFalse(Feathers.hasFeathers(s.id))
        }
    }

    @Test
    fun `a bonus run has no power-ups Iron practice feathers target time or bird ability`() {
        val g = Game.stage("1-B", powerUps = PowerUps(on = true, magnet = 3, mega = 3, rocket = 3))
        assertTrue(g.bonus)
        assertFalse(g.powerUpsAllowed)
        assertEquals(PowerUps.NONE, g.powerUps)
        assertTrue(g.level.entities.none { it.kind == EntityKind.MEGA || it.kind == EntityKind.ROCKET || it.kind == EntityKind.MAGNET })
        // The level is exactly the one without power-ups asked for.
        assertEquals(Game.stage("1-B").fingerprint(), g.fingerprint())
        assertFailsWith<IllegalArgumentException> { Game.stage("1-B", iron = true) }
        assertFailsWith<IllegalArgumentException> { Game.practice("1-B") }
        assertFailsWith<IllegalArgumentException> { Game.stage("1-B", featherTier = 1) }
        // The standard bird only (batch 32's abilities would change what a coin best means).
        for (bird in Bird.entries) {
            val withBird = Game.stage("1-B", bird = bird)
            assertEquals(Bird.STANDARD, withBird.bird)
            assertEquals(Game.stage("1-B").fingerprint(), withBird.fingerprint())
        }
        assertEquals(Bird.HOPPER, Game.stage("1-1", bird = Bird.HOPPER).bird)
        assertFalse(Game.stage("1-1").bonus)
        assertFalse(Game.endless(1).bonus)
        for (s in content.bonus) {
            assertEquals(0, TargetTimes.ticksFor(s.id, powerUps = false))
            assertEquals(0, TargetTimes.ticksFor(s.id, powerUps = true))
        }
    }

    @JvmOnly
    @Test
    fun `the autopilot finishes every bonus stage without a death and its result earns no star past finishing`() {
        val failures = content.bonus.parMap { s ->
            val game = Game.stage(s.id)
            val rec = playOut(game)
            val r = game.result
            when {
                r == null -> "${s.id} not finished: ${game.phase}\n${AsciiRenderer.render(game)}\n${rec.replay().encode().take(300)}"
                r.deaths > 0 -> "${s.id}: ${r.deaths} deaths"
                r.heartsLost > 0 -> "${s.id}: ${r.heartsLost} hits"
                r.targetTicks != 0 || r.totalBigCoins != 0 || r.allBigCoins -> "${s.id}: $r"
                // A replay of it plays back exactly (ghosts are off for bonus stages, but replays must hold).
                Replay.decode(rec.replay().encode()).play().fingerprint() != game.fingerprint() -> "${s.id}: replay differs"
                else -> null
            }
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), failures.joinToString("\n\n"))
    }

    @Test
    fun `copy plays a bonus stage exactly as the original`() {
        val a = Game.stage("2-B")
        val bot = Autopilot()
        repeat(900) { a.step(bot.decide(a)) }
        val b = a.copy()
        assertTrue(b.bonus)
        val botA = Autopilot()
        val botB = Autopilot()
        repeat(600) {
            a.step(botA.decide(a))
            b.step(botB.decide(b))
        }
        assertEquals(a.fingerprint(), b.fingerprint())
    }

    /**
     * Every coin of [id] that some player can pick up without a hit: the autopilot's own run, and
     * from every few ticks of it, every action it knows (then running on) until the coin is taken
     * with no heart lost on the way. Returns the coins nothing reached.
     */
    private fun unreachable(id: String, from: Content = content): List<String> {
        val game = Game.stage(id, from)
        val coins = game.level.entities.filter { it.kind == EntityKind.COIN }
        val bot = Autopilot()
        val snaps = ArrayList<Game>()
        var t = 0
        while (game.phase != Phase.FINISHED && t < 60 * 120) {
            if (game.phase == Phase.RUNNING && t % 3 == 0) snaps += game.copy()
            game.step(bot.decide(game))
            t++
        }
        val got = coins.filter { game.isTaken(it) }.map { it.id }.toMutableSet()
        for (coin in coins) {
            if (coin.id in got) continue
            search@ for (snap in snaps) {
                if (snap.player.x !in coin.x - 9 * Config.TILE..coin.x + Config.TILE) continue
                // Its swimming moves in the water (batch 37), its running ones elsewhere.
                for (action in if (snap.swimming) Autopilot.SWIM_ACTIONS else Autopilot.ACTIONS) {
                    val g = snap.copy()
                    val hearts = g.heartsLost
                    val deaths = g.deaths
                    val inputs = action + List(150) { Input.NONE }
                    for (input in inputs) {
                        g.step(input)
                        if (g.heartsLost != hearts || g.deaths != deaths || g.phase != Phase.RUNNING) break
                        if (g.isTaken(coin)) {
                            coins.filter { g.isTaken(it) }.forEach { got += it.id }
                            break@search
                        }
                    }
                }
            }
        }
        return coins.filter { it.id !in got }.map { "$id: coin at column ${Level.col(it.x)}, row ${Level.row(it.y)}" }
    }

    @JvmOnly
    @Test
    fun `every coin in every bonus stage can be reached`() {
        val missing = content.bonus.parMap { unreachable(it.id) }.toList().flatten()
        assertTrue(missing.isEmpty(), missing.joinToString("\n"))
    }

    @Test
    fun `the reach check catches a coin out of reach`() {
        // One coin high over flat ground (no jump gets there), one on the ground.
        val rows = listOf("....o.....") + List(10) { ".........." } + listOf(".......o..", "##########", "##########")
        val chunks = Content.resource("levels/chunks.txt") +
            "\n=== test_high d=0\n" + rows.joinToString("\n") + "\n"
        val c = Content.parse(chunks, "", "", "=== 1-B Test\nstart test_high finish\n")
        val missing = unreachable("1-B", c)
        assertEquals(1, missing.size, "$missing")
        assertTrue("row 13" in missing.single(), missing.single())
    }

    /**
     * A scripted route through [id] that goes for every coin: a beam search over the moves the
     * autopilot knows (each jump, double jump and slide, or a short wait), tick by tick, keeping the
     * [BEAM] runs with the most coins at each tick and dropping any run that loses a heart. Returns
     * the inputs of the best run that finishes (null if none does).
     */
    private fun coinRoute(id: String, from: Content = content): List<Input>? {
        class Node(val g: Game, val t: Int, val parent: Node?, val seg: List<Input>)
        val segs = listOf(List(3) { Input.NONE }) + Autopilot.ACTIONS.filter { a -> a.none { it.throwSeed } }
        // Swimming (batch 37): its strokes and dives in the water.
        val swimSegs = listOf(List(3) { Input.NONE }) + Autopilot.SWIM_ACTIONS
        val start = Game.stage(id, from)
        val intro = ArrayList<Input>()
        while (start.phase != Phase.RUNNING && intro.size < 600) Input(jumpHeld = !start.lastHeld).also { intro += it; start.step(it) }
        val buckets = hashMapOf<Int, MutableList<Node>>(0 to mutableListOf(Node(start, 0, null, emptyList())))
        var done: Node? = null
        while (buckets.isNotEmpty()) {
            val t = buckets.keys.min()
            val seen = HashSet<List<Number>>()
            val beam = buckets.remove(t)!!.sortedByDescending { it.g.coinsCollected }.filter { n ->
                val p = n.g.player
                seen.add(listOf((p.x * 4).toInt(), (p.y * 4).toInt(), (p.vy * 4).toInt(), if (p.onGround) 1 else 0, n.g.coinsCollected))
            }.take(BEAM)
            for (n in beam) for (s in if (n.g.swimming) swimSegs else segs) {
                if (n.g.lastHeld && s.first().jumpHeld) continue
                val g = n.g.copy()
                for (i in s) if (g.phase == Phase.RUNNING) g.step(i)
                if (g.heartsLost > 0 || g.deaths > 0 || g.phase == Phase.GAME_OVER || g.phase == Phase.RESPAWNING) continue
                val next = Node(g, n.t + s.size, n, s)
                if (g.phase == Phase.FINISHED) {
                    if (done == null || g.coinsCollected > done.g.coinsCollected) done = next
                } else if (next.t < 60 * 90) buckets.getOrPut(next.t) { mutableListOf() } += next
            }
        }
        val end = done ?: return null
        val route = ArrayList<List<Input>>()
        var n: Node? = end
        while (n != null) { route += n.seg; n = n.parent }
        return intro + route.reversed().flatten()
    }

    /** Plays [route] on a fresh [id]: the coins it took, and its result (null if it never finished). */
    private fun coinRun(id: String, from: Content = content): Pair<Int, StageResult?> {
        val route = coinRoute(id, from) ?: return 0 to null
        val g = Game.stage(id, from)
        for (i in route) if (g.phase != Phase.FINISHED) g.step(i)
        repeat(600) { if (g.phase != Phase.FINISHED) g.step(Input.NONE) }
        return g.coinsCollected to g.result
    }

    @JvmOnly
    @Test
    fun `every coin of every bonus stage can be taken in one run so "Every coin!" can be earned`() {
        val bad = content.bonus.parMap { s ->
            val (coins, r) = coinRun(s.id)
            val total = Bonus.coins(content.levelFor(s))
            if (r == null || r.deaths > 0 || coins < total) "${s.id}: $coins of $total in one run (${r ?: "not finished"})" else null
        }.toList().filterNotNull()
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
    }

    @Test
    fun `the one-run check catches coins no single run can take`() {
        // Coins on a bough and on the floor right under it: a run is on one or the other.
        val rows = listOf(
            "....................",
            "....oooooooooo......",
            "....==========......",
            "....................",
            "....................",
            "....oooooooooo......",
            "####################",
            "####################",
        )
        val chunks = Content.resource("levels/chunks.txt") +
            "\n=== test_layers d=0\n" + rows.joinToString("\n") + "\n"
        val c = Content.parse(chunks, "", "", "=== 1-B Test\nstart test_layers finish\n")
        val (coins, r) = coinRun("1-B", c)
        assertTrue(r != null && coins < 20, "$coins of 20")
    }

    @Test
    fun `the autopilot alone picks up most of each bonus stage's coins`() {
        for (s in content.bonus) {
            val game = Game.stage(s.id)
            playOut(game)
            val total = Bonus.coins(game.level)
            assertTrue(game.coinsCollected * 10 >= total * 6, "${s.id}: ${game.coinsCollected} of $total")
        }
    }

    @Test
    fun `bonus ids belong in bonus text and only bonus ids`() {
        val chunks = "=== start\n..\n##\n"
        assertFailsWith<IllegalArgumentException> { Content.parse(chunks, "=== 1-B A\nstart\n") }
        assertFailsWith<IllegalArgumentException> { Content.parse(chunks, "=== 1-1 A\nstart\n", "", "=== 1-2 B\nstart\n") }
        assertFailsWith<IllegalArgumentException> { Content.parse(chunks, "", "", "=== 1-B B\nnope\n") }
        val c = Content.parse(chunks, "=== 1-1 A\nstart\n", "", "=== 1-B B\nlook: night fog\nstart start\n")
        assertEquals(listOf("1-1"), c.stages.map { it.id })
        assertEquals(listOf("1-B"), c.bonus.map { it.id })
        assertEquals(StageLook(TimeOfDay.NIGHT, Weather.FOG), c.lookFor("1-B", 0))
        assertNotEquals(c.stage("1-1"), c.stage("1-B"))
    }
}
