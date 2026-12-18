package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.draw.PixelFont

/**
 * The finale (batch 40, #115): the wordless ending panels, the credits flight and the gold Byrdman.
 * Pure Kotlin, so the JVM tests drive it with [Menu]; the painter only draws what it says.
 *
 * - **When:** the ending plays after the first clear of the last world's boss under the finale rule
 *   ([Menu.finalStage]: not Iron, practice or the demo): its results' CONTINUE opens the panels, and
 *   they lead into the credits flight, whose results say THE END. The last world's map replays both.
 * - **Panels:** four story panels, then the fifth: the gold Byrdman on the tower at sunrise.
 * - **The gold Byrdman** (owner decision, relayed mid-batch): granted with the ending, by beating
 *   the last boss once ([Progress.goldEarned]); never sold. So every ending shows all five panels.
 */
object EndingRules {
    /** The fifth panel: the gold Byrdman on the tower at sunrise with his birds. */
    const val GOLD = 4

    /** The panels in order: the suit falls apart, the clock turns, the first sunrise, the bosses wave, the gold Byrdman. */
    val PANELS = listOf(0, 1, 2, 3, GOLD)

    /** What follows the last panel (or SKIP). */
    enum class Then { CREDITS, MAP }

    // ------------------------------------------------------------------ pacing (#189), in menu ticks

    /** A tap on a panel counts only once it has been up a second: taps still coming from the fight don't skip the story. */
    const val TAP_GUARD_TICKS = 60

    /** The tap cue (a small hand, bottom right, tapping gently) shows once a panel has been up 3 s. */
    const val CUE_TICKS = 180

    /** A story panel left alone goes on by itself after 8 s. */
    const val AUTO_TICKS = 480

    /** Does the panel at [step] go on by itself? The story panels do; the gold Byrdman waits for a tap (it leads into the credits flight, a game). */
    fun autoAdvances(step: Int): Boolean = step + 1 < PANELS.size

    /** Does the tap cue show on a panel up for [ticks]? */
    fun cueShows(ticks: Long): Boolean = ticks >= CUE_TICKS

    // ------------------------------------------------------------------ layout (units of h/100)

    /** SKIP: top right, out of the panel's middle; small, so the story leads, not the button (#189). */
    fun skipButton(w: Float, u: Float) = Button(Menu.ENDING_SKIP, w - 19 * u, 3 * u, w - 4 * u, 10.5f * u, label = Text["button_skip"])

    /** The tap cue's fingertip: the bottom right corner of a screen [w] x [h] (units [u]), clear of Byrdman in the middle. */
    fun cueX(w: Float, u: Float) = w - 12 * u
    fun cueY(h: Float, u: Float) = h - 16 * u

    /** The rest of the screen: a tap anywhere else goes to the next panel. Never drawn. */
    fun nextButton(w: Float, h: Float) = Button(Menu.ENDING_NEXT, 0f, 0f, w, h, label = "")

    /** The last world's map's ENDING and CREDITS buttons: top right, above the world's name, clear of every card. */
    fun mapButtons(w: Float, u: Float) = listOf(
        Button(Menu.MAP_ENDING, w - 52 * u, 3 * u, w - 29 * u, 13 * u, label = Text["button_ending"]),
        Button(Menu.MAP_CREDITS, w - 27 * u, 3 * u, w - 4 * u, 13 * u, label = Text["button_credits"]),
    )

    /**
     * THE END results: the credits flight's coin line, its baseline and text size. It sits above the
     * run's wallet line ([GoalsLayout.RUN_HEADER_Y]) a line apart, under the bird (feet at 50), where
     * the other results put their notes (issue #172: at 58 the two lines overprinted).
     */
    const val COINS_Y = 54f
    const val COINS_SIZE = 3.8f

    /** The credits line's most lines under the credits flight's results, and the last one's foot (units). */
    const val THANKS_LINES = 3
    const val THANKS_FOOT = 99.5f

    /**
     * The credits flight's results buttons' foot, in pixels (#76): 86 units, or higher where the credits line's
     * [THANKS_LINES] lines at the pixel font's floor would reach up into them (854 x 480 and 960 x 540, where the
     * floor is over 4.5 units), half a unit clear of its first line's capitals.
     */
    fun creditsButtonsBottom(u: Float): Float {
        val floor = PixelFont.atLeast(TextFit.MIN_UNITS * u)
        val scale = PixelFont.scaleOf(floor)
        val firstTop = THANKS_FOOT * u - (PixelFont.DESCENT + 1) * scale - (THANKS_LINES - 1) * TextFit.pitch(floor) - (PixelFont.CAP + 1) * scale
        return minOf(86 * u, firstTop - 0.5f * u)
    }
}

/**
 * A finished credits flight (batch 40): the coins it paid, and whether this was its first completion
 * (the paying one). [waiting]: a first flight that caught no coins (#181), so the one-time coins
 * are still there for the next flight.
 */
data class CreditsOutcome(val paid: Int, val first: Boolean, val waiting: Boolean = false) {
    /**
     * The results' coin line for a flight that picked up [coins]. Game coins are earned, never
     * "paid": the game also sells real-money items, and Families asks for a clear split.
     */
    fun coinsLine(coins: Int) = when {
        first -> Text.format("credits_coins_first", coins)
        waiting -> Text.format("credits_coins_waiting", coins)
        else -> Text.format("credits_coins_again", coins)
    }
}
