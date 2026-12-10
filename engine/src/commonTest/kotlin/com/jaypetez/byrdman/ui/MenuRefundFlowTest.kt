package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import kotlin.test.Test
import kotlinx.datetime.LocalDate

/**
 * Issue #92 (a Full Flight refund during a remix) and issue #93 (back from the birds page):
 * leaving a screen lands somewhere whose buttons work and show what is selected.
 */
class MenuRefundFlowTest {
    private fun menu(p: Progress) = Menu(Content.default, p, Settings(tutorialDone = true)) { LocalDate(2026, 11, 28) }

    /** A remix finished after Full Flight was refunded mid-run (seen on resume): its results. */
    private fun remixResultsAfterRefund(): Menu {
        val p = Progress().apply { for (s in Content.default.stages) record(StageResult(s.id, 100, 3, 0, 0, 0, 0, 30)) }
        val m = menu(p)
        m.setFullFlight(true, Entitlement.OWNED)
        m.press("remix"); m.press("remixNew")
        val run = m.screen as Screen.Playing
        m.finished(StageResult("remix", 100, 3, 0, 0, 0, 0, 30), course = run.remix) // the run plays on after the refund
        m.setFullFlight(false, Entitlement.NONE) // refund seen on resume
        return m
    }

    @Test
    fun `a refund during a remix - CONTINUE never lands on a remix menu whose NEW COURSE does nothing`() {
        val m = remixResultsAfterRefund()
        m.press("continue")
        val newCourse = m.buttons(1920f, 1080f).firstOrNull { it.id == "remixNew" }
        m.press("remixNew")
        assertFalse(
            "on ${m.screen}: NEW COURSE is shown enabled but tapping it does nothing",
            m.screen is Screen.RemixMenu && newCourse?.enabled == true,
        )
        assertEquals("the title, never the paywall (#32)", Screen.Title, remixResultsAfterRefund().also { it.press("continue") }.screen)
    }

    @Test
    fun `a refund during a remix - Back from its results goes to the title and AGAIN asks a grown-up - never the paywall itself`() {
        val m = remixResultsAfterRefund()
        m.back()
        assertEquals(Screen.Title, m.screen)
        val again = remixResultsAfterRefund()
        again.press("again")
        assertEquals(Screen.Title, (again.screen as Screen.ParentGate).back)
    }

    @Test
    fun `a refund during a remix - quitting it from pause goes to the title not the paywall`() {
        val p = Progress().apply { for (s in Content.default.stages) record(StageResult(s.id, 100, 3, 0, 0, 0, 0, 30)) }
        val m = menu(p)
        m.setFullFlight(true, Entitlement.OWNED)
        m.press("remix"); m.press("remixNew"); m.press("pause")
        m.setFullFlight(false, Entitlement.NONE)
        m.press("quit")
        assertEquals(Screen.Title, m.screen)
    }

    @Test
    fun `a refund seen on the remix menu greys NEW COURSE and RACE BEST`() {
        val p = Progress().apply { for (s in Content.default.stages) record(StageResult(s.id, 100, 3, 0, 0, 0, 0, 30)) }
        val m = menu(p)
        m.setFullFlight(true, Entitlement.OWNED)
        m.press("remix")
        assertEquals(true, m.buttons(1920f, 1080f).single { it.id == "remixNew" }.enabled)
        m.setFullFlight(false, Entitlement.NONE)
        val buttons = m.buttons(1920f, 1080f)
        assertFalse(buttons.single { it.id == "remixNew" }.enabled)
        assertFalse(buttons.single { it.id == "remixBest" }.enabled)
    }

    @Test
    fun `back from the birds page reopens the shop on the page of the skin worn`() {
        val last = ShopKind.SKIN.items.last { it.supporter }
        val m = menu(Progress.decode("v=11;wallet=0;skin=${last.id}")).also { it.setSupporter(Entitlement.OWNED) }
        m.press("shop")
        val before = m.screen as Screen.Shop
        check(before.page > 0) { "the worn Supporter skin is on a later page: $before" }
        m.press("birds")
        m.back()
        assertEquals(before, m.screen)
        // The BACK button too.
        m.press("birds")
        m.press("back")
        assertEquals(before, m.screen)
    }

    @Test
    fun `back from the birds page returns to the tab it was opened from`() {
        val m = menu(Progress())
        m.press("shop")
        m.press("shop:power-ups")
        m.press("item:${ShopKind.POWER.items.last().id}") // not the shelf's first one
        val before = m.screen as Screen.Shop
        m.press("birds")
        m.press("bird:hopper")
        m.back()
        assertEquals(before, m.screen)
    }

    @Test
    fun `back from the birds page keeps a looked-at skin that isn't worn on its page`() {
        val m = menu(Progress()).also { it.setSupporter(Entitlement.OWNED) }
        m.press("shop")
        m.press("shopPage") // to page 2, where the Supporter skins are
        m.press("item:${ShopKind.SKIN.items.last { it.supporter }.id}") // looked at, not bought or worn
        val before = m.screen as Screen.Shop
        check(before.page > 0 && before.selected != m.progress.wardrobe.equipped(ShopKind.SKIN)) { "$before" }
        m.press("birds")
        m.press("back")
        assertEquals(before, m.screen)
    }
}
