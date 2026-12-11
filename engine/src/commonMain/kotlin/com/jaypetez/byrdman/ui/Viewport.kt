package com.jaypetez.byrdman.ui

/**
 * Where the game sits in a window (decision 14 of #25). From 4:3 to 21:9 it fills the window (the
 * view stays 15 tiles high and its width varies, as on Android). A window taller than 4:3 (an
 * iPad's resizable window, iPadOS 26) shows the 4:3 game across its full width, centred, with
 * themed bars above and below; one wider than 21:9 (a short, wide iPad window) shows a 21:9 band
 * with bars at the sides. The iOS app (#33) lays the game out in [gameWidth] × [gameHeight] and draws
 * the bars; Android keeps filling every screen, its near-square foldables included (DESIGN.md
 * "Platform screens").
 */
object Viewport {
    /** The bars around the game in a [w] x [h] window, as insets: none from 4:3 to 21:9. */
    fun bars(w: Float, h: Float): SafeArea {
        val side = (w - gameWidth(w, h)) / 2f
        val bar = (h - gameHeight(w, h)) / 2f
        if (side <= 0f && bar <= 0f) return SafeArea()
        return SafeArea(left = side, top = bar, right = side, bottom = bar)
    }

    /** The height the game lays out in: the window's, or a 4:3 band of its width when it is taller. */
    fun gameHeight(w: Float, h: Float): Float = if (w * 3f >= h * 4f) h else w * 3f / 4f

    /** The width the game lays out in: the window's, or a 21:9 band of its height when it is wider. */
    fun gameWidth(w: Float, h: Float): Float = if (w * 9f <= h * 21f) w else h * 21f / 9f

    /**
     * The smallest window the iOS app allows (its scene's `sizeRestrictions`, in points, #33): a
     * narrower one squeezes the HUD's two columns into each other at their minimum physical size (a
     * 512 pt wide tall window does, issue #33's R4 finding). PlatformLayoutTest checks the HUD in
     * windows this small, tall and wide.
     */
    const val MIN_WIDTH_PT = 640f
    const val MIN_HEIGHT_PT = 480f
}
