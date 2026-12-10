package com.jaypetez.byrdman.core

/**
 * Remix mode's fixed rules: a quick run of short stage pieces stitched together from a seed,
 * drawn from every world the player has unlocked (see DESIGN.md, "Remix mode").
 *
 * - **A course** ([Course]) is a seed, a length ([LENGTHS]: 5 or 10 pieces) and the worlds it
 *   draws from. The same course always builds the same level ([Content.remixChunks]), so it can be
 *   replayed, raced as a ghost, and recorded in a [Replay].
 * - **Pieces** are single chunks from the world stages ([Content.remixPool]): never a boss arena,
 *   gate, checkpoint, start, finish or ride chunk, never one used only in Training, never one whose
 *   flood, chase or darkness runs on past its own end, and only chunks that start on plain
 *   two-row ground and end on solid ground, so any two of them join. Each chunk belongs to the
 *   first world whose stages use it (Training's shared pieces count as World 1).
 * - **Picking:** for each piece a world is picked from the course's worlds, then an unused chunk
 *   of that world (a world runs out only when every one of its chunks is in the course).
 * - **Play:** like a stage: the stage run speed, hearts, a checkpoint after every
 *   [CHECKPOINT_EVERY] pieces, respawns, a finish flag. It scores like a stage; the record is
 *   the time to the flag.
 */
object Remix {
    /** The game's stage id for a remix (it is never a world stage). */
    const val STAGE_ID = "remix"

    /** The last world a course can draw from (World 10, the Clockwork Tower). */
    const val MAX_WORLD = 10

    /** The lengths offered, in pieces. */
    val LENGTHS = listOf(5, 10)

    /** A checkpoint after this many pieces (none after the last). */
    const val CHECKPOINT_EVERY = 3

    /** Seeds are 0 until this: six digits, short enough to show and read out. */
    const val SEEDS = 1_000_000

    /**
     * One remix course: [seed] (0 until [SEEDS]), [pieces] (one of [LENGTHS]) and the [worlds] it
     * draws from (world numbers 1 to [MAX_WORLD], kept sorted). Encoded as `5_12345_482913`
     * ([encode]): a digit a world, World 10 (batch 39) as `0`, so every older course reads as it did.
     */
    data class Course(val seed: Long, val pieces: Int, val worlds: List<Int>) {
        init {
            require(seed in 0 until SEEDS) { "remix seed $seed is out of range" }
            require(pieces in LENGTHS) { "a remix is ${LENGTHS.joinToString(" or ")} pieces, not $pieces" }
            require(worlds.isNotEmpty() && worlds.all { it in 1..MAX_WORLD }) { "remix worlds must be 1-$MAX_WORLD: $worlds" }
            require(worlds == worlds.distinct().sorted()) { "remix worlds must be sorted and distinct: $worlds" }
        }

        fun encode() = "${pieces}_${worlds.joinToString("") { if (it == 10) "0" else "$it" }}_$seed"

        companion object {
            /** [worlds] in any order, repeats dropped. */
            fun of(seed: Long, pieces: Int, worlds: Collection<Int>) = Course(seed, pieces, worlds.distinct().sorted())

            /** Reads [encode]'s text, or throws [IllegalArgumentException]. */
            fun decode(text: String): Course {
                val parts = text.split('_')
                require(parts.size == 3 && parts[1].isNotEmpty() && parts[1].all { it in '0'..'9' }) { "Damaged remix course: $text" }
                val pieces = requireNotNull(parts[0].toIntOrNull()) { "Damaged remix course: $text" }
                val seed = requireNotNull(parts[2].toLongOrNull()) { "Damaged remix course: $text" }
                // `0` is World 10, last in a course's sorted worlds.
                val worlds = parts[1].map { if (it == '0') 10 else it - '0' }
                require(worlds == worlds.distinct().sorted()) { "Damaged remix course: $text" }
                return Course(seed, pieces, worlds)
            }
        }
    }

    /**
     * A course seed from any number (the app passes the clock, so each play gets a new one):
     * mixed (SplitMix64's finaliser) and brought into 0 until [SEEDS].
     */
    fun seedFrom(any: Long): Long {
        var z = any * -0x61c8864680b583ebL + 0x5EED_0F_3E3L
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return floorMod(z xor (z ushr 31), SEEDS.toLong())
    }

    /**
     * A remix's par: the ticks a clean run takes from the start to the finish flag at the stage
     * run speed (the bird can't stop, so time is mostly the course's width). Records rank by the
     * time over par, so a short draw is no advantage. Deterministic: it reads only the level.
     */
    fun par(game: Game): Int {
        val finish = game.level.entities.first { it.kind == EntityKind.FINISH }
        val distance = finish.x + Config.TILE / 2f - game.player.centerX
        return kotlin.math.ceil(distance / Config.RUN_SPEED).toInt()
    }

    /**
     * The content stamp of a built course: its pieces' names, hashed (32-bit FNV-1a, 8 hex digits).
     * A best keeps it, so a content change that builds a different level from the same course
     * text is caught.
     */
    fun stamp(chunks: List<Chunk>): String {
        var h = 0x811C9DC5.toInt()
        for (ch in chunks.joinToString(",") { it.name }) {
            h = h xor ch.code
            h *= 0x01000193
        }
        return h.toUInt().toString(16).padStart(8, '0')
    }

    /** Can [chunk] join any other remix piece on either side (plain two-row ground in, solid ground out)? */
    fun joins(chunk: Chunk): Boolean {
        val first = 0
        val last = chunk.width - 1
        val ground = { c: Int, r: Int -> chunk.tile(c, r) == Tile.SOLID || chunk.tile(c, r) == Tile.ICE }
        val entry = ground(first, 0) && ground(first, 1) && (2..3).none { chunk.tile(first, it).solid }
        val exit = ground(last, 0) && ground(last, 1)
        return entry && exit
    }

    /** Does every flood, chase and darkness [chunk] starts also end inside it? */
    fun selfContained(chunk: Chunk): Boolean = Level.of(listOf(chunk)).sections.all { it.to != Float.POSITIVE_INFINITY }

    /**
     * Never in a remix: bosses, checkpoints and finish flags (the course adds its own), and rides
     * (batch 31): a ride is a stage's set piece, tuned to the chunks around it, and leaving them out
     * keeps every remix course exactly as it was before rides.
     */
    fun excludedKind(kind: EntityKind) =
        kind.boss || kind == EntityKind.CHECKPOINT || kind == EntityKind.FINISH || kind.ride != null || kind == EntityKind.RIDE_END

    /** Has [chunk] a boss gate (a remix has no boss to open it)? */
    fun gated(chunk: Chunk): Boolean = (0 until chunk.width).any { c -> (0 until Config.VIEW_ROWS).any { chunk.tile(c, it) == Tile.GATE } }

    /** The chunk names the course itself puts in (never picked as a piece). */
    val FIXED = setOf("start", "checkpoint", "finish")
}
