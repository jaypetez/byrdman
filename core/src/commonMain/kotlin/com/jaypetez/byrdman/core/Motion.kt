package com.jaypetez.byrdman.core

import kotlin.math.PI

/**
 * Where the moving obstacles are at a given tick. Positions are pure functions of the run's
 * tick and the obstacle's place in the level, so copies of a game agree for free and a
 * replay sees the same timing. Each obstacle's phase comes from its position, so two saws
 * side by side don't move in lockstep.
 */
object Motion {
    private const val T = Config.TILE

    /** No dive or roll has started (the unboxed form of a null start tick, #23). */
    const val NO_START = Int.MIN_VALUE

    /** A phase offset in [0, period) that depends only on where the entity is. */
    private fun phase(e: Entity, period: Int) = ((e.x / T).toInt() * 37 + (e.y / T).toInt() * 11) % period

    private fun wave(e: Entity, tick: Int, period: Int) =
        DetMath.sin(2.0 * PI * ((tick + phase(e, period)) % period) / period).toFloat()

    /** A moving platform's box. It is one-way: stand on it, jump up through it. */
    fun platformBox(e: Entity, tick: Int): Box {
        require(e.kind.platform) { "${e.kind} is not a platform" }
        return Box(platformX(e, tick), platformY(e, tick), platformW(e), Config.PLATFORM_THICKNESS)
    }

    /** A moving platform's width: its run of letters, or a pendulum's bob. */
    fun platformW(e: Entity): Float = if (e.kind == EntityKind.PENDULUM) Config.PENDULUM_BOB_W else e.width

    /** A moving platform's left edge and bottom ([platformBox]), without allocating. */
    fun platformX(e: Entity, tick: Int): Float = when (e.kind) {
        EntityKind.MOVER_H -> e.x + Config.MOVER_RANGE * wave(e, tick, Config.MOVER_PERIOD)
        // A neon sign drifts round an oval: along the run like this, up and down a quarter beat behind.
        EntityKind.NEON -> e.x + Config.NEON_RANGE_X * wave(e, tick, Config.NEON_PERIOD)
        EntityKind.PENDULUM -> pendulumBobX(e, tick) - Config.PENDULUM_BOB_W / 2
        else -> e.x
    }

    fun platformY(e: Entity, tick: Int): Float {
        val y = when (e.kind) {
            EntityKind.MOVER_V -> e.y + Config.MOVER_RANGE * wave(e, tick, Config.MOVER_PERIOD)
            EntityKind.NEON -> e.y + Config.NEON_RANGE_Y * wave(e, tick + Config.NEON_PERIOD / 4, Config.NEON_PERIOD)
            // A pendulum's bob: its top is the bob's middle, so the bird stands on the disc's crown.
            EntityKind.PENDULUM -> return pendulumBobY(e, tick) - Config.PLATFORM_THICKNESS
            else -> e.y
        }
        return y + T - Config.PLATFORM_THICKNESS
    }

    /** A pendulum's angle from straight down (radians, + towards the run's way) at [tick]. */
    fun pendulumAngle(e: Entity, tick: Int): Float = Config.PENDULUM_SWING * wave(e, tick, Config.PENDULUM_PERIOD)

    /** The middle of a pendulum's bob ([Config.PENDULUM_LENGTH] from its pivot, the middle of its cell). */
    fun pendulumBobX(e: Entity, tick: Int): Float = e.x + T / 2 + Config.PENDULUM_LENGTH * DetMath.sin(pendulumAngle(e, tick))

    fun pendulumBobY(e: Entity, tick: Int): Float = e.y + T / 2 - Config.PENDULUM_LENGTH * DetMath.cos(pendulumAngle(e, tick))

    /**
     * A gear's tooth [k]'s angle round its hub at [tick]: clockwise (the top moves along the run, the
     * back rises), one lap every [Config.GEAR_PERIOD] ticks, its teeth evenly spaced. Tooth 0 is at
     * the top at the start of its own beat.
     */
    fun gearAngle(e: Entity, tick: Int, k: Int): Double {
        val t = floorMod(tick + phase(e, Config.GEAR_PERIOD), Config.GEAR_PERIOD)
        return PI / 2 - 2.0 * PI * t / Config.GEAR_PERIOD + 2.0 * PI * k / Config.GEAR_TEETH
    }

    /** The left edge of a gear's tooth [k] (a one-way platform [Config.GEAR_TOOTH_W] wide), without allocating. */
    fun gearToothX(e: Entity, tick: Int, k: Int): Float =
        e.x + T / 2 + Config.GEAR_RADIUS * DetMath.cos(gearAngle(e, tick, k)).toFloat() - Config.GEAR_TOOTH_W / 2

    /** The top of a gear's tooth [k] (what a bird stands on): the tooth's middle, [Config.GEAR_RADIUS] out from the hub. */
    fun gearToothTop(e: Entity, tick: Int, k: Int): Float = e.y + T / 2 + Config.GEAR_RADIUS * DetMath.sin(gearAngle(e, tick, k)).toFloat()

    /**
     * A bell's box: the cell it hangs in and its pull rope, [Config.BELL_ROPE] below it, so a bell
     * written a row over head height is rung by a seed thrown standing (a runner passes under it).
     */
    fun bellBox(e: Entity): Box = Box(e.x + 2f, e.y - Config.BELL_ROPE, T - 4f, T - 1f + Config.BELL_ROPE)

    /** A cuckoo's state on a tick: in its clock, its door cracking open (the tell: harmless), or out. */
    enum class Cuckoo { IN, TELL, OUT }

    fun cuckooBeat(e: Entity, tick: Int): Int = floorMod(tick + phase(e, Config.CUCKOO_PERIOD), Config.CUCKOO_PERIOD)

    fun cuckooState(e: Entity, tick: Int): Cuckoo {
        val quiet = Config.CUCKOO_PERIOD - Config.CUCKOO_TELL_TICKS - Config.CUCKOO_OUT_TICKS
        val t = cuckooBeat(e, tick)
        return when {
            t < quiet -> Cuckoo.IN
            t < quiet + Config.CUCKOO_TELL_TICKS -> Cuckoo.TELL
            else -> Cuckoo.OUT
        }
    }

    /** Is [e] there to hurt, or to be seeded, at [tick]? Every enemy always is, but a cuckoo only while it is out. */
    fun enemyActive(e: Entity, tick: Int): Boolean = e.kind != EntityKind.CUCKOO || cuckooState(e, tick) == Cuckoo.OUT

    /** A beetle's left edge: it paces [Config.BEETLE_RANGE] either side of its cell along the ground. */
    fun beetleX(e: Entity, tick: Int): Float =
        e.x + (T - Config.BEETLE_W) / 2 + Config.BEETLE_RANGE * wave(e, tick, Config.BEETLE_PERIOD)

    /** Which way a beetle is walking (+1 right, -1 left), for drawing. */
    fun beetleFacing(e: Entity, tick: Int): Int = if (beetleX(e, tick + 1) >= beetleX(e, tick)) 1 else -1

    /** How fast a beetle walks now, 0 (turning round) to 1 (mid-stride): its key turns at this pace (drawing only). */
    fun beetlePace(e: Entity, tick: Int): Float =
        kotlin.math.abs(DetMath.cos(2.0 * PI * ((tick + phase(e, Config.BEETLE_PERIOD)) % Config.BEETLE_PERIOD) / Config.BEETLE_PERIOD).toFloat())

    /** A piston's beat, in the spout's three steps: [Spout.QUIET], [Spout.SPUTTER] (steam: the warning), [Spout.FLAME] (shot out). */
    fun pistonBeat(e: Entity, tick: Int): Int = floorMod(tick + phase(e, Config.PISTON_PERIOD), Config.PISTON_PERIOD)

    fun pistonState(e: Entity, tick: Int): Spout {
        val quiet = Config.PISTON_PERIOD - Config.PISTON_STEAM_TICKS - Config.PISTON_OUT_TICKS
        val t = pistonBeat(e, tick)
        return when {
            t < quiet -> Spout.QUIET
            t < quiet + Config.PISTON_STEAM_TICKS -> Spout.SPUTTER
            else -> Spout.FLAME
        }
    }

    /** A piston's left edge, [Config.PISTON_W] wide and centred in its cell. */
    fun pistonX(e: Entity): Float = e.x + (T - Config.PISTON_W) / 2

    /** Is piston [e] set in a ceiling (solid over its cell, nothing to stand on under it), shooting down? Else it is in a floor, shooting up. */
    fun pistonFromCeiling(level: Level, e: Entity): Boolean {
        val c = Level.col(e.x)
        val r = Level.row(e.y)
        return level.tile(c, r + 1).solid && !level.tile(c, r - 1).standable
    }

    /** The bottom of a piston's reach while it is out: a floor's from its ground up, a ceiling's from its ceiling down. */
    fun pistonY(e: Entity, fromCeiling: Boolean): Float = if (fromCeiling) e.y + T - Config.PISTON_REACH else e.y

    /** A drummer's beat: it fires on 0, its arm lifting for [Config.DRUM_TELL_TICKS] before. */
    fun drumBeat(e: Entity, tick: Int): Int = floorMod(tick + phase(e, Config.DRUM_PERIOD), Config.DRUM_PERIOD)

    fun drummerFires(e: Entity, tick: Int): Boolean = drumBeat(e, tick) == 0

    /** A drummer's arm lifted, about to fire (its tell; drawing only). */
    fun drummerTell(e: Entity, tick: Int): Boolean = drumBeat(e, tick) >= Config.DRUM_PERIOD - Config.DRUM_TELL_TICKS

    /** Centre of a saw. */
    fun sawCenter(e: Entity, tick: Int): Pair<Float, Float> = e.x + T / 2 to sawCenterY(e, tick)

    /** A saw's centre height, without allocating (its x is always the middle of its cell). */
    fun sawCenterY(e: Entity, tick: Int): Float {
        val cy = e.y + T / 2
        return if (e.kind == EntityKind.SAW_MOVING) cy + Config.SAW_RANGE * wave(e, tick, Config.SAW_PERIOD) else cy
    }

    /**
     * A crusher's box. It rests [Config.CRUSHER_RISE] above its row, slams down onto the row,
     * waits there, and rises back slowly.
     */
    fun crusherBox(e: Entity, tick: Int): Box = Box(e.x, crusherY(e, tick), e.width, T)

    /** The bottom of a crusher's box (no allocation, for drawing). */
    fun crusherY(e: Entity, tick: Int): Float {
        val p = Config.CRUSHER_PERIOD
        val t = (tick + phase(e, p)) % p
        val up = Config.CRUSHER_UP_TICKS
        val fall = Config.CRUSHER_FALL_TICKS
        val down = Config.CRUSHER_DOWN_TICKS
        val lift = when {
            t < up -> 1f
            t < up + fall -> 1f - (t - up + 1).toFloat() / fall
            t < up + fall + down -> 0f
            else -> (t - up - fall - down).toFloat() / (p - up - fall - down)
        }
        return e.y + lift * Config.CRUSHER_RISE
    }

    /** A flyer's or hoverer's box. Flyers weave a figure of eight; hoverers bob up and down. */
    fun enemyBox(e: Entity, tick: Int, diveStart: Int?): Box = enemyBox(e, tick, diveStart ?: NO_START)

    /** [enemyBox] with [diveStart] [NO_START] for none: nothing boxed (#23). */
    fun enemyBox(e: Entity, tick: Int, diveStart: Int): Box = enemyBox(e, tick, diveStart, MutableBox()).let { Box(it.x, it.y, it.w, it.h) }

    /** [enemyBox] into [into]: the same sums, and no box made (#61: the sim asks for every enemy near, every tick). */
    fun enemyBox(e: Entity, tick: Int, diveStart: Int, into: MutableBox): MutableBox = when (e.kind) {
        EntityKind.SQUIRREL, EntityKind.CANNON -> into.set(e.x + 2f, e.y, T - 4f, T - 4f)
        EntityKind.SCORPION -> into.set(scorpionX(e, tick), e.y, Config.SCORPION_W, Config.SCORPION_H)
        EntityKind.ROVER -> into.set(roverX(e, tick), e.y, Config.ROVER_W, Config.ROVER_H)
        // World 10: a cuckoo's box is where it pokes out at head height (it is only there while out: [enemyActive]).
        EntityKind.CUCKOO -> into.set(e.x + T - Config.CUCKOO_W, e.y + Config.CUCKOO_Y, Config.CUCKOO_W, Config.CUCKOO_H)
        EntityKind.BEETLE -> into.set(beetleX(e, tick), e.y, Config.BEETLE_W, Config.BEETLE_H)
        EntityKind.DRUMMER -> into.set(e.x + (T - Config.DRUMMER_W) / 2, e.y, Config.DRUMMER_W, Config.DRUMMER_H)
        EntityKind.PIGEON -> into.set(pigeonX(e, tick), e.y + pigeonLift(e, tick), Config.PIGEON_W, Config.PIGEON_H)
        EntityKind.JELLYFISH -> into.set(e.x + (T - Config.JELLY_W) / 2, e.y + (T - Config.JELLY_H) / 2 + jellyLift(e, tick), Config.JELLY_W, Config.JELLY_H)
        EntityKind.PUFFER -> {
            val big = pufferState(e, tick) == Puffer.PUFFED
            val w = if (big) Config.PUFFER_BIG else Config.PUFFER_SMALL_W
            val h = if (big) Config.PUFFER_BIG else Config.PUFFER_SMALL_H
            into.set(e.x + T / 2 - w / 2, pufferCenterY(e, tick) - h / 2, w, h)
        }
        else -> into.set(enemyCenterX(e, tick) - Config.FLYER_W / 2, enemyCenterY(e, tick, diveStart) - Config.FLYER_H / 2, Config.FLYER_W, Config.FLYER_H)
    }

    /** The centre of a flyer's, hoverer's or diver's box ([enemyBox]), without allocating. */
    fun enemyCenterX(e: Entity, tick: Int): Float {
        var cx = e.x + T / 2
        if (e.kind == EntityKind.FLYER) cx += Config.FLYER_AMP_X * wave(e, tick, Config.FLYER_PERIOD * 2)
        if (e.kind == EntityKind.FIRE_BAT) cx += Config.FIRE_BAT_AMP_X * wave(e, tick, Config.FIRE_BAT_PERIOD)
        return cx
    }

    /**
     * How far a fire bat has dipped below its spot: it swoops back and forth along
     * [Config.FIRE_BAT_AMP_X], high at each end and [Config.FIRE_BAT_DEPTH] low in the middle (a U).
     */
    fun fireBatDip(e: Entity, tick: Int): Float {
        val s = wave(e, tick, Config.FIRE_BAT_PERIOD)
        return Config.FIRE_BAT_DEPTH * (1f - s * s)
    }

    /** Which way a fire bat is flying (+1 right, -1 left), for drawing. */
    fun fireBatFacing(e: Entity, tick: Int): Int = if (enemyCenterX(e, tick + 1) >= enemyCenterX(e, tick)) 1 else -1

    /** A fire spout's state on a tick: quiet, sputtering (the warning: harmless), or shooting flame. */
    enum class Spout { QUIET, SPUTTER, FLAME }

    /** Ticks into a spout's own beat (its phase comes from where it is, like a saw's). */
    fun spoutBeat(e: Entity, tick: Int): Int = floorMod(tick + phase(e, Config.SPOUT_PERIOD), Config.SPOUT_PERIOD)

    fun spoutState(e: Entity, tick: Int): Spout {
        val quiet = Config.SPOUT_PERIOD - Config.SPOUT_WARN_TICKS - Config.SPOUT_FLAME_TICKS
        val t = spoutBeat(e, tick)
        return when {
            t < quiet -> Spout.QUIET
            t < quiet + Config.SPOUT_WARN_TICKS -> Spout.SPUTTER
            else -> Spout.FLAME
        }
    }

    /** The flame's box while a spout fires (it hurts [Config.HAZARD_INSET] inside it): a column up from the ground. */
    fun spoutFlameX(e: Entity): Float = e.x + (T - Config.SPOUT_W) / 2

    /** Lightning's state on a tick: quiet, warning (a glow: harmless), or striking. */
    enum class Lightning { QUIET, WARN, STRIKE }

    /** Ticks into a lightning cloud's own beat (its phase comes from where it is, like a spout's). */
    fun lightningBeat(e: Entity, tick: Int): Int = floorMod(tick + phase(e, Config.LIGHTNING_PERIOD), Config.LIGHTNING_PERIOD)

    fun lightningState(e: Entity, tick: Int): Lightning {
        val quiet = Config.LIGHTNING_PERIOD - Config.LIGHTNING_WARN_TICKS - Config.LIGHTNING_STRIKE_TICKS
        val t = lightningBeat(e, tick)
        return when {
            t < quiet -> Lightning.QUIET
            t < quiet + Config.LIGHTNING_WARN_TICKS -> Lightning.WARN
            else -> Lightning.STRIKE
        }
    }

    /** The bolt's left edge: [Config.LIGHTNING_W] wide, centred in its cell, from the ground up to the cloud. */
    fun lightningBoltX(e: Entity): Float = e.x + (T - Config.LIGHTNING_W) / 2
    /** Ticks into a chimney's smoke beat (its phase comes from where it is). */
    fun smokeBeat(e: Entity, tick: Int): Int = floorMod(tick + phase(e, Config.SMOKE_PERIOD), Config.SMOKE_PERIOD)

    /**
     * Chimney smoke's state on a tick, in the spout's three steps: [Spout.QUIET], [Spout.SPUTTER] (a
     * few thin wisps: harmless, the tell), then [Spout.FLAME] (a puff of hot soot that hurts).
     */
    fun smokeState(e: Entity, tick: Int): Spout {
        val quiet = Config.SMOKE_PERIOD - Config.SMOKE_WARN_TICKS - Config.SMOKE_PUFF_TICKS
        val t = smokeBeat(e, tick)
        return when {
            t < quiet -> Spout.QUIET
            t < quiet + Config.SMOKE_WARN_TICKS -> Spout.SPUTTER
            else -> Spout.FLAME
        }
    }

    /** The soot cloud's left edge (it rises [Config.SMOKE_HEIGHT] from the chimney's top, [Config.SMOKE_W] wide). */
    fun smokeX(e: Entity): Float = e.x + (T - Config.SMOKE_W) / 2

    /** Ticks into a pigeon's beat. */
    fun pigeonBeat(e: Entity, tick: Int): Int = floorMod(tick + phase(e, Config.PIGEON_PERIOD), Config.PIGEON_PERIOD)

    /** The ticks of its beat a pigeon spends on the roof before it takes off. */
    private const val PIGEON_GROUND = Config.PIGEON_PERIOD - Config.PIGEON_UP_TICKS - Config.PIGEON_AIR_TICKS - Config.PIGEON_DOWN_TICKS

    /**
     * How high a pigeon is off the roof: on it for most of its beat, then up over
     * [Config.PIGEON_UP_TICKS] to [Config.PIGEON_RISE], there for [Config.PIGEON_AIR_TICKS], and a
     * glide back down over [Config.PIGEON_DOWN_TICKS].
     */
    fun pigeonLift(e: Entity, tick: Int): Float {
        val t = pigeonBeat(e, tick)
        val up = Config.PIGEON_UP_TICKS
        val air = Config.PIGEON_AIR_TICKS
        return when {
            t < PIGEON_GROUND -> 0f
            // Strictly between the roof and the top on every climbing and gliding tick.
            t < PIGEON_GROUND + up -> Config.PIGEON_RISE * (t - PIGEON_GROUND + 1) / (up + 1)
            t < PIGEON_GROUND + up + air -> Config.PIGEON_RISE
            else -> Config.PIGEON_RISE * (1f - (t - PIGEON_GROUND - up - air + 1).toFloat() / (Config.PIGEON_DOWN_TICKS + 1))
        }
    }

    /** A pigeon on the roof flapping, about to take off: its tell ([Config.PIGEON_TELL_TICKS] before it lifts). */
    fun pigeonFlapping(e: Entity, tick: Int): Boolean {
        val t = pigeonBeat(e, tick)
        return t in PIGEON_GROUND - Config.PIGEON_TELL_TICKS until PIGEON_GROUND
    }

    /** A pigeon's left edge: it struts [Config.PIGEON_STRUT] either side of its cell. */
    fun pigeonX(e: Entity, tick: Int): Float =
        e.x + (T - Config.PIGEON_W) / 2 + Config.PIGEON_STRUT * wave(e, tick, Config.PIGEON_STRUT_PERIOD)

    /** Which way a pigeon is strutting (+1 right, -1 left), for drawing. */
    fun pigeonFacing(e: Entity, tick: Int): Int = if (pigeonX(e, tick + 1) >= pigeonX(e, tick)) 1 else -1

    /** Ticks into a jellyfish's beat (its phase comes from where it is). */
    fun jellyBeat(e: Entity, tick: Int): Int = floorMod(tick + phase(e, Config.JELLY_PERIOD), Config.JELLY_PERIOD)

    /**
     * How far a jellyfish is over its cell: a pulse up to [Config.JELLY_RISE] over
     * [Config.JELLY_PULSE_TICKS] (eased, so it never jumps), then a slow, steady drift back down.
     */
    fun jellyLift(e: Entity, tick: Int): Float {
        val t = jellyBeat(e, tick)
        val up = Config.JELLY_PULSE_TICKS
        return if (t < up) {
            val f = t.toFloat() / up
            Config.JELLY_RISE * f * f * (3 - 2 * f)
        } else {
            Config.JELLY_RISE * (1f - (t - up).toFloat() / (Config.JELLY_PERIOD - up))
        }
    }

    /** A jellyfish pulsing up (its bell squeezed: drawing only). */
    fun jellyPulsing(e: Entity, tick: Int): Boolean = jellyBeat(e, tick) < Config.JELLY_PULSE_TICKS

    /** A pufferfish's state: calm (small), swelling (the tell: still small, wobbling), or puffed (big and spiky). */
    enum class Puffer { CALM, SWELL, PUFFED }

    fun pufferBeat(e: Entity, tick: Int): Int = floorMod(tick + phase(e, Config.PUFFER_PERIOD), Config.PUFFER_PERIOD)

    fun pufferState(e: Entity, tick: Int): Puffer {
        val calm = Config.PUFFER_PERIOD - Config.PUFFER_SWELL_TICKS - Config.PUFFER_PUFF_TICKS
        val t = pufferBeat(e, tick)
        return when {
            t < calm -> Puffer.CALM
            t < calm + Config.PUFFER_SWELL_TICKS -> Puffer.SWELL
            else -> Puffer.PUFFED
        }
    }

    /** A pufferfish's centre height: the middle of its cell, bobbing [Config.PUFFER_BOB] gently. */
    fun pufferCenterY(e: Entity, tick: Int): Float = e.y + T / 2 + Config.PUFFER_BOB * wave(e, tick, 120)

    /** Ticks into a rover's beat (its phase comes from where it is). */
    fun roverBeat(e: Entity, tick: Int): Int = floorMod(tick + phase(e, Config.ROVER_PERIOD), Config.ROVER_PERIOD)

    /**
     * How far along its drive a rover is, -1 (its back end) to 1 (its front end): it drives one
     * way over a third of its beat (eased, so it never jerks), waits a sixth, drives back, waits.
     */
    fun roverDrive(e: Entity, tick: Int): Float {
        val p = Config.ROVER_PERIOD
        val t = roverBeat(e, tick)
        val drive = p / 3
        val wait = p / 6
        fun ease(f: Float) = f * f * (3 - 2 * f)
        return when {
            t < drive -> -1f + 2f * ease(t.toFloat() / drive)
            t < drive + wait -> 1f
            t < 2 * drive + wait -> 1f - 2f * ease((t - drive - wait).toFloat() / drive)
            else -> -1f
        }
    }

    /** A rover's left edge: it drives [Config.ROVER_RANGE] either side of its cell along the ground. */
    fun roverX(e: Entity, tick: Int): Float = e.x + (T - Config.ROVER_W) / 2 + Config.ROVER_RANGE * roverDrive(e, tick)

    /** Which way a rover faces (+1 right, -1 left): the way it last drove, for drawing. */
    fun roverFacing(e: Entity, tick: Int): Int {
        val t = roverBeat(e, tick)
        val drive = Config.ROVER_PERIOD / 3
        return if (t < drive + Config.ROVER_PERIOD / 6) 1 else -1
    }

    /** A meteor's state on a tick: quiet, falling (the warning: its shadow grows, harmless), or hitting the ground. */
    enum class Meteor { QUIET, FALLING, IMPACT }

    /** Ticks into a meteor spot's own beat (its phase comes from where it is, so a row of them falls one after another: a shower). */
    fun meteorBeat(e: Entity, tick: Int): Int = floorMod(tick + phase(e, Config.METEOR_PERIOD), Config.METEOR_PERIOD)

    fun meteorState(e: Entity, tick: Int): Meteor {
        val quiet = Config.METEOR_PERIOD - Config.METEOR_WARN_TICKS - Config.METEOR_IMPACT_TICKS
        val t = meteorBeat(e, tick)
        return when {
            t < quiet -> Meteor.QUIET
            t < quiet + Config.METEOR_WARN_TICKS -> Meteor.FALLING
            else -> Meteor.IMPACT
        }
    }

    /** How far through its fall a meteor is (0 when it appears high up, 1 as it lands), or -1 when it isn't falling: drawing only. */
    fun meteorFall(e: Entity, tick: Int): Float {
        val quiet = Config.METEOR_PERIOD - Config.METEOR_WARN_TICKS - Config.METEOR_IMPACT_TICKS
        val t = meteorBeat(e, tick) - quiet
        return if (t in 0 until Config.METEOR_WARN_TICKS) (t + 1).toFloat() / Config.METEOR_WARN_TICKS else -1f
    }

    /** The impact's left edge: [Config.METEOR_W] wide, centred in its cell, from the ground up [Config.METEOR_HEIGHT]. */
    fun meteorX(e: Entity): Float = e.x + (T - Config.METEOR_W) / 2

    /** A scorpion's left edge: it paces [Config.SCORPION_RANGE] either side of its cell along the ground. */
    fun scorpionX(e: Entity, tick: Int): Float =
        e.x + (T - Config.SCORPION_W) / 2 + Config.SCORPION_RANGE * wave(e, tick, Config.SCORPION_PERIOD)

    /** Which way a scorpion is pacing (+1 right, -1 left), for drawing. */
    fun scorpionFacing(e: Entity, tick: Int): Int = if (scorpionX(e, tick + 1) >= scorpionX(e, tick)) 1 else -1

    /**
     * A tumbleweed's bottom-left, [rollStart] being the tick it began rolling (null: it still sits
     * in its cell). It rolls left at [Config.TUMBLE_SPEED], bouncing up to [Config.TUMBLE_HOP].
     */
    fun tumbleX(e: Entity, tick: Int, rollStart: Int?): Float = tumbleX(e, tick, rollStart ?: NO_START)

    /** [tumbleX] with [rollStart] [NO_START] while it sits: nothing boxed (#23). */
    fun tumbleX(e: Entity, tick: Int, rollStart: Int): Float {
        val x = e.x + (T - Config.TUMBLE_SIZE) / 2
        return if (rollStart == NO_START) x else x - Config.TUMBLE_SPEED * (tick - rollStart)
    }

    fun tumbleY(e: Entity, tick: Int, rollStart: Int?): Float = tumbleY(e, tick, rollStart ?: NO_START)

    fun tumbleY(e: Entity, tick: Int, rollStart: Int): Float {
        if (rollStart == NO_START) return e.y
        val b = Config.TUMBLE_BOUNCE
        return e.y + Config.TUMBLE_HOP * DetMath.sin(PI * ((tick - rollStart) % b) / b).toFloat()
    }

    /** Has a rolling tumbleweed blown away (rolled its whole range)? */
    fun tumbleGone(tick: Int, rollStart: Int?): Boolean = tumbleGone(tick, rollStart ?: NO_START)

    fun tumbleGone(tick: Int, rollStart: Int): Boolean =
        rollStart != NO_START && Config.TUMBLE_SPEED * (tick - rollStart) > Config.TUMBLE_RANGE

    fun enemyCenterY(e: Entity, tick: Int, diveStart: Int?): Float = enemyCenterY(e, tick, diveStart ?: NO_START)

    /** [enemyCenterY] with [diveStart] [NO_START] for none: nothing boxed (#23). */
    fun enemyCenterY(e: Entity, tick: Int, diveStart: Int): Float {
        var cy = e.y + T / 2
        when (e.kind) {
            EntityKind.FLYER -> cy += Config.FLYER_AMP_Y * wave(e, tick, Config.FLYER_PERIOD)
            EntityKind.HOVERER -> cy += Config.HOVER_RANGE * wave(e, tick, Config.HOVER_PERIOD)
            EntityKind.DIVER -> cy -= diveDrop(tick, diveStart)
            EntityKind.FIRE_BAT -> cy -= fireBatDip(e, tick)
            EntityKind.JELLYFISH -> cy += jellyLift(e, tick)
            EntityKind.PUFFER -> cy = pufferCenterY(e, tick)
            else -> Unit
        }
        return cy
    }

    /** How far below its spot a diver is, [diveStart] being the tick it began its swoop. */
    fun diveDrop(tick: Int, diveStart: Int?): Float = diveDrop(tick, diveStart ?: NO_START)

    fun diveDrop(tick: Int, diveStart: Int): Float {
        if (diveStart == NO_START) return 0f
        val t = tick - diveStart
        val down = Config.DIVE_DOWN_TICKS
        val hold = Config.DIVE_HOLD_TICKS
        val up = Config.DIVE_UP_TICKS
        val f = when {
            t < 0 -> 0f
            t < down -> t.toFloat() / down
            t < down + hold -> 1f
            t < down + hold + up -> 1f - (t - down - hold).toFloat() / up
            else -> 0f
        }
        return f * Config.DIVE_DEPTH
    }

    /** Does a shooter fire on this tick? Squirrels and cannons keep their own beat. */
    fun fires(e: Entity, tick: Int): Boolean {
        val period = if (e.kind == EntityKind.SQUIRREL) Config.SQUIRREL_PERIOD else Config.CANNON_PERIOD
        return (tick + phase(e, period)) % period == 0
    }

    /**
     * A boss's shot: [HIGH] flies at head height (slide or jump), [LOW] rolls on the ground (hop),
     * [DROP] (the vulture's bone) falls from under the boss and lies on the ground (hop it).
     * [ARC] and [ARC_FAR] (the phoenix's fireballs) are thrown up and forward, arc down about 5 and
     * 8 tiles ahead of the runner, and burn on the ground a while (hop them).
     * [STRIKE_NEAR], [STRIKE_MID] and [STRIKE_FAR] (the storm eagle's) mark a spot on the ground
     * [strikeLead] ahead of the runner, strike it with lightning [strikeWarn] later, and leave it
     * crackling a while (hop it). [RING] and [RING_LOW] (the bat's sonic rings) fly at you slowly,
     * at head height (slide or jump) or along the roof (hop).
     */
    enum class BossShot {
        HIGH, LOW, DROP, ARC, ARC_FAR, STRIKE_NEAR, STRIKE_MID, STRIKE_FAR, RING, RING_LOW,
        // The giant crab's (world 8, appended): a claw snap along the ground (hop) or at head height
        // (slide), each after [Config.CLAW_TELL_TICKS] with that claw raised; a slow bubble at head
        // height; and a coral chunk tossed up that arcs down ahead and lies on the ground (hop it).
        CLAW_LOW, CLAW_HIGH, BUBBLE, CORAL,
        // The giant UFO's (world 9, appended): its tractor beam (a spot marked ahead, then beamed on:
        // it drags you back), a probe dropped from its hatch (it sinks and lies on the ground: hop
        // it), and a slow ray at head height (slide or jump). Each is told [Config.UFO_TELL_TICKS] ahead.
        BEAM, PROBE, RAY,
        // The Mecha Crow King's own (world 10, appended; his phase 3): a gear-saw that rolls at you
        // along the ground, bouncing (hop it), and a spinning gear thrown at head height (slide or jump).
        GEAR_SAW, GEAR_SPIN,
    }

    /** Is [s] one of the Mecha Crow King's own gears? */
    fun isGear(s: BossShot) = s == BossShot.GEAR_SAW || s == BossShot.GEAR_SPIN

    /** Is [s] one of the giant UFO's attacks? */
    fun isUfo(s: BossShot) = s == BossShot.BEAM || s == BossShot.PROBE || s == BossShot.RAY

    /** Is [s] one of the crab's claw snaps? */
    fun isClaw(s: BossShot) = s == BossShot.CLAW_LOW || s == BossShot.CLAW_HIGH

    /** Is [s] one of the storm eagle's lightning strikes? */
    fun isStrike(s: BossShot) = s == BossShot.STRIKE_NEAR || s == BossShot.STRIKE_MID || s == BossShot.STRIKE_FAR
    /**
     * A boss's beat, repeating every [period] ticks of its fight: it bobs with period [bob],
     * fires [shots] (tick in the beat to what), and swoops at [swoopAt] (and at every other beat tick
     * in [swoops], the bat's second dive): down to [Config.BOSS_SWOOP_Y], back past the player, up
     * high and forward again. Shots are fired while it bobs high, so they are dodged before it dips
     * low: the dips are the openings for a seed.
     */
    class BossPattern(
        val hp: Int,
        val period: Int,
        val bob: Int,
        val swoopAt: Int,
        val shots: Map<Int, List<BossShot>>,
        /** Every swoop's start in the beat, [swoopAt] first (an array, so finding one never allocates). */
        val swoops: IntArray = intArrayOf(swoopAt),
        /** It fights on foot ([CRAB]): it keeps ahead of you on the ground, and never bobs or swoops. */
        val walks: Boolean = false,
        /**
         * A fight in phases (the Mecha Crow King, batch 39): each its own pattern, with its own hearts,
         * beat, shots and swoops, fought in order, with a stagger between them. Empty for every other
         * boss, whose fight is this pattern alone.
         */
        val phases: List<BossPattern> = emptyList(),
        /**
         * Issue #177: the beat's guard windows, as start and end ticks in pairs (the end not in it):
         * in one, seeds bounce off (the crab's shell turned to you between its attacks). Its look
         * doesn't change. Empty for every other boss.
         */
        val guards: IntArray = intArrayOf(),
    ) {
        /** [shots] by tick of the beat (none: an empty list): looked up with no boxed key, every tick of a fight (#61). */
        internal val shotsByTick: Array<List<BossShot>> = Array(period) { shots[it] ?: emptyList() }

        /** What it fires at [fightTick] of its beat: `shots[fightTick % period] ?: emptyList()`, with no boxed key. */
        internal fun shotsAt(fightTick: Int): List<BossShot> {
            val c = fightTick % period
            return if (c < 0) emptyList() else shotsByTick[c]
        }
    }

    /** Is a boss in [phase] of its fight guarding at [fightTick] (seeds bounce off)? */
    fun guarding(p: BossPattern, phase: Int, fightTick: Int): Boolean {
        if (fightTick < 0) return false
        val q = phaseOf(p, phase)
        if (q.guards.isEmpty()) return false
        val c = fightTick % q.period
        var i = 0
        while (i < q.guards.size) {
            if (c >= q.guards[i] && c < q.guards[i + 1]) return true
            i += 2
        }
        return false
    }

    /** Phase [phase] of [p]'s fight: one of its [BossPattern.phases], or [p] itself for a fight without phases. */
    fun phaseOf(p: BossPattern, phase: Int): BossPattern = if (p.phases.isEmpty()) p else p.phases[phase]

    val CROW = BossPattern(
        Config.CROW_HP, period = 320, bob = 100, swoopAt = 200,
        shots = mapOf(10 to listOf(BossShot.HIGH), 110 to listOf(BossShot.LOW)),
    )
    val OWL = BossPattern(
        Config.OWL_HP, period = 280, bob = 80, swoopAt = 160,
        shots = mapOf(
            5 to listOf(BossShot.HIGH),
            15 to listOf(BossShot.LOW),
            // Both at once: only a jump clears them.
            85 to listOf(BossShot.HIGH, BossShot.LOW),
        ),
    )

    val HAWK = BossPattern(
        Config.HAWK_HP, period = 260, bob = 65, swoopAt = 140,
        shots = mapOf(
            5 to listOf(BossShot.HIGH),
            15 to listOf(BossShot.LOW),
            // Both at once, then another along the ground: one long jump clears all three.
            70 to listOf(BossShot.HIGH, BossShot.LOW),
            80 to listOf(BossShot.LOW),
            // Polish P3 (#86): a gust at head height on the way down, so the fight needs timing.
            95 to listOf(BossShot.HIGH),
        ),
    )

    /**
     * The vulture soars on a slower bob and attacks differently: it drops bones from under itself,
     * 8 tiles ahead, that land and lie on the ground (hop them), with a ground shot between them.
     * The most hits yet. Every bone is passed well before its swoop, so a slide never meets one.
     */
    val VULTURE = BossPattern(
        Config.VULTURE_HP, period = 300, bob = 120, swoopAt = 180,
        shots = mapOf(
            10 to listOf(BossShot.DROP),
            50 to listOf(BossShot.LOW),
            90 to listOf(BossShot.DROP),
        ),
    )

    /**
     * The phoenix attacks its own way: fireballs thrown up and forward that arc down ahead of you
     * and burn on the ground a while (a near and a far one together, then one more), with a shot
     * at head height in the gap before the last. The most hits yet. Every fireball is passed well
     * before its swoop.
     */
    val PHOENIX = BossPattern(
        Config.PHOENIX_HP, period = 300, bob = 90, swoopAt = 180,
        shots = mapOf(
            5 to listOf(BossShot.ARC, BossShot.ARC_FAR),
            70 to listOf(BossShot.ARC),
            100 to listOf(BossShot.HIGH),
        ),
    )

    /**
     * The storm eagle attacks its own way: it marks three spots on the ground far ahead at once
     * (12, 15 and 18 tiles), then strikes them with lightning one after another (50, 70 and 90
     * ticks later), each still a good way ahead of the runner when it strikes; each struck spot
     * crackles on the ground a while (hop it). Once the last spot is behind you it beats a gust at
     * head height (slide or jump), then swoops. The most hits yet. Every spot is passed well before
     * its swoop, and its long, slow bob leaves openings for a seed between the attacks. Polish P3
     * (#86): a first gust comes among the crackling spots, so a hop has to be timed between them.
     */
    val STORM_EAGLE = BossPattern(
        Config.EAGLE_HP, period = 340, bob = 110, swoopAt = 220,
        shots = mapOf(
            30 to listOf(BossShot.STRIKE_NEAR, BossShot.STRIKE_MID, BossShot.STRIKE_FAR),
            95 to listOf(BossShot.HIGH),
            150 to listOf(BossShot.HIGH),
        ),
    )

    /**
     * The giant bat attacks its own way: it dives twice a beat (each swoop passes
     * over a slide, then it climbs behind you and flies back ahead), and screeches sonic rings that
     * fly at you slowly, at head height (slide or jump) or along the roof (hop). More hits than any
     * boss before it. Every ring is past you well before the next dive comes down. Polish P3 (#86): a high
     * ring follows the low one closely, so the hop over one must be timed against the other, and
     * it was the hardest fight of the first seven worlds (the giant crab, World 8, is harder).
     */
    val BAT = BossPattern(
        Config.BAT_HP, period = 480, bob = 100, swoopAt = 190,
        shots = mapOf(
            10 to listOf(BossShot.RING),
            90 to listOf(BossShot.RING_LOW),
            110 to listOf(BossShot.RING),
            315 to listOf(BossShot.RING),
        ),
        swoops = intArrayOf(190, 360),
    )

    /**
     * The giant hermit crab (World 8) fights on foot in a tide pool: it scuttles along the ground
     * ahead of you and never swoops. Each claw snap is told [Config.CLAW_TELL_TICKS] ahead by that
     * claw raised (high: a snap at head height, slide; low: one along the ground, hop). It blows a
     * slow bubble at head height, and tosses coral chunks that arc down ahead of you and lie there.
     * The most hits of all. Its attacks come in pairs that must be timed against each other: a low
     * snap with a bubble hard behind it, a chunk lying where a snap must be hopped.
     */
    val CRAB = BossPattern(
        Config.CRAB_HP, period = 360, bob = 100, swoopAt = -1,
        shots = mapOf(
            10 to listOf(BossShot.CORAL),
            50 to listOf(BossShot.CLAW_LOW),
            62 to listOf(BossShot.BUBBLE),
            140 to listOf(BossShot.CLAW_HIGH),
            152 to listOf(BossShot.CLAW_LOW),
            230 to listOf(BossShot.CORAL),
            260 to listOf(BossShot.BUBBLE),
            300 to listOf(BossShot.CLAW_LOW),
            322 to listOf(BossShot.CLAW_HIGH),
        ),
        swoops = intArrayOf(),
        walks = true,
        // Issue #177: its shell turned to you in the lulls between its attack pairs, so a seed
        // lands only while it attacks (a masher no longer ends it faster than the World 3 hawk).
        guards = intArrayOf(15, 45, 70, 135, 160, 225, 235, 255, 270, 295, 330, 360),
    )

    /**
     * Is the crab's [claw] ([BossShot.CLAW_LOW]: held low and forward, or [BossShot.CLAW_HIGH]:
     * raised high) up at [fightTick] of its fight, about to snap? Its tell, [Config.CLAW_TELL_TICKS]
     * before each snap of that claw (drawing only; the two claws can both be up).
     */
    fun clawRaised(p: BossPattern, fightTick: Int, claw: BossShot): Boolean {
        if (fightTick < 0) return false
        val c = fightTick % p.period
        // The renderer asks twice a frame: the crab's beats are looked up in arrays made once, so this
        // allocates nothing (#299), as [ufoTell] does.
        val beats = if (p === CRAB) CRAB_BEATS.getValue(claw) else p.shots.filterValues { claw in it }.keys.toIntArray()
        for (beat in beats) {
            // The tell runs up to the snap, wrapping round the beat.
            val until = floorMod(beat - c, p.period)
            if (until in 1..Config.CLAW_TELL_TICKS) return true
        }
        return false
    }

    /** The beats of [CRAB]'s pattern at which it fires each of its shots (made once, for [clawRaised]). */
    private val CRAB_BEATS: Map<BossShot, IntArray> by lazy {
        BossShot.entries.associateWith { s -> CRAB.shots.filterValues { s in it }.keys.sorted().toIntArray() }
    }

    /** A crab shot's height as it flies: a low snap along the ground, a high one and a bubble at head height. */
    fun crabShotY(s: BossShot): Float = when (s) {
        BossShot.CLAW_LOW -> 2 * T
        else -> 2 * T + Config.CANNONBALL_HEIGHT
    }

    /** How fast a crab shot flies at you, and its size. */
    fun crabShotSpeed(s: BossShot): Float = if (s == BossShot.BUBBLE) Config.CRAB_BUBBLE_SPEED else Config.BOSS_SHOT_SPEED
    fun crabShotSize(s: BossShot): Float = if (s == BossShot.BUBBLE) Config.CRAB_BUBBLE_SIZE else Config.CLAW_SIZE

    /** Where the crab tosses a coral chunk from (its bottom-left), given its [box]: over its shell. */
    fun coralStartX(box: Box) = box.x + (box.w - Config.CORAL_SIZE) / 2
    fun coralStartY(box: Box) = box.top
    fun coralStartX(box: MutableBox) = box.x + (box.w - Config.CORAL_SIZE) / 2
    fun coralStartY(box: MutableBox) = box.top

    /**
     * Where a coral chunk tossed from ([x], [y]) lands on flat ground whose top is [groundTop] (its
     * left edge), flown tick by tick exactly as the game moves it.
     */
    fun coralLandX(x: Float, y: Float, groundTop: Float = 2 * T): Float {
        val s = EnemyShot(EntityKind.CRAB, x, y, Config.CORAL_VX, Config.CORAL_SIZE, vy = Config.CORAL_VY, falling = true)
        val groundRow = Level.row(groundTop) - 1
        var n = 0
        while (s.falling) {
            fall(s, Config.CORAL_GRAVITY) { _, row -> row <= groundRow }
            check(n++ < 1000) { "a coral chunk never landed" }
        }
        return s.x
    }

    /**
     * The giant UFO (World 9) hovers over the Moon on a slow bob. Each attack is told
     * [Config.UFO_TELL_TICKS] (the beam [Config.BEAM_TELL_TICKS]) before it lands: a ring of light
     * on the ground where its tractor beam will come down (keep running out of it), its hatch
     * glowing before it drops a probe that sinks and lies on the ground (hop it), and its eye
     * glowing before a slow ray at head height (slide or jump). The second-hardest fight: its pairs
     * catch you slowed in the beam, or in the air over a probe as the ray comes.
     */
    val UFO = BossPattern(
        Config.UFO_HP, period = 480, bob = 105, swoopAt = 355,
        shots = mapOf(
            10 to listOf(BossShot.BEAM),
            // Three pairs a beat: a probe, then a ray timed to come as you reach it lying there, so
            // the hop over the probe must be timed against the ray (and the first pair met slowed
            // by the beam). Tuned on the close-dodge measure (research/DIFFICULTY.md).
            40 to listOf(BossShot.PROBE),
            92 to listOf(BossShot.RAY),
            150 to listOf(BossShot.PROBE),
            200 to listOf(BossShot.RAY),
            260 to listOf(BossShot.PROBE),
            306 to listOf(BossShot.RAY),
        ),
    )

    /**
     * Is the UFO about to fire [shot] ([BossShot.PROBE]: its hatch glows; [BossShot.RAY]: its eye
     * glows) at [fightTick] of its fight? The tell, [Config.UFO_TELL_TICKS] before each (drawing
     * only). The beam's tell is its ring on the ground ([beamPhase]).
     */
    fun ufoTell(p: BossPattern, fightTick: Int, shot: BossShot): Boolean {
        if (fightTick < 0) return false
        val c = fightTick % p.period
        // The renderer asks every frame: the UFO's beats are looked up in arrays made once, so this allocates nothing.
        val beats = if (p === UFO) UFO_BEATS.getValue(shot) else p.shots.filterValues { shot in it }.keys.toIntArray()
        for (beat in beats) {
            val until = floorMod(beat - c, p.period)
            if (until in 1..Config.UFO_TELL_TICKS) return true
        }
        return false
    }

    /** The beats of [UFO]'s pattern at which it fires each of its shots (made once, for [ufoTell]). */
    private val UFO_BEATS: Map<BossShot, IntArray> by lazy {
        BossShot.entries.associateWith { s -> UFO.shots.filterValues { s in it }.keys.sorted().toIntArray() }
    }

    /** Where the beam is in its life: marked (the tell: a ring of light, harmless), beaming (it drags), or over. */
    enum class Beam { TELL, ON, OVER }

    fun beamPhase(age: Int): Beam = when {
        age < Config.BEAM_TELL_TICKS -> Beam.TELL
        age < Config.BEAM_TELL_TICKS + Config.BEAM_ON_TICKS -> Beam.ON
        else -> Beam.OVER
    }

    fun beamPhase(s: EnemyShot): Beam = beamPhase(s.travelled.toInt())

    /** The beam's left edge, marked when the runner's centre is at [playerCenterX]: [Config.BEAM_LEAD] ahead, centred there. */
    fun beamX(playerCenterX: Float): Float = playerCenterX + Config.BEAM_LEAD - Config.BEAM_W / 2

    /** Where the UFO drops a probe from (its bottom-left), given its [box]: its hatch, underneath. */
    fun probeStartX(box: Box) = box.x + (box.w - Config.PROBE_SIZE) / 2
    fun probeStartY(box: Box) = kotlin.math.max(box.y, 2 * T)
    fun probeStartX(box: MutableBox) = box.x + (box.w - Config.PROBE_SIZE) / 2
    fun probeStartY(box: MutableBox) = kotlin.math.max(box.y, 2 * T)

    /** The ray's bottom as it flies: at head height, through a standing head, over a slide. */
    const val RAY_Y = 2 * T + Config.RING_HEIGHT

    /**
     * The Mecha Crow King (World 10, the last boss) fights in three phases, a stagger between each
     * ([Config.KING_STAGGER_TICKS], no attacks). Phase 1 throws old foes' attacks: the vulture's
     * bones and the phoenix's fireballs, with a ground shot. Phase 2 the storm eagle's lightning and
     * the bat's sonic rings, on the bat's two-dive beat. Phase 3 is his own: gear-saws that roll and
     * bounce along the ground, a spinning gear at head height, and a dive. The most hits of all.
     */
    val KING_1 = BossPattern(
        Config.KING_HP_1, period = 300, bob = 110, swoopAt = 180,
        shots = mapOf(
            15 to listOf(BossShot.ARC, BossShot.ARC_FAR),
            50 to listOf(BossShot.DROP),
            75 to listOf(BossShot.LOW),
            110 to listOf(BossShot.DROP),
            135 to listOf(BossShot.LOW),
        ),
    )
    val KING_2 = BossPattern(
        Config.KING_HP_2, period = 480, bob = 100, swoopAt = 190,
        shots = mapOf(
            10 to listOf(BossShot.STRIKE_NEAR, BossShot.STRIKE_MID, BossShot.STRIKE_FAR),
            95 to listOf(BossShot.RING_LOW),
            110 to listOf(BossShot.RING),
            140 to listOf(BossShot.HIGH),
            315 to listOf(BossShot.RING_LOW),
            330 to listOf(BossShot.RING),
        ),
        swoops = intArrayOf(190, 360),
    )
    val KING_3 = BossPattern(
        Config.KING_HP_3, period = 420, bob = 80, swoopAt = 300,
        shots = mapOf(
            10 to listOf(BossShot.GEAR_SAW),
            30 to listOf(BossShot.GEAR_SPIN),
            95 to listOf(BossShot.GEAR_SAW),
            115 to listOf(BossShot.GEAR_SPIN),
            170 to listOf(BossShot.GEAR_SAW),
            190 to listOf(BossShot.GEAR_SPIN),
        ),
    )
    val CROW_KING = BossPattern(
        KING_1.hp + KING_2.hp + KING_3.hp, period = KING_1.period, bob = KING_1.bob, swoopAt = KING_1.swoopAt,
        shots = emptyMap(), phases = listOf(KING_1, KING_2, KING_3),
    )

    /**
     * The kind a boss's shot is made as: its own, but for the Mecha Crow King's old foes' attacks, made
     * as theirs (the vulture's bones, the phoenix's fireballs, the eagle's strikes, the bat's rings), so
     * they fly, land, burn, crackle and look exactly as they always did.
     */
    fun shotKind(boss: EntityKind, s: BossShot): EntityKind = if (boss != EntityKind.CROW_KING) boss else when (s) {
        BossShot.DROP -> EntityKind.VULTURE
        BossShot.ARC, BossShot.ARC_FAR -> EntityKind.PHOENIX
        BossShot.STRIKE_NEAR, BossShot.STRIKE_MID, BossShot.STRIKE_FAR -> EntityKind.STORM_EAGLE
        BossShot.RING, BossShot.RING_LOW -> EntityKind.BAT
        else -> boss
    }

    /** A gear-saw's bottom, [travelled] units into its roll: on the ground, bouncing up to [Config.GEAR_SAW_HOP]. */
    fun gearSawY(travelled: Float): Float =
        2 * T + Config.GEAR_SAW_HOP * kotlin.math.abs(DetMath.sin(PI * travelled / Config.GEAR_SAW_BOUNCE)).toFloat()

    /** The spinning gear's bottom as it flies: at head height, through a standing head, over a slide. */
    const val GEAR_SPIN_Y = 2 * T + Config.RING_HEIGHT

    /**
     * Where the phase-3 bell hangs when the runner's centre is at [playerCenterX]: over his arena,
     * [Config.KING_BELL_LEAD] ahead and [Config.KING_BELL_Y] high (a double jump and a throw reach it).
     */
    fun kingBellX(playerCenterX: Float): Float = playerCenterX + Config.KING_BELL_LEAD

    fun kingBellBox(playerCenterX: Float): Box =
        Box(kingBellX(playerCenterX), Config.KING_BELL_Y, Config.KING_BELL_SIZE, Config.KING_BELL_SIZE)

    /**
     * The fight tick a stagger begun at [staggerAt] ends, going on into [next] (the phase after it):
     * [Config.KING_STAGGER_TICKS] on, then on until [next]'s beat is out of its swoops, so he takes up
     * its hover exactly where he is (he never jumps).
     */
    fun staggerEnd(next: BossPattern, staggerAt: Int): Int {
        var t = staggerAt + Config.KING_STAGGER_TICKS
        while (swoopStart(next, t % next.period) >= 0) t++
        return t
    }

    /** Is a fight in phases, in [phase], staggering at [fightTick] (its stagger begun at [staggerAt], or -1)? */
    fun staggering(p: BossPattern, phase: Int, staggerAt: Int, fightTick: Int): Boolean =
        p.phases.isNotEmpty() && staggerAt >= 0 && fightTick < staggerEnd(p.phases[phase], staggerAt)

    /** What a boss in [phase] of its fight fires on this tick of it ([staggerAt]: its stagger's start, or -1): none while it staggers. */
    fun shotsAt(p: BossPattern, phase: Int, staggerAt: Int, fightTick: Int): List<BossShot> {
        if (staggering(p, phase, staggerAt, fightTick)) return emptyList()
        val q = phaseOf(p, phase)
        return q.shotsAt(fightTick)
    }

    fun pattern(kind: EntityKind) = when (kind) {
        EntityKind.CROW -> CROW
        EntityKind.OWL -> OWL
        EntityKind.HAWK -> HAWK
        EntityKind.VULTURE -> VULTURE
        EntityKind.PHOENIX -> PHOENIX
        EntityKind.STORM_EAGLE -> STORM_EAGLE
        EntityKind.BAT -> BAT
        EntityKind.CRAB -> CRAB
        EntityKind.UFO -> UFO
        EntityKind.CROW_KING -> CROW_KING
        else -> error("$kind is not a boss")
    }

    /** How far ahead of the runner's centre (when it is marked) a strike's spot is. */
    fun strikeLead(s: BossShot): Float = when (s) {
        BossShot.STRIKE_NEAR -> 12 * T
        BossShot.STRIKE_MID -> 15 * T
        BossShot.STRIKE_FAR -> 18 * T
        else -> error("$s is not a strike")
    }

    /** How long after it is marked a strike's bolt comes down (the warning). */
    fun strikeWarn(s: BossShot): Int = when (s) {
        BossShot.STRIKE_NEAR -> 50
        BossShot.STRIKE_MID -> 70
        BossShot.STRIKE_FAR -> 90
        else -> error("$s is not a strike")
    }

    /**
     * A strike's spot's left edge, marked when the runner's centre is at [playerCenterX] and he runs
     * [speed] a tick (wind, a speed strip or a power-up included). At the stage speed it is
     * [strikeLead] ahead; a faster runner gets it further out, so that, keeping that speed, his front
     * is still [STRIKE_CLEARANCE] short of it when its bolt ends.
     */
    fun strikeX(s: BossShot, playerCenterX: Float, speed: Float = Config.RUN_SPEED): Float {
        val reach = maxOf(0f, speed) * (strikeWarn(s) + Config.STRIKE_BOLT_TICKS) + Config.PLAYER_W / 2 + STRIKE_CLEARANCE
        return playerCenterX + maxOf(strikeLead(s) - Config.STRIKE_W / 2, reach)
    }

    /** How far ahead of the runner's front a strike's bolt always ends: two tiles (and a hair). */
    const val STRIKE_CLEARANCE = 2 * T + 1f

    /** Where a strike is in its life: marked (the warning: harmless), the bolt, crackling on the ground, or over. */
    enum class Strike { WARN, BOLT, CHARGED, OVER }

    /**
     * A strike [age] ticks after it was marked, its bolt coming down at [warn]. One over a pit
     * ([grounded] false) is over once its bolt has gone: nothing is left to crackle.
     */
    fun strikePhase(age: Int, warn: Int, grounded: Boolean): Strike = when {
        age < warn -> Strike.WARN
        age < warn + Config.STRIKE_BOLT_TICKS -> Strike.BOLT
        grounded && age < warn + Config.STRIKE_BOLT_TICKS + Config.STRIKE_CHARGE_TICKS -> Strike.CHARGED
        else -> Strike.OVER
    }

    fun strikePhase(s: EnemyShot): Strike = strikePhase(s.travelled.toInt(), s.delay, s.y >= 0f)

    /**
     * What of a strike hurts now (each [Config.HAZARD_INSET] in from its edges), or false for nothing:
     * its bolt, from where it lands right up out of the level; then the crackle on the ground,
     * [Config.STRIKE_CHARGE_H] high.
     */
    fun strikeHurts(s: EnemyShot, b: Box): Boolean = strikeHurts(s, b.x, b.y, b.w, b.h)

    /** [strikeHurts] the box at [x], [y], [w] wide and [h] high: the same sums, with no box made (#61). */
    fun strikeHurts(s: EnemyShot, x: Float, y: Float, w: Float, h: Float): Boolean {
        val i = Config.HAZARD_INSET
        return when (strikePhase(s)) {
            Strike.BOLT -> x < s.x + s.size - i && x + w > s.x + i && y + h > maxOf(s.y, 0f)
            Strike.CHARGED -> Box.overlaps(x, y, w, h, s.x + i, s.y, s.size - 2 * i, Config.STRIKE_CHARGE_H - i)
            else -> false
        }
    }

    /** Is beat tick [c] (ticks into [p]'s period) inside one of its swoops, climb back included? The swoop's start, or -1. */
    fun swoopStart(p: BossPattern, c: Int): Int {
        val len = Config.BOSS_SWOOP_TICKS + Config.BOSS_RETURN_TICKS
        for (s in p.swoops) if (c >= s && c < s + len) return s
        return -1
    }

    /** A fireball's speed along the run when thrown ([BossShot.ARC] near, [BossShot.ARC_FAR] far). */
    fun fireVx(shot: BossShot): Float = if (shot == BossShot.ARC_FAR) Config.FIRE_VX_FAR else Config.FIRE_VX_NEAR

    /**
     * One tick of a falling shot (a bone, or a fireball arcing): the pull of [gravity], its move
     * along the run, then either landing on [groundTop] (when [lands] says ground is below) or
     * falling on. Writes into [s]. [Game] and the arena checks both use it, so they agree exactly.
     */
    inline fun fall(s: EnemyShot, gravity: Float, lands: (x: Float, row: Int) -> Boolean) {
        s.vy = kotlin.math.max(s.vy - gravity, -Config.ROCK_MAX_FALL)
        s.x += s.vx // 0 for a bone: it falls straight down
        val r = Level.row(s.y + s.vy)
        val top = (r + 1) * Config.TILE
        if (s.y >= top - 0.01f && lands(s.x, r)) {
            s.y = top
            s.vy = 0f
            s.falling = false
        } else {
            s.y += s.vy
        }
    }

    /**
     * Where a phoenix fireball thrown as [shot] from ([x], [y]) lands on flat ground whose top is
     * [groundTop] (its left edge), simulated tick by tick exactly as the game moves it.
     */
    fun fireLandX(shot: BossShot, x: Float, y: Float, groundTop: Float = 2 * T): Float {
        val s = EnemyShot(EntityKind.PHOENIX, x, y, fireVx(shot), Config.FIRE_SIZE, vy = Config.FIRE_VY, falling = true)
        val groundRow = Level.row(groundTop) - 1
        var n = 0
        while (s.falling) {
            fall(s, Config.FIRE_GRAVITY) { _, row -> row <= groundRow }
            check(n++ < 1000) { "a fireball never landed" }
        }
        return s.x
    }

    /** Where a boss throws a fireball from (its bottom-left), given its [box] when it throws. */
    fun fireStartX(box: Box) = box.x + (box.w - Config.FIRE_SIZE) / 2
    fun fireStartY(box: Box) = kotlin.math.max(box.y, 2 * T)
    fun fireStartX(box: MutableBox) = box.x + (box.w - Config.FIRE_SIZE) / 2
    fun fireStartY(box: MutableBox) = kotlin.math.max(box.y, 2 * T)

    /**
     * A sonic ring's bottom as it flies: [BossShot.RING] at head height (through a standing head,
     * over a slide), [BossShot.RING_LOW] along the roof (standard ground, as the other bosses' shots).
     */
    fun ringY(shot: BossShot): Float = if (shot == BossShot.RING) 2 * T + Config.RING_HEIGHT else 2 * T

    /** The bottom of a boss on foot: standing on the usual ground (its tide pool's sand). */
    const val CRAB_Y = 2 * T

    private fun bossHover(p: BossPattern, t: Int) =
        Config.BOSS_HOVER_Y + Config.BOSS_BOB * DetMath.sin(2.0 * PI * (t % p.bob) / p.bob).toFloat()

    /**
     * A boss's box. [fightTick] is ticks since its fight began, or null while it still waits at
     * its spot. In the fight it keeps [Config.BOSS_LEAD] ahead of the player's centre
     * [playerCenterX], so the chase is the same at any arrival.
     */
    fun bossBox(e: Entity, fightTick: Int?, playerCenterX: Float, phase: Int = 0, staggerAt: Int = -1): Box {
        val m = bossBox(e, fightTick ?: NO_START, playerCenterX, phase, staggerAt, MutableBox())
        return Box(m.x, m.y, m.w, m.h)
    }

    /**
     * [bossBox] into [into], with [fightTick] [NO_START] when it is not in its fight: the same sums, but
     * no box, pair or boxed tick made, so drawing a boss every frame allocates nothing (#30).
     */
    fun bossBox(e: Entity, fightTick: Int, playerCenterX: Float, phase: Int, staggerAt: Int, into: MutableBox): MutableBox {
        val p = pattern(e.kind)
        val fighting = fightTick != NO_START
        if (p.walks) return into.set(
            (if (!fighting) e.x + T / 2 else playerCenterX + Config.BOSS_LEAD) - Config.BOSS_W / 2, CRAB_Y, Config.BOSS_W, Config.BOSS_H,
        )
        if (fighting && p.phases.isNotEmpty()) return into.set(
            phasedCenterX(p, phase, staggerAt, fightTick, playerCenterX) - Config.BOSS_W / 2,
            phasedCenterY(p, phase, staggerAt, fightTick) - Config.BOSS_H / 2, Config.BOSS_W, Config.BOSS_H,
        )
        val cx = if (!fighting) e.x + T / 2 else bossCenterX(p, fightTick, playerCenterX)
        val cy = if (!fighting) Config.BOSS_HOVER_Y else bossCenterY(p, fightTick)
        return into.set(cx - Config.BOSS_W / 2, cy - Config.BOSS_H / 2, Config.BOSS_W, Config.BOSS_H)
    }

    /**
     * A boss in phases: in its stagger, it eases over [Config.KING_STAGGER_EASE] ticks from where the
     * phase before left it to its next phase's hover, and hovers there (no swoop) to the stagger's
     * end; then it flies its phase's beat. The beat runs on the fight's clock all along.
     */
    private fun phasedCenterX(p: BossPattern, phase: Int, staggerAt: Int, t: Int, px: Float): Float {
        val q = p.phases[phase]
        if (staggerAt < 0 || phase == 0 || t >= staggerEnd(q, staggerAt)) return bossCenterX(q, t, px)
        // From where the phase before left him (his offset from the runner) to his hover ahead.
        val x0 = bossCenterX(p.phases[phase - 1], staggerAt, 0f)
        return px + x0 + (Config.BOSS_LEAD - x0) * staggerEase(t - staggerAt)
    }

    private fun phasedCenterY(p: BossPattern, phase: Int, staggerAt: Int, t: Int): Float {
        val q = p.phases[phase]
        if (staggerAt < 0 || phase == 0 || t >= staggerEnd(q, staggerAt)) return bossCenterY(q, t)
        val y0 = bossCenterY(p.phases[phase - 1], staggerAt)
        return y0 + (bossHover(q, t) - y0) * staggerEase(t - staggerAt)
    }

    /** How far through the stagger's ease a boss is, [dt] ticks into it: 0 to 1, smoothly. */
    private fun staggerEase(dt: Int): Float {
        val f = (dt.toFloat() / Config.KING_STAGGER_EASE).coerceIn(0f, 1f)
        return f * f * (3 - 2 * f)
    }

    private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f.coerceIn(0f, 1f)

    /** A boss's centre along the run at fight tick [t], the runner's centre at [px]: hovering ahead, or in a swoop and its climb back. */
    private fun bossCenterX(p: BossPattern, t: Int, px: Float): Float {
        val c = t % p.period
        // Which swoop it is in, if any (a boss with one swoop: its swoopAt).
        val swoopAt = swoopStart(p, c)
        val swoopEnd = swoopAt + Config.BOSS_SWOOP_TICKS
        val lead = Config.BOSS_LEAD
        val behind = Config.BOSS_BEHIND
        return when {
            swoopAt < 0 -> px + lead
            // Dive, then sweep back past the player.
            c < swoopEnd -> px + lerp(lead, behind, (c - swoopAt).toFloat() / Config.BOSS_SWOOP_TICKS)
            else -> {
                // Climb behind the player (under the HUD's corner), creep forward clear of it, rise
                // there, fly on high above any jump, and settle back to hover (issue #215).
                val f = (c - swoopEnd).toFloat() / Config.BOSS_RETURN_TICKS
                when {
                    f < 0.25f -> px + behind
                    f < 0.75f -> {
                        val u = (f - 0.25f) / 0.5f
                        when {
                            u < RETURN_CREEP -> px + lerp(behind, RISE_FROM_X, u / RETURN_CREEP)
                            u < RETURN_RISE -> px + lerp(RISE_FROM_X, RISE_TO_X, (u - RETURN_CREEP) / (RETURN_RISE - RETURN_CREEP))
                            else -> px + lerp(RISE_TO_X, lead, (u - RETURN_RISE) / (1f - RETURN_RISE))
                        }
                    }
                    else -> px + lead
                }
            }
        }
    }

    /**
     * The return's forward flight (issue #215), as shares of it: it creeps from behind the runner
     * to [RISE_FROM_X] at [Config.BOSS_UNDER_HUD_Y], rises to [Config.BOSS_HIGH_Y] while edging on
     * to [RISE_TO_X], then flies on high to its hover ahead.
     */
    private const val RETURN_CREEP = 0.24f
    private const val RETURN_RISE = 0.4f

    /**
     * Where (its centre's offset from the runner's) a boss's rise begins: its box and heart dots
     * just clear of the HUD's corner ([Config.HUD_CORNER_W]) on the screen, where the runner's
     * centre is drawn [Config.PLAYER_SCREEN_X] + half his width from the left.
     */
    val RISE_FROM_X = Config.HUD_CORNER_W - (Config.PLAYER_SCREEN_X + Config.PLAYER_W / 2) + Config.BOSS_W / 2 + Config.BOSS_HEARTS_LEFT

    /** ...and where it is high (over any jump) by: before its box could meet a jumping runner's (within [Config.PLAYER_W] of his centre). */
    val RISE_TO_X = -(Config.BOSS_W / 2 + Config.PLAYER_W)

    /** A boss's centre height at fight tick [t] (see [bossCenterX]). */
    private fun bossCenterY(p: BossPattern, t: Int): Float {
        val c = t % p.period
        val swoopAt = swoopStart(p, c)
        val swoopEnd = swoopAt + Config.BOSS_SWOOP_TICKS
        val backEnd = swoopEnd + Config.BOSS_RETURN_TICKS
        return when {
            swoopAt < 0 -> bossHover(p, t)
            c < swoopEnd -> {
                // Dive to swoop height over the first 30% of the swoop.
                val f = (c - swoopAt).toFloat() / Config.BOSS_SWOOP_TICKS
                lerp(bossHover(p, t - (c - swoopAt)), Config.BOSS_SWOOP_Y, f / 0.3f)
            }
            else -> {
                val f = (c - swoopEnd).toFloat() / Config.BOSS_RETURN_TICKS
                when {
                    // Behind the runner it climbs only as high as the HUD's corner allows (issue #215).
                    f < 0.25f -> lerp(Config.BOSS_SWOOP_Y, Config.BOSS_UNDER_HUD_Y, f / 0.25f)
                    f < 0.75f -> {
                        val u = (f - 0.25f) / 0.5f
                        when {
                            u < RETURN_CREEP -> Config.BOSS_UNDER_HUD_Y
                            u < RETURN_RISE -> lerp(Config.BOSS_UNDER_HUD_Y, Config.BOSS_HIGH_Y, (u - RETURN_CREEP) / (RETURN_RISE - RETURN_CREEP))
                            else -> Config.BOSS_HIGH_Y
                        }
                    }
                    else -> lerp(Config.BOSS_HIGH_Y, bossHover(p, t - c + backEnd), (f - 0.75f) / 0.25f)
                }
            }
        }
    }

    /** What a boss fires on this tick of its fight. */
    fun bossShots(kind: EntityKind, fightTick: Int): List<BossShot> {
        val p = pattern(kind)
        return p.shotsAt(fightTick)
    }

    /** Centre of a mace's ball, swinging below its pivot. */
    fun maceBall(e: Entity, tick: Int): Pair<Float, Float> = maceBallX(e, tick) to maceBallY(e, tick)

    /** The mace ball's centre, a coordinate at a time (no allocation, for drawing). */
    fun maceBallX(e: Entity, tick: Int): Float = e.x + T / 2 + Config.MACE_CHAIN * DetMath.sin(Config.MACE_SWING * wave(e, tick, Config.MACE_PERIOD))

    fun maceBallY(e: Entity, tick: Int): Float = e.y + T / 2 - Config.MACE_CHAIN * DetMath.cos(Config.MACE_SWING * wave(e, tick, Config.MACE_PERIOD))
}
