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
 * It guards whatever its [For] says: a purchase, erasing the save (#180), or a link out of the
 * game (the privacy policy, #138).
 */
object ParentGate {
    /** What passing the check does. */
    enum class For(val purchase: Boolean) {
        /** Buy Full Flight. */
        FULL_FLIGHT(true),
        /** Buy the Supporter Pack (dormant for 1.0, #132). */
        SUPPORTER(true),
        /** Erase all progress (Settings > DATA > RESET PROGRESS, #180). */
        ERASE(false),
        /** Open the privacy policy in the phone's browser (Settings > ABOUT > PRIVACY POLICY, #138): a link out of the game. */
        PRIVACY(false),
    }

    /** One question: "[a] + [b]" or "[a] × [b]" ([times]). */
    data class Question(val a: Int, val b: Int, val times: Boolean) {
        val answer get() = if (times) a * b else a + b
        val text get() = if (times) "What is $a × $b?" else "What is $a + $b?"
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
     */
    fun next(random: Random, not: Question? = null): Question {
        while (true) {
            val q = if (random.nextBoolean()) {
                Question(random.nextInt(4, 10), random.nextInt(4, 10), times = true)
            } else {
                Question(random.nextInt(11, 60), random.nextInt(11, 40), times = false)
            }
            if (q != not) return q
        }
    }

    /** [q] as the activity keeps it ("a,b,x" or "a,b,+"): an open question outlives the app being killed (#263). */
    fun encode(q: Question): String = "${q.a},${q.b},${if (q.times) "x" else "+"}"

    /** A question [encode] wrote, or null for none, or for anything [next] could never ask (a hand-edited file). */
    fun decode(s: String?): Question? {
        val parts = s?.split(',') ?: return null
        if (parts.size != 3) return null
        val a = parts[0].toIntOrNull() ?: return null
        val b = parts[1].toIntOrNull() ?: return null
        val q = when (parts[2]) {
            "x" -> Question(a, b, times = true)
            "+" -> Question(a, b, times = false)
            else -> return null
        }
        val fair = if (q.times) a in 4..9 && b in 4..9 else a in 11..59 && b in 11..39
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
