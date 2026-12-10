package com.jaypetez.byrdman.core

import kotlin.math.roundToInt

/**
 * Draws the game as text, one character per tile, for the command line and for test
 * failure messages. It uses the same characters as level text, plus `@` (the player)
 * and `*` (a seed in flight).
 */
object AsciiRenderer {
    fun render(game: Game, cols: Int = 60, behind: Int = 5): String {
        val p = game.player
        val first = Level.col(p.x) - behind
        val rows = Config.VIEW_ROWS
        val grid = Array(rows) { r -> CharArray(cols) { c -> game.tileAt(first + c, r).ch } }
        fun put(x: Float, y: Float, ch: Char) {
            val c = Level.col(x) - first
            val r = Level.row(y)
            if (c in 0 until cols && r in 0 until rows) grid[r][c] = ch
        }
        val t = Config.TILE
        for (e in game.entitiesToDraw((first - 10) * t - game.level.widestEntity, (first + cols + 10) * t)) {
            // On the hazard clock: a bell's slow (batch 39) holds them back.
            val now = game.hazardTick
            when (e.kind) {
                EntityKind.MOVER_H, EntityKind.MOVER_V, EntityKind.NEON, EntityKind.PENDULUM -> Motion.platformBox(e, now).let { b ->
                    var x = b.x
                    while (x < b.right - 1f) { put(x + 1f, b.y, e.kind.ch); x += t }
                }
                EntityKind.SAW, EntityKind.SAW_MOVING -> Motion.sawCenter(e, now).let { (x, y) -> put(x, y, e.kind.ch) }
                EntityKind.CRUSHER -> Motion.crusherBox(e, now).let { b ->
                    var x = b.x
                    while (x < b.right - 1f) { put(x + 1f, b.y + 1f, e.kind.ch); x += t }
                }
                EntityKind.MACE -> {
                    put(e.x, e.y, '+')
                    Motion.maceBall(e, now).let { (x, y) -> put(x, y, e.kind.ch) }
                }
                EntityKind.ROCK -> {
                    val rock = game.rock(e)
                    if (rock?.gone != true) put(e.x + t / 2, (rock?.y ?: e.y) + t / 2, e.kind.ch)
                }
                EntityKind.TUMBLEWEED -> if (!game.tumbleGone(e)) game.tumbleBox(e).let { b -> put(b.x + b.w / 2, b.y + b.h / 2, e.kind.ch) }
                EntityKind.FLYER, EntityKind.HOVERER, EntityKind.DIVER, EntityKind.SQUIRREL, EntityKind.CANNON, EntityKind.SCORPION, EntityKind.FIRE_BAT,
                EntityKind.PIGEON, EntityKind.JELLYFISH, EntityKind.PUFFER, EntityKind.ROVER, EntityKind.BEETLE, EntityKind.DRUMMER ->
                    if (!game.isDefeated(e)) game.enemyBox(e).let { b -> put(b.x + b.w / 2, b.y + b.h / 2, e.kind.ch) }
                // A cuckoo: its door on the ground; while out, the bird at head height too.
                EntityKind.CUCKOO -> {
                    put(e.x, e.y, e.kind.ch)
                    if (!game.isDefeated(e) && game.enemyActive(e)) game.enemyBox(e).let { b -> put(b.x + 1f, b.y + b.h / 2, '<') }
                }
                // A gear: its hub, and each tooth.
                EntityKind.GEAR -> {
                    put(e.x, e.y, e.kind.ch)
                    for (k in 0 until Config.GEAR_TEETH) put(Motion.gearToothX(e, now, k) + Config.GEAR_TOOTH_W / 2, Motion.gearToothTop(e, now, k) - 1f, '=')
                }
                // A piston: its column of '!' while it is out.
                EntityKind.PISTON -> {
                    if (Motion.pistonState(e, now) == Motion.Spout.FLAME) {
                        val y0 = Motion.pistonY(e, game.pistonFromCeiling(e))
                        var y = y0 + t / 2
                        while (y < y0 + Config.PISTON_REACH) { put(e.x, y, '!'); y += t }
                    }
                    put(e.x, e.y, e.kind.ch)
                }
                EntityKind.FIRE_SPOUT -> {
                    // Its flame, while it burns, is a column of '!'.
                    if (Motion.spoutState(e, now) == Motion.Spout.FLAME) {
                        var y = e.y + t / 2
                        while (y < e.y + Config.SPOUT_HEIGHT) { put(e.x, y, '!'); y += t }
                    }
                    put(e.x, e.y, e.kind.ch)
                }
                EntityKind.LIGHTNING -> {
                    // Its bolt, while it strikes, is a column of '|' under its cloud ('z').
                    if (Motion.lightningState(e, now) == Motion.Lightning.STRIKE) {
                        var y = e.y + t / 2
                        while (y < e.y + Config.LIGHTNING_HEIGHT) { put(e.x, y, '|'); y += t }
                    }
                    put(e.x, e.y + Config.LIGHTNING_HEIGHT + t / 2, e.kind.ch)
                }
                // A chimney's puff of soot, likewise, is a column of '!' over it.
                EntityKind.SMOKE -> {
                    if (Motion.smokeState(e, now) == Motion.Spout.FLAME) {
                        var y = e.y + t / 2
                        while (y < e.y + Config.SMOKE_HEIGHT) { put(e.x, y, '!'); y += t }
                    }
                    put(e.x, e.y, e.kind.ch)
                }
                // A meteor spot: '?' on the ground, its impact a column of '!' over it.
                EntityKind.METEOR -> {
                    if (Motion.meteorState(e, now) == Motion.Meteor.IMPACT) {
                        var y = e.y + t / 2
                        while (y < e.y + Config.METEOR_HEIGHT) { put(e.x, y, '!'); y += t }
                    }
                    put(e.x, e.y, e.kind.ch)
                }
                EntityKind.CROW, EntityKind.OWL, EntityKind.HAWK, EntityKind.VULTURE, EntityKind.PHOENIX, EntityKind.STORM_EAGLE, EntityKind.BAT, EntityKind.CRAB,
                EntityKind.UFO, EntityKind.CROW_KING -> Unit // drawn over the shots, below
                else -> if (!game.isTaken(e) || e.kind == EntityKind.CHECKPOINT || e.kind == EntityKind.FINISH) put(e.x, e.y, e.kind.ch)
            }
        }
        for (s in game.seedsInFlight) put(s.x, s.y, '*')
        for (s in game.enemyShots) {
            if (s.strike) {
                // A storm eagle's strike: its marked spot is 'x', its bolt a column of '|', its crackle '%'.
                when (Motion.strikePhase(s)) {
                    Motion.Strike.WARN -> put(s.x + s.size / 2, maxOf(s.y, 0f) + 1f, 'x')
                    Motion.Strike.BOLT -> { var y = maxOf(s.y, 0f) + 1f; while (y < rows * t) { put(s.x + s.size / 2, y, '|'); y += t } }
                    Motion.Strike.CHARGED -> put(s.x + s.size / 2, s.y + 1f, '%')
                    Motion.Strike.OVER -> Unit
                }
                continue
            }
            if (s.beam) {
                // A UFO's tractor beam: its ring 'o' on the ground, then a column of ':' while it beams.
                if (Motion.beamPhase(s) == Motion.Beam.TELL) put(s.x + s.size / 2, s.y + 1f, 'o')
                if (Motion.beamPhase(s) == Motion.Beam.ON) { var y = s.y + 1f; while (y < rows * t) { put(s.x + s.size / 2, y, ':'); y += t } }
                continue
            }
            put(s.x + s.size / 2, s.y + s.size / 2, when (s.kind) { EntityKind.CANNON -> '0'; EntityKind.PHOENIX -> '"'; EntityKind.BAT -> '('; else -> ',' })
        }
        // Bosses last, so a bone dropped from right under the vulture doesn't hide it.
        for (e in game.entitiesToDraw((first - 10) * t - game.level.widestEntity, (first + cols + 10) * t)) {
            if (e.kind.boss && !game.isDefeated(e)) game.bossBox(e).let { b -> put(b.x + b.w / 2, b.y + b.h / 2, e.kind.ch) }
        }
        put(p.centerX, p.y + 1f, '@')
        if (!p.sliding) put(p.centerX, p.y + Config.PLAYER_H - 1f, '@')

        val status = "${game.phase} ${game.stageId} hearts=${game.hearts} seeds=${game.seeds} " +
            "coins=${game.coinsCollected} big=${game.bigCoinsCollected}/${game.totalBigCoins} score=${game.score} " +
            "tick=${game.tick} x=${p.x.roundToInt()}" + (if (game.boss != null) " boss=${game.bossHp}" else "") + (game.deathCause?.let { " died: $it" } ?: "")
        return status + "\n" + (rows - 1 downTo 0).joinToString("\n") { grid[it].concatToString() }
    }
}
