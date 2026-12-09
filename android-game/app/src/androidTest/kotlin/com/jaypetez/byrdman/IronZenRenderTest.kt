package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.core.TargetTimes
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Frames of the map with Iron badges and time stars, the Iron and Zen HUDs, and an Iron clear's
 * results, saved as PNGs (app files dir, `frames/`) for a person to look at.
 */
@RunWith(AndroidJUnit4::class)
class IronZenRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }

    private fun save(bmp: Bitmap, name: String) =
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun clear(id: String, iron: Boolean = false, ticks: Int = TargetTimes.ticksFor(id, powerUps = false)) =
        StageResult(id, ticks, 10, 3, 3, 0, 0, 100, false, iron = iron, targetTicks = TargetTimes.ticksFor(id, powerUps = false))

    /** 1-1: 3 stars, Iron badge and time star. 1-2: 3 stars, neither. 1-3: 2 stars. */
    private fun progress() = Progress().apply {
        record(clear("1-1"))
        record(clear("1-1", iron = true))
        record(clear("1-2", ticks = 99_999))
        record(clear("1-3").copy(heartsLost = 1))
        record(clear("1-4").copy(heartsLost = 1, bigCoins = 0))
    }

    private fun redPixels(b: Bitmap, w: Int, h: Int): Int {
        val px = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
        return px.count { Color.red(it) > 200 && Color.green(it) < 90 && Color.blue(it) < 90 }
    }

    @Test
    fun mapCardsShowIronBadgesAndTimeStars() {
        val p = progress()
        assertTrue(p.hasIron("1-1") && p.hasTimeStar("1-1") && !p.hasIron("1-2") && !p.hasTimeStar("1-2"))
        for ((w, h) in listOf(1920 to 1080, 1440 to 1080)) {
            val menu = Menu(Content.default, p, Settings(tutorialDone = true))
            menu.press("play")
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            renderer.drawMenu(Canvas(bmp), menu)
            save(bmp, "iron-map-${w}x$h")
            val buttons = menu.buttons(w.toFloat(), h.toFloat())
            assertEquals(listOf("iron:1-1", "iron:1-2"), buttons.map { it.id }.filter { it.startsWith("iron:") })
            // The clock in the top-right corner of a card: bright yellow when earned, faint when not.
            fun clock(id: String): Int {
                val card = buttons.single { it.id == "stage:$id" }
                val u = h / 100f
                return bmp.getPixel((card.right - 2.8f * u - 0.9f * u).toInt(), (card.top + 2.8f * u + 0.9f * u).toInt())
            }
            val earned = clock("1-1")
            val faint = clock("1-2")
            assertTrue("earned clock is yellow: ${Integer.toHexString(earned)}", Color.red(earned) > 200 && Color.green(earned) > 180 && Color.blue(earned) < 150)
            assertTrue("unearned clock is faint: ${Integer.toHexString(faint)}", Color.blue(faint) > Color.blue(earned) || Color.red(faint) < 200)
        }
    }

    @Test
    fun zenHudHasNoHeartsOrScore_ironHudOneHeart() {
        fun frame(g: Game, name: String): Bitmap {
            val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
            renderer.draw(Canvas(bmp), g, demo = false)
            save(bmp, name)
            return bmp
        }
        val endless = Game.endless(4).also { it.step(Input.JUMP); repeat(120) { _ -> it.step(Input.NONE) } }
        val zen = Game.zen(4).also { it.step(Input.JUMP); repeat(120) { _ -> it.step(Input.NONE) } }
        val endlessHearts = redPixels(frame(endless, "endless-hud"), 400, 120)
        val zenHearts = redPixels(frame(zen, "zen-hud"), 400, 120)
        assertTrue("Endless shows hearts ($endlessHearts red pixels)", endlessHearts > 300)
        assertTrue("Zen shows none ($zenHearts red pixels)", zenHearts < endlessHearts / 4)

        val iron = Game.stage("0-1", iron = true).also { it.step(Input.JUMP); repeat(60) { _ -> it.step(Input.NONE) } }
        val plain = Game.stage("0-1").also { it.step(Input.JUMP); repeat(60) { _ -> it.step(Input.NONE) } }
        val ironHearts = redPixels(frame(iron, "iron-hud"), 400, 120)
        val plainHearts = redPixels(frame(plain, "stage-hud"), 400, 120)
        assertTrue("Iron: one heart, not three ($ironHearts vs $plainHearts)", ironHearts in 1 until plainHearts / 2)

        // Iron's run-over screen.
        var t = 0
        while (iron.phase != Phase.GAME_OVER && t++ < 60 * 120) iron.step(Input.NONE)
        assertEquals(Phase.GAME_OVER, iron.phase)
        repeat(40) { iron.step(Input.NONE) }
        frame(iron, "iron-over")
    }

    @Test
    fun ironClearResults() {
        val p = progress()
        val menu = Menu(Content.default, p, Settings(tutorialDone = true))
        menu.press("play")
        menu.press("iron:1-2")
        menu.finished(clear("1-2", iron = true, ticks = TargetTimes.ticksFor("1-2", powerUps = false) - 120))
        assertTrue(p.hasIron("1-2") && p.hasTimeStar("1-2"))
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.drawMenu(Canvas(bmp), menu)
        save(bmp, "iron-results")
    }
}
