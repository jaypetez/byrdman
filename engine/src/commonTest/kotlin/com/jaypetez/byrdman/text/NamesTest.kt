package com.jaypetez.byrdman.text

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** `:core`'s names on the string table (#17 stage 3): see [Names]. */
class NamesTest {
    private val content = Content.default

    @Test
    fun `every stage bonus stage and the credits flight has a name with a key of its own`() {
        val all = content.stages + content.bonus + listOfNotNull(content.credits)
        val keys = all.map { Names.key(it.id) }
        assertEquals("one key per stage", keys.size, keys.toSet().size)
        for (k in keys) assertTrue("$k is legal as an Android resource name", Regex("[a-z][a-z0-9_]*").matches(k))
        assertEquals("stage_name_1_5", Names.key("1-5"))
        assertEquals("stage_name_10_b", Names.key("10-B"))
        assertEquals("stage_name_credits", Names.key("credits"))
        assertEquals("every named stage is listed", all.count { it.name.isNotBlank() }, Names.english(content).size)
        val english = Names.english(content)
        assertEquals("The Giant Crow", english["stage_name_1_5"])
        assertEquals("Petal Skyway", english["stage_name_1_b"])
        assertEquals("The Credits", english["stage_name_credits"])
    }

    @Test
    fun `a name is the level file's in English and the table's when it has one`() {
        val boss = content.stages.first { it.id == "1-5" }
        assertEquals(boss.name, Names.of(boss))
        val before = Text.strings
        try {
            Text.strings = Strings { key -> if (key == "stage_name_1_5") "Le Corbeau" else null }
            assertEquals("Le Corbeau", Names.of(boss))
            val other = content.stages.first { it.id == "1-1" }
            assertEquals("a name the table lacks stays English", other.name, Names.of(other))
        } finally {
            Text.strings = before
        }
    }
}
