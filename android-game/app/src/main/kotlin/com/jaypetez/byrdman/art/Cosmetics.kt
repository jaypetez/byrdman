package com.jaypetez.byrdman.art

/**
 * Byrdman's looks for the shop: colour skins and hats. Looks only: nothing here reaches the game
 * in `:core`, so a skin or hat can never change how a run plays.
 *
 * A skin is a palette swap of [ByrdmanSprites.PALETTE] (body, belly, scarf, beak, outline). A hat is
 * pixel art like the frames, drawn on top of every frame by [ByrdmanSprites.dress]; its colours are
 * the digits '1' to '4' (from [Hat.colors]) plus the shared outline 'K'.
 */
object Cosmetics {
    /**
     * A colour skin. [colors] replace the classic ones, by palette letter. A [supporter] skin comes
     * with the Supporter Pack (real money, sold only in Support Byrdman), never for coins.
     */
    class Skin(val id: String, val name: String, val price: Int, val colors: Map<Char, Int> = emptyMap(), val supporter: Boolean = false)

    /**
     * A hat. Every row is [width] wide. The bottom row is the hat's band: it sits on the row of the
     * head just above the eyes, centred on the head, with column [CENTER] over the head's middle.
     */
    class Hat(
        val id: String,
        val name: String,
        val price: Int,
        val rows: List<String> = emptyList(),
        val colors: Map<Char, Int> = emptyMap(),
        /** Comes with the Supporter Pack, never for coins (like [Skin.supporter]). */
        val supporter: Boolean = false,
    ) {
        val width get() = rows.firstOrNull()?.length ?: 0
        val none get() = rows.isEmpty()
    }

    /** The hat column that goes over the middle of the head. */
    const val CENTER = 5

    private fun argb(rgb: Int) = (0xFF000000.toInt() or rgb)

    val SKINS = listOf(
        Skin("classic", "Classic", 0),
        Skin(
            "robin", "Robin", 250,
            mapOf('Y' to argb(0x9E7B65), 'y' to argb(0xF77622), 'R' to argb(0x63C74D), 'r' to argb(0x3E8948)),
        ),
        Skin(
            "bluebird", "Bluebird", 400,
            mapOf('Y' to argb(0x4FA4E8), 'y' to argb(0xE8B796), 'R' to argb(0xFEE761), 'r' to argb(0xF0B541)),
        ),
        Skin(
            "cardinal", "Cardinal", 600,
            mapOf('Y' to argb(0xE43B44), 'y' to argb(0xA22633), 'R' to argb(0x3A4466), 'r' to argb(0x262B44)),
        ),
        Skin(
            "raven", "Raven", 900,
            mapOf(
                'Y' to argb(0x3A4466), 'y' to argb(0x262B44), 'R' to argb(0xB55088), 'r' to argb(0x68386C),
                'O' to argb(0x8B9BB4),
            ),
        ),
        // Batch 37: a reef colour for the coral reef's world (a coin sink for the coins it pays: research/ECONOMY.md).
        Skin(
            "coral", "Coral", 1250,
            mapOf('Y' to argb(0xFF7F66), 'y' to argb(0xD9573F), 'R' to argb(0x2CB5A0), 'r' to argb(0x1C7F72)),
        ),
        // Batch 38: a moon-silver suit for the Moon's world (a coin sink for the coins it pays: research/ECONOMY.md).
        Skin(
            "lunar", "Lunar", 1300,
            mapOf('Y' to argb(0xD8DCE8), 'y' to argb(0x9AA2B8), 'R' to argb(0x4F6FD8), 'r' to argb(0x2E3F8A)),
        ),
        // Batch 39: a polished-brass suit for the Clockwork Tower (a coin sink for the coins it pays: research/ECONOMY.md).
        Skin(
            "brass", "Brass", 1350,
            mapOf('Y' to argb(0xE0B45A), 'y' to argb(0xA8782E), 'R' to argb(0x6E3A1E), 'r' to argb(0x4A2412)),
        ),
        Skin(
            // Shown as "Sunbeam" (owner, PR #125): the id stays `golden` for saves, the name keeps it apart from the Gold Byrdman.
            "golden", "Sunbeam", 1500,
            mapOf(
                'Y' to argb(0xFFE066), 'y' to argb(0xD99A1E), 'K' to argb(0x8A4B12),
                'R' to argb(0xFFFFFF), 'r' to argb(0xC0CBDC),
            ),
        ),
    )

    val HATS = listOf(
        Hat("none", "No hat", 0),
        Hat(
            "cap", "Cap", 100,
            listOf(
                "...KKKKK....",
                "..K11111K...",
                ".K1111111KKK",
                ".K111111122K",
                "KKKKKKKKKKKK",
            ),
            mapOf('1' to argb(0x2C6FD1), '2' to argb(0x1F4E9A)),
        ),
        Hat(
            "beanie", "Beanie", 200,
            listOf(
                "....KKK....",
                "...K333K...",
                "..KKKKKKK..",
                ".K1111111K.",
                ".K1111111K.",
                "K212121212K",
                "KKKKKKKKKKK",
            ),
            mapOf('1' to argb(0x63C74D), '2' to argb(0x3E8948), '3' to argb(0xFFFFFF)),
        ),
        Hat(
            "party", "Party hat", 350,
            listOf(
                ".....3.....",
                "....K3K....",
                "....K1K....",
                "...K122K...",
                "...K111K...",
                "..K12222K..",
                "..K111111K.",
                ".K1222222K.",
                "KKKKKKKKKKK",
            ),
            mapOf('1' to argb(0xF04F78), '2' to argb(0xFEE761), '3' to argb(0xFFFFFF)),
        ),
        Hat(
            "tophat", "Top hat", 600,
            listOf(
                "..KKKKKKK..",
                "..K13111K..",
                "..K13111K..",
                "..K13111K..",
                "..K22222K..",
                "KKKKKKKKKKK",
                "K333333333K",
                "KKKKKKKKKKK",
            ),
            mapOf('1' to argb(0x262B44), '2' to argb(0xE43B44), '3' to argb(0x3A4466)),
        ),
        // Batch 37: a starfish from the coral reef (a coin sink for the coins it pays: research/ECONOMY.md).
        Hat(
            "starfish", "Starfish", 850,
            listOf(
                ".....K.....",
                "....K1K....",
                "KKKKK1KKKKK",
                "K112111211K",
                ".KK11111KK.",
                "..K11K11K..",
                ".K11K.K11K.",
                ".KKK...KKK.",
            ),
            mapOf('1' to argb(0xF77622), '2' to argb(0xFFE0A0)),
        ),
        // Batch 38: a pair of alien antennae from the Moon (a coin sink for the coins it pays: research/ECONOMY.md).
        Hat(
            "antennae", "Antennae", 900,
            listOf(
                ".K.......K.",
                "K1K.....K1K",
                ".K.......K.",
                "..K.....K..",
                "...K...K...",
                ".KKKKKKKKK.",
                "K222222222K",
                "KKKKKKKKKKK",
            ),
            mapOf('1' to argb(0x7CE07C), '2' to argb(0x3A4466)),
        ),
        // Batch 39: a wind-up key from the Clockwork Tower, like a beetle's (a coin sink for the coins it pays: research/ECONOMY.md).
        Hat(
            "windup", "Wind-up Key", 950,
            listOf(
                ".KKK...KKK.",
                "K111K.K111K",
                "K1.1KKK1.1K",
                "K111K2K111K",
                ".KKK.2.KKK.",
                ".....2.....",
                "...KK2KK...",
                "..K22222K..",
                "KKKKKKKKKKK",
            ),
            mapOf('1' to argb(0xE0B45A), '2' to argb(0xA8782E)),
        ),
        Hat(
            "crown", "Crown", 1000,
            listOf(
                ".K...K...K.",
                "K1K.K1K.K1K",
                "K11K111K11K",
                "K113141311K",
                "K222222222K",
                "KKKKKKKKKKK",
            ),
            mapOf('1' to argb(0xFEE761), '2' to argb(0xF0B541), '3' to argb(0xE43B44), '4' to argb(0x2CE8F5)),
        ),
    )

    /**
     * The seasonal events' hats (batch 34): never sold, each earned by finishing its event's three
     * missions ([com.jaypetez.byrdman.ui.SeasonEvent.hat]) and kept for good. Price 0: not for coins.
     */
    val EVENT_HATS = listOf(
        Hat(
            "witch", "Witch hat", 0,
            listOf(
                "......KK...",
                ".....K1K...",
                "....K11K...",
                "...K111K...",
                "...K1111K..",
                "..K11111K..",
                "..K22222K..",
                "KKKKKKKKKKK",
                "K111111111K",
                "KKKKKKKKKKK",
            ),
            mapOf('1' to argb(0x3A2A55), '2' to argb(0xFEE761)),
        ),
        Hat(
            "santa", "Santa hat", 0,
            listOf(
                "........KK.",
                ".......K33K",
                "......KK33K",
                ".....K11KK.",
                "....K111K..",
                "...K1111K..",
                "..K111111K.",
                "KKKKKKKKKKK",
                "K333333333K",
                "KKKKKKKKKKK",
            ),
            mapOf('1' to argb(0xE43B44), '3' to argb(0xFFFFFF)),
        ),
        Hat(
            "bunny", "Bunny ears", 0,
            listOf(
                "..KK...KK..",
                ".K32K.K23K.",
                ".K32K.K23K.",
                ".K32K.K23K.",
                ".K32K.K23K.",
                "..K3K.K3K..",
                "..K3KKK3K..",
                ".KKKKKKKKK.",
            ),
            mapOf('2' to argb(0xF2A6C8), '3' to argb(0xFFFFFF)),
        ),
        Hat(
            "shades", "Sunglasses", 0,
            listOf(
                ".K.......K.",
                "KKKKKKKKKKK",
                "K111KKK111K",
                "K121K.K121K",
                ".KKK...KKK.",
            ),
            mapOf('1' to argb(0x262B44), '2' to argb(0x4FA4E8)),
        ),
        // Launch batch 13 (#154): the four new events' hats, drawn here (our own pixel art).
        Hat(
            "earmuffs", "Earmuffs", 0,
            listOf(
                "...KKKKK...",
                "..K11111K..",
                ".K1KKKKK1K.",
                "KKK.....KKK",
                "K22K...K22K",
                "K22K...K22K",
                "KKKK...KKKK",
            ),
            mapOf('1' to argb(0x7A6AC8), '2' to argb(0xF2D6E8)),
        ),
        Hat(
            "binoculars", "Binoculars", 0,
            listOf(
                ".KKK...KKK.",
                "K111K.K111K",
                "K121KKK121K",
                "K111K.K111K",
                ".KKKKKKKKK.",
            ),
            mapOf('1' to argb(0x4E6A4E), '2' to argb(0x8FD0F0)),
        ),
        Hat(
            "leafcrown", "Leaf crown", 0,
            listOf(
                "1....2....3",
                "11..222..33",
                "K11K222K33K",
                "KKKKKKKKKKK",
            ),
            mapOf('1' to argb(0xC8582E), '2' to argb(0xE8A030), '3' to argb(0x9A3A2A)),
        ),
        Hat(
            "cake", "Birthday cake", 0,
            listOf(
                ".....3.....",
                ".....4.....",
                "..KKKKKKK..",
                "..K11111K..",
                "..K22222K..",
                "..K21212K..",
                "KKKKKKKKKKK",
            ),
            mapOf('1' to argb(0xFFFFFF), '2' to argb(0xB0507A), '3' to argb(0xFEE761), '4' to argb(0xF2A6C8)),
        ),
    )

    /**
     * The Supporter Pack's skins (batch 36): never sold for coins, and shown in the shop only once
     * the pack is owned. Price 0: not for coins.
     */
    val SUPPORTER_SKINS = listOf(
        Skin(
            "aurora", "Aurora", 0,
            mapOf('Y' to argb(0x2CE8F5), 'y' to argb(0x0099DB), 'R' to argb(0xB55088), 'r' to argb(0x68386C), 'O' to argb(0xFEE761)),
            supporter = true,
        ),
        Skin(
            "starling", "Starling", 0,
            mapOf(
                // A night-blue bird with a silver outline: the outline keeps him readable (at least 3:1) on dark cards.
                'Y' to argb(0x3A4466), 'y' to argb(0x262B44), 'K' to argb(0xC0CBDC),
                'R' to argb(0xFEE761), 'r' to argb(0xF0B541), 'O' to argb(0xE8B796),
            ),
            supporter = true,
        ),
    )

    /** The Supporter Pack's hats (batch 36): like [SUPPORTER_SKINS], never for coins. */
    val SUPPORTER_HATS = listOf(
        Hat(
            "halo", "Halo", 0,
            listOf(
                "..KKKKKKK..",
                ".K1111111K.",
                "K12KKKKK21K",
                ".K1111111K.",
                "..KKKKKKK..",
                ".....K.....",
            ),
            mapOf('1' to argb(0xFEE761), '2' to argb(0xFFFFFF)),
            supporter = true,
        ),
        Hat(
            "propeller", "Propeller cap", 0,
            listOf(
                "KKKK.K.KKKK",
                "K11KK3KK22K",
                ".KKKK3KKKK.",
                "...K131K...",
                "..K12121K..",
                ".K1212121K.",
                "KKKKKKKKKKK",
            ),
            mapOf('1' to argb(0xE43B44), '2' to argb(0x2C6FD1), '3' to argb(0xFEE761)),
            supporter = true,
        ),
    )

    /**
     * The gold Byrdman (batch 40, #115, the true ending): granted with the ending: the last boss beaten
     * once (`Progress.goldEarned`), and never sold: not for coins, not in the Supporter Pack, not anywhere. The shop
     * shows it only once it is earned, to put on. Polished gold with a royal-purple scarf and a dark
     * bronze outline, so it reads apart from the classic (red scarf) and the coin shop's Sunbeam
     * (white scarf). Its body is a deep metallic gold with an amber shade (#173): the first gold,
     * #FFD23F, was the classic body's yellow to the eye. Looks only.
     */
    val GOLD_BYRDMAN = Skin(
        "goldbyrd", "Gold Byrdman", 0,
        mapOf(
            'Y' to argb(0xF2B200), 'y' to argb(0xA86A00), 'K' to argb(0x5A3208),
            'R' to argb(0x8E44D8), 'r' to argb(0x5B2A9A), 'O' to argb(0xFF9A3C),
        ),
    )

    /** Every skin: the shop's, then the Supporter Pack's, then the gold Byrdman. */
    val ALL_SKINS = SKINS + SUPPORTER_SKINS + GOLD_BYRDMAN

    /**
     * The feather hats (batch 27): never sold. Each is earned by finding every feather of its tier
     * (1, 2, 3 in order) across a whole world ([com.jaypetez.byrdman.ui.FeatherRecord.hatEarned]),
     * and coloured like that tier's feathers ([FeatherArt]). Price 0: not for coins.
     */
    val FEATHER_HATS = listOf(
        Hat(
            "quill", "Sky Quill Cap", 0,
            listOf(
                "........KK.",
                ".......K1K.",
                "......K12K.",
                "......K1K..",
                "...KKKK2K..",
                "..K3333KK..",
                ".K3333333K.",
                "KKKKKKKKKKK",
            ),
            mapOf('1' to argb(0x7FE6FF), '2' to argb(0x2A93C9), '3' to argb(0x3A4466)),
        ),
        Hat(
            "plume", "Rose Plume", 0,
            listOf(
                ".....KK....",
                "....K11K...",
                "...K1122K..",
                "...K1212K..",
                "....K11K...",
                ".....K1K...",
                "KKKKKKKKKKK",
                "K333333333K",
                "KKKKKKKKKKK",
            ),
            mapOf('1' to argb(0xFF8FDD), '2' to argb(0xC2379C), '3' to argb(0xFEE761)),
        ),
        Hat(
            "crest", "Violet Crest", 0,
            listOf(
                ".K...K...K.",
                "K1K.K1K.K1K",
                "K2K.K2K.K2K",
                "K1K.K1K.K1K",
                ".K1KK2KK1K.",
                "..K11111K..",
                "KKKKKKKKKKK",
                "K333333333K",
                "KKKKKKKKKKK",
            ),
            mapOf('1' to argb(0xC2A8FF), '2' to argb(0x6C4BD8), '3' to argb(0xFFFFFF)),
        ),
    )

    /** The feather tier (1..3) whose hat [id] is, or 0. */
    fun featherHatTier(id: String?): Int = FEATHER_HATS.indexOfFirst { it.id == id } + 1

    /** Every hat: the shop's, then the events', the Supporter Pack's and the feather hats. */
    val ALL_HATS = HATS + EVENT_HATS + SUPPORTER_HATS + FEATHER_HATS

    val DEFAULT_SKIN = SKINS.first()
    val NO_HAT = HATS.first()

    fun skin(id: String?): Skin? = ALL_SKINS.firstOrNull { it.id == id }
    fun hat(id: String?): Hat? = ALL_HATS.firstOrNull { it.id == id }
}
