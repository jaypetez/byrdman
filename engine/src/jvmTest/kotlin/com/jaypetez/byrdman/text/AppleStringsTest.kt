package com.jaypetez.byrdman.text

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import java.io.File
import kotlin.test.Test

/**
 * The iOS String Catalog is the game's table, made by [AppleStrings] (#17 stage 4): the committed file
 * matches what the table makes now, parses as JSON, and reads back to every entry unchanged. The app's
 * `StringCatalogTests` checks that Xcode compiled it and that each counted entry picks its plural form.
 */
class AppleStringsTest {
    private val file: File = listOf(File("../${AppleStrings.PATH}"), File(AppleStrings.PATH)).first { it.isFile }

    @Test
    fun `the committed Localizable_xcstrings is the one the table makes`() {
        val made = AppleStrings.catalog()
        if (file.readText() != made) {
            val out = File("build/reports/tests/Localizable.xcstrings")
            out.parentFile.mkdirs()
            out.writeText(made)
            throw AssertionError("${AppleStrings.PATH} is out of date: copy ${out.absolutePath} over it")
        }
    }

    @Test
    fun `every entry reads back from the catalog unchanged`() {
        @Suppress("UNCHECKED_CAST")
        val root = Json(file.readText()).read() as Map<String, Any>
        assertEquals("en", root["sourceLanguage"])
        @Suppress("UNCHECKED_CAST")
        val strings = root.getValue("strings") as Map<String, Map<String, Any>>
        val counted = AndroidStrings.COUNTED
        val read = HashMap<String, String>()
        for ((key, entry) in strings) {
            assertEquals(key, "manual", entry["extractionState"])
            val en = entry.path("localizations", "en")
            val value = (en["stringUnit"] as Map<*, *>?)?.get("value") as String?
            val variations = when {
                en.containsKey("substitutions") -> en.path("substitutions", "count").also { assertEquals(key, 1L, it["argNum"]) }.path("variations", "plural")
                en.containsKey("variations") -> en.path("variations", "plural")
                else -> null
            }
            if (variations == null) {
                read[key] = AppleStrings.game(value!!)
                continue
            }
            for ((q, form) in variations) {
                @Suppress("UNCHECKED_CAST")
                val text = ((form as Map<String, Any>).path("stringUnit"))["value"] as String
                val whole = if (value == null) text else AppleStrings.substituted(value, text)
                read[if (key in counted) key else "${key}_$q"] = AppleStrings.game(whole)
            }
        }
        val entries = AppleStrings.entries
        assertEquals("one form per entry", entries.keys, read.keys)
        for ((k, v) in entries) assertEquals(k, v, read[k])
    }

    @Test
    fun `counts and counted missions vary by plural and the rest are plain`() {
        val text = file.readText()
        val plurals = AppleStrings.plurals()
        assertTrue("counted missions found", AndroidStrings.COUNTED.size >= 20)
        assertEquals("count_stars", mapOf("one" to "%1\$d star", "other" to "%1\$d stars"), plurals["count_stars"])
        assertEquals(mapOf("other" to "Jump %1\$d times"), plurals["mission_jump"])
        assertTrue("mission_boss is plain", "mission_boss" !in plurals)
        assertTrue(AppleStrings.inPlural("count_stars_one") && AppleStrings.inPlural("mission_jump") && !AppleStrings.inPlural("mission_boss"))
        assertTrue("a level name is there", text.contains("\"value\" : \"The Giant Crow\""))
        assertTrue("a count beside other words is a substitution", text.contains("\"value\" : \"Finish %arg stages in %2\$@\""))
    }

    @Test
    fun `placeholders are written as iOS formats them and read back`() {
        assertEquals("MUSIC VOLUME: %1\$lld%%", AppleStrings.apple("MUSIC VOLUME: %1\$d%%"))
        assertEquals("%1\$@ mission: %2\$@  +%3\$lld", AppleStrings.apple("%1\$s mission: %2\$s  +%3\$d"))
        for (s in listOf("MUSIC VOLUME: %1\$d%%", "%1\$s mission: %2\$s  +%3\$d", "100%%", "plain")) {
            assertEquals(s, AppleStrings.game(AppleStrings.apple(s)))
        }
        val loose = Regex("%(?!\\d+\\$(@|lld)|%|#@count@|arg)")
        val values = Regex("\"value\" : \"((?:[^\"\\\\]|\\\\.)*)\"").findAll(file.readText()).map { it.groupValues[1] }.toList()
        assertTrue("values found", values.size > 700)
        for (v in values) assertTrue("only iOS placeholders in: $v", loose.find(v.replace("%%", "")) == null)
    }

    @Test
    fun `JSON strings are escaped`() {
        val b = StringBuilder()
        AppleStrings.string(b, "say \"hi\"\\\n\t\u0001")
        assertEquals("\"say \\\"hi\\\"\\\\\\n\\t\\u0001\"", b.toString())
        assertEquals("say \"hi\"\\\n\t\u0001", Json(b.toString()).read())
    }

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any>.path(vararg keys: String): Map<String, Any> =
        keys.fold(this) { m, k -> (m[k] ?: throw AssertionError("no $k in $m")) as Map<String, Any> }

    /** Just enough JSON: objects, strings and whole numbers, strictly, so a malformed file fails. */
    private class Json(private val s: String) {
        private var i = 0

        fun read(): Any {
            val v = value()
            space()
            check(i == s.length) { "trailing text at $i" }
            return v
        }

        private fun value(): Any {
            space()
            return when (val c = s[i]) {
                '{' -> obj()
                '"' -> str()
                else -> {
                    check(c.isDigit()) { "unexpected '$c' at $i" }
                    val start = i
                    while (i < s.length && s[i].isDigit()) i++
                    s.substring(start, i).toLong()
                }
            }
        }

        private fun obj(): Map<String, Any> {
            val m = LinkedHashMap<String, Any>()
            i++
            space()
            if (s[i] == '}') { i++; return m }
            while (true) {
                space()
                val k = str()
                space()
                check(s[i++] == ':') { "expected : at ${i - 1}" }
                check(m.put(k, value()) == null) { "duplicate key $k" }
                space()
                when (s[i++]) {
                    ',' -> continue
                    '}' -> return m
                    else -> error("expected , or } at ${i - 1}")
                }
            }
        }

        private fun str(): String {
            check(s[i++] == '"') { "expected a string at ${i - 1}" }
            val b = StringBuilder()
            while (true) {
                val c = s[i++]
                when {
                    c == '"' -> return b.toString()
                    c == '\\' -> when (val e = s[i++]) {
                        'n' -> b.append('\n')
                        't' -> b.append('\t')
                        'r' -> b.append('\r')
                        'u' -> { b.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                        '"', '\\', '/' -> b.append(e)
                        else -> error("bad escape \\$e")
                    }
                    c < ' ' -> error("raw control character at ${i - 1}")
                    else -> b.append(c)
                }
            }
        }

        private fun space() {
            while (i < s.length && s[i].isWhitespace()) i++
        }
    }
}
