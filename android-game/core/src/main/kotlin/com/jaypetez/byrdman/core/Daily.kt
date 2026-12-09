package com.jaypetez.byrdman.core

/**
 * The daily challenge's fixed rules. Everyone gets the same course on the same date: the app
 * reads the phone's calendar date and turns it into a seed with [seed]; the game itself never
 * sees a clock.
 *
 * - **Course:** `start`, then [CHUNKS] Endless chunks picked from the seed (easier ones first),
 *   a checkpoint after every [CHECKPOINT_EVERY], then the finish flag ([Content.dailyChunks]).
 * - **Play:** like a stage: hearts, respawns at the last checkpoint, a finish. The speed ramps up
 *   with time as in Endless, so the run can always be finished.
 * - **Score:** as in Endless (coins, big coins, critters, distance), less [DEATH_COST] per death.
 */
object Daily {
    /** The game's stage id for the daily (it is never a world stage). */
    const val STAGE_ID = "daily"

    /** Endless chunks between the start and the finish. */
    const val CHUNKS = 24

    /** A checkpoint after this many chunks. */
    const val CHECKPOINT_EVERY = 8

    /** Points a death costs. */
    const val DEATH_COST = 200

    /**
     * The seed for the date [yyyymmdd] (20261126 is 26 November 2026). The digits go through a
     * fixed 64-bit mix (SplitMix64's finaliser), so neighbouring dates get unrelated courses and
     * the same date gives the same course on every phone.
     */
    fun seed(yyyymmdd: Int): Long {
        var z = yyyymmdd.toLong() * -0x61c8864680b583ebL + 0x0B1D_DA11L // the golden-ratio step, plus a salt
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }
}
