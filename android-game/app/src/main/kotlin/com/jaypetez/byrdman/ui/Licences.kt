package com.jaypetez.byrdman.ui

/**
 * The open-source licences page (#137): the plain text of `assets/licences.txt`, cut into pages the
 * canvas draws. Text only, with no links out (web addresses are plain text), so it needs no grown-up
 * check. Reached from Settings > ABOUT and from the credits flight's results; back returns there.
 */
object Licences {
    /** The asset the activity reads the text from. */
    const val ASSET = "licences.txt"

    /** Characters on a line, and lines on a page. */
    const val COLS = 64
    const val ROWS = 17

    /** Where the page's lines are drawn (units of the safe height): the first baseline, from one line to the next, the text size. */
    const val TOP = 22f
    const val PITCH = 3.8f
    const val SIZE = 3f

    /** A line naming a library the release build ships: `LIBRARY group` (the whole group) or `LIBRARY group:module`. */
    const val LIBRARY = "LIBRARY "

    /** The page buttons: back far, back one, on one, on far ([jump]). */
    const val FAR_PREV = "licFarPrev"
    const val PREV = "licPrev"
    const val NEXT = "licNext"
    const val FAR_NEXT = "licFarNext"

    /** The outer buttons' shortest jump, and about how many presses cross all the pages. */
    const val MIN_JUMP = 10
    const val JUMPS_ACROSS = 20

    /**
     * How far the outer buttons jump through the licences' [count] pages: [MIN_JUMP], or a [JUMPS_ACROSS]th
     * of them when that is further (the Kotlin and J2ObjC notices make it hundreds of pages long).
     */
    fun jump(count: Int): Int = maxOf(MIN_JUMP, count / JUMPS_ACROSS)

    /** [text]'s lines, each long one wrapped at a space to at most [cols] characters (a longer word is cut). */
    fun wrap(text: String, cols: Int = COLS): List<String> {
        val out = ArrayList<String>()
        for (raw in text.replace("\r\n", "\n").split('\n')) {
            var line = raw.trim()
            if (line.isEmpty()) {
                out += ""
                continue
            }
            while (line.length > cols) {
                val cut = line.lastIndexOf(' ', cols).takeIf { it > 0 } ?: cols
                out += line.substring(0, cut).trimEnd()
                line = line.substring(cut).trimStart()
            }
            out += line
        }
        return out
    }

    /**
     * [text] as pages of at most [rows] lines. A page never starts with a blank line (it would
     * waste the top of the page), and a blank text gives no pages.
     */
    fun pages(text: String, cols: Int = COLS, rows: Int = ROWS): List<List<String>> {
        val pages = ArrayList<List<String>>()
        var page = ArrayList<String>()
        for (line in wrap(text, cols)) {
            if (page.isEmpty() && line.isEmpty()) continue
            page += line
            if (page.size == rows) {
                pages += page
                page = ArrayList()
            }
        }
        if (page.any { it.isNotEmpty() }) pages += page
        return pages
    }

    /** The heading over the libraries the release build ships: their `LIBRARY` lines are under it. */
    const val SHIPS = "== LIBRARIES BYRDMAN SHIPS =="

    /**
     * [text]'s section of the libraries Byrdman ships ([SHIPS], up to the next `== ` heading): the
     * notices further down (LGPL's, for one) have lines of their own that start with "LIBRARY ".
     */
    fun shipsSection(text: String): String =
        text.replace("\r\n", "\n").substringAfter(SHIPS, "").substringBefore("\n== ")

    /** The libraries [text] names on the `LIBRARY` lines of its [SHIPS] section. */
    fun libraries(text: String): Set<String> =
        shipsSection(text).lines().filter { it.startsWith(LIBRARY) }.map { it.removePrefix(LIBRARY).trim() }.toSet()

    /** The page a button [id] goes to from [page] of [count] pages, or null when [id] isn't a page button. */
    fun turn(id: String, page: Int, count: Int): Int? {
        val last = maxOf(0, count - 1)
        return when (id) {
            FAR_PREV -> page - jump(count)
            PREV -> page - 1
            NEXT -> page + 1
            FAR_NEXT -> page + jump(count)
            else -> return null
        }.coerceIn(0, last)
    }
}
