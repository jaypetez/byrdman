package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Tile

/**
 * Which picture to use for what. Indices are into the Kenney Pixel Platformer sheets:
 * `tiles.png` (18 px, 20 columns), `characters.png` (24 px, 9 columns) and
 * `backgrounds.png` (24 px, 8 columns). Pure Kotlin, so the choices are unit-tested.
 */
object TileArt {
    const val TILE_COLUMNS = 20
    const val CHAR_COLUMNS = 9
    const val BG_COLUMNS = 8

    /** A world's look: ground tiles and background layers. */
    data class Theme(
        val name: String,
        /** Ground surface, single column / left end / middle / right end. */
        val topSingle: Int,
        val topLeft: Int,
        val topMiddle: Int,
        val topRight: Int,
        /** Ground below the surface (two variants, picked by position). */
        val fill: IntArray,
        /** Background: sky, far scenery (two variants), and the colour under the scenery. */
        val bgSky: Int,
        val bgFar: IntArray,
        val bgFill: Int,
        /** Decorations growing on top of the ground (grass, bushes, trees). */
        val decor: IntArray,
        /**
         * A colour matrix (4 x 5, as Android's `ColorMatrix`) the ground tiles are drawn through, on
         * top of the time of day's tint, or null to draw them as they are. The volcano's basalt.
         */
        val ground: FloatArray? = null,
    )

    val MEADOW = Theme(
        "meadow", topSingle = 0, topLeft = 1, topMiddle = 2, topRight = 3,
        fill = intArrayOf(122, 121), bgSky = 0, bgFar = intArrayOf(9, 11), bgFill = 16,
        decor = intArrayOf(124, 125, 126),
    )

    val FOREST = Theme(
        "forest", topSingle = 40, topLeft = 41, topMiddle = 42, topRight = 43,
        fill = intArrayOf(141, 142), bgSky = 6, bgFar = intArrayOf(15, 14), bgFill = 22,
        decor = intArrayOf(126, 127, 125),
    )

    /**
     * Snowy Peaks: the sheet's snow-capped ground (80-83) over plain, borderless earth (4, 5),
     * the pale sky with bare snowdrifts behind (no trees), and pines, snowmen and frosted shrubs.
     */
    val SNOW = Theme(
        "snow", topSingle = 80, topLeft = 81, topMiddle = 82, topRight = 83,
        fill = intArrayOf(4, 5), bgSky = 1, bgFar = intArrayOf(10, 8), bgFill = 17,
        // No snowman: at ground level it reads as an enemy to dodge.
        decor = intArrayOf(126, 144),
    )

    /**
     * Desert canyon: the sheet's borderless sand-topped ground (60-63; the Forest has the outlined
     * 40-43) over plain earth (4, 5), the orange desert sky with dunes and palms behind (4, 12, 13,
     * 20), and nothing growing on the ground: a cactus is a hazard here ([DesertSprites]), the
     * sheet's sprouts are the same green and upright shape, and its white tuft would read as one
     * of the vulture's bones. Bare sand reads plainly as safe.
     */
    val DESERT = Theme(
        "desert", topSingle = 60, topLeft = 61, topMiddle = 62, topRight = 63,
        fill = intArrayOf(4, 5), bgSky = 4, bgFar = intArrayOf(12, 13), bgFill = 20,
        decor = IntArray(0),
    )

    /**
     * The volcano's basalt: the sheet's grass-topped ground turned grey, every channel the same mix
     * of the tile's colour (a touch of violet), so its green grass becomes a pale ash crust on top,
     * its orange earth dark basalt below and its outline near black (grass (54, 227, 119) to about
     * (145, 139, 147); earth (203, 129, 94) to about (54, 48, 56)). The lava, spouts and fire are the
     * only bright warm things against it.
     */
    val BASALT = floatArrayOf(
        -0.2f, 0.65f, -0.1f, 0f, 20f,
        -0.2f, 0.65f, -0.1f, 0f, 14f,
        -0.2f, 0.65f, -0.1f, 0f, 22f,
        0f, 0f, 0f, 1f, 0f,
    )

    /**
     * The volcano: the sheet's second grass-topped row (20-23, no other world uses it) over plain
     * earth (4, 5), all drawn through [BASALT] so the tops read as a pale ash crust over dark rock; the
     * orange sky behind on the menus. Nothing grows on the ground: anything bright or upright there
     * could be taken for a spout or a flame ([VolcanoSprites]).
     */
    val VOLCANO = Theme(
        "volcano", topSingle = 20, topLeft = 21, topMiddle = 22, topRight = 23,
        fill = intArrayOf(4, 5), bgSky = 5, bgFar = intArrayOf(13, 21), bgFill = 21,
        decor = IntArray(0), ground = BASALT,
    )

    /**
     * The sky castle's stone: the sheet's white-topped ground turned a pale blue-grey, every channel
     * the same mix of the tile's colour plus a cool lift, so its white top stays a bright, cloud-dusted
     * crest (white (255, 255, 255) to about (248, 250, 255)), its orange earth becomes dressed stone
     * (earth (203, 129, 94) to about (144, 146, 160)) and its outline a soft slate.
     */
    val STONE = floatArrayOf(
        0.22f, 0.5f, 0.18f, 0f, 18f,
        0.22f, 0.5f, 0.18f, 0f, 20f,
        0.22f, 0.5f, 0.18f, 0f, 34f,
        0f, 0f, 0f, 1f, 0f,
    )

    /**
     * The sky castle: the sheet's white-topped ground (100-103, no other world uses it) over plain
     * earth (4, 5), all drawn through [STONE] so it reads as castle stone with a white crest; the
     * pale sky with clouds behind on the menus. Nothing grows on the ground: anything upright or
     * puffy there could be taken for a lightning cloud or a bouncy cloud ([SkySprites]).
     */
    val SKY = Theme(
        "sky", topSingle = 100, topLeft = 101, topMiddle = 102, topRight = 103,
        fill = intArrayOf(4, 5), bgSky = 2, bgFar = intArrayOf(8, 8), bgFill = 18,
        decor = IntArray(0), ground = STONE,
    )

    /**
     * The night city: rooftops of moonlit slate over brick, drawn from [NightSprites] in the game
     * (the sheet's tall earth row, 140-143, stands in for them on the menus), and the pale sky with
     * clouds behind. Nothing grows on a roof: anything upright there could be taken for a chimney, a
     * lamp or a pigeon.
     */
    val NIGHT = Theme(
        "night", topSingle = 140, topLeft = 141, topMiddle = 142, topRight = 143,
        fill = intArrayOf(123, 143), bgSky = 3, bgFar = intArrayOf(10, 11), bgFill = 19,
        decor = IntArray(0),
    )

    /**
     * The reef's sand: the desert's sand-topped ground washed pale and a little cool, every channel
     * lifted towards a sea-bleached cream (sand (247, 195, 130) to about (238, 216, 186); earth
     * (203, 129, 94) to about (203, 163, 141)), so it reads as a beach and a sea floor, not the
     * desert's hot orange.
     */
    val SEA_SAND = floatArrayOf(
        0.7f, 0f, 0f, 0f, 61f,
        0f, 0.7f, 0f, 0f, 79f,
        0f, 0f, 0.7f, 0f, 95f,
        0f, 0f, 0f, 1f, 0f,
    )

    /**
     * The coral reef: the sheet's sand-topped ground (60-63) over plain earth (4, 5), all drawn
     * through [SEA_SAND]; the pale sky with clouds behind on the menus. Nothing grows on the sand:
     * coral heads there are a hazard (spikes), so anything upright could be taken for one.
     */
    val REEF = Theme(
        "reef", topSingle = 60, topLeft = 61, topMiddle = 62, topRight = 63,
        fill = intArrayOf(4, 5), bgSky = 2, bgFar = intArrayOf(8, 8), bgFill = 18,
        decor = IntArray(0), ground = SEA_SAND,
    )

    /**
     * The Moon (batch 38): the sheet's snow-capped ground (80-83, Snowy Peaks' too) over plain earth
     * (4, 5), all drawn through [MoonSprites.DUST] so its snow becomes pale lunar dust over grey rock;
     * the pale sky with bare drifts behind on the menus. Nothing grows on the Moon: its spikes are
     * violet crystals ([MoonSprites]), and anything else upright could be taken for one.
     */
    val MOON = Theme(
        "moon", topSingle = 80, topLeft = 81, topMiddle = 82, topRight = 83,
        fill = intArrayOf(4, 5), bgSky = 1, bgFar = intArrayOf(10, 8), bgFill = 17,
        decor = IntArray(0), ground = MoonSprites.DUST,
    )

    /**
     * The tower's floors: the sheet's snow-capped ground turned old wood and tarnished brass, every
     * channel a warm mix of the tile's colour, so its white top becomes a dull brass rim (white to
     * about (180, 144, 92)) and its orange earth dark oak below (earth (203, 129, 94) to about
     * (115, 88, 58)). Dark and greyed, so the tower's bright brass hazards stand off it.
     */
    val BRASS = floatArrayOf(
        0.18f, 0.36f, 0.08f, 0f, 22f,
        0.15f, 0.28f, 0.07f, 0f, 14f,
        0.09f, 0.18f, 0.04f, 0f, 9f,
        0f, 0f, 0f, 1f, 0f,
    )

    /**
     * The Clockwork Tower (batch 39): the sheet's snow-capped ground (80-83) over plain earth (4, 5),
     * all drawn through [BRASS]; the pale sky with drifts behind on the menus. Nothing grows on its
     * floors: its pistons, beetles and drummers stand there, and anything upright could be taken for one.
     */
    val CLOCK = Theme(
        "clock", topSingle = 80, topLeft = 81, topMiddle = 82, topRight = 83,
        fill = intArrayOf(4, 5), bgSky = 3, bgFar = intArrayOf(10, 11), bgFill = 19,
        decor = IntArray(0), ground = BRASS,
    )

    /**
     * The look of world [world]: 2 is the Forest, 3 Snowy Peaks, 4 the Desert canyon, 5 the Volcano,
     * 6 the Sky castle, 7 the Night city, 8 the Coral reef, 9 the Moon, 10 the Clockwork Tower;
     * training, 1 and Endless are the Meadow.
     */
    fun forWorld(world: Int): Theme = when (world) {
        2 -> FOREST
        3 -> SNOW
        4 -> DESERT
        5 -> VOLCANO
        6 -> SKY
        7 -> NIGHT
        8 -> REEF
        9 -> MOON
        10 -> CLOCK
        else -> MEADOW
    }

    /** Tiles and things the Clockwork Tower draws itself ([ClockSprites] and the ClockPainter), not from the Kenney sheets. */
    fun clockSprite(t: Tile): Boolean = t.conveyor
    fun clockSprite(k: EntityKind): Boolean =
        k == EntityKind.GEAR || k == EntityKind.PENDULUM || k == EntityKind.BELL || k == EntityKind.CUCKOO || k == EntityKind.BEETLE ||
            k == EntityKind.PISTON || k == EntityKind.DRUMMER || k == EntityKind.CROW_KING

    /** Things the Moon draws itself ([MoonSprites] and the MoonPainter), not from the Kenney sheets. */
    fun moonSprite(k: EntityKind): Boolean =
        k == EntityKind.FUEL || k == EntityKind.METEOR || k == EntityKind.ROVER || k == EntityKind.UFO

    /** Things the coral reef draws itself ([ReefSprites] and the ReefPainter), not from the Kenney sheets. */
    fun reefSprite(k: EntityKind): Boolean =
        k == EntityKind.AIR_BUBBLE || k == EntityKind.JELLYFISH || k == EntityKind.PUFFER || k == EntityKind.CRAB
    fun reefSprite(t: Tile): Boolean = t == Tile.CURRENT_BACK || t == Tile.CURRENT_FORWARD

    /** Tiles and things drawn from [SkySprites] rather than the Kenney sheets. */
    fun skySprite(t: Tile): Boolean = t == Tile.CLOUD || t == Tile.RAMPART
    fun skySprite(k: EntityKind): Boolean = k == EntityKind.LIGHTNING || k == EntityKind.STORM_EAGLE

    /** Falling rocks and icicles: [RockArt] draws them, not the Kenney sheets (#229). */
    fun rockSprite(k: EntityKind): Boolean = k == EntityKind.ROCK

    /** Tiles and things drawn from [VolcanoSprites] rather than the Kenney sheets. */
    fun volcanoSprite(t: Tile): Boolean = t == Tile.LAVA

    /** Tiles drawn from [RideSprites] (the rail track). */
    fun rideSprite(t: Tile): Boolean = t == Tile.RAIL
    fun volcanoSprite(k: EntityKind): Boolean = k == EntityKind.FIRE_SPOUT || k == EntityKind.FIRE_BAT || k == EntityKind.PHOENIX

    /** The first three worlds' bosses, drawn from [BossSprites] (batch 15, #164: they were the pack's flyer at three sizes). */
    fun bossSprite(k: EntityKind): Boolean = k == EntityKind.CROW || k == EntityKind.OWL || k == EntityKind.HAWK

    /** Tiles and things the night city draws itself ([NightSprites] and the NightPainter), not from the Kenney sheets. */
    fun nightSprite(t: Tile): Boolean = t == Tile.CHIMNEY
    fun nightSprite(k: EntityKind): Boolean =
        k == EntityKind.LAMP || k == EntityKind.NEON || k == EntityKind.PIGEON || k == EntityKind.SMOKE || k == EntityKind.BAT

    /** [m] (a 4 x 5 colour matrix) applied to the opaque colour [argb], clamped: what the tile art turns into. */
    fun applyMatrix(m: FloatArray, argb: Int): Int {
        val r = (argb shr 16 and 255).toFloat()
        val g = (argb shr 8 and 255).toFloat()
        val b = (argb and 255).toFloat()
        fun ch(row: Int) = (m[row * 5] * r + m[row * 5 + 1] * g + m[row * 5 + 2] * b + m[row * 5 + 4]).toInt().coerceIn(0, 255)
        return (argb and 0xFF000000.toInt()) or (ch(0) shl 16) or (ch(1) shl 8) or ch(2)
    }

    /**
     * The picture for a solid tile, given whether its neighbours are solid. The surface (nothing
     * solid above) gets grass with proper ends; everything below is plain ground.
     */
    fun solid(theme: Theme, above: Boolean, left: Boolean, right: Boolean, col: Int, row: Int): Int = when {
        above -> theme.fill[Math.floorMod(col * 7 + row * 3, theme.fill.size)]
        left && right -> theme.topMiddle
        right -> theme.topLeft
        left -> theme.topRight
        else -> theme.topSingle
    }

    /**
     * Issue #219: the tile drawn at [col], [row] of a level [widthTiles] wide whose own tile there is
     * [own]. Past a stage's last column the ground carries on (its two ground rows, as the core already
     * has before the first column), so a wide phone sees ground and scenery past the finish door, not
     * a black drop. Looks only: the sim's level still ends where it ends. Endless never ends.
     */
    fun drawn(own: Tile, col: Int, row: Int, widthTiles: Int, endless: Boolean): Tile =
        if (!endless && col >= widthTiles && row in 0..1) Tile.SOLID else own

    /** Tiles and things drawn from [DesertSprites] rather than the Kenney sheets. */
    fun desertSprite(t: Tile): Boolean = t == Tile.QUICKSAND || t == Tile.CACTUS
    fun desertSprite(k: EntityKind): Boolean = k == EntityKind.SCORPION || k == EntityKind.TUMBLEWEED || k == EntityKind.VULTURE

    /** Pictures for the other tiles. -1 = drawn by hand (no sprite). */
    fun tile(t: Tile): Int = when (t) {
        Tile.BREAKABLE -> 26
        Tile.ONEWAY -> 146
        Tile.CRUMBLE -> 147
        Tile.SPIKE_UP, Tile.SPIKE_DOWN -> 68
        Tile.SPRING -> 108
        Tile.BOOST -> 88
        Tile.GATE -> 28
        else -> -1
    }

    /**
     * Pictures for pickups and flags (from `tiles.png`). Magnet, mega and rocket have none: they are drawn as a timer ring
     * (GameRenderer, PowerRings). Nor has a falling rock: the sheet has no boulder or icicle, so [RockArt] draws them (#229).
     */
    fun item(k: EntityKind): Int = when (k) {
        EntityKind.COIN -> 151
        EntityKind.BIG_COIN -> 67
        EntityKind.SEEDS -> 8
        EntityKind.SHIELD -> 148
        EntityKind.RAPID -> 8
        EntityKind.HEART -> 44
        EntityKind.CHECKPOINT -> 111
        EntityKind.FINISH -> 130
        else -> -1
    }

    /** Animation frames for enemies and moving hazards (from `characters.png`). */
    fun character(k: EntityKind): IntArray = FRAMES[k.ordinal]

    private val FRAMES: Array<IntArray> = EntityKind.entries.map { k ->
        when (k) {
            EntityKind.FLYER -> intArrayOf(24, 25, 26, 25)
            EntityKind.HOVERER -> intArrayOf(15, 16)
            EntityKind.DIVER -> intArrayOf(13, 14)
            EntityKind.SQUIRREL -> intArrayOf(18, 19, 20, 19)
            EntityKind.CANNON -> intArrayOf(21, 22)
            EntityKind.SAW, EntityKind.SAW_MOVING, EntityKind.MACE -> intArrayOf(8)
            EntityKind.CRUSHER -> intArrayOf(11, 12)
            else -> IntArray(0)
        }
    }.toTypedArray()

    val FLAG_FRAMES = intArrayOf(111, 112)

    /** Which frame to show at [tick], changing every [ticksPerFrame]. */
    fun frame(frames: IntArray, tick: Int, ticksPerFrame: Int = 8): Int =
        frames[Math.floorMod(tick / ticksPerFrame, frames.size)]

    /** A decoration for the ground surface at [col], or -1 for none (about one column in five). */
    fun decor(theme: Theme, col: Int): Int {
        if (theme.decor.isEmpty()) return -1
        val h = Math.floorMod(col * 2654435761L.toInt(), 97)
        return if (h < 20) theme.decor[h % theme.decor.size] else -1
    }

    const val HEART_FULL = 44
    const val HEART_EMPTY = 46
    const val FLAG_UP = 111
    const val FLAG_WAVE = 112
}
