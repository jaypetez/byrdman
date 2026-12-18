package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
/**
 * Where the daily challenge goes on the title (pure Kotlin, so tests can check it fits on 16:9
 * and 4:3 screens): the DAILY button bottom left, across from SHOP, and the daily card above it
 * (today's date, today's best, the streak and whether today's reward is claimed).
 */
object DailyLayout {
    /** The DAILY button on the title screen: bottom left, level with SHOP. */
    fun titleButton(u: Float, enabled: Boolean) = Button("daily", 4 * u, 74 * u, 30 * u, 86 * u, enabled, label = Text["daily_card_short"])

    /**
     * The space the daily card (a label, not a button) may take, between GOALS and DAILY on the left.
     * The card is drawn from [USUAL_TOP] down, and grows upwards in this space when its lines need it
     * (#31): in the pixel font its streak and reward lines ("Streak 12 days", "Reward claimed") can each
     * take two rows at the floor, as its title can, and the floor can be big for the safe area's units.
     */
    fun card(h: Float): Button {
        val u = h / 100f
        return Button("dailyCard", 4 * u, 20 * u, 30 * u, 71 * u, enabled = false)
    }

    /**
     * The most the card may widen to (#76): when a line would still be cut short at its usual width (854 x 480,
     * where the pixel font's floor rounds up to over 5 units), it grows to the right, up to 2 units short of
     * PLAY and ENDLESS (their left edge at the middle less [TitleLayout.half]), never narrower than [card].
     */
    fun widest(h: Float, w: Float): Button {
        val c = card(h)
        val u = h / 100f
        return c.copy(right = maxOf(c.right, w / 2 - (TitleLayout.half(w / u) + 2) * u))
    }

    /** Where the card's top usually is, in units: it is taller only when its lines need it. */
    const val USUAL_TOP = 40f

    /** The least space between the card's lines when it grows, in units. */
    const val LINE_GAP = 0.8f
}
