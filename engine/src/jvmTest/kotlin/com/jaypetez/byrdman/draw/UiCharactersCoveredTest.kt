package com.jaypetez.byrdman.draw

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every character the UI can draw has a glyph in the pixel font, or a faithful stand-in (#31): each
 * character of every string and char literal in the shared code (:engine's and :core's commonMain,
 * `\uXXXX` escapes included), and every character of the licences page's text. A word added in a
 * script the font lacks (docs/research/FONT.md) fails here, not as a `?` on a player's screen.
 * Prices come from the store and go through PriceText (PixelFontTest).
 */
class UiCharactersCoveredTest {
    private fun dir(vararg c: String) = c.map(::File).first { it.isDirectory }

    private val literal = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"|'(\\\\u[0-9a-fA-F]{4}|[^'\\\\])'")
    private val escape = Regex("\\\\u([0-9a-fA-F]{4})")

    /** The characters of [line]'s literals (comment lines skipped), escapes decoded. */
    private fun chars(line: String): String {
        val t = line.trim()
        if (t.startsWith("*") || t.startsWith("//") || t.startsWith("/*")) return ""
        val out = StringBuilder()
        for (m in literal.findAll(line)) {
            val s = m.groupValues[1].ifEmpty { m.groupValues[2] }
            out.append(escape.replace(s) { it.groupValues[1].toInt(16).toChar().toString() })
        }
        return out.toString()
    }

    @Test
    fun everyCharacterTheSharedCodeCanDrawIsCovered() {
        val missing = sortedMapOf<Char, String>()
        var scanned = 0
        for (root in listOf(dir("src/commonMain", "engine/src/commonMain"), dir("../core/src/commonMain", "core/src/commonMain"))) {
            root.walk().filter { it.extension == "kt" && it.name != "PixelOperatorData.kt" }.forEach { f ->
                f.readLines().forEachIndexed { i, line ->
                    for (ch in chars(line)) {
                        scanned++
                        if (ch.code >= 0x20 && !PixelFont.covers(ch)) missing.getOrPut(ch) { "${f.name}:${i + 1}" }
                    }
                }
            }
        }
        assertTrue(scanned > 10_000, "scanned $scanned characters")
        assertEquals(emptyMap(), missing.mapKeys { "U+%04X".format(it.key.code) }, "characters with no glyph")
    }

    @Test
    fun theLicencesPageIsCovered() {
        val text = File(dir("../androidApp/src/main/assets", "androidApp/src/main/assets"), "licences.txt").readText()
        val missing = text.filter { it != '\n' && it != '\r' && !PixelFont.covers(it) }.toSet()
        assertEquals(emptySet(), missing.map { "U+%04X".format(it.code) }.toSet())
    }

    @Test
    fun theScanSeesAMissingCharacter() {
        // The scan finds a Cyrillic word: the check above can fail.
        assertEquals("Жук", chars("""    val name = "Жук" """))
        assertTrue(!PixelFont.covers('Ж'))
    }
}
