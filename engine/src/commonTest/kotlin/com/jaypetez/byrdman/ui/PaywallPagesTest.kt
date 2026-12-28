package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.billing.FullFlight
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotNull
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import com.jaypetez.byrdman.text.Strings
import com.jaypetez.byrdman.text.Text
import kotlinx.datetime.LocalDate
import kotlin.test.Test

/** #177: the paywall on two pages, on a screen one page doesn't fit: how the pages turn, and that BUY is only on the second. */
class PaywallPagesTest {
    // An 854 x 480 phone with its status bar and a side navigation bar taken off.
    private val w = 782f
    private val h = 444f

    private fun paywall(): Menu {
        val p = Progress()
        for (s in Content.default.stages) if (Progress.worldOf(s.id) <= 2) p.record(StageResult(s.id, 1000, 40, 0, 3, 1, 0, 0))
        val m = Menu(Content.default, p, Settings(tutorialDone = true)) { LocalDate(2026, 12, 3) }
        m.setFullFlight(false, Entitlement.NONE, "$4.99")
        m.bossPaywallShown = true
        m.press("play")
        m.press("stage:3-2")
        m.answerGate(right = true)
        assertTrue("on the paywall", m.screen is Screen.Paywall)
        return m
    }

    private fun Menu.ids() = buttons(w, h).map { it.id }.toSet()

    private fun Menu.tapButton(id: String) {
        val b = buttons(w, h).single { it.id == id }
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
    }

    @Test
    fun `page one has no BUY - CONTINUE leads to it and back leads back`() {
        val m = paywall()
        val map = (m.screen as Screen.Paywall).back
        assertNotNull("two pages here", m.paywallPlan(w, h).pages)
        assertEquals(setOf("back", "notNow", Menu.PAYWALL_NEXT, "restore"), m.ids())
        m.tapButton(Menu.PAYWALL_NEXT)
        assertEquals(Screen.Paywall(map, page = 1), m.screen)
        assertEquals(setOf("back", "buy", "notNow", "restore"), m.ids())
        m.tapButton("back")
        assertEquals(Screen.Paywall(map), m.screen)
        m.tapButton(Menu.PAYWALL_NEXT)
        m.back()
        assertEquals("the phone's back button too", Screen.Paywall(map), m.screen)
        m.back()
        assertEquals(map, m.screen)
    }

    @Test
    fun `back leaves at once when the window grew to hold it all on one page`() {
        val m = paywall()
        val map = (m.screen as Screen.Paywall).back
        m.tapButton(Menu.PAYWALL_NEXT)
        assertTrue("one page now", m.buttons(1920f, 1080f).any { it.id == "buy" })
        m.back()
        assertEquals(map, m.screen)
    }

    @Test
    fun `NOT NOW leaves from either page - leaving the app closes both`() {
        for (page in 0..1) {
            val m = paywall()
            val map = (m.screen as Screen.Paywall).back
            if (page == 1) m.tapButton(Menu.PAYWALL_NEXT)
            m.tapButton("notNow")
            assertEquals("page $page", map, m.screen)
            val left = paywall()
            if (page == 1) left.tapButton(Menu.PAYWALL_NEXT)
            left.leftApp()
            assertEquals("page $page, out of sight", map, left.screen)
        }
    }

    @Test
    fun `a second tap where CONTINUE was never lands on BUY`() {
        val m = paywall()
        val next = m.buttons(w, h).single { it.id == Menu.PAYWALL_NEXT }
        m.tapButton(Menu.PAYWALL_NEXT)
        val buy = m.buttons(w, h).single { it.id == "buy" }
        assertTrue("apart", next.left >= buy.right || next.right <= buy.left)
        assertFalse("nothing asked for yet", m.takeBuyRequest(FullFlight.PRODUCT_ID))
        m.tapButton("buy")
        assertTrue("BUY on page two buys", m.takeBuyRequest(FullFlight.PRODUCT_ID))
    }

    @Test
    fun `turning the page asks for no new price and starts no new trailer - an ordinary screen has one page`() {
        val m = paywall()
        val before = m.screen
        m.tick(40)
        m.tapButton(Menu.PAYWALL_NEXT)
        assertFalse(Menu.asksForPrice(before, m.screen))
        assertEquals("the same visit", 40L, m.trailerTicks)
        assertNull(m.paywallPlan(1920f, 1080f).pages)
        assertTrue("one page has BUY", m.buttons(1920f, 1080f).any { it.id == "buy" })
    }

    @Test
    fun `the price arriving never takes a page away - NOT NOW on a middle page would become BUY`() {
        val names = List(8) { "World number $it" }
        var fewer = 0
        // A line shown until the price comes that is far longer than the price's own, as a translation's can be.
        val table = Text.strings
        Text.strings = Strings { key -> if (key == "full_flight_price_fallback") List(14) { "Shown when online" }.joinToString(" ") else table.lookup(key) }
        try {
            for ((w, h) in listOf(782f to 444f, 854f to 444f, 854f to 480f, 640f to 360f, 640f to 480f)) for (t in TextSize.entries) {
                val price = FullFlightRules.priceLine("$4.99")
                val waiting = PaywallLayout.of(w, h, t.scale, names, FullFlightRules.priceLine(null)).pages?.size ?: 1
                assertEquals("$w x $h $t", waiting, PaywallLayout.of(w, h, t.scale, names, price).pages?.size ?: 1)
                if (waiting > 1 && waiting > PaywallLayout.paged(w, h / 100f, t.scale, names, price).size) fewer++
            }
        } finally {
            Text.strings = table
        }
        assertTrue("some would have lost a page", fewer > 0)
    }
}
