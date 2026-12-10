package com.jaypetez.byrdman.ui

/**
 * Touch targets (#147): Android asks for at least 48 dp each way. Menu buttons are sized in units
 * of the screen's height, so on a small phone some are drawn smaller than that (BACK is 18 x 12
 * units: 38 dp tall on an 854 x 480 hdpi phone). Their drawing stays as it is; what a tap counts
 * as is grown round each button to the minimum, and a tap in the grown margin goes to the nearest
 * button. A tap on a button itself always goes to that button.
 */
object TouchTargets {
    /** Android's smallest comfortable touch target, in dp. */
    const val MIN_DP = 48f

    /** [b]'s touch target for a minimum of [min] pixels each way: [b] grown evenly about its centre where smaller. */
    fun target(b: Button, min: Float): Button {
        val growX = maxOf(0f, (min - (b.right - b.left)) / 2)
        val growY = maxOf(0f, (min - (b.bottom - b.top)) / 2)
        if (growX == 0f && growY == 0f) return b
        return b.copy(left = b.left - growX, top = b.top - growY, right = b.right + growX, bottom = b.bottom + growY)
    }

    /** How far ([x], [y]) is from [b]'s rectangle (0 inside it), squared. */
    fun distance2(b: Button, x: Float, y: Float): Float {
        val dx = maxOf(b.left - x, 0f, x - b.right)
        val dy = maxOf(b.top - y, 0f, y - b.bottom)
        return dx * dx + dy * dy
    }

    /**
     * The enabled button a tap at ([x], [y]) that hit no button itself goes to: the nearest whose
     * touch target ([target] with [min] pixels) holds it, or null.
     */
    fun nearest(buttons: List<Button>, x: Float, y: Float, min: Float): Button? {
        if (min <= 0f) return null
        var best: Button? = null
        var bestD = Float.MAX_VALUE
        for (b in buttons) {
            if (!b.enabled || b.info) continue
            val t = target(b, min)
            if (x < t.left || x > t.right || y < t.top || y > t.bottom) continue
            val d = distance2(b, x, y)
            if (d < bestD) {
                bestD = d
                best = b
            }
        }
        return best
    }
}
