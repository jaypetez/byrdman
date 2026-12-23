package com.jaypetez.byrdman.ui

/**
 * The system's window controls (#157): on iPadOS 26 a resizable window has its close, minimise and
 * full-screen buttons over one top corner, inside the plain safe area. The iOS app reads where they are
 * (UIKit's corner-adapted safe area) and hands the rectangle over in window pixels, from the window's
 * top left; [NONE] everywhere else (Android, an iPhone, a full-screen iPad).
 *
 * The game keeps every button clear of them the way UIKit does for apps not built for iPadOS 26: the
 * safe area's top grows down to the controls' bottom edge ([clear]). Only while the controls reach into
 * the game's band: in a window taller than 4:3 the bar above the band already clears them.
 */
data class WindowControls(val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f) {
    /** No controls (an empty rectangle). */
    val none: Boolean get() = right <= left || bottom <= top

    /**
     * [safe] (the band's insets, in laid-out pixels) with these controls kept out. The band is
     * [bandWidth] x [bandHeight] at ([bandLeft], [bandTop]) in a window laid out [bandScale] times smaller
     * than these window pixels ([com.jaypetez.byrdman.host.GameHost.bandScale]). Returns [safe] itself
     * when the controls miss the band, so nothing about the layout changes.
     */
    fun clear(safe: SafeArea, bandLeft: Float, bandTop: Float, bandWidth: Float, bandHeight: Float, bandScale: Float = 1f): SafeArea {
        if (none) return safe
        // The controls in the band's own pixels, from its top left.
        val l = left / bandScale - bandLeft
        val t = top / bandScale - bandTop
        val r = right / bandScale - bandLeft
        val b = bottom / bandScale - bandTop
        if (r <= 0f || l >= bandWidth || b <= 0f || t >= bandHeight) return safe
        if (b <= safe.top) return safe
        return safe.copy(top = b)
    }

    companion object {
        val NONE = WindowControls()
    }
}
