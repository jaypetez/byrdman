package com.jaypetez.byrdman.ui

/**
 * Counted words for the player (issue #210): "1 star", "2 stars", "+1 coin". Every count the game
 * writes before a noun goes through here, so a translation later (#148) has one place to change.
 */
object Counts {
    /** "[n] [one]" for exactly one, else "[n] [many]" (zero is plural: "0 stars"). */
    fun of(n: Int, one: String, many: String = one + "s"): String = "$n ${if (n == 1) one else many}"

    /** "N star(s)". */
    fun stars(n: Int) = of(n, "star")

    /** "N coin(s)". */
    fun coins(n: Int) = of(n, "coin")

    /** "+N coin(s)": coins paid into the wallet. */
    fun plusCoins(n: Int) = "+${coins(n)}"

    /** "N day(s)". */
    fun days(n: Int) = of(n, "day")
}
