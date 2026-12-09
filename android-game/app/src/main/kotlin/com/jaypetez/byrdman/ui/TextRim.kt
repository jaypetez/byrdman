package com.jaypetez.byrdman.ui

/**
 * How wide the dark rim under outlined text is (issue #160). Big titles keep a bold rim (16% of the
 * text size); small text gets a thinner one (10%), because at 3 to 4 hundredths of the screen height
 * a bold rim on fake-bold letters closes the gaps between them ("Pickwhere"). Sizes in between blend.
 */
object TextRim {
    /** At or under this size (hundredths of the screen's height) the rim is [SMALL]. */
    const val SMALL_TEXT = 5f

    /** At or over this size the rim is [LARGE]. */
    const val LARGE_TEXT = 9f

    /** The thinnest rim, in pixels: on a small screen a thinner one lets a pale sky show through (#160). */
    const val MIN_PX = 3f

    /** The rim's stroke width as a share of the text size, small and large. */
    const val SMALL = 0.10f
    const val LARGE = 0.16f

    /** The rim's stroke width in pixels for text [size] pixels tall on a screen [screenH] pixels high. */
    fun width(size: Float, screenH: Float): Float {
        val u = screenH / 100f
        val k = if (u <= 0f) LARGE else {
            val f = ((size / u - SMALL_TEXT) / (LARGE_TEXT - SMALL_TEXT)).coerceIn(0f, 1f)
            SMALL + (LARGE - SMALL) * f
        }
        return maxOf(MIN_PX, size * k)
    }
}
