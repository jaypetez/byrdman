package com.jaypetez.byrdman.text

/**
 * The en-XA pseudo-locale (#17): English made to look and measure like a translation, so a layout that
 * only fits English shows up before a real language arrives. Each entry is [English]'s (and the level
 * files' names, [Names]) with:
 * - every letter that has one swapped for an accented form the pixel font draws (Latin-1: `a` → `á`),
 *   so accents above capitals and missing glyphs show;
 * - padding, about a third longer ([padded]), as German or French run;
 * - brackets round each line, so text cut short, or joined from pieces, shows.
 *
 * A line of only placeholders and marks (`%1\$d / %2\$d`) is left as it is.
 *
 * Placeholders (`%1$s`, `%1$d`, `%%`) and line breaks are kept as they are. Debug builds speak it when
 * the phone's language is en-XA ([wants]); `PseudoLocaleTest` draws every screen in it.
 */
object PseudoLocale : Strings {
    /** The language tag that asks for it. */
    const val TAG = "en-XA"

    /** Whether the phone's language [tag] (BCP 47, as `Locale.toLanguageTag` gives it) is en-XA. */
    fun wants(tag: String): Boolean = tag.equals(TAG, ignoreCase = true) || tag.startsWith("$TAG-", ignoreCase = true)

    override fun lookup(key: String): String? = (English.lookup(key) ?: levelNames[key])?.let(::pseudo)

    private val levelNames: Map<String, String> by lazy { Names.english() }

    /** [text] as en-XA says it (see the class comment). Empty text stays empty. */
    fun pseudo(text: String): String {
        if (text.isEmpty()) return text
        val b = StringBuilder()
        var at = 0
        for (m in PLACEHOLDER.findAll(text)) {
            accent(b, text.substring(at, m.range.first))
            b.append(m.value)
            at = m.range.last + 1
        }
        accent(b, text.substring(at))
        val lines = b.toString().split('\n')
        return lines.joinToString("\n") { line -> if (worded(line)) "[" + padded(line) + "]" else line }
    }

    /** Whether [line] has a letter or digit of its own (not only placeholders and marks). */
    private fun worded(line: String): Boolean = PLACEHOLDER.replace(line, "").any { it.isLetterOrDigit() }

    /**
     * [line] with words added from [PAD] until it is about a third longer (at least one word): the length
     * counted without placeholders. Padding is in capitals when the line has no small letters.
     */
    fun padded(line: String): String {
        val plain = PLACEHOLDER.replace(line, "")
        val want = (plain.length + 2) / 3
        val caps = plain.none { it.isLowerCase() }
        val b = StringBuilder(line)
        var added = 0
        var i = 0
        while (added < want || i == 0) {
            val word = PAD[i % PAD.size].let { if (caps) it.uppercase() else it }
            b.append(' ').append(word)
            added += word.length + 1
            i++
        }
        return b.toString()
    }

    private fun accent(b: StringBuilder, s: String) {
        for (c in s) {
            val i = PLAIN.indexOf(c)
            b.append(if (i >= 0) ACCENTED[i] else c)
        }
    }

    /** Letters and the accented forms they become: all in Latin-1, which the pixel font has. */
    private const val PLAIN = "AaCcEeIiNnOoUuYy"
    private const val ACCENTED = "ÅáÇçÉéÎíÑñÖóÜúÝý"

    /** The padding's words, in turn: accented as the rest, so they measure alike. */
    private val PAD = listOf("óñé", "twó", "thréé", "fóúr", "fívé")

    private val PLACEHOLDER = Regex("""%%|%\d+\$[sd]""")
}
