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
 * Launch 06 (platform screens): the safe area (#135), tablet and foldable sizes (#136), the menu sun
 * (#226) and the HUD's physical size (#195), checked on the JVM over every menu screen.
 */
class PlatformLayoutTest {
    private fun overlaps(a: Button, b: Button) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    /** A player with Worlds 1 to 3 cleared (Endless, the daily and remixes open), with or without Full Flight. */
    private fun menu(owned: Boolean = true): Menu {
        val p = Progress()
        for (id in Content.default.stages.map { it.id }.filter { Progress.worldOf(it) in 0..3 }) p.record(StageResult(id, 100, 0, 3, 3, 0, 0, 0))
        return Menu(Content.default, p, Settings(tutorialDone = true)) { LocalDate(2026, 12, 2) }.also {
            it.setFullFlight(owned, if (owned) Entitlement.OWNED else Entitlement.NONE, price = "$4.99")
        }
    }

    /** Every screen a player can reach, each opened on a fresh menu: (name, how to open it). */
    private val screens: List<Pair<String, (Boolean) -> Menu>> = buildList {
        add("title" to { owned -> menu(owned) })
        add("map" to { owned -> menu(owned).apply { press("play") } })
        add("map world 1" to { owned -> menu(owned).apply { press("play"); while ((screen as Screen.WorldMap).world > 1) press("prevWorld") } })
        add("stage" to { owned -> menu(owned).apply { press("play"); press("stage:1-1") } })
        add("stage with skip" to { owned -> menu(owned).apply { press("play"); press("stage:1-1"); tutorialOn = true } })
        add("pause" to { owned -> menu(owned).apply { press("play"); press("stage:1-1"); press("pause") } })
        add("practice pause" to { owned -> menu(owned).apply { press("play"); press("practice:1-1"); press("pstart:0"); press("pause") } })
        add("practice start" to { owned -> menu(owned).apply { press("play"); press("practice:1-1") } })
        add("results" to { owned -> menu(owned).apply { press("play"); press("stage:1-1"); finished(StageResult("1-1", 100, 0, 3, 3, 0, 0, 0), demo = true) } })
        add("goals" to { owned -> menu(owned).apply { press("goals") } })
        add("shop" to { owned -> menu(owned).apply { press("shop") } })
        add("daily" to { owned -> menu(owned).apply { press("daily") } })
        add("remix" to { owned -> menu(owned).apply { press("remix") } })
        add("paywall" to { _ -> menu(false).apply { press("remix") } })
        add("grown-up check" to { _ -> menu(false).apply { press("remix"); press("buy") } })
        for (tab in Menu.TABS) add("settings $tab" to { owned -> menu(owned).apply { press("settings"); press("tab:$tab") } })
    }

    /** Phones at 20:9 with a cutout on either short edge (landscape both ways), plus tablets and a foldable with bars. */
    private val cases = listOf(
        Triple(2400f, 1080f, SafeArea(left = 40f)),
        Triple(2400f, 1080f, SafeArea(right = 40f)),
        // A Pixel 7's punch hole in landscape (its bounding box is 136 px from the edge), with the bars.
        Triple(2400f, 1080f, SafeArea(left = 136f, top = 63f, bottom = 63f)),
        Triple(2400f, 1080f, SafeArea(right = 136f, top = 63f, bottom = 63f)),
        Triple(1280f, 800f, SafeArea(top = 32f, bottom = 64f)),
        Triple(2560f, 1600f, SafeArea(top = 48f, bottom = 96f)),
        Triple(2208f, 1840f, SafeArea(left = 80f, top = 48f, bottom = 96f)),
        // iPads (#30): full screen with the home indicator's inset (20 pt at 2x), and the tall window's
        // 4:3 band as the screen the game is given (#33): the bars, and the indicator in the bottom one, lie outside it.
        Triple(2048f, 1536f, SafeArea(bottom = 40f)),
        Triple(2732f, 2048f, SafeArea(bottom = 40f)),
        Triple(TALL_WINDOW.first, Viewport.gameHeight(TALL_WINDOW.first, TALL_WINDOW.second), SafeArea()),
    )

    @Test
    fun `a window taller than 4 to 3 shows the game in a 4 to 3 band and the rest fill - 30`() {
        // A tall resizable iPad window (decision 14 of #25): 1536 wide, so a 1152 band and 448 above and below.
        assertEquals(1152f, Viewport.gameHeight(TALL_WINDOW.first, TALL_WINDOW.second))
        assertEquals(SafeArea(top = 448f, bottom = 448f), Viewport.bars(TALL_WINDOW.first, TALL_WINDOW.second))
        // Exactly 4:3, and wider (20:9, 16:10): the whole window.
        for ((w, h) in listOf(2048f to 1536f, 2732f to 2048f, 2400f to 1080f, 2560f to 1600f)) {
            assertEquals("${w}x$h", h, Viewport.gameHeight(w, h))
            assertTrue("${w}x$h has no bars", Viewport.bars(w, h).none)
        }
    }

    @Test
    fun `a window wider than 21 to 9 shows the game in a 21 to 9 band with bars at the sides - 33`() {
        // A short wide iPad window, 2800 x 900 px: a 2100 wide band, 350 each side.
        assertEquals(2100f, Viewport.gameWidth(2800f, 900f))
        assertEquals(900f, Viewport.gameHeight(2800f, 900f))
        assertEquals(SafeArea(left = 350f, right = 350f), Viewport.bars(2800f, 900f))
        // 21:9 itself and anything up to it: the whole width.
        for ((w, h) in listOf(2100f to 900f, 2400f to 1080f, 2048f to 1536f, 1536f to 2048f)) assertEquals("${w}x$h", w, Viewport.gameWidth(w, h))
    }

    /** The HUD's columns apart and inside the screen in a [w] x [h] px band at [density] px a point, on a paused stage. */
    private fun hudFits(w: Float, h: Float, density: Float): Boolean {
        val m = menu()
        m.hudMinUnit = HudLayout.minUnit(density)
        m.press("play")
        m.press("stage:1-1")
        val unit = m.hudUnit(h)
        val l = HudLayout.leftColumn(w, h, unit)
        val r = HudLayout.rightColumn(w, h, unit)
        return !overlaps(l, r) && l.left >= 0f && r.right <= w && l.bottom <= h && r.bottom <= h
    }

    @Test
    fun `the smallest window the iOS app allows still fits the HUD and a narrower one would not - 33`() {
        // Every window at least MIN_WIDTH_PT x MIN_HEIGHT_PT on a 2x iPad: the smallest band is 4:3 at the minimum.
        val d = 2f
        val minW = Viewport.MIN_WIDTH_PT * d
        val minH = Viewport.MIN_HEIGHT_PT * d
        for ((ww, wh) in listOf(minW to minH, minW to 3f * minH, 3f * minW to minH)) {
            val w = Viewport.gameWidth(ww, wh)
            val h = Viewport.gameHeight(ww, wh)
            assertTrue("${ww}x$wh (band ${w}x$h)", hudFits(w, h, d))
            for ((name, open) in screens) {
                val bs = open(true).buttons(w, h)
                for (b in bs) assertTrue("$name ${w}x$h: ${b.id} off screen", b.left >= 0 && b.top >= 0 && b.right <= w && b.bottom <= h)
            }
        }
        // R4's finding: a 512 pt wide tall window (1024 px) squeezes the columns together.
        assertFalse("a 512 pt window", hudFits(1024f, Viewport.gameHeight(1024f, 2048f), d))
    }

    @Test
    fun `every button on every screen lies inside the safe area - 135`() {
        for ((w, h, safe) in cases) for ((name, open) in screens) for (owned in listOf(true, false)) {
            val m = open(owned)
            m.safe = safe
            val bs = m.buttons(w, h)
            assertTrue("$name has buttons", bs.isNotEmpty())
            for (b in bs) assertTrue("$name ${w}x$h $safe: ${b.id} $b outside the safe area", safe.holds(b, w, h))
        }
    }

    @Test
    fun `a tap lands on the button drawn in the safe area not where it was without it - 135`() {
        val m = menu()
        m.safe = SafeArea(left = 136f, top = 63f, bottom = 63f)
        val play = m.buttons(2400f, 1080f).single { it.id == "play" }
        val bare = m.layout(2400f, 1080f).single { it.id == "play" }
        assertTrue("moved by the safe area", play.left > bare.left)
        assertEquals("play", m.tap((play.left + play.right) / 2, play.top + 1f, 2400f, 1080f))
    }

    @Test
    fun `the HUD's columns lie inside the safe area and clear of the pause button and menu - 135 195`() {
        // A 420 dpi phone (2.625 px a dp) and a 320 dpi tablet (2.0).
        for ((w, h, safe) in cases) {
            // Phones and the foldable at 420 dpi, the 7" tablet at 213 dpi, the 10" one at 320 dpi.
            val density = when (h) { 800f -> 1.33f; 1600f, 1536f, 2048f, 1152f -> 2.0f; else -> 2.625f } // iPads are 2x
            val m = menu()
            m.safe = safe
            m.hudMinUnit = HudLayout.minUnit(density)
            m.press("play")
            m.press("stage:1-1")
            m.press("pause")
            val iw = safe.width(w)
            val ih = safe.height(h)
            val unit = m.hudUnit(ih)
            val hud = listOf(HudLayout.leftColumn(iw, ih, unit), HudLayout.rightColumn(iw, ih, unit)).map(safe::toScreen)
            for (c in hud) assertTrue("${w}x$h $safe: ${c.id} $c outside the safe area", safe.holds(c, w, h))
            assertFalse("${w}x$h $safe: the columns apart, ${hud[0]} and ${hud[1]}", overlaps(hud[0], hud[1]))
            val u = ih / 100
            for (b in m.buttons(w, h)) for (c in hud) {
                val near = b.left < c.right + 2 * u && c.left - 2 * u < b.right && b.top < c.bottom + 2 * u && c.top - 2 * u < b.bottom
                assertFalse("${w}x$h: ${b.id} within 2u of the HUD's ${c.id}", near)
            }
            // The pause button between the columns: on the 20:9 phones, where #195 grew the HUD. (On 4:3
            // and near-square screens the right column's room for its longest label already reached
            // past the middle before; the labels drawn there are short.)
            if (w / h < 2f) continue
            m.press("resume")
            val pause = m.buttons(w, h).single { it.id == "pause" }
            for (c in hud) assertFalse("${w}x$h: pause under the HUD's ${c.id}", overlaps(pause, c))
        }
    }

    @Test
    fun `the phone HUD is at least 27 dp a heart and the tablet's is not shrunk - 195`() {
        // The 2400x1080 phone at 420 dpi: hearts were 48 px (12 units at 1080/270), 2.9 mm.
        val phone = HudLayout.unit(1080f, HudLayout.minUnit(2.625f))
        val heartDp = HudLayout.ICON * phone / 2.625f
        assertTrue("phone heart $heartDp dp", heartDp >= 27f - 0.01f)
        assertTrue("about 4.3 mm: ${heartDp / 160f * 25.4f} mm", heartDp / 160f * 25.4f >= 4.2f)
        assertTrue("larger than the world scale", phone > 1080f / 270f * 1.4f)
        // The 10" tablet (320 dpi) already drew it at 5.9 px a unit: unchanged.
        assertEquals(1600f / 270f, HudLayout.unit(1600f, HudLayout.minUnit(2.0f)), 0.001f)
        // The labels follow the same unit: the counters are at least 9 units of it.
        assertTrue(HudLayout.LABEL_SIZE * phone / 2.625f >= 20f)
    }

    @Test
    fun `in a boss stage the HUD keeps the world scale so the 215 corner holds - 195`() {
        // HUD units are world units at the world scale: PowerRingsTest checks the counters fit in Config.HUD_CORNER_W.
        assertEquals(1080f / 270f, HudLayout.unit(1080f, HudLayout.minUnit(2.625f), bossStage = true), 0.0001f)
        assertTrue(HudLayout.unit(1080f, HudLayout.minUnit(2.625f), bossStage = false) > 1080f / 270f * 1.4f)
        // Every boss stage is one the renderer sees as such: its level has a boss.
        val bossStages = Content.default.stages.filter { s -> com.jaypetez.byrdman.core.Game.stage(s.id).level.entities.any { it.kind.boss } }
        assertTrue("boss stages found: ${bossStages.map { it.id }}", bossStages.size >= 10)
    }

    @Test
    fun `layouts fit at tablet and foldable sizes with nothing overlapping - 136`() {
        for ((w, h) in TABLETS) for ((name, open) in screens) for (owned in listOf(true, false)) {
            val m = open(owned)
            val bs = m.buttons(w, h)
            for (b in bs) assertTrue("$name ${w}x$h: ${b.id} $b off screen", b.left >= 0 && b.top >= 0 && b.right <= w && b.bottom <= h)
            for (a in bs) for (b in bs) if (a !== b && a.id != "badge" && b.id != "badge") {
                assertFalse("$name ${w}x$h: ${a.id} overlaps ${b.id}", overlaps(a, b))
            }
        }
    }

    @Test
    fun `the title and PLAY keep clear of the side columns on a foldable - 136`() {
        for ((w, h) in TABLETS + listOf(2440f to 2268f, 1440f to 1080f, 2400f to 1080f)) {
            val m = menu()
            val u = h / 100
            val bs = m.buttons(w, h) + DailyLayout.card(h)
            val title = TitleLayout.titleBox(w, h)
            for (b in bs) assertFalse("${w}x$h: the title overlaps ${b.id}", overlaps(title, b))
            val middle = bs.filter { it.id in setOf("play", "endless", "zen") }
            val sides = bs - middle.toSet()
            for (a in middle) for (b in sides) {
                val gap = maxOf(b.left - a.right, a.left - b.right, b.top - a.bottom, a.top - b.bottom)
                assertTrue("${w}x$h: ${a.id} ${gap / u}u from ${b.id}", gap >= 3 * u - 0.01f)
            }
        }
        // Wide screens keep the title at 16u and PLAY 60u wide.
        assertEquals(16f, TitleLayout.titleSize(222f), 0f)
        assertEquals(30f, TitleLayout.half(160f), 0f)
    }

    @Test
    fun `the menu sun keeps clear of SETTINGS - 226`() {
        for (wu in listOf(160f, 200f, 222f, 133.3f)) {
            val h = 1000f
            val u = h / 100
            val w = wu * u
            val x = MenuSky.bodyX(0.80f, w, u)
            assertTrue("sun at ${x / u}u on a ${wu}u screen", x <= w - 44 * u + 0.01f)
            // The sun (radius 5% of the height) with its glow (1.7 times) stays left of SETTINGS.
            val settings = menu().buttons(w, h).single { it.id == "settings" }
            assertTrue("$wu: glow ${(x + 1.7f * 5 * u) / u}u reaches SETTINGS at ${settings.left / u}u", x + 1.7f * 5 * u <= settings.left)
        }
        // On a wide phone it stays where it was.
        assertEquals(0.8f * 2400f, MenuSky.bodyX(0.80f, 2400f, 10.8f), 0.01f)
        // With a cutout on the right it moves in with the safe area.
        assertTrue(MenuSky.bodyX(0.80f, 1600f, 10f, safeRight = 100f) <= 1600f - 100f - 440f)
    }

    @Test
    fun `the bottom notes stay inside the safe area - 135`() {
        // The paywall note, Settings' second DATA note and the Support note, with their glyphs' feet.
        val notes = listOf(Menu.PAYWALL_NOTE_Y to 3.2f, Menu.NOTES_TOP + Menu.NOTE_PITCH to 3.2f, Menu.SUPPORT_NOTE_Y to 3.2f)
        for ((w, h, safe) in cases) for ((y, size) in notes) {
            val u = safe.height(h) / 100
            val foot = safe.top + y * u + 0.25f * size * u
            assertTrue("${w}x$h $safe: a note at ${y}u ends at $foot, below the safe bottom ${h - safe.bottom}", foot <= h - safe.bottom)
        }
    }

    companion object {
        /**
         * A tall resizable iPad window, narrower than 4:3 (decision 14 of #25: the game shows in a 4:3 band):
         * an iPad held upright, in pixels. A 1024 px wide one (512 pt) is too narrow for the HUD's columns at
         * their minimum size: #33's minimum window size keeps windows above that.
         */
        val TALL_WINDOW = 1536f to 2048f

        /**
         * iPad sizes (#30): a 10.2"-class iPad and the 12.9" Pro full screen (both 4:3), and the tall
         * window's game area, from [Viewport] as #33 lays it out.
         */
        val IPADS = listOf(2048f to 1536f, 2732f to 2048f, TALL_WINDOW.first to Viewport.gameHeight(TALL_WINDOW.first, TALL_WINDOW.second))

        /** sw600dp (a 7" tablet at mdpi), sw720dp-class 16:10 (the 10" AVD), a foldable's near-square inner screen, and the iPads. */
        val TABLETS = listOf(1280f to 800f, 2560f to 1600f, 2208f to 1840f) + IPADS
    }
}
