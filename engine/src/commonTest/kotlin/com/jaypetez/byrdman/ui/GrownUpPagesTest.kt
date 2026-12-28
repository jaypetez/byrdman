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

    @Test
    fun `Support has the same pages before and after its price comes`() = longer {
        for (size in TextSize.entries) for ((w, h) in listOf(782f to 444f, 854f to 480f, 960f to 720f, 1920f to 1080f)) {
            val m = EveryScreen.menu()
            fun pages(price: String?): Int {
                m.setSupporter(Entitlement.NONE, price, null)
                return m.supportPages(w, h, size.scale)?.size ?: 1
            }
            val none = pages(null)
            assertTrue("$w x $h $size: a page more only before the price", pages("$2.99") >= none || none == 1)
            if (none > 1) assertTrue("$w x $h $size: BUY never arrives where NOT NOW was", pages("$2.99") > 1)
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
