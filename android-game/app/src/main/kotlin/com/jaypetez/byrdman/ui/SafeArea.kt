package com.jaypetez.byrdman.ui

/**
 * The part of the screen that buttons and the HUD may use (#135), as insets in pixels from each
 * edge: the display cutout (a camera hole or notch) and the system bars, counted even while the
 * bars are hidden so the safe area doesn't jump when the player swipes them in. Pure Kotlin, so
 * layout tests can feed one in.
 *
 * The backdrop and the world are drawn full-bleed; only the menus' buttons and text, the pause
 * button and the HUD are laid out inside the safe area ([Menu.buttons] lays a screen out in the
 * inner rectangle and shifts it by [left], [top]).
 */
data class SafeArea(val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f) {
    /** No insets: the whole screen is safe. */
    val none: Boolean get() = left == 0f && top == 0f && right == 0f && bottom == 0f

    /** The safe width on a [w] pixel wide screen (never below one pixel). */
    fun width(w: Float): Float = maxOf(1f, w - left - right)

    /** The safe height on a [h] pixel high screen (never below one pixel). */
    fun height(h: Float): Float = maxOf(1f, h - top - bottom)

    /** [b], laid out in the safe rectangle, moved to where that rectangle sits on the screen. */
    fun toScreen(b: Button): Button = if (none) b else b.copy(left = b.left + left, top = b.top + top, right = b.right + left, bottom = b.bottom + top)

    /** True when [b] (in screen pixels) lies inside the safe rectangle of a [w] x [h] screen. */
    fun holds(b: Button, w: Float, h: Float, slack: Float = 0.5f): Boolean =
        b.left >= left - slack && b.top >= top - slack && b.right <= w - right + slack && b.bottom <= h - bottom + slack

    companion object {
        val NONE = SafeArea()
    }
}
