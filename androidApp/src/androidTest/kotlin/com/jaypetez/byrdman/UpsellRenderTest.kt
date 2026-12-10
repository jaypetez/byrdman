package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import com.jaypetez.byrdman.ui.Upsell
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The Full Flight upsell (#277), drawn for real on a phone and a tablet: the paywall's trailer
 * moving world by world, its still strip with REDUCED MOTION, the glimpse after the World 2 boss
 * (standing still with reduced motion), and World 3's free first card on the map. The trailer
 * never paints over BUY, NOT NOW, RESTORE or BACK. Frames are saved to `frames/upsell-*.png`.
 */
@RunWith(AndroidJUnit4::class)
class UpsellRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }
    private val screens = listOf(1920 to 1080, 2560 to 1600)

    @After
    fun motionBack() {
        renderer.reducedMotion = false
    }

    private fun clear(id: String) = StageResult(id, 100, 0, 3, 3, 0, 0, 0)

    /** A free player with every stage up to [upTo] cleared. */
    private fun menu(upTo: String): Menu {
        val m = Menu(Content.default, Progress(), Settings(tutorialDone = true))
        for (s in Content.default.stages) {
            m.progress.record(clear(s.id))
            if (s.id == upTo) break
        }
        m.setFullFlight(false, Entitlement.NONE, "$4.99")
        return m
    }

    private fun Menu.tapOn(id: String, w: Int, h: Int) {
        val b = buttons(w.toFloat(), h.toFloat()).single { it.id == id }
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w.toFloat(), h.toFloat()))
    }

    private fun draw(m: Menu, w: Int, h: Int, name: String? = null): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        renderer.drawMenu(Canvas(bmp), m)
        if (name != null) File(outDir, "upsell-$name-${w}x$h.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    /** The pixels of [bmp] inside button [id] of [m]'s screen. */
    private fun pixelsOf(bmp: Bitmap, m: Menu, id: String): IntArray {
        val b = m.buttons(bmp.width.toFloat(), bmp.height.toFloat()).single { it.id == id }
        val l = b.left.toInt().coerceAtLeast(0)
        val t = b.top.toInt().coerceAtLeast(0)
        val r = b.right.toInt().coerceAtMost(bmp.width)
        val btm = b.bottom.toInt().coerceAtMost(bmp.height)
        return IntArray((r - l) * (btm - t)).also { bmp.getPixels(it, 0, r - l, l, t, r - l, btm - t) }
    }

    /** The paywall, opened from World 3's first locked card. */
    private fun paywall(w: Int, h: Int): Menu {
        val m = menu("2-5")
        m.tapOn("play", w, h)
        assertEquals("the map opens on World 3, where 3-1 is free", Screen.WorldMap(3), m.screen)
        m.tapOn("stage:3-2", w, h)
        // The grown-up check comes first (#32): answered, the paywall.
        val q = (m.screen as Screen.ParentGate).question
        for (c in q.answer.toString()) m.press("gate:$c")
        m.press("gate:ok")
        assertTrue(m.screen is Screen.Paywall)
        return m
    }

    @Test
    fun theTrailerPassesEachLockedWorldThenShowsTheStillStrip_andNeverCoversAButton() {
        for ((w, h) in screens) {
            val m = paywall(w, h)
            val shown = ArrayList<Int>()
            var first: Bitmap? = null
            for ((i, world) in m.trailerWorlds.withIndex()) {
                m.tick(if (i == 0) 5 else Upsell.TRAILER_WORLD_TICKS)
                val bmp = draw(m, w, h, "trailer-$world")
                if (first == null) first = bmp
                assertEquals("moving on ${w}x$h", 1, renderer.trailerDrawn)
                shown += renderer.trailerWorldDrawn
            }
            assertEquals("every locked world in order on ${w}x$h", m.trailerWorlds, shown)
            m.tick(Upsell.TRAILER_WORLD_TICKS)
            val after = draw(m, w, h, "trailer-end")
            assertEquals("the still strip once it is over", 0, renderer.trailerDrawn)
            // The buttons look the same whether the trailer moves or stands still: it never paints over them.
            for (id in listOf("buy", "notNow", "restore", "back")) {
                assertTrue("$id on ${w}x$h", pixelsOf(first!!, m, id).contentEquals(pixelsOf(after, m, id)))
            }
        }
    }

    @Test
    fun reducedMotionAndASkipShowTheStillStrip() {
        for ((w, h) in screens) {
            renderer.reducedMotion = true
            val still = paywall(w, h)
            draw(still, w, h, "trailer-still")
            assertEquals("REDUCED MOTION: the still strip from the first frame", 0, renderer.trailerDrawn)
            renderer.reducedMotion = false
            val skipped = paywall(w, h)
            draw(skipped, w, h)
            assertEquals(1, renderer.trailerDrawn)
            skipped.tapOn(Menu.TRAILER, w, h)
            draw(skipped, w, h)
            assertEquals("a tap skips it", 0, renderer.trailerDrawn)
        }
    }

    @Test
    fun theGlimpseShowsSnowyPeaks_movingOrStill() {
        for ((w, h) in screens) {
            val m = menu("2-4")
            m.tapOn("play", w, h)
            m.press("stage:2-5")
            m.finished(clear("2-5"))
            m.tapOn("continue", w, h)
            assertTrue(m.screen is Screen.Glimpse)
            val before = renderer.glimpseFrames
            val a = draw(m, w, h, "glimpse")
            assertEquals(before + 1, renderer.glimpseFrames)
            repeat(30) { renderer.onMenuTick() }
            val b = draw(m, w, h, "glimpse-later")
            assertFalse("its scenery drifts", a.sameAs(b))
            renderer.reducedMotion = true
            val c = draw(m, w, h, "glimpse-still")
            repeat(30) { renderer.onMenuTick() }
            val d = draw(m, w, h)
            assertTrue("with reduced motion it stands still", c.sameAs(d))
            renderer.reducedMotion = false
            m.tick(Upsell.GLIMPSE_TICKS * 5)
            assertTrue("it waits: never an offer by itself (#32)", m.screen is Screen.Glimpse)
            assertTrue("its ASK A GROWN-UP button", m.buttons(w.toFloat(), h.toFloat()).any { it.id == Menu.GLIMPSE_ASK })
        }
    }

    @Test
    fun worldThreesFirstCardIsFreeOnTheMap() {
        for ((w, h) in screens) {
            val m = menu("2-5")
            m.tapOn("play", w, h)
            assertEquals(Screen.WorldMap(3), m.screen)
            draw(m, w, h, "map-world3")
            val cards = m.buttons(w.toFloat(), h.toFloat()).filter { it.id.startsWith("stage:3-") }
            assertEquals(listOf("stage:3-1"), cards.filter { !it.fullFlight }.map { it.id })
            assertTrue(cards.single { it.id == "stage:3-1" }.enabled)
        }
    }
}
