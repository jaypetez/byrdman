package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text

/**
 * Counted words for the player (issue #210): "1 star", "2 stars", "+1 coin". Every count the game
 * writes before a noun goes through here, so a translation later (#148) has one place to change.
 */
object Counts {
    /** "[n] [one]" for exactly one, else "[n] [many]" (zero is plural: "0 stars"). */
    fun of(n: Int, one: String, many: String = one + "s"): String = "$n ${if (n == 1) one else many}"

    /** "N star(s)". */
    fun stars(n: Int) = counted(n, "count_stars")

    /** "N coin(s)". */
    fun coins(n: Int) = counted(n, "count_coins")

    /** "+N coin(s)": coins paid into the wallet. */
    fun plusCoins(n: Int) = "+${coins(n)}"

    /** "N day(s)". */
    fun days(n: Int) = counted(n, "count_days")

    /** "N tile(s)". */
    fun tiles(n: Int) = counted(n, "count_tiles")

    /**
     * [n] with [key]'s noun from the table (#17): `<key>_one` for exactly one, else `<key>_other` (zero is
     * plural), the names Android's plurals use.
     */
    private fun counted(n: Int, key: String) = Text.format(if (n == 1) "${key}_one" else "${key}_other", n)
}
