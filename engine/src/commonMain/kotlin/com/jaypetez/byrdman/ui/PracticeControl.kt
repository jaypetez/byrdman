package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Practice
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.core.TargetTimes

/**
 * What the practice buttons do to the run (pure Kotlin, so tests can drive it; the view calls
 * it under its lock): drop a flag, go back to it, or go back to the chosen start.
 */
object PracticeControl {
    val FLAG_SET get() = Text["practice_flag_set"]
    val NO_FLAG_HERE get() = Text["practice_no_flag_here"]

    /** A flag the run would die from at once on every retry (#268): sinking sand, a wall right behind. */
    val NOT_SAFE_HERE get() = Text["practice_not_safe_here"]
    val BACK_TO_START get() = Text["practice_back_to_start"]

    /** How long a note stays on screen, in ticks (2 s). */
    const val NOTE_TICKS = 120

    /** The game to play on after a practice button, and a short note to show (or null). */
    class Outcome(val game: Game, val note: String?)

    /**
     * Button [id] pressed while [game] is the practice run of [session]. Returns null for any
     * other button. "flag" keeps playing [game] (with a note saying whether the flag went down);
     * "retry" and "again" go back to the flag; "toStart" forgets the flag and goes back to the start.
     */
    fun press(id: String, session: Practice, game: Game): Outcome? = when (id) {
        "flag" -> Outcome(
            game,
            when {
                session.drop(game) -> FLAG_SET
                session.refusal(game) == Practice.NoFlag.NOT_SAFE -> NOT_SAFE_HERE
                else -> NO_FLAG_HERE
            },
        )
        "retry", "again" -> Outcome(session.retry(), null)
        "toStart" -> {
            session.backToStart()
            Outcome(session.retry(), BACK_TO_START)
        }
        else -> null
    }

    /** The practice results' line: the time, the hearts lost on the clearing attempt, and every death. */
    fun resultsLine(r: StageResult, deaths: Int) =
        Text.format("practice_results", TargetTimes.format(r.ticks), r.heartsLost, deaths)
}
