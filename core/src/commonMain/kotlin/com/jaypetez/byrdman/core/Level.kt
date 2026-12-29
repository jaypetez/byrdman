package com.jaypetez.byrdman.core

import kotlin.math.floor

/** One cell of terrain. [ch] is how it is written in level text. */
enum class Tile(val ch: Char) {
    EMPTY('.'),
    SOLID('#'),
    /** Stand on it from above; jump up through it from below. */
    ONEWAY('='),
    /** Solid until a seed hits it. */
    BREAKABLE('B'),
    SPIKE_UP('^'),
    SPIKE_DOWN('v'),
    /** Stand on it like a one-way platform; it crumbles soon after and grows back later. */
    CRUMBLE('~'),
    /** Launches you high when you land or run onto it. Refreshes the double jump. */
    SPRING('S'),
    /** Running over it speeds you up for a while. */
    BOOST('>'),
    /** Rising air: lifts you while you're in it. */
    UPDRAFT('w'),
    /** Solid until every boss in the level is defeated (see [Game.gateOpen]). */
    GATE('L'),
    /** Solid ground you skate on: running on it builds speed that carries off the end ([Config.ICE_SPEED]). */
    ICE('I'),
    /** A headwind: slows your run while you're in it ([Config.WIND_SPEED]). */
    WIND_BACK('{'),
    /** A tailwind: speeds your run up while you're in it. */
    WIND_FORWARD('}'),
    /**
     * Quicksand: ground you sink into ([Player.sink]). On it you run slower and jump lower, and
     * staying on it too long ([Config.QUICKSAND_SINK_TICKS]) swallows you. Hop across it.
     */
    QUICKSAND('s'),
    /** A cactus: a tall, spiky hazard (like spikes, nearly a tile high). Stack them for a taller one. */
    CACTUS('|'),
    /**
     * Lava: glowing molten rock. Not ground: it can't be stood on, and sinking into it
     * ([Config.LAVA_SURFACE] below its top) burns you up ([DeathCause.BURNED]) like falling down a
     * pit, through a shield or a blink. Fill a pit with it (both ground rows) for a lava pool.
     */
    LAVA('l'),

    // World 6, the sky castle (appended, so every older tile keeps its place).
    /**
     * A bouncy cloud: land on it from above (jump up through it, like a one-way platform) and it
     * throws you back up at [Config.CLOUD_BOUNCE_VELOCITY], about 5.5 tiles high, refreshing the
     * double jump. Nobody can stand on one: a row of them is a run of bounces.
     */
    CLOUD('j'),
    /** A castle rampart: solid stone, drawn with a crenellated top. Plays exactly like [SOLID]. */
    RAMPART('n'),

    // World 7, the night city (appended likewise).
    /**
     * A chimney stack on a night-city roof: solid brick, so you hop it (or land on its top). One
     * may puff smoke ([EntityKind.SMOKE], written on the cell over its top) on a beat.
     */
    CHIMNEY('m'),
    /**
     * A rail (batch 31): stood on from above like a one-way platform, drawn as track. A mine cart
     * ride ([RideKind.CART]) runs along rails laid over pits; a break in them is a jump.
     */
    RAIL('_'),

    // World 8, the coral reef (appended likewise).
    /**
     * A current running back against the run (`(`): like a headwind, it drags your speed towards
     * [Config.CURRENT_SPEED] under the run speed while you're in it. Fill it from the sea floor up.
     */
    CURRENT_BACK('('),
    /** A current running with the run (`)`): it speeds you up towards [Config.CURRENT_SPEED] over the run speed. */
    CURRENT_FORWARD(')'),

    // World 10, the Clockwork Tower (appended likewise).
    /**
     * A conveyor belt running back against the run (`[`): solid ground that, while you stand on it,
     * drags your speed towards [Config.CONVEYOR_SPEED] under the run speed ([Player.drift]).
     */
    CONVEYOR_BACK('['),
    /** A conveyor belt running with the run (`]`): it speeds you up towards [Config.CONVEYOR_SPEED] over the run speed while you stand on it. */
    CONVEYOR_FORWARD(']'),
    ;

    val solid get() = this == SOLID || this == BREAKABLE || this == GATE || this == ICE || this == QUICKSAND || this == RAMPART || this == CHIMNEY ||
        conveyor

    /** A conveyor belt (World 10), either way. */
    val conveyor get() = this == CONVEYOR_BACK || this == CONVEYOR_FORWARD

    /** Can be stood on from above. */
    val standable get() = solid || this == ONEWAY || this == CRUMBLE || this == CLOUD || this == RAIL

    companion object {
        private val byChar = entries.associateBy { it.ch }
        fun of(ch: Char) = byChar[ch]
    }
}

/** Things placed in a level that aren't terrain. */
enum class EntityKind(val ch: Char) {
    COIN('o'),
    /** Three hidden per stage; all three earn a star. */
    BIG_COIN('C'),
    /** A pouch of seeds. */
    SEEDS('a'),
    CHECKPOINT('K'),
    FINISH('F'),

    // Obstacles. Their positions are a function of time (see [Motion]), except rocks.
    /** A platform sliding left and right. A run of M is one platform. */
    MOVER_H('M'),
    /** A platform rising and sinking. A run of U is one platform. */
    MOVER_V('U'),
    /** A spinning saw that stays put. */
    SAW('X'),
    /** A spinning saw moving up and down. */
    SAW_MOVING('Z'),
    /** Slams down onto the row it is written on, then rises again. A run of T is one crusher. */
    CRUSHER('T'),
    /** A spiked ball swinging on a chain from this point. */
    MACE('Q'),
    /** A rock that falls when you come near. */
    ROCK('R'),
    /** A tumbleweed: it starts rolling towards you, bouncing, when you come near. Hop it. */
    TUMBLEWEED('O'),

    // Enemies. Seeds defeat all but the cannon.
    /** A flyer weaving a figure of eight around its spot. */
    FLYER('b'),
    /** A hoverer bobbing slowly up and down, usually over a pit. */
    HOVERER('h'),
    /** Waits up high, swoops to the ground as you approach, then climbs back. */
    DIVER('d'),
    /** Rolls acorns along the ground towards you. */
    SQUIRREL('q'),
    /** Fires cannonballs towards you at its height. Seeds bounce off it. */
    CANNON('c'),
    /** A scorpion pacing back and forth along the ground: hop it (or seed it). */
    SCORPION('k'),

    // Bosses. Only seeds hurt them; defeating every boss opens the level's gates.
    /** World 1's boss: a giant crow. */
    CROW('W'),
    /** World 2's boss: a great horned owl, tougher and faster. */
    OWL('Y'),
    /** World 3's boss: a snow hawk, tougher and faster again, with a third volley. */
    HAWK('J'),
    /** World 4's boss: a vulture. Tougher again, and it drops bones that lie on the ground to be hopped. */
    VULTURE('V'),

    // Power-ups (picked up like coins).
    /** Absorbs the next hit. */
    SHIELD('P'),
    /** Collects coins near you for a while. */
    MAGNET('G'),
    /** Rapid fire: seeds topped up, and throwing costs nothing and has no cooldown for a while. */
    RAPID('r'),
    /** Gives back a heart. */
    HEART('H'),
    /** Mega (batch 30): big and unhurtable for a while, smashing breakable walls and enemies. */
    MEGA('g'),
    /** Rocket burst (batch 30): flies on ahead, fast and unhurtable, and never runs out over a pit. */
    ROCKET('y'),

    // Section markers: invisible, they start a stage gimmick when you run past them (see [Section]).
    /** A rising flood starts here. */
    FLOOD('%'),
    /** A wall of danger starts chasing you from here. */
    CHASE('&'),
    /** It goes dark from here: only a lantern around the bird lights the way (drawn by the app). */
    DARK('D'),
    /** Ends every flood, chase and darkness running. */
    SECTION_END('!'),

    // World 5, the volcano (appended, so every older kind keeps its place).
    /**
     * A fire spout in the ground: on a fixed beat it sputters (a harmless warning), then shoots a
     * column of flame [Config.SPOUT_HEIGHT] high (see [Motion.spoutState]). Write it on the ground.
     */
    FIRE_SPOUT('f'),
    /** A fire bat: swoops back and forth in a U under its spot, dipping to head height (slide under it). */
    FIRE_BAT('e'),
    /** World 5's boss: a phoenix. The toughest yet: it lobs fireballs that arc down ahead and burn on the ground. */
    PHOENIX('N'),

    // World 6, the sky castle (appended, so every older kind keeps its place).
    /**
     * Lightning: a small storm cloud hangs [Config.LIGHTNING_HEIGHT] over this cell and, on a fixed
     * beat, glows ([Config.LIGHTNING_WARN_TICKS], harmless: the warning), then strikes the ground
     * under it ([Config.LIGHTNING_STRIKE_TICKS]; see [Motion.lightningState]). Write it on the ground.
     */
    LIGHTNING('z'),
    /**
     * World 6's boss: a storm eagle. It marks spots on the ground far ahead, then strikes each with
     * lightning, which leaves it crackling a while (hop it); and it beats a gust at head height.
     */
    STORM_EAGLE('E'),
    // World 7, the night city (appended, so every older kind keeps its place).
    /**
     * A street lamp: no part of the game. In a dark section the app draws a pool of light around
     * its head and on the roof under it. Write it on the ground.
     */
    LAMP('i'),
    /**
     * A neon sign drifting in a slow loop ([Config.NEON_RANGE_X] along, [Config.NEON_RANGE_Y] up and
     * down): a one-way platform on its top. A run of t is one sign.
     */
    NEON('t'),
    /**
     * A pigeon: it struts on the roof, then on its own beat flaps (the tell), flutters up
     * [Config.PIGEON_RISE] and hangs there a while, then glides back down (see [Motion.pigeonLift]).
     * Hop it on the roof, run under it in the air, or seed it. Write it on the ground.
     */
    PIGEON('p'),
    /**
     * Chimney smoke: written on the cell over a chimney's top. On its beat it is quiet, then wisps
     * (harmless: the tell), then puffs a hot cloud of soot [Config.SMOKE_HEIGHT] high that hurts.
     */
    SMOKE('u'),
    /** World 7's boss: a giant bat. Swooping dives, twice a beat, and sonic rings (slide or hop them). */
    BAT('A'),
    // Ride markers (batch 31): invisible, like the section markers. Running past one puts the bird
    // in or on its vehicle until the next [RIDE_END] (see [RideSection] and [Game.ride]).
    /** A glider ride starts here: hold to rise, let go to sink. */
    RIDE_GLIDER('1'),
    /** A mine cart ride starts here: it rolls fast along the ground and rails and can only jump. */
    RIDE_CART('2'),
    /** A snowboard ride starts here: fast downhill; tap to jump, tap in the air to flip for coins. */
    RIDE_BOARD('3'),
    /** A bubble ride starts here: it floats up on its own; tap to dodge (a quick dash along the run). */
    RIDE_BUBBLE('4'),
    /** Ends the ride running: the vehicle lands (if it is in the air) and the bird steps off. */
    RIDE_END('0'),
    // Hidden feathers (batch 27): not entities at all. A level keeps them apart ([Level.feathers]),
    // so they never shift an entity's id (and every older fingerprint and ghost stamp stands).
    /** A tier 1 feather. Only a stage run looking for tier 1 ([Game.featherTier]) sees it. */
    FEATHER_1('5'),
    /** A tier 2 feather: a harder set, on other routes, shown once tier 1 is complete. */
    FEATHER_2('6'),
    /** A tier 3 feather: the hardest set, shown once tier 2 is complete. */
    FEATHER_3('7'),

    // World 8, the coral reef (appended, so every older kind keeps its place).
    /**
     * A water section starts here (marker, like a flood or darkness; it runs to the next
     * [SECTION_END]): from the sea floor up to [Config.WATER_SURFACE] is water, and in it the bird
     * swims (see [Game.swimming]): a press strokes him up, and he sinks slowly.
     */
    WATER('$'),
    /**
     * An air bubble, floating in the water: swim through it and it pops, lifting you
     * ([Config.AIR_BUBBLE_LIFT]). There is no air to run out of: it only helps. It comes back after
     * a respawn, like a seed pouch.
     */
    AIR_BUBBLE('@'),
    /** A jellyfish: it pulses up and drifts back down on its own beat (see [Motion.jellyLift]). Dodge it or seed it. */
    JELLYFISH('x'),
    /**
     * A pufferfish: it hangs in the water and, on its own beat, wobbles (the tell), then puffs up
     * into a big spiky ball for a while (see [Motion.pufferState]). Swim round it or seed it.
     */
    PUFFER('*'),
    /**
     * World 8's boss: a giant hermit crab, on foot in a tide pool. It raises a claw (the tell) and
     * snaps (a shot along the ground or at head height), blows slow bubbles at head height, and
     * knocks coral chunks loose that land ahead and lie on the ground.
     */
    CRAB('8'),

    // World 9, the Moon (appended, so every older kind keeps its place).
    /**
     * A fuel can: pick it up and a short jet burst lifts you ([Config.FUEL_JET_TICKS] at
     * [Config.FUEL_JET_VY] or faster), and the double jump is yours again. It only helps, and it is
     * back after a respawn, like a seed pouch.
     */
    FUEL('+'),
    /**
     * A meteor's landing spot, written on the ground. On its own beat (see [Motion.meteorState]) it
     * is quiet, then its shadow grows under it as it falls (harmless: the warning), then it hits
     * ([Config.METEOR_IMPACT_TICKS]), [Config.METEOR_HEIGHT] high. A row of them is a meteor shower.
     */
    METEOR('?'),
    /** A robot rover driving back and forth on the ground, pausing at each end: hop it or seed it. */
    ROVER('-'),
    /**
     * World 9's boss: a giant UFO, under the Moon's low gravity. Its tractor beam drags you back,
     * it drops probes that lie on the ground, and it fires a slow ray at head height; each is told
     * first (a ring of light, a glowing hatch, a glowing eye).
     */
    UFO('9'),

    // World 10, the Clockwork Tower (appended, so every older kind keeps its place).
    /**
     * A turning gear, written at its hub: [Config.GEAR_TEETH] teeth go round the hub at
     * [Config.GEAR_RADIUS] once every [Config.GEAR_PERIOD] ticks (clockwise: the top moves along the
     * run, the back rises), each a one-way platform that carries a bird on foot ([Motion.gearToothX]).
     */
    GEAR(':'),
    /**
     * A clock pendulum, written at its pivot: its bob swings [Config.PENDULUM_LENGTH] below it, a
     * one-way platform that carries a bird on foot ([Motion.pendulumBobX]). Its rod is drawn behind
     * the play: nothing of it hurts.
     */
    PENDULUM('\''),
    /**
     * A time-slow bell: seed it and it rings, and for [Config.BELL_SLOW_TICKS] every hazard,
     * platform and enemy runs at half speed ([Game.hazardTick]); the bird doesn't. It rings again
     * [Config.BELL_REARM_TICKS] after. It is never needed.
     */
    BELL('"'),
    /**
     * A cuckoo clock's door: on its beat it cracks open ([Config.CUCKOO_TELL_TICKS], the tell), then a
     * cuckoo pops out at head height for [Config.CUCKOO_OUT_TICKS] (slide under it) and goes back. A
     * seed while it is out stops it for the run; it is back after a respawn. Write it on the ground.
     */
    CUCKOO('<'),
    /** A wind-up beetle pacing back and forth along the ground, its key turning slower before it turns round: hop it or seed it. */
    BEETLE(','),
    /**
     * A steam piston in a floor (written on the ground) or a ceiling (written under it): on its beat
     * steam puffs out ([Config.PISTON_STEAM_TICKS], harmless: the warning), then it shoots out
     * [Config.PISTON_REACH] for [Config.PISTON_OUT_TICKS] and draws back.
     */
    PISTON('\\'),
    /**
     * A toy-soldier drummer on a ledge: on its drumbeat it fires a slow cork at head height (its
     * drum arm lifts first, [Config.DRUM_TELL_TICKS]). Slide, jump or seed it: a seed knocks it out.
     */
    DRUMMER('`'),
    /**
     * World 10's boss, the last: the Mecha Crow King, in three phases ([Motion.BossPattern.phases]),
     * a stagger and a checkpoint between them.
     */
    CROW_KING('/'),
    ;

    /** The feather tier (1..3) this kind is, or 0 when it is no feather. */
    val featherTier: Int
        get() = when (this) {
            FEATHER_1 -> 1
            FEATHER_2 -> 2
            FEATHER_3 -> 3
            else -> 0
        }

    val marker get() = this == FLOOD || this == CHASE || this == DARK || this == WATER || this == SECTION_END || ride != null || this == RIDE_END

    /** The ride this marker starts, or null. */
    val ride: RideKind?
        get() = when (this) {
            RIDE_GLIDER -> RideKind.GLIDER
            RIDE_CART -> RideKind.CART
            RIDE_BOARD -> RideKind.BOARD
            RIDE_BUBBLE -> RideKind.BUBBLE
            else -> null
        }
    val pickup get() = this == COIN || this == BIG_COIN || this == SEEDS || powerUp || this == AIR_BUBBLE || this == FUEL
    val powerUp get() = this == SHIELD || this == MAGNET || this == RAPID || this == HEART || this == MEGA || this == ROCKET
    /** The timed power-ups of batch 30 ([PowerUps]); Iron and the daily have no slots and no megas or rockets ([Game.powerUpsAllowed]). */
    val timed get() = this == MAGNET || this == MEGA || this == ROCKET
    val enemy get() = this == FLYER || this == HOVERER || this == DIVER || this == SQUIRREL || this == CANNON || this == SCORPION || this == FIRE_BAT ||
        this == PIGEON || this == JELLYFISH || this == PUFFER || this == ROVER || this == CUCKOO || this == BEETLE || this == DRUMMER
    /** Can a seed defeat it? */
    val defeatable get() = enemy && this != CANNON
    val platform get() = this == MOVER_H || this == MOVER_V || this == NEON || this == PENDULUM
    val boss get() = this == CROW || this == OWL || this == HAWK || this == VULTURE || this == PHOENIX || this == STORM_EAGLE || this == BAT || this == CRAB ||
        this == UFO || this == CROW_KING

    companion object {
        /** Kinds where a horizontal run of the letter makes one wide thing. */
        val merging = setOf(MOVER_H, MOVER_V, CRUSHER, NEON)

        private val byChar = entries.associateBy { it.ch }
        fun of(ch: Char) = byChar[ch]
    }
}

/**
 * A hidden feather (batch 27) of [tier] (1..3), in the cell whose bottom-left is [x], [y]. Picked
 * up like a coin ([box]), but only by a stage run looking for its tier ([Game.featherTier]).
 */
class Feather(val tier: Int, val x: Float, val y: Float) {
    val box get() = Box(
        x + (Config.TILE - Config.PICKUP_SIZE) / 2f, y + (Config.TILE - Config.PICKUP_SIZE) / 2f,
        Config.PICKUP_SIZE, Config.PICKUP_SIZE,
    )
    val col get() = Level.col(x)
    val row get() = Level.row(y)
    override fun toString() = "feather$tier($col,$row)"
}

/**
 * An entity in a built level. [x], [y] is the bottom-left of its (first) tile cell, [tiles] how
 * many tiles wide it is. [id] indexes per-game state (taken, crumbled, falling).
 */
class Entity(val id: Int, val kind: EntityKind, val x: Float, val y: Float, val tiles: Int = 1) {
    val width get() = tiles * Config.TILE

    val pickupBox get() = Box(
        x + (Config.TILE - Config.PICKUP_SIZE) / 2f, y + (Config.TILE - Config.PICKUP_SIZE) / 2f,
        Config.PICKUP_SIZE, Config.PICKUP_SIZE,
    )
}

/**
 * A level is a strip of tile columns, [Config.VIEW_ROWS] tall, plus its entities. It is built
 * from chunks laid end to end. A stage's chunks are fixed. Endless pulls chunks from a
 * [ChunkSource] as the player nears the end, so the level grows forever.
 *
 * A level never changes once built (broken blocks and taken coins are kept by the [Game]),
 * so copies of a game share one level. Growing is deterministic, so whichever copy asks
 * first builds the same columns.
 */
class Level(private val source: ChunkSource? = null) {
    private val columns = ArrayList<Array<Tile>>()
    private val _entities = ArrayList<Entity>()
    private val _chunkStarts = ArrayList<Pair<Float, String>>()
    private val _sections = ArrayList<Section>()
    private val _rides = ArrayList<RideSection>()
    private val _feathers = ArrayList<Feather>()

    val entities: List<Entity> get() = _entities

    /**
     * The hidden feathers (batch 27), every tier, in the order they were added. Kept apart from
     * [entities], so adding feathers never changes an entity's id.
     */
    val feathers: List<Feather> get() = _feathers

    /** The feathers of [tier], left to right (then bottom to top): a run's feather bits are in this order. */
    fun feathersOf(tier: Int): List<Feather> =
        _feathers.filter { it.tier == tier }.sortedWith(compareBy<Feather>({ it.x }, { it.y }))

    /** Hides a feather of [tier] in cell [col], [row] (a stage's feathers come from `feathers.txt`, see [Content]). */
    fun addFeather(tier: Int, col: Int, row: Int) {
        require(tier in 1..Feathers.TIERS) { "feather tier $tier" }
        _feathers += Feather(tier, col * Config.TILE, row * Config.TILE)
    }
    /** The flood, chase and dark sections, in order of where they start. */
    val sections: List<Section> get() = _sections
    /** The ride sections (batch 31), in order of where they start. */
    val rides: List<RideSection> get() = _rides

    /** The ride section [x] is in, or null. */
    fun rideAt(x: Float): RideSection? {
        for (i in 0 until _rides.size) if (x in _rides[i]) return _rides[i]
        return null
    }
    /** Some of this level is dark (the stage's darkness flag). */
    val dark get() = _sections.any { it.kind == SectionKind.DARK }

    /** Is [x] in a dark section? */
    fun darkAt(x: Float) = _sections.any { it.kind == SectionKind.DARK && x in it }

    /** Has this level any water (the coral reef's swim sections)? No allocation: the renderer asks every frame. */
    val wet: Boolean get() {
        for (i in _sections.indices) if (_sections[i].kind == SectionKind.WATER) return true
        return false
    }

    /** Is [x] in a water section (from the sea floor up to [Config.WATER_SURFACE])? No allocation: it runs every tick. */
    fun waterAt(x: Float): Boolean {
        for (i in _sections.indices) {
            val s = _sections[i]
            if (s.kind == SectionKind.WATER && x >= s.from && x < s.to) return true
        }
        return false
    }
    /**
     * Where the Moon's low gravity holds (batch 38), as spans of world x from..to: a stage with a
     * `gravity: low` line is low all over ([Content.levelFor]); a remix only over its Moon pieces.
     * Kept apart from the chunks (a chunk is the same on Earth and on the Moon), and only ever added
     * while the level is built, like its feathers.
     */
    private val lowFrom = ArrayList<Float>()
    private val lowTo = ArrayList<Float>()

    /** Low gravity holds from [from] to [to] (world x; the whole level by default). */
    fun addLowGravity(from: Float = Float.NEGATIVE_INFINITY, to: Float = Float.POSITIVE_INFINITY) {
        require(from < to) { "low gravity from $from to $to" }
        lowFrom += from
        lowTo += to
    }

    /** Has this level any low gravity (written into the fingerprint only then)? */
    val lowGravity: Boolean get() = lowFrom.isNotEmpty()

    /** Is gravity low at [x]? No allocation: it runs every tick. */
    fun lowGravityAt(x: Float): Boolean {
        for (i in lowFrom.indices) if (x >= lowFrom[i] && x < lowTo[i]) return true
        return false
    }

    /** The widest entity so far, in world units. Look-ups keyed on left edges extend back this far. */
    var widestEntity = Config.TILE
        private set
    /** Where each chunk starts (x) and its name, in order. */
    val chunkStarts: List<Pair<Float, String>> get() = _chunkStarts
    /** Width built so far, in tiles. */
    val widthTiles get() = columns.size
    val endless get() = source != null

    fun append(chunk: Chunk) {
        val startCol = columns.size
        _chunkStarts += startCol * Config.TILE to chunk.name
        for (c in 0 until chunk.width) columns += Array(Config.VIEW_ROWS) { r -> chunk.tile(c, r) }
        for (e in chunk.entities.sortedBy { it.col }) {
            if (e.kind.featherTier > 0) {
                addFeather(e.kind.featherTier, startCol + e.col, e.row)
                continue
            }
            val x = (startCol + e.col) * Config.TILE
            _entities += Entity(_entities.size, e.kind, x, e.row * Config.TILE, e.tiles)
            widestEntity = maxOf(widestEntity, e.tiles * Config.TILE)
            when (e.kind) {
                EntityKind.FLOOD -> _sections += Section(SectionKind.FLOOD, x)
                EntityKind.CHASE -> _sections += Section(SectionKind.CHASE, x)
                EntityKind.DARK -> _sections += Section(SectionKind.DARK, x)
                EntityKind.WATER -> _sections += Section(SectionKind.WATER, x)
                // Closes every open section (one still open runs to the end of the level).
                EntityKind.SECTION_END -> for (i in _sections.indices) {
                    val s = _sections[i]
                    if (s.to == Float.POSITIVE_INFINITY && s.from < x) _sections[i] = Section(s.kind, s.from, x)
                }
                // Closes the open ride (one still open runs to the end of the level).
                EntityKind.RIDE_END -> for (i in _rides.indices) {
                    val r = _rides[i]
                    if (r.to == Float.POSITIVE_INFINITY && r.from < x) _rides[i] = RideSection(r.kind, r.from, x)
                }
                else -> e.kind.ride?.let { _rides += RideSection(it, x) }
            }
        }
    }

    /** Makes sure the level is built at least to world x [x]. */
    fun buildTo(x: Float) {
        val src = source ?: return
        while (columns.size * Config.TILE < x) append(src.next())
    }

    /**
     * The tile at column [col], row [row]. Left of the level is solid floor (rows 0-1), so a
     * run can't start over a pit. Past the end of a stage and above or below the level is empty.
     */
    fun tile(col: Int, row: Int): Tile {
        if (row < 0 || row >= Config.VIEW_ROWS) return Tile.EMPTY
        if (col < 0) return if (row < 2) Tile.SOLID else Tile.EMPTY
        if (col >= columns.size) {
            if (source == null) return Tile.EMPTY
            buildTo((col + 1) * Config.TILE)
        }
        return columns[col][row]
    }

    /**
     * Entities whose x is in [from, to), in order, into [into] (cleared first), so a caller that
     * runs every frame or tick can reuse one list and allocate nothing. Returns [into].
     */
    fun entitiesIn(from: Float, to: Float, into: ArrayList<Entity>): ArrayList<Entity> {
        into.clear()
        for (i in indexAt(from) until indexAt(to)) into += _entities[i]
        return into
    }

    /** Entities whose x is in [from, to), in a new list (for tests and one-off reads; per-tick code reuses one). */
    fun entitiesIn(from: Float, to: Float): List<Entity> = entitiesIn(from, to, ArrayList())

    /** The index in [entities] of the first entity whose x is at least [from] (for walking them without a list). */
    fun indexAt(from: Float): Int {
        var lo = 0
        var hi = _entities.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (_entities[mid].x < from) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** Where a player starting at tile [col] stands: on the highest solid or one-way tile there. */
    fun standingY(col: Int): Float {
        for (r in Config.VIEW_ROWS - 1 downTo 0) {
            val t = tile(col, r)
            if (t.solid || t == Tile.ONEWAY) return (r + 1) * Config.TILE
        }
        return 2 * Config.TILE
    }

    companion object {
        fun col(x: Float) = floor(x / Config.TILE).toInt()

        /**
         * The last column a box with its right edge at [edge] is in: one that only touches the next column isn't in it.
         * Up to [FAR_X] the sum is as it always was, so ghosts and digests don't change. Past it (#198) taking 0.01 off
         * changes nothing, as a Float moves in steps of 1/32 or more there: a little over one step comes off instead.
         */
        fun lastCol(edge: Float) = col(if (edge > FAR_X) edge - edge * FAR_STEP else edge - 0.01f)

        /** 2^18 pixels: about 31 minutes into a Zen run, 18 into an Endless one. */
        private const val FAR_X = 262144f

        /** A little over the largest step between neighbouring Floats, as a part of their size (2^-23). */
        private const val FAR_STEP = 1.2e-7f

        fun row(y: Float) = floor(y / Config.TILE).toInt()

        /** A fixed level from chunks in order. */
        fun of(chunks: List<Chunk>) = Level().also { l -> chunks.forEach(l::append) }

        /** A fixed level from rows of level text, top row first (for tests). Short rows are padded with empty space. */
        fun fromRows(vararg rows: String): Level {
            val width = rows.maxOf { it.length }
            return of(listOf(Chunk.parse("test", 0, emptySet(), rows.map { it.padEnd(width, '.') })))
        }
    }
}

/** [WATER] (World 8, appended): a swim section, see [EntityKind.WATER]. */
enum class SectionKind { FLOOD, CHASE, DARK, WATER }

/**
 * The four rides (batch 31). Each has its own physics and controls while the bird is in or on it
 * (see [Game.ride]); [speed] multiplies the run speed.
 */
enum class RideKind(val speed: Float) {
    /** Hold to rise, let go to sink. No jump, slide or throw. */
    GLIDER(Config.GLIDER_SPEED),
    /** Rolls fast along ground and rails; a press jumps (always the same height). Nothing else. */
    CART(Config.CART_SPEED),
    /** Fast downhill: a press jumps (hold for higher); a press in the air flips, and landed flips pay coins. */
    BOARD(Config.BOARD_SPEED),
    /** Floats up on its own, slower along the run; a press dodges (a quick dash forward). */
    BUBBLE(Config.BUBBLE_SPEED),
    ;

    /** Does it fly (no gravity of its own)? It glides down to land when its ride ends. */
    val flies get() = this == GLIDER || this == BUBBLE
}

/** A ride from its marker ([from], world x) to the next [EntityKind.RIDE_END] ([to]; infinity when none follows). */
data class RideSection(val kind: RideKind, val from: Float, val to: Float = Float.POSITIVE_INFINITY) {
    operator fun contains(x: Float) = x >= from && x < to
}

/**
 * A stretch of level with a gimmick, from its marker ([from], world x) to the next
 * [EntityKind.SECTION_END] ([to]; infinity when none follows). A flood or chase starts when you
 * run past [from] (or respawn inside it) and stops at [to]; darkness is just where it is.
 */
data class Section(val kind: SectionKind, val from: Float, val to: Float = Float.POSITIVE_INFINITY) {
    operator fun contains(x: Float) = x >= from && x < to
}

/** Supplies the next chunk of an endless level. */
fun interface ChunkSource {
    fun next(): Chunk
}

/**
 * A piece of level, written as text rows (top first; the last row is row 0). Rows shorter
 * than [Config.VIEW_ROWS] tall are padded with empty space on top.
 */
class Chunk(
    val name: String,
    val difficulty: Int,
    val tags: Set<String>,
    val width: Int,
    private val cells: Array<Array<Tile>>,
    val entities: List<Placed>,
) {
    class Placed(val kind: EntityKind, val col: Int, val row: Int, val tiles: Int = 1)

    fun tile(col: Int, row: Int): Tile = cells[col][row]

    /** This chunk, named [name], with [extra] placed in it too (power-up slots, see [Content]). */
    fun with(name: String, extra: Placed) = Chunk(name, difficulty, tags, width, cells, entities + extra)

    companion object {
        fun parse(name: String, difficulty: Int, tags: Set<String>, rows: List<String>): Chunk {
            require(rows.isNotEmpty()) { "chunk $name has no rows" }
            require(rows.size <= Config.VIEW_ROWS) { "chunk $name is ${rows.size} rows; the most is ${Config.VIEW_ROWS}" }
            val width = rows[0].length
            require(width > 0 && rows.all { it.length == width }) { "chunk $name: every row must be $width wide" }
            val cells = Array(width) { Array(Config.VIEW_ROWS) { Tile.EMPTY } }
            val placed = ArrayList<Placed>()
            rows.forEachIndexed { i, line ->
                val row = rows.size - 1 - i
                line.forEachIndexed { col, ch ->
                    val tile = Tile.of(ch)
                    val kind = EntityKind.of(ch)
                    when {
                        tile != null -> cells[col][row] = tile
                        kind != null -> {
                            // A run of a merging kind (M, U, T, t) is one wide entity.
                            val prev = placed.lastOrNull()
                            if (kind in EntityKind.merging && prev != null && prev.kind == kind &&
                                prev.row == row && prev.col + prev.tiles == col
                            ) {
                                placed[placed.size - 1] = Placed(kind, prev.col, row, prev.tiles + 1)
                            } else {
                                placed += Placed(kind, col, row)
                            }
                        }
                        else -> throw IllegalArgumentException("chunk $name: unknown '$ch' at row ${i + 1}, column ${col + 1}")
                    }
                }
            }
            return Chunk(name, difficulty, tags, width, cells, placed)
        }
    }
}
