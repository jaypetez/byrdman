package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.PowerUps
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** Batch 30: power-up upgrades in the shop, bought with earned coins, and their save (version 8). */
class UpgradesTest {
    private val w = 1920f
    private val h = 1080f

    private fun withCoins(n: Int): Progress = Progress.decode("v=5;wallet=$n")

    private fun Menu.tapButton(id: String) {
        // A person's taps, not a double tap: the shop's confirm counts only after its guard (#159).
        tick(Menu.CONFIRM_TICKS)
        val b = buttons(w, h).single { it.id == id }
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
    }

    private fun Menu.action() = shopAction(screen as Screen.Shop)

    @Test
    fun `the shop's power-up shelf upgrades a power-up a level at a time for coins after a second tap`() {
        val p = withCoins(500)
        val m = Menu(Content.default, p)
        m.tapButton("shop")
        m.tapButton("shop:power-ups")
        val s = m.screen as Screen.Shop
        assertEquals(ShopKind.POWER, s.kind)
        assertEquals("opens on the first power-up", "magnet", s.item.id)
        m.tapButton("item:mega")
        assertEquals("UPGRADE: 150 COINS" to true, m.action())
        m.tapButton("shopAction")
        assertEquals("the first tap only asks", 0, p.upgrades.level(Upgrade.MEGA))
        assertEquals(500, p.goals.wallet)
        assertEquals("TAP AGAIN TO UPGRADE" to true, m.action())
        m.tapButton("shopAction")
        assertEquals(1, p.upgrades.level(Upgrade.MEGA))
        assertEquals(350, p.goals.wallet)
        assertEquals("UPGRADE: 300 COINS" to true, m.action())
        m.tapButton("shopAction")
        m.tapButton("shopAction")
        assertEquals(2, p.upgrades.level(Upgrade.MEGA))
        assertEquals(50, p.goals.wallet)
        assertEquals("NEED 600 COINS" to false, m.action())
        // Each power-up has its own level: the magnet's first one still costs 150, more than is left.
        m.tapButton("item:magnet")
        assertEquals(0, p.upgrades.level(Upgrade.MAGNET))
        assertEquals("NEED 150 COINS" to false, m.action())
        // What the runs get: the levels bought, power-ups on.
        assertEquals(PowerUps(on = true, magnet = 0, mega = 2, rocket = 0), p.upgrades.powerUps())
    }

    @Test
    fun `a power-up stops at its top level and nothing on the shelf can be worn`() {
        val p = withCoins(5000)
        val u = p.upgrades
        repeat(PowerUps.MAX_LEVEL) { assertTrue(u.buy(Upgrade.ROCKET, p.goals)) }
        assertTrue(u.maxed(Upgrade.ROCKET))
        assertNull(u.nextPrice(Upgrade.ROCKET))
        assertFalse(u.buy(Upgrade.ROCKET, p.goals))
        assertEquals(5000 - Upgrades.PRICES.sum(), p.goals.wallet)
        val m = Menu(Content.default, p)
        m.tapButton("shop")
        m.tapButton("shop:power-ups")
        m.tapButton("item:rocket")
        assertEquals("MAX LEVEL" to false, m.action())
        val rocket = ShopKind.POWER.item("rocket")!!
        assertFalse(p.wardrobe.equip(rocket))
        assertFalse(p.wardrobe.buy(rocket, p.goals))
        assertEquals(5000 - Upgrades.PRICES.sum(), p.goals.wallet)
    }

    @Test
    fun `each level lasts longer and the magnet reaches further`() {
        for (up in Upgrade.entries) {
            val ticks = (0..PowerUps.MAX_LEVEL).map(up::ticksAt)
            assertEquals(up.name, ticks.sorted().distinct(), ticks)
        }
        assertEquals(listOf(4, 5, 6, 7), (0..3).map(Upgrade.MAGNET::reachAt))
        // The shop says what the game does.
        val g = Game.stage("1-1", powerUps = PowerUps(on = true, mega = 2))
        assertEquals(g.powerUps.megaTicks, Upgrade.MEGA.ticksAt(2))
        assertEquals(Config.MEGA_TICKS + 2 * Config.MEGA_TICKS_PER_LEVEL, Upgrade.MEGA.ticksAt(2))
    }

    @Test
    fun `upgrade levels save and load a version 5 save loads with none junk is clamped or dropped and reset clears them`() {
        val p = withCoins(1000)
        p.upgrades.buy(Upgrade.MAGNET, p.goals)
        p.upgrades.buy(Upgrade.ROCKET, p.goals)
        p.upgrades.buy(Upgrade.ROCKET, p.goals)
        val text = p.encode()
        assertTrue(text, text.startsWith("v=${Progress.VERSION};") && Progress.VERSION >= 8)
        assertTrue(text, ";up.magnet=1;up.mega=0;up.rocket=2" in text)
        val back = Progress.decode(text)
        assertEquals(PowerUps(true, 1, 0, 2), back.upgrades.powerUps())
        assertEquals(text, back.encode())

        // The migration: a version 5 save (no upgrade keys) keeps everything and has every power-up at 0.
        val v5 = "v=5;endless=120;1-1=3;iron=1-1;time=;wallet=777;skins=classic,robin;hats=none;skin=robin;hat=none"
        val old = Progress.decode(v5)
        assertEquals(PowerUps.ON, old.upgrades.powerUps())
        assertEquals(777, old.goals.wallet)
        assertEquals(setOf("1-1"), old.ironBadges)
        assertEquals("robin", old.wardrobe.outfit.skin)
        assertTrue(old.encode().startsWith("v=${Progress.VERSION};"))
        assertTrue(old.encode().contains(";up.magnet=0;up.mega=0;up.rocket=0;"))

        // A version 6 save (the remix's: r.* keys, no upgrade keys) keeps its remix keys and has every power-up at 0.
        val v6text = "v=6;endless=5;1-1=1;r.5=0/1/5_1_1/1/x"
        val v6 = Progress.decode(v6text)
        assertEquals(PowerUps.ON, v6.upgrades.powerUps())
        assertEquals(Progress.decode(v6text).remix.encode(), Progress.decode(v6.encode()).remix.encode())
        assertTrue(v6.encode(), v6.encode().startsWith("v=${Progress.VERSION};") && v6.encode().contains(";up.magnet=0;up.mega=0;up.rocket=0;"))

        // A version 7 save (the events': ev.* keys, no upgrade keys) keeps its event progress and hats
        // and has every power-up at 0; its Endless best stays the classic one (no power-up best yet).
        val v7text = "v=7;endless=640;1-1=3;ev.halloween.2026=150,3,1;ev.hats=witch;hat=witch;r.5=0/1/5_1_1/1/x"
        val v7 = Progress.decode(v7text)
        assertEquals(PowerUps.ON, v7.upgrades.powerUps())
        assertEquals(setOf("witch"), v7.events.hats)
        assertEquals("witch", v7.wardrobe.outfit.hat)
        assertEquals(640, v7.endlessBest)
        assertEquals(0, v7.endlessPowerBest)
        assertEquals(Progress.decode(v7text).events.encode(), Progress.decode(v7.encode()).events.encode())
        assertTrue(v7.encode(), v7.encode().startsWith("v=${Progress.VERSION};") && v7.encode().contains(";up.magnet=0;up.mega=0;up.rocket=0;"))
        assertTrue(v7.encode(), ";ev.hats=witch" in v7.encode())

        val junk = Progress.decode("v=8;up.magnet=9;up.mega=-2;up.rocket=x;up.laser=3;up.=1")
        assertEquals(PowerUps(true, 3, 0, 0), junk.upgrades.powerUps())

        back.clear()
        assertEquals(PowerUps.ON, back.upgrades.powerUps())
    }

    @Test
    fun `Endless with power-ups keeps its own best and the classic best from before is kept never compared or overwritten`() {
        // A version 5 player with a classic Endless best of 900.
        val p = Progress.decode("v=5;endless=900;1-1=1;1-2=1;1-3=1;1-4=1;1-5=1")
        assertEquals(900, p.endlessBest)
        assertEquals("power-up runs start from nothing", 0, p.endlessPowerBest)
        // An Endless run now has power-ups on...
        assertTrue(Game.endless(1, powerUps = p.upgrades.powerUps()).powerUps.on)
        // ...and records into it, whether below or above the classic one.
        p.recordEndless(400)
        assertEquals(400, p.endlessPowerBest)
        p.recordEndless(1200)
        assertEquals(1200, p.endlessPowerBest)
        assertEquals("the classic best is untouched", 900, p.endlessBest)
        val back = Progress.decode(p.encode())
        assertEquals(900, back.endlessBest)
        assertEquals(1200, back.endlessPowerBest)
        assertTrue(p.encode(), ";endless=900;endless.pu=1200;" in p.encode())
        // The old separate key (a classic best) joins the classic best only.
        back.keepClassicBest(950)
        assertEquals(950, back.endlessBest)
        assertEquals(1200, back.endlessPowerBest)
    }

    @Test
    fun `the shelf fits every screen prices are coins and nothing on it is for money`() {
        for ((sw, sh) in listOf(1920f to 1080f, 1440f to 1080f, 2400f to 1080f, 1024f to 768f) + PlatformLayoutTest.TABLETS) {
            val buttons = ShopLayout.buttons("power-ups", "UPGRADE: 150 COINS", true, sw, sh)
            assertEquals(3, buttons.count { it.id.startsWith("item:") })
            for (b in buttons) assertTrue("${b.id} at ${sw}x$sh", b.left >= 0 && b.right <= sw && b.top >= 0 && b.bottom <= sh)
        }
        assertEquals(listOf("skins", "hats", "power-ups", "event", "feathers"), ShopLayout.TABS)
        // Every price on the shelf is a whole number of coins from the wallet.
        val p = withCoins(0)
        val m = Menu(Content.default, p)
        m.tapButton("shop")
        m.tapButton("shop:power-ups")
        for (up in Upgrade.entries) {
            m.tapButton("item:${up.id}")
            val (label, enabled) = m.action()
            assertTrue(label, label.endsWith("COINS") && !label.contains("$"))
            assertFalse(enabled)
        }
    }
}
