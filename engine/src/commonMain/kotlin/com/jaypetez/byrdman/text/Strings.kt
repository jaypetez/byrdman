package com.jaypetez.byrdman.text

/**
 * Player-facing text by key (#17): the seam a translation plugs into. The UI rules ask [Text] for a
 * key, never a `Context`, so they stay pure Kotlin, tested on the JVM and shared with iOS.
 *
 * A table answers the keys it has and null for the rest; [Text] falls back to [English] for those.
 * Later stages back it with Android string resources and an iOS table, keyed by the same names
 * (snake_case, legal as Android resource names). A template's placeholders are Android's positional
 * form, `%1$s` and `%1$d`, and a literal percent is `%%`, so an English entry can be copied into
 * `strings.xml` as it stands.
 */
fun interface Strings {
    /** The text for [key] in this table, or null when it has none (then [English]'s is said). */
    fun lookup(key: String): String?
}

/** Where the rules get their words. */
object Text {
    /**
     * The table the game speaks from. Set once by the shell at launch, before any menu is made (as
     * [com.jaypetez.byrdman.billing.StoreBrand.current] is); [English] until then. A test that swaps
     * it puts it back. A table never changes its words in place: a new language is a new table
     * object, as what is built once per table ([com.jaypetez.byrdman.ui.CreditsRoll.LINES]) relies on.
     */
    var strings: Strings = English

    /** The text for [key]: from [strings], else [English], else the key itself (a test keeps that from shipping). */
    operator fun get(key: String): String = strings.lookup(key) ?: English.lookup(key) ?: key

    /**
     * [key]'s text in [strings] alone, or null: for words whose English is kept elsewhere, as `:core`'s
     * names are in the level files ([Names]).
     */
    fun lookup(key: String): String? = strings.lookup(key)

    /** [key]'s text with `%1$s`, `%2$d`... filled by [args] in order, and `%%` said as `%`. */
    fun format(key: String, vararg args: Any?): String = fill(get(key), *args)

    /** Fills [template]'s placeholders (see [Strings]). One with no argument is left as it is. */
    fun fill(template: String, vararg args: Any?): String =
        PLACEHOLDER.replace(template) { m ->
            if (m.value == "%%") "%" else args.getOrNull(m.groupValues[1].toInt() - 1)?.toString() ?: m.value
        }

    private val PLACEHOLDER = Regex("""%%|%(\d+)\$[sd]""")
}
