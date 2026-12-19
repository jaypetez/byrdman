package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Strings
import com.jaypetez.byrdman.text.Text

/**
 * The credits that scroll over the credits flight (batch 40, #115): the same list as `CREDITS.md`
 * (the art, every music track's author and title, the sound packs and their licence, and the testers).
 * The CC0 line covers the third-party packs only, never the game's own art (#182). A test holds
 * it to `CREDITS.md`, so a track added there and not here (or here and not there) fails.
 */
object CreditsRoll {
    /**
     * The roll, top to bottom. Its headings and thanks come from the string table (#17 stage 3); the
     * credited lines ([CREDITED]: people, works and packs by their own names) are never translated.
     * Built once per table (a new [Text.strings] object), so the flight draws the same list every frame.
     */
    val LINES: List<String>
        get() {
            val table = Text.strings
            if (table !== linesFor) {
                lines = build()
                linesFor = table
            }
            return lines
        }

    private var linesFor: Strings? = null
    private var lines: List<String> = emptyList()

    private fun build(): List<String> = listOf(
        "BYRDMAN",
        Text["credits_roll_thanks"],
        "",
        Text["credits_roll_art"],
        ART,
        Text["credits_roll_own_art"],
        "",
        Text["credits_roll_music"],
    ) + MUSIC + listOf(
        "",
        Text["credits_roll_sounds"],
        Text.format("credits_roll_posted_by", SOUNDS_AUTHOR, SOUNDS_POSTER, SOUNDS_PACK),
        SOUNDS_MORE,
        "",
        PACKS_NOTE,
        "",
        Text["credits_roll_testers"],
        Text.format("credits_roll_two_names", TESTERS[0], TESTERS[1]),
        "",
        Text["credits_roll_thank_you"],
    )

    /** The art pack. Each credited line below is a name, never translated: an author and their works. */
    const val ART = "Kenney: Pixel Platformer (CC0)"

    /** Each music author and their works, in the roll's order. */
    val MUSIC: List<String> = listOf(
        "Juhani Junkala: 4 Chiptunes (Adventure), 5 Action Chiptunes",
        "Zane Little: Flowerbed Fields",
        "MintoDog: Forest Stage",
        "HydroGene: 8-bit Slay The Evil, 8-bit Mechanical Complex",
        "Guy G. Gamerson: Underwater chiptunes",
        "emanresU: 8-Bit Space Adventure Theme",
        "nene: Boss Battle #6, Boss Battle #8",
    )

    /** The sound effects: one pack's author, who posted it, and its name; then the other packs. */
    const val SOUNDS_AUTHOR = "Juhani Junkala"
    const val SOUNDS_POSTER = "SubspaceAudio"
    const val SOUNDS_PACK = "512 retro sound effects"
    const val SOUNDS_MORE = "Kenney: Interface Sounds, Music Jingles, Digital Audio"

    /** The testers, by first name. */
    val TESTERS: List<String> = listOf("Jude", "Otto")

    /** Every credited name above, for the test that keeps the roll's words on the table. */
    val CREDITED: List<String> get() = listOf(ART) + MUSIC + listOf(SOUNDS_AUTHOR, SOUNDS_POSTER, SOUNDS_PACK, SOUNDS_MORE) + TESTERS

    /** The roll's CC0 note: the third-party packs only, never the game's own art (#182). */
    val PACKS_NOTE get() = Text["credits_roll_packs"]

    /** The line under THE END (see CREDITS.md for every file and its licence): CC0 for Kenney's art and the music, none for our own art. */
    val FINALE_LINE get() = Text["credits_finale"]

    /** From one line to the next, and the text's size (units of h/100). */
    const val PITCH = 5.5f
    const val SIZE = 3.6f

    /** The band of sky the lines show in (units of h/100): under the HUD, above the glide. */
    const val TOP = 18f
    const val BOTTOM = 60f

    /**
     * Where line [i] is (its baseline, units of h/100) when the flight is [done] (0 to 1) of the way:
     * the whole list rises once through [TOP]..[BOTTOM] over the flight, the first line coming in at
     * the start and the last leaving just before the landing.
     */
    fun lineY(i: Int, done: Float): Float {
        val travel = (BOTTOM - TOP) + LINES.size * PITCH
        return BOTTOM + i * PITCH - done.coerceIn(0f, 1f) * travel * 1.05f
    }
}
