package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Daily
import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.core.StageResult
import kotlinx.datetime.LocalDate

/** What a finished daily run did to the daily record: shown on its results screen. */
data class DailyOutcome(
    /** The date the run was for. */
    val date: LocalDate,
    val score: Int,
    /** The day's best after this run (0 if none counts yet: only assisted runs). */
    val best: Int,
    val newBest: Boolean,
    /** Coins the daily reward paid (0: already paid for this date, or not payable). */
    val reward: Int,
    /** Days in a row as they stand after this run. */
    val streak: Int,
    val assisted: Boolean,
)

/**
 * The daily challenge's record: the best score of the day, the streak of days played in a row
 * (and the longest one), the last day finished and the days already paid. Pure Kotlin, saved
 * with [Progress]. Days are `LocalDate.toEpochDay()` numbers; the app reads the date, never the game.
 *
 * Rules:
 * - A day counts when its daily is **finished** (the flag reached). The first finish of a day
 *   pays [reward] coins: [REWARD] plus [STREAK_STEP] for every day of the streak before it (up
 *   to [STREAK_CAP] days). A date is paid at most once: the last [PAID_MEMORY] paid dates are
 *   remembered, so neither a replay nor setting the phone's date back to one of them pays again.
 * - The streak grows only when the day finished is the day after [lastDay]. A jump forward of more
 *   than a day starts it again at 1, so skipping ahead pays the base [REWARD], not a streak.
 * - The clock can be wrong either way, and it never locks the player out. A date up to
 *   [CLOCK_SLACK] behind [lastDay] (a trip west across time zones) can be played and sets that
 *   date's best, but pays nothing and leaves the streak alone. A [lastDay] further ahead than that
 *   was a wrong clock: it is forgotten (the streak ends) so the real date counts again. A date
 *   paid under that wrong clock, played again once the real calendar reaches it, counts toward the
 *   streak (and keeps its best) but doesn't pay twice.
 * - An assisted run (extra hearts or a slower game) pays the reward and keeps the streak, but sets
 *   no best: as in Endless, an assisted run is no record.
 *
 * What an offline game can't stop: a player who steps the phone's date forward one day at a time
 * and finishes a whole run on each earns that day's reward each time, as if the days had passed.
 * Each one costs a full run (about a minute), only dates not paid before pay, and a step of more
 * than a day keeps the reward at its base.
 */
class DailyRecord {
    /** The last day finished (and paid), or [NONE]. */
    var lastDay = NONE
        private set
    /** Days in a row up to [lastDay]. */
    var streak = 0
        private set
    /** The longest streak ever. */
    var longest = 0
        private set
    /** The day [best] belongs to, or [NONE]. */
    var bestDay = NONE
        private set
    var best = 0
        private set
    /** Dates already paid, oldest first (at most [PAID_MEMORY]). */
    private val paid = ArrayDeque<Long>()

    /** The best score set on [day] (0 if none). */
    fun bestOn(day: Long) = if (day == bestDay) best else 0

    /** [lastDay] is further ahead of [day] than any time zone explains: it was a wrong clock. */
    private fun wrongClock(day: Long) = clockWasWrong(lastDay, day)

    /** [day]'s reward can't be paid: it was paid already, or it is just behind the last day played. */
    fun claimed(day: Long) = day in paid || (lastDay != NONE && day <= lastDay && !wrongClock(day))

    /** The streak as it stands on [day]: broken (0) once a whole day has been missed or the clock was wrong. */
    fun streakOn(day: Long) = if (lastDay != NONE && day <= lastDay + 1 && !wrongClock(day)) streak else 0

    /**
     * [day] was paid already (under a clock set ahead) but not played since the real date reached
     * it: finishing it still moves the streak on, though it pays nothing.
     */
    fun streakPending(day: Long) = day in paid && (lastDay == NONE || day > lastDay)

    /** The daily card's reward line for [day]: what finishing it would pay, or that it was paid. */
    fun rewardLine(day: Long) = when {
        streakPending(day) -> STREAK_ONLY
        claimed(day) -> Text["daily_reward_claimed_short"]
        else -> Text.format("daily_reward_short", rewardOn(day))
    }

    /** The reward finishing [day] would pay now (0 if it is claimed). */
    fun rewardOn(day: Long) = if (claimed(day)) 0 else reward(streakAfter(day))

    private fun streakAfter(day: Long) = if (lastDay != NONE && day == lastDay + 1) streak + 1 else 1

    /** Records a finished daily run for [day]. The caller pays [DailyOutcome.reward] into the wallet. */
    fun record(day: Long, result: StageResult): DailyOutcome {
        val date = Dates.ofEpochDay(day)
        if (wrongClock(day)) {
            // The last day played was in the future: forget it, so real dates count again.
            lastDay = NONE
            streak = 0
        }
        // Any date the player can play keeps its best, even one just behind the last day played.
        val newBest = !result.assisted && (bestDay != day || result.score > best)
        if (newBest) {
            bestDay = day
            best = result.score
        }
        var reward = 0
        // A day after the last one played moves the streak on. One already paid (first played
        // under a clock set ahead) counts for the streak too, and keeps its best, but pays nothing.
        if (lastDay == NONE || day > lastDay) {
            streak = streakAfter(day)
            longest = maxOf(longest, streak)
            lastDay = day
            if (day !in paid) {
                reward = reward(streak)
                paid.addLast(day)
                while (paid.size > PAID_MEMORY) paid.removeFirst()
            }
        }
        return DailyOutcome(date, result.score, bestOn(day), newBest, reward, streakOn(day), result.assisted)
    }

    /** Forgets everything (Settings, "reset progress"). */
    fun clear() {
        lastDay = NONE
        streak = 0
        longest = 0
        bestDay = NONE
        best = 0
        paid.clear()
    }

    /** Save keys, added to [Progress.encode]. None of them looks like a stage id. */
    fun encode(): List<String> =
        listOf(
            "d.last=$lastDay", "d.streak=$streak", "d.top=$longest", "d.bday=$bestDay", "d.best=$best",
            "d.paid=${paid.joinToString(",")}",
        )

    /** Reads one save key. Returns false if it isn't one of ours. Damaged values read as none. */
    internal fun decodeKey(key: String, raw: String): Boolean {
        if (!key.startsWith("d.")) return false
        val value = raw.toLongOrNull()
        when (key) {
            "d.last" -> lastDay = value?.takeIf { it in 0..MAX_DAY } ?: NONE
            "d.streak" -> streak = (value ?: 0).coerceIn(0, MAX_STREAK).toInt()
            "d.top" -> longest = (value ?: 0).coerceIn(0, MAX_STREAK).toInt()
            "d.bday" -> bestDay = value?.takeIf { it in 0..MAX_DAY } ?: NONE
            "d.best" -> best = (value ?: 0).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
            "d.paid" -> {
                paid.clear()
                raw.split(',').mapNotNull { it.toLongOrNull()?.takeIf { d -> d in 0..MAX_DAY } }.distinct().sorted()
                    .takeLast(PAID_MEMORY).forEach(paid::addLast)
            }
        }
        return true
    }

    /**
     * After decoding: a streak needs a last day and can't be longer than the days the daily has
     * existed up to it; the longest is at least the streak and no longer than that either; a best
     * can't be newer than the last day played; the last day played was paid.
     */
    internal fun repair() {
        if (lastDay == NONE) {
            streak = 0
        } else {
            val possible = maxOf(1L, lastDay - FIRST_DAY + 1).coerceAtMost(MAX_STREAK).toInt()
            streak = streak.coerceIn(1, possible)
            longest = longest.coerceAtMost(possible)
            if (lastDay !in paid) {
                paid.addLast(lastDay)
                val sorted = paid.sorted().takeLast(PAID_MEMORY)
                paid.clear()
                sorted.forEach(paid::addLast)
            }
        }
        longest = maxOf(longest, streak)
        if (bestDay == NONE || lastDay == NONE || bestDay > lastDay) {
            bestDay = NONE
            best = 0
        }
    }

    companion object {
        const val NONE = -1L

        /** The card's reward line for a day paid already (under a clock set ahead): playing it still moves the streak on. Short enough for the card (#193). */
        val STREAK_ONLY get() = Text["daily_streak_only"]
        const val REWARD = 50
        const val STREAK_STEP = 10
        const val STREAK_CAP = 6

        /** Days behind the last day played that still count as the same clock (time zones). */
        const val CLOCK_SLACK = 1L

        /**
         * A [lastDay] further ahead of [day] than any time zone explains ([CLOCK_SLACK]) was set
         * under a wrong clock. Shared with [BonusRecord]'s once-a-day full pay (polish P4), so both
         * forgive a wrong clock the same way: never a lockout, the real date counts again.
         */
        fun clockWasWrong(lastDay: Long, day: Long) = lastDay != NONE && lastDay - day > CLOCK_SLACK

        /** How many paid dates are remembered. */
        const val PAID_MEMORY = 400

        /** No daily could be played before this: streaks can't be longer than the days since. */
        val FIRST_DAY = LocalDate(2026, 1, 1).epochDay

        /** 31 December 9999. */
        internal val MAX_DAY = LocalDate(9999, 12, 31).epochDay
        private const val MAX_STREAK = 1_000_000L

        /** The reward for a finish that makes a [streak] of days in a row: 50, 60, ... up to 100. */
        fun reward(streak: Int) = REWARD + STREAK_STEP * (streak.coerceIn(1, STREAK_CAP) - 1)

        /** The daily's seed for [date]: from its yyyymmdd digits, the same on every phone. */
        fun seedFor(date: LocalDate) = Daily.seed(date.year * 10000 + date.monthValue * 100 + date.day)

        /**
         * "THU 26 NOV 2026": the same on every phone, whatever its language. Written out as
         * `DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)` printed it, upper-cased
         * (the year is 4 digits for every date a daily can have: [FIRST_DAY] to [MAX_DAY]).
         */
        fun label(date: LocalDate): String =
            Text.format("date_label", Dates.dayShort(date), date.day, Dates.monthShort(date.monthValue), date.year.toString().padStart(4, '0')).uppercase()
    }
}
