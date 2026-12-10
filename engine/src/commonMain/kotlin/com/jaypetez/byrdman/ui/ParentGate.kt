package com.jaypetez.byrdman.ui

import kotlin.random.Random

/**
 * The grown-up check (issue #109, LAUNCH.md decision 5): a two-digit sum or a times-table question,
 * answered by typing the number on a keypad. There are no answer choices to guess from, so a child
 * tapping at random passes about 1 time in 100. Every try gets a new question (a question left with
 * back is asked again until it is answered, #263), and
 * [MISSES_BEFORE_WAIT] wrong answers in a row lock the keypad for [WAIT_TICKS]. No timer while
 * answering, no countdown and no pressure: back is always the way out. Play's own purchase sign-in
 * and Family Link approval still apply after it for a purchase.
 *
 * It guards whatever its [For] says (#32: the check comes before any price): the Full Flight
 * screen, the Support screen, a restore, erasing the save (#180), or a link out of the game (the
 * privacy policy, #138). Its own words ([why]) never name a product or a price.
 */
object ParentGate {
    /** What passing the check does. [purchase]: it leads to a screen that sells something. */
    enum class For(val purchase: Boolean) {
        /** Open the Full Flight screen: what it holds, its price, BUY and RESTORE (#32). */
        FULL_FLIGHT(true),
        /** Open the Support Byrdman screen, where the Supporter Pack is sold (dormant for 1.0, #132). */
        SUPPORTER(true),
        /** Ask the store for past purchases (Settings > DATA > RESTORE PURCHASE, #32). */
        RESTORE(false),
        /** Erase all progress (Settings > DATA > RESET PROGRESS, #180). */
        ERASE(false),
        /** Open the privacy policy in the phone's browser (Settings > ABOUT > PRIVACY POLICY, #138): a link out of the game. */
        PRIVACY(false),
    }

    /**
     * Which questions are asked. [STANDARD] everywhere. [HARD] is a review fallback for Apple's Kids
     * Category (guideline 1.3, #32, research/IOS.md §5): three-digit sums, or sums written in words.
     * Only the iOS shell may pick it, through [IOS_QUESTIONS], and it is off unless App Review asks
     * for a harder check.
     */
    enum class Questions { STANDARD, HARD }

    /**
     * The iOS build's question set: [Questions.STANDARD] until App Review objects to the check, then
     * [Questions.HARD]. Android never reads it.
     */
    val IOS_QUESTIONS = Questions.STANDARD

    /**
     * One question: "[a] + [b]" or "[a] × [b]" ([times]). [words]: a sum written out in words
     * ("forty-seven plus thirty-eight"), from the [Questions.HARD] set only.
     */
    data class Question(val a: Int, val b: Int, val times: Boolean, val words: Boolean = false) {
        val answer get() = if (times) a * b else a + b
        val text get() = when {
            words -> "What is ${inWords(a)} plus ${inWords(b)}?"
            times -> "What is $a × $b?"
            else -> "What is $a + $b?"
        }
    }

    /** Digits a typed answer can hold: enough for every answer, few enough that mashing ends quickly. */
    const val MAX_DIGITS = 3

    /** Wrong answers in a row before the keypad waits. */
    const val MISSES_BEFORE_WAIT = 3

    /** How long the keypad waits after [MISSES_BEFORE_WAIT] misses: 30 seconds of menu ticks (longer at a slower game speed, never shorter). */
    const val WAIT_TICKS = 30 * com.jaypetez.byrdman.core.Config.TICKS_PER_SECOND

    /**
     * A new question from [random]: half the time a times-table question from 4 × 4 to 9 × 9,
     * otherwise a sum of two two-digit numbers (11 to 59 plus 11 to 39). Every answer is two
     * digits (16 to 98), so random taps are right about 1 time in 100.
     * Never [not] (the question just missed), so a retry is never the same question.
     * With [set] at [Questions.HARD] it asks the harder ones ([hard]) instead.
     */
    fun next(random: Random, not: Question? = null, set: Questions = Questions.STANDARD): Question {
        while (true) {
            val q = when {
                set == Questions.HARD -> hard(random)
                random.nextBoolean() -> Question(random.nextInt(4, 10), random.nextInt(4, 10), times = true)
                else -> Question(random.nextInt(11, 60), random.nextInt(11, 40), times = false)
            }
            if (q != not) return q
        }
    }

    /**
     * The [Questions.HARD] set: half the time a sum of two three-digit numbers (101 to 599 plus 101
     * to 399, answers 202 to 997), otherwise a sum of two two-digit numbers written in words (21 to
     * 99 each, answers 42 to 198). Every answer fits [MAX_DIGITS].
     */
    private fun hard(random: Random): Question =
        if (random.nextBoolean()) {
            Question(random.nextInt(101, 600), random.nextInt(101, 400), times = false)
        } else {
            Question(random.nextInt(21, 100), random.nextInt(21, 100), times = false, words = true)
        }

    private val ONES = listOf("", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine")
    private val TEENS = listOf("ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
    private val TENS = listOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")

    /** [n] (1 to 99) in words: "seven", "fifteen", "forty", "forty-seven". */
    fun inWords(n: Int): String = when {
        n < 10 -> ONES[n]
        n < 20 -> TEENS[n - 10]
        n % 10 == 0 -> TENS[n / 10]
        else -> "${TENS[n / 10]}-${ONES[n % 10]}"
    }

    /**
     * What the check says under ASK A GROWN-UP: why it is there, for [gateFor]. Never a price, a
     * product's name or "buy" (#32): a child who reaches it learns only that a grown-up is needed.
     */
    fun why(gateFor: For): String = when (gateFor) {
        For.FULL_FLIGHT, For.SUPPORTER -> "The next part is for grown-ups: it is about purchases. A grown-up can type the answer to go on:"
        For.RESTORE -> "This asks the store about past purchases. A grown-up can type the answer to go on:"
        For.ERASE -> "This erases ALL progress: stars, coins, birds and outfits. A grown-up can type the answer to go on:"
        For.PRIVACY -> "The privacy policy opens in a web browser, outside the game. A grown-up can type the answer to go on:"
    }

    /** [q] as the activity keeps it ("a,b,x", "a,b,+" or "a,b,w"): an open question outlives the app being killed (#263). */
    fun encode(q: Question): String = "${q.a},${q.b},${if (q.words) "w" else if (q.times) "x" else "+"}"

    /** A question [encode] wrote, or null for none, or for anything [next] could never ask (a hand-edited file). */
    fun decode(s: String?): Question? {
        val parts = s?.split(',') ?: return null
        if (parts.size != 3) return null
        val a = parts[0].toIntOrNull() ?: return null
        val b = parts[1].toIntOrNull() ?: return null
        val q = when (parts[2]) {
            "x" -> Question(a, b, times = true)
            "+" -> Question(a, b, times = false)
            "w" -> Question(a, b, times = false, words = true)
            else -> return null
        }
        val fair = when {
            q.words -> a in 21..99 && b in 21..99
            q.times -> a in 4..9 && b in 4..9
            // A standard sum, or a hard set's three-digit one.
            else -> a in 11..59 && b in 11..39 || a in 101..599 && b in 101..399
        }
        return q.takeIf { fair }
    }

    /** [entry] with key [key] ("0" to "9", or [DEL]) pressed. */
    fun type(entry: String, key: String): String = when {
        key == DEL -> entry.dropLast(1)
        key.length == 1 && key[0].isDigit() && entry.length < MAX_DIGITS -> if (entry == "0") key else entry + key
        else -> entry
    }

    /** True when [entry] is [q]'s answer. */
    fun right(q: Question, entry: String): Boolean = entry.toIntOrNull() == q.answer

    const val DEL = "del"
    const val OK = "ok"

    /** Button ids: "gate:0" to "gate:9", "gate:del" and "gate:ok". */
    fun id(key: String) = "gate:$key"
}
