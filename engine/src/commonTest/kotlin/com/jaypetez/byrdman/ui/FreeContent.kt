package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.PowerUps
import kotlinx.datetime.LocalDate

/**
 * What free content moves (#155, #156): a player without Full Flight plays, with the autopilot and
 * through the real calls (`Menu.finishedRun`, then `Goals.record`), every free stage (Training,
 * Worlds 1 and 2), an Endless run with power-ups, a daily and a Zen run. [reached] is every
 * mission counter that moved: each event mission's kind must be in it. Worked out once per test run.
 */
object FreeContent {
    /** The mission kinds free play moved: by their lifetime stat, their own [GameEvent], or Zen's distance. */
    val reached: Set<MissionKind> by lazy { play() }

    private fun play(): Set<MissionKind> {
        val p = Progress()
        val m = Menu(Content.default, p, Settings(tutorialDone = true)) { LocalDate(2026, 11, 28) }
        m.setFullFlight(false, Entitlement.NONE)
        val seen = HashSet<GameEvent>()
        var zen = 0
        fun run(game: Game, ticks: Int, bot: Autopilot = Autopilot()) {
            var t = 0
            while (game.phase != Phase.FINISHED && game.phase != Phase.GAME_OVER && t++ < ticks) {
                game.step(bot.decide(game))
                seen += game.events
                if (GameEvent.FINISHED in game.events) m.finishedRun(game)
                p.goals.record(game.events, game, p)
            }
        }
        for (s in Content.default.stages.filter { FullFlightRules.playable(it.id, fullFlight = false) }) run(Game.stage(s.id), 60 * 600)
        // A feather hunt in World 1 (feathers are found on purpose, as a player does).
        run(Game.stage("1-1", featherTier = 1), 60 * 600, Autopilot(hunt = true))
        run(Game.endless(7L, powerUps = PowerUps(on = true)), 60 * 240)
        run(Game.daily(20418L), 60 * 600)
        val z = Game.zen(3L)
        val x0 = z.player.x
        run(z, 60 * 30)
        zen = (z.player.x - x0).toInt()
        return MissionKind.entries.filter { k ->
            when {
                k.stat != null -> p.goals[k.stat] > 0
                k.event != null -> k.event in seen
                k == MissionKind.ZEN_DISTANCE -> zen > 0
                else -> false
            }
        }.toSet()
    }
}
