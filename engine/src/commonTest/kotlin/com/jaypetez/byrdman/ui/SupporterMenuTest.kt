package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.art.Cosmetics
import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.billing.FakeStore
import com.jaypetez.byrdman.billing.FullFlight
import com.jaypetez.byrdman.billing.MemoryKeyValue
import com.jaypetez.byrdman.billing.StoreRouter
import com.jaypetez.byrdman.billing.SupporterPack
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

/**
 * The Supporter Pack in the menus: sold only on the Support Byrdman screen (behind the grown-up
 * check), its items hidden from the coin shop until owned, looks only, and a line in the credits.
 */
class SupporterMenuTest {
    private val sizes = listOf(1920f to 1080f, 1440f to 1080f, 2400f to 1080f, 1024f to 768f, 2960f to 1440f) + PlatformLayoutTest.TABLETS
    private val w = 1920f
    private val h = 1080f

    private fun menu(p: Progress = Progress.decode("v=2;wallet=5000")) =
        Menu(Content.default, p, Settings(tutorialDone = true)) { LocalDate(2026, 11, 28) }
            .also { it.setFullFlight(false, Entitlement.NONE); it.supporterOnSale = true }

    private fun Menu.button(id: String, w: Float = this@SupporterMenuTest.w, h: Float = this@SupporterMenuTest.h) = buttons(w, h).single { it.id == id }

    private fun Menu.tapButton(id: String, w: Float = this@SupporterMenuTest.w, h: Float = this@SupporterMenuTest.h) {
        val b = button(id, w, h)
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
    }

    /** Settings > DATA > SUPPORT BYRDMAN, then the grown-up check it opens first (#32), passed. */
    private fun Menu.openSupport() {
        tapButton("settings")
        tapButton("tab:data")
        tapButton("set:support")
        assertEquals(ParentGate.For.SUPPORTER, (screen as Screen.ParentGate).gateFor)
        answerGate()
        assertTrue(screen is Screen.Support)
    }

    private val supporterIds = (Cosmetics.SUPPORTER_SKINS.map { it.id } + Cosmetics.SUPPORTER_HATS.map { it.id }).toSet()

    @Test
    fun `the pack holds two skins and two hats none for coins`() {
        assertEquals(2, Cosmetics.SUPPORTER_SKINS.size)
        assertEquals(2, Cosmetics.SUPPORTER_HATS.size)
        val items = ShopKind.SKIN.items.filter { it.supporter } + ShopKind.HAT.items.filter { it.supporter }
        assertEquals(supporterIds, items.map { it.id }.toSet())
        for (item in items) {
            assertFalse("${item.id} isn't free", item.free)
            assertFalse("${item.id} isn't for coins", Wardrobe().canBuy(item, Progress.decode("v=2;wallet=99999").goals))
        }
        assertEquals("ids don't clash with the coin shop's", Cosmetics.ALL_SKINS.size + Cosmetics.ALL_HATS.size,
            (Cosmetics.ALL_SKINS.map { it.id } + Cosmetics.ALL_HATS.map { it.id }).toSet().size)
    }

    @Test
    fun `not owned - the items are hidden from the shop can't be picked bought or worn`() {
        val m = menu()
        m.tapButton("shop")
        for (tab in listOf("skins", "hats")) {
            m.tapButton("shop:$tab")
            val shown = m.buttons(w, h).filter { it.id.startsWith("item:") }.map { it.id.removePrefix("item:") }
            assertTrue("$tab hides them: $shown", shown.none { it in supporterIds })
            // Not even a tap on where one would be (an old layout) picks it.
            for (id in supporterIds) {
                m.press("item:$id")
                assertFalse((m.screen as Screen.Shop).selected in supporterIds)
            }
        }
        val wr = m.progress.wardrobe
        val aurora = ShopKind.SKIN.item("aurora")!!
        assertFalse(wr.owns(aurora))
        assertFalse(wr.equip(aurora))
        assertFalse(wr.buy(aurora, m.progress.goals))
        assertEquals(5000, m.progress.goals.wallet)
        assertEquals(Outfit(), wr.outfit)
    }

    @Test
    fun `owned - the items show in the shop tagged and can be worn`() {
        val m = menu()
        m.setSupporter(Entitlement.OWNED)
        assertTrue(m.supporter)
        m.tapButton("shop")
        m.tapButton("shop:skins")
        // Eleven items (batch 37 added the Coral skin, batch 38 the Lunar, batch 39 the Brass): two pages, six then five, MORE between them.
        assertFalse(m.buttons(w, h).any { it.id == "item:aurora" })
        m.tapButton("shopPage")
        val shown = m.buttons(w, h).filter { it.id.startsWith("item:") }.map { it.id.removePrefix("item:") }
        assertEquals(listOf("lunar", "brass", "golden", "aurora", "starling"), shown)
        m.tapButton("item:aurora")
        assertEquals(Words.WEAR to true, m.shopAction(m.screen as Screen.Shop))
        m.tapButton("shopAction")
        m.tapButton("shop:hats")
        m.tapButton("shopPage")
        m.tapButton("item:halo")
        m.tapButton("shopAction")
        assertEquals(Outfit("aurora", "halo"), m.progress.wardrobe.outfit)
        assertEquals("worn costs nothing", 5000, m.progress.goals.wallet)
        // Reopened, the shop shows the page with what is worn.
        m.press("back")
        m.tapButton("shop")
        assertTrue(m.buttons(w, h).any { it.id == "item:aurora" })
        m.tapButton("shopPage")
        assertTrue("MORE goes round", m.buttons(w, h).any { it.id == "item:classic" })
    }

    @Test
    fun `owned shelves keep cards as big as the coin shelves' - 25u tall - on every screen every item on a page`() {
        // Five shelves (skins, hats, power-ups, the event's and feathers), with or without Full Flight (#155).
        for (fullFlight in listOf(false, true)) shelvesFit(fullFlight)
    }

    private fun shelvesFit(fullFlight: Boolean) {
        val m = menu()
        m.setFullFlight(fullFlight, if (fullFlight) Entitlement.OWNED else Entitlement.NONE)
        m.setSupporter(Entitlement.OWNED)
        m.tapButton("shop")
        assertEquals("the event shelf is for everyone (#155)", 5, m.shopTabs.size)
        for ((sw, sh) in sizes) {
            val u = sh / 100f
            for (tab in listOf("skins", "hats")) {
                m.press("shop:$tab")
                val kind = ShopKind.ofTab(tab)!!
                val seen = ArrayList<String>()
                for (page in 0 until ShopLayout.pages(m.shelf(kind).size)) {
                    val bs = m.buttons(sw, sh)
                    for (b in bs + ShopLayout.preview(sw, sh)) {
                        assertTrue("${b.id} on screen at ${sw}x$sh", b.left >= 0 && b.top >= 0 && b.right <= sw && b.bottom <= sh)
                    }
                    val cards = bs.filter { it.id.startsWith("item:") }
                    for (b in cards) assertTrue("${b.id} at ${sw}x$sh: ${(b.bottom - b.top) / u}u tall", b.right - b.left > 18 * u && b.bottom - b.top > 25 * u)
                    for (a in bs) for (b in bs) if (a !== b && a.id != "back") {
                        assertFalse("${a.id} and ${b.id} overlap", a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom)
                    }
                    seen += cards.map { it.id.removePrefix("item:") }
                    m.press("shopPage")
                }
                assertEquals("$tab: every item on some page (the gold Byrdman only once earned)", kind.items.filter { !it.golden }.map { it.id }, seen)
            }
        }
    }

    @Test
    fun `Settings notes - one line per product Checking once and the pack named only to its owner`() {
        val store = FakeStore(MemoryKeyValue()).also { it.unlockAll = false }
        val m = menu()
        fun wire(s: com.jaypetez.byrdman.billing.Store): Pair<FullFlight, SupporterPack> {
            val router = StoreRouter(s)
            val ff = FullFlight(router.forProduct(FullFlight.PRODUCT_ID), MemoryKeyValue()) { f -> m.setFullFlight(f.unlocked, f.state, f.price, f.note) }
            val sp = SupporterPack(router.forProduct(SupporterPack.PRODUCT_ID), MemoryKeyValue(), onSale = true) { p -> m.setSupporter(p.state, p.price, p.note) }
            ff.start()
            sp.start()
            return ff to sp
        }
        // Waiting for Play: "Checking" once, not twice.
        val held = ArrayList<() -> Unit>()
        val slow = object : com.jaypetez.byrdman.billing.Store by store {
            override fun queryPurchases(done: (List<com.jaypetez.byrdman.billing.StorePurchase>?) -> Unit) = store.queryPurchases { a -> held += { done(a) } }
        }
        var (ff, sp) = wire(slow)
        ff.restore()
        sp.restore()
        assertEquals(listOf(com.jaypetez.byrdman.billing.OneTimeProduct.CHECKING), m.settingsNotes)
        held.toList().forEach { it() }
        held.clear()
        assertEquals("online, nothing owned: Full Flight's line only", listOf(FullFlight.NOT_FOUND), m.settingsNotes)
        // Offline, nothing owned: one plain line, no "kept", no pack.
        store.online = false
        ff.restore()
        sp.restore()
        held.toList().forEach { it() }
        assertEquals(listOf(com.jaypetez.byrdman.billing.OneTimeProduct.OFFLINE), m.settingsNotes)
        // A wrong answer at the pack's grown-up check never shows in Settings' notes.
        m.setSupporter(Entitlement.NONE, note = Menu.GATE_WRONG)
        assertTrue(m.settingsNotes.none { it.contains("grown-up") })
        // The pack's owner: its line, on a line of its own.
        store.online = true
        store.launchPurchase(SupporterPack.PRODUCT_ID)
        wire(store).also { ff = it.first; sp = it.second }
        ff.restore()
        sp.restore()
        assertEquals(listOf(FullFlight.NOT_FOUND, "Supporter Pack restored."), m.settingsNotes)
        // The rows end above the note lines on every screen.
        m.tapButton("settings")
        m.tapButton("tab:data")
        for ((sw, sh) in sizes) {
            val u = sh / 100f
            for (b in m.buttons(sw, sh).filter { it.id.startsWith("set:") }) {
                assertTrue("${b.id} above the notes at ${sw}x$sh", b.bottom <= (Menu.NOTES_TOP - 3.2f) * u)
            }
            assertTrue((Menu.NOTES_TOP + Menu.NOTE_PITCH) * u <= sh)
        }
    }

    @Test
    fun `restored on another launch - the stored outfit is worn again and refunded - the free look the choice kept`() {
        val p = Progress.decode("v=2;wallet=0")
        p.wardrobe.supporter = true
        assertTrue(p.wardrobe.equip(ShopKind.SKIN.item("starling")!!))
        assertTrue(p.wardrobe.equip(ShopKind.HAT.item("propeller")!!))
        val line = p.encode()
        assertFalse("the pack's items are never saved as owned", Regex("(skins|hats)=[^;]*(starling|propeller)").containsMatchIn(line))
        // Next launch: the save loads before the store answers.
        val loaded = Progress.decode(line)
        assertEquals("not known yet: the free look", Outfit(), loaded.wardrobe.outfit)
        loaded.wardrobe.supporter = true
        assertEquals("the stored pack: worn again", Outfit("starling", "propeller"), loaded.wardrobe.outfit)
        loaded.wardrobe.supporter = false
        assertEquals("refunded: the free look", Outfit(), loaded.wardrobe.outfit)
        assertEquals("but the choice is kept in the save", line, loaded.encode())
    }

    @Test
    fun `a refund while the shop shows a pack item goes back to what is worn`() {
        val m = menu()
        m.setSupporter(Entitlement.OWNED)
        m.tapButton("shop")
        m.tapButton("shopPage")
        m.tapButton("item:starling")
        m.setSupporter(Entitlement.NONE)
        val s = m.screen as Screen.Shop
        assertFalse(s.selected in supporterIds)
        assertEquals(Outfit(), m.progress.wardrobe.outfit)
    }

    @Test
    fun `Support Byrdman opens from Settings only never from a paused run and shows the price as real money`() {
        val m = menu()
        // Nothing on the title, the shop or the map mentions it: no upsell outside its screen.
        for (screen in listOf("title", "shop", "map")) {
            when (screen) {
                "shop" -> m.tapButton("shop")
                "map" -> m.tapButton("play")
            }
            for (b in m.buttons(w, h)) {
                assertFalse("${b.id} on the $screen", b.id.contains("support", ignoreCase = true) || b.label?.contains("SUPPORT") == true)
                assertFalse("no real-money price on the $screen", b.label?.contains("$") == true)
            }
            m.press("back")
        }
        assertEquals(Screen.Title, m.screen)
        m.tapButton("settings")
        m.tapButton("tab:data")
        assertEquals("SUPPORT BYRDMAN", m.button("set:support").label)
        assertFalse("no price in Settings", m.button("set:support").label!!.contains("$"))
        m.tapButton("set:support")
        m.answerGate()
        val support = m.screen as Screen.Support
        assertTrue(support.back is Screen.Settings)
        assertEquals("GOOGLE PLAY UNAVAILABLE" to false, SupporterRules.buyButton(null, Entitlement.NONE))
        assertFalse("no price yet: BUY is off", m.button("supportBuy").enabled)
        m.setSupporter(Entitlement.NONE, FakeStore.SUPPORTER_PRICE)
        assertEquals("BUY FOR ${FakeStore.SUPPORTER_PRICE}", m.button("supportBuy").label)
        assertTrue(SupporterRules.priceLine(FakeStore.SUPPORTER_PRICE).contains("Real money"))
        // What the screen says about paying, with a price and without one (#149): real money, not coins, a grown-up.
        for (price in listOf(FakeStore.SUPPORTER_PRICE, null)) {
            m.setSupporter(Entitlement.NONE, price)
            val words = m.wordsOnScreen(1600f, 900f).joinToString(" / ")
            for (need in listOf("Real money", "not coins", "grown-up")) assertTrue("$need, with price $price: $words", need in words)
        }
        m.setSupporter(Entitlement.NONE, FakeStore.SUPPORTER_PRICE)
        // BUY and NOT NOW: the same size.
        val buy = m.button("supportBuy")
        val no = m.button("notNow")
        assertEquals(buy.right - buy.left, no.right - no.left, 0.01f)
        assertEquals(buy.bottom - buy.top, no.bottom - no.top, 0.01f)
        for ((sw, sh) in sizes) for (b in m.buttons(sw, sh)) assertTrue("${b.id} fits", b.bottom <= sh && b.right <= sw && b.left >= 0)
        m.tapButton("notNow")
        assertEquals(support.back, m.screen)
        m.back()
        m.press("play")
        m.press("stage:1-1")
        m.press("pause")
        m.tapButton("settings")
        m.tapButton("tab:data")
        assertFalse("not from a paused run", m.button("set:support").enabled)
        m.press("set:support")
        assertTrue(m.screen is Screen.Settings)
    }

    @Test
    fun `the grown-up check comes before the Support screen - wrong answer or back never reaches BUY the right one opens it - issue 32`() {
        val m = menu()
        m.setSupporter(Entitlement.NONE, FakeStore.SUPPORTER_PRICE)
        m.tapButton("settings")
        m.tapButton("tab:data")
        val settings = m.screen
        m.tapButton("set:support")
        val gate = m.screen as Screen.ParentGate
        assertTrue(gate.supporter)
        assertEquals(settings, gate.back)
        m.answerGate(right = false)
        assertEquals(settings, m.screen)
        assertEquals("said on its row", Menu.NOT_OPENED, m.button("set:support").label)
        assertFalse(m.takeBuyRequest(SupporterPack.PRODUCT_ID))
        m.tapButton("set:support")
        m.tapButton("back")
        assertEquals(settings, m.screen)
        m.tapButton("set:support")
        m.answerGate()
        val support = m.screen as Screen.Support
        assertEquals(settings, support.back)
        assertFalse("the screen alone starts nothing", m.takeBuyRequest(SupporterPack.PRODUCT_ID))
        m.tapButton("supportBuy")
        assertEquals(support, m.screen)
        assertFalse("never a Full Flight purchase", m.takeBuyRequest())
        assertTrue("BUY past the check: the pack's purchase may start", m.takeBuyRequest(SupporterPack.PRODUCT_ID))
        assertFalse("once", m.takeBuyRequest(SupporterPack.PRODUCT_ID))
    }

    @Test
    fun `end to end on the fake - gate buy owned items in the shop thank you on the Support screen`() {
        val store = FakeStore(MemoryKeyValue()).also { it.unlockAll = false }
        val router = StoreRouter(store)
        val m = menu()
        val ff = FullFlight(router.forProduct(FullFlight.PRODUCT_ID), MemoryKeyValue()) { f -> m.setFullFlight(f.unlocked, f.state, f.price, f.note) }
        val sp = SupporterPack(router.forProduct(SupporterPack.PRODUCT_ID), MemoryKeyValue(), onSale = true) { s -> m.setSupporter(s.state, s.price, s.note) }
        ff.start()
        sp.start()
        ff.refresh()
        sp.refresh()
        m.openSupport()
        m.tapButton("supportBuy")
        assertTrue(m.takeBuyRequest(SupporterPack.PRODUCT_ID))
        sp.buy()
        assertTrue(m.supporter)
        assertTrue("still on Support, saying thank you", m.screen is Screen.Support)
        assertEquals("OWNED: THANK YOU!" to false, SupporterRules.buyButton(m.supporterPrice, m.supporterState))
        assertEquals("SUPPORT BYRDMAN: THANK YOU!", SupporterRules.settingsLine(m.supporterState))
        assertFalse("Full Flight is not granted", m.fullFlight)
        assertTrue(m.progress.wardrobe.shelf(ShopKind.HAT).any { it.id == "propeller" })
    }

    @Test
    fun `owning it never affects play - Full Flight stages remix coins and missions are the same`() {
        val a = menu()
        val b = menu()
        b.setSupporter(Entitlement.OWNED)
        assertEquals(a.fullFlight, b.fullFlight)
        assertEquals(a.remixOpen, b.remixOpen)
        assertEquals(a.eventMissionsShown, b.eventMissionsShown)
        assertEquals(a.progress.goals.wallet, b.progress.goals.wallet)
        for (st in Content.default.stages) {
            assertEquals(st.id, FullFlightRules.playable(st.id, a.fullFlight), FullFlightRules.playable(st.id, b.fullFlight))
        }
        a.press("play")
        b.press("play")
        assertEquals(a.screen, b.screen)
        assertEquals(a.buttons(w, h), b.buttons(w, h))
    }

    @Test
    fun `the credits gain a thank-you line for an owner only`() {
        val base = "Thanks for playing!"
        assertEquals(base, SupporterRules.credits(base, owned = false))
        val owned = SupporterRules.credits(base, owned = true)
        assertNotEquals(base, owned)
        assertTrue(owned.startsWith(base))
        assertTrue(owned.contains(SupporterRules.CREDITS_THANKS))
    }

    @Test
    fun `a Full Flight purchase while on the pack's check leaves the check where it is`() {
        val m = menu()
        m.setSupporter(Entitlement.NONE, FakeStore.SUPPORTER_PRICE)
        m.tapButton("settings")
        m.tapButton("tab:data")
        m.tapButton("set:support")
        val gate = m.screen
        assertTrue(gate is Screen.ParentGate)
        // A debug build reports Full Flight "unlocked" on every change.
        m.setFullFlight(true, Entitlement.NONE)
        assertEquals(gate, m.screen)
    }

    /** As shipped in 1.0: the pack off sale (#132). */
    private fun offSale(p: Progress = Progress.decode("v=2;wallet=5000")) =
        Menu(Content.default, p, Settings(tutorialDone = true)) { LocalDate(2026, 11, 28) }
            .also { it.setFullFlight(false, Entitlement.NONE) }

    @Test
    fun `off sale for 1_0 - no Settings tab row or press ever reaches Support Byrdman - issue 132`() {
        assertFalse(SupporterRules.ON_SALE)
        for (from in listOf<Menu.() -> Unit>({ tapButton("settings") }, { press("play"); press("stage:1-1"); press("pause"); tapButton("settings") })) {
            val m = offSale()
            assertFalse(m.supporterOnSale)
            from(m)
            for (tab in m.settingTabs) {
                m.tapButton("tab:$tab")
                val ids = m.buttons(w, h).map { it.id }
                assertFalse("no Support row on $tab: $ids", "set:support" in ids)
                assertTrue(m.settingRows(tab).none { it.id == "support" })
                // Every row on the tab pressed, and set:support pressed directly: never the Support screen.
                for (id in ids.filter { it.startsWith("set:") } + "set:support") {
                    // Rows that open their own screen (the erase, privacy and restore checks, the paywall's check, the licences) are not Support either.
                    if (id in setOf("set:reset", "set:fullFlight", "set:licences", "set:privacy", "set:restore")) continue
                    m.press(id)
                    assertFalse("$id on $tab reached Support", m.screen is Screen.Support)
                    assertTrue(m.screen is Screen.Settings)
                }
            }
        }
        // Nothing on the title offers it either.
        assertTrue(offSale().buttons(w, h).none { it.id.contains("support", ignoreCase = true) })
    }

    @Test
    fun `off sale - a past owner keeps the looks and the credits thank-you with the row hidden - issue 132`() {
        val m = offSale()
        m.setSupporter(Entitlement.OWNED)
        assertTrue(m.supporter)
        m.tapButton("settings")
        m.tapButton("tab:data")
        assertFalse(m.buttons(w, h).any { it.id == "set:support" })
        // The credits line (GameRenderer reads menu.supporter through SupporterRules.credits).
        assertTrue(SupporterRules.credits("Byrdman", m.supporter).contains(SupporterRules.CREDITS_THANKS))
        assertFalse(SupporterRules.credits("Byrdman", offSale().supporter).contains(SupporterRules.CREDITS_THANKS))
        // The looks: shown in the shop, wearable.
        val aurora = ShopKind.SKIN.item("aurora")!!
        assertTrue(m.progress.wardrobe.shown(aurora))
        assertTrue(m.progress.wardrobe.owns(aurora))
        assertTrue(m.progress.wardrobe.equip(aurora))
    }

    @Test
    fun `the pack's per-try notes stay on the Support screen - never in Settings gone on a later visit - issue 213`() {
        val store = FakeStore(MemoryKeyValue()).also { it.unlockAll = false; it.buyMode = FakeStore.BuyMode.CANCEL }
        val m = menu()
        val router = StoreRouter(store)
        val sp = SupporterPack(router.forProduct(SupporterPack.PRODUCT_ID), MemoryKeyValue(), onSale = true) { s -> m.setSupporter(s.state, s.price, s.note) }
        sp.start()
        sp.refresh()
        m.openSupport()
        m.tapButton("supportBuy")
        assertTrue(m.takeBuyRequest(SupporterPack.PRODUCT_ID))
        sp.buy()
        assertEquals(com.jaypetez.byrdman.billing.OneTimeProduct.CANCELLED, m.supportNote)
        m.tapButton("back")
        assertTrue(m.screen is Screen.Settings)
        assertTrue("not in Settings: ${m.settingsNotes}", m.settingsNotes.none { it == com.jaypetez.byrdman.billing.OneTimeProduct.CANCELLED })
        sp.refresh()
        m.tapButton("set:support")
        m.answerGate()
        assertEquals(null, m.supportNote)
    }
}
