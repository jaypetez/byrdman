package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.ui.DailyLayout
import com.jaypetez.byrdman.ui.DailyRecord
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlinx.datetime.LocalDate

/**
 * Frames of the daily challenge, saved as PNGs (app files dir, `frames/`) for a person to look
 * at: the title's daily card (locked, reward waiting, reward claimed), the daily's results (first
 * finish with the reward, and a replay), at 16:9 and 4:3, and the daily in play.
 */
@RunWith(AndroidJUnit4::class)
class DailyRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }
    private val date = LocalDate(2026, 11, 26)

    private fun colours(b: Bitmap, left: Int = 0, top: Int = 0, right: Int = b.width, bottom: Int = b.height): Int {
        val seen = HashSet<Int>()
        for (y in top until bottom step 3) for (x in left until right step 3) seen += b.getPixel(x, y)
        return seen.size
    }

    private fun save(bmp: Bitmap, name: String) =
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun shot(menu: Menu, name: String, w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        renderer.drawMenu(Canvas(bmp), menu)
        save(bmp, name)
        return bmp
    }

    /** The card has text on it (many colours inside its box). */
    private fun assertCard(bmp: Bitmap, h: Int, what: String) {
        val c = DailyLayout.card(h.toFloat())
        assertTrue(what, colours(bmp, c.left.toInt(), c.top.toInt(), c.right.toInt(), c.bottom.toInt()) > 4)
    }

    @Test
    fun dailyCardAndResults() {
        val result = Game.daily(DailyRecord.seedFor(date)).also { g ->
            val bot = Autopilot()
            while (g.phase != Phase.FINISHED) g.step(bot.decide(g))
        }.result!!
        for ((w, h, tag) in listOf(Triple(1920, 1080, ""), Triple(1440, 1080, "-4x3"))) {
            val locked = Menu(Content.default, Progress.decode("v=3;wallet=40"), Settings(tutorialDone = false)) { date }
            assertCard(shot(locked, "daily-card-locked$tag", w, h), h, "locked card")

            val p = Progress.decode("v=4;0-1=3;wallet=120")
            // Played yesterday and the day before: a streak of 2, today's reward (70) waiting.
            p.daily.record(date.toEpochDays() - 2, result.copy(score = 900))
            p.daily.record(date.toEpochDays() - 1, result.copy(score = 1100))
            val menu = Menu(Content.default, p, Settings(tutorialDone = true)) { date }
            assertCard(shot(menu, "daily-card$tag", w, h), h, "card")
            assertEquals(70, p.daily.rewardOn(date.toEpochDays()))

            menu.press("daily")
            menu.finished(result)
            val first = (menu.screen as Screen.Results).daily!!
            assertEquals(70, first.reward)
            assertTrue("results", colours(shot(menu, "daily-results$tag", w, h)) > 10)

            menu.press("again")
            menu.finished(result.copy(score = result.score / 2))
            assertEquals(0, (menu.screen as Screen.Results).daily!!.reward)
            assertTrue("results replay", colours(shot(menu, "daily-results-replay$tag", w, h)) > 10)

            menu.press("continue")
            assertCard(shot(menu, "daily-card-claimed$tag", w, h), h, "claimed card")
        }
    }

    @Test
    fun dailyInPlay() {
        val g = Game.daily(DailyRecord.seedFor(date))
        g.best = 1840
        val bot = Autopilot()
        repeat(900) { g.step(bot.decide(g)) }
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, false)
        save(bmp, "daily-play")
        assertTrue(colours(bmp) > 20)
    }
}
