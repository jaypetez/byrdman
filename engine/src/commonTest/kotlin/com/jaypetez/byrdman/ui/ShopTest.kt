package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

class ShopTest {
    /** 16:9 and 4:3 phones and tablets. */
    private val sizes = listOf(1920f to 1080f, 1440f to 1080f, 2400f to 1080f, 1024f to 768f, 2960f to 1440f) + PlatformLayoutTest.TABLETS

    private fun withCoins(n: Int): Progress = Progress.decode("v=2;wallet=$n")

    private fun skin(id: String) = ShopKind.SKIN.item(id)!!
    private fun hat(id: String) = ShopKind.HAT.item(id)!!

    private fun Menu.tapButton(id: String, w: Float = 1920f, h: Float = 1080f) {
        // A person's taps, not a double tap: the shop's confirm counts only after its guard (#159).
        tick(Menu.CONFIRM_TICKS)
        val b = buttons(w, h).single { it.id == id }
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
    }

    private fun Menu.action() = shopAction(screen as Screen.Shop)

    private fun assertFits(what: String, all: List<Button>, w: Float, h: Float) {
        for (b in all) assertTrue("$what: ${b.id} on screen at ${w}x$h", b.top >= 0 && b.bottom <= h && b.left >= 0 && b.right <= w)
        for (i in all.indices) for (j in i + 1 until all.size) {
            val b = all[i]
            val o = all[j]
            assertFalse("$what: ${b.id} overlaps ${o.id} at ${w}x$h", b.left < o.right && o.left < b.right && b.top < o.bottom && o.top < b.bottom)
        }
    }

    @Test
    fun `free items are owned and on from the start`() {
        val w = Wardrobe()
        assertEquals(Outfit("classic", "none"), w.outfit)
        assertTrue(w.owns(skin("classic")))
        assertTrue(w.owns(hat("none")))
        for (item in ShopKind.entries.flatMap { it.items }.filter { !it.free }) assertFalse(item.id, w.owns(item))
    }

    @Test
    fun `buying takes the price from the wallet once and only with enough coins`() {
        val p = withCoins(300)
        val w = p.wardrobe
        assertFalse("250 short of 400", w.buy(skin("bluebird"), p.goals))
        assertEquals(300, p.goals.wallet)
        assertFalse(w.owns(skin("bluebird")))

        assertTrue(w.buy(skin("robin"), p.goals))
        assertEquals(50, p.goals.wallet)
        assertTrue(w.owns(skin("robin")))
        assertFalse("not twice", w.buy(skin("robin"), p.goals))
        assertEquals(50, p.goals.wallet)

        assertFalse("free items aren't bought", w.buy(hat("none"), p.goals))
        assertFalse("a made-up price isn't the shop's", w.buy(ShopItem(ShopKind.HAT, "crown", "Crown", 1), p.goals))
        assertFalse("nor an item the shop doesn't sell", w.buy(ShopItem(ShopKind.HAT, "halo", "Halo", 10), p.goals))
        assertEquals(50, p.goals.wallet)

        // Exactly enough is enough.
        val q = withCoins(100)
        assertTrue(q.wardrobe.buy(hat("cap"), q.goals))
        assertEquals(0, q.goals.wallet)
        assertFalse(q.goals.spend(1))
        assertFalse("nothing negative", q.goals.spend(-5))
        assertEquals(0, q.goals.wallet)
    }

    @Test
    fun `only owned items can be put on`() {
        val p = withCoins(1000)
        val w = p.wardrobe
        assertFalse(w.equip(hat("crown")))
        assertEquals(Outfit(), w.outfit)
        w.buy(hat("crown"), p.goals)
        assertEquals("buying doesn't put it on by itself", Outfit(), w.outfit)
        assertTrue(w.equip(hat("crown")))
        assertEquals(Outfit("classic", "crown"), w.outfit)
        assertTrue(w.equip(hat("none")))
        assertEquals(Outfit("classic", "none"), w.outfit)
        assertFalse(w.equip(ShopItem(ShopKind.SKIN, "zebra", "Zebra", 0)))
    }

    @Test
    fun `the shop opens from the title and buying asks for a second tap`() {
        val m = Menu(Content.default, withCoins(500))
        m.tapButton("shop")
        assertEquals(Screen.Shop("skins", "classic"), m.screen)
        assertEquals(Words.WEARING to false, m.action())

        m.tapButton("item:robin")
        assertEquals(Screen.Shop("skins", "robin"), m.screen)
        assertEquals("BUY: 250 COINS" to true, m.action())
        m.tapButton("shopAction")
        assertTrue(m.confirmingBuy)
        assertEquals("TAP AGAIN TO BUY" to true, m.action())
        assertEquals("the first tap only asks", 500, m.progress.goals.wallet)

        // Tapping elsewhere forgets the question.
        m.tapButton("item:classic")
        assertFalse(m.confirmingBuy)
        m.tapButton("item:robin")
        m.tapButton("shopAction")
        m.tapButton("shopAction")
        assertEquals(250, m.progress.goals.wallet)
        assertTrue(m.progress.wardrobe.owns(skin("robin")))
        assertEquals(Words.WEAR to true, m.action())
        m.tapButton("shopAction")
        assertEquals(Outfit("robin", "none"), m.progress.wardrobe.outfit)
        assertEquals(Words.WEARING to false, m.action())

        // Too dear: the button is greyed and a tap on it does nothing. (Batch 37's Coral skin put
        // Sunbeam on the second page.)
        m.tapButton("shopPage")
        m.tapButton("item:golden")
        assertEquals("NEED 1500 COINS" to false, m.action())
        val b = m.buttons(1920f, 1080f).single { it.id == "shopAction" }
        assertEquals(null, m.tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, 1920f, 1080f))
        m.press("shopAction")
        m.press("shopAction")
        assertFalse(m.progress.wardrobe.owns(skin("golden")))
        assertEquals(250, m.progress.goals.wallet)

        // Hats: the tab opens on the hat that is on.
        m.tapButton("shop:hats")
        assertEquals(Screen.Shop("hats", "none"), m.screen)
        m.tapButton("item:cap")
        m.tapButton("shopAction")
        m.tapButton("shopAction")
        m.tapButton("shopAction")
        assertEquals(Outfit("robin", "cap"), m.progress.wardrobe.outfit)
        assertEquals(150, m.progress.goals.wallet)

        m.tapButton("back")
        assertEquals(Screen.Title, m.screen)
        m.tapButton("shop")
        m.back()
        assertEquals("the Android back button too", Screen.Title, m.screen)
    }

    @Test
    fun `a confirm doesn't carry over to another screen or item`() {
        val m = Menu(Content.default, withCoins(500))
        m.press("shop")
        m.press("item:robin")
        m.press("shopAction")
        m.back()
        m.press("shop")
        m.press("item:robin")
        m.press("shopAction")
        assertEquals("asked again after leaving", 500, m.progress.goals.wallet)
        m.press("shop:hats")
        m.press("item:cap")
        m.press("shopAction")
        assertEquals("a new item asks again", 500, m.progress.goals.wallet)
    }

    @Test
    fun `a tap that misses every button or lands on the preview or the app pausing forgets the BUY confirm`() {
        val (w, h) = 1920f to 1080f
        val p = ShopLayout.preview(w, h)
        val misses = listOf(
            "empty space" to (w / 2 to 2f),
            "the preview" to ((p.left + p.right) / 2 to (p.top + p.bottom) / 2),
        )
        for ((what, at) in misses) {
            val m = Menu(Content.default, withCoins(500))
            m.tapButton("shop")
            m.tapButton("item:robin")
            m.tapButton("shopAction")
            assertTrue(m.confirmingBuy)
            assertEquals(null, m.tap(at.first, at.second, w, h))
            assertFalse("a tap on $what forgets it", m.confirmingBuy)
            m.tapButton("shopAction")
            assertEquals("$what: the next tap only asks again", 500, m.progress.goals.wallet)
        }
        // Background: the view calls cancelConfirms when the app pauses.
        val m = Menu(Content.default, withCoins(1000))
        m.tapButton("shop")
        m.tapButton("item:bluebird")
        m.tapButton("shopAction")
        assertTrue(m.confirmingBuy)
        m.cancelConfirms()
        assertFalse(m.confirmingBuy)
        m.tapButton("shopAction")
        assertEquals("the tap after coming back only asks", 1000, m.progress.goals.wallet)
        assertFalse(m.progress.wardrobe.owns(skin("bluebird")))
        m.tapButton("shopAction")
        assertTrue("two taps in a row still buy", m.progress.wardrobe.owns(skin("bluebird")))
    }

    @Test
    fun `a double tap on BUY UPGRADE or the bird BUY only asks - a tap after the guard buys - issue 159`() {
        val (w, h) = 1920f to 1080f
        // Two taps a few ticks apart, at the same spot, with nothing else in between.
        fun Menu.doubleTap(id: String) {
            val b = buttons(w, h).single { it.id == id }
            tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h)
            tick(4)
            tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h)
        }

        val m = Menu(Content.default, withCoins(2000))
        m.tapButton("shop")
        m.tapButton("item:bluebird")
        m.doubleTap("shopAction")
        assertFalse("a double tap doesn't buy", m.progress.wardrobe.owns(skin("bluebird")))
        assertEquals(2000, m.progress.goals.wallet)
        assertTrue("it still asks", m.confirmingBuy)
        m.tick(Menu.CONFIRM_TICKS - 4 - 1)
        m.press("shopAction")
        assertFalse("one tick short of the guard: still nothing", m.progress.wardrobe.owns(skin("bluebird")))
        m.tick(1)
        m.press("shopAction")
        assertTrue("a tap after the guard buys", m.progress.wardrobe.owns(skin("bluebird")))

        m.tapButton("shop:power-ups")
        m.tapButton("item:mega")
        m.doubleTap("shopAction")
        assertEquals("UPGRADE: a double tap doesn't buy", 0, m.progress.upgrades.level(Upgrade.MEGA))
        m.tapButton("shopAction")
        assertEquals(1, m.progress.upgrades.level(Upgrade.MEGA))

        m.tapButton("birds")
        m.tapButton("bird:glider")
        m.doubleTap("birdAction")
        assertFalse("the bird BUY: a double tap doesn't buy", m.progress.birds.owns(com.jaypetez.byrdman.core.Bird.GLIDER))
        m.tapButton("birdAction")
        assertTrue(m.progress.birds.owns(com.jaypetez.byrdman.core.Bird.GLIDER))
    }

    @Test
    fun `the guard starts from the first tap - taps inside it don't push it back - issue 159`() {
        val m = Menu(Content.default, withCoins(500))
        m.press("shop")
        m.press("item:robin")
        m.press("shopAction")
        for (i in 0 until Menu.CONFIRM_TICKS / 5) {
            m.tick(4)
            m.press("shopAction")
        }
        assertEquals(500, m.progress.goals.wallet)
        // Exactly the guard after the first tap (the last tap was only a few ticks ago).
        m.tick(Menu.CONFIRM_TICKS - (Menu.CONFIRM_TICKS / 5) * 4)
        m.press("shopAction")
        assertTrue(m.progress.wardrobe.owns(skin("robin")))
    }

    @Test
    fun `the title fits with settings goals and shop and every shop tab fits`() {
        for ((w, h) in sizes) {
            val m = Menu(Content.default, withCoins(5000)) { LocalDate(2026, 11, 26) }
            val title = m.buttons(w, h)
            assertEquals(listOf("play", "endless", "zen", "settings", "goals", "shop", "daily", "remix"), title.map { it.id })
            assertFits("title", title, w, h)
            m.tapButton("shop", w, h)
            for (t in ShopLayout.TABS) {
                m.tapButton("shop:$t", w, h)
                val kind = ShopKind.ofTab(t)!!
                // Supporter Pack items are hidden until the pack is owned (SupporterTest). A shelf of more
                // than a page (skins and hats since batch 37) shows the rest behind MORE.
                val coin = kind.items.filter { !it.supporter && !it.golden }.map { "item:${it.id}" }
                val seen = ArrayList<String>()
                for (page in 0 until ShopLayout.pages(coin.size)) {
                    if (page > 0) m.tapButton("shopPage", w, h)
                    seen += m.buttons(w, h).filter { it.id.startsWith("item:") }.map { it.id }
                }
                assertEquals(coin, seen)
                val bs = m.buttons(w, h)
                assertTrue(bs.any { it.id == "shopAction" })
                assertFits("shop $t", bs + ShopLayout.preview(w, h), w, h)
                // Cards big enough to show a bird, a name and a price.
                val u = h / 100f
                for (b in bs.filter { it.id.startsWith("item:") }) assertTrue("${b.id} at ${w}x$h", b.right - b.left > 18 * u && b.bottom - b.top > 25 * u)
            }
        }
    }

    @Test
    fun `short shelves use the standard card height with the art on the label - issue 101`() {
        for ((w, h) in sizes) {
            val u = h / 100
            // A full page of the standard grid (two rows of three), as SKINS and HATS show.
            val skins = ShopLayout.items("skins", w, h, ShopKind.SKIN.items.filter { !it.supporter }.take(ShopLayout.PAGE))
            assertTrue("skins fill two rows (${skins.size})", skins.size > ShopLayout.COLUMNS)
            val standard = skins.first().let { it.bottom - it.top }
            for (tab in listOf("power-ups", "feathers")) {
                val kind = ShopKind.ofTab(tab)!!
                val cards = ShopLayout.items(tab, w, h, kind.items)
                assertTrue("$tab: a short shelf (${cards.size})", cards.size in 1..ShopLayout.COLUMNS)
                for (b in cards) {
                    assertEquals("$tab ${b.id} at ${w}x$h: a SKINS card's height", standard, b.bottom - b.top, 0.01f)
                    val power = kind == ShopKind.POWER
                    val artBottom = ShopLayout.artBottom(b, h, power)
                    val labelTop = ShopLayout.labelBaseline(b, h, power) - ShopLayout.LABEL_SIZE * u
                    assertTrue("$tab ${b.id}: the art sits on its label (${(labelTop - artBottom) / u}u apart)", labelTop - artBottom in 0f..4 * u)
                    assertTrue("$tab ${b.id}: the art inside its card", artBottom - 9.5f * u > b.top)
                }
                // Centred in the grid's height (34 to 95), not at its top.
                val mid = (cards.first().top + cards.first().bottom) / 2
                assertEquals("$tab: centred", (34 + 95) / 2f * u, mid, 0.5f * u)
                assertFits("$tab", ShopLayout.buttons(tab, "BUY", true, w, h, shown = kind.items), w, h)
            }
        }
    }

    @Test
    fun `the shop layout's default shelf never shows the gold Byrdman or a Supporter Pack item`() {
        val (w, h) = 1920f to 1080f
        val gold = "item:${com.jaypetez.byrdman.art.Cosmetics.GOLD_BYRDMAN.id}"
        val supporter = ShopKind.SKIN.items.filter { it.supporter }.map { "item:${it.id}" }.toSet()
        val all = ShopKind.SKIN.items.size
        val pages = 0 until ShopLayout.pages(all)
        val cards = pages.flatMap { ShopLayout.items("skins", w, h, page = it).map { b -> b.id } }
        val buttons = pages.flatMap { ShopLayout.buttons("skins", null, false, w, h, page = it).map { b -> b.id } }
        for (ids in listOf(cards, buttons)) {
            assertTrue("the coin skins are on the default shelf: $ids", "item:robin" in ids && "item:golden" in ids)
            assertFalse("the gold Byrdman is never a locked card priced 0: $ids", gold in ids)
            assertTrue("no Supporter Pack item: $ids", ids.none { it in supporter })
        }
    }

    @Test
    fun `purchases and what is on survive a save and load`() {
        val p = withCoins(2000)
        p.wardrobe.buy(skin("cardinal"), p.goals)
        p.wardrobe.buy(hat("tophat"), p.goals)
        p.wardrobe.buy(hat("cap"), p.goals)
        p.wardrobe.equip(skin("cardinal"))
        p.wardrobe.equip(hat("tophat"))
        val text = p.encode()
        assertTrue(text, text.startsWith("v=${Progress.VERSION};"))
        assertTrue(text, "skins=classic,cardinal" in text && "hats=none,cap,tophat" in text && "skin=cardinal" in text && "hat=tophat" in text)
        val back = Progress.decode(text)
        assertEquals(Outfit("cardinal", "tophat"), back.wardrobe.outfit)
        assertEquals(2000 - 600 - 600 - 100, back.goals.wallet)
        for (item in ShopKind.entries.flatMap { it.items }) assertEquals(item.id, p.wardrobe.owns(item), back.wardrobe.owns(item))
        assertEquals(text, back.encode())
    }

    @Test
    fun `old saves have only the free items`() {
        for (old in listOf(null, "", "endless=40;1-1=3", "v=1;endless=0;0-1=1", "v=2;wallet=900;0-1=2")) {
            val p = Progress.decode(old)
            assertEquals("$old", Outfit(), p.wardrobe.outfit)
            assertEquals("$old", listOf("classic"), ShopKind.SKIN.items.filter { p.wardrobe.owns(it) }.map { it.id })
            assertEquals("$old", listOf("none"), ShopKind.HAT.items.filter { p.wardrobe.owns(it) }.map { it.id })
        }
    }

    @Test
    fun `a damaged save can't give items or put on what isn't owned`() {
        val p = Progress.decode("v=3;wallet=10;skins=robin,,zebra,ROBIN;hats=crown;skin=golden;hat=halo;skins=;hats")
        assertTrue(p.wardrobe.owns(skin("robin")))
        assertTrue("the free ones always", p.wardrobe.owns(skin("classic")) && p.wardrobe.owns(hat("none")))
        assertTrue(p.wardrobe.owns(hat("crown")))
        assertFalse(p.wardrobe.owns(skin("golden")))
        assertEquals("golden isn't owned, halo doesn't exist", Outfit("classic", "none"), p.wardrobe.outfit)
        assertTrue(p.encode(), "skins=classic,robin;" in p.encode())

        // Worn but not bought: off again, whatever the order of the keys.
        val q = Progress.decode("skin=raven;hat=cap;v=3;hats=none")
        assertEquals(Outfit(), q.wardrobe.outfit)
        // Bought and worn, keys in any order.
        val r = Progress.decode("hat=cap;skin=raven;skins=raven;hats=cap")
        assertEquals(Outfit("raven", "cap"), r.wardrobe.outfit)
        // A wallet can't be spent below zero after a damaged load.
        val s = Progress.decode("wallet=-50")
        assertFalse(s.wardrobe.buy(hat("cap"), s.goals))
        assertEquals(0, s.goals.wallet)
    }

    @Test
    fun `reset progress takes the purchases back to the free ones`() {
        val m = Menu(Content.default, withCoins(1000))
        m.progress.wardrobe.buy(skin("raven"), m.progress.goals)
        m.progress.wardrobe.equip(skin("raven"))
        m.press("settings")
        m.press("tab:data")
        m.press("set:reset")
        m.answerGate()
        assertEquals(Outfit(), m.progress.wardrobe.outfit)
        assertFalse(m.progress.wardrobe.owns(skin("raven")))
        assertEquals(0, m.progress.goals.wallet)
        assertEquals(Outfit(), Progress.decode(m.progress.encode()).wardrobe.outfit)
    }
}
