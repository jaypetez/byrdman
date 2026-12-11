package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.billing.FakeStore
import com.jaypetez.byrdman.billing.FakeStoreRows
import com.jaypetez.byrdman.billing.FullFlight
import com.jaypetez.byrdman.billing.MemoryKeyValue
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotNull
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

/** The menus without Full Flight: locked cards, the paywall's placement, Settings' rows and the debug tab. */
class FullFlightMenuTest {
    private val w = 1920f
    private val h = 1080f

    /**
     * Worlds 1 and 2 (free, each with a boss), 3, 6 and 7 (locked; the gate goes by the world's
     * number, so 6 and 7 here need nothing built).
     */
    private val content = Content.parse(
        "=== start\n#\n=== finish\nF\n#\n",
        """
        === 1-1 One
        start finish
        === 1-2 Boss
        start finish
        === 2-1 Two
        start finish
        === 2-2 Owl
        start finish
        === 3-1 Three
        start finish
        === 3-2 ThreeTwo
        start finish
        === 6-1 Six
        start finish
        === 7-1 Seven
        start finish
        """.trimIndent(),
    )

    private fun clear(id: String, stars: Int = 3, practice: Boolean = false) =
        StageResult(id, 100, 0, if (stars >= 2) 3 else 0, 3, if (stars == 3) 0 else 1, 0, 0, practice = practice)

    private fun menu(p: Progress = Progress(), owned: Boolean = false, c: Content = content) =
        Menu(c, p, Settings(tutorialDone = true)) { LocalDate(2026, 11, 28) }.also { it.setFullFlight(owned, if (owned) Entitlement.OWNED else Entitlement.NONE) }

    private fun Menu.button(id: String) = buttons(w, h).single { it.id == id }

    private fun Menu.tapButton(id: String) {
        val b = button(id)
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
    }

    private fun everything() = Progress().apply { for (id in listOf("1-1", "1-2", "2-1", "2-2", "3-1", "3-2", "6-1", "7-1")) record(clear(id)) }

    @Test
    fun `without Full Flight cards from World 3 are locked - tappable marked no Iron or practice - and Worlds 1 and 2 aren't`() {
        val m = menu(everything())
        for (world in listOf(3, 6, 7)) {
            m.press("back")
            m.press("play")
            while ((m.screen as Screen.WorldMap).world != world) m.press(if ((m.screen as Screen.WorldMap).world < world) "nextWorld" else "prevWorld")
            // World 3's first stage is its free taste (#277): its second is the first locked card.
            val id = if (world == 3) "3-2" else "$world-1"
            val card = m.button("stage:$id")
            assertTrue("$id is marked Full Flight", card.fullFlight)
            assertTrue("$id can be tapped (it asks a grown-up, then opens the paywall)", card.enabled)
            assertFalse(m.buttons(w, h).any { it.id == "iron:$id" || it.id == "practice:$id" })
            m.tapButton("stage:$id")
            assertEquals("the grown-up check first (#32)", Screen.WorldMap(world), (m.screen as Screen.ParentGate).back)
            m.answerGate()
            assertEquals(Screen.Paywall(Screen.WorldMap(world)), m.screen)
            m.tapButton("notNow")
            assertEquals(Screen.WorldMap(world), m.screen)
        }
        m.press("back")
        m.press("play")
        while ((m.screen as Screen.WorldMap).world != 1) m.press("prevWorld")
        assertFalse(m.button("stage:1-1").fullFlight)
        assertTrue("World 1 keeps Iron", m.buttons(w, h).any { it.id == "iron:1-1" })
        assertTrue("and practice", m.buttons(w, h).any { it.id == "practice:1-1" })
        // World 2 is free now (#130): its cards play, with Iron and practice.
        m.press("nextWorld")
        assertEquals(Screen.WorldMap(2), m.screen)
        for (id in listOf("2-1", "2-2")) assertFalse(id, m.button("stage:$id").fullFlight)
        assertTrue("World 2 keeps Iron", m.buttons(w, h).any { it.id == "iron:2-2" })
        assertTrue("and practice", m.buttons(w, h).any { it.id == "practice:2-2" })
        m.tapButton("stage:2-1")
        assertEquals(Screen.Playing("2-1"), m.screen)
    }

    @Test
    fun `records already earned from World 3 are kept while locked`() {
        val p = everything()
        val m = menu(p)
        assertEquals(3, p.starsFor("3-2"))
        m.press("stage:3-2")
        assertTrue(m.screen is Screen.ParentGate)
        assertEquals("nothing is taken away", 3, p.starsFor("3-2"))
    }

    @Test
    fun `with Full Flight every card plays and the map opens on the furthest playable world`() {
        val m = menu(everything(), owned = true)
        m.press("play")
        assertEquals(Screen.WorldMap(7), m.screen)
        assertFalse(m.button("stage:7-1").fullFlight)
        m.tapButton("stage:7-1")
        assertEquals(Screen.Playing("7-1"), m.screen)

        val locked = menu(everything())
        locked.press("play")
        // World 3's free first stage is open (#277): the map opens there, not on a world with nothing to play.
        assertEquals("without it, the map opens where the player can play", Screen.WorldMap(3), locked.screen)
        val beforeTaste = menu(Progress().apply { for (id in listOf("1-1", "1-2", "2-1")) record(clear(id)) })
        beforeTaste.press("play")
        assertEquals("3-1 is not open before the World 2 boss", Screen.WorldMap(2), beforeTaste.screen)
    }

    @Test
    fun `a direct start of a locked stage its Iron its practice or again on its results asks a grown-up - never the paywall itself`() {
        val m = menu(everything(), owned = true)
        m.finished(clear("3-2"))
        // Refunded while on the results screen: AGAIN can't start it.
        m.setFullFlight(false, Entitlement.NONE)
        m.press("again")
        assertEquals(Screen.WorldMap(3), (m.screen as Screen.ParentGate).back)
        for (id in listOf("iron:3-2", "practice:3-2", "stage:6-1")) {
            m.press("back")
            m.press(id)
            assertTrue(id, m.screen is Screen.ParentGate)
        }
    }

    @Test
    fun `never mid-run - from a run nothing opens the paywall and a refund doesn't stop the run`() {
        val m = menu(everything(), owned = true)
        m.press("stage:3-2")
        assertEquals(Screen.Playing("3-2"), m.screen)
        m.setFullFlight(false, Entitlement.NONE)
        for (id in listOf("stage:3-2", "iron:3-2", "practice:3-2", "pause", "resume")) {
            m.press(id)
            assertFalse(id, m.screen is Screen.Paywall)
        }
        assertTrue("still playing", (m.screen as Screen.Playing).stageId == "3-2")
        // The pause menu's settings can't open it either.
        m.press("pause")
        m.press("settings")
        m.press("tab:data")
        assertFalse(m.button("set:fullFlight").enabled)
        m.press("set:fullFlight")
        assertTrue(m.screen is Screen.Settings)
    }

    @Test
    fun `Full Flight gone during a run - RESTART is refused QUIT goes back to the map with no paywall`() {
        val m = menu(everything(), owned = true)
        m.press("stage:3-2")
        m.press("pause")
        assertTrue(m.button("restart").enabled)
        m.setFullFlight(false, Entitlement.NONE)
        assertFalse("RESTART can't start a locked stage again", m.button("restart").enabled)
        val paused = m.screen
        m.press("restart")
        assertEquals(paused, m.screen)
        m.tapButton("resume")
        assertTrue("the run itself plays on", m.screen == Screen.Playing("3-2"))
        m.press("pause")
        m.tapButton("quit")
        assertEquals("the map, not an offer (#32)", Screen.WorldMap(3), m.screen)

        // World 1 restarts as ever.
        val free = menu()
        free.press("stage:1-1")
        free.press("pause")
        free.tapButton("restart")
        assertEquals(Screen.Playing("1-1"), free.screen)
    }

    /** Everything before World 2's boss cleared. */
    private val upToTheOwl get() = Progress().apply { record(clear("1-1")); record(clear("1-2")); record(clear("2-1")) }

    @Test
    fun `the glimpse shows after the World 2 boss once on leaving its results never in its place - and no paywall follows by itself`() {
        var remembered = 0
        val m = menu(upToTheOwl)
        m.onBossPaywallShown = { remembered++ }
        m.press("play")
        assertEquals(Screen.WorldMap(2), m.screen)
        m.press("stage:2-2")
        m.finished(clear("2-2"))
        assertTrue("the results come first", m.screen is Screen.Results)
        m.tapButton("continue")
        // The glimpse of World 3 (#277), counted as shown; it waits, and never opens the offer (#32).
        assertEquals(Screen.Glimpse(Screen.WorldMap(2)), m.screen)
        assertEquals(1, remembered)
        assertTrue(m.bossPaywallShown)
        m.tick(Upsell.GLIMPSE_TICKS * 10)
        assertEquals(Screen.Glimpse(Screen.WorldMap(2)), m.screen)
        m.press(Menu.GLIMPSE_SKIP)
        assertEquals(Screen.WorldMap(2), m.screen)

        // Cleared again: no second time.
        m.press("stage:2-2")
        m.finished(clear("2-2"))
        m.press("continue")
        assertEquals(Screen.WorldMap(2), m.screen)
        assertEquals(1, remembered)
    }

    @Test
    fun `the World 1 boss no longer shows the paywall - World 2 is free and next - issue 130`() {
        var remembered = 0
        val m = menu(Progress().apply { record(clear("1-1")) })
        m.onBossPaywallShown = { remembered++ }
        m.press("play")
        m.press("stage:1-2")
        m.finished(clear("1-2"))
        m.tapButton("continue")
        assertEquals(Screen.WorldMap(1), m.screen)
        assertEquals(0, remembered)
        assertFalse(m.bossPaywallShown)
        m.press("nextWorld")
        m.tapButton("stage:2-1")
        assertEquals("World 2 plays", Screen.Playing("2-1"), m.screen)
    }

    @Test
    fun `the boss glimpse also shows on back from the results and not after other stages a demo practice or for an owner`() {
        val m = menu()
        m.finished(clear("2-2"))
        m.back()
        assertEquals(Screen.Glimpse(Screen.WorldMap(2)), m.screen)

        val other = menu()
        other.finished(clear("2-1"))
        other.press("continue")
        assertEquals(Screen.WorldMap(2), other.screen)

        val demo = menu()
        demo.finished(clear("2-2"), demo = true)
        demo.press("continue")
        assertEquals(Screen.WorldMap(2), demo.screen)

        val practice = menu(upToTheOwl.apply { record(clear("2-2")) })
        practice.press("play")
        practice.press("practice:2-2")
        practice.press("pstart:0")
        practice.finished(clear("2-2", practice = true))
        practice.press("continue")
        assertEquals(Screen.WorldMap(2), practice.screen)

        val owner = menu(owned = true)
        owner.finished(clear("2-2"))
        owner.press("continue")
        assertEquals(Screen.WorldMap(2), owner.screen)

        val again = menu()
        again.finished(clear("2-2"))
        again.press("again")
        assertEquals("AGAIN plays on; the paywall waits", Screen.Playing("2-2"), again.screen)
    }

    @Test
    fun `a purchase closes the paywall onto where it came from now unlocked`() {
        val store = FakeStore(MemoryKeyValue()).also { it.unlockAll = false }
        val m = menu(everything())
        val ff = FullFlight(store, MemoryKeyValue()) { f -> m.setFullFlight(f.unlocked, f.state, f.price, f.note) }
        ff.start()
        ff.refresh()
        m.press("play")
        m.tapButton("stage:3-2")
        // The card asks a grown-up (#32); past the check, BUY goes to the store.
        m.answerGate()
        assertTrue(m.screen is Screen.Paywall)
        assertEquals("BUY FOR $4.99", m.button("buy").label)
        m.tapButton("buy")
        assertTrue(m.takeBuyRequest())
        ff.buy()
        assertEquals(Screen.WorldMap(3), m.screen)
        assertTrue(m.fullFlight)
        m.tapButton("stage:3-2")
        assertEquals(Screen.Playing("3-2"), m.screen)
    }

    @Test
    fun `BUY is past the grown-up check - a wrong answer or back never reaches it - issue 32`() {
        val m = menu()
        m.setFullFlight(false, Entitlement.NONE, "$4.99")
        m.press("play")
        val map = m.screen
        m.press("stage:3-2")
        val gate = m.screen as Screen.ParentGate
        assertEquals(map, gate.back)
        assertEquals(ParentGate.For.FULL_FLIGHT, gate.gateFor)
        m.answerGate(right = false)
        assertEquals("a wrong answer: back to the map, no BUY anywhere", map, m.screen)
        assertFalse(m.takeBuyRequest())
        assertEquals("said in a toast", Menu.GATE_WRONG, m.progress.goals.toast)
        m.press("stage:3-2")
        m.tapButton("back")
        assertEquals(map, m.screen)
        assertFalse(m.takeBuyRequest())
        m.press("stage:3-2")
        m.answerGate()
        val paywall = m.screen as Screen.Paywall
        assertFalse("the panel alone starts nothing", m.takeBuyRequest())
        m.tapButton("buy")
        assertEquals(paywall, m.screen)
        assertTrue("BUY on the panel past the check: the purchase may start", m.takeBuyRequest())
        assertFalse("once", m.takeBuyRequest())
    }

    @Test
    fun `remix needs Full Flight - without it REMIX is marked and asks a grown-up with it the remix menu`() {
        val p = Progress()
        for (st in Content.default.stages.filter { Progress.worldOf(it.id) <= 1 }) p.record(clear(st.id))
        val locked = menu(p, c = Content.default)
        assertFalse(locked.remixOpen)
        val b = locked.button("remix")
        assertTrue("World 1 done: tappable", b.enabled)
        assertTrue(b.fullFlight)
        // Issue #220: the name at full size; the lock and tag are drawn from fullFlight, not squeezed into the label.
        assertEquals("REMIX", b.label)
        locked.tapButton("remix")
        assertEquals(Screen.Title, (locked.screen as Screen.ParentGate).back)
        locked.answerGate()
        assertEquals(Screen.Paywall(Screen.Title), locked.screen)
        assertTrue(RemixRules.needsFullFlight)
        assertFalse(RemixRules.available(p, Content.default.stages, fullFlight = false))

        val owned = menu(p, owned = true, c = Content.default)
        assertFalse(owned.button("remix").fullFlight)
        owned.tapButton("remix")
        assertTrue(owned.screen is Screen.RemixMenu)
    }

    @Test
    fun `the title's REMIX is a locked door without Full Flight before World 1 too - never a play button saying locked - issue 220`() {
        // A fresh save, free player: greyed (World 1 not done), but already the door, not "REMIX (locked)".
        val fresh = menu(Progress(), c = Content.default)
        val door = fresh.button("remix")
        assertFalse("World 1 not done", door.enabled)
        assertTrue("drawn with the lock (#32: no words in its strip)", door.fullFlight)
        assertEquals("REMIX", door.label)
        // A tap says what play does (World 1's boss), with no promise that playing alone opens it.
        val tap = fresh.tap((door.left + door.right) / 2, (door.top + door.bottom) / 2, w, h)
        assertEquals(Menu.HINT + "remix", tap)
        assertEquals(Screen.Title, fresh.screen)
        assertEquals("Beat the Giant Crow in Buttercup Meadows first", fresh.progress.goals.toast)
        // An owner before World 1: a plain greyed REMIX that says playing opens it.
        val owner = menu(Progress(), owned = true, c = Content.default)
        assertFalse(owner.button("remix").fullFlight)
        assertEquals("Beat the Giant Crow in Buttercup Meadows to open Remix", owner.lockedHint("remix"))
        // The door's name is at the size of every other button's label, and its tag strip fits inside.
        for ((sw, sh) in listOf(1920f to 1080f, 1440f to 1080f, 1280f to 800f, 2560f to 1600f)) {
            val u = sh / 100
            val b = menu(Progress(), c = Content.default).buttons(sw, sh).single { it.id == "remix" }
            val shop = menu(Progress(), c = Content.default).buttons(sw, sh).single { it.id == "shop" }
            val d = RemixLayout.door(b, u)
            assertEquals("REMIX at SHOP's size", ButtonText.labelSize(shop, u), d.label.size, 0.001f)
            assertEquals(5 * u, d.label.size, 0.001f)
            val labelBottom = d.label.baseline + GoalsLayout.DESCENT * d.label.size
            assertTrue("the name inside the button", d.label.baseline - GoalsLayout.ASCENT * d.label.size >= b.top)
            assertTrue("the name above the tag", labelBottom <= d.tag.top + 0.001f)
            assertTrue("the tag inside the button", d.tag.left >= b.left && d.tag.right <= b.right && d.tag.top >= b.top && d.tag.bottom <= b.bottom)
        }
    }

    @Test
    fun `the first grown-up question differs across fresh menus - not 6 x 7 after every launch - issue 109`() {
        // The first check of 30 fresh menus, each with the default random, as after each launch.
        val first = (1..30).map {
            val m = menu()
            m.setFullFlight(false, Entitlement.NONE, "$4.99")
            m.press("stage:3-2")
            (m.screen as Screen.ParentGate).question
        }
        assertTrue("many different first questions: ${first.toSet().size}", first.toSet().size > 10)
    }

    @Test
    fun `the paywall without a price - offline - says so and can't buy pending can't buy twice`() {
        val m = menu()
        m.press("stage:3-2")
        m.answerGate()
        assertNull(m.price)
        assertFalse(m.button("buy").enabled)
        m.setFullFlight(false, Entitlement.PENDING, "$4.99")
        assertFalse(m.button("buy").enabled)
        assertEquals("PAYMENT PENDING", m.button("buy").label)
        // The two choices are the same size: no pressure.
        val buy = m.button("buy")
        val no = m.button("notNow")
        assertEquals(buy.right - buy.left, no.right - no.left, 0.01f)
        assertEquals(buy.bottom - buy.top, no.bottom - no.top, 0.01f)
    }

    @Test
    fun `Settings - the data tab shows Full Flight and restore its line opens the paywall from the title past the check`() {
        val m = menu()
        m.press("settings")
        m.tapButton("tab:data")
        val settings = m.screen
        assertEquals("names no product or price (#32)", FullFlightRules.SETTINGS_DOOR, m.button("set:fullFlight").label)
        assertTrue(m.button("set:restore").enabled)
        m.tapButton("set:restore")
        assertEquals("restore asks a grown-up first (#32)", ParentGate.For.RESTORE, (m.screen as Screen.ParentGate).gateFor)
        assertFalse(m.takeRestoreRequest())
        m.answerGate()
        assertEquals("then back on Settings (the activity asks the store)", settings, m.screen)
        assertTrue(m.takeRestoreRequest())
        assertFalse("once", m.takeRestoreRequest())
        m.tapButton("set:fullFlight")
        m.answerGate()
        val pw = m.screen as Screen.Paywall
        m.tapButton("back")
        assertEquals(pw.back, m.screen)

        m.setFullFlight(true, Entitlement.OWNED)
        assertEquals("FULL FLIGHT: UNLOCKED", m.button("set:fullFlight").label)
        assertFalse(m.button("set:fullFlight").enabled)
    }

    @Test
    fun `the debug tab shows only with the fake store's rows and its labels come from the fake`() {
        val m = menu()
        assertFalse(Menu.DEBUG_TAB in m.settingTabs)
        val fake = FakeStore(MemoryKeyValue())
        m.debugRows = FakeStoreRows.ROWS
        m.rowLabel = { FakeStoreRows.label(fake, it) }
        assertEquals(Menu.DEBUG_TAB, m.settingTabs.last())
        m.press("settings")
        m.tapButton("tab:${Menu.DEBUG_TAB}")
        assertEquals("DEBUG UNLOCK ALL: ON", m.button("set:debugUnlockAll").label)
        for (b in m.buttons(w, h)) assertTrue("${b.id} on screen", b.bottom <= h && b.top >= 0)
    }

    @Test
    fun `the debug switches drive the fake - locked purchase pending settle refund`() {
        val fake = FakeStore(MemoryKeyValue())
        val ff = FullFlight(fake, MemoryKeyValue())
        ff.start()
        ff.refresh()
        assertTrue("debug default: everything open", ff.unlocked)
        FakeStoreRows.press(fake, "set:debugUnlockAll", ff)
        assertFalse(ff.unlocked)
        FakeStoreRows.press(fake, "set:debugBuyMode", ff)
        assertEquals(FakeStore.BuyMode.PENDING, fake.buyMode)
        ff.buy()
        assertEquals(Entitlement.PENDING, ff.state)
        FakeStoreRows.press(fake, "set:debugSettle", ff)
        assertEquals(Entitlement.OWNED, ff.state)
        FakeStoreRows.press(fake, "set:debugRefund", ff)
        assertEquals("one empty check in a session counts one miss", 1, ff.misses)
        FakeStoreRows.press(fake, "set:debugOnline", ff)
        assertFalse(fake.online)
        assertNotNull(FakeStoreRows.label(fake, "debugOnline"))
    }

    @Test
    fun `the real game - every stage from World 3 locks without Full Flight every World 1 World 2 and Training stage doesn't`() {
        val p = Progress()
        for (st in Content.default.stages) p.record(clear(st.id))
        val m = menu(p, c = Content.default)
        m.press("play")
        for (world in m.worlds) {
            while ((m.screen as Screen.WorldMap).world > world) m.press("prevWorld")
            while ((m.screen as Screen.WorldMap).world < world) m.press("nextWorld")
            // World 3's first stage is the free taste (#277).
            for (st in m.stagesIn(world)) assertEquals(st.id, world >= 3 && st.id != "3-1", m.button("stage:${st.id}").fullFlight)
        }
    }

    /** A menu wired to a fake store, as the activity wires it. */
    private fun bought(p: Progress): Triple<Menu, FakeStore, FullFlight> {
        val store = FakeStore(MemoryKeyValue()).also { it.unlockAll = false }
        val m = menu(p)
        val ff = FullFlight(store, MemoryKeyValue()) { f -> m.setFullFlight(f.unlocked, f.state, f.price, f.note) }
        ff.start()
        ff.refresh()
        return Triple(m, store, ff)
    }

    /** From the grown-up check a locked card opened: the right answer, then BUY on the panel (#32). */
    private fun Menu.passGate() {
        answerGate()
        assertTrue(screen is Screen.Paywall)
        tapButton("buy")
    }

    @Test
    fun `a purchase from a world not reached yet lands on the furthest playable world and says thank you - issue 196`() {
        // Only 1-1 cleared: World 3 is bought, but its stages open in order, after World 2's boss.
        val (m, _, ff) = bought(Progress().apply { record(clear("1-1")) })
        m.press("play")
        while ((m.screen as Screen.WorldMap).world != 3) m.press("nextWorld")
        m.tapButton("stage:3-2")
        assertTrue(m.screen is Screen.ParentGate)
        assertNull("nothing announced yet", m.progress.goals.toast)
        m.passGate()
        assertTrue(m.takeBuyRequest())
        ff.buy()
        assertTrue(m.fullFlight)
        assertEquals("not a map of padlocks: the furthest world that plays", Screen.WorldMap(1), m.screen)
        assertTrue(m.buttons(w, h).any { it.id == "stage:1-2" && it.enabled })
        assertEquals(FullFlight.INFO.thanks, m.progress.goals.toast)
        assertTrue("the thank-you is a toast, not a run's goal line", m.progress.goals.lastRun.completed.isEmpty())
    }

    @Test
    fun `the stored unlock at launch says nothing a lapse says where to restore - issue 218`() {
        val owner = menu(owned = true)
        assertNull("the first call is the stored unlock: no thank-you each launch", owner.progress.goals.toast)
        owner.setFullFlight(true, Entitlement.OWNED, "$4.99")
        assertNull("no change, no toast", owner.progress.goals.toast)
        // The checks cleared it (three checks, half a day apart, found nothing).
        owner.setFullFlight(false, Entitlement.NONE, note = FullFlight.NOT_FOUND)
        assertEquals(Menu.LAPSED, owner.progress.goals.toast)
        assertTrue(Menu.LAPSED.contains("RESTORE"))
    }

    @Test
    fun `the paywall has RESTORE which stays on the paywall for the activity to check - issue 218`() {
        val m = menu()
        m.setFullFlight(false, Entitlement.NONE, "$4.99", FullFlight.NOT_FOUND)
        m.press("stage:3-2")
        m.answerGate()
        val pw = m.screen as Screen.Paywall
        val restore = m.button("restore")
        assertTrue(restore.enabled)
        assertEquals(FullFlightRules.RESTORE_LABEL, restore.label)
        m.tapButton("restore")
        assertEquals(pw, m.screen)
        assertEquals("a lapsed unlock's note stays on the paywall in later sessions", FullFlight.NOT_FOUND, m.paywallNote)
        // BUY and NOT NOW stay the same size, side by side; RESTORE overlaps neither, nor BACK.
        val others = m.buttons(w, h).filter { it.id != "restore" }
        for (b in others) {
            val apart = restore.right <= b.left || b.right <= restore.left || restore.bottom <= b.top || b.bottom <= restore.top
            assertTrue("restore overlaps ${b.id}", apart)
        }
        for ((sw, sh) in listOf(1440f to 1080f, 2400f to 1080f, 1920f to 1200f) + PlatformLayoutTest.TABLETS) {
            val r = m.buttons(sw, sh).single { it.id == "restore" }
            assertTrue("on screen at ${sw}x$sh", r.left >= 0 && r.right <= sw && r.top >= 0)
        }
    }

    @Test
    fun `a wrong answer from Settings is said on its row only - never in the notes gone once Settings is left - issues 213 and 32`() {
        val m = menu()
        m.setFullFlight(false, Entitlement.NONE, "$4.99")
        m.press("settings")
        m.press("tab:data")
        val settings = m.screen
        m.press("set:fullFlight")
        m.answerGate(right = false)
        assertEquals(settings, m.screen)
        assertEquals(Menu.NOT_OPENED, m.button("set:fullFlight").label)
        assertTrue("not in Settings' notes", m.settingsNotes.isEmpty())
        m.press("set:restore")
        m.answerGate(right = false)
        assertEquals("each row says its own", Menu.NOT_CHECKED, m.button("set:restore").label)
        assertEquals(FullFlightRules.SETTINGS_DOOR, m.button("set:fullFlight").label)
        m.tapButton("back")
        m.press("settings")
        m.press("tab:data")
        assertEquals("gone once Settings is left", "RESTORE PURCHASE", m.button("set:restore").label)
        m.press("set:fullFlight")
        m.answerGate()
        assertNull("the paywall starts clean", m.paywallNote)
    }

    @Test
    fun `a cancelled purchase is said on that paywall visit only and again on a new cancel - issue 213`() {
        val (m, store, ff) = bought(upToTheOwl)
        store.buyMode = FakeStore.BuyMode.CANCEL
        m.press("stage:3-2")
        m.passGate()
        assertTrue(m.takeBuyRequest())
        ff.buy()
        assertEquals(com.jaypetez.byrdman.billing.OneTimeProduct.CANCELLED, m.paywallNote)
        assertTrue("never in Settings", m.settingsNotes.isEmpty())
        m.tapButton("notNow")
        // The store calls again (a resume's check): the old note comes with it, still hidden.
        ff.refresh()
        m.press("stage:3-2")
        assertNull("a later visit doesn't repeat it", m.paywallNote)
        // A new try, cancelled again: said again.
        m.passGate()
        assertTrue(m.takeBuyRequest())
        ff.buy()
        assertEquals(com.jaypetez.byrdman.billing.OneTimeProduct.CANCELLED, m.paywallNote)
    }

    @Test
    fun `a dropped pending payment leaves no pending note on the paywall or in Settings - issue 213`() {
        val (m, store, ff) = bought(upToTheOwl)
        store.buyMode = FakeStore.BuyMode.PENDING
        m.press("stage:3-2")
        m.passGate()
        assertTrue(m.takeBuyRequest())
        ff.buy()
        assertEquals(FullFlight.INFO.pending, m.paywallNote)
        m.tapButton("notNow")
        store.refund()
        ff.refresh()
        assertEquals(Entitlement.NONE, m.purchase)
        assertTrue(m.button("stage:3-2").enabled)
        for (n in m.settingsNotes + listOfNotNull(m.purchaseNote)) assertFalse(n, n.contains("pending", ignoreCase = true))
        m.press("stage:3-2")
        m.answerGate()
        assertTrue("BUY works again", m.button("buy").enabled)
        assertEquals(com.jaypetez.byrdman.billing.OneTimeProduct.DROPPED, m.paywallNote)
    }

    @Test
    fun `RESTORE on the paywall says the store's answer there - review PR issue 233`() {
        val m = menu()
        m.setFullFlight(false, Entitlement.NONE, "$4.99")
        m.press("stage:3-2")
        m.answerGate()
        m.tapButton("restore")
        assertNull(m.paywallNote)
        // The store answers: checking, then not found.
        m.setFullFlight(false, Entitlement.NONE, note = com.jaypetez.byrdman.billing.OneTimeProduct.CHECKING)
        assertEquals(com.jaypetez.byrdman.billing.OneTimeProduct.CHECKING, m.paywallNote)
        m.setFullFlight(false, Entitlement.NONE, note = FullFlight.NOT_FOUND)
        assertEquals(FullFlight.NOT_FOUND, m.paywallNote)
        m.setFullFlight(false, Entitlement.NONE, note = com.jaypetez.byrdman.billing.OneTimeProduct.DROPPED)
        assertEquals(com.jaypetez.byrdman.billing.OneTimeProduct.DROPPED, m.paywallNote)
    }

    @Test
    fun `Full Flight toasts wait until a run is over - never mid-run - review PR issue 233`() {
        val m = menu(upToTheOwl, owned = true)
        m.press("stage:2-1")
        assertTrue(m.screen is Screen.Playing)
        // The checks clear the unlock while the run is on (a resume).
        m.setFullFlight(false, Entitlement.NONE, note = FullFlight.NOT_FOUND)
        assertNull("nothing about buying during play", m.progress.goals.toast)
        m.press("pause")
        assertNull("paused is still the run", m.progress.goals.toast)
        m.press("quit")
        assertEquals("said once the run is left", Menu.LAPSED, m.progress.goals.toast)
    }

    @Test
    fun `a held toast stays held through Settings from the pause menu and back into the run - round 2 PR issue 233`() {
        val m = menu(upToTheOwl, owned = true)
        m.press("stage:2-1")
        m.press("pause")
        m.setFullFlight(false, Entitlement.NONE, note = FullFlight.NOT_FOUND)
        m.press("settings")
        assertTrue(m.screen is Screen.Settings)
        assertNull("Settings from the pause menu is still the run", m.progress.goals.toast)
        m.press("back")
        m.press("resume")
        assertNull("nothing about buying in the resumed run", m.progress.goals.toast)
        m.press("pause")
        m.press("quit")
        assertEquals(Menu.LAPSED, m.progress.goals.toast)
    }

    @Test
    fun `RESET PROGRESS's check opened over a paused run is still the run - held toasts stay held background goes back to Settings - review PR issue 243`() {
        val m = menu(upToTheOwl, owned = true)
        m.press("stage:2-1")
        m.press("pause")
        val paused = m.screen
        m.setFullFlight(false, Entitlement.NONE, note = FullFlight.NOT_FOUND)
        m.press("settings")
        m.press("tab:data")
        val settings = m.screen
        m.press("set:reset")
        assertEquals(ParentGate.For.ERASE, (m.screen as Screen.ParentGate).gateFor)
        assertNull("the erase check over a paused run is still the run", m.progress.goals.toast)
        m.cancelConfirms()
        assertEquals("the background closes it onto Settings", settings, m.screen)
        assertNull(m.progress.goals.toast)
        m.press("set:reset")
        m.press("back")
        assertEquals(settings, m.screen)
        m.press("back")
        assertEquals("back to the paused run", paused, m.screen)
        assertNull(m.progress.goals.toast)
        m.press("quit")
        assertEquals(Menu.LAPSED, m.progress.goals.toast)
    }

    @Test
    fun `a Full Flight toast not yet seen when a run starts waits for the run's end - round 2 PR issue 233`() {
        val (m, _, ff) = bought(upToTheOwl)
        m.press("stage:3-2")
        m.passGate()
        assertTrue(m.takeBuyRequest())
        ff.buy()
        assertEquals(FullFlight.INFO.thanks, m.progress.goals.toast)
        // Straight into the newly open stage, before the toast has gone.
        m.press("stage:3-2")
        assertTrue(m.screen is Screen.Playing)
        assertNull("not drawn over the run", m.progress.goals.toast)
        m.press("pause")
        m.press("quit")
        assertEquals("back after the run", FullFlight.INFO.thanks, m.progress.goals.toast)
    }
}
