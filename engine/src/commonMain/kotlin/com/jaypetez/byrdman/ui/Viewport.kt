package com.jaypetez.byrdman.ui

/**
 * Where the game sits in a window (decision 14 of #25). From 4:3 to 21:9 it fills the window (the
 * view stays 15 tiles high and its width varies, as on Android). A window taller than 4:3 (an
 * iPad's resizable window, iPadOS 26) shows the 4:3 game across its full width, centred, with
 * themed bars above and below. The iOS app (#33) lays the game out in [gameHeight] and draws the bars;
 * Android keeps filling every screen, its near-square foldables included (DESIGN.md "Platform screens").
 */
object Viewport {
    /** The bars around the game in a [w] x [h] window, as insets: none unless it is taller than 4:3. */
    fun bars(w: Float, h: Float): SafeArea {
        if (w * 3f >= h * 4f) return SafeArea()
        val bar = (h - gameHeight(w, h)) / 2f
        return SafeArea(top = bar, bottom = bar)
    }

    /** The height the game lays out in: the window's, or a 4:3 band of its width when it is taller. */
    fun gameHeight(w: Float, h: Float): Float = if (w * 3f >= h * 4f) h else w * 3f / 4f
}
