package com.jaypetez.byrdman.ui

/**
 * Where the menus' sun or moon goes (#226). In play the sky's body sits at a fraction of the
 * screen's width; on the menus that put it behind SETTINGS (30 units from the right edge, units of
 * h/100) on a tablet or a 4:3 screen. There it stays at least [CLEAR] units left of the right edge
 * (the button, plus the sun's glow), and also left of the safe area's right inset.
 */
object MenuSky {
    /** Units from the right edge of the safe area that the sun's centre keeps clear of. */
    const val CLEAR = 44f

    /** The centre x of a body at [fx] of a [w] pixel wide screen with [u] pixels a unit and a right inset of [safeRight]. */
    fun bodyX(fx: Float, w: Float, u: Float, safeRight: Float = 0f): Float = minOf(fx * w, w - safeRight - CLEAR * u)
}
