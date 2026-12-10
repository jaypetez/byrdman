package com.jaypetez.byrdman.core

/** Small hand-made levels and helpers shared by the tests. */
object TestLevels {
    const val GROUND_TOP = 36f

    /**
     * How many columns past a ride's end it may still be coming down, plus a margin: a glider or
     * bubble from the top of the level at its landing sink (a bubble's dodge may still be running),
     * a cart or board from a full jump started at the end.
     */
    fun landingWindow(kind: RideKind): Int {
        val fall = Config.VIEW_ROWS * Config.TILE - Config.PLAYER_H - GROUND_TOP
        val along = Config.RUN_SPEED * kind.speed
        val dist = when (kind) {
            RideKind.GLIDER -> fall / Config.GLIDER_LAND_SINK * along
            RideKind.BUBBLE -> fall / Config.BUBBLE_LAND_SINK * along + Config.BUBBLE_DASH_TICKS * Config.BUBBLE_DASH_SPEED
            RideKind.CART -> 2 * Config.CART_JUMP / Config.GRAVITY * along
            RideKind.BOARD -> 2 * Config.JUMP_VELOCITY / Config.GRAVITY * along
        }
        return kotlin.math.ceil((dist / Config.TILE).toDouble()).toInt() + 3
    }

    /**
     * The ride whose controlled stretch or uncontrolled descent covers column [col] of [level]: from
     * its marker's column through its end column and its landing window. A feather there could only
     * be taken by how the ride happened to end, not by a move of its own.
     */
    fun rideOrLandingAt(level: Level, col: Int): RideSection? = level.rides.firstOrNull { r ->
        col >= Level.col(r.from) && col <= Level.col(r.to) + landingWindow(r.kind)
    }

    /** Flat ground [width] tiles long, with [rows] placed above the two ground rows (top first). */
    fun flat(width: Int = 400, vararg above: String): Game {
        val pad = above.map { it.padEnd(width, '.') }
        return Game.fromRows(*(pad + "#".repeat(width) + "#".repeat(width)).toTypedArray())
    }

    /** A running game: the first press starts it, then one released tick. */
    fun Game.started(): Game = apply {
        step(Input.JUMP)
        step(Input.NONE)
    }

    fun Game.run(ticks: Int, input: Input = Input.NONE) = repeat(ticks) { step(input) }

    /** Steps with no input until [cond] holds; fails after [limit] ticks. */
    fun Game.until(limit: Int = 2000, cond: Game.() -> Boolean) {
        var t = 0
        while (!cond()) {
            check(t++ < limit) { "condition not met in $limit ticks\n${AsciiRenderer.render(this)}" }
            step(Input.NONE)
        }
    }

    /** Plays [game] with the autopilot until it finishes, ends or [limit] ticks pass. */
    fun playOut(game: Game, limit: Int = 60 * 60 * 5): Recorder {
        val rec = Recorder(game)
        val bot = Autopilot()
        var t = 0
        while (t++ < limit && game.phase != Phase.FINISHED && game.phase != Phase.GAME_OVER) rec.step(bot.decide(game))
        return rec
    }
}
