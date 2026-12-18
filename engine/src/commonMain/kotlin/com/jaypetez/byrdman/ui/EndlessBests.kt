package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Mode

/**
 * Which Endless best a game may change, and how the title shows the two (see [Progress]):
 * [Progress.endlessPowerBest] for runs with power-ups (every run from the menus) and
 * [Progress.endlessBest], the **classic** best, kept on the app's old separate key too.
 */
object EndlessBests {
    /**
     * The score [game] may write to the classic best's key, or null when it may not: only an
     * Endless run without power-ups (straight into a game from adb or tests) is a classic run.
     * [score] is the game's best by default; a paused run passes its [Game.recordScore].
     */
    fun classicScore(game: Game, score: Int = game.best): Int? =
        score.takeIf { game.mode == Mode.ENDLESS && !game.zen && !game.powerUps.on }

    /**
     * The app is going to the background with [game] on hold: banks a record set mid-run, in case
     * the process is killed before the run ends. A power-up run's goes into [progress] (saved
     * next, with the rest of it); the returned score, if any, is a classic run's for the old key.
     */
    fun onPause(progress: Progress?, game: Game): Int? {
        if (game.mode == Mode.ENDLESS && !game.zen && game.powerUps.on) progress?.recordEndless(game.recordScore)
        return classicScore(game, game.recordScore)
    }

    /**
     * The app is leaving ([GameHost.savedOnLeave] on iOS, `MainActivity.onPause` on Android): [onPause],
     * with [menu]'s progress while a run is on hold ([Menu.inRun]): the run screen, and Settings, a grown-up
     * check or the licences opened from its pause menu (#152). Elsewhere, only a classic score is returned.
     */
    fun onLeave(menu: Menu?, game: Game): Int? = onPause(menu?.takeIf { it.inRun(it.screen) }?.progress, game)

    /**
     * One-time repair of a save damaged by issue #82: before the fix every power-up run also wrote
     * the old key ([keyBest]), and each launch folded it into the classic best, so the classic best
     * came to equal the power-up best. When it does (from either place), that classic best was a
     * power-up score: it is dropped. Returns what of the old key is still to be trusted.
     */
    fun repairClassic(progress: Progress, keyBest: Int): Int {
        val power = progress.endlessPowerBest
        if (power == 0 || maxOf(progress.endlessBest, keyBest) != power) return keyBest
        if (progress.endlessBest == power) progress.endlessBest = 0
        return if (keyBest == power) 0 else keyBest
    }

    /**
     * The title's lines: the Endless best after the stars, and the small classic best under it
     * (or null). With no power-up run yet, the classic best is the one line, never "best 0".
     */
    fun titleLines(progress: Progress): Pair<String, String?> {
        val stars = Counts.stars(progress.totalStars())
        val power = progress.endlessPowerBest
        val classic = progress.endlessBest
        return when {
            power == 0 && classic > 0 -> Text.format("endless_best_classic", stars, classic) to null
            classic > 0 -> Text.format("endless_best", stars, power) to Text.format("endless_classic_best", classic)
            else -> Text.format("endless_best", stars, power) to null
        }
    }
}
