package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.playOut
import com.jaypetez.byrdman.core.TestLevels.started
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The level text: it parses, every chunk can be cleared, every stage can be finished. */
class ContentTest {
    private val content = Content.default

    /** How far past a step up its jump can come down, in columns (a held jump carries about 6 tiles). */
    private val STEP_UP_LANDING = 6

    @Test
    fun `content loads with the chunks every mode needs`() {
        assertTrue(content.chunks.size >= 20, "${content.chunks.size} chunks")
        for (name in listOf("start", "finish", "checkpoint")) content.chunk(name)
        assertTrue(content.endlessPool.isNotEmpty())
        assertTrue(content.endlessPool.none { it.name in setOf("start", "finish", "checkpoint") })
        assertTrue(content.stages.isNotEmpty())
    }

    @Test
    fun `every stage starts on ground and has one finish flag`() {
        for (s in content.stages) {
            assertEquals("start", s.chunks.first(), s.id)
            assertEquals("finish", s.chunks.last(), s.id)
            val level = content.levelFor(s)
            assertEquals(1, level.entities.count { it.kind == EntityKind.FINISH }, s.id)
            assertTrue(level.standingY(2) >= 36f)
        }
    }

    @Test
    fun `every chunk can be cleared by itself without a hit`() {
        val start = content.chunk("start")
        val finish = content.chunk("finish")
        val failures = content.chunks.values.filter { it.name !in setOf("start", "finish") }.mapNotNull { chunk ->
            // In its own gravity: a Moon chunk keeps its low gravity (batch 38), as a remix lays it.
            val game = Game.custom(content.stitched(listOf(start, chunk, finish)))
            val rec = playOut(game, limit = 60 * 60)
            val r = game.result
            when {
                r == null -> "${chunk.name}: not finished (${game.phase})\n${AsciiRenderer.render(game)}\n${rec.replay().encode()}"
                !r.flawless -> "${chunk.name}: took ${r.heartsLost} hits, ${r.deaths} deaths"
                else -> null
            }
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n\n"))
    }

    @Test
    fun `every pair of Endless chunks can be cleared at every Endless speed`() {
        val start = content.chunk("start")
        val finish = content.chunk("finish")
        val speeds = listOf(Config.RUN_SPEED, (Config.RUN_SPEED + Config.ENDLESS_MAX_SPEED) / 2, Config.ENDLESS_MAX_SPEED)
        val pairs = content.endlessPool.flatMap { a -> content.endlessPool.map { b -> a to b } }
        val failures = speeds.flatMap { speed -> pairs.map { speed to it } }.parallelStream().map { (speed, pair) ->
            val (a, b) = pair
            val game = Game.custom(Level.of(listOf(start, a, b, finish)), speed = speed)
            playOut(game, limit = 60 * 60)
            val r = game.result
            if (r != null && r.flawless) null else "${a.name} -> ${b.name} at $speed: ${r ?: game.phase}"
        }.toList().filterNotNull()
        assertTrue(pairs.size > 300, "${pairs.size} pairs")
        assertTrue(failures.isEmpty(), "${failures.size} of ${pairs.size} pairs failed:\n" + failures.joinToString("\n"))
    }

    @Test
    fun `after a speed strip, every pair of Endless chunks can still be cleared at top speed`() {
        // A boost lasts BOOST_TICKS, long enough to carry through the next two chunks.
        val start = content.chunk("start")
        val boost = content.chunk("boost_gap")
        val finish = content.chunk("finish")
        val pairs = content.endlessPool.flatMap { a -> content.endlessPool.map { b -> a to b } }
        val failures = pairs.parallelStream().map { (a, b) ->
            val game = Game.custom(Level.of(listOf(start, boost, a, b, finish)), speed = Config.ENDLESS_MAX_SPEED)
            playOut(game, limit = 60 * 60)
            val r = game.result
            if (r != null && r.flawless) null else "boost_gap -> ${a.name} -> ${b.name}: ${r ?: game.phase}"
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), "${failures.size} of ${pairs.size} failed:\n" + failures.joinToString("\n"))
    }

    @Test
    fun `every stage can be finished without dying`() {
        for (s in content.stages) {
            val game = Game.stage(s.id)
            playOut(game)
            val r = game.result
            assertTrue(r != null, "${s.id} not finished: ${game.phase}\n${AsciiRenderer.render(game)}")
            assertEquals(0, r.deaths, s.id)
        }
    }

    /**
     * The world stages: 1-1 to 1-5 (Meadow), 2-1 to 2-5 (Forest), 3-1 to 3-5 (Snowy Peaks), 4-1 to 4-5
     * (Desert canyon), 5-1 to 5-5 (Volcano), 6-1 to 6-5 (Sky castle), 7-1 to 7-5 (Night city), 8-1 to 8-5 (Coral reef), 9-1 to 9-5 (Moon)
     * and 10-1 to 10-5 (Clockwork Tower).
     */
    private val worldStages get() = content.stages.filter { it.id.matches(Regex("(10|[1-9])-[1-5]")) }

    /** The world number of stage [id] ("10-3" is World 10, not World 1). */
    private fun worldOf(id: String) = id.substringBefore('-').toInt()

    @Test
    fun `every world is four stages and a boss`() {
        // Ten worlds, each in order: the Meadow to the Clockwork Tower.
        val worlds = worldStages.map { it.id.substringBefore('-').toInt() }.distinct()
        assertEquals((1..10).toList(), worlds)
        assertEquals(worlds.flatMap { w -> (1..5).map { "$w-$it" } }, worldStages.map { it.id })
        for (s in worldStages) {
            val level = content.levelFor(s)
            val bosses = level.entities.filter { it.kind.boss }.map { it.kind }
            val gates = (0 until level.widthTiles).count { c -> (0 until Config.VIEW_ROWS).any { level.tile(c, it) == Tile.GATE } }
            when (s.id) {
                "1-5" -> assertEquals(listOf(EntityKind.CROW), bosses)
                "2-5" -> assertEquals(listOf(EntityKind.OWL), bosses)
                "3-5" -> assertEquals(listOf(EntityKind.HAWK), bosses)
                "4-5" -> assertEquals(listOf(EntityKind.VULTURE), bosses)
                "5-5" -> assertEquals(listOf(EntityKind.PHOENIX), bosses)
                "6-5" -> assertEquals(listOf(EntityKind.STORM_EAGLE), bosses)
                "7-5" -> assertEquals(listOf(EntityKind.BAT), bosses)
                "8-5" -> assertEquals(listOf(EntityKind.CRAB), bosses)
                "9-5" -> assertEquals(listOf(EntityKind.UFO), bosses)
                "10-5" -> assertEquals(listOf(EntityKind.CROW_KING), bosses)
                else -> assertEquals(emptyList(), bosses, s.id)
            }
            assertEquals(bosses.size, gates, "${s.id}: one gate per boss")
        }
        // Forest is busier than Meadow.
        fun enemies(world: Char) = worldStages.filter { worldOf(it.id) == world - '0' }.sumOf { s -> content.levelFor(s).entities.count { it.kind.enemy } }
        assertTrue(enemies('2') > enemies('1') * 3 / 2, "forest ${enemies('2')} vs meadow ${enemies('1')}")
    }

    @Test
    fun `Snowy Peaks is denser than the Forest, stage by stage, and varied`() {
        // Per 100 tiles of each regular stage, so a longer world or one chunk repeated can't pass:
        // the Snowy Peaks average beats the Forest's, no Snowy Peaks stage is thinner than the
        // Forest's average, and each mixes several kinds of enemy and of moving hazard.
        val moving = setOf(EntityKind.MOVER_H, EntityKind.MOVER_V, EntityKind.SAW, EntityKind.SAW_MOVING, EntityKind.CRUSHER, EntityKind.MACE, EntityKind.ROCK)
        fun regular(world: Char) = worldStages.filter { worldOf(it.id) == world - '0' && !it.id.endsWith("-5") }.map { it.id to content.levelFor(it) }
        fun density(level: Level, pick: (EntityKind) -> Boolean) = level.entities.count { pick(it.kind) } * 100f / level.widthTiles
        for ((name, pick) in listOf<Pair<String, (EntityKind) -> Boolean>>("enemies" to { it.enemy }, "moving hazards" to { it in moving })) {
            val forest = regular('2').map { density(it.second, pick) }.average()
            val snow = regular('3').map { (id, l) -> id to density(l, pick) }
            assertTrue(snow.map { it.second }.average() > forest * 1.1, "$name per 100 tiles: snow $snow vs forest average $forest")
            for ((id, d) in snow) assertTrue(d >= forest * 0.9, "$id has $d $name per 100 tiles, forest averages $forest")
        }
        for ((id, level) in regular('3')) {
            val kinds = level.entities.map { it.kind }.toSet()
            assertTrue(kinds.count { it.enemy } >= 3, "$id enemy kinds: ${kinds.filter { it.enemy }}")
            assertTrue(kinds.count { it in moving } >= 2, "$id moving hazard kinds: ${kinds.filter { it in moving }}")
        }
        val snowHazards = regular('3').flatMap { (_, l) -> l.entities.map { it.kind } }.filter { it in moving }.toSet()
        assertTrue(snowHazards.size >= 4, "Snowy Peaks moving hazard kinds: $snowHazards")
    }

    @Test
    fun `no gap in a boss arena is reached while its boss swoops`() {
        // The fight starts when the player's centre is BOSS_LEAD short of the boss's spot and the
        // run speed never changes, so the beat at which each gap is reached is fixed. A slide (the
        // swoop's dodge) over a gap drops you in, so every gap, from the player's front edge
        // reaching it to the back edge leaving it, must be clear of the swoop with a margin.
        val arenas = worldStages.filter { it.id.endsWith("-5") }.map { s -> s.chunks.map(content::chunk).single { c -> c.entities.any { it.kind.boss } } }
        assertEquals(listOf("crow_arena", "owl_arena", "hawk_arena", "vulture_arena", "phoenix_arena", "eagle_arena", "bat_arena", "crab_arena", "ufo_arena", "king_arena"), arenas.map { it.name })
        assertEquals(emptyList(), arenas.flatMap(::arenaProblems))
        assertEquals(3, gapsIn(content.chunk("vulture_arena")).size, "the vulture's arena has its gaps")
        assertEquals(3, gapsIn(content.chunk("phoenix_arena")).size, "the phoenix's arena has its lava pools")
        assertTrue(landings(content.chunk("phoenix_arena")).count { it.what == "fireball" } >= 20, "the phoenix's fireballs are checked")
        assertEquals(3, gapsIn(content.chunk("eagle_arena")).size, "the eagle's arena has its cloud gaps")
        assertTrue(landings(content.chunk("eagle_arena")).count { it.what == "strike" } >= 20, "the eagle's strikes are checked")
        assertEquals(3, gapsIn(content.chunk("bat_arena")).size, "the bat's arena has its rooftop gaps")
        assertTrue(ringPasses(content.chunk("bat_arena")).size >= 15, "the bat's rings are checked")
        assertEquals(3, gapsIn(content.chunk("crab_arena")).size, "the crab's tide pool has its pools")
        assertTrue(ringPasses(content.chunk("crab_arena")).size >= 15, "the crab's snaps and bubbles are checked")
        assertTrue(landings(content.chunk("crab_arena")).count { it.what == "coral" } >= 6, "the crab's coral chunks are checked")
    }

    /**
     * Where a shot the boss flies at the runner along the ground or at head height, fired at [beat]
     * of [lap], passes him: fight ticks [from] to [to]. The bat's sonic rings, and the crab's claw
     * snaps and bubbles (batch 37): [what] it is.
     */
    private class RingPass(val beat: Int, val lap: Int, val from: Int, val to: Int, val what: String = "ring")

    /**
     * Every sonic ring of [arena]'s boss (the bat's), lap by lap, flown tick by tick as the game moves
     * it ([Motion.bossBox] for where it is screeched from), against the runner keeping the run speed:
     * the fight ticks its box overlaps the runner's along the run.
     */
    /**
     * Where the runner's centre is at each tick of [arena]'s fight, running at the stage speed. A
     * boss with a tractor beam (the UFO, batch 38) drags him back while he is in it, so for it his
     * run is played out tick by tick (the beam's drag as the game's drift, fading on the ground after
     * it); for every other boss it is exactly the straight line it always was.
     */
    private class Runner(val start: Float, private val xs: FloatArray?) {
        fun x(k: Int): Float = if (xs == null || k < 0) start + Config.RUN_SPEED * k
            else if (k < xs.size) xs[k] else xs.last() + Config.RUN_SPEED * (k - xs.size + 1)

        /** The (fractional) fight tick his centre reaches [cx]. */
        fun tickAt(cx: Float): Float {
            if (xs == null) return (cx - start) / Config.RUN_SPEED
            var k = 0
            while (x(k + 1) < cx) k++
            val a = x(k)
            val b = x(k + 1)
            return k + if (b > a) ((cx - a) / (b - a)).coerceIn(0f, 1f) else 0f
        }
    }

    /** The tractor beams of [arena]'s boss: (left edge, right edge, first tick it beams, last tick). */
    private class BeamSpan(val from: Float, val to: Float, val on: Int, val off: Int, val beat: Int, val lap: Int)

    /**
     * A boss's beat for the checks: phase [phase] of its fight (a fight in phases, the Crow King's,
     * is checked phase by phase, each as if it held the whole arena: [arenaProblems]).
     */
    private fun beatOf(arena: Chunk, phase: Int): Motion.BossPattern = Motion.phaseOf(Motion.pattern(arena.entities.single { it.kind.boss }.kind), phase)

    private fun runner(arena: Chunk, phase: Int = 0): Pair<Runner, List<BeamSpan>> {
        val t = Config.TILE
        val boss = arena.entities.single { it.kind.boss }
        val p = beatOf(arena, phase)
        val start = boss.col * t + t / 2 - Config.BOSS_LEAD
        val beamBeats = p.shots.filterValues { Motion.BossShot.BEAM in it }.keys.sorted()
        if (beamBeats.isEmpty()) return Runner(start, null) to emptyList()
        val n = (arena.width * t / (Config.RUN_SPEED - Config.BEAM_PULL)).toInt() + 1
        val xs = FloatArray(n)
        val beams = ArrayList<BeamSpan>()
        var drift = 0f
        xs[0] = start
        for (k in 1 until n) {
            // A beam is marked as the fight tick it is fired ends; it beams BEAM_TELL_TICKS later.
            val beat = (k - 1) % p.period
            if (beat in beamBeats) {
                val from = Motion.beamX(xs[k - 1])
                beams += BeamSpan(from, from + Config.BEAM_W, k - 1 + Config.BEAM_TELL_TICKS, k - 1 + Config.BEAM_TELL_TICKS + Config.BEAM_ON_TICKS - 1, beat, (k - 1) / p.period)
            }
            val left = xs[k - 1] - Config.PLAYER_W / 2
            val inBeam = beams.any { b -> k in b.on..b.off && left < b.to && left + Config.PLAYER_W > b.from }
            drift = if (inBeam) maxOf(drift - Config.BEAM_ACCEL, -Config.BEAM_PULL) else minOf(drift + Config.GROUND_GRIP, 0f)
            xs[k] = xs[k - 1] + Config.RUN_SPEED + drift
        }
        return Runner(start, xs) to beams
    }

    private fun ringPasses(arena: Chunk, phase: Int = 0): List<RingPass> {
        val t = Config.TILE
        val boss = arena.entities.single { it.kind.boss }
        val e = Entity(0, boss.kind, boss.col * t, boss.row * t)
        val p = beatOf(arena, phase)
        val run = runner(arena, phase).first
        // A fight in phases (the Crow King) has every shot flown: his ground shot and gust too, and his gears.
        val phased = Motion.pattern(boss.kind).phases.isNotEmpty()
        val laps = (arena.width * t / Config.RUN_SPEED / p.period).toInt() + 1
        val out = ArrayList<RingPass>()
        for (lap in 0..laps) for ((beat, shots) in p.shots) for (s in shots) {
            val ring = s == Motion.BossShot.RING || s == Motion.BossShot.RING_LOW
            val crab = Motion.isClaw(s) || s == Motion.BossShot.BUBBLE
            // The UFO's ray (batch 38), slow, at head height.
            val ray = s == Motion.BossShot.RAY
            // The Crow King's (batch 39): his gear-saws along the ground, his spinning gears at head height, and the old
            // foes' ground shot and gust at the boss shots' speed.
            val gear = Motion.isGear(s)
            val plain = phased && (s == Motion.BossShot.LOW || s == Motion.BossShot.HIGH)
            if (!ring && !crab && !ray && !gear && !plain) continue
            val size = when {
                ring -> Config.RING_SIZE
                ray -> Config.RAY_SIZE
                s == Motion.BossShot.GEAR_SAW -> Config.GEAR_SAW_SIZE
                s == Motion.BossShot.GEAR_SPIN -> Config.GEAR_SPIN_SIZE
                s == Motion.BossShot.HIGH -> Config.CANNONBALL_SIZE
                s == Motion.BossShot.LOW -> Config.ACORN_SIZE
                else -> Motion.crabShotSize(s)
            }
            val speed = when {
                ring -> Config.RING_SPEED
                ray -> Config.RAY_SPEED
                s == Motion.BossShot.GEAR_SAW -> Config.GEAR_SAW_SPEED
                s == Motion.BossShot.GEAR_SPIN -> Config.GEAR_SPIN_SPEED
                plain -> Config.BOSS_SHOT_SPEED
                else -> Motion.crabShotSpeed(s)
            }
            val fired = lap * p.period + beat
            var x = Motion.bossBox(e, fired, run.x(fired), phase).x - size
            var from = -1
            var to = -1
            for (k in fired + 1..fired + 200) {
                x -= speed
                val px = run.x(k) - Config.PLAYER_W / 2
                val overlaps = x < px + Config.PLAYER_W && x + size > px
                if (overlaps && from < 0) from = k
                if (overlaps) to = k
                if (from >= 0 && !overlaps) break
            }
            check(from >= 0) { "a ring at beat $beat never reached the runner" }
            out += RingPass(beat, lap, from, to, if (ring) "ring" else s.name.lowercase().replace('_', '-'))
        }
        return out
    }

    /** Where something a boss drops or throws lands, at [beat] of [lap], from x [from] to [to]. */
    private class Landing(val what: String, val beat: Int, val lap: Int, val from: Float, val to: Float)

    /**
     * Everything [arena]'s boss leaves lying on the ground, lap by lap: the vulture's bones (under
     * it, BOSS_LEAD ahead of the player's centre at its beat), the phoenix's fireballs (thrown
     * from under it, arcing on to land; [Motion.fireLandX] flies them exactly as the game does) and
     * the storm eagle's strikes (marked [Motion.strikeLead] ahead of the player's centre, crackling
     * there after their bolt).
     */
    private fun landings(arena: Chunk, phase: Int = 0): List<Landing> {
        val t = Config.TILE
        val boss = arena.entities.single { it.kind.boss }
        val e = Entity(0, boss.kind, boss.col * t, boss.row * t)
        val p = beatOf(arena, phase)
        val (run, beams) = runner(arena, phase)
        val laps = (arena.width * t / Config.RUN_SPEED / p.period).toInt() + 1
        val out = ArrayList<Landing>()
        // The UFO's tractor beams (batch 38): no gap where the drag could shorten a jump (checked with a wider margin in [arenaProblems]).
        for (b in beams) out += Landing("beam", b.beat, b.lap, b.from, b.to)
        for (lap in 0..laps) for ((beat, shots) in p.shots) for (s in shots) {
            val fightTick = lap * p.period + beat
            val px = run.x(fightTick)
            when (s) {
                Motion.BossShot.DROP -> (px + Config.BOSS_LEAD).let { x -> out += Landing("bone", beat, lap, x - Config.BONE_SIZE / 2, x + Config.BONE_SIZE / 2) }
                Motion.BossShot.ARC, Motion.BossShot.ARC_FAR -> {
                    val box = Motion.bossBox(e, fightTick, px, phase)
                    val x = Motion.fireLandX(s, Motion.fireStartX(box), Motion.fireStartY(box))
                    out += Landing("fireball", beat, lap, x, x + Config.FIRE_SIZE)
                }
                Motion.BossShot.STRIKE_NEAR, Motion.BossShot.STRIKE_MID, Motion.BossShot.STRIKE_FAR ->
                    Motion.strikeX(s, px).let { x -> out += Landing("strike", beat, lap, x, x + Config.STRIKE_W) }
                // The crab's coral chunks (batch 37), tossed from over its shell and flown as the game flies them.
                Motion.BossShot.CORAL -> {
                    val box = Motion.bossBox(e, fightTick, px, phase)
                    val x = Motion.coralLandX(Motion.coralStartX(box), Motion.coralStartY(box))
                    out += Landing("coral", beat, lap, x, x + Config.CORAL_SIZE)
                }
                // The UFO's probes (batch 38) sink straight down from its hatch and lie there.
                Motion.BossShot.PROBE -> {
                    val x = Motion.probeStartX(Motion.bossBox(e, fightTick, px, phase))
                    out += Landing("probe", beat, lap, x, x + Config.PROBE_SIZE)
                }
                else -> Unit
            }
        }
        return out
    }

    /**
     * Every gap in [arena] crossed while its boss swoops (any of its swoops) or a sonic ring passes
     * (with a 10-tick margin), every pickup reached as a ring passes, and, for a boss
     * that leaves things on the ground (the vulture's bones, the phoenix's burning fireballs),
     * every one landing within two tiles of a gap: they lie there to be hopped, and near a gap the
     * hop over one would have to be a jump over the gap too.
     */
    private fun arenaProblems(arena: Chunk): List<String> {
        // A fight in phases (the Crow King, batch 39): each phase can start at any point of the arena (it
        // follows the hits), so every phase's shots and swoops are flown over the whole of it.
        val phases = Motion.pattern(arena.entities.single { it.kind.boss }.kind).phases
        return if (phases.isEmpty()) arenaProblems(arena, 0) else phases.indices.flatMap { k -> arenaProblems(arena, k).map { "phase ${k + 1}: $it" } }
    }

    private fun arenaProblems(arena: Chunk, phase: Int): List<String> {
        val margin = 10f
        val t = Config.TILE
        val half = Config.PLAYER_W / 2
        val p = beatOf(arena, phase)
        val run = runner(arena, phase).first
        val landings = landings(arena, phase)
        val rings = ringPasses(arena, phase)
        val out = ArrayList<String>()
        // A boss that strikes spots ahead sets them for the speed you run when it marks them: no
        // speed strip or wind in its arena may change that speed while you are on your way.
        if (p.shots.values.any { s -> s.any(Motion::isStrike) }) {
            for (c in 0 until arena.width) for (r in 0 until Config.VIEW_ROWS) {
                val tile = arena.tile(c, r)
                if (tile == Tile.BOOST || tile == Tile.WIND_BACK || tile == Tile.WIND_FORWARD) out += "${arena.name}: a $tile tile at column $c changes your speed under the strikes"
            }
        }
        for (gap in gapsIn(arena)) {
            val enter = run.tickAt(gap.first * t - half)
            val leave = run.tickAt((gap.last + 1) * t + half)
            for (lap in 0..(leave / p.period).toInt() + 1) for (swoopAt in p.swoops) {
                val swoopFrom = lap * p.period + swoopAt - margin
                val swoopTo = lap * p.period + swoopAt + Config.BOSS_SWOOP_TICKS + margin
                if (!(leave < swoopFrom || enter > swoopTo)) out += "${arena.name}: gap $gap is crossed at beats ${enter.toInt()}..${leave.toInt()}, in the swoop $swoopFrom..$swoopTo"
            }
            // A ring is slid under or hopped: neither may happen over a gap.
            for (r in rings) {
                if (!(leave < r.from - margin || enter > r.to + margin)) out += "${arena.name}: gap $gap is crossed at beats ${enter.toInt()}..${leave.toInt()}, as the ${r.what} of beat ${r.beat} of lap ${r.lap} passes (${r.from}..${r.to})"
            }
            for (l in landings) {
                // A beam slows the runner: no gap from a tile before it to BEAM_CLEAR tiles past it,
                // where a jump begun in it (or just out of it, the drag not yet faded) would fall short.
                val before = if (l.what == "beam") t else 2 * t
                val after = if (l.what == "beam") BEAM_CLEAR * t else 2 * t
                if (!(l.to + after < gap.first * t || l.from - before > (gap.last + 1) * t)) out += "${arena.name}: a ${l.what} at beat ${l.beat} of lap ${l.lap} lands at ${l.from}, by gap $gap"
            }
        }
        // Pouches and power-ups: none where a bone or a fireball lands (within two tiles: taking it
        // would mean touching it), and any reached while the boss swoops must be one the slide that
        // dodges the swoop picks up (on the ground: see the BossTest that slides through one).
        val laps = (arena.width * t / Config.RUN_SPEED / p.period).toInt() + 1
        for (e in arena.entities.filter { it.kind == EntityKind.SEEDS || it.kind.powerUp }) {
            val centre = (e.col + 0.5f) * t
            val box = centre - Config.PICKUP_SIZE / 2..centre + Config.PICKUP_SIZE / 2
            val reached = run.tickAt(centre)
            val slideTakesIt = e.row == 2 && arena.tile(e.col, 1).standable
            for (lap in 0..laps) for (swoopAt in p.swoops) {
                val swoopFrom = lap * p.period + swoopAt - margin
                val swoopTo = lap * p.period + swoopAt + Config.BOSS_SWOOP_TICKS + margin
                if (!slideTakesIt && reached > 0 && reached in swoopFrom..swoopTo) out += "${arena.name}: the ${e.kind} pickup at column ${e.col} is reached at beat ${reached.toInt()}, in the swoop $swoopFrom..$swoopTo, out of a slide's reach"
            }
            // None is reached while a ring passes: the hop over a low one would miss it.
            for (r in rings) {
                if (reached > 0 && reached >= r.from - margin && reached <= r.to + margin) out += "${arena.name}: the ${e.kind} pickup at column ${e.col} is reached at beat ${reached.toInt()}, as the ${r.what} of beat ${r.beat} of lap ${r.lap} passes (${r.from}..${r.to})"
            }
            for (l in landings) {
                if (l.what == "beam") continue // a pickup in a beam is harmless: it only drags
                if (!(l.to + 2 * t < box.start || l.from - 2 * t > box.endInclusive)) out += "${arena.name}: the ${e.kind} pickup at column ${e.col} is by a ${l.what} at beat ${l.beat} of lap ${l.lap} (${l.from})"
            }
        }
        return out
    }

    /** How many tiles past a tractor beam a crater may not begin (its drag fades within a few tiles on the ground). */
    private val BEAM_CLEAR = 8

    /** The gaps in [chunk]'s ground (row 0), as column ranges. */
    private fun gapsIn(chunk: Chunk): List<IntRange> =
        (0 until chunk.width).filter { chunk.tile(it, 0) != Tile.SOLID }.fold(mutableListOf()) { acc, c ->
            if (acc.isNotEmpty() && acc.last().last == c - 1) acc[acc.size - 1] = acc.last().first..c else acc += c..c
            acc
        }

    @Test
    fun `the arena check catches a vulture gap under its swoop or by a bone`() {
        // The check has teeth: the vulture's arena with a 2-wide gap dug where the player is in
        // the middle of its first swoop fails it, and so does one where the first bone lands.
        val arena = content.chunk("vulture_arena")
        val boss = arena.entities.single { it.kind == EntityKind.VULTURE }
        val start = boss.col * Config.TILE + Config.TILE / 2 - Config.BOSS_LEAD
        val p = Motion.VULTURE
        val swoopCol = ((start + Config.RUN_SPEED * (p.swoopAt + Config.BOSS_SWOOP_TICKS / 2)) / Config.TILE).toInt()
        val boneCol = ((start + Config.RUN_SPEED * p.shots.keys.min() + Config.BOSS_LEAD) / Config.TILE).toInt()
        val rows = (Config.VIEW_ROWS - 1 downTo 0).map { r -> String(CharArray(arena.width) { c -> cellOf(arena, c, r) }) }
        fun dug(col: Int) = Chunk.parse("vulture_arena", 3, emptySet(), rows.mapIndexed { i, row ->
            if (i >= rows.size - 2) row.substring(0, col) + ".." + row.substring(col + 2) else row
        })
        assertTrue(arenaProblems(dug(swoopCol)).any { "in the swoop" in it }, "a gap mid-swoop is caught")
        assertTrue(arenaProblems(dug(boneCol)).any { "a bone" in it }, "a gap by a bone is caught")
        // A pouch, or a rapid fire, put where a bone lands is caught too.
        for (ch in listOf('a', 'r')) {
            val dropped = Chunk.parse("vulture_arena", 3, emptySet(), rows.mapIndexed { i, row ->
                if (i == rows.size - 3) row.substring(0, boneCol) + ch + row.substring(boneCol + 1) else row
            })
            assertTrue(arenaProblems(dropped).any { "pickup at column $boneCol is by a bone" in it }, "a '$ch' on a bone's landing is caught")
        }
        assertEquals(emptyList(), arenaProblems(Chunk.parse("vulture_arena", 3, emptySet(), rows)), "the rebuilt arena itself passes")
    }

    @Test
    fun `the arena check catches a phoenix lava pool, pouch or rapid fire where a fireball lands`() {
        // Where the first fireball of each lap really lands (from a phoenix fight played out on flat
        // ground: see BossTest), a lava pool dug there, or a pouch or rapid fire put there, fails it.
        val arena = content.chunk("phoenix_arena")
        val rows = (Config.VIEW_ROWS - 1 downTo 0).map { r -> String(CharArray(arena.width) { c -> cellOf(arena, c, r) }) }
        assertEquals(emptyList(), arenaProblems(Chunk.parse("phoenix_arena", 3, emptySet(), rows)), "the rebuilt arena itself passes")
        val fireballs = landings(arena).filter { it.what == "fireball" }
        for (lap in listOf(1, 4, 6)) {
            val col = (fireballs.first { it.lap == lap }.from / Config.TILE).toInt()
            val pool = Chunk.parse("phoenix_arena", 3, emptySet(), rows.mapIndexed { i, row ->
                if (i >= rows.size - 2) row.substring(0, col) + "ll" + row.substring(col + 2) else row
            })
            assertTrue(arenaProblems(pool).any { "a fireball" in it && "by gap $col.." in it }, "a pool where a lap-$lap fireball lands is caught: ${arenaProblems(pool)}")
            for (ch in listOf('a', 'r')) {
                val dropped = Chunk.parse("phoenix_arena", 3, emptySet(), rows.mapIndexed { i, row ->
                    if (i == rows.size - 3) row.substring(0, col) + ch + row.substring(col + 1) else row
                })
                assertTrue(arenaProblems(dropped).any { "pickup at column $col is by a fireball" in it }, "a '$ch' where a lap-$lap fireball lands is caught")
            }
        }
    }

    @Test
    fun `the arena check catches a cloud gap, pouch or rapid fire where the eagle strikes`() {
        // Where the eagle's strikes of a lap land (each spot, from the runner's centre when it was
        // marked), a cloud gap dug there, or a pouch or rapid fire put there, fails it.
        val arena = content.chunk("eagle_arena")
        val rows = (Config.VIEW_ROWS - 1 downTo 0).map { r -> String(CharArray(arena.width) { c -> cellOf(arena, c, r) }) }
        assertEquals(emptyList(), arenaProblems(Chunk.parse("eagle_arena", 3, emptySet(), rows)), "the rebuilt arena itself passes")
        val spots = landings(arena).filter { it.what == "strike" }
        for ((lap, k) in listOf(1 to 0, 3 to 1, 5 to 2)) {
            val col = (spots.filter { it.lap == lap }.sortedBy { it.from }[k].from / Config.TILE).toInt()
            val gap = Chunk.parse("eagle_arena", 3, emptySet(), rows.mapIndexed { i, row ->
                if (i >= rows.size - 2) row.substring(0, col) + ".." + row.substring(col + 2) else row
            })
            assertTrue(arenaProblems(gap).any { "a strike" in it && "by gap $col.." in it }, "a gap where a lap-$lap strike lands is caught: ${arenaProblems(gap)}")
            for (ch in listOf('a', 'r')) {
                val dropped = Chunk.parse("eagle_arena", 3, emptySet(), rows.mapIndexed { i, row ->
                    if (i == rows.size - 3) row.substring(0, col) + ch + row.substring(col + 1) else row
                })
                assertTrue(arenaProblems(dropped).any { "pickup at column $col is by a strike" in it }, "a '$ch' where a lap-$lap strike lands is caught")
            }
        }
        // A speed strip or a gust in a strike arena is caught (anywhere in it).
        for (ch in listOf('>', '}', '{')) {
            val fast = Chunk.parse("eagle_arena", 3, emptySet(), rows.mapIndexed { i, row ->
                if (i == rows.size - 3) row.substring(0, 60) + ch + row.substring(61) else row
            })
            assertTrue(arenaProblems(fast).any { "changes your speed" in it }, "a '$ch' in the eagle's arena is caught")
        }
    }

    @Test
    fun `the arena check catches a bat gap under either dive or as a ring passes, and a pouch in a ring`() {
        val arena = content.chunk("bat_arena")
        val rows = (Config.VIEW_ROWS - 1 downTo 0).map { r -> String(CharArray(arena.width) { c -> cellOf(arena, c, r) }) }
        assertEquals(emptyList(), arenaProblems(Chunk.parse("bat_arena", 3, emptySet(), rows)), "the rebuilt arena itself passes")
        val boss = arena.entities.single { it.kind == EntityKind.BAT }
        val start = boss.col * Config.TILE + Config.TILE / 2 - Config.BOSS_LEAD
        fun colAt(fightTick: Int) = ((start + Config.RUN_SPEED * fightTick) / Config.TILE).toInt()
        fun dug(col: Int) = Chunk.parse("bat_arena", 3, emptySet(), rows.mapIndexed { i, row ->
            if (i >= rows.size - 2) row.substring(0, col) + ".." + row.substring(col + 2) else row
        })
        val p = Motion.BAT
        assertEquals(2, p.swoops.size, "the bat dives twice a beat")
        // Mid-way through each dive, of the second lap.
        for (s in p.swoops) {
            val col = colAt(p.period + s + Config.BOSS_SWOOP_TICKS / 2)
            assertTrue(arenaProblems(dug(col)).any { "in the swoop" in it }, "a gap in the dive at beat $s is caught")
        }
        // Where a ring passes the runner.
        val ring = ringPasses(arena).first { it.lap == 1 }
        val ringCol = colAt((ring.from + ring.to) / 2)
        assertTrue(arenaProblems(dug(ringCol)).any { "as the ring" in it }, "a gap where a ring passes is caught")
        for (ch in listOf('a', 'r')) {
            val dropped = Chunk.parse("bat_arena", 3, emptySet(), rows.mapIndexed { i, row ->
                if (i == rows.size - 3) row.substring(0, ringCol) + ch + row.substring(ringCol + 1) else row
            })
            assertTrue(arenaProblems(dropped).any { "pickup at column $ringCol is reached" in it && "as the ring" in it }, "a '$ch' where a ring passes is caught")
        }
    }

    /** The level-text character for column [c], row [r] of [chunk] (entities over tiles). */
    private fun cellOf(chunk: Chunk, c: Int, r: Int): Char =
        chunk.entities.firstOrNull { it.row == r && c in it.col until it.col + it.tiles }?.kind?.ch ?: chunk.tile(c, r).ch

    @Test
    fun `World 3 brings new chunks, and some of them join Endless`() {
        val snowy = listOf("snow_drifts", "icefall", "thin_ice", "hawk_pass", "snowball_alley", "blizzard", "glacier_steps", "cannon_ridge", "bc_updraft", "bc_peak", "hawk_arena")
        for (name in snowy) content.chunk(name)
        val used = content.stages.filter { it.id.startsWith("3-") }.flatMap { it.chunks }.toSet()
        assertTrue(used.containsAll(snowy), "unused: ${snowy - used}")
        val endless = content.endlessPool.filter { it.name in snowy }
        assertTrue(endless.size in 3..5, endless.map { it.name }.toString())
        assertTrue(endless.all { it.difficulty == 2 })
        assertTrue("hawk_arena" !in content.endlessPool.map { it.name })
    }

    /** The desert's new things in a level: quicksand, cacti, scorpions, tumbleweeds and wind (sandstorm gusts). */
    private fun desertThings(level: Level): Set<String> {
        val tiles = (0 until level.widthTiles).flatMap { c -> (0 until Config.VIEW_ROWS).map { r -> level.tile(c, r) } }.toSet()
        val kinds = level.entities.map { it.kind }.toSet()
        return buildSet {
            if (Tile.QUICKSAND in tiles) add("quicksand")
            if (Tile.CACTUS in tiles) add("cactus")
            if (EntityKind.SCORPION in kinds) add("scorpion")
            if (EntityKind.TUMBLEWEED in kinds) add("tumbleweed")
            if (Tile.WIND_BACK in tiles || Tile.WIND_FORWARD in tiles) add("gust")
        }
    }

    @Test
    fun `World 4 brings the desert, none of it in Endless`() {
        val desert = listOf(
            "dunes", "quicksand_intro", "cactus_intro", "scorpion_intro", "tumbleweed_intro", "sand_gust", "tail_gust", "dust_devil",
            "quicksand_bed", "quicksand_cactus", "quicksand_steps", "cactus_row", "cactus_garden", "scorpion_den", "mesa_scorpions",
            "tumble_run", "tumble_scorpion", "canyon_gaps", "mesa_steps", "bc_mesa", "bc_quicksand", "bc_cactus", "vulture_arena",
        )
        val used = content.stages.filter { it.id.startsWith("4-") }.flatMap { it.chunks }.toSet()
        assertTrue(used.containsAll(desert), "unused: ${desert - used}")
        // Endless and the daily stay as they were (their levels and records don't change).
        assertTrue(content.endlessPool.none { it.name in desert }, content.endlessPool.filter { it.name in desert }.toString())
        // Every regular desert stage mixes at least three of the new things, and each is in three stages or more.
        val regular = (1..4).map { "4-$it" }.associateWith { desertThings(content.levelFor(content.stage(it))) }
        for ((id, things) in regular) assertTrue(things.size >= 3, "$id: $things")
        for (thing in listOf("quicksand", "cactus", "scorpion", "tumbleweed", "gust")) {
            assertTrue(regular.values.count { thing in it } >= 3, "$thing in ${regular.filterValues { thing in it }.keys}")
        }
    }

    @Test
    fun `4-1 meets each desert thing alone and gently before it is mixed with others`() {
        // The first chunk of 4-1 with each new thing in it is a gentle one with only that thing,
        // and it comes before the first checkpoint.
        val stage = content.stage("4-1")
        val firstCheckpoint = stage.chunks.indexOf("checkpoint")
        val gentle = mapOf("quicksand" to "quicksand_intro", "cactus" to "cactus_intro", "scorpion" to "scorpion_intro", "tumbleweed" to "tumbleweed_intro", "gust" to "sand_gust")
        for ((thing, intro) in gentle) {
            val first = stage.chunks.indexOfFirst { thing in desertThings(Level.of(listOf(content.chunk(it)))) }
            assertEquals(intro, stage.chunks[first], "4-1's first $thing")
            assertTrue(first < firstCheckpoint, "$thing comes before the first checkpoint")
            val things = desertThings(Level.of(listOf(content.chunk(intro))))
            // The gust brings one cactus along, the intros nothing else.
            assertTrue(things == setOf(thing) || intro == "sand_gust" && things == setOf("gust", "cactus"), "$intro: $things")
            assertTrue(content.chunk(intro).difficulty <= 1, "$intro is easy")
        }
        // A short patch of quicksand can't swallow you: it is crossed with no input at all.
        val patch = Game.custom(Level.of(listOf("start", "quicksand_intro", "finish").map(content::chunk)))
        patch.step(Input.JUMP)
        var n = 0
        while (patch.phase == Phase.RUNNING && n++ < 60 * 30) patch.step(Input.NONE)
        assertEquals(Phase.FINISHED, patch.phase)
        assertTrue(patch.result!!.flawless)
    }

    @Test
    fun `no tumbleweed in a stage rolls into terrain, each ends at a pit or its range`() {
        // Rolled out unit by unit over its whole range: the first thing it meets may be a pit or
        // nothing at all, never higher ground in its own row (where it would vanish into rock).
        val bad = ArrayList<String>()
        var weeds = 0
        for (s in content.stages + content.bonus) {
            val level = content.levelFor(s)
            for (e in level.entities.filter { it.kind == EntityKind.TUMBLEWEED }) {
                weeds++
                val x0 = Motion.tumbleX(e, 0, null)
                var d = 0f
                while (d <= Config.TUMBLE_RANGE) {
                    val x = x0 - d
                    val row = Level.row(e.y)
                    val wall = (Level.col(x)..Level.col(e.x + Config.TILE / 2)).any { level.tile(it, row).solid }
                    if (wall) { bad += "${s.id}: the tumbleweed at column ${Level.col(e.x)} rolls into terrain at x=$x"; break }
                    if (Game.tumbleBlocked(level, e, x)) break // a pit: it blows away there
                    d += 1f
                }
            }
        }
        assertTrue(weeds >= 10, "$weeds tumbleweeds checked")
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
    }

    @Test
    fun `every desert stage is cleared by the autopilot without a hit, the vulture beaten`() {
        val failures = (1..5).map { "4-$it" }.parallelStream().map { id ->
            val game = Game.stage(id)
            val rec = playOut(game)
            val r = game.result
            when {
                r == null -> "$id not finished: ${game.phase}\n${AsciiRenderer.render(game)}\n${rec.replay().encode().take(400)}"
                !r.flawless -> "$id: ${r.heartsLost} hits, ${r.deaths} deaths"
                game.level.entities.any { it.kind.boss && !game.isDefeated(it) } -> "$id: boss not beaten"
                else -> null
            }
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), failures.joinToString("\n\n"))
    }

    /** The volcano's new things in a level: lava, rising lava, fire spouts, crumbling basalt (over lava) and fire bats. */
    private fun volcanoThings(level: Level): Set<String> {
        val tiles = (0 until level.widthTiles).flatMap { c -> (0 until Config.VIEW_ROWS).map { r -> level.tile(c, r) } }.toSet()
        val kinds = level.entities.map { it.kind }.toSet()
        return buildSet {
            if (Tile.LAVA in tiles) add("lava")
            if (level.sections.any { it.kind == SectionKind.FLOOD }) add("rising")
            if (EntityKind.FIRE_SPOUT in kinds) add("spout")
            if (Tile.CRUMBLE in tiles) add("basalt")
            if (EntityKind.FIRE_BAT in kinds) add("firebat")
        }
    }

    private val volcanoChunks = listOf(
        "lava_intro", "spout_intro", "firebat_intro", "basalt_intro", "lava_rise", "lava_pools", "lava_steps", "spout_row",
        "spout_ledges", "firebat_pair", "firebat_lava", "basalt_bridge", "basalt_steps", "lava_spout", "magma_climb",
        "bc_lava", "bc_spout", "bc_basalt", "phoenix_arena",
    )

    @Test
    fun `World 5 brings the volcano, none of it in Endless`() {
        val used = content.stages.filter { it.id.startsWith("5-") }.flatMap { it.chunks }.toSet()
        assertTrue(used.containsAll(volcanoChunks), "unused: ${volcanoChunks - used}")
        // Endless and the daily stay as they were (their levels and records don't change).
        assertTrue(content.endlessPool.none { it.name in volcanoChunks }, content.endlessPool.filter { it.name in volcanoChunks }.toString())
        // Lava, spouts and fire bats are only in the volcano.
        for (s in content.stages.filter { !it.id.startsWith("5-") }) {
            val things = volcanoThings(content.levelFor(s)) - setOf("rising", "basalt") // floods and crumbling tiles are older
            assertTrue(things.isEmpty(), "${s.id}: $things")
        }
        // Every regular volcano stage mixes at least three of the new things, each is in three stages or more.
        val regular = (1..4).map { "5-$it" }.associateWith { volcanoThings(content.levelFor(content.stage(it))) }
        for ((id, things) in regular) assertTrue(things.size >= 3, "$id: $things")
        for (thing in listOf("lava", "rising", "spout", "basalt", "firebat")) {
            assertTrue(regular.values.count { thing in it } >= 3, "$thing in ${regular.filterValues { thing in it }.keys}")
        }
    }

    @Test
    fun `5-1 meets each volcano thing alone and gently before its first checkpoint`() {
        // The first chunk of 5-1 with each new thing in it is a gentle one bringing nothing else new
        // (crumbling basalt and rising lava come over lava, which was met first), before the first
        // checkpoint.
        val stage = content.stage("5-1")
        val firstCheckpoint = stage.chunks.indexOf("checkpoint")
        val gentle = mapOf("lava" to "lava_intro", "spout" to "spout_intro", "firebat" to "firebat_intro", "basalt" to "basalt_intro", "rising" to "lava_rise")
        fun things(name: String) = volcanoThings(Level.of(listOf(content.chunk(name))))
        for ((thing, intro) in gentle) {
            val first = stage.chunks.indexOfFirst { thing in things(it) }
            assertEquals(intro, stage.chunks[first], "5-1's first $thing")
            assertTrue(first < firstCheckpoint, "$thing comes before the first checkpoint")
            val metBefore = stage.chunks.take(first).flatMap { things(it) }.toSet()
            assertEquals(setOf(thing), things(intro) - metBefore, "$intro brings only the $thing new")
            assertTrue(content.chunk(intro).difficulty <= 1, "$intro is easy")
        }
        assertTrue("lava" in things("basalt_intro") && "lava" in things("lava_rise"), "the basalt and the rising lava come over lava")
    }

    /**
     * The fire spouts in [chunk] standing where a forced step-up jump lands: on a raised surface
     * (its left neighbour's top is lower, so a runner must jump onto it) within [STEP_UP_LANDING]
     * columns of where it begins. A runner can't pick where that jump comes down, and the sputter
     * mostly happens while he is in the air, so a flame there can't be dodged.
     */
    private fun spoutsOnStepUpLandings(chunk: Chunk): List<String> {
        fun standable(c: Int, r: Int) = r >= 0 && chunk.tile(c, r).standable
        val out = ArrayList<String>()
        for (e in chunk.entities.filter { it.kind == EntityKind.FIRE_SPOUT }) {
            val floor = e.row - 1
            var start = e.col
            while (start > 0 && standable(start - 1, floor) && !chunk.tile(start - 1, e.row).solid) start--
            val stepUp = start > 0 && !standable(start - 1, floor) && (0 until floor).any { standable(start - 1, it) }
            if (stepUp && e.col - start < STEP_UP_LANDING) out += "${chunk.name}: the spout at column ${e.col} is ${e.col - start} columns past the step up at ${start}"
        }
        return out
    }

    @Test
    fun `no fire spout stands where a step-up jump lands`() {
        val spouts = content.chunks.values.filter { c -> c.entities.any { it.kind == EntityKind.FIRE_SPOUT } }
        assertTrue(spouts.size >= 5, spouts.map { it.name }.toString())
        assertEquals(emptyList(), spouts.flatMap(::spoutsOnStepUpLandings))
        // The check has teeth: a spout two columns onto a ledge one tile up is caught, one on flat ground is not.
        val bad = Chunk.parse("bad", 2, emptySet(), listOf("............", ".......f....", ".....#######", "############"))
        assertEquals(1, spoutsOnStepUpLandings(bad).size)
        assertEquals(emptyList(), spoutsOnStepUpLandings(content.chunk("spout_intro")))
    }

    @Test
    fun `every volcano stage is cleared by the autopilot without a hit, the phoenix beaten`() {
        val failures = (1..5).map { "5-$it" }.parallelStream().map { id ->
            val game = Game.stage(id)
            val rec = playOut(game)
            val r = game.result
            when {
                r == null -> "$id not finished: ${game.phase}\n${AsciiRenderer.render(game)}\n${rec.replay().encode().take(400)}"
                !r.flawless -> "$id: ${r.heartsLost} hits, ${r.deaths} deaths"
                game.level.entities.any { it.kind.boss && !game.isDefeated(it) } -> "$id: boss not beaten"
                else -> null
            }
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), failures.joinToString("\n\n"))
    }

    /** The sky castle's new things in a level: bouncy clouds, ramparts, lightning and gusts (wind). */
    private fun skyThings(level: Level): Set<String> {
        val tiles = (0 until level.widthTiles).flatMap { c -> (0 until Config.VIEW_ROWS).map { r -> level.tile(c, r) } }.toSet()
        val kinds = level.entities.map { it.kind }.toSet()
        return buildSet {
            if (Tile.CLOUD in tiles) add("cloud")
            if (Tile.RAMPART in tiles) add("rampart")
            if (EntityKind.LIGHTNING in kinds) add("lightning")
            if (Tile.WIND_BACK in tiles || Tile.WIND_FORWARD in tiles) add("gust")
        }
    }

    private val skyChunks = listOf(
        "cloud_intro", "rampart_intro", "lightning_intro", "gust_intro", "cloud_hops", "cloud_ledges", "rampart_walk",
        "rampart_towers", "lightning_row", "lightning_rampart", "storm_gap", "gust_gaps", "cloud_lightning", "gust_cloud",
        "bc_cloud", "bc_rampart", "bc_lightning", "eagle_arena",
        // Polish P3 (#85): the sky's own harder pieces.
        "rampart_hops", "gust_islands", "cloud_perch", "bolt_hops",
    )

    @Test
    fun `World 6 brings the sky castle, none of it in Endless`() {
        val used = content.stages.filter { it.id.startsWith("6-") }.flatMap { it.chunks }.toSet()
        assertTrue(used.containsAll(skyChunks), "unused: ${skyChunks - used}")
        // Endless and the daily stay as they were (their levels and records don't change).
        assertTrue(content.endlessPool.none { it.name in skyChunks }, content.endlessPool.filter { it.name in skyChunks }.toString())
        // Clouds, ramparts and lightning are only in the sky (gusts are the older wind).
        for (s in content.stages.filter { !it.id.startsWith("6-") }) {
            val things = skyThings(content.levelFor(s)) - "gust"
            assertTrue(things.isEmpty(), "${s.id}: $things")
        }
        // Every regular sky stage mixes at least three of the new things, each is in three stages or more.
        val regular = (1..4).map { "6-$it" }.associateWith { skyThings(content.levelFor(content.stage(it))) }
        for ((id, things) in regular) assertTrue(things.size >= 3, "$id: $things")
        for (thing in listOf("cloud", "rampart", "lightning", "gust")) {
            assertTrue(regular.values.count { thing in it } >= 3, "$thing in ${regular.filterValues { thing in it }.keys}")
        }
        // The sky is a long fall: every sky stage has cloud gaps (pits) to cross.
        for (s in content.stages.filter { it.id.startsWith("6-") }) {
            val l = content.levelFor(s)
            assertTrue((0 until l.widthTiles).count { c -> l.tile(c, 0) == Tile.EMPTY } >= 6, "${s.id} has cloud gaps")
        }
    }

    @Test
    fun `6-1 meets each sky thing alone and gently before its first checkpoint`() {
        // The first chunk of 6-1 with each new thing in it is a gentle one bringing nothing else
        // new, before the first checkpoint.
        val stage = content.stage("6-1")
        val firstCheckpoint = stage.chunks.indexOf("checkpoint")
        val gentle = mapOf("cloud" to "cloud_intro", "rampart" to "rampart_intro", "lightning" to "lightning_intro", "gust" to "gust_intro")
        fun things(name: String) = skyThings(Level.of(listOf(content.chunk(name))))
        for ((thing, intro) in gentle) {
            val first = stage.chunks.indexOfFirst { thing in things(it) }
            assertEquals(intro, stage.chunks[first], "6-1's first $thing")
            assertTrue(first < firstCheckpoint, "$thing comes before the first checkpoint")
            val metBefore = stage.chunks.take(first).flatMap { things(it) }.toSet()
            assertEquals(setOf(thing), things(intro) - metBefore, "$intro brings only the $thing new")
            assertEquals(setOf(thing), things(intro), "$intro has nothing else of the sky in it")
            assertTrue(content.chunk(intro).difficulty <= 1, "$intro is easy")
        }
        // The first bouncy cloud carries a runner who does nothing over its gap.
        val intro = Game.custom(Level.of(listOf("start", "cloud_intro", "finish").map(content::chunk)))
        intro.step(Input.JUMP)
        var n = 0
        while (intro.phase == Phase.RUNNING && n++ < 60 * 30) intro.step(Input.NONE)
        assertEquals(Phase.FINISHED, intro.phase)
        assertTrue(intro.result!!.flawless)
    }

    /**
     * The lightning in [chunk] standing where a forced jump comes down: within [STEP_UP_LANDING]
     * columns past a step up or past the far side of a gap, or within [BOUNCE_LANDING] columns
     * past a bouncy cloud. A runner can't pick where such a jump lands, and the warning mostly
     * glows while he is in the air, so a bolt there couldn't be dodged.
     */
    private fun lightningOnForcedLandings(chunk: Chunk): List<String> =
        lightningOnForcedLandings(chunk.name, chunk.width, chunk::tile, chunk.entities.filter { it.kind == EntityKind.LIGHTNING }.map { it.col to it.row })

    /** The same check over a whole built [level] (named [name]), across the joins between its chunks. */
    private fun lightningOnForcedLandings(name: String, level: Level): List<String> =
        lightningOnForcedLandings(name, level.widthTiles, level::tile, level.entities.filter { it.kind == EntityKind.LIGHTNING }.map { Level.col(it.x) to Level.row(it.y) })

    private fun lightningOnForcedLandings(
        name: String, width: Int, tile: (Int, Int) -> Tile, lightning: List<Pair<Int, Int>>, landing: Int = STEP_UP_LANDING,
    ): List<String> {
        fun standable(c: Int, r: Int) = c in 0 until width && r >= 0 && tile(c, r).standable
        val out = ArrayList<String>()
        for ((col, row) in lightning) {
            val floor = row - 1
            for (d in 1..maxOf(BOUNCE_LANDING, landing)) {
                val c = col - d
                if (c < 0) break
                val cloud = d <= BOUNCE_LANDING && (0 until Config.VIEW_ROWS).any { tile(c, it) == Tile.CLOUD }
                val gapEnd = d <= landing && !standable(c, floor) && (0 until floor).none { standable(c, it) }
                val stepUp = d <= landing && !standable(c, floor) && (0 until floor).any { standable(c, it) } &&
                    (c + 1..col).all { standable(it, floor) }
                when {
                    cloud -> out += "$name: the lightning at column $col is $d columns past a bouncy cloud"
                    gapEnd -> out += "$name: the lightning at column $col is $d columns past a gap"
                    stepUp -> out += "$name: the lightning at column $col is $d columns past a step up"
                }
            }
        }
        return out
    }

    /**
     * Level text characters claimed by other batches being built alongside this one: World 6's
     * (batch 25) clouds, ramparts, lightning and storm eagle, and the power-ups' (batch 30) mega and
     * rocket. Whichever lands first, these characters may only ever mean those things.
     */
    private val claimedElsewhere = mapOf('j' to "CLOUD", 'n' to "RAMPART", 'z' to "LIGHTNING", 'E' to "STORM_EAGLE", 'g' to "MEGA", 'y' to "ROCKET")

    @Test
    fun `every tile and entity has its own level-text character`() {
        // Chunk.parse reads a character as a tile before it tries an entity, so a character shared
        // between the two (or within one) would silently turn every one of the later kind into the
        // other. Every merge must keep them apart.
        val tiles = Tile.entries.map { it.ch }
        val kinds = EntityKind.entries.map { it.ch }
        assertEquals(tiles.size, tiles.toSet().size, "tiles share a character: $tiles")
        assertEquals(kinds.size, kinds.toSet().size, "entities share a character: $kinds")
        assertEquals(emptySet(), tiles.toSet() intersect kinds.toSet(), "a tile and an entity share a character")
        val all = Tile.entries.map { it.ch to it.name } + EntityKind.entries.map { it.ch to it.name }
        for ((ch, name) in all) claimedElsewhere[ch]?.let { owner -> assertEquals(owner, name, "'$ch' is $owner's (another batch)") }
        // Each kind reads back as itself.
        for (t in Tile.entries) assertEquals(t, Tile.of(t.ch))
        for (k in EntityKind.entries) assertEquals(k, EntityKind.of(k.ch))
    }

    /** The night city's new things in a level: chimneys, their smoke, pigeons, neon signs and lamplit darkness. */
    private fun nightThings(level: Level): Set<String> {
        val tiles = (0 until level.widthTiles).flatMap { c -> (0 until Config.VIEW_ROWS).map { r -> level.tile(c, r) } }.toSet()
        val kinds = level.entities.map { it.kind }.toSet()
        return buildSet {
            if (Tile.CHIMNEY in tiles) add("chimney")
            if (EntityKind.SMOKE in kinds) add("smoke")
            if (EntityKind.PIGEON in kinds) add("pigeon")
            if (EntityKind.NEON in kinds) add("neon")
            if (EntityKind.LAMP in kinds && level.dark) add("lamplight")
        }
    }

    private val nightChunks = listOf(
        "roof_gap", "chimney_intro", "pigeon_intro", "smoke_intro", "neon_intro", "lamplight_intro", "lamps_out",
        "roof_steps", "chimney_row", "pigeon_roof", "pigeon_chimney", "neon_gap", "neon_hop", "dark_roofs",
        "dark_chimneys", "bc_neon", "bc_chimney", "bc_billboard", "bat_arena",
        // Polish P3 (#85): the night's own harder pieces.
        "roof_hops", "chimney_gap", "pigeon_gap", "smoke_gap", "dark_ledges",
    )

    @Test
    fun `World 7 brings the night city, none of it in Endless`() {
        val used = content.stages.filter { it.id.startsWith("7-") }.flatMap { it.chunks }.toSet()
        assertTrue(used.containsAll(nightChunks), "unused: ${nightChunks - used}")
        assertTrue(content.endlessPool.none { it.name in nightChunks }, content.endlessPool.filter { it.name in nightChunks }.toString())
        // Chimneys, smoke, pigeons, neon signs and street lamps are only in the night city.
        for (s in content.stages.filter { !it.id.startsWith("7-") }) {
            val level = content.levelFor(s)
            val kinds = level.entities.map { it.kind }.toSet()
            assertTrue(nightThings(level).isEmpty() && EntityKind.LAMP !in kinds, "${s.id}: ${nightThings(level)}")
        }
        // Every regular night stage mixes at least three of the new things, each is in three stages or more.
        val regular = (1..4).map { "7-$it" }.associateWith { nightThings(content.levelFor(content.stage(it))) }
        for ((id, things) in regular) assertTrue(things.size >= 3, "$id: $things")
        for (thing in listOf("chimney", "smoke", "pigeon", "neon", "lamplight")) {
            assertTrue(regular.values.count { thing in it } >= 3, "$thing in ${regular.filterValues { thing in it }.keys}")
        }
    }

    @Test
    fun `7-1 meets each night thing alone and gently before its first checkpoint`() {
        val stage = content.stage("7-1")
        val firstCheckpoint = stage.chunks.indexOf("checkpoint")
        val gentle = mapOf("chimney" to "chimney_intro", "smoke" to "smoke_intro", "pigeon" to "pigeon_intro", "neon" to "neon_intro", "lamplight" to "lamplight_intro")
        fun things(name: String) = nightThings(Level.of(listOf(content.chunk(name))))
        for ((thing, intro) in gentle) {
            val first = stage.chunks.indexOfFirst { thing in things(it) }
            assertEquals(intro, stage.chunks[first], "7-1's first $thing")
            assertTrue(first < firstCheckpoint, "$thing comes before the first checkpoint")
            val metBefore = stage.chunks.take(first).flatMap { things(it) }.toSet()
            assertEquals(setOf(thing), things(intro) - metBefore, "$intro brings only the $thing new")
            assertTrue(content.chunk(intro).difficulty <= 1, "$intro is easy")
        }
        assertTrue("chimney" in things("smoke_intro"), "smoke comes out of a chimney, met first")
        // The first lamplit stretch is short, flat and ends before the first checkpoint.
        val level = content.levelFor(stage)
        val dark = level.sections.filter { it.kind == SectionKind.DARK }
        val flag = level.entities.filter { it.kind == EntityKind.CHECKPOINT }.minOf { it.x }
        assertTrue(dark.first().to - dark.first().from <= 50 * Config.TILE && dark.first().to < flag, "7-1's first dark stretch: ${dark.first()}")
        val from = Level.col(dark.first().from)
        val to = Level.col(dark.first().to)
        assertTrue((from..to).all { c -> level.tile(c, 0) == Tile.SOLID && level.tile(c, 2) == Tile.EMPTY }, "flat ground all through it")
    }

    /**
     * Street lamps light every dark stretch of the night city, as far as the app draws a lamp's pool
     * ([Config.LAMP_LIGHT], [near] whole tiles): from a dark section's start to its end every column
     * is within reach of a lamp, so is every edge of the roof you run on (a gap's lips and every step
     * up or down, on the row the roof really is), and so are both ends of every neon sign's drift,
     * its width included. Where to jump and where to land sit in the light.
     */
    private fun unlitIn(level: Level, id: String, near: Int = (Config.LAMP_LIGHT / Config.TILE).toInt()): List<String> {
        val t = Config.TILE
        val lamps = level.entities.filter { it.kind == EntityKind.LAMP }.map { Level.col(it.x) }
        fun lit(c: Int) = lamps.any { kotlin.math.abs(it - c) <= near }
        /** The roof's top row at column [c] (the highest standable tile), or -1 over a gap. */
        fun roof(c: Int) = (Config.VIEW_ROWS - 1 downTo 0).firstOrNull { level.tile(c, it).standable } ?: -1
        val out = ArrayList<String>()
        for (s in level.sections.filter { it.kind == SectionKind.DARK }) {
            val from = Level.col(s.from)
            val to = minOf(Level.col(minOf(s.to, level.widthTiles * t)) - 1, level.widthTiles - 1)
            for (c in from..to) if (!lit(c)) { out += "$id: column $c of a dark stretch is more than $near tiles from any lamp"; break }
            for (c in from..to) {
                if (roof(c) == roof(c + 1)) continue
                // The lip on each side of the change (the standable one, or both at a step).
                for (lip in listOf(c, c + 1)) if (roof(lip) >= 0 && !lit(lip)) out += "$id: the roof edge at column $lip is dark"
            }
            for (e in level.entities.filter { it.kind == EntityKind.NEON && it.x + it.width + Config.NEON_RANGE_X >= s.from && it.x - Config.NEON_RANGE_X < s.to }) {
                val leftmost = Level.col(e.x - Config.NEON_RANGE_X)
                val rightmost = Level.col(e.x + e.width + Config.NEON_RANGE_X - 0.01f)
                if (!lit(leftmost) || !lit(rightmost)) out += "$id: the neon sign at column ${Level.col(e.x)} drifts out of the light ($leftmost..$rightmost)"
            }
        }
        return out
    }

    private val BOUNCE_LANDING = 9

    @Test
    fun `no lightning stands where a forced jump comes down`() {
        val sky = content.chunks.values.filter { c -> c.entities.any { it.kind == EntityKind.LIGHTNING } }
        assertTrue(sky.size >= 6, sky.map { it.name }.toString())
        assertEquals(emptyList(), sky.flatMap(::lightningOnForcedLandings))
        // The check has teeth: lightning two columns onto a ledge, past a gap, or past a bouncy cloud is caught.
        fun bad(vararg rows: String) = lightningOnForcedLandings(Chunk.parse("bad", 2, emptySet(), rows.toList()))
        assertTrue(bad("............", ".......z....", ".....#######", "############").any { "step up" in it })
        assertTrue(bad("............", "......z.....", "####..######", "####..######").any { "past a gap" in it })
        assertTrue(bad("..............", "..........z...", "###jj...######", "###.....######").any { "bouncy cloud" in it })
        assertEquals(emptyList(), lightningOnForcedLandings(content.chunk("lightning_intro")))
    }

    @Test
    fun `no lightning stands where a forced jump comes down, across the joins of every stage`() {
        // Each stage as built, so lightning at the start of a chunk is checked against a gap or a
        // cloud at the end of the one before (and Endless, should sky chunks ever join it).
        var checked = 0
        for (s in content.stages + content.bonus) {
            val level = content.levelFor(s)
            checked += level.entities.count { it.kind == EntityKind.LIGHTNING }
            assertEquals(emptyList(), lightningOnForcedLandings(s.id, level))
        }
        assertTrue(checked >= 20, "$checked lightning clouds checked")
        assertTrue(content.endlessPool.none { c -> c.entities.any { it.kind == EntityKind.LIGHTNING } })
        // The check has teeth across a join: a gap at the end of one chunk and lightning two columns
        // into the next is caught, though neither chunk alone is.
        val a = Chunk.parse("ends_in_gap", 1, emptySet(), listOf("........", "........", "######..", "######.."))
        val b = Chunk.parse("starts_with_lightning", 1, emptySet(), listOf("........", "..z.....", "########", "########"))
        assertEquals(emptyList(), lightningOnForcedLandings(a) + lightningOnForcedLandings(b))
        assertTrue(lightningOnForcedLandings("joined", Level.of(listOf(a, b))).any { "past a gap" in it })
    }

    @Test
    fun `every sky stage is cleared by the autopilot without a hit, the storm eagle beaten`() {
        val failures = (1..5).map { "6-$it" }.parallelStream().map { id ->
            val game = Game.stage(id)
            val rec = playOut(game)
            val r = game.result
            when {
                r == null -> "$id not finished: ${game.phase}\n${AsciiRenderer.render(game)}\n${rec.replay().encode().take(400)}"
                !r.flawless -> "$id: ${r.heartsLost} hits, ${r.deaths} deaths"
                game.level.entities.any { it.kind.boss && !game.isDefeated(it) } -> "$id: boss not beaten"
                else -> null
            }
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), failures.joinToString("\n\n"))
    }

    @Test
    fun `street lamps light every dark stretch of the night city, its gap edges and its signs`() {
        val night = (content.stages + content.bonus).filter { it.id.startsWith("7-") }
        assertTrue(night.count { content.levelFor(it).dark } >= 3)
        assertEquals(emptyList(), night.flatMap { unlitIn(content.levelFor(it), it.id) })
        assertEquals(4, (Config.LAMP_LIGHT / Config.TILE).toInt(), "the check reaches as far as a lamp's pool")
        // The check has teeth: a gap's lip 5 tiles from the nearest lamp, a step up on a raised roof
        // out of reach, and a sign whose drift leaves the light are each caught; lamps every 8 tiles
        // over flat roof are not.
        fun bad(vararg rows: String) = unlitIn(Level.of(listOf(Chunk.parse("bad", 2, emptySet(), rows.toList()))), "bad")
        assertTrue(bad("..Di.........i......i...", "#########....###########", "#########....###########").any { "roof edge at column 8" in it })
        assertTrue(bad("..............######.....", "..D...i..i....######..i..", "#########################", "#########################").any { "roof edge at column 14" in it })
        assertTrue(bad("..D.i.......ttt.......i..", "#####.............#######", "#####.............#######").any { "neon sign" in it })
        assertEquals(emptyList(), bad("..D.i.......i.......i....", "#########################", "#########################"))
        // The boss stage is lit: no dark at all.
        assertFalse(content.levelFor(content.stage("7-5")).dark)
    }

    /**
     * Chimneys and pigeons in [chunk] standing where a forced jump comes down: within
     * [STEP_UP_LANDING] columns past a step up or the far edge of a gap. The jump's landing can't be
     * picked, so a wall (and its smoke) or a pigeon there would meet the runner as he lands. Smoke
     * must sit right on top of a chimney.
     */
    private fun chimneyProblems(chunk: Chunk): List<String> = chimneyProblems(
        chunk.name, chunk.width, { c, r -> if (r < 0) Tile.EMPTY else chunk.tile(c, r) },
        chunk.entities.filter { it.kind == EntityKind.SMOKE }.map { it.col to it.row },
        chunk.entities.filter { it.kind == EntityKind.PIGEON }.map { it.col to it.row },
    )

    /** The same check on a whole stage, so a chimney or a pigeon just past the previous chunk's gap is caught too. */
    private fun chimneyProblems(id: String, level: Level): List<String> = chimneyProblems(
        id, level.widthTiles, level::tile,
        level.entities.filter { it.kind == EntityKind.SMOKE }.map { Level.col(it.x) to Level.row(it.y) },
        level.entities.filter { it.kind == EntityKind.PIGEON }.map { Level.col(it.x) to Level.row(it.y) },
    )

    private fun chimneyProblems(name: String, width: Int, tile: (Int, Int) -> Tile, smokes: List<Pair<Int, Int>>, pigeons: List<Pair<Int, Int>>): List<String> {
        fun standable(c: Int, r: Int) = c in 0 until width && r >= 0 && tile(c, r).standable && tile(c, r) != Tile.CHIMNEY
        val out = ArrayList<String>()
        /** The column [c] is [STEP_UP_LANDING] or fewer columns past where its roof (row [floor]) begins at a drop or a step. */
        fun landing(what: String, c: Int, floor: Int) {
            for (k in 1..STEP_UP_LANDING) {
                val b = c - k
                if (b < 1) break
                // The roof under it starts at b (a step up from lower ground, or a gap's far edge).
                if (standable(b, floor) && !standable(b - 1, floor)) out += "$name: the $what at column $c is $k columns past the edge at ${b - 1}"
            }
        }
        for (c in 0 until width) for (r in 1 until Config.VIEW_ROWS) {
            if (tile(c, r) == Tile.CHIMNEY && tile(c, r - 1) != Tile.CHIMNEY) landing("chimney", c, r - 1)
        }
        for ((c, r) in pigeons) landing("pigeon", c, r - 1)
        for ((c, r) in smokes) {
            if (tile(c, r - 1) != Tile.CHIMNEY) out += "$name: the smoke at column $c has no chimney under it"
        }
        return out
    }

    @Test
    fun `no chimney or pigeon stands where a forced jump lands, and all smoke comes out of a chimney`() {
        val chimneys = content.chunks.values.filter { c -> (0 until c.width).any { x -> (0 until Config.VIEW_ROWS).any { c.tile(x, it) == Tile.CHIMNEY } } }
        assertTrue(chimneys.size >= 6, chimneys.map { it.name }.toString())
        assertEquals(emptyList(), chimneys.flatMap { chimneyProblems(it) })
        assertEquals(emptyList(), (content.stages + content.bonus).filter { it.id.startsWith("7-") }.flatMap { chimneyProblems(it.id, content.levelFor(it)) })
        // The check has teeth: a chimney three columns past a gap, and smoke on bare roof, are caught.
        val bad = Chunk.parse("bad", 2, emptySet(), listOf("..............", "...........u..", ".........m....", "####..########", "####..########"))
        val problems = chimneyProblems(bad)
        assertTrue(problems.any { "chimney at column 9" in it }, problems.toString())
        assertTrue(problems.any { "smoke at column 11" in it }, problems.toString())
        assertEquals(emptyList(), chimneyProblems(content.chunk("smoke_intro")))
        // A pigeon two columns past a gap is caught, one on a long roof is not.
        assertTrue(chimneyProblems(Chunk.parse("bad", 2, emptySet(), listOf("..............", ".......p......", "####..########", "####..########"))).any { "pigeon at column 7" in it })
        assertEquals(emptyList(), chimneyProblems(content.chunk("pigeon_intro")))
    }

    @Test
    fun `every night stage is cleared by the autopilot without a hit, the bat beaten`() {
        val failures = (1..5).map { "7-$it" }.parallelStream().map { id ->
            val game = Game.stage(id)
            val rec = playOut(game)
            val r = game.result
            when {
                r == null -> "$id not finished: ${game.phase}\n${AsciiRenderer.render(game)}\n${rec.replay().encode().take(400)}"
                !r.flawless -> "$id: ${r.heartsLost} hits, ${r.deaths} deaths"
                game.level.entities.any { it.kind.boss && !game.isDefeated(it) } -> "$id: boss not beaten"
                else -> null
            }
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), failures.joinToString("\n\n"))
    }

    @Test
    fun `every world stage has exactly three big coins, two checkpoints and lasts 60 to 90 seconds`() {
        for (s in worldStages) {
            val level = content.levelFor(s)
            assertEquals(3, level.entities.count { it.kind == EntityKind.BIG_COIN }, s.id)
            val checkpoints = level.entities.filter { it.kind == EntityKind.CHECKPOINT }.map { it.x / (level.widthTiles * Config.TILE) }
            assertEquals(2, checkpoints.size, s.id)
            // Spread out: no stretch without a checkpoint longer than about half the stage. The Crow King's
            // arena (batch 39) is the one exception: a fight of three phases needs a long clock face, and the
            // phase reached is its checkpoint (a death there comes back at the arena's flag, in that phase).
            val phased = level.entities.any { it.kind.boss && Motion.pattern(it.kind).phases.isNotEmpty() }
            val stretches = (listOf(0f) + checkpoints + 1f).zipWithNext()
            assertTrue((if (phased) stretches.dropLast(1) else stretches).all { (a, b) -> b - a < 0.55f }, "${s.id}: $checkpoints")
            if (phased) assertTrue(level.entities.single { it.kind.boss }.x / (level.widthTiles * Config.TILE) - checkpoints.last() < 0.05f, "${s.id}: the last flag is at the arena")
            val seconds = level.widthTiles * Config.TILE / Config.RUN_SPEED / Config.TICKS_PER_SECOND
            assertTrue(seconds in 60f..90f, "${s.id}: ${level.widthTiles} tiles = $seconds s")
        }
    }

    /** What is wrong with a stage run that ended in [phase] after [ticks] (#90), or null: it must finish, in 60 to 90 s. */
    private fun stageLengthProblem(id: String, phase: Phase, ticks: Int): String? = when {
        phase != Phase.FINISHED -> "$id: the autopilot didn't finish ($phase after $ticks ticks)"
        ticks !in 60 * 60..90 * 60 -> "$id: the autopilot took $ticks ticks, outside 60-90 s"
        else -> null
    }

    @Test
    fun `the autopilot finishes every world stage in 60 to 90 seconds (#90)`() {
        // The autopilot runs flat out and never dies, so a person takes longer: no stage may run
        // past 90 s even for it (wind, quicksand and boss fights slow a run past its length).
        val bad = worldStages.parallelStream().map { s ->
            val game = Game.stage(s.id)
            val bot = Autopilot()
            var ticks = 0
            while (ticks < 60 * 60 * 3 && game.phase != Phase.FINISHED && game.phase != Phase.GAME_OVER) {
                game.step(bot.decide(game))
                ticks++
            }
            stageLengthProblem(s.id, game.phase, ticks)
        }.toList().filterNotNull()
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
        // The check has teeth: a run that ends in a game over inside 60-90 s is no finish.
        assertTrue(stageLengthProblem("x", Phase.GAME_OVER, 75 * 60) != null)
        assertTrue(stageLengthProblem("x", Phase.FINISHED, 95 * 60) != null)
        assertEquals(null, stageLengthProblem("x", Phase.FINISHED, 75 * 60))
    }

    /** Endless (or Zen) [level]'s chunk names from 1 to [count], built far enough. */
    private fun endlessNames(level: Level, count: Int): List<String> {
        level.buildTo(Config.TILE * 40 * (count + 10f))
        return level.chunkStarts.drop(1).take(count).map { it.second }
    }

    @Test
    fun `Zen keeps the Endless mix it always had, with no hard ramp`() {
        // Zen's speed never climbs and it is the gentle mode, so it gets none of #87's ramp: every
        // chunk is the plain pick from the seed and its index, as before polish P3.
        for (seed in 1L..30L) {
            val legacy = (1..200).map { i ->
                val allowed = content.endlessPool.filter { it.difficulty <= minOf(3, 1 + i / 8) }
                allowed[Rng(seed * 31 + i * 0x2545F4914F6CDD1DL).nextInt(allowed.size)].name
            }
            assertEquals(legacy, endlessNames(Game.zen(seed).level, 200), "Zen seed $seed")
        }
        // Endless does ramp: past the ramp's start its mix leaves the plain picks.
        val endless = endlessNames(Game.endless(1).level, 200)
        val plain = endlessNames(content.endlessLevel(1, ramp = false), 200)
        assertTrue(endless.subList(0, Content.HARD_RAMP_FROM - 1) == plain.subList(0, Content.HARD_RAMP_FROM - 1) && endless != plain)
    }

    @Test
    fun `on Endless's hard ramp no chunk comes twice in a row`() {
        for (seed in 1L..50L) {
            val names = endlessNames(content.endlessLevel(seed), 200)
            val repeats = (Content.HARD_RAMP_FROM until names.size).filter { names[it] == names[it - 1] }
            assertTrue(repeats.isEmpty(), "seed $seed repeats at ${repeats.map { it + 1 }}: ${repeats.map { names[it] }}")
        }
    }

    @Test
    fun `the hard share climbs one 120th a chunk from chunk 16 and tops out at 75 percent at chunk 106`() {
        assertEquals(0f, Content.hardShare(Content.HARD_RAMP_FROM - 1))
        assertEquals(0f, Content.hardShare(Content.HARD_RAMP_FROM))
        assertEquals(1f / Content.HARD_RAMP_CHUNKS, Content.hardShare(Content.HARD_RAMP_FROM + 1))
        assertTrue(Content.hardShare(105) < Content.HARD_SHARE_MAX)
        assertEquals(Content.HARD_SHARE_MAX, Content.hardShare(106))
        assertEquals(Content.HARD_SHARE_MAX, Content.hardShare(500))
    }

    @Test
    fun `Endless keeps getting harder after its speed tops out (#87)`() {
        // The chunks of 50 Endless runs, by index: the mix later on is harder than earlier, and
        // still climbing well past two minutes (about chunk 80), not flat once d2 is allowed.
        val seeds = (1L..50L)
        val runs = seeds.map { seed ->
            val level = content.endlessLevel(seed)
            level.buildTo(Config.TILE * 40 * 200f)
            level.chunkStarts.map { content.chunk(it.second).difficulty }
        }
        fun mean(from: Int, to: Int) = runs.flatMap { it.subList(from, to + 1) }.average()
        val early = mean(10, 30)
        val mid = mean(40, 60)
        val late = mean(120, 140)
        assertTrue(mid > early, "chunks 40-60 average d=$mid, chunks 10-30 d=$early")
        assertTrue(late > mid + 0.2, "chunks 120-140 average d=$late, chunks 40-60 d=$mid")
        // The first chunks are exactly as before (the easy opening, and the daily's rule, unchanged).
        val legacy = seeds.map { seed ->
            (1 until Content.HARD_RAMP_FROM).map { i ->
                val allowed = content.endlessPool.filter { it.difficulty <= minOf(3, 1 + i / 8) }
                allowed[Rng(seed * 31 + i * 0x2545F4914F6CDD1DL).nextInt(allowed.size)].difficulty
            }
        }
        assertEquals(legacy, runs.map { it.subList(1, Content.HARD_RAMP_FROM) })
    }

    @Test
    fun `every training stage has three big coins, so it can earn all three stars, and the autopilot finishes it`() {
        val training = content.stages.filter { it.id.startsWith("0-") }
        assertEquals(listOf("0-1", "0-2", "0-3"), training.map { it.id })
        for (s in training) {
            assertEquals(3, content.levelFor(s).entities.count { it.kind == EntityKind.BIG_COIN }, s.id)
            val game = Game.stage(s.id)
            playOut(game)
            val r = game.result
            assertTrue(r != null && r.deaths == 0, "${s.id}: ${game.phase} ${r?.deaths}")
        }
    }

    @Test
    fun `every world stage can be finished by the autopilot without a death, bosses included`() {
        val failures = worldStages.parallelStream().map { s ->
            val game = Game.stage(s.id)
            val rec = playOut(game)
            val r = game.result
            when {
                r == null -> "${s.id} not finished: ${game.phase}\n${AsciiRenderer.render(game)}\n${rec.replay().encode().take(400)}"
                r.deaths > 0 -> "${s.id}: ${r.deaths} deaths"
                game.level.entities.any { it.kind.boss && !game.isDefeated(it) } -> "${s.id}: boss not beaten"
                else -> null
            }
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), failures.joinToString("\n\n"))
    }

    @Test
    fun `every big coin in a stage can be reached`() {
        // Each big-coin chunk on its own: the autopilot doesn't chase coins, so check reach by
        // trying, for each big coin, every action at every tick of the approach until one gets it.
        for (chunk in content.chunks.values.filter { c -> c.entities.any { it.kind == EntityKind.BIG_COIN } }) {
            val level = content.stitched(listOf(content.chunk("start"), chunk, content.chunk("finish")))
            val game = Game.custom(level).also { it.step(Input.JUMP) }
            assertTrue(collectsABigCoin(game), "no way found to the big coin in ${chunk.name}")
        }
    }

    private fun collectsABigCoin(start: Game): Boolean {
        val bot = Autopilot()
        val g = start.copy()
        repeat(60 * 20) {
            for (action in Autopilot.ACTIONS) {
                val t = g.copy()
                for (i in action) t.step(i)
                repeat(120) { t.step(Input.NONE) }
                if (t.bigCoinsCollected > 0) return true
            }
            g.step(bot.decide(g))
            if (g.phase != Phase.RUNNING) return g.bigCoinsCollected > 0
        }
        return false
    }

    @Test
    fun `seed pouches and power-ups sit where a runner picks them up`() {
        // Directly on something you can stand on: a runner can't miss them by mistake.
        val bad = content.chunks.values.flatMap { c ->
            c.entities.filter { it.kind == EntityKind.SEEDS || it.kind.powerUp }
                .filter { e -> e.row == 0 || !c.tile(e.col, e.row - 1).standable }
                .map { "${c.name}: ${it.kind} at column ${it.col}, row ${it.row}" }
        }
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
    }

    @Test
    fun `bad level text is rejected with a clear message`() {
        assertFailsWith<IllegalArgumentException> { Content.parse("=== a\n#;#\n", "") }.also {
            assertTrue("unknown ';'" in it.message!!)
        }
        assertFailsWith<IllegalArgumentException> { Content.parse("=== a\n###\n##\n", "") }
        assertFailsWith<IllegalArgumentException> { Content.parse("=== a\n###\n", "=== 1-1 x\na nope\n") }
        assertFailsWith<IllegalArgumentException> { Content.parse("=== a\n#\n=== a\n#\n", "") }
    }

    // ------------------------------------------------------------------ rides (batch 31)

    // The stages' ride chunks. The credits flight's one long glide (batch 40) runs over many chunks; CreditsTest covers it (flat ground all the way, nothing on it).
    private val rideChunks get() = content.chunks.values.filter { c -> !c.name.startsWith(Credits.SECTION_PREFIX) && c.entities.any { it.kind.ride != null } }

    /** The beat of each timed thing a ride chunk may hold: arriving at every tick of the longest covers them all. */
    private val periods = mapOf(
        EntityKind.FLYER to Config.FLYER_PERIOD, EntityKind.HOVERER to Config.HOVER_PERIOD, EntityKind.SAW_MOVING to Config.SAW_PERIOD,
        EntityKind.MOVER_H to Config.MOVER_PERIOD, EntityKind.MOVER_V to Config.MOVER_PERIOD, EntityKind.CRUSHER to Config.CRUSHER_PERIOD,
        EntityKind.MACE to Config.MACE_PERIOD, EntityKind.FIRE_SPOUT to Config.SPOUT_PERIOD,
    )

    @Test
    fun `every ride chunk is cleared flawlessly by the autopilot whenever it arrives, riding all the way`() {
        val start = content.chunk("start")
        val finish = content.chunk("finish")
        assertEquals(
            setOf("glider_cliffs", "bubble_lookout", "board_slope", "cart_canyon", "cart_magma", "glider_isles", "bubble_storm", "cart_rooftops", "glider_neon"),
            rideChunks.map { it.name }.toSet(),
        )
        val runs = rideChunks.flatMap { chunk ->
            val period = chunk.entities.mapNotNull { periods[it.kind] }.maxOrNull() ?: 1
            (0 until period).map { chunk to it }
        }
        val failures = runs.parallelStream().map { (chunk, tick) ->
            val game = Game.custom(Level.of(listOf(start, chunk, finish)), startTick = tick)
            val bot = Autopilot()
            val rode = HashSet<RideKind>()
            var n = 0
            while (n++ < 60 * 60 && game.phase != Phase.FINISHED && game.phase != Phase.GAME_OVER) {
                game.step(bot.decide(game))
                game.ride?.let { rode += it }
            }
            val r = game.result
            val kind = chunk.entities.firstNotNullOf { it.kind.ride }
            when {
                r == null -> "${chunk.name} at tick $tick: not finished (${game.phase})\n${AsciiRenderer.render(game)}"
                !r.flawless -> "${chunk.name} at tick $tick: ${r.heartsLost} hits, ${r.deaths} deaths"
                rode != setOf(kind) -> "${chunk.name} at tick $tick: rode $rode"
                else -> null
            }
        }.toList().filterNotNull()
        assertTrue(runs.size > 100, "${runs.size} runs")
        assertTrue(failures.isEmpty(), failures.joinToString("\n\n"))
    }

    /** What is wrong with each ride's landing window in [chunk]: anything but flat, open ground (coins are fine). */
    private fun landingProblems(chunk: Chunk): List<String> {
        val out = ArrayList<String>()
        for (end in chunk.entities.filter { it.kind == EntityKind.RIDE_END }) {
            val ride = chunk.entities.filter { it.kind.ride != null && it.col < end.col }.maxBy { it.col }.kind.ride!!
            val last = end.col + TestLevels.landingWindow(ride)
            if (last >= chunk.width) out += "${chunk.name}: the $ride's landing window runs to column $last, past the chunk"
            for (c in end.col..minOf(last, chunk.width - 1)) {
                if (chunk.tile(c, 0) != Tile.SOLID || chunk.tile(c, 1) != Tile.SOLID) out += "${chunk.name}: no ground at column $c, in the $ride's landing window"
                for (r in 2 until Config.VIEW_ROWS) if (chunk.tile(c, r) != Tile.EMPTY) out += "${chunk.name}: ${chunk.tile(c, r)} at column $c row $r, in the $ride's landing window"
                for (e in chunk.entities) if (c in e.col until e.col + e.tiles && e.kind != EntityKind.COIN && !e.kind.marker) out += "${chunk.name}: ${e.kind} at column $c, in the $ride's landing window"
            }
        }
        return out
    }

    @Test
    fun `every ride ends on safe ground, with nothing in its landing window`() {
        assertEquals(emptyList(), rideChunks.flatMap(::landingProblems))
        assertEquals(rideChunks.size, rideChunks.sumOf { c -> c.entities.count { it.kind == EntityKind.RIDE_END } }, "one end per ride")
        // The check has teeth: spikes, a pit, or a saw put where a glider comes down are caught.
        val chunk = content.chunk("glider_cliffs")
        val end = chunk.entities.single { it.kind == EntityKind.RIDE_END }.col
        val rows = (Config.VIEW_ROWS - 1 downTo 0).map { r -> String(CharArray(chunk.width) { c -> cellOf(chunk, c, r) }) }
        fun put(col: Int, row: Int, ch: Char) = Chunk.parse(chunk.name, 2, emptySet(), rows.mapIndexed { i, s ->
            if (i == rows.size - 1 - row) s.substring(0, col) + ch + s.substring(col + 1) else s
        })
        assertEquals(emptyList(), landingProblems(put(end + 1, 4, 'o')), "a coin is fine")
        assertTrue(landingProblems(put(end + 8, 2, '^')).isNotEmpty(), "spikes 8 columns on are caught")
        assertTrue(landingProblems(put(end + 9, 1, '.')).isNotEmpty(), "a hole is caught")
        assertTrue(landingProblems(put(end + 5, 4, 'X')).isNotEmpty(), "a saw is caught")
        assertTrue(TestLevels.landingWindow(RideKind.GLIDER) >= 12, "a glider at the top comes down about ten tiles on")
    }

    @Test
    fun `no ride passes an updraft, spring or speed strip, which a ride ignores`() {
        val ignored = setOf(Tile.UPDRAFT, Tile.SPRING, Tile.BOOST, Tile.CLOUD)
        val bad = rideChunks.flatMap { chunk ->
            val start = chunk.entities.filter { it.kind.ride != null }.minOf { it.col }
            val end = chunk.entities.filter { it.kind == EntityKind.RIDE_END }.maxOf { it.col }
            (start..end).flatMap { c ->
                (0 until Config.VIEW_ROWS).mapNotNull { r -> chunk.tile(c, r).takeIf { it in ignored }?.let { "${chunk.name}: $it at column $c row $r" } }
            }
        }
        assertEquals(emptyList(), bad)
    }

    @Test
    fun `every ride starts gently, on ground, with plain riding before anything to react to`() {
        val intro = 6
        val bad = rideChunks.flatMap { chunk ->
            chunk.entities.filter { it.kind.ride != null }.flatMap { m ->
                (m.col until m.col + intro).mapNotNull { c ->
                    when {
                        !chunk.tile(c, m.row - 1).standable -> "${chunk.name}: no ground under column $c"
                        (m.row until Config.VIEW_ROWS).any { chunk.tile(c, it) != Tile.EMPTY } -> "${chunk.name}: something in the way at column $c"
                        chunk.entities.any { e -> c in e.col until e.col + e.tiles && e.kind != EntityKind.COIN && e !== m } -> "${chunk.name}: a thing at column $c"
                        else -> null
                    }
                }
            }
        }
        assertEquals(emptyList(), bad)
    }

    /** Each ride in [level] that runs into a dark stretch, its landing window included. */
    private fun ridesInTheDark(level: Level, id: String): List<String> = level.rides.mapNotNull { r ->
        val last = (Level.col(r.to) + TestLevels.landingWindow(r.kind) + 1) * Config.TILE
        level.sections.firstOrNull { it.kind == SectionKind.DARK && it.from < last && r.from < it.to }?.let { "$id: the ${r.kind} ride at ${r.from} meets the dark at ${it.from}" }
    }

    @Test
    fun `no ride runs in the dark, landing window and all`() {
        assertEquals(emptyList(), content.stages.flatMap { ridesInTheDark(content.levelFor(it), it.id) })
        // The check has teeth: a glider inside a dark stretch, and one whose landing runs into it, are caught.
        val glider = content.chunk("glider_neon")
        val end = glider.entities.single { it.kind == EntityKind.RIDE_END }.col
        val rows = (Config.VIEW_ROWS - 1 downTo 0).map { r -> String(CharArray(glider.width) { c -> cellOf(glider, c, r) }) }
        // The same glider with darkness starting 8 columns past its end, inside its landing window.
        val darkLanding = Chunk.parse("dark_landing", 2, emptySet(), rows.mapIndexed { i, s ->
            if (i == rows.size - 3) s.substring(0, end + 8) + 'D' + s.substring(end + 9) else s
        })
        fun bad(vararg chunks: Chunk) = ridesInTheDark(Level.of(chunks.toList()), "test")
        val (start, finish, darkRoofs, lampsOut) = listOf("start", "finish", "dark_roofs", "lamps_out").map(content::chunk)
        assertTrue(bad(start, darkRoofs, glider, lampsOut, finish).isNotEmpty(), "a ride inside the dark")
        assertTrue(bad(start, darkLanding, lampsOut, finish).isNotEmpty(), "dark in a ride's landing window")
        assertEquals(emptyList(), bad(start, darkRoofs, lampsOut, glider, finish))
        assertEquals(emptyList(), bad(start, glider, darkRoofs, lampsOut, finish), "dark just past the landing window is fine")
    }

    @Test
    fun `the rides sit in their stages, no checkpoint inside one, none in Endless, training or a boss stage`() {
        val expected = mapOf(
            "1-3" to listOf(RideKind.GLIDER), "1-4" to listOf(RideKind.BUBBLE), "3-1" to listOf(RideKind.BOARD),
            "4-3" to listOf(RideKind.CART), "5-4" to listOf(RideKind.CART),
            "6-2" to listOf(RideKind.GLIDER), "6-4" to listOf(RideKind.BUBBLE), "7-2" to listOf(RideKind.CART), "7-4" to listOf(RideKind.GLIDER),
        )
        for (s in content.stages) {
            val level = content.levelFor(s)
            assertEquals(expected[s.id] ?: emptyList(), level.rides.map { it.kind }, s.id)
            for (r in level.rides) {
                assertTrue(r.to.isFinite(), "${s.id}: the $r ends")
                assertTrue(level.entities.none { it.kind == EntityKind.CHECKPOINT && it.x in r }, "${s.id}: a checkpoint inside $r")
            }
        }
        assertTrue(content.endlessPool.none { c -> c.entities.any { it.kind.ride != null || it.kind == EntityKind.RIDE_END } })
        assertTrue(content.remixPool.values.flatten().none { c -> c.entities.any { it.kind.ride != null || it.kind == EntityKind.RIDE_END } }, "no ride in a remix")
    }

    @Test
    fun `endless levels depend only on the seed, not on who builds them`() {
        val a = content.endlessLevel(9)
        val b = content.endlessLevel(9)
        a.buildTo(20_000f)
        // b is built in small steps, as look-ahead copies would.
        var x = 0f
        while (x < 20_000f) { b.buildTo(x); x += 37f }
        assertEquals(a.chunkStarts.take(b.chunkStarts.size), b.chunkStarts)
        assertTrue(content.endlessLevel(10).also { it.buildTo(20_000f) }.chunkStarts != a.chunkStarts)
    }

    // ------------------------------------------------------------------ the coral reef (batch 37)

    /** The reef's new things in a level: water, currents, air bubbles, jellyfish and pufferfish. */
    private fun reefThings(level: Level): Set<String> {
        val tiles = (0 until level.widthTiles).flatMap { c -> (0 until Config.VIEW_ROWS).map { r -> level.tile(c, r) } }.toSet()
        val kinds = level.entities.map { it.kind }.toSet()
        return buildSet {
            if (level.wet) add("water")
            if (Tile.CURRENT_BACK in tiles || Tile.CURRENT_FORWARD in tiles) add("current")
            if (EntityKind.AIR_BUBBLE in kinds) add("bubble")
            if (EntityKind.JELLYFISH in kinds) add("jelly")
            if (EntityKind.PUFFER in kinds) add("puffer")
        }
    }

    private val reefChunks = listOf(
        "reef_shallows", "coral_heads", "coral_hops", "tide_pools", "bc_coral", "swim_intro", "current_intro", "bubble_intro",
        "jelly_intro", "puffer_intro", "jelly_garden", "puffer_reef", "current_jellies", "coral_arch", "bubble_wall",
        "bc_jelly", "bc_bubble", "bc_grotto", "urchin_lane", "jelly_curtain", "shell_hops", "reef_steps", "coral_gap", "crab_arena",
    )

    @Test
    fun `World 8 brings the coral reef, none of it in Endless`() {
        val used = content.stages.filter { it.id.startsWith("8-") }.flatMap { it.chunks }.toSet()
        assertTrue(used.containsAll(reefChunks), "unused: ${reefChunks - used}")
        assertTrue(content.endlessPool.none { it.name in reefChunks }, content.endlessPool.filter { it.name in reefChunks }.toString())
        // Water, currents, air bubbles, jellyfish and pufferfish are only in the reef.
        for (s in (content.stages + content.bonus).filter { !it.id.startsWith("8-") }) {
            assertEquals(emptySet(), reefThings(content.levelFor(s)), s.id)
        }
        // Every regular reef stage mixes at least three of them, and each is in three stages or more.
        val regular = (1..4).map { "8-$it" }.associateWith { reefThings(content.levelFor(content.stage(it))) }
        for ((id, things) in regular) assertTrue(things.size >= 3, "$id: $things")
        for (thing in listOf("water", "current", "bubble", "jelly", "puffer")) {
            assertTrue(regular.values.count { thing in it } >= 3, "$thing in ${regular.filterValues { thing in it }.keys}")
        }
    }

    @Test
    fun `8-1 meets each reef thing alone and gently before its first checkpoint`() {
        val stage = content.stage("8-1")
        val firstCheckpoint = stage.chunks.indexOf("checkpoint")
        val gentle = mapOf("water" to "swim_intro", "current" to "current_intro", "bubble" to "bubble_intro", "jelly" to "jelly_intro", "puffer" to "puffer_intro")
        fun things(name: String) = reefThings(Level.of(listOf(content.chunk(name))))
        for ((thing, intro) in gentle) {
            val first = stage.chunks.indexOfFirst { thing in things(it) }
            assertEquals(intro, stage.chunks[first], "8-1's first $thing")
            assertTrue(first < firstCheckpoint, "$thing comes before the first checkpoint")
            val metBefore = stage.chunks.take(first).flatMap { things(it) }.toSet()
            // Each brings only its own thing new (the water is met first, in swim_intro).
            assertEquals(setOf(thing), things(intro) - metBefore, "$intro brings only the $thing new")
            assertTrue(content.chunk(intro).difficulty <= 1, "$intro is easy")
        }
        // The first swim carries a runner who does nothing through it, unhurt.
        val intro = Game.custom(Level.of(listOf("start", "swim_intro", "finish").map(content::chunk)))
        intro.step(Input.JUMP)
        var n = 0
        while (intro.phase == Phase.RUNNING && n++ < 60 * 30) intro.step(Input.NONE)
        assertEquals(Phase.FINISHED, intro.phase)
        assertTrue(intro.result!!.flawless)
    }

    /** How far past a water section's end a swimmer who left it at the surface, still climbing, may come down (plus a margin). */
    private val waterLanding: Int get() {
        val g = Config.GRAVITY
        val v = Config.SWIM_STROKE
        val fall = Config.WATER_SURFACE - Config.PLAYER_H / 2 - TestLevels.GROUND_TOP + v * v / (2 * g)
        val ticks = v / g + kotlin.math.sqrt(2 * fall / g)
        return Math.ceil((ticks * Config.RUN_SPEED * (1 + Config.CURRENT_SPEED / Config.RUN_SPEED) / Config.TILE).toDouble()).toInt() + 2
    }

    /**
     * What is wrong with the water sections in [chunk]: each closes inside the chunk; has a sea
     * floor under every column (nothing to fall into); keeps its terrain under the surface; and ends
     * over flat sand with nothing on it but coins for as far as a swimmer leaving it can still be
     * coming down ([waterLanding]). Currents, air bubbles, jellyfish and pufferfish are only in the
     * water, and nothing else (no checkpoint, ride, flood, chase or darkness) shares it.
     */
    private fun waterProblems(chunk: Chunk): List<String> {
        val out = ArrayList<String>()
        val level = Level.of(listOf(chunk))
        val t = Config.TILE
        val surfaceRow = (Config.WATER_SURFACE / t).toInt()
        val water = level.sections.filter { it.kind == SectionKind.WATER }
        fun wet(c: Int) = water.any { (c + 0.5f) * t in it }
        for (s in water) {
            if (!s.to.isFinite()) { out += "${chunk.name}: the water from ${s.from} never ends in the chunk"; continue }
            val from = Level.col(s.from)
            val to = Level.col(s.to)
            for (c in from until to) {
                if (!chunk.tile(c, 0).standable && !chunk.tile(c, 1).standable) out += "${chunk.name}: no sea floor at column $c"
                for (r in surfaceRow until Config.VIEW_ROWS) if (chunk.tile(c, r) != Tile.EMPTY) out += "${chunk.name}: ${chunk.tile(c, r)} over the surface at column $c row $r"
            }
            val last = to + waterLanding
            if (last >= chunk.width) out += "${chunk.name}: the water's landing runs to column $last, past the chunk"
            for (c in to..minOf(last, chunk.width - 1)) {
                if (chunk.tile(c, 0) != Tile.SOLID || chunk.tile(c, 1) != Tile.SOLID) out += "${chunk.name}: no sand at column $c, where a swimmer leaving the water lands"
                for (r in 2 until Config.VIEW_ROWS) if (chunk.tile(c, r) != Tile.EMPTY) out += "${chunk.name}: ${chunk.tile(c, r)} at column $c row $r, where a swimmer lands"
                for (e in chunk.entities) if (c in e.col until e.col + e.tiles && e.kind != EntityKind.COIN && !e.kind.marker) out += "${chunk.name}: ${e.kind} at column $c, where a swimmer lands"
            }
            for (other in level.sections.filter { it.kind != SectionKind.WATER }) if (other.from < s.to && s.from < other.to) out += "${chunk.name}: a ${other.kind} shares the water"
        }
        for (c in 0 until chunk.width) for (r in 0 until Config.VIEW_ROWS) {
            val tile = chunk.tile(c, r)
            if ((tile == Tile.CURRENT_BACK || tile == Tile.CURRENT_FORWARD) && !wet(c)) out += "${chunk.name}: a current out of the water at column $c"
        }
        for (e in chunk.entities) {
            val sea = e.kind == EntityKind.AIR_BUBBLE || e.kind == EntityKind.JELLYFISH || e.kind == EntityKind.PUFFER
            if (sea && !wet(e.col)) out += "${chunk.name}: a ${e.kind} out of the water at column ${e.col}"
            if ((e.kind == EntityKind.CHECKPOINT || e.kind.ride != null || e.kind.boss) && wet(e.col)) out += "${chunk.name}: a ${e.kind} in the water at column ${e.col}"
        }
        return out
    }

    @Test
    fun `every water section has a sea floor, stays under its surface, closes in its chunk and ends over plain sand`() {
        val wet = content.chunks.values.filter { c -> c.entities.any { it.kind == EntityKind.WATER } }
        assertTrue(wet.size >= 15, wet.map { it.name }.toString())
        assertEquals(emptyList(), content.chunks.values.flatMap(::waterProblems))
        assertTrue(waterLanding in 8..14, "a swimmer leaving at the surface comes down within $waterLanding columns")
        // No water in a boss arena: the crab is fought on foot.
        assertTrue(reefThings(Level.of(listOf(content.chunk("crab_arena")))).isEmpty())
        // The check has teeth.
        fun bad(vararg rows: String) = waterProblems(Chunk.parse("bad", 2, emptySet(), rows.map { it.padEnd(44, '.') }))
        val sand = "#".repeat(44)
        assertEquals(emptyList(), bad("..$......@.....x....*...!...............", sand, sand))
        assertTrue(bad("..$......................................", sand, sand).any { "never ends" in it })
        assertTrue(bad("..$.....................!................", "#####...################################", "#####...################################").any { "no sea floor" in it })
        assertTrue(bad("..$.....................!.....^..........", sand, sand).any { "where a swimmer lands" in it })
        assertTrue(bad("........@.......$.......!................", sand, sand).any { "out of the water" in it })
        assertTrue(bad("..$....K................!................", sand, sand).any { "CHECKPOINT in the water" in it })
        assertTrue(bad("..$...D.................!................", sand, sand).any { "shares the water" in it })
        assertTrue(bad("..$.....................!.....))).........", sand, sand).any { "current out of the water" in it })
        val tall = (0 until 12).map { r -> if (r == 0) "......#" else "." }
        assertTrue(bad(*(tall + "..$.....................!................" + sand + sand).toTypedArray()).any { "over the surface" in it })
    }

    @Test
    fun `no ride crosses water, its landing window included`() {
        for (s in content.stages + content.bonus) {
            val level = content.levelFor(s)
            for (r in level.rides) {
                val last = (Level.col(r.to) + TestLevels.landingWindow(r.kind) + 1) * Config.TILE
                assertTrue(level.sections.none { it.kind == SectionKind.WATER && it.from < last && r.from < it.to }, "${s.id}: the ${r.kind} ride meets water")
            }
        }
    }

    @Test
    fun `the arena check catches a crab pool where a coral chunk lands or a snap passes, and a pouch by a chunk`() {
        val arena = content.chunk("crab_arena")
        val rows = (Config.VIEW_ROWS - 1 downTo 0).map { r -> String(CharArray(arena.width) { c -> cellOf(arena, c, r) }) }
        assertEquals(emptyList(), arenaProblems(Chunk.parse("crab_arena", 3, emptySet(), rows)), "the rebuilt arena itself passes")
        fun dug(col: Int) = Chunk.parse("crab_arena", 3, emptySet(), rows.mapIndexed { i, row ->
            if (i >= rows.size - 2) row.substring(0, col) + ".." + row.substring(col + 2) else row
        })
        val corals = landings(arena).filter { it.what == "coral" }
        for (lap in listOf(1, 3)) {
            val col = (corals.first { it.lap == lap }.from / Config.TILE).toInt()
            assertTrue(arenaProblems(dug(col)).any { "a coral" in it && "by gap $col.." in it }, "a pool where a lap-$lap chunk lands is caught")
            for (ch in listOf('a', 'r')) {
                val dropped = Chunk.parse("crab_arena", 3, emptySet(), rows.mapIndexed { i, row ->
                    if (i == rows.size - 3) row.substring(0, col) + ch + row.substring(col + 1) else row
                })
                assertTrue(arenaProblems(dropped).any { "pickup at column $col is by a coral" in it }, "a '$ch' where a lap-$lap chunk lands is caught")
            }
        }
        // Where a snap passes the runner, a pool (a hop over a snap there would be a jump over the pool too).
        val boss = arena.entities.single { it.kind == EntityKind.CRAB }
        val start = boss.col * Config.TILE + Config.TILE / 2 - Config.BOSS_LEAD
        for (s in ringPasses(arena).filter { it.lap == 1 }.take(3)) {
            val col = ((start + Config.RUN_SPEED * (s.from + s.to) / 2) / Config.TILE).toInt()
            assertTrue(arenaProblems(dug(col)).any { "as the" in it }, "a pool where the beat-${s.beat} shot passes is caught")
        }
    }

    @Test
    fun `every reef stage is cleared by the autopilot without a hit, the crab beaten`() {
        val failures = (listOf("8-1", "8-2", "8-3", "8-4", "8-5")).parallelStream().map { id ->
            val game = Game.stage(id)
            val rec = playOut(game)
            val r = game.result
            when {
                r == null -> "$id not finished: ${game.phase}\n${AsciiRenderer.render(game)}\n${rec.replay().encode().take(400)}"
                !r.flawless -> "$id: ${r.heartsLost} hits, ${r.deaths} deaths"
                game.level.entities.any { it.kind.boss && !game.isDefeated(it) } -> "$id: boss not beaten"
                else -> null
            }
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), failures.joinToString("\n\n"))
    }

    @Test
    fun `World 8 writes only its own share of the level-text characters`() {
        // The last free printable characters were shared out between Worlds 8-10 (issue #114).
        val reef = mapOf(
            '$' to "WATER", '(' to "CURRENT_BACK", ')' to "CURRENT_FORWARD", '@' to "AIR_BUBBLE", 'x' to "JELLYFISH", '*' to "PUFFER", '8' to "CRAB",
        )
        val all = Tile.entries.associate { it.ch to it.name } + EntityKind.entries.associate { it.ch to it.name }
        for ((ch, name) in reef) assertEquals(name, all[ch], "'$ch'")
        // World 10's characters are World 10's alone (batch 39), and the comment marker ';' stays free (World 9's are checked in its own test).
        for (ch in "[]:'\"<,\\`/") assertTrue(all[ch] == null || all[ch] in clockwork, "'$ch' is taken by ${all[ch]}, not World 10")
        assertTrue(';' !in all, "the comment marker stays free")
    }

    // ------------------------------------------------------------------ the Moon (batch 38)

    /** The Moon's new things in a level: low gravity, fuel cans, meteors and rovers. */
    private fun moonThings(level: Level): Set<String> {
        val kinds = level.entities.map { it.kind }.toSet()
        return buildSet {
            if (level.lowGravity) add("low gravity")
            if (EntityKind.FUEL in kinds) add("fuel")
            if (EntityKind.METEOR in kinds) add("meteor")
            if (EntityKind.ROVER in kinds) add("rover")
        }
    }

    private fun moonChunkThings(name: String) = moonThings(Level.of(listOf(content.chunk(name)))) - "low gravity"

    @Test
    fun `World 9 brings the Moon, none of it in Endless`() {
        val moon = content.stages.filter { it.id.startsWith("9-") }
        assertEquals(listOf("9-1", "9-2", "9-3", "9-4", "9-5"), moon.map { it.id })
        assertTrue(moon.all { it.lowGravity })
        assertTrue(content.endlessPool.none { it.name in content.lowGravityChunks }, content.endlessPool.filter { it.name in content.lowGravityChunks }.toString())
        // Fuel, meteors, rovers and low gravity are only on the Moon (its bonus stage too).
        for (s in (content.stages + content.bonus).filter { !it.id.startsWith("9-") }) {
            assertEquals(emptySet(), moonThings(content.levelFor(s)), s.id)
        }
        // Every regular Moon stage mixes all of them; the UFO's stage has meteors and rovers before its arena.
        for (id in (1..4).map { "9-$it" }) {
            assertEquals(setOf("low gravity", "fuel", "meteor", "rover"), moonThings(content.levelFor(content.stage(id))), id)
        }
        assertTrue(setOf("meteor", "rover").all { it in moonThings(content.levelFor(content.stage("9-5"))) })
        // The Moon's own chunks are the Moon's only: none is used on Earth.
        assertTrue(content.lowGravityChunks.size >= 25, "${content.lowGravityChunks}")
        assertTrue("ufo_arena" in content.lowGravityChunks && "crater_hops" in content.lowGravityChunks)
    }

    @Test
    fun `9-1 meets each Moon thing alone and gently before its first checkpoint`() {
        val stage = content.stage("9-1")
        val firstCheckpoint = stage.chunks.indexOf("checkpoint")
        val gentle = mapOf("fuel" to "fuel_intro", "meteor" to "meteor_intro", "rover" to "rover_intro")
        for ((thing, intro) in gentle) {
            val first = stage.chunks.indexOfFirst { thing in moonChunkThings(it) }
            assertEquals(intro, stage.chunks[first], "9-1's first $thing")
            assertTrue(first < firstCheckpoint, "$thing comes before the first checkpoint")
            assertEquals(setOf(thing), moonChunkThings(intro), "$intro brings only the $thing")
            assertTrue(content.chunk(intro).difficulty <= 1, "$intro is easy")
        }
        // The floaty jumps come first: a flat walk under a high coin arc, then one crater, before anything else.
        assertEquals(listOf("start", "flat", "moon_walk", "crater_intro"), stage.chunks.take(4))
        assertTrue(moonChunkThings("moon_walk").isEmpty() && moonChunkThings("crater_intro").isEmpty())
    }

    @Test
    fun `nothing on the Moon throws you out of the sky, and every fuel can has open sky over it`() {
        // No springs, bouncy clouds or updrafts on the Moon: under its low gravity they would throw
        // the bird far out of the top of the level. Nor water, rides, wind, ice or speed strips (its
        // chunks are tried at a stage's paces only: ObstaclesTest.MOON_SPEEDS).
        val banned = setOf(Tile.SPRING, Tile.BOOST, Tile.CLOUD, Tile.UPDRAFT, Tile.WIND_BACK, Tile.WIND_FORWARD, Tile.ICE, Tile.CURRENT_BACK, Tile.CURRENT_FORWARD)
        for (name in content.lowGravityChunks) {
            val c = content.chunk(name)
            for (col in 0 until c.width) for (r in 0 until Config.VIEW_ROWS) assertTrue(c.tile(col, r) !in banned, "$name: ${c.tile(col, r)} at column $col")
            assertTrue(c.entities.none { it.kind.marker }, "$name has a section or ride marker")
        }
        // A fuel can fires you up about 7 tiles: nothing solid or spiky in the eight rows over it.
        fun fuelProblems(c: Chunk) = c.entities.filter { it.kind == EntityKind.FUEL }.flatMap { e ->
            (e.col - 1..e.col + 3).flatMap { col -> (e.row + 1..minOf(e.row + 8, Config.VIEW_ROWS - 1)).mapNotNull { r ->
                val tile = if (col in 0 until c.width) c.tile(col, r) else Tile.EMPTY
                if (tile.solid || tile == Tile.SPIKE_DOWN || tile == Tile.SPIKE_UP) "${c.name}: $tile over the fuel can at column ${e.col}" else null
            } }
        }
        val fuelled = content.chunks.values.filter { c -> c.entities.any { it.kind == EntityKind.FUEL } }
        assertTrue(fuelled.size >= 4, fuelled.map { it.name }.toString())
        assertEquals(emptyList(), fuelled.flatMap(::fuelProblems))
        // The check has teeth.
        assertTrue(fuelProblems(Chunk.parse("bad", 1, emptySet(), listOf("..vvv...", "........", "..+.....", "########"))).isNotEmpty())
    }

    @Test
    fun `a meteor's shadow warns for longer than any jump is in the air, so it is always seen before the jump that meets it`() {
        // A full moon jump is in the air about 62 ticks, a double jump about 100: every meteor's
        // fall (its growing shadow) is longer than the first, and the impact short.
        val level = Level.fromRows("#".repeat(300), "#".repeat(300)).also { it.addLowGravity() }
        val g = Game.custom(level).started()
        g.step(Input.JUMP)
        var air = 1
        repeat(40) { g.step(Input.JUMP); air++ }
        while (!g.player.onGround) { g.step(Input.NONE); air++ }
        assertTrue(Config.METEOR_WARN_TICKS > air, "a $air-tick jump against a ${Config.METEOR_WARN_TICKS}-tick warning")
        assertTrue(Config.METEOR_IMPACT_TICKS <= 30)
        val t = Config.TILE
        // A shower's spots fall in turn: no two neighbours in a row land together.
        for (c in content.chunks.values) {
            val spots = c.entities.filter { it.kind == EntityKind.METEOR }.sortedBy { it.col }
            for ((a, b) in spots.zipWithNext()) if (b.col - a.col <= 1 && a.row == b.row) {
                val ea = Entity(0, EntityKind.METEOR, a.col * t, a.row * t)
                val eb = Entity(1, EntityKind.METEOR, b.col * t, b.row * t)
                assertTrue((0 until Config.METEOR_PERIOD).none { Motion.meteorState(ea, it) == Motion.Meteor.IMPACT && Motion.meteorState(eb, it) == Motion.Meteor.IMPACT }, "${c.name}: ${a.col} and ${b.col} hit together")
            }
        }
    }


    @Test
    fun `every Moon chunk can be cleared by itself under low gravity, at every arrival`() {
        // The Moon's own chunks, alone between a start and a finish, in their own gravity (as remix lays them).
        val t = Config.TILE
        val names = content.lowGravityChunks.filter { content.chunk(it).entities.none { e -> e.kind.boss } }
        val cases = names.flatMap { n -> (0 until Config.METEOR_PERIOD step 20).map { n to it } }
        val failures = cases.parallelStream().map { (name, start) ->
            val level = content.stitched(listOf(content.chunk("start"), content.chunk(name), content.chunk("finish")))
            assertTrue(level.lowGravityAt(level.chunkStarts[1].first))
            val game = Game.custom(level, startTick = start)
            playOut(game, limit = 60 * 60)
            val r = game.result
            if (r != null && r.flawless) null else "$name arriving at $start: ${r ?: game.phase}"
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test
    fun `the arena check catches a crater where a probe lands, a ray passes or the beam drags, and a pouch by a probe`() {
        val t = Config.TILE
        val arena = content.chunk("ufo_arena")
        assertEquals(3, gapsIn(arena).size, "the UFO's arena has its craters")
        val rows = (Config.VIEW_ROWS - 1 downTo 0).map { r -> String(CharArray(arena.width) { c -> cellOf(arena, c, r) }) }
        assertEquals(emptyList(), arenaProblems(Chunk.parse("ufo_arena", 3, emptySet(), rows)), "the rebuilt arena itself passes")
        fun dug(col: Int) = Chunk.parse("ufo_arena", 3, emptySet(), rows.mapIndexed { i, row ->
            if (i >= rows.size - 2) row.substring(0, col) + ".." + row.substring(col + 2) else row
        })
        val probes = landings(arena).filter { it.what == "probe" }
        assertTrue(probes.size >= 6, "the probes are checked")
        for (lap in listOf(0, 1)) {
            val col = (probes.first { it.lap == lap }.from / t).toInt()
            assertTrue(arenaProblems(dug(col)).any { "a probe" in it && "by gap $col.." in it }, "a crater where a lap-$lap probe lands is caught")
            for (ch in listOf('a', 'r')) {
                val dropped = Chunk.parse("ufo_arena", 3, emptySet(), rows.mapIndexed { i, row -> if (i == rows.size - 3) row.substring(0, col) + ch + row.substring(col + 1) else row })
                assertTrue(arenaProblems(dropped).any { "pickup at column $col is by a probe" in it }, "a '$ch' where a lap-$lap probe lands is caught")
            }
        }
        // A crater just past a beam (a jump begun in its drag) is caught.
        val beams = landings(arena).filter { it.what == "beam" }
        assertTrue(beams.size >= 2, "the beams are checked")
        val beamCol = (beams.first().to / t).toInt() + 3
        assertTrue(arenaProblems(dug(beamCol)).any { "a beam" in it }, "a crater three tiles past a beam is caught")
        // Where a ray passes the runner, a crater.
        val rays = ringPasses(arena).filter { it.what == "ray" }
        assertTrue(rays.size >= 6, "the rays are checked")
        val (run, _) = runner(arena)
        for (s in rays.filter { it.lap == 1 }.take(2)) {
            val col = (run.x((s.from + s.to) / 2) / t).toInt()
            assertTrue(arenaProblems(dug(col)).any { "as the ray" in it }, "a crater where the beat-${s.beat} ray passes is caught")
        }
        // The runner model has teeth: the beam really holds him back (later fight ticks for the same place).
        assertTrue(run.x(400) < run.start + Config.RUN_SPEED * 400 - 10f, "the beam drags him")
    }

    /**
     * How far past a gap or a step up a jump forced there can come down on the Moon: a held jump
     * carries about 8 tiles there (6 on Earth), so a meteor that close could land as he does.
     */
    private val MOON_LANDING = 9

    @Test
    fun `no meteor stands where a forced jump comes down on the Moon, across the joins of every stage too`() {
        // A runner can't pick where such a jump lands (the lightning rule, at the Moon's length):
        // a meteor there could fall on him as he lands, at some arrivals, with nothing to do about it.
        fun meteors(c: Chunk) = lightningOnForcedLandings(c.name, c.width, c::tile, c.entities.filter { it.kind == EntityKind.METEOR }.map { it.col to it.row }, MOON_LANDING)
        val moon = content.chunks.values.filter { c -> c.entities.any { it.kind == EntityKind.METEOR } }
        assertTrue(moon.size >= 5, moon.map { it.name }.toString())
        assertEquals(emptyList(), moon.flatMap(::meteors).map { it.replace("lightning", "meteor") })
        var checked = 0
        for (s in (content.stages + content.bonus).filter { it.lowGravity }) {
            val level = content.levelFor(s)
            val spots = level.entities.filter { it.kind == EntityKind.METEOR }.map { Level.col(it.x) to Level.row(it.y) }
            checked += spots.size
            assertEquals(emptyList(), lightningOnForcedLandings(s.id, level.widthTiles, level::tile, spots, MOON_LANDING))
        }
        assertTrue(checked >= 20, "$checked meteors checked")
        // The check has teeth: a meteor on a crater floor six columns past the hole (as in the shower that failed some arrivals).
        val bad = Chunk.parse("bad", 2, emptySet(), listOf("...................", "..............?....", "######...##########", "######...##########"))
        assertTrue(meteors(bad).isNotEmpty(), "a meteor five columns past a crater is caught")
        assertEquals(emptyList(), meteors(content.chunk("meteor_crater")), "one before a crater's lip is fine")
    }

    @Test
    fun `World 9 writes only its own share of the level-text characters, and the spare slash stays free`() {
        val moon = mapOf('+' to "FUEL", '?' to "METEOR", '-' to "ROVER", '9' to "UFO")
        val all = Tile.entries.associate { it.ch to it.name } + EntityKind.entries.associate { it.ch to it.name }
        for ((ch, name) in moon) assertEquals(name, all[ch], "'$ch'")
        // World 10's characters (issue #114) are World 10's alone, the held spare '/' its Crow King's (batch 39), and the comment marker ';' stays free.
        for (ch in "[]:'\"<,\\`/") assertTrue(all[ch] == null || all[ch] in clockwork, "'$ch' is taken by ${all[ch]}, not World 10")
        assertTrue(';' !in all, "the comment marker stays free")
        // Low gravity is a stage line, not a character.
        assertTrue(content.stages.filter { it.id.startsWith("9-") }.all { it.lowGravity })
    }

    // ------------------------------------------------------------------ the Clockwork Tower (batch 39)

    /** World 10's things, by the name of their tile or kind: World 10's share of the level-text characters (#114). */
    private val clockwork = setOf("CONVEYOR_BACK", "CONVEYOR_FORWARD", "GEAR", "PENDULUM", "BELL", "CUCKOO", "BEETLE", "PISTON", "DRUMMER", "CROW_KING")

    /** The Clockwork Tower's things in a level: conveyors, gears, pendulums, bells, cuckoos, beetles, pistons and drummers. */
    private fun clockThings(level: Level): Set<String> {
        val tiles = (0 until level.widthTiles).flatMap { c -> (0 until Config.VIEW_ROWS).map { r -> level.tile(c, r) } }.toSet()
        val kinds = level.entities.map { it.kind }.toSet()
        return buildSet {
            if (Tile.CONVEYOR_BACK in tiles || Tile.CONVEYOR_FORWARD in tiles) add("conveyor")
            if (EntityKind.GEAR in kinds) add("gear")
            if (EntityKind.PENDULUM in kinds) add("pendulum")
            if (EntityKind.BELL in kinds) add("bell")
            if (EntityKind.CUCKOO in kinds) add("cuckoo")
            if (EntityKind.BEETLE in kinds) add("beetle")
            if (EntityKind.PISTON in kinds) add("piston")
            if (EntityKind.DRUMMER in kinds) add("drummer")
        }
    }

    private fun clockChunkThings(name: String) = clockThings(Level.of(listOf(content.chunk(name))))

    /** The chunks World 10's stages and bonus stage use that are World 10's own (none of another world's). */
    private val clockChunks: List<String> get() {
        val home = Difficulty.homeWorlds(content)
        val bonus = content.bonusFor(10)?.chunks.orEmpty()
        return ((content.stages.filter { worldOf(it.id) == 10 }.flatMap { it.chunks }.filter { home[it] == 10 }) + bonus.filter { it !in Remix.FIXED })
            .distinct()
    }

    @Test
    fun `World 10 brings the Clockwork Tower, none of it in Endless or the daily, each stage featuring one or two of its things`() {
        val tower = content.stages.filter { worldOf(it.id) == 10 }
        assertEquals(listOf("10-1", "10-2", "10-3", "10-4", "10-5"), tower.map { it.id })
        // The tower's things are only in the tower (its bonus stage too).
        for (s in (content.stages + content.bonus).filter { s -> !s.id.startsWith("10-") }) assertEquals(emptySet(), clockThings(content.levelFor(s)), s.id)
        assertTrue(content.endlessPool.none { it.name in clockChunks }, content.endlessPool.filter { it.name in clockChunks }.toString())
        assertTrue(clockChunks.size >= 30, clockChunks.toString())
        // Each stage features its own: belts and beetles, gears and pistons, pendulums and cuckoos, bells and drummers.
        val featured = mapOf("10-1" to setOf("conveyor", "beetle"), "10-2" to setOf("gear", "piston"), "10-3" to setOf("pendulum", "cuckoo"), "10-4" to setOf("bell", "drummer"))
        for ((id, things) in featured) {
            val has = clockThings(content.levelFor(content.stage(id)))
            assertTrue(has.containsAll(things), "$id has $has")
        }
        // 10-1 is the gentlest: only belts and beetles in it.
        assertEquals(setOf("conveyor", "beetle"), clockThings(content.levelFor(content.stage("10-1"))))
        // Every one of the eight is in the tower somewhere.
        assertEquals(setOf("conveyor", "gear", "pendulum", "bell", "cuckoo", "beetle", "piston", "drummer"), tower.flatMap { clockThings(content.levelFor(it)) }.toSet())
        // A chunk features one or two things, not all eight at once (the light mix of 10-4 has three).
        for (n in clockChunks) assertTrue(clockChunkThings(n).size <= 3, "$n: ${clockChunkThings(n)}")
        // No speed strip or ride in the tower: its chunks are tried at a stage's paces only (ObstaclesTest.speedsFor).
        assertEquals(clockChunks.toSet() - "king_arena", ObstaclesTest.towerChunks(content) - "king_arena")
        for (n in clockChunks) {
            val c = content.chunk(n)
            for (col in 0 until c.width) for (r in 0 until Config.VIEW_ROWS) assertTrue(c.tile(col, r) != Tile.BOOST, "$n: a speed strip at column $col")
            assertTrue(c.entities.none { it.kind.ride != null }, "$n has a ride")
        }
    }

    @Test
    fun `10-1 meets each Clockwork thing alone and gently before its first checkpoint`() {
        val stage = content.stage("10-1")
        val firstCheckpoint = stage.chunks.indexOf("checkpoint")
        for ((thing, intro) in mapOf("conveyor" to "belt_intro", "beetle" to "beetle_intro")) {
            val first = stage.chunks.indexOfFirst { thing in clockChunkThings(it) }
            assertEquals(intro, stage.chunks[first], "10-1's first $thing")
            assertTrue(first < firstCheckpoint, "$thing comes before the first checkpoint")
            assertEquals(setOf(thing), clockChunkThings(intro), "$intro brings only the $thing")
            assertTrue(content.chunk(intro).difficulty == 0, "$intro is gentle")
        }
        // Each of the others is met alone in its own stage's intro first, too.
        for ((id, intros) in mapOf("10-2" to listOf("gear_intro", "piston_intro"), "10-3" to listOf("pendulum_intro", "cuckoo_intro"), "10-4" to listOf("bell_intro", "drummer_intro"))) {
            val chunks = content.stage(id).chunks
            for (intro in intros) {
                val thing = clockChunkThings(intro).single { it != "piston" || intro == "piston_intro" }
                assertEquals(intro, chunks.first { thing in clockChunkThings(it) }, "$id's first $thing")
                assertTrue(chunks.indexOf(intro) < chunks.indexOf("checkpoint"), "$id: $intro before the first checkpoint")
            }
        }
    }

    @Test
    fun `every Clockwork chunk can be cleared by itself at every arrival, the slowest bird too`() {
        // Gears and pendulums turn on the run's clock (360 and 240 ticks), so every arrival across the
        // longest beat; the tough bird (the slowest) as well as the standard one, so every gear's and
        // pendulum's gap can be crossed at the slowest bird speed.
        val names = clockChunks.filter { content.chunk(it).entities.none { e -> e.kind.boss } }
        val cases = names.flatMap { n -> listOf(Bird.STANDARD, Bird.TOUGH).flatMap { b -> (0 until Config.GEAR_PERIOD step 30).map { Triple(n, b, it) } } }
        val failures = cases.parallelStream().map { (name, bird, start) ->
            val game = Game.custom(Level.of(listOf(content.chunk("start"), content.chunk(name), content.chunk("finish"))), startTick = start, bird = bird)
            playOut(game, limit = 60 * 60)
            val r = game.result
            if (r != null && r.flawless) null else "$name, $bird arriving at $start: ${r ?: game.phase}"
        }.toList().filterNotNull()
        assertTrue(cases.size > 500, "${cases.size} runs")
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test
    fun `every Clockwork stage is finished by every bird without a death and without ringing a bell, the Crow King beaten`() {
        // A bell is never needed: the autopilot plays every stage (and 10-B) with every bird and never rings one.
        val ids = content.stages.filter { worldOf(it.id) == 10 }.map { it.id } + "10-B"
        val cases = ids.flatMap { id -> Bird.entries.map { id to it } }
        val failures = cases.parallelStream().map { (id, bird) ->
            val game = Game.stage(id, bird = bird)
            val bot = Autopilot()
            var rang = 0
            var n = 0
            while (n++ < 60 * 60 * 3 && game.phase != Phase.FINISHED && game.phase != Phase.GAME_OVER) {
                game.step(bot.decide(game))
                if (GameEvent.BELL in game.events) rang++
            }
            val r = game.result
            when {
                r == null -> "$id, $bird: not finished (${game.phase})"
                r.deaths > 0 -> "$id, $bird: ${r.deaths} deaths"
                rang > 0 -> "$id, $bird: rang a bell $rang times"
                game.level.entities.any { it.kind.boss && !game.isDefeated(it) } -> "$id, $bird: boss not beaten"
                else -> null
            }
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
        // And the tower has bells to ring: the check would see one.
        assertTrue(ids.any { id -> content.levelFor(content.stage(id)).entities.any { it.kind == EntityKind.BELL } })
    }

    @Test
    fun `no ride crosses a gear, a pendulum or a conveyor, its landing window included`() {
        // A gear or a pendulum carries only a bird on foot, and a vehicle ignores a belt's drive: none may sit where one rides.
        fun problems(name: String, level: Level): List<String> = level.rides.flatMap { r ->
            val from = Level.col(r.from)
            val to = minOf(level.widthTiles - 1, Level.col(r.to) + TestLevels.landingWindow(r.kind))
            val belts = (from..to).filter { c -> (0 until Config.VIEW_ROWS).any { level.tile(c, it).conveyor } }.map { "$name: a conveyor at column $it in the ${r.kind} ride" }
            // A gear's teeth or a pendulum's bob reach a few tiles from where it is written.
            val reach = 5
            val movers = level.entities.filter { (it.kind == EntityKind.GEAR || it.kind == EntityKind.PENDULUM) && Level.col(it.x) in from - reach..to + reach }
                .map { "$name: a ${it.kind} at column ${Level.col(it.x)} by the ${r.kind} ride" }
            belts + movers
        }
        var rides = 0
        for (s in content.stages + content.bonus) {
            val level = content.levelFor(s)
            rides += level.rides.size
            assertEquals(emptyList(), problems(s.id, level))
        }
        assertTrue(rides >= 8, "$rides rides checked")
        // The check has teeth: a belt, a gear and a pendulum in a glider ride are each caught.
        for (thing in listOf("]", ":", "'")) {
            val row = if (thing == "]") 1 else 4
            val rows = (14 downTo 0).map { r ->
                val base = if (r < 2) "#".repeat(60) else ".".repeat(60)
                when {
                    r == 2 -> ".....1" + ".".repeat(20) + "0" + ".".repeat(33)
                    r == row -> base.substring(0, 15) + thing + base.substring(16)
                    else -> base
                }
            }
            assertTrue(problems("bad", Level.fromRows(*rows.toTypedArray())).isNotEmpty(), "'$thing' in a ride is caught")
        }
    }

    @Test
    fun `no tower critter or floor piston stands where a forced jump comes down`() {
        // A runner can't pick where a jump over a gap or up a step lands (the lightning rule): a piston,
        // beetle, cuckoo or drummer there could meet him as he lands, at some arrivals, with no way round.
        val critters = setOf(EntityKind.PISTON, EntityKind.BEETLE, EntityKind.CUCKOO, EntityKind.DRUMMER)
        fun spots(c: Chunk) = c.entities.filter { it.kind in critters }.filter { e ->
            // A ceiling piston is passed under, not landed on.
            e.kind != EntityKind.PISTON || !Motion.pistonFromCeiling(Level.of(listOf(c)), Entity(0, e.kind, e.col * Config.TILE, e.row * Config.TILE))
        }.map { it.col to it.row }
        fun problems(c: Chunk) = lightningOnForcedLandings(c.name, c.width, c::tile, spots(c)).map { it.replace("lightning", "critter") }
        val chunks = clockChunks.map(content::chunk)
        assertTrue(chunks.sumOf { spots(it).size } >= 25, "the critters are checked")
        assertEquals(emptyList(), chunks.flatMap(::problems))
        var checked = 0
        for (s in content.stages.filter { worldOf(it.id) == 10 }) {
            val level = content.levelFor(s)
            val list = level.entities.filter { it.kind in critters && (it.kind != EntityKind.PISTON || !Motion.pistonFromCeiling(level, it)) }.map { Level.col(it.x) to Level.row(it.y) }
            checked += list.size
            assertEquals(emptyList(), lightningOnForcedLandings(s.id, level.widthTiles, level::tile, list))
        }
        assertTrue(checked >= 30, "$checked checked across the joins")
        // The check has teeth: a piston four columns past a gap, a beetle five past a step up.
        assertTrue(problems(Chunk.parse("bad", 2, emptySet(), listOf("............", ".......\\....", "###...######", "###...######"))).isNotEmpty())
        assertTrue(problems(Chunk.parse("bad", 2, emptySet(), listOf("............", "........,...", "...#########", "############", "############"))).isNotEmpty())
    }

    @Test
    fun `the Crow King's clock face is flat, every phase's shots flown over all of it, with pouches for all three phases`() {
        val arena = content.chunk("king_arena")
        assertEquals(emptyList(), gapsIn(arena), "no gaps: a phase can start anywhere")
        val p = Motion.CROW_KING
        assertEquals(3, p.phases.size)
        // Every phase's attacks are checked (its old foes' and his own), over every lap of the arena.
        assertTrue(landings(arena, 0).count { it.what == "bone" } >= 10 && landings(arena, 0).count { it.what == "fireball" } >= 10, "phase 1's bones and fireballs")
        assertTrue(landings(arena, 1).count { it.what == "strike" } >= 15, "phase 2's strikes")
        assertTrue(ringPasses(arena, 1).count { it.what == "ring" } >= 10, "phase 2's rings")
        assertTrue(ringPasses(arena, 2).count { it.what == "gear-saw" } >= 10 && ringPasses(arena, 2).count { it.what == "gear-spin" } >= 10, "phase 3's gears")
        assertTrue(ringPasses(arena, 0).count { it.what == "low" } >= 5 && ringPasses(arena, 1).count { it.what == "high" } >= 3, "the ground shot and the gust")
        // Seeds for all three phases: at least one pouch for every two of his hearts, and rapid fire.
        assertTrue(arena.entities.count { it.kind == EntityKind.SEEDS } * 3 >= p.hp * 2, "${arena.entities.count { it.kind == EntityKind.SEEDS }} pouches for ${p.hp} hearts")
        assertTrue(arena.entities.count { it.kind == EntityKind.RAPID } >= 3)
        // No bell in the arena itself: his phase-3 bell hangs over him (Game.kingBellUp).
        assertTrue(arena.entities.none { it.kind == EntityKind.BELL })
    }

    @Test
    fun `the arena check catches a gap anywhere on the clock face, and a pouch where any phase's shot lands or passes`() {
        val arena = content.chunk("king_arena")
        val rows = (Config.VIEW_ROWS - 1 downTo 0).map { r -> String(CharArray(arena.width) { c -> cellOf(arena, c, r) }) }
        assertEquals(emptyList(), arenaProblems(Chunk.parse("king_arena", 3, emptySet(), rows)), "the rebuilt arena itself passes")
        fun dug(col: Int) = Chunk.parse("king_arena", 3, emptySet(), rows.mapIndexed { i, row -> if (i >= rows.size - 2) row.substring(0, col) + ".." + row.substring(col + 2) else row })
        fun put(col: Int, ch: Char) = Chunk.parse("king_arena", 3, emptySet(), rows.mapIndexed { i, row -> if (i == rows.size - 3) row.substring(0, col) + ch + row.substring(col + 1) else row })
        // Each phase's own attacks find a gap or a pouch put where they land or pass.
        val bone = landings(arena, 0).first { it.what == "bone" && it.lap == 1 }
        assertTrue(arenaProblems(dug((bone.from / Config.TILE).toInt())).any { it.startsWith("phase 1:") && "a bone" in it })
        val strike = landings(arena, 1).first { it.what == "strike" && it.lap == 1 }
        val strikeCol = (strike.from / Config.TILE).toInt()
        assertTrue(arenaProblems(dug(strikeCol)).any { it.startsWith("phase 2:") && "a strike" in it })
        assertTrue(arenaProblems(put(strikeCol, 'a')).any { it.startsWith("phase 2:") && "pickup at column $strikeCol is by a strike" in it })
        val (run, _) = runner(arena, 2)
        val saw = ringPasses(arena, 2).first { it.what == "gear-saw" && it.lap == 1 }
        val sawCol = (run.x((saw.from + saw.to) / 2) / Config.TILE).toInt()
        assertTrue(arenaProblems(put(sawCol, 'r')).any { it.startsWith("phase 3:") && "as the gear-saw" in it }, "a rapid fire where a gear-saw passes is caught")
        assertTrue(arenaProblems(dug(sawCol)).any { it.startsWith("phase 3:") })
    }

    @Test
    fun `World 10 writes only its own share of the level-text characters, the slash its Crow King's, and the comment marker stays free`() {
        val tower = mapOf(
            '[' to "CONVEYOR_BACK", ']' to "CONVEYOR_FORWARD", ':' to "GEAR", '\'' to "PENDULUM", '"' to "BELL",
            '<' to "CUCKOO", ',' to "BEETLE", '\\' to "PISTON", '`' to "DRUMMER", '/' to "CROW_KING",
        )
        val all = Tile.entries.associate { it.ch to it.name } + EntityKind.entries.associate { it.ch to it.name }
        for ((ch, name) in tower) assertEquals(name, all[ch], "'$ch'")
        assertEquals(clockwork, tower.values.toSet())
        // ';' starts a comment line, so it stays no level character at all.
        assertTrue(';' !in all)
        // The World 10 rows never start with ';' (a row so written would vanish as a comment).
        val text = javaClass.classLoader.getResourceAsStream("levels/chunks.txt")!!.readBytes().decodeToString()
        assertTrue(text.lines().none { it.startsWith(";") && it.length > 2 && it.drop(1).all { ch -> ch in ".#[]:'\"<,\\`/oCaKF=^v" } }, "a row of level text written after a ';'")
    }
}
