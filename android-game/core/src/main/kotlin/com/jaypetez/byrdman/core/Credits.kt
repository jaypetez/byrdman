package com.jaypetez.byrdman.core

/**
 * The credits flight (batch 40, #115): a calm special stage played after the ending panels, one
 * long glider ride through a section for each world in order, the credits scrolling over it.
 *
 * It is listed in `levels/credits.txt` (the format of `stages.txt`), never in the stage list, so
 * world unlocking, stars, feathers, remix pieces, target times, missions and every count of "a
 * world's stages" leave it out, as they do the bonus stages. Its chunks (`credits_*`) are used by
 * no other stage and tagged for nothing, so they are never in Endless, the daily or a remix.
 *
 * It plays as a stage ([Mode.STAGE]: a finish, hearts, coins) with these rules, all in `:core`:
 * - **Nothing can hurt or kill**: no hazard, enemy, boss or pit; ground under every column
 *   (`CreditsTest`). The autopilot finishes it.
 * - **No power-ups, Iron, practice, feathers or bird ability** ([Game]): the glider is everyone's.
 * - **Sections are looks only**: which world's backdrop and time of day is drawn is worked out
 *   from where the bird is ([sectionStarts], [sectionAt]), so the sim never knows about them.
 *
 * The app pays its coins once, on the first completion that caught coins (the "credits paid" flag
 * in the save); a first flight that caught none pays nothing and leaves the flag unset, so the
 * coins wait for one that does (#181).
 */
object Credits {
    /** The credits flight's stage id. */
    const val STAGE_ID = "credits"

    /** Its sections' chunks are named this and their world: `credits_1` to `credits_10`. */
    const val SECTION_PREFIX = "credits_"

    /** Is [stageId] the credits flight? */
    fun isCredits(stageId: String?) = stageId == STAGE_ID

    /**
     * Where each section of [level] starts (x), section 1 first: one per `credits_<world>` chunk, in
     * level order. Worked out once per game (the renderer keeps it), never per frame.
     */
    fun sectionStarts(level: Level): FloatArray {
        val starts = level.chunkStarts.filter { it.second.startsWith(SECTION_PREFIX) && worldOf(it.second) != null }
        return FloatArray(starts.size) { starts[it].first }
    }

    /** The world a section chunk named [chunk] stands for (`credits_7` is 7), or null. */
    fun worldOf(chunk: String): Int? = chunk.removePrefix(SECTION_PREFIX).takeIf { chunk.startsWith(SECTION_PREFIX) }?.toIntOrNull()

    /**
     * The section (0-based) the bird at [x] is in, given [starts] from [sectionStarts]: the last one
     * started; the first before any (the take-off); the last after them all (the landing).
     * Allocates nothing.
     */
    fun sectionAt(starts: FloatArray, x: Float): Int {
        var k = 0
        for (i in starts.indices) if (x >= starts[i]) k = i
        return k
    }

    /**
     * How a section is drawn: [world]'s [backdrop] and [look]. Looks only.
     */
    data class Section(val world: Int, val backdrop: String, val look: StageLook)

    /**
     * The look of each world's section, World 1 first: the backdrop and time of day of that world's
     * first stage, from the content; the last world's ends at sunrise over its last stage's backdrop
     * (the Clockwork Tower: the clock restarted, the first morning). Worlds without stages are skipped.
     */
    fun sections(content: Content): List<Section> {
        val worlds = content.stages.mapNotNull { it.id.substringBefore('-').toIntOrNull() }.filter { it >= 1 }.distinct().sorted()
        return worlds.map { w ->
            val inWorld = content.stages.filter { it.id.substringBefore('-').toIntOrNull() == w }
            if (w == worlds.last()) {
                Section(w, inWorld.last().backdrop, StageLook(TimeOfDay.DAWN, Weather.NONE))
            } else {
                Section(w, inWorld.first().backdrop, inWorld.first().look)
            }
        }
    }
}
