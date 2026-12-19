package com.jaypetez.byrdman.text

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import java.io.File
import kotlin.test.Test

/**
 * Android's string table is the game's, made by [AndroidStrings] (#17 stage 4): the committed file
 * matches what the table makes now, and reads back to every entry unchanged.
 */
class AndroidStringsTest {
    private val file: File = listOf(File("../${AndroidStrings.PATH}"), File(AndroidStrings.PATH)).first { it.isFile }

    @Test
    fun `the committed game_strings_xml is the one the table makes`() {
        val made = AndroidStrings.xml()
        if (file.readText() != made) {
            val out = File("build/reports/tests/game_strings.xml")
            out.parentFile.mkdirs()
            out.writeText(made)
            throw AssertionError("${AndroidStrings.PATH} is out of date: copy ${out.absolutePath} over it")
        }
    }

    @Test
    fun `every entry reads back from the file unchanged`() {
        val text = file.readText()
        val read = HashMap<String, String>()
        for (m in Regex("""<string name="([a-z0-9_]+)">(.*?)</string>""").findAll(text)) read[m.groupValues[1]] = AndroidStrings.unescape(m.groupValues[2])
        for (p in Regex("""<plurals name="([a-z0-9_]+)">(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL).findAll(text)) {
            val items = Regex("""<item quantity="([a-z]+)">(.*?)</item>""").findAll(p.groupValues[2]).associate { it.groupValues[1] to AndroidStrings.unescape(it.groupValues[2]) }
            val name = p.groupValues[1]
            if (name in AndroidStrings.COUNTED) read[name] = items.getValue("other") else for ((q, t) in items) read["${name}_$q"] = t
        }
        val entries = AndroidStrings.entries
        assertEquals("one resource per entry", entries.keys, read.keys)
        for ((k, v) in entries) assertEquals(k, v, read[k])
    }

    @Test
    fun `a counted mission and a count are plurals and the rest are strings`() {
        val text = file.readText()
        assertTrue("counted missions found", AndroidStrings.COUNTED.size >= 20)
        assertTrue(text.contains("<plurals name=\"count_stars\">"))
        assertTrue(text.contains("<plurals name=\"mission_jump\">"))
        assertTrue(text.contains("<string name=\"mission_boss\">"))
        assertTrue(text.contains("<string name=\"stage_name_1_5\">The Giant Crow</string>"))
    }

    @Test
    fun `the file is well-formed XML and every placeholder is positional`() {
        val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        fun texts(tag: String) = doc.getElementsByTagName(tag).let { l -> (0 until l.length).map { l.item(it).textContent } }
        val all = texts("string") + texts("item")
        assertEquals("every entry parsed", AndroidStrings.entries.size, all.size)
        val loose = Regex("%(?!\\d+\\$[sd])")
        for (t in all) assertTrue("only %N\$s, %N\$d and %% in: $t", loose.find(t.replace("%%", "")) == null)
    }

    @Test
    fun `the read-back folds raw spaces as aapt does`() {
        assertEquals("a b", AndroidStrings.unescape("  a   b  "))
        assertEquals(" a  b ", AndroidStrings.unescape("\\u0020a \\u0020b\\u0020"))
        assertEquals("a dropped escape reads back changed", "Daily reward +1", AndroidStrings.unescape("Daily reward  +1"))
    }

    @Test
    fun `spaces aapt would fold and quotes are escaped`() {
        assertEquals("\\u0020a \\u0020b\\u0020", AndroidStrings.escape(" a  b "))
        assertEquals("it\\'s \\\"x\\\" &amp; &lt;b&gt;", AndroidStrings.escape("it's \"x\" & <b>"))
        assertEquals("\\@x a@x \\?y", listOf("@x", "a@x", "?y").joinToString(" ") { AndroidStrings.escape(it) })
        for (s in listOf(" a  b ", "it's", "\"q\"", "@x", "?y", "a\\b", "x & <y>", "100%%", "line\nnext")) {
            assertEquals(s, AndroidStrings.unescape(AndroidStrings.escape(s)))
        }
    }
}
