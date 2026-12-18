package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.ResumePoint
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.core.TargetTimes

/**
 * Which run is kept to play on after Android kills the app in the background (#246), and what a
 * resumed clear's result says about its time.
 */
object ResumeRules {
    /**
     * The run to keep as the app goes to the background: the stage run on hold ([inRun]: paused, or
     * Settings opened from its pause menu), unless it is a [demo] (autopilot) run, a [void] one
     * (progress was reset during it), or the tutorial's first run ([tutorialFirstRun]: its prompts
     * wait for moves from the start). Null clears what was kept. [Game.resumePoint] turns down the
     * runs that can't be kept (Iron, practice, bonus, finished, not started).
     */
    fun keep(game: Game, inRun: Boolean, demo: Boolean, void: Boolean, tutorialFirstRun: Boolean): ResumePoint? =
        if (inRun && !demo && !void && !tutorialFirstRun) game.resumePoint() else null

    /** The tutorial's first run: the tutorial stage, coached ([coaching]), before the tutorial is done. */
    fun tutorialFirstRun(stageId: String, coaching: Boolean, tutorialDone: Boolean) =
        stageId == Tutorial.STAGE && coaching && !tutorialDone

    /**
     * The result screen's time line, shown only once the time star is open ([timeStarOpen]: the
     * stage has 3 stars) and the stage has a target: the time against the target, or for a resumed
     * run, whose clock was broken, that it earns no time star. Null otherwise.
     */
    fun timeNote(r: StageResult, timeStarOpen: Boolean): String? = when {
        r.targetTicks <= 0 || !timeStarOpen -> null
        r.resumed -> Words.RESUMED_RESULT
        else -> Text.format("results_time_target", TargetTimes.format(r.ticks), TargetTimes.format(r.targetTicks))
    }
}
