package com.jaypetez.byrdman.text

/**
 * The game's table as an iOS String Catalog (#17 stage 4): `iosApp/Byrdman/Localizable.xcstrings`, made
 * from the same entries as Android's ([AndroidStrings.entries]) and checked against them by
 * `AppleStringsTest`, so it is never edited by hand. Xcode compiles it into the app; a translator adds a
 * language to it in Xcode.
 *
 * A `<key>_one` and `<key>_other` pair is one entry, `key`, that varies by plural, and so is a mission's
 * counted text ([AndroidStrings.COUNTED], with its one English form, `other`). A counted text with more
 * than its count (`%2$s`) varies through a substitution, `%#@count@`, as Xcode writes one. Every other
 * entry is a plain string. Placeholders are written as iOS formats them: `%1$s` as `%1$@` and `%1$d`
 * as `%1$lld`; [game] reads them back.
 */
object AppleStrings {
    /** Where the file lives, from the repo's root. */
    const val PATH = "iosApp/Byrdman/Localizable.xcstrings"

    /** Every entry the catalog holds: the same as Android's. */
    val entries: Map<String, String> get() = AndroidStrings.entries

    /** The keys that vary by plural, each with its forms (`one`, `other`) in English. */
    fun plurals(entries: Map<String, String> = this.entries, counted: Set<String> = AndroidStrings.COUNTED): Map<String, Map<String, String>> {
        val out = LinkedHashMap<String, Map<String, String>>()
        for ((key, text) in entries) {
            if (key.endsWith(ONE) && key.removeSuffix(ONE) + OTHER in entries) {
                val base = key.removeSuffix(ONE)
                out[base] = mapOf("one" to text, "other" to entries.getValue(base + OTHER))
            } else if (key in counted) {
                out[key] = mapOf("other" to text)
            }
        }
        return out
    }

    /** The keys that vary by plural (for the app's test). */
    val pluralKeys: Set<String> get() = plurals().keys

    /** Whether [key] is one of [plurals]' forms rather than a plain string (for the app's test). */
    fun inPlural(key: String): Boolean {
        val p = plurals()
        return key in p || (key.endsWith(ONE) && key.removeSuffix(ONE) in p) || (key.endsWith(OTHER) && key.removeSuffix(OTHER) in p)
    }

    /** What the game says for counted [key] with [n] and [world] (for the app's test, which compares it). */
    fun counted(key: String, n: Int, world: String): String = Text.count(key, n, world)

    /** The catalog's text (JSON, laid out as Xcode writes it, keys in order). */
    fun catalog(entries: Map<String, String> = this.entries, counted: Set<String> = AndroidStrings.COUNTED): String {
        val plurals = plurals(entries, counted)
        val strings = LinkedHashMap<String, Any>()
        for ((key, text) in entries) {
            val base = when {
                key.endsWith(ONE) && key.removeSuffix(ONE) in plurals -> key.removeSuffix(ONE)
                key.endsWith(OTHER) && key.removeSuffix(OTHER) in plurals -> key.removeSuffix(OTHER)
                else -> key
            }
            val forms = plurals[base]
            strings[base] = mapOf(
                "extractionState" to "manual",
                "localizations" to mapOf("en" to if (forms == null) unit(apple(text)) else plural(forms)),
            )
        }
        val b = StringBuilder()
        write(b, mapOf("sourceLanguage" to "en", "strings" to strings, "version" to "1.0"), "")
        return b.append('\n').toString()
    }

    private fun unit(text: String): Map<String, Any> = mapOf("stringUnit" to mapOf("state" to "translated", "value" to text))

    private fun plural(forms: Map<String, String>): Map<String, Any> {
        val more = forms.values.any { t -> PLACEHOLDER.findAll(t).any { it.value != "%%" && it.value != "%1\$d" } }
        if (!more) return mapOf("variations" to mapOf("plural" to forms.mapValues { unit(apple(it.value)) }))
        return unit("%#@$ARG@") + mapOf(
            "substitutions" to mapOf(
                ARG to mapOf(
                    "argNum" to 1,
                    "formatSpecifier" to "lld",
                    "variations" to mapOf("plural" to forms.mapValues { unit(apple(it.value).replace("%1\$lld", "%arg")) }),
                ),
            ),
        )
    }

    /** [text]'s placeholders as iOS formats them: `%1$s` as `%1$@`, `%1$d` as `%1$lld`. */
    fun apple(text: String): String =
        PLACEHOLDER.replace(text) { m -> if (m.value == "%%") "%%" else "%" + m.groupValues[1] + "$" + (if (m.groupValues[2] == "s") "@" else "lld") }

    /** [apple] undone: the game's own placeholders again. */
    fun game(text: String): String =
        APPLE.replace(text) { m -> if (m.value == "%%") "%%" else "%" + m.groupValues[1] + "$" + (if (m.groupValues[2] == "@") "s" else "d") }

    /** The catalog's own substitution undone: a form's text with `%arg` as the count again. */
    fun substituted(value: String, form: String): String = value.replace("%#@$ARG@", form.replace("%arg", "%1\$lld"))

    private fun write(b: StringBuilder, v: Any, indent: String) {
        when (v) {
            is Map<*, *> -> {
                b.append("{\n")
                val keys = v.keys.map { it as String }.sorted()
                for ((i, k) in keys.withIndex()) {
                    b.append(indent).append("  ")
                    string(b, k)
                    b.append(" : ")
                    write(b, v[k]!!, "$indent  ")
                    if (i < keys.lastIndex) b.append(',')
                    b.append('\n')
                }
                b.append(indent).append('}')
            }
            is String -> string(b, v)
            else -> b.append(v.toString())
        }
    }

    /** [s] as a JSON string. */
    fun string(b: StringBuilder, s: String) {
        b.append('"')
        for (c in s) {
            when {
                c == '"' -> b.append("\\\"")
                c == '\\' -> b.append("\\\\")
                c == '\n' -> b.append("\\n")
                c == '\t' -> b.append("\\t")
                c == '\r' -> b.append("\\r")
                c < ' ' -> b.append("\\u").append(c.code.toString(16).padStart(4, '0'))
                else -> b.append(c)
            }
        }
        b.append('"')
    }

    private const val ONE = "_one"
    private const val OTHER = "_other"
    private const val ARG = "count"
    private val PLACEHOLDER = Regex("""%%|%(\d+)\$([sd])""")
    private val APPLE = Regex("""%%|%(\d+)\$(@|lld)""")
}
