package com.jaypetez.byrdman

import com.jaypetez.byrdman.core.GameEvent

/**
 * The game loop's clock (#170): turns elapsed time into whole game ticks, and says how far the
 * time left over is into the next tick. The simulation only ever runs whole ticks; the fraction
 * is for drawing between them, so a slowed game (GAME SPEED 70% or 85%) or a screen that isn't
 * 60 Hz never shows the same picture twice in a row while the bird moves. No Android types: unit-tested.
 */
class FrameClock {
    /** Time banked towards the next tick, in nanoseconds. */
    var acc = 0L
        private set

    /** Banks [elapsedNanos] (at most [MAX_STEP_NANOS], so a hitch doesn't fast-forward the game). */
    fun add(elapsedNanos: Long) {
        acc += minOf(elapsedNanos, MAX_STEP_NANOS)
    }

    /** Takes one whole tick of [tickNanos] from the bank if there is one. The loop ticks the game once per true. */
    fun takeTick(tickNanos: Long): Boolean {
        if (acc < tickNanos) return false
        acc -= tickNanos
        return true
    }

    /** Forgets the banked time (tests' manual ticks: the clock no longer moves the game). */
    fun clear() {
        acc = 0
    }

    /** How far into the next tick the banked time is: `acc / tickNanos`, 0 up to (not quite) 1. */
    fun fraction(tickNanos: Long): Float = (acc.toFloat() / tickNanos).coerceIn(0f, 1f)

    /**
     * The fraction the loop draws its frame at. Tests stepping by hand ([manualTicks]) and a game
     * that didn't move on the last tick ([steppedLastTick] false: paused, a menu, a tutorial
     * prompt) draw the last tick as it is (1); otherwise [fraction].
     */
    fun drawFraction(manualTicks: Boolean, steppedLastTick: Boolean, tickNanos: Long): Float =
        if (manualTicks || !steppedLastTick) 1f else fraction(tickNanos)

    companion object {
        const val MAX_STEP_NANOS = 250_000_000L

        /** One tick's length at [gameSpeed] percent of full speed: at 70% a tick lasts 1/0.7 as long. */
        fun tickNanos(ticksPerSecond: Int, gameSpeed: Int): Long = 1_000_000_000L * 100 / (ticksPerSecond * gameSpeed)
    }
}

/**
 * Where the bird was on the last two game ticks, so a frame drawn between them can put him (and
 * the camera that follows him) part way (#170). Looks only: the game never sees it.
 *
 * [push] after each tick; [x] and [y] give the point [fraction] of the way from the tick before to
 * the last one. A respawn or a new run (its tick's events say so) and any jump bigger than [SNAP]
 * in one tick (a portal) are not blended: he is drawn where he is. The ghost's bird has one too.
 */
class TickBlend {
    private var prevX = 0f
    private var prevY = 0f
    var curX = 0f
        private set
    var curY = 0f
        private set
    private var has = false

    /**
     * The bird's position after a tick, and that tick's [events]. A respawn is a cut however close
     * the respawn spot is to where he fell: he must not slide back there.
     */
    fun push(x: Float, y: Float, events: List<GameEvent> = emptyList()) {
        val far = has && (kotlin.math.abs(x - curX) > SNAP || kotlin.math.abs(y - curY) > SNAP)
        val cut = GameEvent.RESPAWNED in events || GameEvent.STARTED in events
        if (!has || far || cut) {
            prevX = x
            prevY = y
        } else {
            prevX = curX
            prevY = curY
        }
        curX = x
        curY = y
        has = true
    }

    /** Forgets both ticks (a new game): the next [push] starts again with no blend. */
    fun reset() {
        has = false
    }

    /**
     * True when the last [push] was ([x], [y]): the game hasn't moved him some other way since
     * (a new game, a practice retry) that this didn't see. Only then is a blend drawn.
     */
    fun matches(x: Float, y: Float): Boolean = has && x == curX && y == curY

    fun x(fraction: Float): Float = prevX + (curX - prevX) * fraction
    fun y(fraction: Float): Float = prevY + (curY - prevY) * fraction

    companion object {
        /** World units: a move this far in one tick is a jump cut, not motion (the fastest run is a few units a tick). */
        const val SNAP = 48f
    }
}
