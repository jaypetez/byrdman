package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Bonus
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageResult

/**
 * The secret bonus stages' coin bests (batch 28), one per world: the most coins picked up in one
 * finished run. Pure Kotlin, saved in the progress line (version 11) as `bn.1=121` (the world,
 * then the coins). Whether a bonus stage is open is never saved: it is worked out from the
 * feathers ([BonusRules.open]).
 *
 * Pay (polish P4, #88): a bonus stage pays its coins in full on its first finish each day, and
 * [REPEAT_PERCENT] of them on every other finish that day. Per world it keeps the days already paid
 * in full and the last of them (version 12, `bd.1=20420/20418,20420`: epoch days), read with the
 * daily's clock rules ([DailyRecord]): a date already paid in full never pays in full again (so
 * switching the phone's date back and forth pays nothing extra), a new later date pays in full, a
 * date up to a time zone behind the last pays the repeat rate, and a last day further ahead than
 * that was a wrong clock: it is forgotten, so the real date pays in full if it wasn't paid already
 * (nobody is locked out of the full pay).
 */
class BonusRecord(
    /** How many coins world `w`'s bonus stage holds, or null when it has none: from the content by default. */
    private val totals: (Int) -> Int? = ::contentTotal,
) {
    private val best = java.util.TreeMap<Int, Int>()
    /** Per world, the last day ([java.time.LocalDate.toEpochDay]) its bonus stage paid in full (forgotten after a wrong clock). */
    private val fullDay = java.util.TreeMap<Int, Long>()
    /** Per world, the days already paid in full, oldest first (at most [DailyRecord.PAID_MEMORY]). */
    private val paidDays = java.util.TreeMap<Int, java.util.TreeSet<Long>>()

    /** The day world [world]'s bonus stage last paid in full, or null. */
    fun lastFullDay(world: Int): Long? = fullDay[world]

    /** The days world [world]'s bonus stage paid in full. */
    fun paidDays(world: Int): Set<Long> = paidDays[world] ?: emptySet()

    /** Would a finish of world [world]'s bonus stage on [day] pay in full? The daily's claim rule ([DailyRecord.claimed]). */
    fun fullPayOn(world: Int, day: Long): Boolean {
        if (day in paidDays(world)) return false
        val last = fullDay[world] ?: return true
        return day > last || DailyRecord.clockWasWrong(last, day)
    }

    /** World [world]'s best, or null before its bonus stage is first finished. */
    fun best(world: Int): Int? = best[world]

    /** How many coins world [world]'s bonus stage holds (0 when it has none). */
    fun total(world: Int): Int = totals(world) ?: 0

    /**
     * A finished bonus run: keeps its coins if they beat the best. Returns what it did. Practice
     * and Iron never reach here (a bonus stage has neither), and the menus never pass a demo run.
     */
    fun record(result: StageResult, day: Long): BonusOutcome? {
        val world = Bonus.worldOf(result.stageId) ?: return null
        if (result.practice || result.iron) return null
        val before = best[world]
        val coins = result.coins.coerceIn(0, total(world).takeIf { it > 0 } ?: result.coins)
        val newBest = before == null || coins > before
        if (newBest) best[world] = coins
        // The last day paid was in the future (a wrong clock): forget it, so real dates count again.
        fullDay[world]?.let { if (DailyRecord.clockWasWrong(it, day)) fullDay.remove(world) }
        val full = fullPayOn(world, day)
        if (full) {
            fullDay[world] = day
            val paid = paidDays.getOrPut(world) { java.util.TreeSet() }
            paid += day
            while (paid.size > DailyRecord.PAID_MEMORY) paid.pollFirst()
        }
        return BonusOutcome(world, coins, total(world), before, newBest, full, pay(coins, full))
    }

    /** What a run would do, without keeping anything (a demo run, the autopilot playing): it pays nothing. */
    fun shown(result: StageResult, day: Long): BonusOutcome? {
        val world = Bonus.worldOf(result.stageId) ?: return null
        return BonusOutcome(world, result.coins, total(world), best[world], false, fullPayOn(world, day), 0)
    }

    fun clear() {
        best.clear()
        clearPayDays()
    }

    /** Forgets the full-pay days only: a save from before version 12 had none, so any there is junk. */
    internal fun clearPayDays() {
        fullDay.clear()
        paidDays.clear()
    }

    /**
     * Save keys, added to [Progress.encode]: `bn.<world>=<best coins>` for each world finished, then
     * `bd.<world>=<last day or -1>/<days paid in full>` for each world paid in full (version 12).
     */
    fun encode(): List<String> = best.map { (w, c) -> "$PREFIX$w=$c" } +
        paidDays.filterValues { it.isNotEmpty() }.map { (w, days) -> "$DAY_PREFIX$w=${fullDay[w] ?: -1}/${days.joinToString(",")}" }

    /** Reads one save key. Returns false if it isn't one of ours. Junk is dropped. */
    internal fun decodeKey(key: String, raw: String): Boolean {
        if (key.startsWith(DAY_PREFIX)) {
            val world = key.removePrefix(DAY_PREFIX).toIntOrNull() ?: return true
            fun day(t: String) = t.toLongOrNull()?.takeIf { it in 0..DailyRecord.MAX_DAY }
            val days = raw.substringAfter('/', "").split(',').mapNotNull(::day).sorted().takeLast(DailyRecord.PAID_MEMORY)
            if (days.isEmpty()) return true
            paidDays[world] = java.util.TreeSet(days)
            // The last day must be one of the days paid; otherwise none (as after a wrong clock).
            day(raw.substringBefore('/'))?.takeIf { it in days }?.let { fullDay[world] = it } ?: fullDay.remove(world)
            return true
        }
        if (!key.startsWith(PREFIX)) return false
        val world = key.removePrefix(PREFIX).toIntOrNull() ?: return true
        val coins = raw.toIntOrNull()?.takeIf { it >= 0 } ?: return true
        best[world] = coins
        return true
    }

    /** After decoding: a world without a bonus stage is dropped, and a best can't be more than the stage's coins. */
    internal fun repair() {
        val it = best.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            val total = totals(e.key)
            if (total == null) it.remove() else e.setValue(minOf(e.value, total))
        }
        fullDay.keys.retainAll { totals(it) != null }
        paidDays.keys.retainAll { totals(it) != null }
    }

    companion object {
        const val PREFIX = "bn."

        /** The days paid in full, per world (version 12). */
        const val DAY_PREFIX = "bd."

        /** A bonus finish after the day's first pays this share of its coins (rounded down). */
        const val REPEAT_PERCENT = 25

        /** What a finish with [coins] pays: all of them, or [REPEAT_PERCENT] of them. */
        fun pay(coins: Int, full: Boolean) = if (full) coins else coins * REPEAT_PERCENT / 100

        /**
         * The results' pay lines, in words a young player reads at a glance: no decimals, and not
         * "daily" (that is the daily challenge). The first says the full pay is used up for today.
         */
        const val FULL_LINE = "First play today: every coin is yours! Next plays: 1 in 4."
        const val REPEAT_LINE = "Bonus coins today: 1 in 4. All of them again tomorrow!"

        private val contentTotals: Map<Int, Int> by lazy {
            val c = Content.default
            c.bonus.associate { s -> Bonus.worldOf(s.id)!! to Bonus.coins(c.levelFor(s)) }
        }

        private fun contentTotal(world: Int): Int? = contentTotals[world]
    }
}

/**
 * What a finished bonus run did: [coins] of the stage's [total], the [before] best (null on a
 * first clear), whether it is a [newBest], whether it paid in [full], and what it [paid].
 */
data class BonusOutcome(
    val world: Int,
    val coins: Int,
    val total: Int,
    val before: Int?,
    val newBest: Boolean,
    /** The run paid every coin (its world's first finish today), not [BonusRecord.REPEAT_PERCENT] of them. */
    val full: Boolean = true,
    /** Coins paid into the wallet (0 for a run that records nothing). */
    val paid: Int = 0,
) {
    /** The results' pay line: [BonusRecord.FULL_LINE] or [BonusRecord.REPEAT_LINE]. */
    val payLine get() = if (full) BonusRecord.FULL_LINE else BonusRecord.REPEAT_LINE

    /** Every coin of the stage in this run. */
    val allCoins get() = total > 0 && coins >= total

    /** The best now (this run's coins when they beat it). */
    val best get() = if (newBest) coins else before ?: coins
}
