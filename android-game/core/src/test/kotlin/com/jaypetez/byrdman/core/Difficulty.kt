package com.jaypetez.byrdman.core

/**
 * How hard a stage is to time (polish P3, from the balance audit of #83-#87): the default
 * [Autopilot] plays the stage, then the run is replayed, and for every jump or slide press
 * (throws aren't dodges) the same inputs are tried 1 to [EARLY] ticks earlier, from a copy of the
 * game that many ticks back. A **close dodge** is a press that can't start [CLOSE] ticks (67 ms)
 * early without a hit, a death or a fall: a press a person has to time. The autopilot is never
 * hit, so this stands in for a person's near misses.
 *
 * Each close dodge is put down to the chunk of the hazard it dodges: where the earlier try went
 * wrong (the hit, or the pit it fell into), not where the bird stood when it pressed. A jump made
 * just before a chunk's first pit is that chunk's.
 */
object Difficulty {
    /** How far back a press is tried. */
    const val EARLY = 8

    /** A press that can't start this many ticks early is a close dodge. */
    const val CLOSE = 4

    /** One stage's measure. */
    data class Measure(
        val id: String,
        /** The autopilot's finishing time. */
        val ticks: Int,
        val finished: Boolean,
        /** Jump and slide presses. */
        val presses: Int,
        /** Close dodges in the whole stage. */
        val close: Int,
        /** Close dodges from the boss waking to its defeat (0 on a stage with no boss). */
        val arenaClose: Int,
        /** The boss fight's length in ticks (0 on a stage with no boss). */
        val fightTicks: Int,
        /** Close dodges by the chunk of the hazard they dodge (every use of the chunk in the stage together). */
        val byChunk: Map<String, Int>,
        /**
         * How long a bird running at stage speed has, from the boss waking, before it reaches the
         * arena's gate (0 on a stage with no boss). A fight still on at the gate pins the bird
         * there until it dies stuck, and the boss comes back at full strength.
         */
        val runwayTicks: Int = 0,
        /** The fight ticks (from the boss waking) of each close dodge in its fight. */
        val arenaAt: List<Int> = emptyList(),
        /** The fight ticks (from the boss waking) each later phase of a phased boss began at (its [GameEvent.BOSS_PHASE]). */
        val phaseAt: List<Int> = emptyList(),
    ) {
        /** Each phase's length in ticks, the first from his waking, the last to his defeat (one, the whole fight, for a boss without phases). */
        val phaseTicks: List<Int> get() = (listOf(0) + phaseAt + fightTicks).zipWithNext { a, b -> b - a }
        /** [byChunk] without boss arenas (a fight is measured by [arenaClose]). */
        val byPiece: Map<String, Int> get() = byChunk.filterKeys { !it.endsWith("_arena") }
    }

    private fun bad(g: Game) = g.phase != Phase.RUNNING && g.phase != Phase.FINISHED ||
        GameEvent.HURT in g.events || GameEvent.SHIELD_BREAK in g.events || GameEvent.DIED in g.events || g.player.y < 0f

    private fun pressed(prev: Input, i: Input) = (i.jumpHeld && !prev.jumpHeld) || (i.slide && !prev.slide)

    /** Measures stage [id] of [content]. */
    fun stage(id: String, content: Content = Content.default): Measure = measure(id) { Game.stage(id, content) }

    fun measure(id: String, make: () -> Game): Measure {
        val g = make()
        val bot = Autopilot()
        val inputs = ArrayList<Input>()
        var bossStart = -1
        var bossEnd = -1
        var runway = 0
        val phaseAt = ArrayList<Int>()
        while (inputs.size < 60 * 60 * 6 && g.phase != Phase.FINISHED && g.phase != Phase.GAME_OVER) {
            val i = bot.decide(g)
            inputs += i
            g.step(i)
            if (GameEvent.BOSS_START in g.events && bossStart < 0) {
                bossStart = inputs.size
                val from = Level.col(g.player.x)
                val gate = (from until g.level.widthTiles).first { c -> (0 until Config.VIEW_ROWS).any { g.level.tile(c, it) == Tile.GATE } }
                runway = ((gate * Config.TILE - Config.PLAYER_W - g.player.x) / Config.RUN_SPEED).toInt()
            }
            if (GameEvent.BOSS_PHASE in g.events && bossStart >= 0) phaseAt += inputs.size - bossStart
            if (GameEvent.BOSS_DEFEATED in g.events) bossEnd = inputs.size
        }
        val presses = inputs.indices.filter { t -> !inputs[t].throwSeed && pressed(if (t == 0) Input.NONE else inputs[t - 1], inputs[t]) }.toSet()
        val anyPress = inputs.indices.filter { t -> pressed(if (t == 0) Input.NONE else inputs[t - 1], inputs[t]) }.toSet()
        val r = make()
        val ring = ArrayDeque<Game>()
        var count = 0
        var close = 0
        var arena = 0
        val byChunk = HashMap<String, Int>()
        val arenaAt = ArrayList<Int>()
        for (t in inputs.indices) {
            if (t in presses && r.phase == Phase.RUNNING) {
                // The move: this press's inputs up to the next press (at most a second).
                var end = t + 1
                while (end < inputs.size && end - t < 60 && end !in anyPress) end++
                var slack = 0
                // Where the earlier try went wrong: the hazard (or pit) this press dodges.
                var failX = Float.NaN
                for (k in 1..EARLY) {
                    if (ring.size < k) break
                    val s = ring[ring.size - k].copy()
                    if (s.phase != Phase.RUNNING) break
                    var hit = false
                    for (j in t until end) { s.step(inputs[j]); if (bad(s)) { hit = true; break } }
                    if (!hit) for (j in 0 until k) { s.step(Input.NONE); if (bad(s)) { hit = true; break } }
                    if (hit) { failX = s.player.x + Config.PLAYER_W / 2; break }
                    slack = k
                }
                count++
                if (slack < CLOSE) {
                    close++
                    if (bossStart in 0..t && (bossEnd < 0 || t <= bossEnd)) { arena++; arenaAt += t - bossStart }
                    val x = if (failX.isNaN()) r.player.x + Config.PLAYER_W / 2 else failX
                    val chunk = r.level.chunkStarts.last { it.first <= x }.second
                    byChunk[chunk] = (byChunk[chunk] ?: 0) + 1
                }
            }
            ring.addLast(r.copy())
            if (ring.size > EARLY) ring.removeFirst()
            r.step(inputs[t])
        }
        return Measure(
            id, inputs.size, g.phase == Phase.FINISHED, count, close, arena,
            if (bossStart >= 0 && bossEnd >= 0) bossEnd - bossStart else 0, byChunk, runway, arenaAt, phaseAt,
        )
    }

    /** Every world stage's measure, by id (computed once, in parallel). */
    val worldStages: Map<String, Measure> by lazy {
        val ids = Content.default.stages.map { it.id }.filter { !it.startsWith("0-") }
        ids.parallelStream().map { stage(it) }.toList().associateBy { it.id }
    }

    /** The average close dodges per stage of [world] (its boss stage included). */
    fun worldAverage(world: Int): Double = worldStages.values.filter { it.id.startsWith("$world-") }.map { it.close }.average()

    /**
     * Each chunk's home world: the first world (1 and up) whose stages use it, as for remix
     * ([Content.remixPool]). A World 6 stage's own chunks are the ones whose home is World 6.
     */
    fun homeWorlds(content: Content = Content.default): Map<String, Int> {
        val home = HashMap<String, Int>()
        for (stage in content.stages) {
            val world = stage.id.substringBefore('-').toIntOrNull() ?: continue
            if (world < 1) continue
            for (name in stage.chunks) home[name] = minOf(home[name] ?: world, world)
        }
        return home
    }

    /** A table of [worldStages], for the PR, `research/DIFFICULTY.md` and tuning. */
    fun report(): String = buildString {
        appendLine("id\ts\tpresses\tclose\tarena\tfight_s\tby chunk")
        for (m in worldStages.values.sortedWith(compareBy({ it.id.substringBefore('-').toIntOrNull() ?: 0 }, { it.id }))) {
            appendLine(
                "${m.id}\t${"%.1f".format(m.ticks / 60.0)}\t${m.presses}\t${m.close}\t${m.arenaClose}\t${"%.1f".format(m.fightTicks / 60.0)}\t" +
                    m.byChunk.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                        .joinToString(" ") { "${it.key}x${it.value}" },
            )
        }
        appendLine((1..10).joinToString("  ") { "W$it ${"%.1f".format(worldAverage(it))}" })
    }
}
