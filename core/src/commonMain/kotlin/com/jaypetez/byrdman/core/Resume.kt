package com.jaypetez.byrdman.core

/**
 * A stage run kept so it can be played on after the app's process is killed in the background
 * (#246): [Game.resumePoint] takes it from a paused run, and [Game.resume] plays on from it, at the
 * last checkpoint the run reached ([start]: 0 is the stage's start, 1 its first checkpoint, as in
 * [Game.practice]).
 *
 * What the run has earned so far comes back with it, as a respawn at that checkpoint would keep
 * it: its coins and big coins (and which ones are taken, so none is caught twice), the hearts it
 * lost and its retries (so a lost no-damage star stays lost), the enemies and bosses it beat (so
 * a boss's gate stays open), the snowboard sections whose flips already paid (so they don't pay
 * twice), the feathers it found, whether the game was slowed, and how far it had got ([reached]). The owner's rule (2026-12-03): a resumed run counts its
 * coins and stars, but earns **no time star and no Iron badge**, because its clock was broken
 * ([StageResult.resumed]). Iron runs are never kept: they have no checkpoints.
 *
 * Plain text for the app's save ([encode]), no clock and no randomness: the same point always
 * plays on the same way.
 */
data class ResumePoint(
    val stageId: String,
    /** The start point to play on from: 0 the stage's start, k its k-th checkpoint. */
    val start: Int,
    /** How many entities the level had (a check that the level is the one the run was on). */
    val entities: Int,
    val coins: Int,
    val bigCoins: Int,
    val heartsLost: Int,
    val deaths: Int,
    val enemies: Int,
    /** The feather tier the run looked for, and the feathers of it found in the run (bits). */
    val featherTier: Int = 0,
    val feathers: Int = 0,
    /** The game was slowed during the run: it stays assisted. */
    val slowed: Boolean = false,
    /** Entity ids taken (coins, checkpoints, pickups) and enemies and bosses defeated, ascending. */
    val taken: List<Int> = emptyList(),
    val defeated: List<Int> = emptyList(),
    /** The board ride sections whose flips have paid, by their marker's entity id, ascending. */
    val paidRides: List<Int> = emptyList(),
    /**
     * The furthest x the player had reached in the run, in whole units ([Game.reachedX]; save
     * version 16, #283): the resumed run's stats count only ground beyond it. 0 when unknown (a
     * point kept before it), so the stats then count from the checkpoint, as they did.
     */
    val reached: Int = 0,
) {
    /** `1-3,2,412,24,1,0,1,3,1,5,0,4.9.12,31,40,3104` (see [decode]). */
    fun encode(): String = listOf(
        stageId, start, entities, coins, bigCoins, heartsLost, deaths, enemies, featherTier, feathers,
        if (slowed) 1 else 0, taken.joinToString("."), defeated.joinToString("."), paidRides.joinToString("."), reached,
    ).joinToString(",")

    companion object {
        private val STAGE_ID = Regex("""\d+-\d+""")

        /**
         * Reads [encode]'s text, or null when it is damaged (a resume that can't be read is dropped,
         * never half-used). Text without the paid rides reads as none paid, and text without the
         * furthest x reached (a point kept before save version 16) reads it as 0: unknown.
         */
        fun decode(text: String?): ResumePoint? {
            if (text.isNullOrBlank()) return null
            val f = text.split(',')
            if (f.size !in 13..15 || !STAGE_ID.matches(f[0])) return null
            val n = f.subList(1, 11).map { it.toIntOrNull() ?: return null }
            if (n.any { it < 0 }) return null
            val slowed = when (n[9]) {
                0 -> false
                1 -> true
                else -> return null
            }
            fun ids(s: String): List<Int>? = if (s.isEmpty()) emptyList() else s.split('.').map { it.toIntOrNull()?.takeIf { v -> v >= 0 } ?: return null }
            val taken = ids(f[11]) ?: return null
            val defeated = ids(f[12]) ?: return null
            val paidRides = if (f.size >= 14) ids(f[13]) ?: return null else emptyList()
            val reached = if (f.size == 15) f[14].toIntOrNull()?.takeIf { it >= 0 } ?: return null else 0
            if (n[7] !in 0..Feathers.TIERS) return null
            return ResumePoint(
                f[0], start = n[0], entities = n[1], coins = n[2], bigCoins = n[3], heartsLost = n[4], deaths = n[5], enemies = n[6],
                featherTier = n[7], feathers = n[8], slowed = slowed, taken = taken, defeated = defeated, paidRides = paidRides,
                reached = reached,
            )
        }
    }
}
