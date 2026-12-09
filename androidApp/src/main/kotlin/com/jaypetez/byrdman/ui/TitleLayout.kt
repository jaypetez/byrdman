package com.jaypetez.byrdman.ui

/**
 * The title screen's middle column (#136): the BYRDMAN title and the PLAY / ENDLESS / ZEN buttons,
 * sized so they keep clear of the side columns (GOALS, the daily card and DAILY on the left;
 * SETTINGS, the event card, REMIX and SHOP on the right, each 4u to 30u from its edge) on near-square
 * screens such as a foldable's inner display (120 units wide). Units are h/100.
 */
object TitleLayout {
    /** The side columns reach 30u in from each edge; the middle keeps this gap to them. */
    private const val SIDE = 30f
    private const val GAP = 3f

    /** PLAY's half-width on a wide screen. */
    const val HALF = 30f

    /** The title's text size on a wide screen, and its baseline. */
    const val TITLE_SIZE = 16f
    const val TITLE_BASELINE = 26f

    /**
     * BYRDMAN's width per unit of text size, measured on the device (75.8u at 16u, so 4.74), with a
     * little to spare.
     */
    const val TITLE_WIDTH_PER_SIZE = 4.85f

    /** How far the title's glyphs reach above the baseline, per unit of text size (cap height plus the rim). */
    private const val TITLE_ASCENT = 0.85f

    /** PLAY's half-width in units on a screen [wu] units wide: 30u, or less when the side columns are near. */
    fun half(wu: Float): Float = minOf(HALF, wu / 2 - SIDE - GAP).coerceAtLeast(12f)

    /** The title's text size in units on a screen [wu] units wide: 16u, or less to fit between GOALS and SETTINGS. */
    fun titleSize(wu: Float): Float = minOf(TITLE_SIZE, (wu - 2 * (SIDE + GAP)) / TITLE_WIDTH_PER_SIZE)

    /** PLAY, ENDLESS and ZEN on a [w] x [h] screen. */
    fun buttons(w: Float, h: Float, endless: Boolean): List<Button> {
        val u = h / 100f
        val k = half(w / u) / HALF
        return listOf(
            Button("play", w / 2 - 30 * k * u, 50 * u, w / 2 + 30 * k * u, 64 * u),
            // Endless and Zen share a row: Zen is Endless without hearts, score or game over.
            Button("endless", w / 2 - 30 * k * u, 68 * u, w / 2 + 6 * k * u, 82 * u, endless),
            Button("zen", w / 2 + 9 * k * u, 68 * u, w / 2 + 30 * k * u, 82 * u, endless),
        )
    }

    /** The title's box (a label, not a button) on a [w] x [h] screen, for overlap checks. */
    fun titleBox(w: Float, h: Float): Button {
        val u = h / 100f
        val size = titleSize(w / u) * u
        val half = size * TITLE_WIDTH_PER_SIZE / 2
        return Button("title", w / 2 - half, TITLE_BASELINE * u - size * TITLE_ASCENT, w / 2 + half, TITLE_BASELINE * u, enabled = false)
    }
}
