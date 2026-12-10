package com.jaypetez.byrdman.art

/**
 * World 10's own pixel art (batch 39): the Kenney pack has no cuckoos, wind-up beetles, toy soldiers,
 * clock bells or mechanical crows, so they are made here in the house style (one character per
 * pixel, a dark outline) and turned into bitmaps once, when the renderer starts.
 *
 * The tower's backdrops are dark wood and greyed brass, so every hazard is bright and warm, or
 * bright and cold, in a deep outline: a red tin beetle with a gold key, a yellow cuckoo, a red-coated
 * drummer with a gold drum, silver gear-saws, a gold spinning gear, the King's polished brass suit.
 * `ClockSpritesTest` keeps 3:1 against every World 10 sky, floor and scenery band. The bell only
 * helps (it slows things down): it is gold but has no hazard outline. Critters face left, towards the bird.
 */
object ClockSprites {
    /** Pixel colours (ARGB). '.' is transparent. */
    val PALETTE: Map<Char, Int> = mapOf(
        'K' to 0xFF140E0A.toInt(), // outline: near-black brown
        'E' to 0xFF0A0806.toInt(), // eye
        'w' to 0xFFFFFFFF.toInt(), // white: a shine, a belt
        'R' to 0xFFFF7A3C.toInt(), // red-orange tin, a red coat (bright: it reads on the tower's dark scenery)
        'r' to 0xFFC8462A.toInt(), // red-orange, shaded
        'Y' to 0xFFFFD84A.toInt(), // gold: a key, a drum, a crown
        'y' to 0xFFD09A22.toInt(), // gold, shaded
        'B' to 0xFF5AB4FF.toInt(), // blue: a cuckoo's wing, a soldier's trousers
        'b' to 0xFF2E6AC0.toInt(), // blue, shaded
        'C' to 0xFFFFF0A0.toInt(), // cuckoo: pale yellow
        'O' to 0xFFFF8A2A.toInt(), // orange: a beak
        'T' to 0xFFE8C090.toInt(), // cork: tan
        't' to 0xFFB08050.toInt(), // cork, shaded
        'S' to 0xFFE8EEF4.toInt(), // steel: a saw
        's' to 0xFF9AA4B0.toInt(), // steel, shaded
        'M' to 0xFFFFC86A.toInt(), // the King's brass, polished
        'm' to 0xFFC8843A.toInt(), // the King's brass, shaded
        'G' to 0xFF6E7684.toInt(), // the King's iron joints, an exposed gear
        'N' to 0xFF2A2630.toInt(), // the crow inside: black feathers (deep, outlined by the brass)
        'H' to 0xFFFF5A3A.toInt(), // glowing red: his eyes in phase 3, a hot crack
        'P' to 0xFFF8E070.toInt(), // the bell's gold (no hazard outline)
        'p' to 0xFFB8902E.toInt(), // the bell's shade
        'd' to 0xFF6A5A36.toInt(), // a bell resting after a ring: tarnished
    )

    private class Grid(val w: Int, val h: Int) {
        val px = Array(h) { CharArray(w) { '.' } }
        fun put(x: Int, y: Int, ch: Char) {
            if (x in 0 until w && y in 0 until h) px[y][x] = ch
        }
        fun get(x: Int, y: Int) = if (x in 0 until w && y in 0 until h) px[y][x] else '.'
        fun rect(x0: Int, y0: Int, x1: Int, y1: Int, ch: Char) {
            for (y in y0..y1) for (x in x0..x1) put(x, y, ch)
        }

        fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, fill: Char) {
            for (y in 0 until h) for (x in 0 until w) {
                val dx = (x + 0.5f - cx) / rx
                val dy = (y + 0.5f - cy) / ry
                if (dx * dx + dy * dy <= 1f) put(x, y, fill)
            }
        }

        /** Every transparent pixel next to (not diagonally) a filled one becomes the outline. */
        fun outline(ch: Char = 'K') {
            val edge = ArrayList<Pair<Int, Int>>()
            for (y in 0 until h) for (x in 0 until w) {
                if (px[y][x] != '.') continue
                if (listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1).any { (a, b) -> get(a, b) != '.' && get(a, b) != ch }) edge += x to y
            }
            for ((x, y) in edge) px[y][x] = ch
        }

        fun rows(): List<String> = px.map { it.concatToString() }
    }

    /** A wind-up beetle (14 x 12, its box), facing left: a red tin shell, a gold key on its back ([turn]: its two positions). */
    private fun beetle(turn: Int): List<String> {
        val g = Grid(14, 12)
        g.ellipse(7f, 8f, 5.5f, 3.5f, 'R')
        g.rect(2, 9, 11, 10, 'r')
        g.rect(2, 7, 3, 8, 'E') // its eye, at the front (left)
        g.put(2, 7, 'w')
        // Legs.
        for (x in listOf(4, 7, 10)) g.put(x, 11, 'K')
        // The key, on its back: upright, or turned flat.
        if (turn == 0) {
            g.rect(8, 2, 8, 4, 'y')
            g.rect(7, 0, 9, 1, 'Y')
        } else {
            g.rect(6, 4, 10, 4, 'y')
            g.rect(5, 3, 5, 5, 'Y')
            g.rect(11, 3, 11, 5, 'Y')
        }
        g.outline()
        return g.rows()
    }

    val BEETLE_1 = beetle(0)
    val BEETLE_2 = beetle(1)

    /**
     * A cuckoo out of its clock (27 x 10, its box): a pale yellow bird at the front (left) with an
     * orange beak, on a red spring back to its door (the right end).
     */
    val CUCKOO: List<String> = run {
        val g = Grid(27, 10)
        g.ellipse(6f, 5f, 4.5f, 3.6f, 'C')
        g.rect(2, 4, 3, 5, 'E')
        g.put(2, 4, 'w')
        g.rect(0, 5, 1, 6, 'O')
        g.rect(6, 6, 9, 7, 'B')
        // The spring: a zigzag back to the door.
        for (x in 11 until 26) g.put(x, if ((x / 2) % 2 == 0) 3 else 6, 'R')
        for (x in 11 until 26 step 2) for (y in 3..6) g.put(x, y, 'R')
        g.outline()
        return@run g.rows()
    }

    /**
     * A cuckoo clock's house (18 x 30, its cell and the house above it): dark wood with a roof, a
     * small dial and its door at the front (left), shut, cracked (the tell) or open. No part of the
     * game: drawn behind the play, darker than any hazard.
     */
    private fun house(door: Int): List<String> {
        val g = Grid(18, 30)
        g.rect(2, 6, 15, 29, 'm')
        g.rect(3, 7, 14, 28, 'y')
        for (y in 0 until 6) g.rect(8 - y - 1, y, 9 + y, y, 'r')
        g.ellipse(9f, 11f, 3.5f, 3.5f, 'w')
        g.put(9, 9, 'K'); g.put(9, 10, 'K'); g.put(10, 11, 'K')
        // The door, on the left face, at the cuckoo's height (its rows 8..18 from the bottom).
        when (door) {
            0 -> g.rect(2, 12, 4, 21, 'r')
            1 -> { g.rect(2, 12, 4, 21, 'r'); g.rect(2, 16, 2, 17, 'Y') }
            else -> g.rect(2, 12, 4, 21, 'E')
        }
        g.outline()
        return g.rows()
    }

    val HOUSE_SHUT = house(0)
    val HOUSE_AJAR = house(1)
    val HOUSE_OPEN = house(2)

    /** A toy-soldier drummer (12 x 18, its box), facing left: a red coat, blue trousers, a gold drum; its sticks down, or up (the tell). */
    private fun drummer(up: Boolean): List<String> {
        val g = Grid(12, 18)
        g.rect(4, 0, 8, 3, 'N') // the tall hat
        g.rect(4, 4, 8, 6, 'C') // the face
        g.put(4, 5, 'E')
        g.rect(3, 7, 10, 12, 'R') // the coat
        g.put(6, 7, 'w'); g.put(6, 8, 'w'); g.put(6, 9, 'w')
        g.rect(4, 13, 5, 16, 'B'); g.rect(8, 13, 9, 16, 'B') // trousers
        g.rect(0, 10, 3, 13, 'Y') // the drum, in front
        g.rect(0, 13, 3, 13, 'y')
        if (up) { g.rect(1, 3, 1, 7, 'w'); g.rect(3, 4, 3, 7, 'w') } else { g.rect(0, 8, 2, 8, 'w'); g.rect(4, 8, 5, 8, 'w') }
        g.outline()
        return g.rows()
    }

    val DRUMMER_1 = drummer(false)
    val DRUMMER_2 = drummer(true)

    /** A cork (10 x 10, its shot's box): tan, in a dark outline. */
    val CORK: List<String> = run {
        val g = Grid(10, 10)
        g.ellipse(5f, 5f, 3.8f, 3.2f, 'T')
        g.rect(3, 6, 6, 6, 't')
        g.outline()
        g.rows()
    }

    /** The King's gear-saw (12 x 12): a bright steel disc with teeth, rolling. */
    val GEAR_SAW: List<String> = run {
        val g = Grid(12, 12)
        g.ellipse(6f, 6f, 4.6f, 4.6f, 'S')
        for ((x, y) in listOf(6 to 0, 6 to 11, 0 to 6, 11 to 6, 2 to 2, 9 to 2, 2 to 9, 9 to 9)) g.put(x, y, 's')
        g.ellipse(6f, 6f, 1.5f, 1.5f, 'G')
        g.outline()
        g.rows()
    }

    /** The King's spinning gear (14 x 14): gold, toothed, a dark hub. */
    val GEAR_SPIN: List<String> = run {
        val g = Grid(14, 14)
        g.ellipse(7f, 7f, 5f, 5f, 'Y')
        for ((x, y) in listOf(7 to 0, 6 to 0, 7 to 13, 6 to 13, 0 to 6, 0 to 7, 13 to 6, 13 to 7, 2 to 2, 11 to 2, 2 to 11, 11 to 11)) g.put(x, y, 'y')
        g.ellipse(7f, 7f, 1.8f, 1.8f, 'N')
        g.outline()
        g.rows()
    }

    /** A bell (16 x 16): gold, flared at its mouth, with its clapper; tarnished ([resting]) while it rests after a ring. No hazard outline. */
    private fun bell(resting: Boolean): List<String> {
        val g = Grid(16, 16)
        val fill = if (resting) 'd' else 'P'
        g.rect(7, 0, 8, 1, 'p')
        g.ellipse(8f, 7f, 4.5f, 5.5f, fill)
        g.rect(2, 10, 13, 12, fill)
        g.rect(2, 12, 13, 12, 'p')
        g.rect(7, 13, 8, 14, 'p')
        if (!resting) g.put(6, 4, 'w')
        return g.rows()
    }

    val BELL = bell(false)
    val BELL_RESTING = bell(true)

    /** How many screen units each pixel of the King is drawn (batch 15, #224: 3, so he is 45 x 36 round his 30 x 24 box, see [BossLooks]). */
    const val BIG_SCALE = 3

    /**
     * The Mecha Crow King (15 x 12, drawn at [BIG_SCALE]): the crow from World 1 in a clockwork suit of
     * polished brass, a gold crown, facing left; [wings] up or down. Phase 2 his suit is dented, a gear
     * showing through; phase 3 cracked, his eyes glowing red.
     */
    private fun king(phase: Int, wings: Int): List<String> {
        val g = Grid(15, 12)
        g.ellipse(8f, 7f, 5.5f, 4f, 'M') // the suit
        g.rect(4, 9, 12, 10, 'm')
        g.ellipse(4f, 4f, 2.6f, 2.4f, 'N') // the crow's head in its helmet
        g.rect(0, 4, 1, 4, 'Y') // the beak
        g.put(3, 3, if (phase == 2) 'H' else 'w')
        g.rect(3, 0, 5, 1, 'Y') // the crown
        g.put(3, 0, 'y'); g.put(5, 0, 'y')
        // Wings of brass plates.
        if (wings == 0) g.rect(8, 2, 12, 4, 'm') else g.rect(8, 6, 13, 8, 'm')
        g.rect(6, 11, 6, 11, 'G'); g.rect(10, 11, 10, 11, 'G') // legs
        if (phase >= 1) { g.ellipse(9f, 7f, 1.6f, 1.6f, 'G') } // a gear showing through a dent
        if (phase >= 2) { g.put(11, 6, 'H'); g.put(12, 7, 'H'); g.put(7, 9, 'H') } // hot cracks
        g.outline()
        return g.rows()
    }

    val KING_1A = king(0, 0)
    val KING_1B = king(0, 1)
    val KING_2A = king(1, 0)
    val KING_2B = king(1, 1)
    val KING_3A = king(2, 0)
    val KING_3B = king(2, 1)

    /** The little crow, out of his suit (10 x 8), flapping away sulking: wings up or down. */
    private fun crow(wings: Int): List<String> {
        val g = Grid(10, 8)
        g.ellipse(5f, 5f, 3.2f, 2.4f, 'N')
        g.ellipse(2.5f, 3.5f, 1.8f, 1.6f, 'N')
        g.put(0, 3, 'Y')
        g.put(2, 3, 'w')
        if (wings == 0) g.rect(5, 0, 7, 2, 'N') else g.rect(5, 6, 8, 7, 'N')
        return g.rows()
    }

    val CROW_1 = crow(0)
    val CROW_2 = crow(1)

    /** A gear from his suit, tumbling out when he is beaten (6 x 6). */
    val PIECE: List<String> = run {
        val g = Grid(6, 6)
        g.ellipse(3f, 3f, 2.6f, 2.6f, 'M')
        g.put(3, 3, 'G')
        g.rows()
    }

    /** Every sprite by name, for the renderer to turn into bitmaps and the tests to check. */
    val ALL: Map<String, List<String>> = mapOf(
        "beetle1" to BEETLE_1, "beetle2" to BEETLE_2, "cuckoo" to CUCKOO,
        "houseShut" to HOUSE_SHUT, "houseAjar" to HOUSE_AJAR, "houseOpen" to HOUSE_OPEN,
        "drummer1" to DRUMMER_1, "drummer2" to DRUMMER_2, "cork" to CORK,
        "gearSaw" to GEAR_SAW, "gearSpin" to GEAR_SPIN, "bell" to BELL, "bellResting" to BELL_RESTING,
        "king1a" to KING_1A, "king1b" to KING_1B, "king2a" to KING_2A, "king2b" to KING_2B, "king3a" to KING_3A, "king3b" to KING_3B,
        "crow1" to CROW_1, "crow2" to CROW_2, "piece" to PIECE,
    )

    /** Every hazard (they hurt): each must read against the tower's skies, its floors and its scenery. */
    val HAZARDS = listOf(
        "beetle1", "beetle2", "cuckoo", "drummer1", "drummer2", "cork", "gearSaw", "gearSpin",
        "king1a", "king1b", "king2a", "king2b", "king3a", "king3b",
    )


    /** ARGB pixels of [rows], row by row from the top. */
    fun pixels(rows: List<String>): IntArray = ByrdmanSprites.pixels(rows, PALETTE)
}
