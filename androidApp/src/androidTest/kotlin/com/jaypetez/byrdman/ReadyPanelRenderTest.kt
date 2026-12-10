package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.ui.Gesture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.pow

/**
 * The start screen's controls panel, drawn for real over the first stage of every world's look
 * (Training, Meadow, Forest, Snow), on a big screen and on small phones: the panel is fully on
 * screen (its orange outline shows on all four sides), and every line of text on it has a WCAG
 * contrast of at least 4.5 against the panel, even where the panel is at its lightest. The
 * left-handed panel's throw arrow points left. Frames are saved to `frames/ready-*.png`.
 */
@RunWith(AndroidJUnit4::class)
class ReadyPanelRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }

    private fun channel(v: Int): Double {
        val s = v / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(c: Int) = 0.2126 * channel(Color.red(c)) + 0.7152 * channel(Color.green(c)) + 0.0722 * channel(Color.blue(c))

    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun isOrange(c: Int) = Color.red(c) > 200 && Color.green(c) in 80..160 && Color.blue(c) < 80

    @Test
    fun panelIsOnScreenAndItsTextContrastsOnEveryWorld() {
        // Plus every other time of day (batch 20): dawn and fog, a sunset, a stormy night.
        val stages = listOf("0-1" to "training", "1-1" to "meadow", "2-1" to "forest", "3-1" to "snow", "1-2" to "dawn-fog", "1-3" to "sunset", "1-5" to "night-storm")
        val screens = listOf(1920 to 1080, 854 to 480, 1024 to 768)
        var checked = 0
        for ((id, look) in stages) for ((w, h) in screens) for (left in listOf(false, true)) {
            val name = "ready-$look-${w}x$h${if (left) "-left" else ""}"
            val g = Game.stage(id)
            assertEquals("$name: waiting for the first tap", Phase.READY, g.phase)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            renderer.reset()
            renderer.leftHanded = left
            try {
                renderer.draw(Canvas(bmp), g, demo = false)
            } finally {
                renderer.leftHanded = false
            }
            File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val r = renderer.readyLayout(w.toFloat(), h.toFloat(), left)
            val p = r.panel
            val k = r.textSize / 4.6f // the layout's unit after shrinking to fit

            // Fully on screen: the orange outline shows in the middle of all four sides.
            val cx = ((p.left + p.right) / 2).toInt()
            val cy = ((p.top + p.bottom) / 2).toInt()
            val reach = (r.outline + 2).toInt()
            fun orangeNear(x: Int, y: Int, alongX: Boolean) = (-reach..reach).any { d ->
                val px = if (alongX) x + d else x
                val py = if (alongX) y else y + d
                px in 0 until w && py in 0 until h && isOrange(bmp.getPixel(px, py))
            }
            assertTrue("$name: outline on the left", orangeNear(p.left.toInt(), cy, alongX = true))
            assertTrue("$name: outline on the right", orangeNear(p.right.toInt(), cy, alongX = true))
            assertTrue("$name: outline on top", orangeNear(cx, p.top.toInt(), alongX = false))
            assertTrue("$name: outline at the bottom", orangeNear(cx, p.bottom.toInt(), alongX = false))

            // The panel's lightest point, down its right margin (no text or icons there).
            val margin = (p.right - 1.5f * k).toInt()
            var bg = Color.BLACK
            for (y in (p.top + 4 * k).toInt() until (p.bottom - 4 * k).toInt()) {
                val c = bmp.getPixel(margin, y)
                if (luminance(c) > luminance(bg)) bg = c
            }
            assertTrue("$name: a dark panel (${Integer.toHexString(bg)})", luminance(bg) < 0.1)

            // Each line's text: its brightest pixels are the letters; they must stand out.
            val lines = r.rows.map { Triple(it.gesture.name, it.textX, it.baseline) to r.textSize } +
                listOf(Triple("footer", p.left + 3 * k, r.footerBaseline) to r.footerSize)
            for ((line, size) in lines) {
                val (what, x0, base) = line
                var best = bg
                var readable = 0
                for (y in (base - size * 0.74f).toInt() until base.toInt()) for (x in x0.toInt() until (p.right - 3 * k).toInt()) {
                    val c = bmp.getPixel(x, y)
                    if (contrast(c, bg) >= 4.5) readable++
                    if (luminance(c) > luminance(best)) best = c
                }
                val ratio = contrast(best, bg)
                assertTrue("$name $what: contrast ${"%.1f".format(ratio)} ≥ 4.5", ratio >= 4.5)
                assertTrue("$name $what: text drawn ($readable readable px)", readable > size * 2)
            }

            // The throw arrow points the way to swipe: its head (most orange) on that side.
            val icon = r.rows.single { it.gesture == Gesture.SWIPE_FORWARD }.icon
            var leftHalf = 0
            var rightHalf = 0
            val mid = (icon.left + icon.right) / 2
            for (y in icon.top.toInt() until icon.bottom.toInt()) for (x in icon.left.toInt() until icon.right.toInt()) {
                if (isOrange(bmp.getPixel(x, y))) if (x < mid) leftHalf++ else rightHalf++
            }
            if (left) assertTrue("$name: arrow points left ($leftHalf vs $rightHalf)", leftHalf > rightHalf)
            else assertTrue("$name: arrow points right ($leftHalf vs $rightHalf)", rightHalf > leftHalf)
            checked++
        }
        assertEquals(stages.size * 3 * 2, checked)
    }

    /**
     * Issue #62: the stage number on every world-map card, open (cream) or locked (grey), has a
     * WCAG contrast of at least 4.5 against its card. Saved to `frames/map-cards-*.png`.
     */
    @Test
    fun mapCardNumbersContrastWithTheirCards() {
        val clears = com.jaypetez.byrdman.ui.Progress().apply {
            for (id in listOf("0-1", "0-2", "1-1", "1-2")) {
                record(com.jaypetez.byrdman.core.StageResult(id, 3000, 10, 3, 3, 0, 0, 100, false))
            }
        }
        var open = 0
        var locked = 0
        for ((w, h) in listOf(1920 to 1080, 854 to 480)) for (world in listOf(0, 1)) {
            val menu = com.jaypetez.byrdman.ui.Menu(com.jaypetez.byrdman.core.Content.default, clears, com.jaypetez.byrdman.ui.Settings(tutorialDone = true))
            menu.press("play")
            while ((menu.screen as com.jaypetez.byrdman.ui.Screen.WorldMap).world > world) menu.press("prevWorld")
            while ((menu.screen as com.jaypetez.byrdman.ui.Screen.WorldMap).world < world) menu.press("nextWorld")
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            renderer.drawMenu(Canvas(bmp), menu)
            File(outDir, "map-cards-$world-${w}x$h.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val u = h / 100f
            val cards = menu.buttons(w.toFloat(), h.toFloat()).filter { it.id.startsWith("stage:") }
            assertTrue("world $world: cards drawn", cards.size >= 3)
            for (card in cards) {
                val name = "${w}x$h ${card.id}${if (card.enabled) "" else " (locked)"}"
                // The card itself, left of the number (drawText: centred, 5u tall, baseline at top + 9u).
                val bg = bmp.getPixel((card.left + 1.5f * u).toInt(), (card.top + 7 * u).toInt())
                val cx = (card.left + card.right) / 2
                // The glyphs' own colour, not their soft shadow's: the inside of each stroke is one
                // solid colour, so it is the commonest colour in the number's box after the card's.
                // (The shadow is a blur: many shades, few pixels of each.)
                val counts = HashMap<Int, Int>()
                for (y in (card.top + 9 * u - 5 * u * 0.74f).toInt() until (card.top + 9 * u).toInt()) {
                    for (x in (cx - 5 * u).toInt() until (cx + 5 * u).toInt()) {
                        val c = bmp.getPixel(x, y)
                        if (c != bg) counts.merge(c, 1, Int::plus)
                    }
                }
                val (glyph, solid) = counts.maxBy { it.value }.toPair()
                assertTrue("$name: number drawn ($solid px of ${Integer.toHexString(glyph)})", solid > 5 * u)
                val ratio = contrast(glyph, bg)
                assertTrue("$name: number contrast ${"%.1f".format(ratio)} ≥ 4.5 (${Integer.toHexString(glyph)} on ${Integer.toHexString(bg)})", ratio >= 4.5)
                if (card.enabled) open++ else locked++
            }
        }
        assertTrue("open cards checked ($open)", open > 0)
        assertTrue("locked cards checked ($locked)", locked > 0)
    }

    /**
     * Issue #97: a card locked behind Full Flight (World 3 and up, without it; Worlds 1 and 2 are free, #130) has its stage number
     * at a WCAG contrast of at least 4.5 against its muted card, on every world's map (each drawn in
     * its own backdrop). Saved to `frames/map-locked-*.png`.
     */
    @Test
    fun lockedCardNumbersPassContrast() {
        val clears = com.jaypetez.byrdman.ui.Progress().apply {
            record(com.jaypetez.byrdman.core.StageResult("2-1", 3000, 10, 3, 3, 0, 0, 100, false))
        }
        var locked = 0
        for ((w, h) in listOf(1920 to 1080, 854 to 480)) for (world in 3..7) {
            val menu = com.jaypetez.byrdman.ui.Menu(com.jaypetez.byrdman.core.Content.default, clears, com.jaypetez.byrdman.ui.Settings(tutorialDone = true))
            menu.setFullFlight(false)
            menu.press("play")
            while ((menu.screen as com.jaypetez.byrdman.ui.Screen.WorldMap).world < world) menu.press("nextWorld")
            assertEquals(world, (menu.screen as com.jaypetez.byrdman.ui.Screen.WorldMap).world)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            renderer.drawMenu(Canvas(bmp), menu)
            File(outDir, "map-locked-$world-${w}x$h.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val u = h / 100f
            val cards = menu.buttons(w.toFloat(), h.toFloat()).filter { it.id.startsWith("stage:") && it.fullFlight }
            assertTrue("world $world: locked cards drawn", cards.size >= 3)
            for (card in cards) {
                val name = "${w}x$h ${card.id}"
                val bg = bmp.getPixel((card.left + 1.5f * u).toInt(), (card.top + 6 * u).toInt())
                val cx = (card.left + card.right) / 2
                // The number: 5u text on the 7.5u baseline. Its glyphs' own colour is the commonest
                // colour in its box after the card's (the soft shadow is many shades, few pixels each).
                val counts = HashMap<Int, Int>()
                for (y in (card.top + 7.5f * u - 5 * u * 0.74f).toInt() until (card.top + 7.5f * u).toInt()) {
                    for (x in (cx - 5 * u).toInt() until (cx + 5 * u).toInt()) {
                        val c = bmp.getPixel(x, y)
                        if (c != bg) counts.merge(c, 1, Int::plus)
                    }
                }
                val (glyph, solid) = counts.maxBy { it.value }.toPair()
                assertTrue("$name: number drawn ($solid px of ${Integer.toHexString(glyph)})", solid > 5 * u)
                val ratio = contrast(glyph, bg)
                assertTrue("$name: number contrast ${"%.1f".format(ratio)} ≥ 4.5 (${Integer.toHexString(glyph)} on ${Integer.toHexString(bg)})", ratio >= 4.5)
                locked++
            }
        }
        assertTrue("locked cards checked ($locked)", locked >= 2 * 6 * 3)
    }

    /**
     * The title screen's wallet, drawn straight over the bright scenery, has a dark rim: above the
     * top of each white letter column there is a pixel with a contrast of at least 4.5 to it.
     */
    @Test
    fun titleWalletTextHasADarkRim() {
        for ((w, h) in listOf(1920 to 1080, 854 to 480)) {
            val menu = com.jaypetez.byrdman.ui.Menu(com.jaypetez.byrdman.core.Content.default, com.jaypetez.byrdman.ui.Progress())
            assertEquals(com.jaypetez.byrdman.ui.Screen.Title, menu.screen)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            renderer.drawMenu(Canvas(bmp), menu)
            File(outDir, "title-wallet-${w}x$h.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val u = h / 100f
            // drawWallet: right-aligned at w - 4u on the 96u baseline, 4.5u text; the "0" is the
            // last ~2.8u before the right edge (the coin icon is further left).
            val right = (w - 4 * u).toInt()
            val base = (96 * u).toInt()
            val rim = maxOf(2, (4.5f * u * 0.16f).toInt()) + 1
            var columns = 0
            var rimmed = 0
            for (x in (w - 4 * u - 2.8f * u).toInt() until right) {
                val top = ((base - 5 * u).toInt() until base).firstOrNull { y ->
                    val c = bmp.getPixel(x, y)
                    Color.red(c) >= 245 && Color.green(c) >= 245 && Color.blue(c) >= 245
                } ?: continue
                columns++
                val darkest = (1..rim).map { bmp.getPixel(x, top - it) }.minBy { luminance(it) }
                if (contrast(Color.WHITE, darkest) >= 4.5) rimmed++
            }
            assertTrue("${w}x$h: the wallet's digits drawn ($columns columns)", columns >= 3)
            assertTrue("${w}x$h: a dark rim over the digits ($rimmed of $columns columns)", rimmed >= columns * 8 / 10)
        }
    }
}
