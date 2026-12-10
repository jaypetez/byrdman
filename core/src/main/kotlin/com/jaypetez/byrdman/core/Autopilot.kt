package com.jaypetez.byrdman.core

/**
 * A bot that plays the game by trying actions on copies of it.
 *
 * Each tick it checks whether doing nothing stays "clean" (no hit, no death, not stuck against
 * a wall, not dropping into a pit) for [horizon] ticks. If not, it tries its actions in
 * order: hops and jumps, a slide, a throw, then double jumps. It takes the first one that gets
 * clean past the trouble, at the last tick that action still works. In a boss fight, when
 * nothing needs dodging, it throws whenever a seed would hit the boss.
 *
 * It is not a fair player: it plays exact copies of the game several seconds ahead, past the
 * edge of the screen. What it proves is that a level *can* be cleared, not that a person would
 * see how. Tests use it to check every chunk and stage. The app uses it for demo mode.
 */
class Autopilot(
    private val horizon: Int = 45,
    private val allowThrow: Boolean = true,
    /**
     * Feather hunting (batch 27): when a feather of the run's tier ([Game.featherTier]) not yet
     * found is just ahead, it tries its actions for one that picks it up and lands clean (and
     * safe to play on from), at the last tick that still works. Off by default, so every other
     * use (demo mode, target times, content checks) plays exactly as before.
     */
    private val hunt: Boolean = false,
) {
    private val plan = ArrayDeque<Input>()

    /** A grab worked out for the state one tick on ([grabFor] is that state's step count), so it isn't searched twice. */
    private var grabNext: List<Input>? = null
    private var grabFor = -1L

    /** Without throws, the bot proves a level can be cleared by dodging alone. */
    private val runActions = if (allowThrow) ACTIONS else ACTIONS.filter { a -> a.none { it.throwSeed } }

    /** On the Moon (batch 38): the run's actions, then finer holds and double jumps for its long, floaty jumps. */
    private val moonActions = runActions + if (allowThrow) MOON_EXTRA else MOON_EXTRA.filter { a -> a.none { it.throwSeed } }

    /** Swimming: the stroke patterns, and a throw when throws are allowed. */
    private val swimActions = if (allowThrow) SWIM_ACTIONS + listOf(listOf(Input.THROW)) else SWIM_ACTIONS

    /** The actions to try now: the run's, or the ride's own (batch 31) while riding. */
    private fun actionsFor(game: Game): List<List<Input>> = when (game.ride) {
        // Swimming (batch 37): strokes and dives, only in the water, so runs without water play exactly as before.
        null -> when {
            game.swimming && game.rocketTicks == 0 -> swimActions
            // Low gravity (batch 38): only on the Moon, so every run elsewhere plays exactly as before.
            game.moon -> moonActions
            else -> runActions
        }
        RideKind.GLIDER -> GLIDER_ACTIONS
        RideKind.CART -> CART_ACTIONS
        RideKind.BOARD -> BOARD_ACTIONS
        RideKind.BUBBLE -> BUBBLE_ACTIONS
    }

    fun reset() {
        plan.clear()
        grabFor = -1L
    }

    fun decide(game: Game): Input {
        when (game.phase) {
            Phase.READY, Phase.GAME_OVER -> {
                plan.clear()
                return Input(jumpHeld = !game.lastHeld) // tap: press one tick, release the next
            }
            Phase.RESPAWNING, Phase.FINISHED -> {
                plan.clear()
                return Input.NONE
            }
            Phase.RUNNING -> Unit
        }
        plan.removeFirstOrNull()?.let { return it }
        if (game.lastHeld) return Input.NONE // must let go before the next press counts

        if (hunt) huntFeather(game)?.let { return it }

        val idle = cleanTicks(game, emptyList(), horizon)
        if (idle >= horizon) return when {
            allowThrow && throwHitsBoss(game) -> Input.THROW
            flipPays(game) -> commit(listOf(Input.JUMP, Input.NONE))
            else -> Input.NONE
        }
        val actions = actionsFor(game)

        val need = idle + PROGRESS
        val now = firstGood(game, need)
        if (now != null) {
            // Would the same fix still work one tick later? Then wait for it.
            val later = game.copy().also { it.step(Input.NONE) }
            if (idle > 1 && !isBad(later) && firstGood(later, need - 1) != null) return Input.NONE
            return commit(now)
        }
        if (idle > 1) return Input.NONE
        // Nothing gets clean and doing nothing fails next tick: take whatever lasts longest.
        return commit(actions.maxBy { cleanTicks(game, it, LIMIT) })
    }

    private fun commit(action: List<Input>): Input {
        plan.addAll(action)
        return plan.removeFirst()
    }

    /**
     * Feather hunting: the move to make now for the next feather ahead, or null to play as usual
     * (no feather in reach, or running on picks it up anyway). Waits while the same kind of grab
     * still works a tick later, like the dodges do, so it jumps as late as it can.
     */
    private fun huntFeather(game: Game): Input? {
        val target = nextFeather(game) ?: return null
        // Running on (as usual) gets it: nothing special to do.
        if (grabs(game, emptyList(), target)) return null
        val now = if (grabFor == game.steps) grabNext else firstGrab(game, target)
        grabFor = -1L
        now ?: return null
        val later = game.copy().also { it.step(Input.NONE) }
        if (!isBad(later)) {
            val next = firstGrab(later, target)
            if (next != null) {
                grabNext = next
                grabFor = later.steps
                return Input.NONE
            }
        }
        return commit(now)
    }

    /** The index of the first feather of the run's tier not yet found ahead of the bird, if it is within reach (else null). */
    private fun nextFeather(game: Game): Int? {
        val p = game.player
        for (i in game.feathers.indices) {
            if (game.featherFound(i)) continue
            val f = game.feathers[i]
            if (f.x + Config.TILE < p.x) continue
            return if (f.x - p.x <= HUNT_REACH) i else null
        }
        return null
    }

    private fun firstGrab(game: Game, target: Int): List<Input>? =
        actionsFor(game).firstOrNull { a -> a.none { it.throwSeed } && grabs(game, a, target) }

    /**
     * Does [action] (then nothing) pick up feather [target] and come back down clean, with the
     * usual play able to carry on from where it lands?
     */
    private fun grabs(game: Game, action: List<Input>, target: Int): Boolean {
        val g = game.copy()
        val bit = 1 shl target
        for (t in 0 until LIMIT) {
            g.step(action.getOrElse(t) { Input.NONE })
            if (isBad(g, duringAction = t < action.size)) return false
            val got = g.feathersTaken and bit != 0
            if (g.phase == Phase.FINISHED) return got
            if (!got) {
                // Gone past it: no use going on.
                if (g.player.x > g.feathers[target].x + 2 * Config.TILE) return false
                continue
            }
            if (t >= action.size && (g.player.onGround || g.ride?.flies == true || g.swimming)) {
                return cleanTicks(g, emptyList(), horizon) >= horizon || firstGood(g, PROGRESS) != null
            }
        }
        return false
    }

    /**
     * In a boss fight, with nothing to dodge: would a seed thrown now hit the boss (and count,
     * not bounce off), with the next [horizon] ticks still clean? Only then is a seed spent on it.
     * Seeds already in flight are discounted by comparing against not throwing.
     */
    private fun throwHitsBoss(game: Game): Boolean {
        if (game.boss == null || game.seeds == 0 || game.seedCooldown > 0) return false
        return bossDamage(game, Input.THROW) > maxOf(0, bossDamage(game, Input.NONE))
    }

    /** Hearts the boss loses in [horizon] ticks after [first] then nothing (in all its phases: [Game.bossHeartsLeft]), or -1 if that isn't clean. */
    private fun bossDamage(game: Game, first: Input): Int {
        val g = game.copy()
        val hp = g.bossHeartsLeft
        for (t in 0 until horizon) {
            g.step(if (t == 0) first else Input.NONE)
            if (isBad(g)) return -1
            if (g.boss == null) return hp
        }
        return hp - g.bossHeartsLeft
    }

    /**
     * On a snowboard in the air with nothing to dodge: would a flip now land clean and pay coins
     * (and the next [horizon] ticks stay clean)? Then it flips, for the coins.
     */
    private fun flipPays(game: Game): Boolean {
        if (game.ride != RideKind.BOARD || game.player.onGround || game.flipTicks > 0 || game.rideLanding) return false
        val g = game.copy()
        val before = g.flips
        for (t in 0 until LIMIT) {
            g.step(if (t == 0) Input.JUMP else Input.NONE)
            if (isBad(g)) return false
            if (g.player.onGround) return g.flips > before && cleanTicks(g, emptyList(), horizon) >= horizon
        }
        return false
    }

    /** The first action that stays clean for [need] ticks and then until on the ground. */
    private fun firstGood(game: Game, need: Int) = actionsFor(game).firstOrNull { good(game, it, need) }

    private fun good(game: Game, action: List<Input>, need: Int): Boolean {
        val g = game.copy()
        for (t in 0 until LIMIT) {
            if (g.phase == Phase.FINISHED) return true
            // A glider or bubble, or a swimmer, may stay up for a long while: clean that far is enough.
            if (t >= need && t >= action.size && (g.player.onGround || g.ride?.flies == true || g.swimming)) return true
            g.step(action.getOrElse(t) { Input.NONE })
            if (isBad(g, duringAction = t < action.size)) return false
        }
        return false
    }

    /** Ticks [action] (then nothing) stays clean, up to [limit]. */
    private fun cleanTicks(game: Game, action: List<Input>, limit: Int): Int {
        val g = game.copy()
        for (t in 0 until limit) {
            g.step(action.getOrElse(t) { Input.NONE })
            if (g.phase == Phase.FINISHED) return limit
            if (isBad(g, duringAction = t < action.size)) return t
        }
        return limit
    }

    /**
     * A hit (a shield absorbing it still counts), a death, dropping into a pit, or being pinned against a wall. Being pinned while an
     * action is still being input is allowed (that's how you get out of being pinned), and so
     * is rising along a wall (a spring at its foot), except in a chase.
     */
    private fun isBad(g: Game, duringAction: Boolean = false) =
        g.phase != Phase.RUNNING && g.phase != Phase.FINISHED ||
            GameEvent.HURT in g.events || GameEvent.SHIELD_BREAK in g.events || (g.player.blocked && g.player.vy <= 0f && !duringAction && !g.heldAtGate) || g.player.y < 0f ||
            // A glider or bubble pushed up a wall is stuck there (and heading for whatever tops it).
            (g.player.blocked && g.ride?.flies == true) ||
            // A glider keeps above the ground line: skimming a chasm's floor leaves no room to climb.
            (g.ride == RideKind.GLIDER && !g.player.onGround && g.player.y < GLIDE_FLOOR) ||
            // With a wall chasing you, every tick held up against a wall is ground lost.
            (g.chasing && g.player.blocked)

    companion object {
        /** How far ahead (world units) a feather is hunted: about the length of a full jump. */
        private const val HUNT_REACH = 8 * Config.TILE

        /** An action must stay clean this many ticks past where doing nothing failed. */
        private const val PROGRESS = 8
        private const val LIMIT = 240
        /** The ground line (the top of the usual two ground rows). */
        private const val GLIDE_FLOOR = 2 * Config.TILE

        private fun hold(ticks: Int) = List(ticks) { Input.JUMP } + Input.NONE
        private fun double(first: Int, gap: Int, second: Int) =
            List(first) { Input.JUMP } + List(gap) { Input.NONE } + List(second) { Input.JUMP } + Input.NONE

        /** In order of preference. */
        val ACTIONS: List<List<Input>> = listOf(
            hold(2), hold(5), hold(9), hold(14), hold(20), hold(28),
            listOf(Input.SLIDE),
            // Wait out a buffered jump press first, or it fires on landing and cancels the slide.
            List(3) { Input.NONE } + Input.SLIDE,
            List(Config.BUFFER_TICKS + 1) { Input.NONE } + Input.SLIDE,
            List(12) { Input.NONE } + Input.SLIDE,
            // Keep swiping down: fast-fall, then slide the moment you land.
            List(16) { Input.SLIDE },
            listOf(Input.THROW),
            double(10, 4, 12), double(20, 6, 16), double(28, 4, 24), double(28, 12, 24),
        )

        /**
         * Under the Moon's low gravity (batch 38), after [ACTIONS]: the holds in between, as a person
         * holds for as long as he likes (a floaty jump's length changes more with every tick held,
         * and the high jumper's more still), and double jumps pressed later in the long hang.
         */
        val MOON_EXTRA: List<List<Input>> = listOf(
            hold(3), hold(4), hold(7), hold(11), hold(17), hold(24), hold(34),
            double(14, 6, 14), double(20, 14, 20), double(30, 16, 24),
        )

        // Rides (batch 31). Used only while riding, so runs without rides play exactly as before.
        /** Glider: lift for a while (letting go sinks). */
        val GLIDER_ACTIONS: List<List<Input>> = listOf(hold(3), hold(6), hold(10), hold(15), hold(22), hold(30), hold(42), hold(60))
        /** Mine cart: its one jump. */
        val CART_ACTIONS: List<List<Input>> = listOf(hold(2))
        /** Snowboard: jumps of every height (a press in the air is a flip, harmless). */
        val BOARD_ACTIONS: List<List<Input>> = listOf(hold(2), hold(5), hold(9), hold(14), hold(20), hold(28))
        /** Bubble: dodge now, or a little later. */
        val BUBBLE_ACTIONS: List<List<Input>> = listOf(listOf(Input.JUMP, Input.NONE)) +
            listOf(4, 8, 14, 20).map { List(it) { Input.NONE } + Input.JUMP + Input.NONE }

        /**
         * Swimming (batch 37): a stroke now, two or three in a row, a stroke a little later, a dive,
         * or a dive then a stroke. Holding does nothing more than a tap in the water.
         */
        val SWIM_ACTIONS: List<List<Input>> = listOf(
            listOf(Input.JUMP, Input.NONE),
            listOf(Input.JUMP, Input.NONE) + List(8) { Input.NONE } + listOf(Input.JUMP, Input.NONE),
            listOf(Input.JUMP, Input.NONE) + List(14) { Input.NONE } + listOf(Input.JUMP, Input.NONE),
            listOf(Input.JUMP, Input.NONE) + List(6) { Input.NONE } + listOf(Input.JUMP, Input.NONE) + List(6) { Input.NONE } + listOf(Input.JUMP, Input.NONE),
            List(6) { Input.NONE } + listOf(Input.JUMP, Input.NONE),
            List(12) { Input.NONE } + listOf(Input.JUMP, Input.NONE),
            listOf(Input.SLIDE),
            List(6) { Input.SLIDE },
            List(3) { Input.SLIDE } + List(10) { Input.NONE } + listOf(Input.JUMP, Input.NONE),
        )
    }
}
