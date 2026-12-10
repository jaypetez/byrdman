package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

/**
 * #32: every way into the Full Flight panel or the Support screen opens the grown-up check first,
 * one test per way in (the World 2 boss's glimpse, a locked card, Settings' Full Flight row, REMIX,
 * Support Byrdman). Each walks the real taps on the real content: the first tap lands on the check,
 * with no price asked for; a wrong answer or BACK goes back where it came from; only the right
 * answer opens the panel.
 */
class GateFirstTest {
    private val content = Content.default
    private val w = 1920f
    private val h = 1080f

    private fun clear(id: String) = StageResult(id, 100, 0, 3, 3, 0, 0, 0)

    /** Training and Worlds 1 and 2 cleared ([boss] false: all but World 2's boss), and 3-1. */
    private fun freeDone(boss: Boolean = true) = Progress().apply {
        val owl = FullFlightRules.lastFreeBoss(content.stages)
        for (st in content.stages) {
            if (Progress.worldOf(st.id) >= FullFlightRules.FIRST_PAID_WORLD) continue
            if (!boss && st.id == owl) continue
            record(clear(st.id))
        }
        if (boss) record(clear(FullFlightRules.FREE_TASTE_STAGE))
    }

    private fun menu(p: Progress = freeDone()) =
        Menu(content, p, Settings(tutorialDone = true)) { LocalDate(2026, 12, 3) }.also {
            it.setFullFlight(false, Entitlement.NONE, "$4.99")
            it.bossPaywallShown = true
        }

    private fun Menu.tapButton(b: Button): String? = tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h)

    private fun Menu.tapButton(id: String) {
        val b = buttons(w, h).single { it.id == id }
        assertEquals(id, tapButton(b))
    }

    /**
     * The tap [open] from [from] lands on the grown-up check, for what [gateName] names, asking no
     * price; a wrong answer and BACK each go back to [from]; the right answer opens [panel].
     */
    private fun assertGateFirst(m: Menu, from: Screen, gateName: String, panel: Screen, open: () -> Unit) {
        assertEquals(from, m.screen)
        open()
        val gate = m.screen
        assertTrue("the tap opens the grown-up check, not $gate", gate is Screen.ParentGate)
        gate as Screen.ParentGate
        assertEquals(gateName, gate.gateFor.name)
        assertEquals("BACK goes back where it came from", from, gate.back)
        assertFalse("no price is asked for on the way to the check", Menu.asksForPrice(from, gate))
        m.press("back")
        assertEquals(from, m.screen)
        open()
        m.answerGate(right = false)
        assertEquals("a wrong answer goes back, with no panel", from, m.screen)
        open()
        val before = m.screen
        m.answerGate(right = true)
        assertEquals("only the right answer opens the panel", panel, m.screen)
        if (panel is Screen.Paywall) assertTrue("the price is asked for only now", Menu.asksForPrice(before, m.screen))
    }

    @Test
    fun `the World 2 boss's glimpse never opens the paywall - its ASK A GROWN-UP opens the check first`() {
        val m = menu(freeDone(boss = false))
        m.bossPaywallShown = false
        val owl = FullFlightRules.lastFreeBoss(content.stages)!!
        val map = Screen.WorldMap(Progress.worldOf(owl))
        m.press("play")
        m.press("stage:$owl")
        m.finished(clear(owl))
        m.tapButton("continue")
        val glimpse = m.screen
        assertTrue("the glimpse shows after the boss: $glimpse", glimpse is Screen.Glimpse)
        // Left alone, it never goes on into an offer.
        m.tick(60 * 30)
        assertEquals("it waits: no offer by itself", glimpse, m.screen)
        // Its button asks a grown-up.
        val ask = m.buttons(w, h).single { it.label == "ASK A GROWN-UP" }
        m.tapButton(ask)
        val gate = m.screen
        assertTrue("ASK A GROWN-UP opens the check: $gate", gate is Screen.ParentGate)
        gate as Screen.ParentGate
        assertEquals("FULL_FLIGHT", gate.gateFor.name)
        assertEquals("back from the check is the boss's map", map, gate.back)
        m.answerGate(right = true)
        assertEquals(Screen.Paywall(map), m.screen)

        // Any other tap on the glimpse goes on to the map, with no offer.
        val other = menu(freeDone(boss = false))
        other.bossPaywallShown = false
        other.press("play")
        other.press("stage:$owl")
        other.finished(clear(owl))
        other.tapButton("continue")
        assertTrue(other.screen is Screen.Glimpse)
        other.tap(w / 2, 10 * h / 100, w, h)
        assertEquals("a tap anywhere else goes on to the map", map, other.screen)
    }

    @Test
    fun `an unlock while the glimpse shows leaves it for the map - no ASK A GROWN-UP for worlds already open - review of PR 53`() {
        val m = menu(freeDone(boss = false))
        m.bossPaywallShown = false
        val owl = FullFlightRules.lastFreeBoss(content.stages)!!
        m.press("play")
        m.press("stage:$owl")
        m.finished(clear(owl))
        m.tapButton("continue")
        val glimpse = m.screen
        assertTrue("the glimpse shows after the boss: $glimpse", glimpse is Screen.Glimpse)
        // Bought or restored meanwhile (a purchase made elsewhere, found on resume).
        m.setFullFlight(true, Entitlement.OWNED)
        assertEquals("the glimpse gives way to where it was going", (glimpse as Screen.Glimpse).then, m.screen)
        assertTrue("no ASK A GROWN-UP left on screen", m.buttons(w, h).none { it.label == "ASK A GROWN-UP" })
    }

    @Test
    fun `a locked world card opens the check first and says ASK A GROWN-UP`() {
        val m = menu()
        m.press("play")
        val map = m.screen
        assertEquals(Screen.WorldMap(FullFlightRules.FIRST_PAID_WORLD), map)
        val card = m.buttons(w, h).single { it.id == "stage:3-2" }
        assertTrue("3-2 is a locked card", card.fullFlight)
        assertEquals("its tag says ASK A GROWN-UP", "ASK A GROWN-UP", LockedTag.layout(card, h / 100f, 1f, { t, s -> t.length * 0.6f * s }).lines.joinToString(" "))
        assertGateFirst(m, map, "FULL_FLIGHT", Screen.Paywall(map)) { m.tapButton("stage:3-2") }
    }

    @Test
    fun `Settings' Full Flight row opens the check first`() {
        val m = menu()
        m.press("settings")
        m.press("tab:data")
        val settings = m.screen
        assertGateFirst(m, settings, "FULL_FLIGHT", Screen.Paywall(settings)) { m.tapButton("set:fullFlight") }
    }

    @Test
    fun `REMIX opens the check first`() {
        val m = menu()
        assertGateFirst(m, Screen.Title, "FULL_FLIGHT", Screen.Paywall(Screen.Title)) { m.tapButton("remix") }
    }

    @Test
    fun `Support Byrdman opens the check first`() {
        val m = menu()
        m.supporterOnSale = true
        m.setSupporter(Entitlement.NONE, "$2.99")
        m.press("settings")
        m.press("tab:data")
        val settings = m.screen
        assertGateFirst(m, settings, "SUPPORTER", Screen.Support(settings)) { m.tapButton("set:support") }
    }

    @Test
    fun `leaving the app closes a panel the check opened - a child handed the phone back finds no live BUY - review of PR 53`() {
        val m = menu()
        m.press("play")
        val map = m.screen
        m.tapButton("stage:3-2")
        m.answerGate(right = true)
        assertEquals(Screen.Paywall(map), m.screen)
        // Play's purchase sheet only pauses the app: the panel stays for the purchase's answer.
        m.cancelConfirms()
        assertEquals(Screen.Paywall(map), m.screen)
        // Out of sight (another app, the lock screen): the check's one visit is over.
        m.leftApp()
        assertEquals(map, m.screen)
        m.tapButton("stage:3-2")
        assertTrue("back in, BUY is behind the check again", m.screen is Screen.ParentGate)

        val s = menu()
        s.supporterOnSale = true
        s.setSupporter(Entitlement.NONE, "$2.99")
        s.press("settings")
        s.press("tab:data")
        val settings = s.screen
        s.tapButton("set:support")
        s.answerGate(right = true)
        assertTrue(s.screen is Screen.Support)
        s.leftApp()
        assertEquals(settings, s.screen)
    }

    @Test
    fun `Settings' RESTORE PURCHASE opens the check first`() {
        val m = menu()
        m.press("settings")
        m.press("tab:data")
        val settings = m.screen
        m.tapButton("set:restore")
        val gate = m.screen
        assertTrue("RESTORE PURCHASE opens the check: $gate", gate is Screen.ParentGate)
        gate as Screen.ParentGate
        assertEquals("RESTORE", gate.gateFor.name)
        assertEquals(settings, gate.back)
    }
}
