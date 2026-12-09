package com.jaypetez.byrdman.ui

/**
 * The credits that scroll over the credits flight (batch 40, #115): the same list as `CREDITS.md`
 * (the art, every music track's author and title, the sound packs and their licence, and the testers).
 * The CC0 line covers the third-party packs only, never the game's own art (#182). A test holds
 * it to `CREDITS.md`, so a track added there and not here (or here and not there) fails.
 */
object CreditsRoll {
    val LINES: List<String> = listOf(
        "BYRDMAN",
        "Thanks for playing!",
        "",
        "ART",
        "Kenney: Pixel Platformer (CC0)",
        "Byrdman, his birds, every boss and the later worlds' own critters: our own pixel art",
        "",
        "MUSIC (all CC0)",
        "Juhani Junkala: 4 Chiptunes (Adventure), 5 Action Chiptunes",
        "Zane Little: Flowerbed Fields",
        "MintoDog: Forest Stage",
        "HydroGene: 8-bit Slay The Evil, 8-bit Mechanical Complex",
        "Guy G. Gamerson: Underwater chiptunes",
        "emanresU: 8-Bit Space Adventure Theme",
        "nene: Boss Battle #6, Boss Battle #8",
        "",
        "SOUND EFFECTS (all CC0)",
        "Juhani Junkala (posted by SubspaceAudio): 512 retro sound effects",
        "Kenney: Interface Sounds, Music Jingles, Digital Audio",
        "",
        PACKS_NOTE,
        "",
        "TESTERS",
        "Jude and Otto",
        "",
        "Thank you all!",
    )

    /** The roll's CC0 note: the third-party packs only, never the game's own art (#182). */
    const val PACKS_NOTE = "All the packs above are CC0."

    /** The line under THE END (see CREDITS.md for every file and its licence): CC0 for Kenney's art and the music, none for our own art. */
    const val FINALE_LINE = "Thanks for playing!  Art: Kenney (CC0) and our own  •  Music: Juhani Junkala, HydroGene, Zane Little, MintoDog, Guy G. Gamerson, emanresU, nene (CC0)"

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
