package com.jaypetez.byrdman.text

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.ui.Counts
import com.jaypetez.byrdman.ui.Goals
import kotlin.test.Test

/** Counts through each table's plural rule (#17 stage 4): see [Text.count] and [Plural]. */
class TextCountTest {
    /** A stand-in for a language with one, few and many (its rule shaped like Polish's), that has only some forms. */
    private val slavic = object : Strings {
        val words = mapOf(
            "count_stars_one" to "%1\$d gwiazdka",
            "count_stars_few" to "%1\$d gwiazdki",
            "count_stars_many" to "%1\$d gwiazdek",
            "count_coins_other" to "%1\$d monet",
        )

        override fun lookup(key: String): String? = words[key]

        override fun plural(n: Int): Plural = when {
            n == 1 -> Plural.ONE
            n % 10 in 2..4 && n % 100 !in 12..14 -> Plural.FEW
            else -> Plural.MANY
        }
    }

    private fun <T> speaking(table: Strings, block: () -> T): T {
        val before = Text.strings
        Text.strings = table
        try {
            return block()
        } finally {
            Text.strings = before
        }
    }

    @Test
    fun `English counts one and other with zero plural`() {
        assertEquals("0 stars", Counts.stars(0))
        assertEquals("1 star", Counts.stars(1))
        assertEquals("2 stars", Counts.stars(2))
        assertEquals("+1 coin", Counts.plusCoins(1))
    }

    @Test
    fun `a table picks the form its own rule names`() = speaking(slavic) {
        assertEquals("1 gwiazdka", Counts.stars(1))
        assertEquals("3 gwiazdki", Counts.stars(3))
        assertEquals("5 gwiazdek", Counts.stars(5))
        assertEquals("12 gwiazdek", Counts.stars(12))
        assertEquals("22 gwiazdki", Counts.stars(22))
    }

    @Test
    fun `a missing form falls back to the table's other then to English`() = speaking(slavic) {
        assertEquals("the table's other", "3 monet", Counts.coins(3))
        assertEquals("English, as the table has no days", "1 day", Counts.days(1))
        assertEquals("English's own form for 5", "5 days", Counts.days(5))
    }

    @Test
    fun `a mission is counted and a table may give it forms`() {
        val jump = Goals.POOL.first { it.textKey == "mission_jump" }
        assertEquals("Jump 100 times", jump.text(100))
        val polish = object : Strings {
            override fun lookup(key: String): String? = mapOf("mission_jump_few" to "Skocz %1\$d razy", "mission_jump" to "Skocz %1\$d razy!")[key]
            override fun plural(n: Int): Plural = if (n % 10 in 2..4) Plural.FEW else Plural.MANY
        }
        speaking(polish) {
            assertEquals("Skocz 3 razy", jump.text(3))
            assertEquals("the plain key when the form is missing", "Skocz 5 razy!", jump.text(5))
        }
    }
}
