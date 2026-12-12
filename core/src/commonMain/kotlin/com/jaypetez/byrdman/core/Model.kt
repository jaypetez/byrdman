package com.jaypetez.byrdman.core

/**
 * What the player does on one tick.
 *
 * [jumpHeld] is the state of the finger (presses and releases are found by comparing
 * ticks). [slide] and [throwSeed] are one-tick actions from swipes: down and right.
 */
data class Input(val jumpHeld: Boolean = false, val slide: Boolean = false, val throwSeed: Boolean = false) {
    /** 0..7: jump | slide << 1 | throw << 2. Used by replays. */
    val code get() = (if (jumpHeld) 1 else 0) or (if (slide) 2 else 0) or (if (throwSeed) 4 else 0)

    companion object {
        val NONE = Input()
        val JUMP = Input(jumpHeld = true)
        val SLIDE = Input(slide = true)
        val THROW = Input(throwSeed = true)

        fun fromCode(code: Int) = Input(code and 1 != 0, code and 2 != 0, code and 4 != 0)
    }
}

/**
 * [STAGE]: a fixed level with checkpoints and a finish. [ENDLESS]: a level that never ends.
 * [DAILY]: the daily challenge, a fixed-length course built from a seed (see [Daily]) that plays
 * like a stage (checkpoints, respawns, a finish flag) but speeds up and scores like Endless.
 * [REMIX]: short stage pieces stitched from a seed (see [Remix]); it plays and scores like a stage.
 */
enum class Mode { STAGE, ENDLESS, DAILY, REMIX }

enum class Phase {
    /** Waiting for the first tap. */
    READY,
    RUNNING,
    /** Stage and daily: dead, about to come back at the last checkpoint (Zen: just behind where you fell). */
    RESPAWNING,
    /** Stage and daily: reached the finish flag. See [Game.result]. */
    FINISHED,
    /**
     * Endless and Iron stages: the run is over. A tap after a moment starts the next one (Endless:
     * a new level; Iron: the same stage from the start). Zen never gets here.
     */
    GAME_OVER,
}

enum class DeathCause {
    HEARTS,
    FELL,
    /** Pinned against a wall for [Config.STUCK_TICKS]: Endless ends, a stage respawns. */
    STUCK,
    /** Caught by a chasing wall (a chase section, `&` in level text). */
    CAUGHT,
    /** Swallowed by quicksand (`s`): stood on it for [Config.QUICKSAND_SINK_TICKS]. */
    SUNK,
    /** Burned up in lava (`l`): like a fall, no shield or blink saves you. */
    BURNED,
}

enum class GameEvent {
    STARTED, JUMP, DOUBLE_JUMP, LANDED, SLIDE, THROW, BREAK, COIN, BIG_COIN, SEEDS,
    HURT, DIED, RESPAWNED, CHECKPOINT, FINISHED,
    SPRING, BOOST, CRUMBLE, ROCK_FALL,
    DEFEAT, SHOT, DIVE, SHIELD, SHIELD_BREAK, MAGNET, RAPID, HEART,
    BOSS_START, BOSS_HIT, BOSS_DEFEATED,
    /** Picked up a mega power-up ([Game.megaTicks]). */
    MEGA,
    /** Picked up a rocket burst ([Game.rocketTicks]). */
    ROCKET,
    /** Mega or a rocket ran out this tick (a sound and a light buzz: the bird can be hurt again). */
    POWER_END,
    /** A magnet ran out this tick (a sound, no buzz). */
    MAGNET_END,
    // Rides (batch 31): got in or on a vehicle, got off, started a flip, landed flips (coins), dodged in a bubble.
    MOUNT, DISMOUNT, FLIP, TRICK, DODGE,
    // Hidden feathers (batch 27): picked up a feather of the tier the run looks for.
    FEATHER,
    // The coral reef (batch 37): dropped into the water, a stroke while swimming, an air bubble popped.
    SPLASH, SWIM, AIR_BUBBLE,
    // The Moon (batch 38): a fuel can picked up (its jet burst), a meteor hitting the ground near you.
    FUEL, METEOR,
    // The Clockwork Tower (batch 39): a bell rung (its slow begins), a phase of a boss fight beaten (it staggers into the next).
    BELL, BOSS_PHASE,
}

/**
 * Where an event happened, for effects (looks only: nothing in play reads it). [Game.spots] are
 * reused from step to step (#61: a coin's sparkle made one every pickup), so read one during the
 * step it came from, and don't keep it.
 */
class Spot(event: GameEvent, x: Float, y: Float) {
    var event: GameEvent = event
        internal set
    var x: Float = x
        internal set
    var y: Float = y
        internal set
}

/** Axis-aligned box, y up, (x, y) is the bottom-left corner. */
data class Box(val x: Float, val y: Float, val w: Float, val h: Float) {
    val right get() = x + w
    val top get() = y + h

    fun overlaps(o: Box) = x < o.right && right > o.x && y < o.top && top > o.y

    /** [overlaps] the box at [ox], [oy], [ow] wide and [oh] high: the same sums, with no box made (#61). */
    fun overlaps(ox: Float, oy: Float, ow: Float, oh: Float) = x < ox + ow && right > ox && y < oy + oh && top > oy

    companion object {
        /** `Box(ax, ay, aw, ah).overlaps(Box(bx, by, bw, bh))`, the same sums, with neither box made (#61). */
        fun overlaps(ax: Float, ay: Float, aw: Float, ah: Float, bx: Float, by: Float, bw: Float, bh: Float) =
            ax < bx + bw && ax + aw > bx && ay < by + bh && ay + ah > by
    }
}

/** A [Box] that is set again instead of made anew: what drawing fills every frame, so a frame allocates nothing (#30). */
class MutableBox(var x: Float = 0f, var y: Float = 0f, var w: Float = 0f, var h: Float = 0f) {
    val right get() = x + w
    val top get() = y + h

    /** As [Box.overlaps] the box at [ox], [oy], [ow] wide and [oh] high. */
    fun overlaps(ox: Float, oy: Float, ow: Float, oh: Float) = x < ox + ow && right > ox && y < oy + oh && top > oy

    fun set(x: Float, y: Float, w: Float, h: Float): MutableBox {
        this.x = x
        this.y = y
        this.w = w
        this.h = h
        return this
    }
}

class Player {
    var x = 0f
    var y = 0f
    var vy = 0f
    var onGround = false
    var coyote = 0
    var buffer = 0
    var airJumpUsed = false
    var sliding = false
    var slideTicks = 0
    /** Ran into a wall this tick (didn't move forward). */
    var blocked = false
    /** The moving platform stood on (its entity id), or -1. */
    var platform = -1
    /**
     * Speed on top of the run speed (units per tick), from wind and ice: a tailwind or ice
     * builds it up, a headwind makes it negative, and it fades back to 0 (quickly on plain
     * ground, slowly in the air: after a jump off ice or out of wind it can stay non-zero for a
     * couple of hundred ticks). It is always exactly 0 on a level with no wind or ice.
     */
    var drift = 0f
    /**
     * How deep in quicksand (ticks stood on it, less what was climbed out since): at
     * [Config.QUICKSAND_SINK_TICKS] it swallows you. Always exactly 0 on a level without quicksand.
     */
    var sink = 0
    /**
     * Thrown up by a bouncy cloud, and not yet landed (nor double-jumped): letting go of jump
     * doesn't cut the bounce short, and swiping down doesn't fast-fall out of it (back onto the
     * cloud). Always false on a level without bouncy clouds, so it is written only when set.
     * Springs keep their older feel (a release cuts their launch), so every older run is unchanged.
     */
    var bounced = false

    val height get() = if (sliding) Config.SLIDE_H else Config.PLAYER_H
    val box get() = Box(x, y, Config.PLAYER_W, height)
    val centerX get() = x + Config.PLAYER_W / 2f

    fun copyFrom(o: Player) {
        x = o.x; y = o.y; vy = o.vy; onGround = o.onGround
        coyote = o.coyote; buffer = o.buffer; airJumpUsed = o.airJumpUsed
        sliding = o.sliding; slideTicks = o.slideTicks; blocked = o.blocked; platform = o.platform
        drift = o.drift; sink = o.sink; bounced = o.bounced
    }

    // The drift and the sink are written only when they aren't 0, so a run without wind, ice or
    // quicksand keeps the fingerprint (and the ghost stamps) it had before they existed.
    override fun toString() =
        "(${x.text},${y.text},${vy.text},g=$onGround,c=$coyote,b=$buffer,a=$airJumpUsed,s=$sliding/$slideTicks,bl=$blocked,pl=$platform" +
            (if (drift != 0f) ",d=${drift.text}" else "") + (if (sink != 0) ",sk=$sink" else "") + (if (bounced) ",bn)" else ")")
}

/**
 * A falling rock's state. Rocks hang still until the player comes near, fall, then rest on the
 * ground ([landed]). A rock that falls into a pit is [gone].
 */
class Rock(var y: Float, var vy: Float = 0f, var landed: Boolean = false, var gone: Boolean = false) {
    fun copy() = Rock(y, vy, landed, gone)
    override fun toString() = "rock(${y.text},${vy.text},$landed,$gone)"
}

/**
 * An acorn, cannonball or boss shot fired at the player. A [falling] shot (the vulture's bone)
 * drops at [vy] instead of flying, then lies on the ground where it lands. The phoenix's fireball
 * falls too, but arcs: it keeps moving at [vx] until it lands, then stops ([vx] 0) and burns
 * there, counting its burning ticks in [travelled], until it goes out ([Config.FIRE_BURN_TICKS]).
 * The storm eagle's strikes never move: see [delay].
 */
class EnemyShot(
    val kind: EntityKind, var x: Float, var y: Float, var vx: Float, val size: Float, var travelled: Float = 0f,
    var vy: Float = 0f, var falling: Boolean = false,
    /**
     * A storm eagle's strike ([strike]): the ticks from its mark to its bolt. It stays where it
     * was marked ([x], [y] the top of the ground it strikes, below 0 over a pit) and counts its
     * age in [travelled] ([Motion.strikePhase]). 0 for every other shot.
     */
    val delay: Int = 0,
    /** The Mecha Crow King's gear-saw (batch 39): it rolls along the ground, bouncing ([Motion.gearSawY]). */
    val rolling: Boolean = false,
) {
    val box get() = Box(x, y, size, size)
    /** A phoenix's fireball that has landed and burns on the ground until it goes out. */
    val burning get() = kind == EntityKind.PHOENIX && vx == 0f && !falling
    /** A storm eagle's lightning strike (its gust at head height is a plain flying shot). */
    val strike get() = kind == EntityKind.STORM_EAGLE && delay > 0
    /** The giant UFO's tractor beam: it stays where it was marked, counting its age in [travelled] ([Motion.beamPhase]). It never hurts. */
    val beam get() = kind == EntityKind.UFO && delay > 0
    fun copy() = EnemyShot(kind, x, y, vx, size, travelled, vy, falling, delay, rolling)
    // Flying shots are written as they always were, so older runs keep their fingerprints. The
    // phoenix's (new) also write their speed along the run: two fireballs can differ by it alone.
    override fun toString() = when {
        strike -> "strike(${x.text},${y.text},$delay,${travelled.text})"
        beam -> "beam(${x.text},${y.text},${travelled.text})"
        rolling -> "gearsaw(${x.text},${y.text},${travelled.text})"
        kind == EntityKind.PHOENIX -> "fire(${x.text},${y.text},${vx.text},${vy.text},$falling,${travelled.text})"
        vy != 0f || falling -> "shot($kind,${x.text},${y.text},${travelled.text},${vy.text},$falling)"
        else -> "shot($kind,${x.text},${y.text},${travelled.text})"
    }
}

/** A thrown seed. */
class Seed(var x: Float, val y: Float, val vx: Float, var travelled: Float = 0f) {
    val box get() = Box(x, y, Config.SEED_SIZE, Config.SEED_SIZE)
    fun copy() = Seed(x, y, vx, travelled)
    override fun toString() = "seed(${x.text},${y.text},${travelled.text})"
}

/** What a finished stage earned. */
/**
 * Help the player chose in Settings. [extraHearts] adds to the usual hearts; [slowed] says the
 * app ran the game below full speed (the simulation itself never changes speed). Any assist
 * means a clear can't earn the no-damage star.
 */
data class Assist(val extraHearts: Int = 0, val slowed: Boolean = false) {
    init {
        require(extraHearts in 0..MAX_EXTRA_HEARTS) { "extra hearts $extraHearts not in 0..$MAX_EXTRA_HEARTS" }
    }

    val any get() = extraHearts > 0 || slowed

    companion object {
        val NONE = Assist()
        const val MAX_EXTRA_HEARTS = 2
    }
}

/**
 * The timed power-ups a run has (batch 30): the coin magnet ([EntityKind.MAGNET]), mega
 * ([EntityKind.MEGA]) and the rocket burst ([EntityKind.ROCKET]), and how far each is upgraded
 * in the shop (0 to [MAX_LEVEL]; each level makes it last longer, and the magnet reach further).
 *
 * A game option like [Assist], kept by [Game.copy], [Game.fingerprint] and [Replay], so a
 * replay or ghost plays back with the levels it was recorded with. [NONE] ([on] false) is how
 * every run played before power-ups: a magnet placed in the level works at its standard strength
 * and no power-up slots are added. With [on], the level gets its power-up slots ([Content]) and
 * the upgrade levels apply. Iron and the daily never have power-ups at all (see
 * [Game.powerUpsAllowed]), and Endless always plays them at standard strength ([standard]).
 */
data class PowerUps(val on: Boolean = false, val magnet: Int = 0, val mega: Int = 0, val rocket: Int = 0) {
    init {
        require(magnet in 0..MAX_LEVEL && mega in 0..MAX_LEVEL && rocket in 0..MAX_LEVEL) { "levels not in 0..$MAX_LEVEL: $this" }
        require(on || (magnet == 0 && mega == 0 && rocket == 0)) { "upgrade levels need power-ups on: $this" }
    }

    /** How long a magnet lasts, in ticks, and how far it reaches (world units). */
    val magnetTicks get() = Config.MAGNET_TICKS + magnet * Config.MAGNET_TICKS_PER_LEVEL
    val magnetRadius get() = Config.MAGNET_RADIUS + magnet * Config.MAGNET_RADIUS_PER_LEVEL
    val megaTicks get() = Config.MEGA_TICKS + mega * Config.MEGA_TICKS_PER_LEVEL
    val rocketTicks get() = Config.ROCKET_TICKS + rocket * Config.ROCKET_TICKS_PER_LEVEL

    /** The same, at standard strength (every level 0). */
    fun standard() = if (on) ON else NONE

    /** How a replay writes it (only when [on]): `p` then the three levels, magnet, mega, rocket. */
    val code get() = "p$magnet$mega$rocket"

    companion object {
        const val MAX_LEVEL = 3
        val NONE = PowerUps()

        /** Power-ups on, at standard strength. */
        val ON = PowerUps(on = true)

        private val CODE = Regex("p([0-3])([0-3])([0-3])")

        /** Reads [code]'s text, or null when it isn't one. */
        fun decode(text: String): PowerUps? = CODE.matchEntire(text)?.let { m ->
            PowerUps(true, m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
    }
}

data class StageResult(
    val stageId: String,
    val ticks: Int,
    val coins: Int,
    val bigCoins: Int,
    val totalBigCoins: Int,
    val heartsLost: Int,
    val deaths: Int,
    val score: Int,
    /** The run had help (extra hearts or a slower game): no no-damage star, no Iron badge, no time star. */
    val assisted: Boolean = false,
    /** An Iron run (one heart, a death ends the run): see [Game.iron]. */
    val iron: Boolean = false,
    /** The stage's target time in ticks ([TargetTimes]), or 0 when it has none (the daily, test levels). */
    val targetTicks: Int = 0,
    /** A practice run ([Game.practice]): shown, never recorded (no stars, bests, badges, coins or goals). */
    val practice: Boolean = false,
    /** The feather tier the run looked for ([Game.featherTier]), or 0. */
    val featherTier: Int = 0,
    /** The feathers of that tier found in this run (bits, in [Level.feathersOf] order), not counting [feathersHad]. */
    val feathers: Int = 0,
    /** The feathers of that tier already found before the run ([Game.feathersHad]). */
    val feathersHad: Int = 0,
    /** How many feathers that tier has in the stage. */
    val totalFeathers: Int = 0,
    /** The bird that played ([Game.bird]); always [Bird.STANDARD] in Iron. */
    val bird: Bird = Bird.STANDARD,
    /**
     * Played on from its last checkpoint after the app was killed ([Game.resumed], #246): its clock
     * was broken, so it earns no time star and no Iron badge. Its coins and stars count.
     */
    val resumed: Boolean = false,
) {
    /** Every feather of the tier is found now (in this run or earlier ones). */
    val featherTierComplete get() = featherTier > 0 && totalFeathers > 0 && Feathers.count(feathers or feathersHad) == totalFeathers

    val allBigCoins get() = totalBigCoins > 0 && bigCoins == totalBigCoins
    val flawless get() = heartsLost == 0 && deaths == 0 && !assisted

    /**
     * Finished within the target time, unassisted, with the standard bird: worth a time star (once
     * the stage has 3 stars). The targets come from the standard bird's autopilot, so another
     * bird's time (a dash is faster, the tough bird slower) is never compared with them.
     */
    val beatTarget get() = targetTicks > 0 && ticks <= targetTicks && !assisted && bird == Bird.STANDARD && !resumed

    /** An unassisted Iron clear: worth the stage's Iron badge. */
    val ironClear get() = iron && !assisted && !resumed

    /** 1 for finishing, +1 for all big coins, +1 for losing no hearts without assists. */
    val stars get() = 1 + (if (allBigCoins) 1 else 0) + (if (flawless) 1 else 0)

    /**
     * As a data class would print it, but [practice] only when set: [Game.fingerprint] prints the
     * result, so every other run (and every saved ghost's stamp) keeps the text it had before.
     */
    override fun toString() =
        "StageResult(stageId=$stageId, ticks=$ticks, coins=$coins, bigCoins=$bigCoins, totalBigCoins=$totalBigCoins, " +
            "heartsLost=$heartsLost, deaths=$deaths, score=$score, assisted=$assisted, iron=$iron, targetTicks=$targetTicks" +
            (if (practice) ", practice=true" else "") +
            // Feathers likewise only on a run that looked for a tier.
            (if (featherTier > 0) ", feathers=$featherTier:$feathers/$feathersHad of $totalFeathers" else "") +
            (if (bird != Bird.STANDARD) ", bird=${bird.id}" else "") +
            (if (resumed) ", resumed=true" else "") + ")"
}
