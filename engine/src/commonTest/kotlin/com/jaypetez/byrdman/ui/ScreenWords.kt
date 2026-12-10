package com.jaypetez.byrdman.ui

/**
 * The words the menu screen on show puts in front of the player, from the same engine strings the
 * renderer draws (`GameRenderer`): its buttons' labels, a locked card's tag, the Full Flight and
 * Support panels' copy, the grown-up check's own words, the glimpse's lines, Settings' notes, an
 * achievement's tag, the title's event card and the toasts waiting. For [NoPriceBeforeGateTest]
 * (#32): no price or offer before the check. A word drawn here that the renderer doesn't draw only
 * makes the test stricter.
 */
internal fun Menu.wordsOnScreen(w: Float, h: Float): List<String> {
    val u = h / 100f
    val out = ArrayList<String>()
    // Widths don't matter here, only which words: a rough measure.
    val measure: (String, Float) -> Float = { t, size -> t.length * 0.6f * size }
    for (b in layout(w, h)) {
        when {
            b.id == Menu.GLIMPSE_NEXT || b.id == Menu.ENDING_NEXT || b.id == Menu.TRAILER -> Unit
            // A locked stage card: its number and its tag (LockedTag lays out the words drawn).
            b.id.startsWith("stage:") && b.fullFlight -> {
                out += b.id.removePrefix("stage:")
                out += LockedTag.layout(b, u, 1f, measure).lines.joinToString(" ")
            }
            // The title's locked REMIX door: its label and its lock (#32: no words in its strip).
            b.id == "remix" && b.fullFlight -> out += b.label ?: "REMIX"
            b.id.startsWith("stage:") || b.id.startsWith("item:") || b.id.startsWith("bird:") || b.id.startsWith("bonus:") -> b.label?.let(out::add)
            else -> out += ButtonText.labelFor(b)
        }
    }
    when (val s = screen) {
        is Screen.Title -> eventNow()?.let { out += eventCardLines(it) }
        is Screen.Paywall -> {
            out += "FULL FLIGHT"
            out += "${FullFlightRules.moreWorlds(worlds)} MORE WORLDS"
            out += FullFlightRules.worldListLines(worlds.filter(FullFlightRules::needsFullFlight).map(::worldName))
            out += listOf(FullFlightRules.WHAT_LINE, FullFlightRules.freeLine(), FullFlightRules.ORDER_LINE, FullFlightRules.ASK_LINE)
            out += FullFlightRules.priceLine(price)
            out += FullFlightRules.RESTORE_CAPTION
            paywallNote?.let(out::add)
        }
        is Screen.Support -> {
            out += listOf("SUPPORT BYRDMAN", "SUPPORTER PACK", SupporterRules.priceLine(supporterPrice))
            out += "This costs real money, not coins: a one-time purchase. Ask a grown-up first."
            supportNote?.let(out::add)
        }
        is Screen.ParentGate -> {
            out += "ASK A GROWN-UP"
            out += ParentGate.why(s.gateFor)
            out += s.question.text
            out += if (gateWaiting) "Too many tries. The keys are resting for a little while." else "No rush: take your time, or go back."
        }
        is Screen.Glimpse -> out += listOf(Upsell.glimpseTitle(), Upsell.glimpseLine())
        is Screen.Settings -> if (s.tab == "data") out += settingsNotes
        is Screen.Goals -> if (s.tab == "achievements") {
            for (a in Goals.ACHIEVEMENTS) GoalsLayout.badgeTag(a.id, fullFlight)?.let(out::add)
        }
        else -> Unit
    }
    out += progress.goals.toasts
    return out
}
