package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.billing.SupporterPack
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotNull
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import com.jaypetez.byrdman.text.PseudoLocale
import com.jaypetez.byrdman.text.Text
import kotlin.random.Random
import kotlin.test.Test

/** #177: the grown-up check and the Support screen on two pages, in a language one page doesn't fit: how the pages turn. */
class GrownUpPagesTest {
    private val w = 854f
    private val h = 480f

    private fun longer(block: () -> Unit) {
        val before = Text.strings
        Text.strings = PseudoLocale
        try { block() } finally { Text.strings = before }
    }

    private fun check(gateFor: ParentGate.For = ParentGate.For.SUPPORTER) =
        EveryScreen.gate(gateFor, TextSize.NORMAL, Random(1), ParentGate.Questions.STANDARD)

    private fun Menu.ids() = buttons(w, h).map { it.id }.toSet()

    private fun Menu.tapButton(id: String) {
        val b = buttons(w, h).single { it.id == id }
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
    }

    @Test
    fun `the check says why first - then the question and its keypad`() = longer {
        val m = check()
        val first = m.screen as Screen.ParentGate
        assertEquals(setOf("back", Menu.CHECK_NEXT), m.ids())
        m.press(ParentGate.id("4"))
        assertEquals("no keypad here: nothing is typed", first, m.screen)
        val next = m.buttons(w, h).single { it.id == Menu.CHECK_NEXT }
        m.tapButton(Menu.CHECK_NEXT)
        assertEquals(first.copy(page = 1), m.screen)
        assertTrue("the keypad", ParentGate.id(ParentGate.OK) in m.ids())
        assertTrue("a second tap there types nothing", m.buttons(w, h).none { next.left < it.right && next.right > it.left && next.top < it.bottom && next.bottom > it.top })
        m.press(ParentGate.id("4"))
        m.tapButton("back")
        assertEquals("page one, nothing typed", first, m.screen)
        m.tapButton(Menu.CHECK_NEXT)
        m.back()
        assertEquals("the phone's back button too", first, m.screen)
        m.back()
        assertEquals(first.back, m.screen)
    }

    @Test
    fun `the right answer on page two opens Support - a wrong one goes back`() = longer {
        for (right in listOf(true, false)) {
            val m = check()
            val from = (m.screen as Screen.ParentGate).back
            m.tapButton(Menu.CHECK_NEXT)
            m.ids()
            m.answerGate(right)
            assertEquals(if (right) Screen.Support(from) else from, m.screen)
        }
    }

    @Test
    fun `Support has no BUY on page one - and CONTINUE is never where BUY will be`() = longer {
        val m = check()
        m.tapButton(Menu.CHECK_NEXT)
        m.ids()
        m.answerGate()
        m.setSupporter(Entitlement.NONE, "$2.99", null)
        val first = m.screen as Screen.Support
        assertNotNull("more than one page here", m.supportPages(w, h))
        assertEquals(setOf("back", "notNow", Menu.SUPPORT_NEXT), m.ids())
        val next = m.buttons(w, h).single { it.id == Menu.SUPPORT_NEXT }
        while (Menu.SUPPORT_NEXT in m.ids()) m.tapButton(Menu.SUPPORT_NEXT)
        val buy = m.buttons(w, h).single { it.id == "supportBuy" }
        assertTrue("apart", next.left >= buy.right || next.right <= buy.left)
        assertFalse("nothing asked for yet", m.takeBuyRequest(SupporterPack.PRODUCT_ID))
        m.tapButton("supportBuy")
        assertTrue("BUY on the last page buys", m.takeBuyRequest(SupporterPack.PRODUCT_ID))
        while (m.screen != first) { m.ids(); m.tapButton("back") }
        m.tapButton(Menu.SUPPORT_NEXT)
        m.leftApp()
        assertEquals("out of sight: closed", first.back, m.screen)
    }

    /** Support's pages at [w] x [h] and [scale], before the price, with it and once owned. */
    private fun counts(w: Float, h: Float, scale: Float): List<Int> {
        val m = EveryScreen.menu()
        return listOf(Entitlement.NONE to null, Entitlement.NONE to "$2.99", Entitlement.OWNED to "$2.99").map { (state, price) ->
            m.setSupporter(state, price, null)
            m.supportPages(w, h, scale)?.size ?: 1
        }
    }

    @Test
    fun `a usual price arriving leaves Support as many pages as it had - nor does buying it lead back to page one`() = longer {
        var more = 0
        for (h in listOf(444, 480, 540, 720, 1080, 1840)) for (tenth in 110..230 step 5) for (size in TextSize.entries) {
            val (none, priced, owned) = counts(h * tenth / 100f, h.toFloat(), size.scale)
            val where = "$h x $tenth $size"
            assertEquals(where, none, priced)
            assertTrue("$where: owned $owned of $priced", owned == 1 || owned == priced || priced == 3)
            if (none == 1) assertEquals(where, 1, owned)
            if (none > 1) more++
        }
        assertTrue("some took more than one page", more > 0)
    }

    @Test
    fun `a price line that needs a third page keeps it once the shorter price is there`() = longer {
        // Longer than the test language: the waiting line as wordy as it takes.
        val table = Text.strings
        Text.strings = com.jaypetez.byrdman.text.Strings { key -> if (key == "full_flight_price_fallback") List(21) { "Shown when online" }.joinToString(" ") else table.lookup(key) }
        try {
            val (none, priced) = counts(w, h, 1f)
            assertEquals("the case it is for", 3, none)
            assertEquals(3, priced)
        } finally {
            Text.strings = table
        }
    }

    @Test
    fun `no page of any check asks for anything or shows a price`() = longer {
        for (gateFor in ParentGate.For.entries) {
            val m = check(gateFor)
            val s = m.screen as Screen.ParentGate
            for (page in 0..1) {
                val pages = m.checkPlan(s, w, h).pages
                assertNotNull("$gateFor takes two", pages)
                assertTrue("$gateFor page $page: no price", pages!![page].none { "$" in it.text })
                if (page == 0) m.tapButton(Menu.CHECK_NEXT)
                assertFalse(m.takeBuyRequest(SupporterPack.PRODUCT_ID) || m.takeBuyRequest() || m.takeRestoreRequest())
                assertNull(m.takeLinkRequest())
            }
            m.leftApp()
            assertEquals("$gateFor, out of sight", s.back, m.screen)
        }
    }

    @Test
    fun `in English a phone with a navigation bar at its side takes two pages for Support - one for the check`() {
        assertEquals(listOf(2, 2), counts(782f, 444f, 1f).take(2))
        for (gateFor in ParentGate.For.entries) {
            val m = check(gateFor)
            assertNull("$gateFor", m.checkPlan(m.screen as Screen.ParentGate, 782f, 444f).pages)
        }
    }

    @Test
    fun `in English each has one page on every ordinary screen`() {
        for (size in TextSize.entries) for ((w, h) in listOf(854f to 480f, 960f to 540f, 960f to 720f, 1920f to 1080f, 2400f to 1080f, 2560f to 1600f)) {
            for (gateFor in ParentGate.For.entries) for (set in ParentGate.Questions.entries) for (seed in 0..9) {
                val m = EveryScreen.gate(gateFor, size, Random(seed), set)
                assertNull("$gateFor $w x $h $size", m.checkPlan(m.screen as Screen.ParentGate, w, h).pages)
            }
            val m = EveryScreen.menu()
            for (price in listOf(null, "$2.99")) {
                m.setSupporter(Entitlement.NONE, price, null)
                assertNull("Support $price $w x $h $size", m.supportPages(w, h, size.scale))
            }
        }
    }
}
