package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.StageDef

/**
 * Which stages can be practised (see DESIGN.md, "Practice mode").
 *
 * - A stage is open for practice once it has been cleared (any stars), boss stages included.
 *   Its Iron version can be practised too, once Iron is open for it (3 stars).
 * - An open Training stage (world 0) can be practised once the tutorial is done, cleared or not.
 * - Never the daily, Endless or Zen: they are not stages with fixed checkpoints, and the daily is
 *   a once-a-day ranked run.
 * - Practice in Worlds 1 and 2 and Training is free. World 3 and up needs Full Flight ([FullFlightRules]),
 *   except World 3's free first stage (#277): [available] asks [FullFlightRules.playable] with the
 *   player's entitlement, so practice is open exactly where the stage itself is.
 */
object PracticeRules {
    /** Practice in [world] needs the Full Flight unlock (World 3 and up, per the monetization rule). */
    fun needsFullFlight(world: Int) = FullFlightRules.needsFullFlight(world)

    /**
     * Whether [stage] can be practised: cleared (or, in Training, with the tutorial done), and,
     * in a world that needs Full Flight (World 3 and up, but for its free first stage), only with [fullFlight].
     */
    fun available(stage: StageDef, progress: Progress, stages: List<StageDef>, tutorialDone: Boolean, fullFlight: Boolean): Boolean {
        val world = Progress.worldOf(stage.id)
        if (!FullFlightRules.playable(stage.id, fullFlight)) return false
        return progress.finished(stage.id) || (world == 0 && tutorialDone && progress.unlocked(stage, stages))
    }
}
