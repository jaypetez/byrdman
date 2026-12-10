package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

/**
 * The Full Flight upsell (#277): World 3's free first stage, the paywall's trailer and the glimpse
 * after the World 2 boss, through the real [Menu] on the real content.
 */
class UpsellTest {
    private val content = Content.default
    private val w = 1920f
    private val h = 1080f

    private fun clear(id: String, stars: Int = 3) =
        StageResult(id, 100, 0, if (stars >= 2) 3 else 0, 3, if (stars == 3) 0 else 1, 0, 0)

    /** Every stage of Training and Worlds 1 and 2 cleared but World 2's boss ([upTo] the last one cleared). */
    private fun progress(upTo: String = "2-4") = Progress().apply {
        for (st in content.stages) {
            record(clear(st.id))
            if (st.id == upTo) break
        }
    }

    private fun menu(p: Progress = progress(), owned: Boolean = false) =
        Menu(content, p, Settings(tutorialDone = true)) { LocalDate(2026, 12, 3) }
            .also { it.setFullFlight(owned, if (owned) Entitlement.OWNED else Entitlement.NONE, "$4.99") }

    private fun Menu.button(id: String) = buttons(w, h).single { it.id == id }
    private fun Menu.has(id: String) = buttons(w, h).any { it.id == id }

    private fun Menu.tapButton(id: String) {
        val b = button(id)
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
    }

    /** A free player beats the World 2 boss for the first time and taps CONTINUE on its results. */
    private fun beatTheOwl(m: Menu) {
        m.press("play")
        assertEquals(Screen.WorldMap(2), m.screen)
        m.press("stage:2-5")
        m.finished(clear("2-5"))
        m.tapButton("continue")
    }

    // ------------------------------------------------------------------ the free taste

    @Test
    fun `3-1 plays without Full Flight once the World 2 boss is beaten and 3-2 stays a locked card that asks a grown-up`() {
        val p = progress("2-5")
        val m = menu(p)
        m.press("play")
        assertEquals("the map opens where the player can play: World 3's free stage", Screen.WorldMap(3), m.screen)
        assertFalse("3-1 is not a locked card", m.button("stage:3-1").fullFlight)
        assertTrue(m.button("stage:3-1").enabled)
        assertTrue("3-2 is", m.button("stage:3-2").fullFlight)
        m.tapButton("stage:3-1")
        assertEquals(Screen.Playing("3-1"), m.screen)
        val coins = p.goals.wallet
        m.finished(clear("3-1"))
        // Its stars and coins count as anywhere else.
        assertEquals(3, p.starsFor("3-1"))
        assertTrue("coins earned: $coins -> ${p.goals.wallet}", p.goals.wallet > coins)
        // Beating it opens 3-2 in order, but doesn't unlock it: the card is still Full Flight's.
        m.tapButton("continue")
        assertEquals(Screen.WorldMap(3), m.screen)
        assertTrue("3-2 is next in order", p.unlocked(content.stages.first { it.id == "3-2" }, content.stages))
        assertTrue("but locked behind Full Flight", m.button("stage:3-2").fullFlight)
        m.tapButton("stage:3-2")
        assertEquals(Screen.WorldMap(3), (m.screen as Screen.ParentGate).back)
        // No World 3 badge from one stage: those still need the rest of the world.
        assertFalse(p.goals.unlocked("peak3"))
        assertFalse(p.goals.unlocked("hawk"))
        assertTrue(FullFlightRules.achievementTagged("peak3", fullFlight = false))
    }

    @Test
    fun `3-1's Iron badge and time star are recorded for a free player like anywhere else`() {
        val p = progress("3-1")
        val m = menu(p)
        m.press("play")
        m.tapButton("iron:3-1")
        // An Iron clear within the target time.
        m.finished(StageResult("3-1", 60, 0, 3, 3, 0, 0, 0, iron = true, targetTicks = 60 * 600))
        assertTrue("Iron badge", p.hasIron("3-1"))
        assertTrue("time star", p.hasTimeStar("3-1"))
        // 3-2's would not be: it can't be started without Full Flight in the first place.
        assertFalse(FullFlightRules.playable("3-2", fullFlight = false))
    }

    @Test
    fun `an unlock on the glimpse's grown-up check closes it - no buy screen for an owner`() {
        val m = menu()
        beatTheOwl(m)
        assertTrue(m.screen is Screen.Glimpse)
        m.tapButton(Menu.GLIMPSE_ASK)
        assertTrue(m.screen is Screen.ParentGate)
        m.setFullFlight(true, Entitlement.OWNED, "$4.99")
        assertEquals(Screen.WorldMap(2), m.screen)
        m.tick(Upsell.GLIMPSE_TICKS * 2)
        assertEquals(Screen.WorldMap(2), m.screen)
    }

    @Test
    fun `the trailer's box takes a tap while the trailer would run whatever the motion setting - skipping a still strip changes nothing`() {
        val m = menu(progress("2-5"))
        m.press("play")
        m.press("stage:3-2")
        m.answerGate()
        m.updateSettings { it.copy(reducedMotion = true) }
        // Motion is the renderer's call (it also reads the phone's Remove animations): the box is the same either way.
        assertTrue(m.has(Menu.TRAILER))
        m.tapButton(Menu.TRAILER)
        assertTrue(m.screen is Screen.Paywall)
        assertTrue(m.trailerSkipped)
    }

    @Test
    fun `3-1 is still locked in order before the World 2 boss - free doesn't mean open`() {
        val m = menu(progress("2-4"))
        m.press("play")
        assertEquals(Screen.WorldMap(2), m.screen)
        m.press("nextWorld")
        assertFalse("not a Full Flight card", m.button("stage:3-1").fullFlight)
        assertFalse("locked in order", m.button("stage:3-1").enabled)
    }

    @Test
    fun `3-1's Iron run and practice are free too like the stage`() {
        val p = progress("3-1")
        val m = menu(p)
        m.press("play")
        assertEquals(Screen.WorldMap(3), m.screen)
        assertTrue(m.has("iron:3-1"))
        assertTrue(m.has("practice:3-1"))
        m.tapButton("iron:3-1")
        assertEquals(Screen.Playing("3-1", iron = true), m.screen)
    }

    // ------------------------------------------------------------------ the glimpse

    @Test
    fun `the glimpse shows once after the World 2 boss and waits for a tap - it never goes on into an offer - issue 32`() {
        var shown = 0
        val m = menu()
        m.onBossPaywallShown = { shown++ }
        beatTheOwl(m)
        assertEquals(Screen.Glimpse(Screen.WorldMap(2)), m.screen)
        assertEquals(1, shown)
        assertFalse("no toast over the glimpse", GoalsLayout.toastShown(m.screen, tutorialOn = false))
        m.tick(Upsell.GLIMPSE_TICKS * 30)
        assertTrue("still on it: nothing goes on by itself", m.screen is Screen.Glimpse)
        assertEquals((Upsell.GLIMPSE_TICKS * 30).toLong(), m.glimpseTicks)
        assertEquals(Upsell.ASK_LABEL, m.button(Menu.GLIMPSE_ASK).label)
        m.tapButton(Menu.GLIMPSE_SKIP)
        assertEquals(Screen.WorldMap(2), m.screen)
        // Beaten again: no glimpse, no offer.
        m.press("stage:2-5")
        m.finished(clear("2-5"))
        m.tapButton("continue")
        assertEquals(Screen.WorldMap(2), m.screen)
        assertEquals(1, shown)
    }

    @Test
    fun `the glimpse is skippable - SKIP a tap anywhere or back goes on to the map - ASK A GROWN-UP to the check`() {
        for (how in listOf("skip", "anywhere", "back", "ask")) {
            val m = menu()
            beatTheOwl(m)
            assertTrue(how, m.screen is Screen.Glimpse)
            when (how) {
                "skip" -> m.tapButton(Menu.GLIMPSE_SKIP)
                "anywhere" -> assertEquals(Menu.GLIMPSE_NEXT, m.tap(w / 2, h * 0.5f, w, h))
                "ask" -> m.tapButton(Menu.GLIMPSE_ASK)
                else -> m.back()
            }
            if (how == "ask") {
                val gate = m.screen as Screen.ParentGate
                assertEquals(ParentGate.For.FULL_FLIGHT, gate.gateFor)
                assertEquals(Screen.WorldMap(2), gate.back)
            } else {
                assertEquals(how, Screen.WorldMap(2), m.screen)
            }
        }
    }

    @Test
    fun `the price is asked for only once the grown-up check opens the paywall - never on the glimpse - issue 32`() {
        val m = menu()
        m.press("play")
        m.press("stage:2-5")
        m.finished(clear("2-5"))
        val results = m.screen
        m.tapButton("continue")
        val glimpse = m.screen
        assertFalse("the glimpse asks no price", Menu.asksForPrice(results, glimpse))
        m.tapButton(Menu.GLIMPSE_ASK)
        val gate = m.screen
        assertFalse("nor the check", Menu.asksForPrice(glimpse, gate))
        m.answerGate()
        assertTrue("the paywall, past the check, does", Menu.asksForPrice(gate, m.screen))
        assertTrue(Menu.asksForPrice(Screen.WorldMap(3), Screen.Paywall(Screen.WorldMap(3))))
        assertFalse(Menu.asksForPrice(Screen.Paywall(Screen.Title), Screen.Paywall(Screen.Title)))
        assertFalse(Menu.asksForPrice(Screen.Title, Screen.WorldMap(1)))
    }

    @Test
    fun `no glimpse for an owner after the offer was already shown or after other stages`() {
        val owner = menu(owned = true)
        owner.press("play")
        owner.press("stage:2-5")
        owner.finished(clear("2-5"))
        owner.tapButton("continue")
        assertEquals(Screen.WorldMap(2), owner.screen)

        val seen = menu().also { it.bossPaywallShown = true }
        beatTheOwl(seen)
        assertEquals(Screen.WorldMap(2), seen.screen)

        val other = menu(progress("2-3"))
        other.press("play")
        other.press("stage:2-4")
        other.finished(clear("2-4"))
        other.tapButton("continue")
        assertEquals(Screen.WorldMap(2), other.screen)
    }

    @Test
    fun `the glimpse's words name the world and say what is there - no buying no hurry`() {
        assertEquals("SNOWY PEAKS", Upsell.glimpseTitle())
        assertEquals(3, Upsell.GLIMPSE_WORLD)
        val text = (Upsell.glimpseTitle() + " " + Upsell.glimpseLine()).lowercase()
        val words = text.split(Regex("[^a-z$!]+")).toSet()
        for (pushy in listOf("buy", "now", "hurry", "limited", "sale", "only", "get", "unlock", "\$", "!")) {
            assertFalse("'$pushy' in '$text'", pushy in words || (pushy.length == 1 && text.contains(pushy)))
        }
    }

    // ------------------------------------------------------------------ the trailer

    @Test
    fun `the trailer passes every locked world in order in a few seconds cross-fading then stops`() {
        val n = 8
        assertEquals(8 * 36L, Upsell.trailerTicks(n))
        assertTrue("a few seconds", Upsell.trailerTicks(n) in 3L * 60..6L * 60)
        assertEquals(0, Upsell.trailerSlot(0, n))
        assertEquals(1, Upsell.trailerSlot(Upsell.TRAILER_WORLD_TICKS.toLong(), n))
        assertEquals(7, Upsell.trailerSlot(10_000, n))
        assertEquals(0f, Upsell.trailerFade(0, n))
        assertTrue(Upsell.trailerFade(Upsell.TRAILER_WORLD_TICKS - 1L, n) > 0.8f)
        assertEquals("the last world doesn't fade into nothing", 0f, Upsell.trailerFade(Upsell.trailerTicks(n) - 1, n))
        assertTrue(Upsell.trailerPlaying(0, n, skipped = false, reducedMotion = false))
        assertFalse("over", Upsell.trailerPlaying(Upsell.trailerTicks(n), n, skipped = false, reducedMotion = false))
        assertFalse("skipped", Upsell.trailerPlaying(5, n, skipped = true, reducedMotion = false))
        assertFalse("REDUCED MOTION or Remove animations: the still strip", Upsell.trailerPlaying(5, n, skipped = false, reducedMotion = true))
        assertFalse("no locked world, no trailer", Upsell.trailerPlaying(0, 0, skipped = false, reducedMotion = false))
    }

    @Test
    fun `the trailer's box never covers BUY NOT NOW RESTORE or BACK on phones and tablets`() {
        for ((sw, sh) in listOf(1920f to 1080f, 2400f to 1080f, 2560f to 1600f, 1024f to 768f, 2048f to 1536f, 3200f to 1440f)) {
            val m = menu()
            m.press("play")
            m.press("nextWorld")
            m.press("stage:3-2")
            m.answerGate()
            assertTrue(m.screen is Screen.Paywall)
            val all = m.layout(sw, sh)
            val box = all.single { it.id == Menu.TRAILER }
            assertEquals("last, so it never takes another button's tap", Menu.TRAILER, all.last().id)
            for (id in listOf("buy", "notNow", "restore", "back")) {
                val b = all.single { it.id == id }
                val overlaps = box.left < b.right && b.left < box.right && box.top < b.bottom && b.top < box.bottom
                assertFalse("$sw x $sh: the trailer covers $id", overlaps)
            }
            assertTrue("inside the screen", box.left >= 0f && box.right <= sw)
            assertEquals("", box.label)
        }
    }

    @Test
    fun `the drawn box starts under the fine print and isn't drawn without room for it`() {
        val u = 10f
        assertEquals("fine print ending high: the box's own top", Upsell.TRAILER_TOP * u, Upsell.trailerTop(45 * u, 3.4f * u, u))
        val low = Upsell.trailerTop(53 * u, 3.4f * u, u)
        assertTrue("fine print ending low: under it ($low)", low > 53 * u + 3.4f * u * 0.25f)
        assertTrue(Upsell.trailerFits(53 * u, 3.4f * u, u))
        assertFalse("no room under fine print ending at 58", Upsell.trailerFits(58 * u, 3.4f * u, u))
    }

    @Test
    fun `the trailer plays once per visit - a tap skips it BUY keeps the visit a new visit plays it again`() {
        val m = menu(progress("2-5"))
        m.press("play")
        m.press("stage:3-2")
        m.answerGate()
        val paywall = m.screen as Screen.Paywall
        assertTrue(m.trailerRunning)
        assertEquals(listOf(3, 4, 5, 6, 7, 8, 9, 10), m.trailerWorlds)
        m.tick(40)
        assertEquals(40L, m.trailerTicks)
        // A tap on it skips it; the paywall stays.
        m.tapButton(Menu.TRAILER)
        assertEquals(paywall, m.screen)
        assertTrue(m.trailerSkipped)
        assertFalse(m.trailerRunning)
        assertFalse("its box no longer takes taps", m.has(Menu.TRAILER))
        // BUY (past the check, #32) stays on the panel: the same visit, still skipped.
        m.tapButton("buy")
        assertEquals(paywall, m.screen)
        assertTrue(m.trailerSkipped)
        assertFalse(m.trailerRunning)
        // A new visit plays it from the start.
        m.tapButton("notNow")
        m.press("stage:3-2")
        m.answerGate()
        assertFalse(m.trailerSkipped)
        assertEquals(0L, m.trailerTicks)
        assertTrue(m.trailerRunning)
        // Left alone, it ends by itself, once.
        m.tick(Upsell.trailerTicks(m.trailerWorlds.size).toInt())
        assertFalse(m.trailerRunning)
        assertFalse(m.has(Menu.TRAILER))
        m.tick(1000)
        assertFalse("never again on this visit", m.trailerRunning)
    }

    @Test
    fun `the trailer's clock reads 0 off the paywall and the glimpse's off the glimpse`() {
        val m = menu()
        m.tick(100)
        assertEquals(0L, m.trailerTicks)
        assertEquals(0L, m.glimpseTicks)
        assertFalse(m.trailerRunning)
        assertNull(m.buttons(w, h).firstOrNull { it.id == Menu.TRAILER })
    }
}
