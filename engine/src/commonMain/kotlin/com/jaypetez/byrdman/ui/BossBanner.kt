package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.text.Names

/**
 * A boss stage's name, shown as its boss wakes (batch 15, #207): "THE GIANT CROW" across the top
 * of the screen for a couple of seconds, fading in and out (never flashing). The names come from
 * the stage list (`stages.txt`, `StageDef.name`, or a table's translation: [Names]), so a rename there
 * is the only change a rename needs. Pure Kotlin, so the timing and the words are checked on the JVM.
 */
object BossBanner {
    /** How long the banner shows, from the boss waking (2.5 s). */
    const val SHOW_TICKS = 150

    /** It fades in over this many ticks and out over as many. */
    const val FADE_TICKS = 20

    /** Its baseline and text size, in units of the screen's height / 100: under the HUD's top row, above the fight. */
    const val BASELINE = 27f
    const val SIZE = 7f

    /**
     * The banner's words for stage [id] in [content] ("1-5": "THE GIANT CROW"): its name from the
     * stage list in capitals, or "" for a stage that isn't there or has no name. The renderer draws this.
     */
    fun forStage(content: Content, id: String): String {
        val name = content.stages.firstOrNull { it.id == id }?.let(Names::of)
        return if (name.isNullOrBlank()) "" else name.uppercase()
    }

    /**
     * Its opacity (0 to 255) [fightTick] ticks into the fight (-1: no fight). With [reduced] motion
     * it doesn't fade: shown whole, then gone.
     */
    fun alpha(fightTick: Int, reduced: Boolean): Int = when {
        fightTick < 0 || fightTick >= SHOW_TICKS -> 0
        reduced -> 255
        fightTick < FADE_TICKS -> 255 * (fightTick + 1) / FADE_TICKS
        fightTick >= SHOW_TICKS - FADE_TICKS -> 255 * (SHOW_TICKS - fightTick) / FADE_TICKS
        else -> 255
    }
}
