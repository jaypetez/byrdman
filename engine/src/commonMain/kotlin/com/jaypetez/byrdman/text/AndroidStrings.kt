package com.jaypetez.byrdman.text

import com.jaypetez.byrdman.ui.Goals
import com.jaypetez.byrdman.ui.SeasonEvent

/**
 * The game's table as Android string resources (#17 stage 4): `androidApp/src/main/res/values/game_strings.xml`,
 * made from [English] and the level files' names ([Names]) and checked against them by
 * `AndroidStringsTest`, so it is never edited by hand. A translator copies it into `values-<lang>/`.
 *
 * Counted entries are `<plurals>`: a `<key>_one` and `<key>_other` pair is one `<plurals name="key">`,
 * and a mission's counted text ([COUNTED]) is a `<plurals>` with its one English form, `other`. Every
 * other entry is a `<string>`. Text is escaped for aapt: quotes, backslashes, a leading `@` or `?`, and
 * every space aapt would fold away (leading, trailing, or after another space) as `\u0020`.
 */
object AndroidStrings {
    /** Where the file lives, from the repo's root. */
    const val PATH = "androidApp/src/main/res/values/game_strings.xml"

    /** Every entry the file holds, in its order: [English]'s, then the level files' names. */
    val entries: Map<String, String> get() = English.all + Names.english()

    /** The missions' counted texts: each mission's key whose English has a count (`%1$d`). */
    val COUNTED: Set<String>
        get() = (Goals.POOL + SeasonEvent.entries.flatMap { it.missions })
            .map { it.textKey }
            .filter { "%1\$d" in (English.lookup(it) ?: "") }
            .toSet()

    /** The file's text for [entries], with [counted] keys as `<plurals>`. */
    fun xml(entries: Map<String, String> = this.entries, counted: Set<String> = COUNTED): String {
        val b = StringBuilder()
        b.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        b.append("<!-- Made from the game's string table (engine text/English.kt and the level files' names). Do not edit:\n")
        b.append("     AndroidStringsTest checks it, and on a difference writes the right file to\n")
        b.append("     engine/build/reports/tests/game_strings.xml. A translation copies it into values-<lang>/ (#17). -->\n")
        b.append("<resources>\n")
        for ((key, text) in entries) {
            when {
                key.endsWith(ONE) && key.removeSuffix(ONE) + OTHER in entries -> {
                    val base = key.removeSuffix(ONE)
                    plurals(b, base, listOf("one" to text, "other" to entries.getValue(base + OTHER)))
                }
                key.endsWith(OTHER) && key.removeSuffix(OTHER) + ONE in entries -> Unit // written with its _one
                key in counted -> plurals(b, key, listOf("other" to text))
                else -> b.append("    <string name=\"").append(key).append("\">").append(escape(text)).append("</string>\n")
            }
        }
        b.append("</resources>\n")
        return b.toString()
    }

    private fun plurals(b: StringBuilder, name: String, items: List<Pair<String, String>>) {
        b.append("    <plurals name=\"").append(name).append("\">\n")
        for ((quantity, text) in items) {
            b.append("        <item quantity=\"").append(quantity).append("\">").append(escape(text)).append("</item>\n")
        }
        b.append("    </plurals>\n")
    }

    /** [text] as aapt reads it back unchanged (see the class comment). */
    fun escape(text: String): String {
        val b = StringBuilder()
        for ((i, c) in text.withIndex()) {
            when {
                c == '&' -> b.append("&amp;")
                c == '<' -> b.append("&lt;")
                c == '>' -> b.append("&gt;")
                c == '\\' -> b.append("\\\\")
                c == '\'' -> b.append("\\'")
                c == '"' -> b.append("\\\"")
                c == '\n' -> b.append("\\n")
                c == '\t' -> b.append("\\t")
                (c == '@' || c == '?') && i == 0 -> b.append('\\').append(c)
                c == ' ' && (i == 0 || i == text.lastIndex || text[i - 1] == ' ') -> b.append("\\u0020")
                else -> b.append(c)
            }
        }
        return b.toString()
    }

    /**
     * The text aapt reads from [text], for the test that reads the file back: raw whitespace folds to
     * one space and is dropped at either end, as aapt does, and escapes are read as they come. So a
     * space [escape] failed to protect reads back changed.
     */
    fun unescape(text: String): String {
        val b = StringBuilder()
        var i = 0
        var space = false
        val s = text.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
        fun put(c: Char) {
            if (space && b.isNotEmpty()) b.append(' ')
            space = false
            b.append(c)
        }
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'n' -> put('\n')
                    't' -> put('\t')
                    'u' -> { put(s.substring(i + 2, i + 6).toInt(16).toChar()); i += 4 }
                    else -> put(n)
                }
                i += 2
            } else {
                if (c == ' ' || c == '\n' || c == '\t') space = true else put(c)
                i++
            }
        }
        return b.toString()
    }

    private const val ONE = "_one"
    private const val OTHER = "_other"
}
