package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.ui.GoalsLayout
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.core.StageResult
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Frames of the Goals screen (every tab), the title with the wallet and the results screen with
 * coins and completions, saved as PNGs (app files dir, `frames/`) for a person to look at, on a
 * 16:9 and a 4:3 screen.
 */
@RunWith(AndroidJUnit4::class)
class GoalsRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }

    private fun colours(b: Bitmap): Int {
        val seen = HashSet<Int>()
        for (y in 0 until b.height step 6) for (x in 0 until b.width step 6) seen += b.getPixel(x, y)
        return seen.size
    }

    private fun shot(menu: Menu, name: String, w: Int = 1920, h: Int = 1080): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        renderer.drawMenu(Canvas(bmp), menu)
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    /** Progress with some of everything: coins, a finished mission, badges, stats. */
    private fun played(): Pair<Progress, StageResult> {
        val p = Progress(mapOf("0-1" to 3, "0-2" to 3, "0-3" to 3, "1-1" to 2))
        val g = Game.stage("0-1")
        val bot = com.jaypetez.byrdman.core.Autopilot()
        while (g.phase != com.jaypetez.byrdman.core.Phase.FINISHED) {
            g.step(bot.decide(g))
            p.goals.record(g.events, g, p)
        }
        repeat(30) { p.goals.record(listOf(GameEvent.COIN, GameEvent.JUMP), g, p) }
        return p to g.result!!
    }

    @Test
    fun goalsEveryTabTitleAndResults() {
        val (p, result) = played()
        for ((w, h, tag) in listOf(Triple(1920, 1080, ""), Triple(1440, 1080, "-4x3"))) {
            val menu = Menu(Content.default, p)
            assertTrue("title drawn", colours(shot(menu, "title-wallet$tag", w, h)) > 10)
            menu.press("goals")
            for (t in GoalsLayout.TABS) {
                menu.press("goals:$t")
                assertTrue("goals $t drawn", colours(shot(menu, "goals-$t$tag", w, h)) > 10)
            }
            // The results screen lists the coins banked and what was completed in the run.
            menu.finished(result)
            assertTrue("results drawn", colours(shot(menu, "results-goals$tag", w, h)) > 10)
        }
    }

    /**
     * Launch batch 07: every achievements page (#133) with some badges earned and the LOCKED
     * tags of a free player, the title of a fresh save (locks, no "(locked)", the REMIX door,
     * #230/#220) and after World 1, and THE END results (#172), on a phone, a 4:3 and a tablet.
     */
    @Test
    fun achievementPagesTitleLocksAndTheEnd() {
        val (p, _) = played()
        val content = Content.default
        val world1 = Progress(content.stages.filter { Progress.worldOf(it.id) <= 1 }.associate { it.id to 1 })
        val boss = requireNotNull(Progress.finalStageOf(content.stages))
        fun clear(id: String) = StageResult(id, 1000, 40, 0, 3, 1, 0, 0)
        for ((w, h, tag) in listOf(Triple(1920, 1080, ""), Triple(1440, 1080, "-4x3"), Triple(2560, 1600, "-tablet"))) {
            // A free player: the badges of Worlds 3 to 10 wear the LOCKED tag (FULL FLIGHT before #32).
            fun free(pr: Progress) = Menu(content, pr).also { it.setFullFlight(false, com.jaypetez.byrdman.billing.Entitlement.NONE) }
            val menu = free(p)
            menu.press("goals")
            menu.press("goals:achievements")
            for (page in GoalsLayout.ACHIEVEMENT_PAGES.indices) {
                assertTrue("page $page drawn", colours(shot(menu, "l07-achievements-p${page + 1}$tag", w, h)) > 10)
                menu.press(GoalsLayout.NEXT)
            }
            assertTrue(colours(shot(free(Progress()), "l07-title-fresh$tag", w, h)) > 10)
            val tapped = free(Progress())
            val endless = tapped.buttons(w.toFloat(), h.toFloat()).single { it.id == "endless" }
            tapped.tap((endless.left + endless.right) / 2, (endless.top + endless.bottom) / 2, w.toFloat(), h.toFloat())
            assertTrue(colours(shot(tapped, "l07-title-endless-hint$tag", w, h)) > 10)
            assertTrue(colours(shot(free(world1), "l07-title-world1$tag", w, h)) > 10)
            val end = Menu(content, Progress().also { it.record(clear(boss)) })
            end.finished(clear(com.jaypetez.byrdman.core.Credits.STAGE_ID))
            assertTrue(colours(shot(end, "l07-the-end$tag", w, h)) > 10)
        }
    }

    /**
     * Launch batch 13 (#156): the missions tab with the day's SWAP buttons, then with the reroll
     * used (no buttons, the cards where they were), on a phone, a 4:3 and two tablets. Each SWAP
     * button is drawn (its label is lighter than the card behind it).
     */
    @Test
    fun missionsTabWithTheDailySwap() {
        for ((w, h, tag) in listOf(Triple(2400, 1080, "phone"), Triple(1440, 1080, "4x3"), Triple(2560, 1600, "tablet"), Triple(1280, 800, "tablet-small"))) {
            val (p, _) = played()
            val menu = Menu(Content.default, p) { kotlinx.datetime.LocalDate(2027, 3, 1) }
            menu.press("goals")
            val bmp = shot(menu, "l13-missions-swap-$tag", w, h)
            val swaps = menu.buttons(w.toFloat(), h.toFloat()).filter { it.id.startsWith(GoalsLayout.REROLL) }
            assertTrue("three SWAP buttons at $tag", swaps.size == 3)
            for (b in swaps) {
                val seen = HashSet<Int>()
                for (y in b.top.toInt() until b.bottom.toInt() step 2) for (x in b.left.toInt() until b.right.toInt() step 2) seen += bmp.getPixel(x, y)
                assertTrue("${b.id} drawn at $tag: ${seen.size} colours", seen.size > 4)
            }
            menu.press("${GoalsLayout.REROLL}1")
            assertTrue("used", menu.buttons(w.toFloat(), h.toFloat()).none { it.id.startsWith(GoalsLayout.REROLL) })
            assertTrue(colours(shot(menu, "l13-missions-swapped-$tag", w, h)) > 10)
        }
    }
}
