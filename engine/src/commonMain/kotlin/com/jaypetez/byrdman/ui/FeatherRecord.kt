package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Feathers
import com.jaypetez.byrdman.core.StageDef
import com.jaypetez.byrdman.core.StageResult

/**
 * The hidden feathers found (batch 27, see core [Feathers]): per stage, per tier, which ones.
 * Pure Kotlin, saved in the progress line (version 9) as `fe.1-1=31,4,0` (each tier's bits).
 *
 * Feathers found count once their run finishes (a stage left part way keeps none), and add up
 * over runs: a tier is complete when every one of its feathers has been found in some finished
 * run. A stage looks for its first tier not yet complete ([tierFor]); a stage with every tier
 * complete shows its tier 3 feathers, all found.
 *
 * Completing a tier on every stage of a world earns that tier's feather hat (see
 * [com.jaypetez.byrdman.art.Cosmetics.FEATHER_HATS]), and tier 1 across a world opens that world's
 * secret bonus stage (batch 28 reads [tier1CompleteForWorld]).
 */
class FeatherRecord(
    /** The stages (for whole-world questions); the game's own by default. */
    private val stages: () -> List<StageDef> = { Content.default.stages },
    /** How many feathers stage `id` hides in a tier: from the content by default. */
    private val totals: (String, Int) -> Int = { id, tier -> Content.default.feathers[id]?.count { it.tier == tier } ?: 0 },
    /**
     * A stamp of stage `id`'s feather cells (see [stampOf]): saved beside its bits, so a save made
     * before `feathers.txt` was regenerated is noticed on reading (see [repair]).
     */
    private val stamps: (String) -> String = { id -> stampOf(Content.default.feathers[id].orEmpty()) },
) {
    private val found = HashMap<String, IntArray>()

    /** The stamps read with each stage's bits (cleared by [repair]). */
    private val readStamps = HashMap<String, String>()

    /** Whether each tier's hat is earned (index tier - 1), worked out once per change: the shop asks every frame. */
    private var hats: BooleanArray? = null

    /** Tests: how many times a stage's tier was looked up (checks that run every tick must not). */
    internal var lookups = 0
        private set

    /** The feathers of [tier] found in stage [id] (bits, in the level's feather order). */
    fun mask(id: String, tier: Int): Int = found[id]?.getOrNull(tier - 1) ?: 0

    /** How many feathers of [tier] stage [id] has found, and hides. */
    fun count(id: String, tier: Int): Int = Feathers.count(mask(id, tier))
    fun total(id: String, tier: Int): Int = totals(id, tier)

    /** Every feather of [tier] in stage [id] is found (false for a stage without feathers). */
    fun complete(id: String, tier: Int): Boolean {
        lookups++
        val n = totals(id, tier)
        return n > 0 && count(id, tier) == n
    }

    /** The tier a run of stage [id] looks for: its first one not complete, 3 when all are, 0 when it hides none. */
    fun tierFor(id: String): Int {
        if ((1..Feathers.TIERS).all { totals(id, it) == 0 }) return 0
        return (1..Feathers.TIERS).firstOrNull { !complete(id, it) } ?: Feathers.TIERS
    }

    /** Tiers of stage [id] complete (0 to 3). */
    fun tiersDone(id: String): Int = (1..Feathers.TIERS).count { complete(id, it) }

    /** The stages of [world] that hide feathers. */
    private fun worldStages(world: Int) = stages().filter { Progress.worldOf(it.id) == world && Feathers.hasFeathers(it.id) && total(it.id, 1) > 0 }

    /** Has every stage of [world] got all its [tier] feathers? (False for a world without feathers.) */
    fun tierCompleteForWorld(tier: Int, world: Int): Boolean {
        val list = worldStages(world)
        return list.isNotEmpty() && list.all { complete(it.id, tier) }
    }

    /** Every tier 1 feather of [world] is found: it opens the world's secret bonus stage (batch 28). */
    fun tier1CompleteForWorld(world: Int): Boolean = tierCompleteForWorld(1, world)

    /** [tier]'s feathers found over every stage of [world], and how many they hide (the bonus stage's hint, batch 28). */
    fun foundInWorld(tier: Int, world: Int): Pair<Int, Int> {
        val list = worldStages(world)
        return list.sumOf { minOf(count(it.id, tier), total(it.id, tier)) } to list.sumOf { total(it.id, tier) }
    }

    /**
     * Test hook (device tests): every feather of tiers 1 to [tier] in stage [id] found, as finished
     * runs would leave them. Nothing in the game calls it.
     */
    fun grantForTests(id: String, tier: Int) {
        if (!Feathers.hasFeathers(id)) return
        val a = found.getOrPut(id) { IntArray(Feathers.TIERS) }
        for (t in 1..tier.coerceIn(1, Feathers.TIERS)) a[t - 1] = Feathers.full(totals(id, t).coerceIn(0, 31))
        hats = null
    }

    /** The worlds whose [tier] is complete. */
    fun worldsComplete(tier: Int): List<Int> =
        stages().map { Progress.worldOf(it.id) }.distinct().filter { tierCompleteForWorld(tier, it) }

    /** Is [tier]'s feather hat earned: that tier complete across any one whole world? (Cached until the feathers change.) */
    fun hatEarned(tier: Int): Boolean {
        if (tier !in 1..Feathers.TIERS) return false
        val h = hats ?: BooleanArray(Feathers.TIERS) { worldsComplete(it + 1).isNotEmpty() }.also { hats = it }
        return h[tier - 1]
    }

    /**
     * The feathers still to find in the worlds [open] says are playable (Full Flight's): what a
     * feather mission can still count. Training hides none.
     */
    fun left(open: (Int) -> Boolean): Int = playable(open).sumOf { id ->
        (1..Feathers.TIERS).sumOf { t -> (totals(id, t) - count(id, t)).coerceAtLeast(0) }
    }

    /** The tiers (over every playable stage) not yet complete: what "find every feather of a tier" can still count. */
    fun setsLeft(open: (Int) -> Boolean): Int = playable(open).sumOf { id -> (1..Feathers.TIERS).count { t -> totals(id, t) > 0 && !complete(id, t) } }

    private fun playable(open: (Int) -> Boolean) =
        stages().map { it.id }.filter { Feathers.hasFeathers(it) && open(Progress.worldOf(it)) }

    /** Every feather of every tier in [world]. */
    fun worldComplete(world: Int): Boolean = (1..Feathers.TIERS).all { tierCompleteForWorld(it, world) }

    /** All feathers found, over every stage and tier. */
    fun totalFound(): Int = found.values.sumOf { a -> a.sumOf { Feathers.count(it) } }

    /**
     * A finished run's feathers. Practice, Iron and runs that looked for no tier bring none.
     * Returns true when a feather was new.
     */
    fun record(result: StageResult): Boolean {
        if (result.practice || result.iron || result.featherTier !in 1..Feathers.TIERS || result.feathers == 0) return false
        val id = result.stageId
        if (!Feathers.hasFeathers(id)) return false
        val tier = result.featherTier
        // Only the tier this stage is on: a stale run (one started before the tier changed) adds nothing elsewhere.
        if (tier != tierFor(id) && !complete(id, tier)) return false
        val limit = Feathers.full(totals(id, tier).coerceIn(0, 31))
        val now = (mask(id, tier) or result.feathers) and limit
        if (now == mask(id, tier)) return false
        found.getOrPut(id) { IntArray(Feathers.TIERS) }[tier - 1] = now
        hats = null
        return true
    }

    fun clear() {
        found.clear()
        readStamps.clear()
        hats = null
    }

    /**
     * Save keys, added to [Progress.encode]: `fe.<stage>=<tier 1 bits>,<tier 2 bits>,<tier 3 bits>@<stamp>`,
     * only for stages with any. The stamp ties the bits to the cells they were found in.
     */
    fun encode(): List<String> =
        found.toSorted().filterValues { a -> a.any { it != 0 } }.map { (id, a) -> "fe.$id=${a.joinToString(",")}@${stamps(id)}" }

    /** Reads one save key. Returns false if it isn't one of ours. Junk is dropped. */
    internal fun decodeKey(key: String, raw: String): Boolean {
        if (!key.startsWith(PREFIX)) return false
        val id = key.removePrefix(PREFIX)
        if (!STAGE_ID.matches(id)) return true
        if ('@' in raw) readStamps[id] = raw.substringAfter('@')
        val parts = raw.substringBefore('@').split(',')
        val a = IntArray(Feathers.TIERS) { i -> (parts.getOrNull(i)?.toIntOrNull() ?: 0).coerceAtLeast(0) and Feathers.full(Feathers.PER_TIER) }
        if (a.any { it != 0 }) found[id] = a
        return true
    }

    /**
     * After decoding: a stage whose cells changed since its bits were saved (`feathers.txt`
     * regenerated: the stamp differs) keeps how many of each tier were found, now as its first
     * ones (a complete tier stays complete); bits past a stage's feathers are dropped; and a tier
     * counts only once the one before it is complete (an edited save can't skip ahead).
     */
    internal fun repair() {
        hats = null
        val it = found.entries.iterator()
        while (it.hasNext()) {
            val (id, a) = it.next()
            val stamp = readStamps[id]
            if (stamp != null && stamp != stamps(id)) {
                for (t in 1..Feathers.TIERS) a[t - 1] = Feathers.full(minOf(Feathers.count(a[t - 1]), totals(id, t).coerceIn(0, 31)))
            }
            for (t in 1..Feathers.TIERS) {
                a[t - 1] = a[t - 1] and Feathers.full(totals(id, t).coerceIn(0, 31))
                if (t > 1 && !complete(id, t - 1)) a[t - 1] = 0
            }
            if (a.all { v -> v == 0 }) it.remove()
        }
        readStamps.clear()
    }

    companion object {
        /** The results screen's feather line for [r], or null for a run that looked for no tier. */
        fun resultNote(r: StageResult): String? {
            if (r.featherTier == 0 || r.practice) return null
            val name = com.jaypetez.byrdman.art.FeatherArt.name(r.featherTier)
            val n = Feathers.count(r.feathers or r.feathersHad)
            return when {
                r.featherTierComplete && r.feathers != 0 && r.featherTier < Feathers.TIERS ->
                    Text.format("feathers_tier_done", name, com.jaypetez.byrdman.art.FeatherArt.name(r.featherTier + 1))
                r.featherTierComplete && r.feathers != 0 -> Text["feathers_all_done"]
                else -> Text.format("feathers_count", name, n, r.totalFeathers)
            }
        }

        const val PREFIX = "fe."

        /** A stage's feather cells as a short stamp (32-bit FNV-1a of them in order, hex). */
        fun stampOf(spots: List<Feathers.Spot>): String {
            var h = 0x811C9DC5.toInt()
            for (s in spots) for (ch in "${s.tier}:${s.col},${s.row};") {
                h = h xor ch.code
                h *= 0x01000193
            }
            return h.toUInt().toString(16)
        }
        private val STAGE_ID = Regex("""\d+-\d+""")
    }
}
