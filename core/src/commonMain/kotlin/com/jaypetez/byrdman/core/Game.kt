package com.jaypetez.byrdman.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The whole game, with no clock and no screen: call [step] once per tick with that tick's
 * [Input]. The same start and the same inputs always give the same game, so a run can be
 * recorded ([Replay]), cloned for look-ahead ([copy]), or played by a test.
 *
 * Controls: tap or hold to jump (hold = higher), press again in the air to double jump,
 * slide (swipe down; in the air it is a fast-fall), throw a seed (swipe right).
 *
 * Two modes. A **stage** is a fixed level with checkpoints and a finish flag. Losing all
 * hearts or falling respawns you at the last checkpoint, and finishing gives a
 * [StageResult]. **Endless** is a level that never ends and speeds up. Dying ends the run,
 * and a tap starts the next. The **daily** ([Daily]) is a stage built from a seed that speeds
 * up and scores like Endless. A **remix** ([Remix]) is a stage stitched from a seed's pieces.
 *
 * Stage gimmicks come from the level: wind and ice tiles change [Player.drift], and sections
 * ([Level.sections]) start a rising flood ([floodTop]) or a chasing wall ([chaseX]) when you
 * run past their marker; darkness is only drawn. Desert quicksand slows you, lowers your jump and
 * sinks you ([Player.sink]); tumbleweeds roll at you once you come near ([rollStart]). Volcano lava
 * burns you up like a fall; its fire spouts and fire bats move on the run's clock ([Motion]), so
 * they add no state, and the phoenix's fireballs are enemy shots. In the sky castle a bouncy cloud
 * throws you back up as you land on it, ramparts are solid stone, lightning strikes on the run's
 * clock ([Motion.lightningState]), and the storm eagle's lightning strikes are enemy shots that
 * stay where they were marked ([EnemyShot.strike]), so none of it adds state either.
 * they add no state, and the phoenix's fireballs are enemy shots. The night city's neon signs,
 * pigeons and chimney smoke move on the run's clock too (no state), its chimneys are solid tiles,
 * its street lamps only light the dark, and the giant bat's sonic rings are enemy shots.
 *
 * Timed power-ups ([PowerUps], batch 30): the coin magnet ([magnetTicks]), mega ([megaTicks]: big,
 * unhurtable, smashing breakable walls and enemies) and the rocket burst ([rocketTicks]: flying on
 * ahead, unhurtable, never running out over a pit). Their option is kept like [assist].
 *
 * Two variants, set when the game is made and kept by [copy], [fingerprint] and [Replay]:
 * - **Iron** ([iron], stages only): one heart, no heart or shield pickups, no extra hearts from [Assist] (they are dropped, so only a slowed game is assisted),
 *   and a death ends the run ([Phase.GAME_OVER]; a tap restarts the stage from the start, no
 *   checkpoints). A clear's [StageResult.iron] is set.
 * - **Zen** ([zen], Endless only): hits do no damage, there is no score, the speed stays at the
 *   start speed, and a fall (or being pinned) puts you back on the ground just behind where you
 *   fell. The run never ends.
 */
class Game private constructor(
    val mode: Mode,
    val seed: Long,
    /** The stage's id, or "endless". */
    val stageId: String,
    private val content: Content?,
    level: Level,
    /** Run speed in a stage (Endless ramps up instead). Tests can raise it. */
    private val stageSpeed: Float = Config.RUN_SPEED,
    assist: Assist = Assist.NONE,
    /** An Iron stage: one heart, and a death ends the run. */
    val iron: Boolean = false,
    /** Zen: Endless with no damage, no score and no game over. */
    val zen: Boolean = false,
    /**
     * A practice run (stages only, see [Practice]): it plays exactly like the stage, but the app
     * records nothing from it, and its [result] says so ([StageResult.practice]).
     */
    val practice: Boolean = false,
    /** A remix ([Mode.REMIX]): the course it was built from (see [Remix]); null in every other mode. */
    val course: Remix.Course? = null,
    powerUps: PowerUps = PowerUps.NONE,
    /**
     * The hidden feather tier this run looks for (batch 27, see [Feathers]): 1 to 3, or 0 for
     * none. Stages only, never Iron or practice. Feathers of other tiers are not there at all.
     */
    val featherTier: Int = 0,
    /** That tier's feathers already found (bits, [feathers] order): drawn faint, and picking one up again does nothing. */
    val feathersHad: Int = 0,
    bird: Bird = Bird.STANDARD,
    /**
     * Played on from a [ResumePoint] after the app's process was killed (#246): it counts its coins
     * and stars, but its clock was broken, so its [result] earns no time star and no Iron badge
     * ([StageResult.resumed]). Plain stage runs only.
     */
    val resumed: Boolean = false,
) {
    init {
        require(featherTier in 0..Feathers.TIERS) { "feather tier $featherTier" }
        require(featherTier == 0 || (mode == Mode.STAGE && !iron && !practice)) { "Feathers are for plain stage runs only" }
        require(featherTier > 0 || feathersHad == 0) { "feathers had without a tier" }
        require(!iron || mode == Mode.STAGE) { "Iron is for stages only" }
        require(!zen || mode == Mode.ENDLESS) { "Zen is Endless only" }
        require(!practice || mode == Mode.STAGE) { "Practice is for stages only" }
        require((course != null) == (mode == Mode.REMIX)) { "A remix, and only a remix, has a course" }
        require(!bonus || (!iron && !practice && featherTier == 0)) { "A bonus stage has no Iron, practice or feathers" }
        require(!credits || (!iron && !practice && featherTier == 0)) { "The credits flight has no Iron, practice or feathers" }
        require(!resumed || (mode == Mode.STAGE && !iron && !practice && !bonus && !credits)) { "Only a plain stage run is resumed" }
    }

    /**
     * A secret bonus stage (batch 28, see [Bonus]): a stage run of "1-B" and the like. It has no
     * power-ups, Iron, practice or feathers. Worked out from [stageId], so [copy], [fingerprint]
     * and [Replay] carry it with no field of its own.
     */
    val bonus: Boolean get() = mode == Mode.STAGE && Bonus.isBonus(stageId)

    /**
     * The credits flight (batch 40, see [Credits]): no power-ups, Iron, practice or feathers. Worked
     * out from [stageId], like [bonus], so it needs no field of its own.
     */
    val credits: Boolean get() = mode == Mode.STAGE && Credits.isCredits(stageId)

    /**
     * Can this run have the batch 30 power-ups? Not in Iron (one heart, one life, no help), the
     * daily (a ranked run, the same for everyone), a remix (its bests compared per length) or a
     * bonus stage (its coin best the same for everyone, batch 28): no power-up slots, no upgrades,
     * and a mega or rocket is left where it is. A placed magnet works as always.
     */
    val powerUpsAllowed: Boolean get() = !iron && mode != Mode.DAILY && mode != Mode.REMIX && !bonus && !credits

    /**
     * The power-ups this run has ([PowerUps]): none where they aren't allowed, and in Endless (the
     * ranked board) always at standard strength, so shop upgrades never change an Endless score.
     */
    val powerUps: PowerUps = when {
        !powerUpsAllowed -> PowerUps.NONE
        mode == Mode.ENDLESS && !zen -> powerUps.standard()
        else -> powerUps
    }

    /**
     * Can this run play a bird with an ability (batch 32)? Only stages (practice too) and Zen.
     * Ranked runs use the standard bird (the owner's decision on #47): Endless (the leaderboard's
     * best), the daily, Iron, and remixes (their bests are compared per length). So do bonus
     * stages (batch 28): their coin best means the same for everyone, and every coin is proven
     * reachable for the standard bird. So does the credits flight (batch 40): its glider is everyone's.
     */
    val birdAllowed: Boolean get() = !iron && !bonus && !credits && (mode == Mode.STAGE || (mode == Mode.ENDLESS && zen))

    /** The bird playing ([Bird]): the one asked for where [birdAllowed], else always [Bird.STANDARD]. */
    val bird: Bird = if (birdAllowed) bird else Bird.STANDARD

    /** The help this run has. It can only grow during a run (the game slowed mid-stage). */
    // Iron is always one heart: extra hearts are no help there, so they are dropped (only a slowed game counts as assisted).
    var assist: Assist = if (iron) assist.copy(extraHearts = 0) else assist
        private set

    /** Hearts when full: the usual three plus any extra from [assist] and the [bird]; always one in Iron. */
    val maxHearts get() = if (iron) 1 else Config.MAX_HEARTS + assist.extraHearts + bird.extraHearts

    /**
     * The best score this game can save: an assisted run keeps the old record (it is no record itself),
     * Zen has no score, and a run whose record was voided ([voidRecord]) keeps the 0 it was left at.
     */
    val recordScore get() = if (assist.any || zen || recordVoid) best else max(best, score)

    /** The app is running the game slower than full speed: the run counts as assisted. */
    fun markSlowed() {
        if (!assist.slowed) assist = assist.copy(slowed = true)
    }

    var level: Level = level
        private set

    var phase = Phase.READY
        private set
    /** Ticks since this run started (not counting READY). */
    var tick = 0
        private set
    /** Calls to [step] since the game was made. */
    var steps = 0L
        private set
    /** Endless: which run this is (0 first); each run gets its own level. */
    var runIndex = 0
        private set
    /** Ticks spent in the current RESPAWNING or GAME_OVER phase. */
    var phaseTicks = 0
        private set
    /**
     * The furthest x the player has reached in this run (a respawn doesn't take it back). A run
     * played on after the app's process was killed (#246) starts from the furthest x it had reached
     * before ([ResumePoint.reached]), so the stats count only ground it hadn't run yet (#283). Not
     * play state: nothing in the sim reads it, so it is not in the [fingerprint].
     */
    var reachedX = 0f
        private set
    /** Ticks in a row the player has been pinned against a wall. */
    var stuckTicks = 0
        private set

    val player = Player()
    var speed = Config.RUN_SPEED
        private set
    var hearts = maxHearts
        private set
    /**
     * The obstacles and enemies near the player this tick: one list, refilled every tick by
     * [step], so a tick allocates no list. Not game state (a copy gets its own, empty). Its room
     * (like the per-step lists' below) is made with the game, not on the first busy tick (#61).
     */
    private val nearbyScratch = ArrayList<Entity>(LIST_ROOM * 4)

    /** Zen: hazards touched (each would have cost a heart anywhere else). */
    var zenHits = 0
        private set
    /** Zen: the last spot on firm ground with room ahead, where a fall puts you back. */
    var safeX = 0f
        private set
    var safeY = 0f
        private set
    var invincibleTicks = 0
        private set
    var seeds = Config.START_SEEDS
        private set
    var seedCooldown = 0
        private set
    var coinsCollected = 0
        private set
    var bigCoinsCollected = 0
        private set
    var heartsLost = 0
        private set
    var deaths = 0
        private set
    var score = 0
        private set
    var best = 0

    /** The [runIndex] whose record [voidRecord] voided, or -1. */
    private var voidRunIndex = -1

    /**
     * This run can set no record any more: progress was reset with it on screen (#290, see [voidRecord]).
     * Tied to the run, not the game: an Endless game over restarts in place ([runIndex]++), and the
     * next run can set a best again (the app's `Goals.isVoid` voids only that run for stats, too).
     */
    val recordVoid get() = voidRunIndex == runIndex

    /**
     * Progress was reset with this run on screen (a paused or finished Endless run, #290): its best
     * goes back to 0 and this run can never raise it, so quitting, restarting, dying or leaving the app
     * writes nothing back. The same rule as the run voided for stats and missions (#282).
     */
    fun voidRecord() {
        voidRunIndex = runIndex
        best = 0
    }
    var deathCause: DeathCause? = null
        private set
    /** Set when a stage is finished. */
    var result: StageResult? = null
        private set
    /** Whether jump was held on the last step (presses are edges against this). */
    var lastHeld = false
        private set
    var checkpointX = 0f
        private set
    var checkpointY = 0f
        private set

    /** The feathers of [featherTier] in this level, left to right (none without a tier): bit i of [feathersTaken] is the i-th. */
    val feathers: List<Feather> = if (featherTier > 0) level.feathersOf(featherTier) else emptyList()

    /** The feathers found this run (bits, [feathers] order), not counting [feathersHad]. A death keeps them, like coins. */
    var feathersTaken = 0
        private set

    /** Is the [i]-th feather found, in this run or before it? */
    fun featherFound(i: Int) = (feathersTaken or feathersHad) and (1 shl i) != 0

    /** Big coins in this stage (0 in Endless). */
    val totalBigCoins: Int = if (mode != Mode.ENDLESS) level.entities.count { it.kind == EntityKind.BIG_COIN } else 0

    /** Ticks of speed boost left. */
    var boostTicks = 0
        private set
    var shield = false
        private set
    var magnetTicks = 0
        private set
    var rapidTicks = 0
        private set
    /** Ticks of mega left: unhurtable, smashing breakable walls and enemies (see [PowerUps]). */
    var megaTicks = 0
        private set
    /** Ticks of rocket burst left: flying on ahead, unhurtable; it never runs out over a pit. */
    var rocketTicks = 0
        private set
    var enemiesDefeated = 0
        private set

    /**
     * The quick dasher's dash (batch 32): ticks of it left, and ticks before another may start. A
     * dash starts with a slide on the ground, lasts [Config.DASH_TICKS] at most, ends when he
     * leaves the ground or stands up, and the next waits [Config.DASH_COOLDOWN] after it: holding
     * slide can't keep one going. Always 0 for every other bird.
     */
    var dashLeft = 0
        private set
    var dashWait = 0
        private set

    /**
     * The high jumper is rising on its own jump or double jump (batch 32), so the lighter gravity
     * applies; a spring, a cloud, an updraft or a hurt bounce is no jump of its own. Only ever set
     * for the high jumper.
     */
    var ownJump = false
        private set

    /** The boss being fought (its entity id), or -1. */
    var bossId = -1
        private set
    /** The tick its fight began. */
    var bossStart = 0
        private set
    var bossHp = 0
        private set
    /** The tick it was last hit (it flashes, and shrugs off seeds, for [Config.BOSS_HURT_TICKS]). */
    var bossHitTick = Int.MIN_VALUE / 2
        private set
    var bossesDefeated = 0
        private set
    /** Gates ([Tile.GATE]) are open: every boss in the level is defeated. */
    var gateOpen = false
        private set

    /** A rising flood running: the tick it started (the water at y = 0 then), or -1 when none is. */
    var floodTick = -1
        private set
    /** The running flood's span (x), from its marker to its end. Only meaningful while [floodTick] >= 0. */
    var floodFrom = 0f
        private set
    var floodTo = 0f
        private set
    /** The top of the flood's water now, or -infinity when no flood is running. */
    val floodTop: Float get() = if (floodTick < 0) Float.NEGATIVE_INFINITY else (tick - floodTick) * floodRise

    /** How fast a flood rises: for the tough bird, in step with its slower pace (so a flood is as long a race for it); exactly [Config.FLOOD_RISE] otherwise. */
    private val floodRise: Float get() = if (bird == Bird.TOUGH) Config.FLOOD_RISE * Config.TOUGH_PACE else Config.FLOOD_RISE

    /** A chasing wall is running ([chaseX] is its front, [chaseTo] where the chase ends). */
    var chasing = false
        private set
    var chaseX = 0f
        private set
    var chaseTo = 0f
        private set

    /**
     * The ride the bird is on (batch 31), or null. Set when he runs past a ride marker (or comes
     * back inside a ride section) and cleared when he lands past its end ([rideTo]). While riding,
     * the ride's own physics and controls replace the run's: no slide and no throw, and power-ups
     * that change how you move (batch 30's rocket and mega, see [ridesIgnore]) don't work until he is off.
     */
    var ride: RideKind? = null
        private set
    var rideFrom = 0f
        private set
    var rideTo = 0f
        private set
    /** Past the ride's end: the controls stop, and it comes down to land (then he steps off). */
    var rideLanding = false
        private set
    /** Snowboard: ticks into the flip in progress (0: not flipping), and flips finished this jump. */
    var flipTicks = 0
        private set
    var airFlips = 0
        private set
    /** Snowboard: flips landed this run (each paid [Config.FLIP_COINS] coins). */
    var flips = 0
        private set
    /**
     * Snowboard: the ride sections (by their start, [rideFrom]) whose flips have paid this run.
     * A section pays all its landed flips on the ride that first pays, and never again in the run:
     * after a respawn (or a [Game] back at a practice flag, which restores this with the coins)
     * a ride on the same section pays nothing, so dying and re-riding can't farm coins.
     */
    private val paidRides = SortedFloats()
    /** Snowboard: whether this ride's landed flips pay (false once a section that already paid is ridden again). */
    private var flipsPay = true
    /**
     * Swimming (batch 37, the coral reef): in a water section ([Level.waterAt]) with his middle
     * under [Config.WATER_SURFACE], and not riding. A press is a stroke up ([Config.SWIM_STROKE]),
     * a swipe down dives, and he sinks slowly; no jump or double jump. Worked out at the start of
     * each tick from where he is; kept (by [copy], and in the fingerprint only while set) so the
     * splash into the water is an event exactly once. Always false on a level without water.
     */
    var swimming = false
        private set

    /**
     * Ticks of a fuel can's jet burst left (batch 38, the Moon): he climbs at least
     * [Config.FUEL_JET_VY] a tick while it lasts. Kept by [copy], and in the fingerprint only while
     * it runs, so every run without fuel keeps its stamp. Always 0 on a level without fuel.
     */
    var jetTicks = 0
        private set

    /**
     * Under the Moon's low gravity this tick ([Level.lowGravityAt] at his middle, on foot): worked
     * out at the start of each tick from where he is, so it is no state of its own (it is in the
     * fingerprint as the level's " moon"). A ride keeps its own physics, on the Moon too.
     */
    var moon = false
        private set

    /**
     * The Clockwork Tower's bells (batch 39): ticks of a rung bell's slow left. While they last the
     * hazard clock ([hazardTick]) runs at half speed. Kept by [copy], and in the fingerprint only
     * while it (or [clockLag]) is not 0, so every run without a bell keeps its stamp.
     */
    var slowTicks = 0
        private set

    /**
     * How far the hazard clock has fallen behind the run's clock ([tick]): a tick for every two of a
     * bell's slow. It is 0 on every run that never rang a bell, so everything there moves exactly as
     * it always did; once a bell has rung it stays where the slow left it.
     */
    var clockLag = 0
        private set

    /**
     * The clock every hazard, moving platform, enemy and boss beat runs on ([Motion] is asked at
     * it): the run's [tick], less [clockLag]. While a bell's slow lasts it moves on every other tick.
     */
    val hazardTick: Int get() = tick - clockLag

    /** The hazard clock moved on this tick (it doesn't on every other tick of a bell's slow): beats fire only then. */
    private var hazardStep = true

    /** The hazard clock a tick ago (moving platforms carry the bird by what they moved since). */
    private var hazardPrev = 0

    /** Bells rung (entity id, or the Crow King's id for his phase-3 bell) and the tick each was rung, until each rings again. */
    private val bellRung = IntIntMap()

    /**
     * The phase of the boss fight going on (batch 39, a fight in phases: the Mecha Crow King): 0 to
     * its last. Always 0 for every other boss.
     */
    var bossPhase = 0
        private set

    /**
     * The furthest phase the Crow King's fight has reached in this run (the checkpoint between his
     * phases): after a death he wakes again in it, its hearts full. Always 0 for every other boss.
     */
    var phaseReached = 0
        private set

    /** The fight tick his stagger began, going into [bossPhase] (see [Motion.staggerEnd]), or -1. */
    var bossStaggerAt = -1
        private set

    /** Bubble: dash ticks left, and the wait before the next dodge. */
    var dashTicks = 0
        private set
    var dashCooldown = 0
        private set

    private var startX = 0f
    /**
     * The broken blocks' tiles, by [key]: a set of plain ints, so [tileAt] boxes no key (#61). Sized to
     * the level's tiles (a level built as he runs: [ENDLESS_COLUMNS] of them), so a break never grows it.
     */
    private val broken = Bits(maxOf(level.widthTiles, if (level.endless) ENDLESS_COLUMNS else 0) * Config.VIEW_ROWS)
    /**
     * [crumble]'s queue of tiles to look at, kept from one crumble to the next: room for the most a
     * crumble can queue (each tile it breaks queues up to four, after the first), so it never grows.
     */
    private var crumbleTodo = IntArray(4 * MAX_CRUMBLE + 1)
    /** Crumbling tiles: key -> the tick they were first stood on. */
    private val crumbleStart = IntIntMap()
    /** Rocks that have started falling, by entity id. */
    private val rocks = IntObjMap<Rock>()
    /** Enemies defeated with seeds, by entity id. */
    private val defeated = Bits(bitsFor(level))
    /** Divers that have started their swoop: entity id -> tick. */
    private val diveStart = IntIntMap()
    /** Tumbleweeds that have started rolling: entity id -> tick. */
    private val rollStart = IntIntMap()
    private val _enemyShots = ArrayList<EnemyShot>(LIST_ROOM)
    val enemyShots: List<EnemyShot> get() = _enemyShots
    private val taken = Bits(bitsFor(level))
    private val _seedsInFlight = ArrayList<Seed>(LIST_ROOM)
    private val _events = ArrayList<GameEvent>(LIST_ROOM)
    private val _spots = ArrayList<Spot>(LIST_ROOM)
    /**
     * Every [Spot] made so far, reused step after step: the first [_spots]`.size` are this step's (#61).
     * A few are made with the game, so a run's first pickups make none either.
     */
    private val spotPool = ArrayList<Spot>(LIST_ROOM).apply { repeat(SPOTS_MADE) { add(Spot(GameEvent.COIN, 0f, 0f)) } }
    /** Where the last step's breaks, defeats and pickups happened (for effects): good until the next step. */
    val spots: List<Spot> get() = _spots

    /**
     * Boxes the step fills in place of making new ones (#61: a step allocates nothing). Each has one
     * job, so one never overwrites another still being read: an enemy's box being tested, an enemy's
     * box for its defeat's spot, a boss's box.
     */
    private val enemyScratch = MutableBox()
    private val defeatScratch = MutableBox()
    private val bossScratch = MutableBox()
    private val seedScratch = MutableBox()
    private val reachScratch = MutableBox()

    val seedsInFlight: List<Seed> get() = _seedsInFlight
    /** What happened during the last [step]. */
    val events: List<GameEvent> get() = _events
    val distance get() = player.x - startX

    companion object {
        private const val EPS = 0.01f
        private const val MAX_CRUMBLE = 64
        /** No crumbling tile has this start (ticks are never negative). */
        private const val NOT_CRUMBLING = Int.MIN_VALUE
        /** Zen: tiles of firm ground ahead a respawn spot needs. */
        private const val SAFE_AHEAD = 3
        /** How far either side of the player to look for obstacles (covers platform and mace reach). */
        private const val NEAR = 10 * Config.TILE
        /** A rocket coming down this close under the ground top steps up onto it exactly (see [rocketVy]). */
        private const val ROCKET_SNAP = 0.5f

        /** A meteor hitting the ground this near (either way) is heard. */
        private const val METEOR_HEARD = 14 * Config.TILE

        /** Room made up front in the per-step lists ([nearbyScratch] has four times this). */
        private const val LIST_ROOM = 16
        /** Spots made with a game, for [spotPool]. */
        private const val SPOTS_MADE = 8

        /** A player as made: [placePlayer] copies it. Never handed out or changed. */
        private val FRESH_PLAYER = Player()

        /** Bits made up front for an endless level's taken and defeated sets: it is built as he runs, so its size isn't known. */
        private const val ENDLESS_BITS = 8192

        /** Columns of broken-tile room made up front for a level built as he runs (its width isn't known). */
        private const val ENDLESS_COLUMNS = 4096

        /** How far a pickup's box sits in from its cell's edges ([Entity.pickupBox], [Feather.box]). */
        private val PICKUP_INSET = (Config.TILE - Config.PICKUP_SIZE) / 2f

        /** The fastest any drift (wind, ice, a current, a belt) can build a tick: worked out once, not as a vararg array a tick (#61). */
        private val MAX_DRIFT_ACCEL = maxOf(maxOf(maxOf(Config.WIND_ACCEL, Config.ICE_ACCEL), Config.CURRENT_ACCEL), Config.CONVEYOR_ACCEL)

        /** Endless for [seed]; with [powerUps] on, its power-up pieces (always at standard strength: see [Game.powerUps]). */
        fun endless(seed: Long, content: Content = Content.default, assist: Assist = Assist.NONE, powerUps: PowerUps = PowerUps.NONE) =
            Game(Mode.ENDLESS, seed, "endless", content, content.endlessLevel(seed, powerUps.on), assist = assist, powerUps = powerUps).also { it.startRun() }

        /** Zen: an Endless level for [seed] with no damage, no score and no game over (power-ups at their upgraded strength). */
        fun zen(seed: Long, content: Content = Content.default, assist: Assist = Assist.NONE, powerUps: PowerUps = PowerUps.NONE, bird: Bird = Bird.STANDARD) =
            Game(Mode.ENDLESS, seed, "endless", content, content.endlessLevel(seed, powerUps.on, ramp = false), assist = assist, zen = true, powerUps = powerUps, bird = bird)
                .also { it.startRun() }

        /** The daily challenge for [seed] ([Daily.seed] of a date): see [Daily] for its rules. */
        fun daily(seed: Long, content: Content = Content.default, assist: Assist = Assist.NONE) =
            Game(Mode.DAILY, seed, Daily.STAGE_ID, content, content.dailyLevel(seed), assist = assist).also { it.startRun() }

        /** A remix of [course] (see [Remix]): plays like a stage, on pieces stitched from its seed. */
        fun remix(course: Remix.Course, content: Content = Content.default, assist: Assist = Assist.NONE) =
            Game(Mode.REMIX, course.seed, Remix.STAGE_ID, content, content.remixLevel(course), assist = assist, course = course).also { it.startRun() }

        /**
         * Stage [id]; with [iron], its one-heart Iron version (never with power-ups); with [powerUps]
         * on, its power-up slots. A plain run may look for a feather tier ([featherTier], having
         * found [feathersHad] of it already).
         */
        fun stage(
            id: String,
            content: Content = Content.default,
            assist: Assist = Assist.NONE,
            iron: Boolean = false,
            powerUps: PowerUps = PowerUps.NONE,
            featherTier: Int = 0,
            feathersHad: Int = 0,
            bird: Bird = Bird.STANDARD,
        ) =
            Game(
                Mode.STAGE, 0, id, content, content.levelFor(content.stage(id), powerUps.on && !iron), assist = assist, iron = iron,
                powerUps = powerUps, featherTier = featherTier, feathersHad = feathersHad, bird = bird,
            ).also { it.startRun() }

        /**
         * A practice run of stage [id] (its Iron version with [iron]), waiting at start point
         * [start]: 0 is the stage's start, 1 its first checkpoint, and so on (see [startPoints]).
         * It has the power-ups the stage has ([powerUps]; none in Iron).
         */
        fun practice(
            id: String,
            start: Int = 0,
            content: Content = Content.default,
            assist: Assist = Assist.NONE,
            iron: Boolean = false,
            powerUps: PowerUps = PowerUps.NONE,
            bird: Bird = Bird.STANDARD,
        ) =
            Game(
                Mode.STAGE, 0, id, content, content.levelFor(content.stage(id), powerUps.on && !iron), assist = assist, iron = iron, practice = true,
                powerUps = powerUps, bird = bird,
            ).also {
                it.startRun()
                it.startAt(start)
            }

        /**
         * Stage [point]'s run played on from its last checkpoint (#246), waiting there to start, with
         * what it had earned (see [ResumePoint]). The options are the ones a new run of the stage
         * would get now. Null when the point doesn't fit the stage (no such stage, another level, a
         * start point or entity it doesn't have): the run is then lost, never played on wrongly.
         */
        fun resume(
            point: ResumePoint,
            content: Content = Content.default,
            assist: Assist = Assist.NONE,
            powerUps: PowerUps = PowerUps.NONE,
            featherTier: Int = 0,
            feathersHad: Int = 0,
            bird: Bird = Bird.STANDARD,
        ): Game? {
            val def = content.stages.firstOrNull { it.id == point.stageId } ?: return null
            val level = content.levelFor(def, powerUps.on)
            return resumeOn(level, point, point.stageId, content, assist, powerUps, featherTier, feathersHad, bird)
        }

        /** [resume] on a hand-made [level] (tests). */
        fun resumeCustom(level: Level, point: ResumePoint, assist: Assist = Assist.NONE, featherTier: Int = 0, feathersHad: Int = 0): Game? =
            resumeOn(level, point, CUSTOM, null, assist, PowerUps.NONE, featherTier, feathersHad, Bird.STANDARD)

        private fun resumeOn(
            level: Level,
            point: ResumePoint,
            id: String,
            content: Content?,
            assist: Assist,
            powerUps: PowerUps,
            featherTier: Int,
            feathersHad: Int,
            bird: Bird,
        ): Game? {
            val n = level.entities.size
            if (point.entities != n || point.start !in 0 until startPoints(level)) return null
            if ((point.taken + point.defeated + point.paidRides).any { it !in 0 until n }) return null
            if (point.paidRides.any { level.entities[it].kind.ride != RideKind.BOARD }) return null
            val tier = featherTier
            return Game(
                Mode.STAGE, 0, id, content, level, assist = assist, powerUps = powerUps, featherTier = tier,
                feathersHad = if (tier > 0) feathersHad else 0, bird = bird, resumed = true,
            ).also {
                it.startRun()
                it.playOnFrom(point)
            }
        }

        /** How many start points a practice run of [level] can pick from: the start, then each checkpoint. */
        fun startPoints(level: Level): Int = 1 + level.entities.count { it.kind == EntityKind.CHECKPOINT }

        /**
         * A stage-mode game on a hand-made level (tests), optionally run at another [speed], and
         * with the clock starting at [startTick] so timed obstacles can be met at any phase. With [zen] it is a Zen game on that level.
         * With [practice] it is a practice run, waiting at start point [start].
         */
        fun custom(
            level: Level,
            speed: Float = Config.RUN_SPEED,
            startTick: Int = 0,
            assist: Assist = Assist.NONE,
            iron: Boolean = false,
            zen: Boolean = false,
            practice: Boolean = false,
            start: Int = 0,
            powerUps: PowerUps = PowerUps.NONE,
            featherTier: Int = 0,
            feathersHad: Int = 0,
            bird: Bird = Bird.STANDARD,
        ) =
            Game(
                if (zen) Mode.ENDLESS else Mode.STAGE, 0, CUSTOM, null, level, speed, assist, iron, zen, practice,
                powerUps = powerUps, featherTier = featherTier, feathersHad = feathersHad, bird = bird,
            ).also {
                it.startRun()
                it.tick = startTick
                if (practice) it.startAt(start)
            }

        /** The stage id of a [custom] game. Its replays can only be played onto a game you build. */
        const val CUSTOM = "custom"

        /** A stage-mode game on level text, top row first (tests). */
        fun fromRows(vararg rows: String) = custom(Level.fromRows(*rows))

        /**
         * Would tumbleweed [e], its left edge rolled to [x], have met a pit (no ground under it) or a
         * wall (solid in its own row, its front edge included) anywhere between its cell and there?
         */
        fun tumbleBlocked(level: Level, e: Entity, x: Float): Boolean {
            val row = Level.row(e.y)
            for (c in Level.col(x)..Level.col(e.x + Config.TILE / 2)) {
                if (level.tile(c, row).solid) return true
            }
            for (c in Level.col(x + Config.TUMBLE_SIZE / 2)..Level.col(e.x + Config.TILE / 2)) {
                if (!level.tile(c, row - 1).standable) return true
            }
            return false
        }
    }

    // ------------------------------------------------------------------ queries

    /** The tile at [col], [row], counting blocks broken in this game. */
    fun tileAt(col: Int, row: Int): Tile {
        val t = level.tile(col, row)
        if (t == Tile.BREAKABLE && broken[key(col, row)]) return Tile.EMPTY
        if (t == Tile.CRUMBLE && crumbleProgress(col, row) >= 1f) return Tile.EMPTY
        if (t == Tile.GATE && gateOpen) return Tile.EMPTY
        return t
    }

    /** 0 = intact, between 0 and 1 = crumbling (shaking), 1 = gone until it grows back. */
    fun crumbleProgress(col: Int, row: Int): Float {
        val start = crumbleStart.get(key(col, row), NOT_CRUMBLING)
        if (start == NOT_CRUMBLING) return 0f
        val age = tick - start
        return when {
            age < Config.CRUMBLE_TICKS -> age.toFloat() / Config.CRUMBLE_TICKS
            age < Config.CRUMBLE_TICKS + Config.CRUMBLE_REGROW_TICKS -> 1f
            else -> 0f
        }
    }

    /** Where a rock is now: its falling state, or null while it still hangs. */
    fun rock(e: Entity): Rock? = rocks[e.id]

    fun isDefeated(e: Entity) = defeated[e.id]

    /** An enemy's box now. */
    fun enemyBox(e: Entity): Box = Motion.enemyBox(e, hazardTick, diveStart.get(e.id, Motion.NO_START))

    /** Is enemy [e] there to hurt or be seeded now (a cuckoo only while out)? */
    fun enemyActive(e: Entity): Boolean = Motion.enemyActive(e, hazardTick)

    fun isTaken(e: Entity) = taken[e.id]

    /** The tick a tumbleweed began rolling, or null while it still sits in its cell. */
    fun rollStart(e: Entity): Int? = rollStartTick(e).let { if (it == Motion.NO_START) null else it }

    /** [rollStart] unboxed, [Motion.NO_START] while it still sits: what drawing asks every frame (#23). */
    fun rollStartTick(e: Entity): Int = rollStart.get(e.id, Motion.NO_START)

    /** A tumbleweed's box now (its hurting box is [Config.HAZARD_INSET] smaller). */
    fun tumbleBox(e: Entity): Box {
        val start = rollStartTick(e)
        return Box(Motion.tumbleX(e, hazardTick, start), Motion.tumbleY(e, hazardTick, start), Config.TUMBLE_SIZE, Config.TUMBLE_SIZE)
    }

    /**
     * Has this tumbleweed blown away: rolled its whole range, rolled over a pit (it never floats
     * over one), or rolled into higher ground (it never passes through rock)? A pure function of
     * the level and its roll, so copies agree.
     */
    fun tumbleGone(e: Entity): Boolean {
        val start = rollStartTick(e)
        if (start == Motion.NO_START) return false
        if (Motion.tumbleGone(hazardTick, start)) return true
        return tumbleBlocked(level, e, Motion.tumbleX(e, hazardTick, start))
    }

    /** The centre of a flyer's, hoverer's or diver's box now, without allocating (drawing). */
    fun enemyCenterX(e: Entity): Float = Motion.enemyCenterX(e, hazardTick)
    fun enemyCenterY(e: Entity): Float = Motion.enemyCenterY(e, hazardTick, if (e.kind == EntityKind.DIVER) diveStart.get(e.id, Motion.NO_START) else Motion.NO_START)

    /** The boss being fought, or null. */
    val boss: Entity? get() = if (bossId >= 0) level.entities[bossId] else null

    /**
     * The entities to draw between [from] and [to]: the ones placed there, plus the boss being
     * fought. A boss in its fight keeps ahead of you, far from the spot it was placed at.
     */
    fun entitiesToDraw(from: Float, to: Float): List<Entity> = entitiesToDraw(from, to, ArrayList())

    /**
     * [entitiesToDraw] into [into] (cleared first), in the same order, so a renderer can reuse one
     * list every frame and allocate nothing. Returns [into].
     */
    fun entitiesToDraw(from: Float, to: Float, into: ArrayList<Entity>): ArrayList<Entity> {
        level.entitiesIn(from, to, into)
        val b = boss ?: return into
        if (b !in into) into += b
        return into
    }

    /** A boss's box now: waiting at its spot, or keeping ahead of the player in its fight. */
    fun bossBox(e: Entity): Box =
        Motion.bossBox(e, if (e.id == bossId) hazardTick - bossStart else null, player.centerX, if (e.id == bossId) bossPhase else 0, bossStaggerAt)

    /** [bossBox] into [into]: nothing allocated, for drawing it every frame (#30). */
    fun bossBox(e: Entity, into: MutableBox): MutableBox =
        Motion.bossBox(e, if (e.id == bossId) hazardTick - bossStart else Motion.NO_START, player.centerX, if (e.id == bossId) bossPhase else 0, bossStaggerAt, into)

    /** The hearts the boss being fought has left in all: [bossHp], and every heart of its phases still to come. */
    val bossHeartsLeft: Int get() {
        val e = boss ?: return bossHp
        val phases = Motion.pattern(e.kind).phases
        var left = bossHp
        for (k in bossPhase + 1 until phases.size) left += phases[k].hp
        return left
    }

    /** Ticks into the fight with the boss being fought (on the hazard clock: a bell's slow slows it too), or -1. */
    val fightTick: Int get() = if (bossId >= 0) hazardTick - bossStart else -1

    /** Is the boss flashing from a hit (seeds bounce off)? */
    val bossFlashing get() = bossId >= 0 && tick - bossHitTick < Config.BOSS_HURT_TICKS

    /** Is the boss guarding (the crab's shell turned to you between its attacks, issue #177): seeds bounce off? */
    val bossGuarding: Boolean get() {
        val e = boss ?: return false
        return Motion.guarding(Motion.pattern(e.kind), bossPhase, fightTick)
    }

    /** How many phases the boss being fought has (1 for a fight without phases), or 0 with no fight. */
    val bossPhaseCount: Int get() {
        val e = boss ?: return 0
        return maxOf(1, Motion.pattern(e.kind).phases.size)
    }

    /**
     * Issue #198: the hearts the boss being fought has left in its phase [k]: none in a phase
     * beaten, [bossHp] in the one going on, all of a phase still to come. They add up to
     * [bossHeartsLeft], so a display of them never refills between phases.
     */
    fun bossPhaseHearts(k: Int): Int {
        val e = boss ?: return 0
        return when {
            k < bossPhase -> 0
            k == bossPhase -> bossHp
            else -> Motion.phaseOf(Motion.pattern(e.kind), k).hp
        }
    }

    /**
     * Issue #214: the bird is pressed against a closed gate while a boss fight is on. The fight
     * goes on there, with no clock: never a STUCK death, and seeds pass the gate's bars.
     */
    val heldAtGate: Boolean get() {
        val p = player
        if (bossId < 0 || !p.blocked || gateOpen) return false
        val col = Level.col(p.x + Config.PLAYER_W + EPS)
        for (r in Level.row(p.y + EPS)..Level.row(p.y + p.height - EPS)) if (tileAt(col, r) == Tile.GATE) return true
        return false
    }

    /** Is the boss staggering between two of its phases (no attacks; seeds bounce off)? */
    val bossStaggering: Boolean get() {
        val e = boss ?: return false
        return Motion.staggering(Motion.pattern(e.kind), bossPhase, bossStaggerAt, fightTick)
    }

    /** Is a piston set in a ceiling (it shoots down)? Else it is in a floor (it shoots up). */
    fun pistonFromCeiling(e: Entity): Boolean = Motion.pistonFromCeiling(level, e)

    /** Is bell [e] (or, with the Crow King's id, his phase-3 bell) resting after a ring: it can't ring again yet? */
    fun bellResting(id: Int): Boolean {
        val at = bellRung.get(id, Int.MIN_VALUE)
        if (at == Int.MIN_VALUE) return false
        return tick - at < Config.BELL_REARM_TICKS
    }

    /** Does the Crow King's phase-3 bell hang over his arena now (in his last phase)? */
    val kingBellUp: Boolean get() {
        val e = boss ?: return false
        val p = Motion.pattern(e.kind)
        return p.phases.isNotEmpty() && bossPhase == p.phases.size - 1
    }

    /** Could the player stand up (full height) where they are? */
    fun canStand(): Boolean = !boxHitsSolid(player.x, player.y, Config.PLAYER_W, Config.PLAYER_H)

    // ------------------------------------------------------------------ step

    fun step(input: Input) {
        _events.clear()
        _spots.clear()
        val held = input.jumpHeld
        val pressed = held && !lastHeld
        val released = !held && lastHeld
        lastHeld = held
        steps++

        when (phase) {
            Phase.READY -> if (pressed) {
                phase = Phase.RUNNING
                _events += GameEvent.STARTED
            }
            Phase.RUNNING -> runTick(input, pressed, released)
            Phase.RESPAWNING -> {
                phaseTicks++
                if (phaseTicks >= Config.RESPAWN_DELAY_TICKS) respawn()
            }
            Phase.FINISHED -> Unit
            Phase.GAME_OVER -> {
                phaseTicks++
                if (pressed && phaseTicks >= Config.RESTART_DELAY_TICKS) {
                    runIndex++
                    // Endless gets a new level; an Iron stage starts over on the same one.
                    if (mode == Mode.ENDLESS) level = content!!.endlessLevel(seed + runIndex * 0x5851F42D4C957F2DL, powerUps.on, ramp = !zen)
                    startRun()
                    phase = Phase.RUNNING
                    _events += GameEvent.STARTED
                }
            }
        }
        if (player.x > reachedX) reachedX = player.x
    }

    /** Adds this step's next [Spot]: one from [spotPool], set again, so a step makes none once warm (#61). */
    private fun spot(event: GameEvent, x: Float, y: Float) {
        val n = _spots.size
        if (n == spotPool.size) spotPool += Spot(event, x, y)
        val s = spotPool[n]
        s.event = event
        s.x = x
        s.y = y
        _spots += s
    }

    private fun runTick(input: Input, pressed: Boolean, released: Boolean) {
        val hazardBefore = hazardTick
        tick++
        // A rung bell's slow (batch 39): the hazard clock falls a tick behind on every other tick.
        if (slowTicks > 0) {
            slowTicks--
            if (slowTicks % 2 == 1) clockLag++
        }
        hazardPrev = hazardBefore
        hazardStep = hazardTick != hazardBefore
        speed = if (ramps && !zen) {
            // Endless and the daily speed up as the run goes on.
            min(Config.ENDLESS_MAX_SPEED, Config.RUN_SPEED + Config.ENDLESS_SPEED_GAIN_PER_TICK * tick)
        } else {
            stageSpeed
        }
        if (invincibleTicks > 0) invincibleTicks--
        if (seedCooldown > 0) seedCooldown--
        if (boostTicks > 0) boostTicks--
        if (magnetTicks > 0 && --magnetTicks == 0) _events += GameEvent.MAGNET_END
        if (rapidTicks > 0) rapidTicks--
        if (dashWait > 0) dashWait--
        // A dash lasts while he slides on the ground: in the air, or standing, it is over.
        if (dashLeft > 0) dashLeft = if (player.onGround && player.sliding) dashLeft - 1 else 0
        val p = player
        if (megaTicks > 0 && --megaTicks == 0) powerEnded()
        // A rocket never drops him: in its last ticks it sets him down on the ground ([rocketVy]),
        // and on its last tick it waits until he stands there (over a pit it holds its height).
        if (rocketTicks > 0 && (rocketTicks > 1 || p.onGround) && --rocketTicks == 0) {
            powerEnded()
            p.airJumpUsed = false // a double jump to steer the landing
        }
        // A rocket flies itself at the standard pace; on foot the bird's own pace counts (a speed strip boosts it).
        val foot = footSpeed()
        val runSpeed = when {
            rocketTicks > 0 -> speed * Config.ROCKET_FACTOR
            boostTicks > 0 -> foot * Config.BOOST_FACTOR
            else -> foot
        }
        // Entities are found by their left edge, so reach back far enough for the widest one.
        // Ahead, reach at least as far as a rock's or diver's trigger at this speed, and a shooter's range.
        // Triggers use the real speed (drift included); the drift can grow a little this tick, hence the WIND/ICE headroom.
        // A ride (no drift) may go faster than the run: up to a snowboard, or a bubble's dodge.
        val fastest = if (ride == null) runSpeed + max(0f, p.drift) + MAX_DRIFT_ACCEL
        else max(Config.BOARD_SPEED * speed, Config.BUBBLE_SPEED * speed + Config.BUBBLE_DASH_SPEED)
        // Two at a time, in the order maxOf's varargs took them: no array made a tick (#61).
        val ahead = maxOf(maxOf(maxOf(maxOf(NEAR, Config.ROCK_LEAD_TICKS * fastest), Config.DIVER_LEAD_TICKS * fastest), Config.TUMBLE_LEAD_TICKS * fastest), Config.SHOT_RANGE) + Config.TILE
        val nearby = nearbyScratch
        nearby.clear()
        for (i in level.indexAt(p.x - NEAR - level.widestEntity) until level.indexAt(p.x + ahead)) {
            val e = level.entities[i]
            if (!e.kind.pickup) nearby += e
        }

        val riding = ride
        moon = riding == null && level.lowGravityAt(p.centerX)
        updateSwimming(riding)
        // A rocket flies itself, in the water too: only its throw is the run's.
        val swim = swimming && rocketTicks == 0
        // A ride ends mega and a rocket as it starts ([mount]), so neither runs while riding.
        when {
            riding != null -> rideControls(riding, pressed, released)
            swim -> swimControls(input, pressed, runSpeed)
            else -> runControls(input, pressed, released, runSpeed)
        }

        // --- slide timer: stand up when it runs out and there is room (a slide on ice keeps going) ---
        val onIce = p.onGround && standsOn(Tile.ICE)
        val onSand = p.onGround && standsOn(Tile.QUICKSAND)
        if (p.sliding) {
            if (p.slideTicks > 0 && !onIce) p.slideTicks--
            if (p.slideTicks == 0 && canStand()) p.sliding = false
        }

        // --- move ---
        // Seeds first, so a seed thrown point-blank breaks a wall before the player reaches it.
        moveSeeds(nearby)
        // Where the player was before moving at all (a platform's carry included), for section markers.
        val xBefore = p.x
        val yBeforeCarry = p.y
        if (p.platform >= 0) {
            // Ride the platform: move with it before moving yourself (on the hazard clock: a bell slows them).
            val e = level.entities[p.platform]
            if (e.kind == EntityKind.GEAR) {
                // A gear's teeth all turn together: the one under his feet a tick ago carries him.
                val k = toothUnder(e, hazardPrev)
                carry(Motion.gearToothX(e, hazardTick, k) - Motion.gearToothX(e, hazardPrev, k), Motion.gearToothTop(e, hazardTick, k) - Motion.gearToothTop(e, hazardPrev, k))
            } else {
                // Its box's left edge and top then and now, worked out without the boxes (#61).
                carry(
                    Motion.platformX(e, hazardTick) - Motion.platformX(e, hazardPrev),
                    (Motion.platformY(e, hazardTick) + Config.PLATFORM_THICKNESS) - (Motion.platformY(e, hazardPrev) + Config.PLATFORM_THICKNESS),
                )
            }
        }
        if (riding == null) {
            val flying = rocketTicks > 0
            // The high jumper rises against lighter gravity while jump is held: a held jump goes higher, a tap hops as usual.
            if (ownJump && (p.vy <= 0f || p.onGround)) ownJump = false
            if (swim) {
                // Under water: a weak pull down, and the water slows him, a climb less than a sink,
                // so he sinks slowly. No updraft, high jump or glide: the water is the same for every bird.
                p.vy -= Config.SWIM_GRAVITY
                p.vy *= if (p.vy > 0f) Config.SWIM_DRAG_UP else Config.SWIM_DRAG_DOWN
            } else {
                val rising = ownJump && input.jumpHeld && p.vy > 0f && !playerTouches(Tile.UPDRAFT)
                // On the Moon (batch 38) the pull is weaker and the fall slower, for every bird alike.
                val g = if (moon) Config.MOON_GRAVITY else Config.GRAVITY
                p.vy = max(p.vy - (if (rising) g * Config.HOPPER_RISE else g), -maxFall())
                if (playerTouches(Tile.UPDRAFT)) p.vy = max(p.vy, min(p.vy + Config.UPDRAFT_ACCEL, Config.UPDRAFT_MAX_RISE))
                // The glider holds a fall to a glide while jump is held (not on the tick of a fast-fall; a rocket flies itself below).
                if (bird == Bird.GLIDER && input.jumpHeld && !input.slide && p.vy < -Config.GLIDE_FALL) p.vy = -Config.GLIDE_FALL
                // A fuel can's jet burst lifts him (a rocket below flies itself instead).
                if (jetTicks > 0) {
                    jetTicks--
                    p.vy = max(p.vy, Config.FUEL_JET_VY)
                    p.onGround = false
                    p.platform = -1
                }
            }
            if (flying) {
                p.vy = rocketVy()
                p.onGround = false
                p.platform = -1
            }
            updateDrift(onIce, onSand)
            if (megaTicks > 0) smash(nearby, runSpeed + max(0f, p.drift))
            moveX(runSpeed + p.drift)
            if (p.blocked && p.drift > 0f) p.drift = 0f // a wall stops a skid
            if (flying && p.blocked && wallToTop(Level.col(p.x + Config.PLAYER_W + EPS), Level.row(p.y + EPS))) {
                // A rocket flown into a wall it can't climb (a low ceiling's block, a wall to the top)
                // burns out at once and he falls as he would without it: over ground to find the way
                // under (a slide), over a pit into it (never left pinned there to die as STUCK).
                rocketTicks = 0
                powerEnded()
                p.airJumpUsed = false
            }
        } else {
            rideVertical(riding, input.jumpHeld)
            // A vehicle keeps its own pace: no wind, ice or sand drift (and no speed strip) while riding.
            p.drift = 0f
            moveX(rideSpeed(riding))
        }
        moveY(nearby, yBeforeCarry)
        if (riding != null) afterRideMove(riding)
        // A cloud's bounce is the run's: a ride ignores clouds, like springs (content keeps them apart).
        if (riding == null) bounceOffClouds()
        // Quicksand doesn't swallow a vehicle (its sink was cleared on mounting).
        if (riding == null) updateSink()
        // Nor do springs or speed strips move one (a boost would only carry past the dismount).
        if (riding == null) triggerSurfaces()
        // Rocks, tumbleweeds and divers time themselves by the real speed: a ride's own, while riding.
        val along = if (riding == null) runSpeed + p.drift else rideSpeed(riding)
        moveRocks(nearby, along)
        meteorsLand(nearby)
        moveTumbleweeds(nearby, along)
        moveEnemies(nearby, along)
        moveBoss(nearby, along)
        updateSections(xBefore)
        updateRides(xBefore)
        afterMove()
    }

    /**
     * The bird's pace on foot: the run speed, the tough bird's a little under it, the dasher's well
     * over it while a slide (its dash) lasts. Exactly [speed] for the standard bird.
     */
    private fun footSpeed(): Float = if (dashLeft > 0 && player.sliding && player.onGround) speed * Config.DASH_FACTOR else pace()

    /**
     * The bird's steady pace: [speed], or the tough bird's share of it on foot (a ride keeps its
     * own speed, so riding it is [speed]). A chasing wall gains on this, not on the run speed, so a
     * chase is as long a race for the tough bird as for any other.
     */
    private fun pace(): Float = if (bird == Bird.TOUGH && ride == null) speed * Config.TOUGH_PACE else speed

    /** How fast he may fall: slower on the Moon. */
    private fun maxFall(): Float = if (moon) Config.MOON_MAX_FALL else Config.MAX_FALL_SPEED

    /** The run's own controls: slide (a fast-fall in the air), jump and double jump, throw. */
    private fun runControls(input: Input, pressed: Boolean, released: Boolean, runSpeed: Float) {
        val p = player
        // --- slide / fast-fall (a rocket flies itself: no slides or jumps until it runs out) ---
        val flying = rocketTicks > 0
        if (input.slide && !flying) {
            if (p.onGround) {
                if (!p.sliding) {
                    _events += GameEvent.SLIDE
                    // The quick dasher's slide is a dash, once the last one's wait is over.
                    if (bird == Bird.DASHER && dashWait == 0) {
                        dashLeft = Config.DASH_TICKS
                        dashWait = Config.DASH_TICKS + Config.DASH_COOLDOWN
                    }
                }
                p.sliding = true
                p.slideTicks = Config.SLIDE_TICKS
            } else if (!p.bounced) {
                // A fast-fall; not out of a cloud's bounce, which would drop you straight back onto it.
                p.vy = -maxFall()
            }
        }

        // --- jump ---
        if (p.onGround) p.coyote = Config.COYOTE_TICKS else if (p.coyote > 0) p.coyote--
        if (pressed) p.buffer = Config.BUFFER_TICKS else if (p.buffer > 0) p.buffer--

        if (flying) {
            p.buffer = 0
        } else if (p.buffer > 0 && p.coyote > 0 && (!p.sliding || canStand())) {
            // Quicksand holds you back: a lower jump.
            val jump = if (moon) Config.MOON_JUMP_VELOCITY else Config.JUMP_VELOCITY
            p.vy = if (p.onGround && standsOn(Tile.QUICKSAND)) jump * Config.QUICKSAND_JUMP else jump
            p.onGround = false
            p.sliding = false
            p.coyote = 0
            p.buffer = 0
            ownJump = bird == Bird.HOPPER
            _events += GameEvent.JUMP
        } else if (pressed && !p.onGround && p.coyote == 0 && !p.airJumpUsed && p.y >= 0f) {
            p.vy = if (moon) Config.MOON_DOUBLE_JUMP_VELOCITY else Config.DOUBLE_JUMP_VELOCITY
            p.airJumpUsed = true
            p.bounced = false // a double jump hands the flight back to you
            p.buffer = 0
            ownJump = bird == Bird.HOPPER
            _events += GameEvent.DOUBLE_JUMP
        }
        // A release cuts a jump short, not a cloud's bounce (nor a rocket's flight).
        if (released && p.vy > 0f && !p.bounced && !flying) p.vy *= Config.JUMP_CUT

        throwSeed(input, runSpeed)
    }

    /**
     * Swimming's controls (batch 37): a press is a stroke up (never slowing a faster climb, such
     * as a hurt bounce), a swipe down dives (on the sea floor it is the usual slide), and a throw
     * is a throw. No jump, no double jump and no cut on letting go.
     */
    private fun swimControls(input: Input, pressed: Boolean, runSpeed: Float) {
        val p = player
        p.coyote = 0
        p.buffer = 0
        if (input.slide) {
            if (p.onGround) {
                if (!p.sliding) {
                    _events += GameEvent.SLIDE
                    if (bird == Bird.DASHER && dashWait == 0) {
                        dashLeft = Config.DASH_TICKS
                        dashWait = Config.DASH_TICKS + Config.DASH_COOLDOWN
                    }
                }
                p.sliding = true
                p.slideTicks = Config.SLIDE_TICKS
            } else {
                p.vy = min(p.vy, -Config.SWIM_DIVE)
            }
        }
        if (pressed && (!p.sliding || canStand())) {
            p.vy = max(p.vy, Config.SWIM_STROKE)
            p.onGround = false
            p.sliding = false
            p.platform = -1
            _events += GameEvent.SWIM
        }
        throwSeed(input, runSpeed)
    }

    /**
     * Is he swimming this tick (see [swimming])? Dropping in is a splash: no jump or double jump
     * in the water. Leaving a water section (not just bobbing out at the surface) hands the
     * double jump back, to steer the landing.
     */
    private fun updateSwimming(riding: RideKind?) {
        val p = player
        val was = swimming
        swimming = riding == null && level.waterAt(p.centerX) && p.y + p.height / 2 < Config.WATER_SURFACE
        // No double jump while in the water (landing on the sea floor would hand it back), so none out of it at the surface either.
        if (swimming) p.airJumpUsed = true
        if (swimming && !was) {
            p.coyote = 0
            p.buffer = 0
            p.bounced = false
            ownJump = false
            _events += GameEvent.SPLASH
            spot(GameEvent.SPLASH, p.centerX, Config.WATER_SURFACE)
        }
    }

    /** A seed, if one is asked for and ready. */
    private fun throwSeed(input: Input, runSpeed: Float) {
        val p = player
        if (input.throwSeed && seedCooldown == 0 && seeds > 0) {
            if (rapidTicks == 0) seeds--
            seedCooldown = if (rapidTicks > 0) Config.RAPID_COOLDOWN_TICKS else Config.SEED_COOLDOWN_TICKS
            val y = p.y + if (p.sliding) 2f else 10f
            _seedsInFlight += Seed(p.x + Config.PLAYER_W, y, runSpeed + Config.SEED_SPEED)
            _events += GameEvent.THROW
        }
    }

    /** Hazards, deaths, pickups, checkpoints and the finish, after everything has moved. */
    private fun afterMove() {
        val p = player
        val nearby = nearbyScratch

        // --- hazards ---
        // Mega and a rocket are unhurtable (pits, a chasing wall and quicksand still kill, as through a shield).
        if (invincibleTicks == 0 && megaTicks == 0 && rocketTicks == 0 && (touchesSpikes(p.x, p.y, Config.PLAYER_W, p.height) || touchesObstacle(nearby) || touchesEnemy(nearby) || touchesBoss() || touchesFlood())) {
            if (zen) {
                // No damage: a blink to show it touched, and nothing else.
                zenHits++
                invincibleTicks = Config.INVINCIBLE_TICKS
            } else {
                hurt()
                if (phase != Phase.RUNNING) return
            }
        }
        if (p.y < Config.FALL_DEATH_Y) {
            die(DeathCause.FELL)
            return
        }
        if (inLava(p.x, p.y, Config.PLAYER_W, p.height)) {
            // Like a fall: no shield or blink saves you.
            die(DeathCause.BURNED)
            return
        }
        if (chasing && chaseX >= p.x) {
            // Fell too far behind: the wall has you. No shield or blink saves you from it.
            die(DeathCause.CAUGHT)
            return
        }
        if (p.sink >= Config.QUICKSAND_SINK_TICKS) {
            // Swallowed: like a fall, no shield or blink saves you.
            die(DeathCause.SUNK)
            return
        }
        // At a boss's closed gate the fight goes on, with no clock (issue #214): never stuck there,
        // and never out of seeds (the arena's pouches are all behind by then).
        val atGate = heldAtGate
        if (atGate && seeds == 0 && _seedsInFlight.isEmpty()) {
            seeds = Config.SEED_PICKUP
            _events += GameEvent.SEEDS
        }
        stuckTicks = if (p.blocked && !atGate) stuckTicks + 1 else 0
        if (stuckTicks >= Config.STUCK_TICKS) {
            die(DeathCause.STUCK)
            return
        }
        if (zen && ride == null) noteSafeSpot() // never a spot mid-ride: a fall there goes back before it

        // --- pickups, checkpoints, finish ---
        if (magnetTicks > 0) {
            val r = powerUps.magnetRadius
            for (i in level.indexAt(p.x - r) until level.indexAt(p.x + r)) {
                val e = level.entities[i]
                if (e.kind == EntityKind.COIN && !taken[e.id] &&
                    abs(e.x + Config.TILE / 2 - p.centerX) < r && abs(e.y + Config.TILE / 2 - (p.y + p.height / 2)) < r
                ) {
                    collect(e)
                }
            }
        }
        for (i in level.indexAt(p.x - 2 * Config.TILE) until level.indexAt(p.x + Config.PLAYER_W + Config.TILE)) {
            val e = level.entities[i]
            if (taken[e.id]) continue
            when (e.kind) {
                EntityKind.COIN, EntityKind.BIG_COIN, EntityKind.SEEDS,
                EntityKind.SHIELD, EntityKind.MAGNET, EntityKind.RAPID, EntityKind.HEART, EntityKind.MEGA, EntityKind.ROCKET,
                EntityKind.AIR_BUBBLE, EntityKind.FUEL,
                -> if (playerOverlaps(e.x + PICKUP_INSET, e.y + PICKUP_INSET, Config.PICKUP_SIZE, Config.PICKUP_SIZE) && useful(e)) collect(e)
                EntityKind.CHECKPOINT -> if (mode != Mode.ENDLESS && p.x >= e.x) {
                    taken.set(e.id)
                    checkpointX = e.x + (Config.TILE - Config.PLAYER_W) / 2f
                    checkpointY = e.y
                    _events += GameEvent.CHECKPOINT
                }
                EntityKind.FINISH -> if (mode != Mode.ENDLESS && p.centerX >= e.x + Config.TILE / 2f) {
                    taken.set(e.id)
                    finish()
                    return
                }
                else -> Unit
            }
        }
        if (feathers.isNotEmpty()) collectFeathers()
        updateScore()
        level.buildTo(p.x + Config.BUILD_AHEAD)
    }

    /** Picks up every feather of the run's tier the bird touches (one already found does nothing). */
    private fun collectFeathers() {
        for (i in feathers.indices) {
            if (featherFound(i)) continue
            val f = feathers[i]
            // Its box, as [Feather.box] (a coin's pickup box), with no box made (#61).
            if (!playerOverlaps(f.x + PICKUP_INSET, f.y + PICKUP_INSET, Config.PICKUP_SIZE, Config.PICKUP_SIZE)) continue
            feathersTaken = feathersTaken or (1 shl i)
            _events += GameEvent.FEATHER
            spot(GameEvent.FEATHER, f.x + Config.TILE / 2, f.y + Config.TILE / 2)
        }
    }

    /** A heart at full health (always, in Iron) or a second shield would do nothing: leave it for later. */
    private fun useful(e: Entity) = when (e.kind) {
        EntityKind.HEART -> !iron && hearts < maxHearts
        EntityKind.SHIELD -> !iron && !shield // one heart, one life: no shield in Iron either
        // No mega or rocket in Iron or the daily: one placed there is left where it is. A placed
        // magnet works there as it always did (standard strength), so old Iron and daily ghosts,
        // bests and goldens stay valid; Iron and the daily just get no slots and no upgrades.
        // Nor while riding ([ridesIgnore]): a vehicle keeps its own physics, so one is left for after the ride.
        EntityKind.MEGA, EntityKind.ROCKET -> powerUpsAllowed && !ridesIgnore
        // A vehicle keeps its own physics and a rocket flies itself: a fuel can waits for after them.
        EntityKind.FUEL -> !ridesIgnore && rocketTicks == 0
        else -> true
    }

    private fun collect(e: Entity) {
        taken.set(e.id)
        if (e.kind == EntityKind.AIR_BUBBLE) {
            // Popped: a lift up, and that is all (there is no air to run out of).
            val p = player
            p.vy = max(p.vy, Config.AIR_BUBBLE_LIFT)
            p.onGround = false
            p.platform = -1
            if (p.sliding && canStand()) p.sliding = false
            _events += GameEvent.AIR_BUBBLE
            spot(GameEvent.AIR_BUBBLE, e.x + Config.TILE / 2, e.y + Config.TILE / 2)
            return
        }
        if (e.kind == EntityKind.FUEL) {
            // A jet burst: up he goes, and the double jump is his again.
            val p = player
            jetTicks = Config.FUEL_JET_TICKS
            p.airJumpUsed = false
            p.onGround = false
            p.platform = -1
            p.bounced = false
            ownJump = false
            if (p.sliding && canStand()) p.sliding = false
            _events += GameEvent.FUEL
            spot(GameEvent.FUEL, e.x + Config.TILE / 2, e.y + Config.TILE / 2)
            return
        }
        spot(if (e.kind == EntityKind.BIG_COIN) GameEvent.BIG_COIN else GameEvent.COIN, e.x + Config.TILE / 2, e.y + Config.TILE / 2)
        when (e.kind) {
            EntityKind.COIN -> { coinsCollected++; _events += GameEvent.COIN }
            EntityKind.BIG_COIN -> { bigCoinsCollected++; _events += GameEvent.BIG_COIN }
            EntityKind.SEEDS -> { seeds = min(Config.MAX_SEEDS, seeds + Config.SEED_PICKUP); _events += GameEvent.SEEDS }
            EntityKind.SHIELD -> { shield = true; _events += GameEvent.SHIELD }
            EntityKind.MAGNET -> { magnetTicks = powerUps.magnetTicks; _events += GameEvent.MAGNET }
            EntityKind.MEGA -> { megaTicks = powerUps.megaTicks; _events += GameEvent.MEGA }
            EntityKind.ROCKET -> {
                rocketTicks = powerUps.rocketTicks
                if (player.sliding && canStand()) player.sliding = false
                _events += GameEvent.ROCKET
            }
            EntityKind.RAPID -> { rapidTicks = Config.RAPID_TICKS; seeds = Config.MAX_SEEDS; _events += GameEvent.RAPID }
            EntityKind.HEART -> { hearts = min(maxHearts, hearts + 1); _events += GameEvent.HEART }
            else -> Unit
        }
    }

    // ------------------------------------------------------------------ movement

    private fun moveX(dx: Float) {
        val p = player
        p.blocked = false
        var nx = p.x + dx
        val col = Level.col(nx + Config.PLAYER_W - EPS)
        val r0 = Level.row(p.y + EPS)
        val r1 = Level.row(p.y + p.height - EPS)
        for (r in r0..r1) {
            if (tileAt(col, r).solid) {
                nx = min(nx, col * Config.TILE - Config.PLAYER_W)
                p.blocked = true
            }
        }
        p.x = max(p.x, nx)
    }

    /**
     * Vertical movement and landing. [yBeforeCarry] is where the player stood before riding a
     * platform this tick: landing on a moving platform compares against where it was a tick ago.
     */
    private fun moveY(nearby: List<Entity>, yBeforeCarry: Float) {
        val p = player
        val prevY = p.y
        var ny = p.y + p.vy
        var landed = false
        var platform = -1
        val c0 = Level.col(p.x + EPS)
        val c1 = Level.col(p.x + Config.PLAYER_W - EPS)
        if (p.vy <= 0f) {
            val r = Level.row(ny)
            val top = (r + 1) * Config.TILE
            if (prevY >= top - EPS) {
                for (c in c0..c1) {
                    val t = tileAt(c, r)
                    if (t.standable) {
                        ny = top
                        landed = true
                        if (t == Tile.CRUMBLE) startCrumble(c, r)
                    }
                }
            }
            // Gears and pendulums (batch 39) carry only a bird on foot: a ride, or a rocket, keeps its own movement.
            val onFoot = ride == null && rocketTicks == 0
            for (j in 0 until nearby.size) {
                val e = nearby[j]
                val teeth = when {
                    e.kind == EntityKind.GEAR -> if (onFoot) Config.GEAR_TEETH else 0
                    !e.kind.platform -> 0
                    e.kind == EntityKind.PENDULUM && !onFoot -> 0
                    else -> 1
                }
                for (k in 0 until teeth) {
                    val gear = e.kind == EntityKind.GEAR
                    val nowX = if (gear) Motion.gearToothX(e, hazardTick, k) else Motion.platformX(e, hazardTick)
                    val nowW = if (gear) Config.GEAR_TOOTH_W else Motion.platformW(e)
                    val nowTop = if (gear) Motion.gearToothTop(e, hazardTick, k) else Motion.platformY(e, hazardTick) + Config.PLATFORM_THICKNESS
                    val wasTop = if (gear) Motion.gearToothTop(e, hazardPrev, k) else Motion.platformY(e, hazardPrev) + Config.PLATFORM_THICKNESS
                    val overlapsX = p.x < nowX + nowW && p.x + Config.PLAYER_W > nowX
                    // No head room on top of it (a ceiling)? Then it rises up through you instead.
                    val headRoom = !boxHitsSolid(p.x, nowTop, Config.PLAYER_W, p.height)
                    if (overlapsX && headRoom && ny <= nowTop && yBeforeCarry >= wasTop - EPS && nowTop >= ny - EPS) {
                        if (!landed || nowTop > ny) {
                            ny = nowTop
                            platform = e.id
                        }
                        landed = true
                    }
                }
            }
        } else {
            val head = ny + p.height
            val r = Level.row(head - EPS)
            val bottom = r * Config.TILE
            if (prevY + p.height <= bottom + EPS) {
                for (c in c0..c1) {
                    if (tileAt(c, r).solid) ny = min(ny, bottom - p.height)
                }
            }
            if (ny < p.y + p.vy) p.vy = 0f
        }
        p.y = ny
        p.platform = platform
        if (landed) {
            if (!p.onGround) _events += GameEvent.LANDED
            p.vy = 0f
            p.onGround = true
            p.airJumpUsed = false
            p.bounced = false
        } else {
            p.onGround = false
        }
    }

    /**
     * Moves the player with the platform they stand on, but never into a wall or a ceiling. A
     * platform that would push you into a ceiling rises up through you instead (it's one-way).
     */
    private fun carry(dx: Float, dy: Float) {
        val p = player
        if (dx != 0f) {
            p.x += dx
            if (boxHitsSolid(p.x, p.y, Config.PLAYER_W, p.height)) p.x -= dx
        }
        if (dy != 0f) {
            p.y += dy
            if (boxHitsSolid(p.x, p.y, Config.PLAYER_W, p.height)) {
                p.y -= dy
                p.platform = -1
            }
        }
    }

    /** The tooth of gear [e] (0 until [Config.GEAR_TEETH]) nearest the bird's feet at hazard tick [t]: the one he stands on. */
    private fun toothUnder(e: Entity, t: Int): Int {
        val p = player
        var best = 0
        var bestD = Float.MAX_VALUE
        for (k in 0 until Config.GEAR_TEETH) {
            val dx = Motion.gearToothX(e, t, k) + Config.GEAR_TOOTH_W / 2 - p.centerX
            val dy = Motion.gearToothTop(e, t, k) - p.y
            val d = dx * dx + dy * dy
            if (d < bestD) {
                bestD = d
                best = k
            }
        }
        return best
    }

    private fun startCrumble(col: Int, row: Int) {
        val k = key(col, row)
        val start = crumbleStart.get(k, NOT_CRUMBLING)
        if (start != NOT_CRUMBLING && tick - start < Config.CRUMBLE_TICKS + Config.CRUMBLE_REGROW_TICKS) return
        crumbleStart[k] = tick
        _events += GameEvent.CRUMBLE
    }

    /**
     * Landed on a bouncy cloud (under either foot, not riding a platform): it throws you straight
     * back up, like a spring, refreshing the double jump. A press waiting to jump is used up by it.
     */
    private fun bounceOffClouds() {
        val p = player
        if (!p.onGround || p.platform >= 0 || !standsOn(Tile.CLOUD)) return
        p.vy = Config.CLOUD_BOUNCE_VELOCITY
        p.bounced = true
        ownJump = false
        p.onGround = false
        p.airJumpUsed = false
        p.coyote = 0
        p.buffer = 0
        p.sliding = false
        _events += GameEvent.SPRING
    }

    /** Springs and speed strips under or around the player. */
    private fun triggerSurfaces() {
        val p = player
        // The bird's box as the scan starts, kept for the whole scan: a spring ends a slide (his height
        // changes), and the columns after it are still judged by the box he had (PR #67 review).
        val bx = p.x
        val by = p.y
        val bh = p.height
        for (c in Level.col(bx + EPS)..Level.col(bx + Config.PLAYER_W - EPS)) {
            for (r in Level.row(by + EPS)..Level.row(by + bh - EPS)) {
                when (tileAt(c, r)) {
                    Tile.SPRING -> if (p.vy <= 0f && Box.overlaps(bx, by, Config.PLAYER_W, bh, c * Config.TILE + 1f, r * Config.TILE, Config.TILE - 2f, Config.TILE / 2f)) {
                        p.vy = Config.SPRING_VELOCITY
                        ownJump = false
                        p.onGround = false
                        p.platform = -1
                        p.airJumpUsed = false
                        p.coyote = 0
                        p.buffer = 0
                        p.sliding = false
                        _events += GameEvent.SPRING
                    }
                    Tile.BOOST -> {
                        if (boostTicks == 0) _events += GameEvent.BOOST
                        boostTicks = Config.BOOST_TICKS
                    }
                    else -> Unit
                }
            }
        }
    }

    // ------------------------------------------------------------------ power-ups

    /** Mega or a rocket ran out: a short blink, so it never ends with the bird inside a hazard. */
    private fun powerEnded() {
        _events += GameEvent.POWER_END
        invincibleTicks = max(invincibleTicks, Config.POWER_GRACE_TICKS)
    }

    /**
     * Is column [col] solid from row [from] all the way up to the highest row a rocket flies in?
     * Such a wall (a low ceiling's block, a cliff to the top) can't be climbed; a lower one can.
     */
    private fun wallToTop(col: Int, from: Int): Boolean {
        for (r in max(0, from)..Config.VIEW_ROWS - 2) if (!tileAt(col, r).solid) return false
        return true
    }

    /**
     * The top of the highest ground (anything standable) in the columns under [from] to [to], at
     * or below row [row], or NaN when there is none at all (a pit): a plain float, not a boxed one a tick of a rocket (#61).
     */
    private fun groundBelow(from: Float, to: Float, row: Int): Float {
        var best = -1
        for (c in Level.col(from + EPS)..Level.col(to - EPS)) {
            for (r in min(row, Config.VIEW_ROWS - 1) downTo 0) {
                if (tileAt(c, r).standable) {
                    if (r > best) best = r
                    break
                }
            }
        }
        return if (best < 0) Float.NaN else (best + 1) * Config.TILE
    }

    /**
     * A rocket's climb this tick: towards [Config.ROCKET_ALTITUDE] over the highest ground under
     * him and [Config.ROCKET_LOOK_AHEAD] columns ahead (up to two rows above his feet, so it
     * climbs before a wall); over a pit it holds its height. In its last [Config.ROCKET_LAND_TICKS]
     * it comes down to that ground instead, at least [Config.ROCKET_LAND_MIN] a tick, so it ends
     * with him standing (still holding its height over a pit).
     */
    private fun rocketVy(): Float {
        val p = player
        val ground = groundBelow(p.x, p.x + Config.PLAYER_W + Config.ROCKET_LOOK_AHEAD * Config.TILE, Level.row(p.y + EPS) + 2)
        if (ground.isNaN()) return 0f
        if (rocketTicks <= Config.ROCKET_LAND_TICKS) {
            val vy = ((ground - p.y) * Config.ROCKET_EASE).coerceIn(-Config.ROCKET_RISE, Config.ROCKET_RISE)
            // At or above the ground it always heads down, so it lands (a vy of exactly 0 would hover on it).
            if (p.y >= ground) return min(vy, -Config.ROCKET_LAND_MIN)
            // A hair under it (it held its height over a pit and came to the far lip a float's width low),
            // it steps up onto it exactly: the ease alone would only creep up, never reach it, and the
            // burst would never end (batch 39 found it after a pendulum's gap).
            return if (ground - p.y < ROCKET_SNAP) ground - p.y else vy
        }
        // Never above the top row: the bird stays in view (a wall up to the top stops him, as it would anyway).
        val target = min(ground + Config.ROCKET_ALTITUDE, (Config.VIEW_ROWS - 1) * Config.TILE - Config.PLAYER_H)
        return ((target - p.y) * Config.ROCKET_EASE).coerceIn(-Config.ROCKET_SINK, Config.ROCKET_RISE)
    }

    /**
     * Mega smashes what is in front of it before it moves: every breakable block (the whole
     * connected block, as a seed does) and every enemy a seed could defeat, within a box
     * [Config.MEGA_SCALE] times the bird's height reaching [Config.MEGA_REACH] past this tick's
     * run of [dx].
     */
    private fun smash(nearby: List<Entity>, dx: Float) {
        val p = player
        val reach = reachScratch.set(p.x, p.y, Config.PLAYER_W + dx + Config.MEGA_REACH, Config.PLAYER_H * Config.MEGA_SCALE)
        for (c in Level.col(reach.x + EPS)..Level.col(reach.right - EPS)) {
            for (r in max(0, Level.row(reach.y + EPS))..min(Config.VIEW_ROWS - 1, Level.row(reach.top - EPS))) {
                if (tileAt(c, r) == Tile.BREAKABLE) {
                    crumble(c, r)
                    _events += GameEvent.BREAK
                    spot(GameEvent.BREAK, (c + 0.5f) * Config.TILE, (r + 0.5f) * Config.TILE)
                }
            }
        }
        for (i in 0 until nearby.size) {
            val e = nearby[i]
            if (e.kind.defeatable && !defeated[e.id] && enemyActive(e) && enemyBoxInto(e, enemyScratch).let { reach.overlaps(it.x, it.y, it.w, it.h) }) defeat(e)
        }
    }

    /** An enemy is beaten (by a seed or by mega): it counts, scores and is gone. */
    private fun defeat(e: Entity) {
        defeated.set(e.id)
        enemiesDefeated++
        _events += GameEvent.DEFEAT
        enemyBoxInto(e, defeatScratch).let { box -> spot(GameEvent.DEFEAT, box.x + box.w / 2, box.y + box.h / 2) }
    }

    // ------------------------------------------------------------------ gimmicks

    /** Is the player standing on a [kind] tile (under either foot)? */
    private fun standsOn(kind: Tile): Boolean {
        val p = player
        val r = Level.row(p.y - EPS)
        return tileAt(Level.col(p.x + EPS), r) == kind || tileAt(Level.col(p.x + Config.PLAYER_W - EPS), r) == kind
    }

    /**
     * Wind and ice change [Player.drift]: in wind it heads for the wind's speed, on ice it builds
     * towards [Config.ICE_SPEED], and elsewhere it fades back to 0, quickly on the ground and
     * slowly in the air (so a jump out of wind or off ice carries its speed).
     */
    private fun updateDrift(onIce: Boolean, onSand: Boolean) {
        val p = player
        val wind = (if (playerTouches(Tile.WIND_FORWARD)) 1 else 0) - (if (playerTouches(Tile.WIND_BACK)) 1 else 0)
        val current = (if (playerTouches(Tile.CURRENT_FORWARD)) 1 else 0) - (if (playerTouches(Tile.CURRENT_BACK)) 1 else 0)
        // A conveyor belt (batch 39) drives him only while he stands on it (under either foot; forward wins a tie at a join).
        val belt = if (!p.onGround) 0 else if (standsOn(Tile.CONVEYOR_FORWARD)) 1 else if (standsOn(Tile.CONVEYOR_BACK)) -1 else 0
        // The speed it heads for and how fast it gets there: two plain floats, not a pair of boxed ones a tick (#61).
        val target: Float
        val rate: Float
        when {
            // The UFO's tractor beam (batch 38) drags him back while he is in it, whatever else blows.
            inBeam() -> { target = -Config.BEAM_PULL; rate = Config.BEAM_ACCEL }
            wind != 0 -> { target = wind * Config.WIND_SPEED; rate = Config.WIND_ACCEL }
            current != 0 -> { target = current * Config.CURRENT_SPEED; rate = Config.CURRENT_ACCEL }
            belt != 0 -> { target = belt * Config.CONVEYOR_SPEED; rate = Config.CONVEYOR_ACCEL }
            onIce -> { target = Config.ICE_SPEED; rate = Config.ICE_ACCEL }
            onSand -> { target = -Config.QUICKSAND_SLOW; rate = Config.QUICKSAND_ACCEL }
            p.onGround -> { target = 0f; rate = Config.GROUND_GRIP }
            // The water holds a current's push a little after it, never as long as the air does.
            swimming -> { target = 0f; rate = Config.WATER_GRIP }
            else -> { target = 0f; rate = Config.AIR_DRAG }
        }
        p.drift = if (p.drift < target) min(p.drift + rate, target) else max(p.drift - rate, target)
    }

    /** Is he in a UFO's tractor beam while it beams (not its ring: that is the tell)? No allocation. */
    private fun inBeam(): Boolean {
        val p = player
        for (i in _enemyShots.indices) {
            val s = _enemyShots[i]
            if (!s.beam || Motion.beamPhase(s) != Motion.Beam.ON) continue
            if (p.x < s.x + s.size && p.x + Config.PLAYER_W > s.x) return true
        }
        return false
    }

    /**
     * Standing on quicksand sinks you a tick deeper; anywhere else (in the air too) you climb
     * [Config.QUICKSAND_RECOVER] back out. At [Config.QUICKSAND_SINK_TICKS] it swallows you.
     */
    private fun updateSink() {
        val p = player
        p.sink = if (p.onGround && standsOn(Tile.QUICKSAND)) p.sink + 1 else max(0, p.sink - Config.QUICKSAND_RECOVER)
    }

    /** Tumbleweeds start rolling when you come near (at your real speed, like a rock's trigger). */
    private fun moveTumbleweeds(nearby: List<Entity>, runSpeed: Float) {
        val p = player
        for (i in 0 until nearby.size) {
            val e = nearby[i]
            if (e.kind != EntityKind.TUMBLEWEED || e.id in rollStart) continue
            if (e.x - p.x > Config.TUMBLE_LEAD_TICKS * runSpeed || e.x + Config.TILE < p.x) continue
            rollStart[e.id] = hazardTick
        }
    }

    // ------------------------------------------------------------------ rides (batch 31)

    /**
     * Power-ups that change how the bird moves (batch 30's rocket and mega) are ignored while
     * riding: a vehicle keeps its own physics. A mega or rocket met while riding is left where it
     * is ([useful]), and one running when he gets on ends there ([mount]). Shield, magnet and hearts work as usual.
     * Likewise a [bird]'s ability (batch 32: the high jump, the dash, the glide, the tough bird's
     * pace) does nothing while riding; the tough bird's extra heart stays.
     */
    val ridesIgnore: Boolean get() = ride != null

    /** How fast the ride carries the bird along the run now. */
    private fun rideSpeed(kind: RideKind): Float {
        val base = speed * kind.speed
        return if (kind == RideKind.BUBBLE && dashTicks > 0) base + Config.BUBBLE_DASH_SPEED else base
    }

    /** A ride's controls: what a press does on it. Slide and throw do nothing while riding. */
    private fun rideControls(kind: RideKind, pressed: Boolean, released: Boolean) {
        val p = player
        if (dashTicks > 0) dashTicks--
        if (dashCooldown > 0) dashCooldown--
        if (rideLanding) return // coming down to land: the controls are off
        when (kind) {
            RideKind.GLIDER -> Unit // holding is read by [rideVertical]
            RideKind.CART, RideKind.BOARD -> {
                if (p.onGround) p.coyote = Config.COYOTE_TICKS else if (p.coyote > 0) p.coyote--
                if (pressed) p.buffer = Config.BUFFER_TICKS else if (p.buffer > 0) p.buffer--
                if (p.buffer > 0 && p.coyote > 0) {
                    p.vy = if (kind == RideKind.CART) Config.CART_JUMP else Config.JUMP_VELOCITY
                    p.onGround = false
                    p.coyote = 0
                    p.buffer = 0
                    _events += GameEvent.JUMP
                } else if (kind == RideKind.BOARD && pressed && !p.onGround && p.coyote == 0 && flipTicks == 0) {
                    // A press in the air flips the board (one at a time; another may follow once it is round).
                    flipTicks = 1
                    p.buffer = 0
                    _events += GameEvent.FLIP
                }
                // The board's jump is cut short by letting go, like a run's; the cart's is always the same.
                if (kind == RideKind.BOARD && released && p.vy > 0f) p.vy *= Config.JUMP_CUT
            }
            RideKind.BUBBLE -> if (pressed && dashCooldown == 0) {
                dashTicks = Config.BUBBLE_DASH_TICKS
                dashCooldown = Config.BUBBLE_DASH_TICKS + Config.BUBBLE_DASH_COOLDOWN
                _events += GameEvent.DODGE
            }
        }
    }

    /**
     * A ride's vertical speed this tick. Only the ride's own physics: a glider (like every ride)
     * ignores updrafts, as it ignores springs and speed strips; content tests keep those out of
     * ride sections so none sits there looking as if it should act.
     */
    private fun rideVertical(kind: RideKind, held: Boolean) {
        val p = player
        p.vy = when (kind) {
            RideKind.GLIDER -> when {
                rideLanding -> -Config.GLIDER_LAND_SINK
                held -> min(p.vy + Config.GLIDER_LIFT, Config.GLIDER_MAX_RISE)
                else -> max(p.vy - Config.GLIDER_SINK_ACCEL, -Config.GLIDER_MAX_SINK)
            }
            RideKind.BUBBLE -> if (rideLanding) -Config.BUBBLE_LAND_SINK else Config.BUBBLE_RISE
            RideKind.CART, RideKind.BOARD -> max(p.vy - Config.GRAVITY, -Config.MAX_FALL_SPEED)
        }
        if (kind == RideKind.BOARD && flipTicks > 0 && !p.onGround) {
            flipTicks++
            if (flipTicks > Config.FLIP_TICKS) {
                flipTicks = 0
                airFlips++
            }
        }
    }

    /** After moving: a flyer can't leave the top of the level, and a board pays its landed flips. */
    private fun afterRideMove(kind: RideKind) {
        val p = player
        val top = Config.VIEW_ROWS * Config.TILE - p.height
        if (kind.flies && p.y > top) {
            p.y = top
            p.vy = min(p.vy, 0f)
        }
        if (kind == RideKind.BOARD && p.onGround && GameEvent.LANDED in _events) {
            // Paid only on a section's first paying ride (see [paidRides]), and at most FLIP_MAX_PAID a jump.
            if (flipTicks == 0 && airFlips > 0 && flipsPay) {
                val paid = min(airFlips, Config.FLIP_MAX_PAID)
                flips += paid
                coinsCollected += paid * Config.FLIP_COINS
                paidRides += rideFrom
                _events += GameEvent.TRICK
                spot(GameEvent.TRICK, p.centerX, p.y + p.height)
            }
            // Landed mid-flip: a wobble, no coins (and no harm).
            flipTicks = 0
            airFlips = 0
        }
    }

    /** Rides start when you run past their marker; past the end, they come down and you step off on the ground. */
    private fun updateRides(xBefore: Float) {
        val x = player.x
        if (ride != null && !rideLanding && x >= rideTo) rideLanding = true
        if (ride != null && rideLanding && player.onGround) dismount()
        // By index: this runs every tick (#61).
        val rides = level.rides
        for (i in 0 until rides.size) {
            val r = rides[i]
            if (r.from > x) break
            if (xBefore < r.from && x >= r.from) mount(r)
        }
    }

    /** On [r]'s vehicle; [announce] is false for a re-mount on coming back (no MOUNT sound or burst then). */
    private fun mount(r: RideSection, announce: Boolean = true) {
        val p = player
        // A glider takes over at its own climb or sink: a jump (or spring) carried into it doesn't keep soaring.
        if (r.kind == RideKind.GLIDER) p.vy = p.vy.coerceIn(-Config.GLIDER_MAX_SINK, Config.GLIDER_MAX_RISE)
        ride = r.kind
        rideFrom = r.from
        rideTo = r.to
        rideLanding = false
        flipTicks = 0
        airFlips = 0
        flipsPay = r.from !in paidRides
        dashTicks = 0
        dashCooldown = 0
        p.sliding = false
        p.slideTicks = 0
        p.buffer = 0
        p.drift = 0f
        p.sink = 0
        p.bounced = false
        dashLeft = 0
        ownJump = false
        jetTicks = 0
        // Mega and a rocket change how he moves, which a vehicle ignores ([ridesIgnore]): getting on ends
        // either (with the usual short blink), so neither carries on, unseen, under the ride's own physics.
        if (megaTicks > 0 || rocketTicks > 0) {
            megaTicks = 0
            rocketTicks = 0
            powerEnded()
        }
        if (announce) _events += GameEvent.MOUNT
    }

    private fun dismount() {
        ride = null
        rideLanding = false
        flipTicks = 0
        airFlips = 0
        flipsPay = true
        dashTicks = 0
        dashCooldown = 0
        player.buffer = 0
        player.airJumpUsed = false
        _events += GameEvent.DISMOUNT
    }

    /** Coming back at [x] (a respawn, a practice start): off any ride, and back on the one [x] is inside. */
    private fun resetRides(x: Float) {
        ride = null
        rideLanding = false
        flipTicks = 0
        airFlips = 0
        flipsPay = true
        dashTicks = 0
        dashCooldown = 0
        level.rideAt(x)?.let { mount(it, announce = false) }
    }

    /** Floods and chases start when you run past their marker and stop when you run past their end. */
    private fun updateSections(xBefore: Float) {
        val x = player.x
        // Out of a water section (not just bobbing out at its surface): the double jump is his again, to steer the landing.
        if (level.wet && level.waterAt(xBefore + Config.PLAYER_W / 2) && !level.waterAt(player.centerX)) player.airJumpUsed = false
        if (floodTick >= 0 && xBefore < floodTo && x >= floodTo) floodTick = -1
        if (chasing && xBefore < chaseTo && x >= chaseTo) chasing = false
        val sections = level.sections
        for (i in 0 until sections.size) {
            val s = sections[i]
            if (s.from > x) break
            if (xBefore < s.from && x >= s.from) startSection(s, x)
        }
        if (chasing) chaseX += pace() + Config.CHASE_GAIN
    }

    private fun startSection(s: Section, x: Float) {
        when (s.kind) {
            SectionKind.FLOOD -> {
                floodTick = tick
                floodFrom = s.from
                floodTo = s.to
            }
            SectionKind.CHASE -> {
                chasing = true
                chaseX = x - Config.CHASE_START_GAP
                chaseTo = s.to
            }
            SectionKind.DARK -> Unit // drawn by the app; nothing to play
            SectionKind.WATER -> Unit // where it is decides [swimming]: nothing starts
        }
    }

    /** Coming back at [x]: floods and chases stop, and any section [x] is inside starts afresh. */
    private fun resetSections(x: Float) {
        floodTick = -1
        chasing = false
        val sections = level.sections
        for (i in 0 until sections.size) if (x in sections[i]) startSection(sections[i], x)
    }

    /** The flood's water is over the player's feet (by more than [Config.FLOOD_GRACE]). */
    private fun touchesFlood() = floodTick >= 0 && player.y + Config.FLOOD_GRACE < floodTop

    /** A meteor hitting the ground in view this tick (batch 38): a thud (looks and sound only; [Motion] has its beat). */
    private fun meteorsLand(nearby: List<Entity>) {
        val p = player
        for (i in 0 until nearby.size) {
            val e = nearby[i]
            if (e.kind != EntityKind.METEOR || abs(e.x - p.x) > METEOR_HEARD || !hazardStep) continue
            if (Motion.meteorBeat(e, hazardTick) == Config.METEOR_PERIOD - Config.METEOR_IMPACT_TICKS) {
                _events += GameEvent.METEOR
                spot(GameEvent.METEOR, e.x + Config.TILE / 2, e.y)
            }
        }
    }

    private fun moveRocks(nearby: List<Entity>, runSpeed: Float) {
        val p = player
        for (i in 0 until nearby.size) {
            val e = nearby[i]
            if (e.kind != EntityKind.ROCK) continue
            var rock = rocks[e.id]
            if (rock == null) {
                // Fall when the player is ROCK_LEAD_TICKS away at their real speed (boost, wind and ice included).
                if (e.x - p.x > Config.ROCK_LEAD_TICKS * runSpeed || e.x + Config.TILE < p.x) continue
                rock = Rock(e.y)
                rocks[e.id] = rock
                _events += GameEvent.ROCK_FALL
            }
            if (rock.gone || rock.landed) continue
            rock.vy = max(rock.vy - Config.ROCK_GRAVITY, -Config.ROCK_MAX_FALL)
            val inset = (Config.TILE - Config.ROCK_SIZE) / 2f
            val bottom = rock.y + inset + rock.vy
            val r = Level.row(bottom)
            var hitGround = false
            for (c in Level.col(e.x + inset)..Level.col(e.x + inset + Config.ROCK_SIZE - EPS)) if (tileAt(c, r).standable) { hitGround = true; break }
            if (hitGround) {
                // Rest on the ground: from now on it's something to jump over.
                rock.y = (r + 1) * Config.TILE - inset
                rock.vy = 0f
                rock.landed = true
            } else {
                rock.y += rock.vy
                if (rock.y < Config.FALL_DEATH_Y) rock.gone = true
            }
        }
    }

    /** Divers start their swoop, shooters fire, enemy shots fly. */
    private fun moveEnemies(nearby: List<Entity>, runSpeed: Float) {
        val p = player
        // By index, and the shots below too, removing in place as their iterator did (#61).
        for (i in 0 until nearby.size) {
            val e = nearby[i]
            if (!e.kind.enemy || defeated[e.id]) continue
            when (e.kind) {
                EntityKind.DIVER -> if (e.id !in diveStart && e.x - p.x <= Config.DIVER_LEAD_TICKS * runSpeed && e.x + Config.TILE > p.x) {
                    diveStart[e.id] = hazardTick
                    _events += GameEvent.DIVE
                }
                EntityKind.SQUIRREL, EntityKind.CANNON -> {
                    val ahead = e.x - (p.x + Config.PLAYER_W)
                    if (ahead > Config.TILE && ahead < Config.SHOT_RANGE && hazardStep && Motion.fires(e, hazardTick)) {
                        _enemyShots += if (e.kind == EntityKind.SQUIRREL) {
                            EnemyShot(e.kind, e.x - Config.ACORN_SIZE, e.y, -Config.ACORN_SPEED, Config.ACORN_SIZE)
                        } else {
                            EnemyShot(e.kind, e.x - Config.CANNONBALL_SIZE, e.y + Config.CANNONBALL_HEIGHT, -Config.CANNONBALL_SPEED, Config.CANNONBALL_SIZE)
                        }
                        _events += GameEvent.SHOT
                    }
                }
                // A toy-soldier drummer (batch 39) fires a slow cork at head height on its drumbeat.
                EntityKind.DRUMMER -> {
                    val ahead = e.x - (p.x + Config.PLAYER_W)
                    if (ahead > Config.TILE && ahead < Config.SHOT_RANGE && hazardStep && Motion.drummerFires(e, hazardTick)) {
                        _enemyShots += EnemyShot(e.kind, e.x - Config.CORK_SIZE, e.y + Config.CANNONBALL_HEIGHT, -Config.CORK_SPEED, Config.CORK_SIZE)
                        _events += GameEvent.SHOT
                    }
                }
                else -> Unit
            }
        }
        var k = 0
        while (k < _enemyShots.size) {
            val s = _enemyShots[k]
            if (s.beam) {
                // The UFO's tractor beam stays where it was marked: its ring, the beam, gone.
                s.travelled += 1f
                if (Motion.beamPhase(s) == Motion.Beam.OVER || s.x + s.size < p.x - Config.CULL_SHOTS) _enemyShots.removeAt(k) else k++
                continue
            }
            if (s.strike) {
                // A storm eagle's strike stays where it was marked: warning, bolt, crackle, gone.
                s.travelled += 1f
                if (Motion.strikePhase(s) == Motion.Strike.OVER || s.x + s.size < p.x - Config.CULL_SHOTS) _enemyShots.removeAt(k) else k++
                continue
            }
            if (s.falling) {
                // A bone falls like a rock, then lies where it lands; a fireball arcs on along the run
                // as it falls, then burns where it lands. Either is lost down a pit or into lava.
                val fire = s.kind == EntityKind.PHOENIX
                // A crab's coral chunk arcs like a fireball, then lies where it lands like a bone.
                val coral = s.kind == EntityKind.CRAB
                // A UFO's probe sinks slowly in the Moon's low gravity, then lies there like a bone.
                val g = when {
                    fire -> Config.FIRE_GRAVITY
                    coral -> Config.CORAL_GRAVITY
                    s.kind == EntityKind.UFO -> Config.PROBE_GRAVITY
                    else -> Config.ROCK_GRAVITY
                }
                Motion.fall(s, g) { x, r ->
                    var on = false
                    for (c in Level.col(x)..Level.col(x + s.size - EPS)) if (tileAt(c, r).standable) on = true
                    on
                }
                if ((fire || coral) && !s.falling) s.vx = 0f // landed: it burns (or lies) where it is
                if (s.y < Config.FALL_DEATH_Y || s.x + s.size < p.x - Config.CULL_SHOTS) _enemyShots.removeAt(k) else k++
                continue
            }
            if (s.rolling) {
                // The Crow King's gear-saw (batch 39) rolls at you along the ground, bouncing.
                s.x += s.vx
                s.travelled += abs(s.vx)
                s.y = Motion.gearSawY(s.travelled)
                if (s.travelled > Config.SHOT_RANGE * 1.5f || s.x + s.size < p.x - Config.CULL_SHOTS) _enemyShots.removeAt(k) else k++
                continue
            }
            if (s.burning) {
                // A fireball on the ground burns a while, then goes out.
                s.travelled += 1f
                if (s.travelled > Config.FIRE_BURN_TICKS || s.x + s.size < p.x - Config.CULL_SHOTS) _enemyShots.removeAt(k) else k++
                continue
            }
            s.x += s.vx
            s.travelled += abs(s.vx)
            // Its box ([EnemyShot.box]) is x, y, size by size.
            val hitsWall = tileAt(Level.col(s.x), Level.row(s.y + s.size / 2)).solid
            // A drummer's cork (batch 39) rolls off the end of its ledge and is gone: it only ever flies over the drummer's own ground.
            val offLedge = s.kind == EntityKind.DRUMMER && !tileAt(Level.col(s.x + s.size / 2), Level.row(s.y - Config.CANNONBALL_HEIGHT) - 1).standable
            if (hitsWall || offLedge || s.travelled > Config.SHOT_RANGE * 1.5f || s.x + s.size < p.x - Config.CULL_SHOTS) _enemyShots.removeAt(k) else k++
        }
    }

    /** Wakes a boss you come near; a boss in its fight fires on its beat. */
    private fun moveBoss(nearby: List<Entity>, runSpeed: Float) {
        val p = player
        if (bossId < 0) {
            var e: Entity? = null
            for (i in 0 until nearby.size) {
                val n = nearby[i]
                if (n.kind.boss && !defeated[n.id] && p.centerX + Config.BOSS_LEAD >= n.x + Config.TILE / 2) { e = n; break }
            }
            if (e == null) return
            bossId = e.id
            bossStart = hazardTick
            // A fight in phases (batch 39) starts again in the phase it reached, that phase's hearts full.
            val pattern = Motion.pattern(e.kind)
            bossPhase = if (pattern.phases.isEmpty()) 0 else phaseReached
            bossStaggerAt = -1
            bossHp = Motion.phaseOf(pattern, bossPhase).hp
            bossHitTick = Int.MIN_VALUE / 2
            _events += GameEvent.BOSS_START
        }
        // A beat fires once: not again on a tick a bell's slow holds the clock still.
        if (!hazardStep) return
        val e = level.entities[bossId]
        val shots = Motion.shotsAt(Motion.pattern(e.kind), bossPhase, bossStaggerAt, hazardTick - bossStart)
        if (shots.isEmpty()) return
        val box = bossBoxInto(e, bossScratch)
        for (i in 0 until shots.size) {
            val s = shots[i]
            // The Crow King's old foes' attacks are made as theirs: they fly, land and burn exactly as they always did.
            val kind = Motion.shotKind(e.kind, s)
            _enemyShots += when (s) {
                Motion.BossShot.HIGH -> EnemyShot(kind, box.x - Config.CANNONBALL_SIZE, 2 * Config.TILE + Config.CANNONBALL_HEIGHT, -Config.BOSS_SHOT_SPEED, Config.CANNONBALL_SIZE)
                Motion.BossShot.LOW -> EnemyShot(kind, box.x - Config.ACORN_SIZE, 2 * Config.TILE, -Config.BOSS_SHOT_SPEED, Config.ACORN_SIZE)
                // Straight down from under it: it lands about BOSS_LEAD ahead of you and lies there.
                Motion.BossShot.DROP -> EnemyShot(kind, box.x + (box.w - Config.BONE_SIZE) / 2, max(box.y, 2 * Config.TILE), 0f, Config.BONE_SIZE, falling = true)
                // Thrown up and forward from under it: it arcs down ahead of you and burns there.
                Motion.BossShot.ARC, Motion.BossShot.ARC_FAR -> EnemyShot(
                    kind, Motion.fireStartX(box), Motion.fireStartY(box), Motion.fireVx(s), Config.FIRE_SIZE,
                    vy = Config.FIRE_VY, falling = true,
                )
                // A spot marked far ahead on the ground, struck later: it stays where it is.
                Motion.BossShot.STRIKE_NEAR, Motion.BossShot.STRIKE_MID, Motion.BossShot.STRIKE_FAR -> {
                    // Far enough ahead at the speed you run now (a speed strip or wind included).
                    val x = Motion.strikeX(s, p.centerX, runSpeed)
                    EnemyShot(kind, x, strikeGround(x + Config.STRIKE_W / 2), 0f, Config.STRIKE_W, delay = Motion.strikeWarn(s))
                }
                // A sonic ring, screeched at you from in front of it: slow, a ring's width.
                Motion.BossShot.RING, Motion.BossShot.RING_LOW ->
                    EnemyShot(kind, box.x - Config.RING_SIZE, Motion.ringY(s), -Config.RING_SPEED, Config.RING_SIZE)
                // The crab's claw snaps and its slow bubbles fly at you from in front of it.
                Motion.BossShot.CLAW_LOW, Motion.BossShot.CLAW_HIGH, Motion.BossShot.BUBBLE -> {
                    val size = Motion.crabShotSize(s)
                    EnemyShot(kind, box.x - size, Motion.crabShotY(s), -Motion.crabShotSpeed(s), size)
                }
                // Tossed up over its shell: it arcs down ahead of you and lies there.
                Motion.BossShot.CORAL -> EnemyShot(
                    kind, Motion.coralStartX(box), Motion.coralStartY(box), Config.CORAL_VX, Config.CORAL_SIZE,
                    vy = Config.CORAL_VY, falling = true,
                )
                // The UFO's (batch 38): a beam marked ahead on the ground (it stays where it is), a
                // probe dropped from its hatch (it sinks and lies there), a slow ray at head height.
                Motion.BossShot.BEAM -> {
                    val x = Motion.beamX(p.centerX)
                    EnemyShot(kind, x, strikeGround(x + Config.BEAM_W / 2), 0f, Config.BEAM_W, delay = Config.BEAM_TELL_TICKS)
                }
                Motion.BossShot.PROBE -> EnemyShot(kind, Motion.probeStartX(box), Motion.probeStartY(box), 0f, Config.PROBE_SIZE, falling = true)
                Motion.BossShot.RAY -> EnemyShot(kind, box.x - Config.RAY_SIZE, Motion.RAY_Y, -Config.RAY_SPEED, Config.RAY_SIZE)
                // The Crow King's own (batch 39): a gear-saw rolled at you along the ground, a spinning gear at head height.
                Motion.BossShot.GEAR_SAW ->
                    EnemyShot(kind, box.x - Config.GEAR_SAW_SIZE, Motion.gearSawY(0f), -Config.GEAR_SAW_SPEED, Config.GEAR_SAW_SIZE, rolling = true)
                Motion.BossShot.GEAR_SPIN -> EnemyShot(kind, box.x - Config.GEAR_SPIN_SIZE, Motion.GEAR_SPIN_Y, -Config.GEAR_SPIN_SPEED, Config.GEAR_SPIN_SIZE)
            }
        }
        _events += GameEvent.SHOT
    }

    /**
     * Where lightning coming down at [x] hits: the top of the highest thing standable there, or
     * [Config.FALL_DEATH_Y] (under the level) over a pit, where it is lost.
     */
    private fun strikeGround(x: Float): Float {
        val c = Level.col(x)
        for (r in Config.VIEW_ROWS - 1 downTo 0) if (tileAt(c, r).standable) return (r + 1) * Config.TILE
        return Config.FALL_DEATH_Y
    }

    /** A seed hit the boss: it loses a heart unless it is still flashing. The last one defeats it. */
    private fun hitBoss(e: Entity) {
        if (bossFlashing || bossStaggering || bossGuarding) return
        bossHp--
        bossHitTick = tick
        val box = bossBoxInto(e, bossScratch)
        if (bossHp > 0) {
            _events += GameEvent.BOSS_HIT
            spot(GameEvent.BOSS_HIT, box.x + box.w / 2, box.y + box.h / 2)
            return
        }
        val pattern = Motion.pattern(e.kind)
        if (bossPhase < pattern.phases.size - 1) {
            // A phase beaten (batch 39): he staggers into the next, its hearts full, and it is the checkpoint now.
            bossStaggerAt = hazardTick - bossStart
            bossPhase++
            phaseReached = max(phaseReached, bossPhase)
            bossHp = pattern.phases[bossPhase].hp
            _events += GameEvent.BOSS_HIT
            _events += GameEvent.BOSS_PHASE
            spot(GameEvent.BOSS_PHASE, box.x + box.w / 2, box.y + box.h / 2)
            return
        }
        defeated.set(e.id)
        bossesDefeated++
        bossId = -1
        gateOpen = noBossLeft()
        _events += GameEvent.BOSS_DEFEATED
        spot(GameEvent.BOSS_DEFEATED, box.x + box.w / 2, box.y + box.h / 2)
        // Issue #190: its shots burst with it (flying, falling or lying), so the win is safe.
        for (i in 0 until _enemyShots.size) _enemyShots[i].let { s -> spot(GameEvent.DEFEAT, s.x + s.size / 2, s.y + s.size / 2) }
        _enemyShots.clear()
    }

    /** Every boss of the level is defeated (by index: no iterator, #61). */
    private fun noBossLeft(): Boolean {
        val entities = level.entities
        for (i in 0 until entities.size) if (entities[i].kind.boss && !defeated[entities[i].id]) return false
        return true
    }

    /** Touching a boss hurts (it can't be stomped: only seeds hurt it). */
    private fun touchesBoss(): Boolean {
        val e = boss ?: return false
        val box = bossBoxInto(e, bossScratch)
        val i = Config.HAZARD_INSET
        return playerOverlaps(box.x + i, box.y + i, box.w - 2 * i, box.h - 2 * i)
    }

    // The player's box in the checks below is his x, y, [Config.PLAYER_W] and height, as [Player.box],
    // and each thing's box is its four numbers: the same sums as the boxes, with none made (#61). By
    // index too, every tick: no iterator.
    private fun touchesEnemy(nearby: List<Entity>): Boolean {
        val p = player
        val i = Config.HAZARD_INSET
        for (k in 0 until nearby.size) {
            val e = nearby[k]
            if (!e.kind.enemy || defeated[e.id] || !enemyActive(e)) continue
            val box = enemyBoxInto(e, enemyScratch)
            if (playerOverlaps(box.x + i, box.y + i, box.w - 2 * i, box.h - 2 * i)) return true
        }
        for (k in 0 until _enemyShots.size) {
            val s = _enemyShots[k]
            if (s.strike) {
                if (Motion.strikeHurts(s, p.x, p.y, Config.PLAYER_W, p.height)) return true
                continue
            }
            if (s.beam) continue // a tractor beam drags; it never hurts
            // Its box ([EnemyShot.box]: x, y, size by size), 1 in from each edge.
            if (playerOverlaps(s.x + 1f, s.y + 1f, s.size - 2f, s.size - 2f)) return true
        }
        return false
    }

    /** Does the player touch a saw, crusher, mace or rock? */
    private fun touchesObstacle(nearby: List<Entity>): Boolean {
        val i = Config.HAZARD_INSET
        for (k in 0 until nearby.size) {
            val e = nearby[k]
            val hit = when (e.kind) {
                // A saw's centre ([Motion.sawCenter]) and a mace's ball ([Motion.maceBall]), a coordinate at a time.
                EntityKind.SAW, EntityKind.SAW_MOVING -> circleHits(e.x + Config.TILE / 2, Motion.sawCenterY(e, hazardTick), Config.SAW_RADIUS)
                EntityKind.MACE -> circleHits(Motion.maceBallX(e, hazardTick), Motion.maceBallY(e, hazardTick), Config.MACE_RADIUS)
                // [Motion.crusherBox]: x, its bottom, its width, a tile high.
                EntityKind.CRUSHER -> playerOverlaps(e.x + i, Motion.crusherY(e, hazardTick) + i, e.width - 2 * i, Config.TILE - 2 * i)
                EntityKind.ROCK -> {
                    val rock = rocks[e.id]
                    val y = rock?.y ?: e.y
                    val inset = (Config.TILE - Config.ROCK_SIZE) / 2f
                    rock?.gone != true && playerOverlaps(e.x + inset, y + inset, Config.ROCK_SIZE, Config.ROCK_SIZE)
                }
                EntityKind.TUMBLEWEED -> !tumbleGone(e) && rollStartTick(e).let { start ->
                    // [tumbleBox], a coordinate at a time.
                    playerOverlaps(
                        Motion.tumbleX(e, hazardTick, start) + i, Motion.tumbleY(e, hazardTick, start) + i,
                        Config.TUMBLE_SIZE - 2 * i, Config.TUMBLE_SIZE - 2 * i,
                    )
                }
                // Only its flame hurts: the sputter before it is the warning.
                EntityKind.FIRE_SPOUT -> Motion.spoutState(e, hazardTick) == Motion.Spout.FLAME &&
                    playerOverlaps(Motion.spoutFlameX(e) + i, e.y, Config.SPOUT_W - 2 * i, Config.SPOUT_HEIGHT - i)
                // Only the bolt hurts, from the ground up to its cloud: the glow before it is the warning.
                EntityKind.LIGHTNING -> Motion.lightningState(e, hazardTick) == Motion.Lightning.STRIKE &&
                    playerOverlaps(Motion.lightningBoltX(e) + i, e.y, Config.LIGHTNING_W - 2 * i, Config.LIGHTNING_HEIGHT - i)
                // Likewise only a chimney's puff of soot: its wisps before it are the tell.
                EntityKind.SMOKE -> Motion.smokeState(e, hazardTick) == Motion.Spout.FLAME &&
                    playerOverlaps(Motion.smokeX(e) + i, e.y, Config.SMOKE_W - 2 * i, Config.SMOKE_HEIGHT - i)
                // And only a meteor's impact: its growing shadow while it falls is the warning.
                EntityKind.METEOR -> Motion.meteorState(e, hazardTick) == Motion.Meteor.IMPACT &&
                    playerOverlaps(Motion.meteorX(e) + i, e.y, Config.METEOR_W - 2 * i, Config.METEOR_HEIGHT - i)
                // A piston (batch 39) only while it is shot out: its steam before is the warning.
                EntityKind.PISTON -> Motion.pistonState(e, hazardTick) == Motion.Spout.FLAME &&
                    playerOverlaps(Motion.pistonX(e) + i, Motion.pistonY(e, pistonFromCeiling(e)) + i, Config.PISTON_W - 2 * i, Config.PISTON_REACH - 2 * i)
                else -> false
            }
            if (hit) return true
        }
        return false
    }

    /** Does the circle at [cx], [cy] of radius [r] (less [Config.HAZARD_INSET]) touch the player's box? */
    private fun circleHits(cx: Float, cy: Float, r: Float): Boolean {
        val p = player
        val nx = cx.coerceIn(p.x, p.x + Config.PLAYER_W)
        val ny = cy.coerceIn(p.y, p.y + p.height)
        val dx = cx - nx
        val dy = cy - ny
        val rr = r - Config.HAZARD_INSET
        return dx * dx + dy * dy < rr * rr
    }

    /** Does the player's box ([Player.box]) overlap the box at [x], [y], [w] wide and [h] high? No box made. */
    private fun playerOverlaps(x: Float, y: Float, w: Float, h: Float): Boolean {
        val p = player
        return Box.overlaps(p.x, p.y, Config.PLAYER_W, p.height, x, y, w, h)
    }

    /** Does the player's box touch a [kind] tile? */
    private fun playerTouches(kind: Tile): Boolean = touchesTile(player.x, player.y, Config.PLAYER_W, player.height, kind)

    /** Are the feet of the box at [x], [y] ([w] by [h]) sunk into lava, [Config.LAVA_SURFACE] or more under its top? */
    private fun inLava(x: Float, y: Float, w: Float, h: Float): Boolean {
        for (c in Level.col(x + EPS)..Level.col(x + w - EPS)) {
            for (r in Level.row(y + EPS)..Level.row(y + h - EPS)) {
                if (tileAt(c, r) == Tile.LAVA && y < (r + 1) * Config.TILE - Config.LAVA_SURFACE) return true
            }
        }
        return false
    }

    private fun touchesTile(x: Float, y: Float, w: Float, h: Float, kind: Tile): Boolean {
        for (c in Level.col(x + EPS)..Level.col(x + w - EPS)) {
            for (r in Level.row(y + EPS)..Level.row(y + h - EPS)) if (tileAt(c, r) == kind) return true
        }
        return false
    }

    /** [enemyBox] into [into]: nothing made (#61). */
    private fun enemyBoxInto(e: Entity, into: MutableBox): MutableBox =
        Motion.enemyBox(e, hazardTick, diveStart.get(e.id, Motion.NO_START), into)

    /** [bossBox] into [into], as [bossBox] with a box does it. */
    private fun bossBoxInto(e: Entity, into: MutableBox): MutableBox = bossBox(e, into)

    private fun moveSeeds(nearby: List<Entity>) {
        // By index, removing in place as the iterator did (#61: no iterator a tick).
        var k = 0
        while (k < _seedsInFlight.size) {
            val s = _seedsInFlight[k]
            s.x += s.vx
            s.travelled += abs(s.vx)
            var gone = s.travelled > Config.SEED_RANGE
            // The seed's box ([Seed.box]), filled in place.
            val b = seedScratch.set(s.x, s.y, Config.SEED_SIZE, Config.SEED_SIZE)
            var hitEnemy = false
            boss?.let { e ->
                if (bossBoxInto(e, bossScratch).let { b.overlaps(it.x, it.y, it.w, it.h) }) {
                    hitEnemy = true
                    gone = true
                    hitBoss(e)
                }
            }
            for (j in 0 until nearby.size) {
                val e = nearby[j]
                if (hitEnemy || !e.kind.enemy || defeated[e.id] || !enemyActive(e) || !enemyBoxInto(e, enemyScratch).let { b.overlaps(it.x, it.y, it.w, it.h) }) continue
                hitEnemy = true // cannons are armoured: the seed just stops
                gone = true
                if (e.kind.defeatable) defeat(e)
            }
            // A bell (batch 39) rings when a seed meets it (one resting after a ring just stops the seed).
            // Its box is [Motion.bellBox]'s, and the King's bell's [Motion.kingBellBox]'s, a number at a time.
            if (!hitEnemy) for (j in 0 until nearby.size) {
                val e = nearby[j]
                if (e.kind != EntityKind.BELL || !b.overlaps(e.x + 2f, e.y - Config.BELL_ROPE, Config.TILE - 4f, Config.TILE - 1f + Config.BELL_ROPE)) continue
                hitEnemy = true
                gone = true
                ring(e.id, e.x + Config.TILE / 2, e.y + Config.TILE / 2)
            }
            // The Crow King's phase-3 bell, hung over his arena ahead of you.
            if (!hitEnemy && kingBellUp && b.overlaps(Motion.kingBellX(player.centerX), Config.KING_BELL_Y, Config.KING_BELL_SIZE, Config.KING_BELL_SIZE)) {
                hitEnemy = true
                gone = true
                ring(bossId, Motion.kingBellX(player.centerX) + Config.KING_BELL_SIZE / 2, Config.KING_BELL_Y + Config.KING_BELL_SIZE / 2)
            }
            if (!hitEnemy) for (c in Level.col(b.x)..Level.col(b.right - EPS)) {
                for (r in Level.row(b.y)..Level.row(b.top - EPS)) {
                    when (tileAt(c, r)) {
                        Tile.BREAKABLE -> {
                            crumble(c, r)
                            _events += GameEvent.BREAK
                            spot(GameEvent.BREAK, (c + 0.5f) * Config.TILE, (r + 0.5f) * Config.TILE)
                            gone = true
                        }
                        Tile.SOLID, Tile.ICE, Tile.QUICKSAND, Tile.RAMPART, Tile.CHIMNEY, Tile.CONVEYOR_BACK, Tile.CONVEYOR_FORWARD -> gone = true
                        else -> Unit
                    }
                }
            }
            if (gone) _seedsInFlight.removeAt(k) else k++
        }
    }

    /** Bell [id] is rung (unless it is resting after its last ring): every hazard runs at half speed for [Config.BELL_SLOW_TICKS]. */
    private fun ring(id: Int, x: Float, y: Float) {
        if (bellResting(id)) return
        bellRung[id] = tick
        slowTicks = Config.BELL_SLOW_TICKS
        _events += GameEvent.BELL
        spot(GameEvent.BELL, x, y)
    }

    /**
     * A seed crumbles the whole connected breakable block it hits (up to [MAX_CRUMBLE] tiles). The
     * tiles to look at wait in [crumbleTodo], first in first out, as plain ints (#61: no boxed queue).
     */
    private fun crumble(col: Int, row: Int) {
        var head = 0
        var tail = crumbleTodo(0, key(col, row))
        var count = 0
        while (head < tail && count < MAX_CRUMBLE) {
            val k = crumbleTodo[head++]
            val c = k / Config.VIEW_ROWS
            val r = k % Config.VIEW_ROWS
            if (broken[k] || level.tile(c, r) != Tile.BREAKABLE) continue
            broken.set(k)
            count++
            if (r + 1 < Config.VIEW_ROWS) tail = crumbleTodo(tail, key(c, r + 1))
            if (r > 0) tail = crumbleTodo(tail, key(c, r - 1))
            tail = crumbleTodo(tail, key(c + 1, r))
            if (c > 0) tail = crumbleTodo(tail, key(c - 1, r))
        }
    }

    /** Puts [k] at [tail] of [crumbleTodo] (growing it when full); returns the new tail. */
    private fun crumbleTodo(tail: Int, k: Int): Int {
        if (tail == crumbleTodo.size) crumbleTodo = crumbleTodo.copyOf(crumbleTodo.size * 2)
        crumbleTodo[tail] = k
        return tail + 1
    }

    /** Does the box at [x], [y] ([w] by [h]) touch anything solid? */
    private fun boxHitsSolid(x: Float, y: Float, w: Float, h: Float): Boolean {
        for (c in Level.col(x + EPS)..Level.col(x + w - EPS)) {
            for (r in Level.row(y + EPS)..Level.row(y + h - EPS)) {
                if (tileAt(c, r).solid) return true
            }
        }
        return false
    }

    /** Does the box at [x], [y] ([w] by [h]) touch a spike's or cactus's hurting part? Each is its four numbers: no box made (#61). */
    private fun touchesSpikes(x: Float, y: Float, w: Float, h: Float): Boolean {
        for (c in Level.col(x)..Level.col(x + w - EPS)) {
            for (r in Level.row(y)..Level.row(y + h - EPS)) {
                val sx = c * Config.TILE + Config.SPIKE_INSET_X
                val sw = Config.TILE - 2 * Config.SPIKE_INSET_X
                val hit = when (tileAt(c, r)) {
                    Tile.SPIKE_UP -> Box.overlaps(x, y, w, h, sx, r * Config.TILE, sw, Config.SPIKE_HEIGHT)
                    Tile.SPIKE_DOWN -> Box.overlaps(x, y, w, h, sx, (r + 1) * Config.TILE - Config.SPIKE_HEIGHT, sw, Config.SPIKE_HEIGHT)
                    // A stacked cactus hurts all the way up; only the top one is shorter than its tile.
                    Tile.CACTUS -> Box.overlaps(
                        x, y, w, h,
                        c * Config.TILE + Config.CACTUS_INSET_X, r * Config.TILE, Config.TILE - 2 * Config.CACTUS_INSET_X,
                        if (tileAt(c, r + 1) == Tile.CACTUS) Config.TILE else Config.CACTUS_HEIGHT,
                    )
                    else -> false
                }
                if (hit) return true
            }
        }
        return false
    }

    // ------------------------------------------------------------------ health

    private fun hurt() {
        if (shield) {
            shield = false
            _events += GameEvent.SHIELD_BREAK
            invincibleTicks = Config.INVINCIBLE_TICKS
            return
        }
        hearts--
        heartsLost++
        _events += GameEvent.HURT
        if (hearts <= 0) {
            die(DeathCause.HEARTS)
            return
        }
        invincibleTicks = Config.INVINCIBLE_TICKS
        player.vy = max(player.vy, Config.HURT_BOUNCE)
        ownJump = false
        player.onGround = false
        // A bounce is not a ledge: no coyote ground jump, and no buffered press, from it.
        player.coyote = 0
        player.buffer = 0
    }

    private fun die(cause: DeathCause) {
        updateScore()
        deathCause = cause
        phaseTicks = 0
        _seedsInFlight.clear()
        _events += GameEvent.DIED
        when {
            zen -> {
                // No game over: back on the ground just behind where you fell.
                phase = Phase.RESPAWNING
                deaths++
                checkpointX = safeX
                checkpointY = safeY
            }
            mode == Mode.ENDLESS -> {
                phase = Phase.GAME_OVER
                if (!assist.any && !recordVoid) best = max(best, score) // an assisted run (or a voided one) is no record
            }
            iron -> {
                // One life: the run is over (a fall too empties the heart), and a tap starts the stage again from the start.
                hearts = 0
                phase = Phase.GAME_OVER
                deaths++
            }
            else -> {
                phase = Phase.RESPAWNING
                deaths++
            }
        }
    }

    /**
     * Zen: remembers where the player stands on firm ground (not a platform, a crumbling or
     * breakable tile) with [SAFE_AHEAD] tiles of the same kind of ground ahead and open air above
     * it, so a respawn there has room to run before the next edge.
     */
    private fun noteSafeSpot() {
        val p = player
        if (!p.onGround || p.platform >= 0 || p.sliding) return
        val row = Level.row(p.y - EPS)
        if (row < 0) return
        for (c in Level.col(p.x + EPS)..Level.col(p.x + Config.PLAYER_W - EPS) + SAFE_AHEAD) {
            val t = tileAt(c, row)
            if (t != Tile.SOLID && t != Tile.ONEWAY && t != Tile.RAMPART) return
            for (r in row + 1..minOf(row + 2, Config.VIEW_ROWS - 1)) if (tileAt(c, r) != Tile.EMPTY) return
        }
        safeX = p.x
        safeY = p.y
    }

    private fun respawn() {
        placePlayer(checkpointX, checkpointY)
        stuckTicks = 0
        hearts = maxHearts
        rocks.clear()
        crumbleStart.clear() // the level is as it was: bridges are back
        diveStart.clear()
        rollStart.clear() // tumbleweeds are back in their cells
        _enemyShots.clear()
        // A boss not yet beaten waits at its spot again, at full strength (the Crow King in the phase he reached).
        bossId = -1
        bossPhase = 0
        bossStaggerAt = -1
        // A bell's slow ends and every bell can ring again (the hazard clock stays where it is: nothing jumps).
        slowTicks = 0
        bellRung.clear()
        boostTicks = 0
        // The flood drains and the chase falls back: both start afresh (at once, if you come back inside one).
        resetSections(checkpointX)
        // Off the vehicle, and back on it at once if the checkpoint is inside its ride.
        resetRides(checkpointX)
        // A death costs your power-ups.
        shield = false
        magnetTicks = 0
        rapidTicks = 0
        megaTicks = 0
        rocketTicks = 0
        dashLeft = 0
        dashWait = 0
        ownJump = false
        jetTicks = 0
        // Always come back able to throw, so a breakable wall can never strand you; back in a later phase of
        // the Crow King's fight (its checkpoint), with every seed.
        seeds = if (phaseReached > 0) Config.MAX_SEEDS else max(seeds, Config.START_SEEDS)
        // Seed pouches and power-ups past the checkpoint are back, so every retry has the same
        // ammo as the first try (a boss arena could otherwise run dry for good). Coins stay taken.
        val entities = level.entities
        for (i in 0 until entities.size) {
            val e = entities[i]
            if (e.x >= checkpointX - Config.TILE && (e.kind == EntityKind.SEEDS || e.kind.powerUp || e.kind == EntityKind.AIR_BUBBLE || e.kind == EntityKind.FUEL)) taken.clear(e.id)
            // Cuckoos past it are back in their clocks too (batch 39).
            if (e.kind == EntityKind.CUCKOO && e.x >= checkpointX - Config.TILE) defeated.clear(e.id)
        }
        // Worked out afresh next tick. A checkpoint is never in the water, but a Zen respawn at the
        // last safe spot can be on the sea floor inside it: he splashes back in, the same on every replay.
        swimming = false
        invincibleTicks = Config.INVINCIBLE_TICKS
        deathCause = null
        phase = Phase.RUNNING
        _events += GameEvent.RESPAWNED
    }

    private fun finish() {
        updateScore()
        phase = Phase.FINISHED
        if (!assist.any && !recordVoid) best = max(best, score)
        result = StageResult(
            stageId, tick, coinsCollected, bigCoinsCollected, totalBigCoins, heartsLost, deaths, score, assist.any,
            iron = iron, targetTicks = if (mode == Mode.STAGE) TargetTimes.ticksFor(stageId, powerUps.on) else 0, practice = practice, bird = bird,
            featherTier = featherTier, feathers = feathersTaken, feathersHad = if (featherTier > 0) feathersHad else 0,
            totalFeathers = feathers.size, resumed = resumed,
        )
        _events += GameEvent.FINISHED
    }

    // ------------------------------------------------------------------ runs

    private fun startRun() {
        phase = Phase.READY
        tick = 0
        reachedX = 0f
        phaseTicks = 0
        stuckTicks = 0
        speed = if (ramps) Config.RUN_SPEED else stageSpeed
        hearts = maxHearts
        invincibleTicks = 0
        seeds = Config.START_SEEDS
        seedCooldown = 0
        coinsCollected = 0
        bigCoinsCollected = 0
        feathersTaken = 0
        heartsLost = 0
        deaths = 0
        score = 0
        deathCause = null
        result = null
        broken.clear()
        taken.clear()
        crumbleStart.clear()
        rocks.clear()
        boostTicks = 0
        shield = false
        magnetTicks = 0
        rapidTicks = 0
        megaTicks = 0
        rocketTicks = 0
        dashLeft = 0
        dashWait = 0
        ownJump = false
        enemiesDefeated = 0
        defeated.clear()
        diveStart.clear()
        rollStart.clear()
        _enemyShots.clear()
        _seedsInFlight.clear()
        bossId = -1
        bossStart = 0
        bossHp = 0
        bossHitTick = Int.MIN_VALUE / 2
        bossesDefeated = 0
        gateOpen = false
        floodTick = -1
        chasing = false
        swimming = false
        jetTicks = 0
        slowTicks = 0
        clockLag = 0
        bellRung.clear()
        bossPhase = 0
        phaseReached = 0
        bossStaggerAt = -1
        flips = 0
        paidRides.clear()
        val x = 2 * Config.TILE + (Config.TILE - Config.PLAYER_W) / 2f
        val y = level.standingY(2)
        placePlayer(x, y)
        startX = x
        checkpointX = x
        checkpointY = y
        safeX = x
        safeY = y
        zenHits = 0
        level.buildTo(x + Config.BUILD_AHEAD)
        resetRides(x) // after building, so a ride the start is inside is known
    }

    /**
     * Practice: wait at start point [k] instead of the stage's start (0). The player stands at that
     * checkpoint as if he had just respawned there: it and the ones before it are taken, and a
     * flood or chase he stands inside starts afresh. Nothing before it is collected.
     */
    private fun startAt(k: Int) {
        val checkpoints = level.entities.filter { it.kind == EntityKind.CHECKPOINT }.sortedBy { it.x }
        require(k in 0..checkpoints.size) { "start point $k of ${checkpoints.size + 1}" }
        if (k == 0) return
        val e = checkpoints[k - 1]
        for (c in checkpoints) if (c.x <= e.x) taken.set(c.id)
        checkpointX = e.x + (Config.TILE - Config.PLAYER_W) / 2f
        checkpointY = e.y
        placePlayer(checkpointX, checkpointY)
        resetSections(checkpointX)
        level.buildTo(checkpointX + Config.BUILD_AHEAD)
        resetRides(checkpointX)
        _events.clear() // waiting, not playing: a re-mount here is no event of the run
    }

    /**
     * This run, kept to play on from its last checkpoint if the app's process is killed (#246), or
     * null when it can't be: not a plain stage run (Iron has no checkpoints; practice, bonus stages
     * and the credits flight are not kept), already over, or not yet started (nothing to keep).
     */
    fun resumePoint(): ResumePoint? {
        if (mode != Mode.STAGE || iron || practice || bonus || credits) return null
        if (phase == Phase.FINISHED || phase == Phase.GAME_OVER) return null
        if (phase == Phase.READY && !resumed) return null
        val checkpoints = level.entities.filter { it.kind == EntityKind.CHECKPOINT }.sortedBy { it.x }
        val start = checkpoints.indexOfLast { taken[it.id] } + 1
        return ResumePoint(
            stageId, start, level.entities.size, coinsCollected, bigCoinsCollected, heartsLost, deaths, enemiesDefeated,
            featherTier = featherTier, feathers = feathersTaken, slowed = assist.slowed,
            taken = taken.toList(), defeated = defeated.toList(),
            paidRides = level.entities.filter { it.kind.ride == RideKind.BOARD && it.x in paidRides }.map { it.id },
            reached = max(reachedX, player.x).toInt(),
        )
    }

    /**
     * [resume]: waits at [point]'s start point as after a respawn there, with what it had earned.
     * Coins and enemies stay taken and beaten wherever they were; seed pouches, power-ups and
     * cuckoos past the checkpoint are back, as a respawn brings them back. A beaten boss stays
     * beaten, with its points and its gate open, and a board section that paid its flips pays no more.
     */
    private fun playOnFrom(point: ResumePoint) {
        startAt(point.start)
        for (id in point.taken) taken.set(id)
        for (id in point.defeated) defeated.set(id)
        for (id in point.paidRides) paidRides += level.entities[id].x
        // How far the run had got before the kill (#283): the stats count only ground beyond it.
        reachedX = max(player.x, point.reached.toFloat())
        // A ride mounted at the start point (by [startAt] or the run's start) was mounted before the
        // paid sections were known: it pays only if its section hasn't, as after a respawn there.
        if (ride != null) flipsPay = rideFrom !in paidRides
        // As [hitBoss] leaves them: the gate opens once every boss is beaten.
        bossesDefeated = level.entities.count { it.kind.boss && defeated[it.id] }
        gateOpen = bossesDefeated > 0 && level.entities.none { it.kind.boss && !defeated[it.id] }
        val entities = level.entities
        for (i in 0 until entities.size) {
            val e = entities[i]
            if (e.x >= checkpointX - Config.TILE && (e.kind == EntityKind.SEEDS || e.kind.powerUp || e.kind == EntityKind.AIR_BUBBLE || e.kind == EntityKind.FUEL)) taken.clear(e.id)
            if (e.kind == EntityKind.CUCKOO && e.x >= checkpointX - Config.TILE) defeated.clear(e.id)
        }
        coinsCollected = point.coins
        bigCoinsCollected = minOf(point.bigCoins, totalBigCoins)
        heartsLost = point.heartsLost
        deaths = point.deaths
        enemiesDefeated = point.enemies
        // Feathers only of the tier this run looks for, and only ones it doesn't already have.
        if (featherTier > 0 && point.featherTier == featherTier) {
            feathersTaken = point.feathers and ((1 shl feathers.size) - 1) and feathersHad.inv()
        }
        if (point.slowed) markSlowed()
        updateScore()
        _events.clear()
    }

    private fun placePlayer(x: Float, y: Float) {
        player.copyFrom(FRESH_PLAYER) // as a new Player, with none made (#61: a respawn is a tick)
        player.x = x
        player.y = y
        player.onGround = true
        _seedsInFlight.clear()
    }

    private fun updateScore() {
        val earned = coinsCollected * Config.COIN_VALUE + bigCoinsCollected * Config.BIG_COIN_VALUE +
            enemiesDefeated * Config.ENEMY_VALUE + bossesDefeated * Config.BOSS_VALUE
        score = when {
            zen -> 0 // Zen keeps no score
            mode == Mode.STAGE || mode == Mode.REMIX -> earned
            mode == Mode.ENDLESS -> earned + (distance / Config.UNITS_PER_POINT).toInt()
            // Distance as in Endless, and each death costs points (never below zero).
            else -> max(0, earned + (distance / Config.UNITS_PER_POINT).toInt() - deaths * Daily.DEATH_COST)
        }
    }

    private fun key(col: Int, row: Int) = col * Config.VIEW_ROWS + row

    /** Room for the entity-id sets of a game on [level]: its entities, or for one built as he runs (Endless, the daily) a level's worth to come. */
    private fun bitsFor(level: Level): Int = if (level.endless) maxOf(ENDLESS_BITS, level.entities.size) else level.entities.size

    /** Endless and the daily speed up as the run goes on; stages and remixes keep the stage speed. */
    private val ramps get() = mode == Mode.ENDLESS || mode == Mode.DAILY

    // ------------------------------------------------------------------ copies

    /** A deep copy that will play out exactly like this game from here on. Shares the (immutable) level. */
    fun copy(): Game {
        val g = Game(mode, seed, stageId, content, level, stageSpeed, assist, iron, zen, practice, course, powerUps, featherTier, feathersHad, bird, resumed)
        g.feathersTaken = feathersTaken
        g.megaTicks = megaTicks; g.rocketTicks = rocketTicks
        g.zenHits = zenHits; g.safeX = safeX; g.safeY = safeY
        g.phase = phase; g.tick = tick; g.steps = steps; g.runIndex = runIndex; g.phaseTicks = phaseTicks; g.stuckTicks = stuckTicks
        g.reachedX = reachedX
        g.player.copyFrom(player)
        g.speed = speed; g.hearts = hearts; g.invincibleTicks = invincibleTicks
        g.seeds = seeds; g.seedCooldown = seedCooldown
        g.coinsCollected = coinsCollected; g.bigCoinsCollected = bigCoinsCollected
        g.heartsLost = heartsLost; g.deaths = deaths; g.score = score; g.best = best; g.voidRunIndex = voidRunIndex
        g.deathCause = deathCause; g.result = result; g.lastHeld = lastHeld
        g.checkpointX = checkpointX; g.checkpointY = checkpointY; g.startX = startX
        g.broken.or(broken)
        g.taken.or(taken)
        g.crumbleStart.copyFrom(crumbleStart)
        g.rocks.copyFrom(rocks) { it.copy() }
        g.boostTicks = boostTicks
        g.shield = shield; g.magnetTicks = magnetTicks; g.rapidTicks = rapidTicks; g.enemiesDefeated = enemiesDefeated
        g.defeated.or(defeated)
        g.diveStart.copyFrom(diveStart)
        g.rollStart.copyFrom(rollStart)
        _enemyShots.mapTo(g._enemyShots) { it.copy() }
        g.bossId = bossId; g.bossStart = bossStart; g.bossHp = bossHp; g.bossHitTick = bossHitTick
        g.bossesDefeated = bossesDefeated; g.gateOpen = gateOpen
        g.floodTick = floodTick; g.floodFrom = floodFrom; g.floodTo = floodTo
        g.chasing = chasing; g.chaseX = chaseX; g.chaseTo = chaseTo
        g.ride = ride; g.rideFrom = rideFrom; g.rideTo = rideTo; g.rideLanding = rideLanding
        g.flipTicks = flipTicks; g.airFlips = airFlips; g.flips = flips; g.paidRides += paidRides; g.flipsPay = flipsPay; g.dashTicks = dashTicks; g.dashCooldown = dashCooldown
        g.dashLeft = dashLeft; g.dashWait = dashWait; g.ownJump = ownJump
        g.swimming = swimming
        g.jetTicks = jetTicks; g.moon = moon
        g.slowTicks = slowTicks; g.clockLag = clockLag; g.bellRung.copyFrom(bellRung)
        g.bossPhase = bossPhase; g.phaseReached = phaseReached; g.bossStaggerAt = bossStaggerAt
        _seedsInFlight.mapTo(g._seedsInFlight) { it.copy() }
        return g
    }

    /** A description of the whole state, for checking that two games are identical. */
    fun fingerprint(): String = buildString {
        append("$mode $stageId $phase t=$tick s=$steps run=$runIndex pt=$phaseTicks stuck=$stuckTicks p=$player ")
        append("speed=${speed.text} hearts=$hearts inv=$invincibleTicks seeds=$seeds cd=$seedCooldown ")
        append("coins=$coinsCollected big=$bigCoinsCollected lost=$heartsLost deaths=$deaths ")
        append("score=$score best=$best death=$deathCause held=$lastHeld cp=(${checkpointX.text},${checkpointY.text}) ")
        // Not the level's built width: look-ahead copies share the level and may build further.
        append("start=${startX.text} broken=${broken.toList()} taken=$taken flying=$_seedsInFlight result=$result ")
        append("boost=$boostTicks crumble=$crumbleStart rocks=$rocks ")
        append("shield=$shield magnet=$magnetTicks rapid=$rapidTicks defeated=$defeated/$enemiesDefeated ")
        append("dives=$diveStart shots=$_enemyShots ")
        append("boss=$bossId@$bossStart hp=$bossHp hit=$bossHitTick bosses=$bossesDefeated gate=$gateOpen extraHearts=${assist.extraHearts} ")
        append("iron=$iron zen=$zen zenHits=$zenHits safe=(${safeX.text},${safeY.text})")
        // Written only while one runs (the spans and the wall mean nothing otherwise), so a run
        // with no flood or chase keeps the fingerprint, and the ghost stamps, it had before them.
        if (floodTick >= 0) append(" flood=$floodTick (${floodFrom.text}..${floodTo.text})")
        if (chasing) append(" chase=${chaseX.text}..${chaseTo.text}")
        // Likewise only once a tumbleweed rolls (desert stages), so older runs keep their stamps.
        if (rollStart.size > 0) append(" rolls=$rollStart")
        // Likewise power-ups (batch 30): the option only when on, mega and a rocket only while they last.
        if (powerUps.on) append(" pu=${powerUps.code}")
        if (megaTicks > 0) append(" mega=$megaTicks")
        if (rocketTicks > 0) append(" rocket=$rocketTicks")
        // Likewise the bird (batch 32): only one with an ability, so every standard run keeps its stamp.
        if (bird != Bird.STANDARD) append(" bird=${bird.id}")
        if (dashLeft > 0 || dashWait > 0) append(" dash=$dashLeft/$dashWait")
        if (ownJump) append(" hop")
        // Likewise only while swimming (batch 37, the coral reef), so every run without water keeps its stamp.
        if (swimming) append(" swim")
        // Likewise the Moon (batch 38): its low gravity only on a level that has it, a jet burst only while it runs.
        if (level.lowGravity) append(" moon")
        if (jetTicks > 0) append(" jet=$jetTicks")
        // Likewise the Clockwork Tower's bells (batch 39): only once one has rung, so every run without one keeps its stamp.
        if (slowTicks > 0 || clockLag > 0) append(" slow=$slowTicks lag=$clockLag")
        if (bellRung.size > 0) append(" bells=$bellRung")
        // And the phases of a fight in phases (the Crow King): only in such a fight, or once one has reached a later phase.
        if (phaseReached > 0 || (boss?.let { Motion.pattern(it.kind).phases.isNotEmpty() } == true)) append(" phase=$bossPhase/$phaseReached stagger=$bossStaggerAt")
        // Likewise only while riding, and once a flip has been landed (stages with rides), so older runs keep their stamps.
        if (ride != null) append(" ride=$ride (${rideFrom.text}..${rideTo.text}) land=$rideLanding flip=$flipTicks/$airFlips dash=$dashTicks/$dashCooldown")
        if (flips > 0) append(" flips=$flips")
        if (paidRides.isNotEmpty()) append(" paid=$paidRides")
        if (!flipsPay) append(" nopay")
        // Likewise only in practice (last, so a practice run reads as its plain run plus this), so every other run keeps its stamp.
        if (practice) append(" practice")
        // Only a remix has a course (its mode is new too, so no older stamp changes).
        if (course != null) append(" remix=${course.encode()}")
        // Only a run looking for a feather tier (batch 27), so every other run keeps its stamp.
        if (featherTier > 0) append(" feathers=$featherTier:$feathersTaken/$feathersHad")
        // Only a resumed run (#246), so every other run keeps its stamp.
        if (resumed) append(" resumed")
    }
}
