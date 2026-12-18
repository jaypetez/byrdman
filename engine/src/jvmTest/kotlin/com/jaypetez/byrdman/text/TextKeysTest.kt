package com.jaypetez.byrdman.text

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import java.io.File
import kotlin.test.Test

/**
 * Every key the shared code asks [Text] for has an English entry (#17), so no screen can show a bare
 * key, and every English entry is asked for, so the table doesn't fill with dead words. Reads the
 * sources: a key is a string literal inside `Text[...]` or a `Text.format(...)`'s first argument.
 * Keys built at run time (badges, stats, settings tabs) are checked by `EnglishTextTest`.
 */
class TextKeysTest {
    private val sources = File("src/commonMain/kotlin").walkTopDown()
        .filter { it.isFile && it.extension == "kt" && it.name != "English.kt" }
        .associate { it.name to it.readText() }

    /** The literal keys asked for in [text]. */
    private fun keysIn(text: String): List<String> {
        val calls = Regex("""Text\[([^\]]*)]""").findAll(text).map { it.groupValues[1] } +
            Regex("""Text\.format\(\s*(if \([^)]*\) "[^"]*" else "[^"]*"|"[^"]*")""").findAll(text).map { it.groupValues[1] }
        return calls.flatMap { Regex(""""([a-z0-9_]+)"""").findAll(it).map { m -> m.groupValues[1] } }.toList()
    }

    /** The keys made at run time, by prefix: badges, stats, settings tabs, world names, day and month names, and counts. */
    private val built = listOf("achievement_", "stat_", "settings_tab_", "world_", "month_short_", "day_short_", "count_", "event_title_", "event_card_", "skin_", "hat_", "upgrade_", "bird_", "tutorial_", "ride_", "button_", "sensitivity_", "text_size_", "goals_tab_", "shop_tab_")

    @Test
    fun `every key asked for has English`() {
        val asked = sources.flatMap { (name, text) -> keysIn(text).map { name to it } }
        assertTrue("the scan finds the keys", asked.size > 100)
        val missing = asked.filter { (_, key) -> key !in English.keys }
        assertEquals("keys with no English", emptyList<Pair<String, String>>(), missing)
    }

    @Test
    fun `every English entry is asked for`() {
        val asked = sources.values.flatMap(::keysIn).toSet()
        val unused = English.keys.filter { it !in asked && built.none(it::startsWith) }
        assertEquals("English entries nothing asks for", emptyList<String>(), unused)
    }
}
