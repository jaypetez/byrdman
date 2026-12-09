package com.jaypetez.byrdman.art

/**
 * How a rising flood looks at its ends (issue #231), pure so tests can check it: when the bird gets
 * past a flood section the water (or lava) drains away over [DRAIN_TICKS] instead of vanishing in one
 * frame, and its two ends fade out over [EDGE_TILES] tiles instead of standing as sheer walls in the air.
 */
object FloodLook {
    /** How long a flood takes to drain once its section is over: just under a second. */
    const val DRAIN_TICKS = 50

    /** How wide each end's fade is, in tiles, and in how many steps it fades. */
    const val EDGE_TILES = 1.5f
    const val EDGE_STEPS = 4

    /**
     * The water's top [ticksSince] ticks after a flood whose top was [top] ended: [top] at the end,
     * sinking slowly then faster then slowly again (smoothstep), and 0 (gone) from [DRAIN_TICKS] on.
     */
    fun drainedTop(top: Float, ticksSince: Int): Float {
        if (ticksSince <= 0) return top
        if (ticksSince >= DRAIN_TICKS) return 0f
        val f = ticksSince / DRAIN_TICKS.toFloat()
        return top * (1f - f * f * (3f - 2f * f))
    }
}
