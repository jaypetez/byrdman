package com.jaypetez.byrdman

import android.os.Build
import android.view.WindowInsets
import com.jaypetez.byrdman.ui.SafeArea

/**
 * Reads the screen's safe area (#135) from a window's insets: the display cutout plus the system
 * bars, the bars counted even while hidden (the game hides them), so the safe area doesn't jump when
 * the player swipes them in.
 */
object SafeInsets {
    fun from(insets: WindowInsets): SafeArea {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val i = insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            return SafeArea(i.left.toFloat(), i.top.toFloat(), i.right.toFloat(), i.bottom.toFloat())
        }
        // Android 8 to 10: the stable insets are the bars ignoring visibility; the cutout from 9.
        @Suppress("DEPRECATION")
        var l = insets.stableInsetLeft
        @Suppress("DEPRECATION")
        var t = insets.stableInsetTop
        @Suppress("DEPRECATION")
        var r = insets.stableInsetRight
        @Suppress("DEPRECATION")
        var b = insets.stableInsetBottom
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            insets.displayCutout?.let { c ->
                l = maxOf(l, c.safeInsetLeft)
                t = maxOf(t, c.safeInsetTop)
                r = maxOf(r, c.safeInsetRight)
                b = maxOf(b, c.safeInsetBottom)
            }
        }
        return SafeArea(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat())
    }
}
