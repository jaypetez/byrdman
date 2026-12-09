package com.jaypetez.byrdman.core

/**
 * A practice session on one stage: a [Game.practice] run plus the point it goes back to.
 *
 * The point starts as the run's chosen start (the stage start or a checkpoint, see
 * [Game.practice]). [drop] freezes the run where it is now as the new point: a deep [Game.copy],
 * so going back plays out exactly as it would have from there (floods, chases, bosses, timers
 * and all). [retry] hands out a fresh copy of the point; [step] does that on its own the tick
 * the run dies, with no respawn delay. [backToStart] forgets the flag. Nothing here reads a
 * clock or keeps a score.
 */
class Practice(start: Game) {
    init {
        require(start.practice) { "a practice session needs a practice run (Game.practice)" }
    }

    /** The chosen start (stage start or checkpoint), as it was before the first tap. Never stepped. */
    private val start: Game = start.copy()

    /** The frozen point retries go back to. Never stepped: only copies of it are played. */
    private var point: Game = this.start

    /** True once a flag was dropped mid-run (false while the point is the chosen start). */
    var flagged = false
        private set

    /** Where the point is (where the player stood then), to draw the flag at. */
    val pointX: Float get() = point.player.x
    val pointY: Float get() = point.player.y

    /** Retries so far, deaths and RETRY taps alike. */
    var retries = 0
        private set

    /** Deaths this session (each one went back to the point): what the results show. */
    var deaths = 0
        private set

    /** Why a flag can't be dropped now ([refusal]). */
    enum class NoFlag {
        /** Not a run of this session's stage, or not waiting or running (dying, finished, over). */
        NOT_NOW,

        /** In mid-air: it could be a doomed fall (into a pit with the air jump spent). */
        MID_AIR,

        /**
         * On the ground, but the run dies on its own before the player could react (#268): sand
         * about to swallow the bird, a chasing wall about to catch him, a crumbling tile about to
         * drop him into a pit, a flood about to reach him. Every retry would die at once.
         */
        NOT_SAFE,
    }

    /**
     * Why [game] can't be frozen as a flag now, or null when it can: a practice run of this
     * session's stage, waiting or running (not dying, finished or over), with the player standing
     * on something ([NoFlag.MID_AIR] otherwise), that doesn't die by itself within
     * [REACT_TICKS] with no input ([NoFlag.NOT_SAFE]). The look-ahead plays a copy: [game] is
     * never stepped, so the flag is still an exact copy of the run.
     */
    fun refusal(game: Game): NoFlag? {
        if (!game.practice || game.stageId != point.stageId || game.iron != point.iron || game.bird != point.bird) return NoFlag.NOT_NOW
        if (game.phase != Phase.READY && game.phase != Phase.RUNNING) return NoFlag.NOT_NOW
        if (!game.player.onGround) return NoFlag.MID_AIR
        if (doomed(game)) return NoFlag.NOT_SAFE
        return null
    }

    /** Whether [game] could be frozen as a flag now (see [refusal]). */
    fun canDrop(game: Game): Boolean = refusal(game) == null

    /** A copy of [game] left alone for [REACT_TICKS] dies: a flag here would kill every retry at once. */
    private fun doomed(game: Game): Boolean {
        if (game.phase != Phase.RUNNING) return false
        // The pause menu asks every frame while the run stands still: look ahead once per state.
        if (game === lookedAt && game.steps == lookedAtSteps) return lookedDoomed
        val g = game.copy()
        var dies = false
        for (i in 0 until REACT_TICKS) {
            g.step(Input.NONE)
            if (died(g)) {
                dies = true
                break
            }
            if (g.phase != Phase.RUNNING) break
        }
        lookedAt = game
        lookedAtSteps = game.steps
        lookedDoomed = dies
        return dies
    }

    /** The last run [doomed] looked ahead from, at which step, and what it found. */
    private var lookedAt: Game? = null
    private var lookedAtSteps = -1L
    private var lookedDoomed = false

    companion object {
        /**
         * How long a retry from a flag must survive with no input (#268): a quarter of a second,
         * more than a child needs to see where they are and press jump.
         */
        const val REACT_TICKS = Config.TICKS_PER_SECOND / 4
    }

    /** Freezes [game] as the point to come back to, if [canDrop]; returns whether the flag was dropped. */
    fun drop(game: Game): Boolean {
        if (!canDrop(game)) return false
        point = game.copy()
        flagged = true
        return true
    }

    /** Forgets the flag: retries go back to the chosen start again. */
    fun backToStart() {
        point = start
        flagged = false
    }

    /** A fresh run from the point, exactly as it was frozen. [afterDeath]: the run it replaces died. */
    fun retry(afterDeath: Boolean = false): Game {
        retries++
        if (afterDeath) deaths++
        return point.copy()
    }

    /** True when [game] just died: a practice run goes straight back to the point. */
    fun died(game: Game) = GameEvent.DIED in game.events

    /**
     * Steps [game] one tick with [input] and returns the game to play on: [game] itself, or a
     * fresh retry from the point if it died this tick.
     */
    fun step(game: Game, input: Input): Game {
        game.step(input)
        return if (died(game)) retry(afterDeath = true) else game
    }
}
