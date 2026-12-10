package com.jaypetez.byrdman.core

/**
 * A stage: an id like "1-2", a display name, its chunks in order, and how it looks (time of day
 * and weather, and its [backdrop] set's name; drawing only, never part of the game).
 */
data class StageDef(
    val id: String,
    val name: String,
    val chunks: List<String>,
    val look: StageLook = StageLook.DEFAULT,
    val backdrop: String = StageBackdrop.DEFAULT,
    /**
     * The Moon's low gravity (batch 38), from a `gravity: low` line: unlike the look and the
     * backdrop it changes play (see [Level.lowGravityAt]), so it is part of the stage's level.
     */
    val lowGravity: Boolean = false,
)

/**
 * All level content: the chunk library and the stage list, read from the text files in
 * `core/levels/` (compiled in as [LevelText]). The format is in `levels/README.md`.
 */
class Content(
    val chunks: Map<String, Chunk>,
    val stages: List<StageDef>,
    /** Each stage's hidden feathers (batch 27), by stage id: see [Feathers]. */
    val feathers: Map<String, List<Feathers.Spot>> = emptyMap(),
    /**
     * The secret bonus stages (batch 28, see [Bonus]), one per world, from `levels/bonus.txt`.
     * Kept apart from [stages], so nothing that counts a world's stages sees them.
     */
    val bonus: List<StageDef> = emptyList(),
    /**
     * The credits flight (batch 40, see [Credits]), from `levels/credits.txt`: kept apart from
     * [stages] like the bonus stages, so nothing that counts a world's stages sees it.
     */
    val credits: StageDef? = null,
) {

    fun chunk(name: String) = chunks[name] ?: throw IllegalArgumentException("no chunk named '$name'")

    /** Stage [id]: a world or training stage, or a bonus stage ("1-B"). */
    fun stage(id: String) = find(id) ?: throw IllegalArgumentException("no stage '$id'")

    /** [world]'s bonus stage, or null when it has none. */
    fun bonusFor(world: Int): StageDef? = bonus.firstOrNull { it.id == Bonus.id(world) }

    private fun find(id: String): StageDef? = stages.firstOrNull { it.id == id } ?: bonus.firstOrNull { it.id == id } ?: credits?.takeIf { it.id == id }

    /**
     * [stage]'s level, with its hidden feathers (every tier; a run sees only the one it looks for,
     * batch 27). With [powerUps] it has its power-up slots: one power-up just past each
     * checkpoint flag, on the checkpoint's flat ground ([SLOT_COL] of the `checkpoint` chunk), the
     * kinds taking turns ([POWER_KINDS]) from a start that moves on one per stage, so every stage
     * with three checkpoints offers each kind once.
     */
    fun levelFor(stage: StageDef, powerUps: Boolean = false): Level = slotted(stage, powerUps && !Bonus.isBonus(stage.id) && !Credits.isCredits(stage.id)).also { l ->
        feathers[stage.id]?.forEach { l.addFeather(it.tier, it.col, it.row) }
        if (stage.lowGravity) l.addLowGravity()
    }

    private fun slotted(stage: StageDef, powerUps: Boolean): Level = Level.of(slottedChunks(stage, powerUps))

    /** [stage]'s chunks, with its power-up slots when [powerUps] (see [levelFor]). */
    fun slottedChunks(stage: StageDef, powerUps: Boolean): List<Chunk> {
        if (!powerUps) return stage.chunks.map(::chunk)
        val first = stages.indexOf(stage).coerceAtLeast(0)
        var k = 0
        return stage.chunks.map { name ->
            if (name == CHECKPOINT) checkpointSlot(POWER_KINDS[(first + k++) % POWER_KINDS.size]) else chunk(name)
        }
    }

    /** The checkpoint chunk with a [kind] power-up just past its flag (built once per kind). */
    private fun checkpointSlot(kind: EntityKind): Chunk = checkpointSlots.getValue(kind)

    // Built once, on first use (lazy is thread-safe: the game, its drawing and the ghost loader share content).
    private val checkpointSlots: Map<EntityKind, Chunk> by lazy {
        POWER_KINDS.associateWith { kind ->
            chunk(CHECKPOINT).with("$CHECKPOINT+${kind.name.lowercase()}", Chunk.Placed(kind, SLOT_COL, SLOT_ROW))
        }
    }

    /** Endless's power-up piece: flat ground with a [kind] power-up on it, and two coins after (built once per kind). */
    fun powerUpChunk(kind: EntityKind): Chunk = powerUpChunks.getValue(kind)

    private val powerUpChunks: Map<EntityKind, Chunk> by lazy {
        POWER_KINDS.associateWith { kind ->
            Chunk.parse(
                "powerup+${kind.name.lowercase()}", 0, emptySet(),
                listOf(
                    "............",
                    "......oo....",
                    "...${kind.ch}........",
                    "############",
                    "############",
                ),
            )
        }
    }

    /**
     * How a game of [stageId] looks: a stage's own look; Endless and Zen ("endless") and the daily
     * challenge one picked by [seed]; anything else (a hand-made test level) the default.
     */
    fun lookFor(stageId: String, seed: Long): StageLook = when (stageId) {
        "endless" -> StageLook.pick(StageLook.ENDLESS, seed)
        // A remix mixes worlds, so it has the daily's neutral looks (picked by its seed), not any one world's.
        Daily.STAGE_ID, Remix.STAGE_ID -> StageLook.pick(StageLook.DAILY, seed)
        else -> find(stageId)?.look ?: StageLook.DEFAULT
    }

    /**
     * The backdrop set a game of [stageId] is drawn in front of: a stage's own; Endless and Zen
     * ("endless") and the daily challenge one picked by [seed]; anything else the default.
     */
    fun backdropFor(stageId: String, seed: Long): String = when (stageId) {
        "endless" -> StageBackdrop.pick(StageBackdrop.ENDLESS, seed)
        Daily.STAGE_ID, Remix.STAGE_ID -> StageBackdrop.pick(StageBackdrop.DAILY, seed)
        else -> find(stageId)?.backdrop ?: StageBackdrop.DEFAULT
    }

    /** Chunks Endless can use: tagged `endless`, hardest allowed rising with distance. */
    val endlessPool: List<Chunk> by lazy { chunks.values.filter { "endless" in it.tags }.sortedBy { it.name } }

    /**
     * An endless level: a start chunk, then random endless chunks that get harder. With
     * [powerUps], every [POWER_EVERY]th chunk (the 4th, then every 6th after it) is a power-up
     * piece ([powerUpChunk]) of a kind picked from the seed and its index; every other chunk is
     * the one the level would have without power-ups.
     *
     * With [ramp] (Endless), from [HARD_RAMP_FROM] on a growing share of picks comes from the
     * hardest chunks allowed, and no chunk comes twice in a row there. Zen (gentle, its speed never
     * climbs) passes `ramp = false` and keeps the mix it always had.
     */
    fun endlessLevel(seed: Long, powerUps: Boolean = false, ramp: Boolean = true): Level {
        val pool = endlessPool
        require(pool.isNotEmpty()) { "no chunks tagged endless" }
        var index = 0
        // The pick at the index before (a power-up piece's index too, as if it had none), so a
        // level with power-ups keeps every other chunk of the level without them.
        var previous: Chunk? = null
        return Level {
            val i = index++
            if (i == 0) {
                chunk("start")
            } else {
                val pick = pickEndless(seed, i, ramp, previous)
                previous = pick
                if (powerUps && i % POWER_EVERY == POWER_EVERY / 2) {
                    val rng = Rng(seed * 17 + i * 0x2545F4914F6CDD1DL + 1)
                    powerUpChunk(POWER_KINDS[rng.nextInt(POWER_KINDS.size)])
                } else {
                    pick
                }
            }
        }
    }

    /** Endless chunk [i]'s pick for [seed] (see [endlessLevel]); [previous] is the pick before it. */
    private fun pickEndless(seed: Long, i: Int, ramp: Boolean, previous: Chunk?): Chunk {
        // Each chunk's pick depends only on the seed, its index and the pick before, so every copy
        // of a game builds the same level no matter which copy builds it first.
        val rng = Rng(seed * 31 + i * 0x2545F4914F6CDD1DL)
        val maxDifficulty = minOf(3, 1 + i / 8)
        val allowed = endlessPool.filter { it.difficulty <= maxDifficulty }
        val pick = allowed[rng.nextInt(allowed.size)]
        // Polish P3 (#87): past [HARD_RAMP_FROM] the speed is near its top, so the mix keeps the
        // ramp going instead: a growing share of picks (up to [HARD_SHARE_MAX]) is drawn from the
        // hardest chunks allowed. Earlier picks, and every pick in Zen, are what they always were.
        if (!ramp || i < HARD_RAMP_FROM) return pick
        val from = if (rng.nextFloat() < hardShare(i)) {
            val top = allowed.maxOf { it.difficulty }
            allowed.filter { it.difficulty == top }
        } else {
            allowed
        }
        val drawn = if (from === allowed) pick else from[rng.nextInt(from.size)]
        // Never the same chunk twice in a row on the ramp: the next one in its list instead.
        return if (drawn === previous && from.size > 1) from[(from.indexOf(drawn) + 1) % from.size] else drawn
    }

    /**
     * The daily challenge's course for [seed]: `start`, then [Daily.CHUNKS] Endless chunks with a
     * checkpoint after every [Daily.CHECKPOINT_EVERY], then `finish`. The first chunks are the
     * easier ones, as in Endless, and no chunk comes twice in a row. Depends only on the seed.
     */
    fun dailyChunks(seed: Long): List<Chunk> {
        val pool = endlessPool
        require(pool.isNotEmpty()) { "no chunks tagged endless" }
        val out = arrayListOf(chunk("start"))
        var previous: Chunk? = null
        for (i in 1..Daily.CHUNKS) {
            val rng = Rng(seed * 31 + i * 0x2545F4914F6CDD1DL)
            val allowed = pool.filter { it.difficulty <= minOf(3, 1 + i / 8) }
            var pick = allowed[rng.nextInt(allowed.size)]
            if (pick === previous && allowed.size > 1) pick = allowed[(allowed.indexOf(pick) + 1) % allowed.size]
            out += pick
            previous = pick
            if (i % Daily.CHECKPOINT_EVERY == 0 && i < Daily.CHUNKS) out += chunk("checkpoint")
        }
        out += chunk("finish")
        return out
    }

    fun dailyLevel(seed: Long): Level = Level.of(dailyChunks(seed))

    /**
     * Every chunk a remix may use, by the world it belongs to: the first world (1 and up) whose
     * stages use it, Training's shared pieces counting as World 1. Only the pieces [Remix] allows
     * (no boss, gate, checkpoint, finish or fixed chunk, every section closed inside, joins on
     * both sides); each world's list is sorted by name, so it never depends on file order.
     * Worlds added later (6, 7, ...) join by being in `stages.txt`.
     */
    val remixPool: Map<Int, List<Chunk>> by lazy {
        val home = HashMap<String, Int>()
        for (stage in stages) {
            val world = stage.id.substringBefore('-').toIntOrNull() ?: continue
            if (world < 1) continue // Training: its own pieces only count once a world stage uses them
            for (name in stage.chunks) home[name] = minOf(home[name] ?: world, world)
        }
        home.entries
            .filter { (name, _) -> name !in Remix.FIXED && remixable(chunk(name)) }
            .groupBy({ it.value }, { chunk(it.key) })
            .entries.sortedBy { it.key }
            .associate { (world, list) -> world to list.sortedBy { it.name } }
    }

    private fun remixable(c: Chunk) =
        c.entities.none { Remix.excludedKind(it.kind) } && !Remix.gated(c) && Remix.selfContained(c) && Remix.joins(c)

    /**
     * The remix [course]'s chunks: `start`, its pieces with a checkpoint after every
     * [Remix.CHECKPOINT_EVERY] (none after the last), then `finish`. Each piece picks a world of
     * the course (one with pieces), then a chunk of that world not yet in the course while any is
     * left. Depends only on the course (and the content).
     */
    fun remixChunks(course: Remix.Course): List<Chunk> {
        val worlds = course.worlds.filter { !remixPool[it].isNullOrEmpty() }
        require(worlds.isNotEmpty()) { "no remix pieces in worlds ${course.worlds}" }
        val rng = Rng(Daily.seed(course.seed.toInt()) xor course.pieces.toLong() * 0x2545F4914F6CDD1DL)
        val used = HashSet<String>()
        val out = arrayListOf(chunk("start"))
        for (i in 1..course.pieces) {
            val pool = remixPool.getValue(worlds[rng.nextInt(worlds.size)])
            val fresh = pool.filter { it.name !in used }.ifEmpty { pool }
            val pick = fresh[rng.nextInt(fresh.size)]
            used += pick.name
            out += pick
            if (i % Remix.CHECKPOINT_EVERY == 0 && i < course.pieces) out += chunk("checkpoint")
        }
        out += chunk("finish")
        return out
    }

    fun remixLevel(course: Remix.Course): Level = stitched(remixChunks(course))

    /**
     * The worlds played under low gravity (batch 38): those whose every stage has a
     * `gravity: low` line (World 9, the Moon).
     */
    val lowGravityWorlds: Set<Int> by lazy {
        stages.groupBy { it.id.substringBefore('-').toIntOrNull() ?: 0 }
            .filter { (w, list) -> w >= 1 && list.all { it.lowGravity } }.keys
    }

    /**
     * The chunks that belong to the Moon (batch 38): used by a stage or bonus stage under low
     * gravity, and by no other. Each keeps its low gravity wherever it is laid ([stitched]): in a
     * remix, and in the tests that try a chunk on its own.
     */
    val lowGravityChunks: Set<String> by lazy {
        val all = stages + bonus
        val low = all.filter { it.lowGravity }.flatMap { it.chunks }.toSet()
        val earth = all.filter { !it.lowGravity }.flatMap { it.chunks }.toSet()
        low - earth
    }

    /** The remix pieces that keep the Moon's low gravity wherever they are stitched in: [lowGravityChunks] among them. */
    val lowGravityPieces: Set<String> by lazy {
        remixPool.values.flatten().map { it.name }.filter { it in lowGravityChunks }.toSet()
    }

    /**
     * [chunks] laid end to end as a remix lays them: each Moon chunk ([lowGravityChunks]) keeps its
     * low gravity over its own columns, so a piece plays the same in any course.
     */
    fun stitched(chunks: List<Chunk>): Level {
        val level = Level.of(chunks)
        for ((i, start) in level.chunkStarts.withIndex()) {
            if (start.second !in lowGravityChunks) continue
            level.addLowGravity(start.first, start.first + chunks[i].width * Config.TILE)
        }
        return level
    }

    /** Can [course] be built from this content (each of its worlds may lack pieces, not all)? */
    fun remixBuildable(course: Remix.Course): Boolean = course.worlds.any { !remixPool[it].isNullOrEmpty() }

    /** [course]'s par in ticks ([Remix.par]); 0 when it can't be built. */
    fun remixPar(course: Remix.Course): Int = if (remixBuildable(course)) Remix.par(Game.remix(course, this)) else 0

    /** [course]'s content stamp ([Remix.stamp]); "" when it can't be built. */
    fun remixStamp(course: Remix.Course): String = if (remixBuildable(course)) Remix.stamp(remixChunks(course)) else ""

    companion object {
        /** The timed power-ups a slot can hold, in the order stages hand them out. */
        val POWER_KINDS = listOf(EntityKind.MAGNET, EntityKind.MEGA, EntityKind.ROCKET)

        /** Endless chunks from this index on lean more and more on the hardest allowed ([endlessLevel]). */
        const val HARD_RAMP_FROM = 16

        /**
         * The hard share's slope: it grows by 1 / [HARD_RAMP_CHUNKS] a chunk from [HARD_RAMP_FROM],
         * so it reaches [HARD_SHARE_MAX] (0.75) 90 chunks in, at chunk 106, and stays there.
         */
        const val HARD_RAMP_CHUNKS = 120

        /** Endless chunk [i]'s chance of being drawn from the hardest chunks alone (0 before [HARD_RAMP_FROM]). */
        fun hardShare(i: Int): Float = if (i < HARD_RAMP_FROM) 0f else minOf(HARD_SHARE_MAX, (i - HARD_RAMP_FROM).toFloat() / HARD_RAMP_CHUNKS)

        /** The most of an Endless run's picks that are drawn from the hardest chunks alone. */
        const val HARD_SHARE_MAX = 0.75f

        /** Endless: one chunk in this many is a power-up piece. */
        const val POWER_EVERY = 6

        /** The chunk stages use for their checkpoints, where their power-up slots go. */
        const val CHECKPOINT = "checkpoint"

        /** Where in the checkpoint chunk a power-up slot goes: three tiles past the flag, on the ground. */
        const val SLOT_COL = 8
        const val SLOT_ROW = 2

        /** The game's own content, read once. */
        val default: Content by lazy { load() }

        fun load(): Content =
            parse(resource("levels/chunks.txt"), resource("levels/stages.txt"), resource("levels/feathers.txt"), resource("levels/bonus.txt"), resource("levels/credits.txt"))

        // The level text is compiled in (core/build.gradle.kts, generateLevelText): no file or resource
        // loading, so every platform reads the same strings.
        internal fun resource(path: String): String =
            LevelText.get(path) ?: throw IllegalStateException("missing level text $path")

        fun parse(chunkText: String, stageText: String, featherText: String = "", bonusText: String = "", creditsText: String = ""): Content {
            val chunks = LinkedHashMap<String, Chunk>()
            for ((header, body) in sections(chunkText)) {
                val parts = header.split(Regex("\\s+"))
                val name = parts[0]
                var difficulty = 0
                var tags = emptySet<String>()
                for (p in parts.drop(1)) {
                    when {
                        p.startsWith("d=") -> difficulty = p.removePrefix("d=").toInt()
                        p.startsWith("tags=") -> tags = p.removePrefix("tags=").split(',').filter { it.isNotBlank() }.toSet()
                        else -> throw IllegalArgumentException("chunk $name: unknown setting '$p'")
                    }
                }
                require(name !in chunks) { "chunk '$name' is defined twice" }
                chunks[name] = Chunk.parse(name, difficulty, tags, body)
            }
            val stages = stageDefs(stageText, chunks)
            for (s in stages) require(!Bonus.isBonus(s.id)) { "stage ${s.id}: a bonus stage goes in bonus.txt" }
            val bonus = stageDefs(bonusText, chunks)
            for (s in bonus) require(Bonus.isBonus(s.id)) { "bonus.txt: '${s.id}' is not a bonus stage id like 1-B" }
            require(bonus.map { it.id }.toSet().size == bonus.size) { "bonus.txt lists a stage twice" }
            val feathers = Feathers.parse(featherText)
            for (id in feathers.keys) require(stages.any { it.id == id }) { "feathers.txt lists unknown stage '$id'" }
            val credits = stageDefs(creditsText, chunks)
            require(credits.size <= 1 && credits.all { Credits.isCredits(it.id) }) { "credits.txt holds the one stage '${Credits.STAGE_ID}'" }
            return Content(chunks, stages, feathers, bonus, credits.firstOrNull())
        }

        /** The stages in [text] (`stages.txt` or `bonus.txt`), their chunks checked against [chunks]. */
        private fun stageDefs(text: String, chunks: Map<String, Chunk>): List<StageDef> =
            sections(text).map { (header, body) ->
                val id = header.substringBefore(' ')
                val name = header.substringAfter(' ', "").trim()
                // Optional "look: <time> <weather>", "backdrop: <name>" and "gravity: low" lines, before the chunks
                // (in either order, each at most once).
                val head = body.takeWhile { HEADER.matches(it.trim()) }
                for (i in head.size until body.size) {
                    require(!HEADER.matches(body[i].trim())) { "stage $id: the ${body[i].trim().substringBefore(':')}: line comes before the chunks" }
                }
                fun setting(key: String): String? {
                    val lines = head.filter { it.trim().startsWith("$key:") }
                    require(lines.size <= 1) { "stage $id has more than one $key: line" }
                    return lines.firstOrNull()?.trim()?.removePrefix("$key:")
                }
                val look = try {
                    setting("look")?.let(StageLook::parse) ?: StageLook.DEFAULT
                } catch (e: IllegalArgumentException) {
                    throw IllegalArgumentException("stage $id: ${e.message}", e)
                }
                val backdrop = try {
                    setting("backdrop")?.let(StageBackdrop::parse) ?: StageBackdrop.DEFAULT
                } catch (e: IllegalArgumentException) {
                    throw IllegalArgumentException("stage $id: ${e.message}", e)
                }
                val list = body.drop(head.size).flatMap { it.trim().split(Regex("\\s+")) }.filter { it.isNotEmpty() }
                list.forEach { require(it in chunks) { "stage $id uses unknown chunk '$it'" } }
                val gravity = setting("gravity")?.trim()
                require(gravity == null || gravity == "low") { "stage $id: gravity is 'low' or left out, not '$gravity'" }
                StageDef(id, name, list, look, backdrop, lowGravity = gravity == "low")
            }

        /** A stage's setting line: `look:`, `backdrop:` or `gravity:` (a chunk name never has a colon). */
        private val HEADER = Regex("^(look|backdrop|gravity):.*")

        /** Splits text into `=== header` sections of non-blank lines; `;` starts a comment line. */
        private fun sections(text: String): List<Pair<String, List<String>>> {
            val out = ArrayList<Pair<String, List<String>>>()
            var header: String? = null
            var body = ArrayList<String>()
            for (raw in text.lines()) {
                val line = raw.trimEnd()
                if (line.startsWith(";")) continue
                if (line.startsWith("===")) {
                    header?.let { out += it to body }
                    header = line.removePrefix("===").trim()
                    body = ArrayList()
                } else if (line.isNotBlank()) {
                    requireNotNull(header) { "text before the first === header: '$line'" }
                    body += line
                }
            }
            header?.let { out += it to body }
            return out
        }
    }
}
