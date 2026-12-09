package com.jaypetez.byrdman.ui

/**
 * Where the daily challenge goes on the title (pure Kotlin, so tests can check it fits on 16:9
 * and 4:3 screens): the DAILY button bottom left, across from SHOP, and the daily card above it
 * (today's date, today's best, the streak and whether today's reward is claimed).
 */
object DailyLayout {
    /** The DAILY button on the title screen: bottom left, level with SHOP. */
    fun titleButton(u: Float, enabled: Boolean) = Button("daily", 4 * u, 74 * u, 30 * u, 86 * u, enabled, label = "DAILY")

    /** The daily card (a label, not a button), between GOALS and DAILY on the left. */
    fun card(h: Float): Button {
        val u = h / 100f
        return Button("dailyCard", 4 * u, 40 * u, 30 * u, 71 * u, enabled = false)
    }
}
