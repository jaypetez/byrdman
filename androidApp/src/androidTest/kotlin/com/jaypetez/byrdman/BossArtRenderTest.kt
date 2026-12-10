package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.art.BossLooks
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Credits
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.ui.EndingRules
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.floor

/**
 * Every boss and every ending panel drawn for real (batch 15, #164 #224 #207 #215 #169 #189), on a
 * tablet-sized frame. Frames are saved as PNGs (app files dir, `frames/boss-*.png` and
 * `frames/ending-*.png`) for the owner to look at.
 */
@RunWith(AndroidJUnit4::class)
class BossArtRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }
    private val w = 2560
    private val h = 1600

    private fun draw(g: Game): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, demo = false)
        return bmp
    }

    private fun save(bmp: Bitmap, name: String) =
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun step(g: Game, bot: Autopilot) {
        check(g.phase != Phase.FINISHED) { "${g.stageId} finished before the shot (tick ${g.tick})" }
        g.step(bot.decide(g))
        renderer.onTick(g)
    }

    /** The boss's box's left edge on screen, in world units from the view's left (the renderer's camera). */
    private fun screenX(g: Game): Float {
        val camX = floor(g.player.x - Config.PLAYER_SCREEN_X)
        return g.bossBox(g.boss!!).x - camX
    }

    @Test
    fun everyBossIsDrawnInItsFight() {
        val stages = listOf("1-5", "2-5", "3-5", "4-5", "5-5", "6-5", "7-5", "8-5", "9-5", "10-5")
        for (id in stages) {
            val g = Game.practice(id, 2)
            val bot = Autopilot()
            var n = 0
            // The fight, two seconds in: the boss hovering ahead of him.
            while (g.boss == null || g.fightTick < 120) {
                check(n++ < 60 * 200) { "$id: never reached its boss" }
                step(g, bot)
            }
            renderer.reset()
            save(draw(g), "boss-$id-fight")
            // #207: its name across the top as it wakes (from the stage list, whatever it is called).
            val name = Content.default.stage(id).name
            assertEquals("$id banner", name.uppercase(), renderer.bossBannerDrawn)
            // #164: the first three are drawn from their own art.
            val own = mapOf("1-5" to EntityKind.CROW, "2-5" to EntityKind.OWL, "3-5" to EntityKind.HAWK)[id]
            assertEquals("$id drawn from BossSprites", own, renderer.bossArtDrawn)
            // Its way back over him after a swoop (#215): the frame where its box is furthest left and high.
            var best = Float.MAX_VALUE
            var shot: Bitmap? = null
            repeat(60 * 6) {
                if (g.phase == Phase.FINISHED || g.boss == null) return@repeat
                step(g, bot)
                val b = g.bossBox(g.boss!!)
                if (b.top > Config.VIEW_ROWS * Config.TILE - 90f && screenX(g) < best) {
                    best = screenX(g)
                    shot?.recycle()
                    shot = draw(g)
                }
            }
            // Every boss that flies passes high over him in those six seconds (the crab stays on the sand).
            if (BossLooks.ALL[stages.indexOf(id)].kind != EntityKind.CRAB) assertNotNull("$id: no frame high over him to check", shot)
            shot?.let { save(it, "boss-$id-high") }
        }
    }

    @Test
    fun theKingFallsApart() {
        val g = Game.practice("10-5", 2)
        val bot = Autopilot()
        var n = 0
        while (GameEvent.BOSS_DEFEATED !in g.events) {
            check(n++ < 60 * 200) { "never beat the King" }
            step(g, bot)
        }
        // #224: a burst, big gears, the little crow sitting among them a moment, then flapping off.
        var age = 0
        for (k in listOf(10, 40, 90)) {
            while (age < k) { g.step(bot.decide(g)); renderer.onTick(g); age++ }
            save(draw(g), "boss-10-5-wreck-$k")
            assertTrue("the wreck at $k", renderer.clock.wreckDrawn)
        }
    }

    @Test
    fun everyEndingPanelIsDrawn() {
        val content = Content.default
        val boss = requireNotNull(Progress.finalStageOf(content.stages))
        fun clear(id: String) = StageResult(id, 1000, 40, 0, 3, 1, 0, 0)
        val menu = Menu(content, Progress())
        menu.finished(clear(boss))
        menu.progress.goals.toasts.clear() // the results' toasts belong to the results screen, not these shots
        menu.press("continue")
        val canvas = Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888))
        val king = BossLooks.ALL.indexOfFirst { it.kind == EntityKind.CROW_KING }
        for (step in EndingRules.PANELS.indices) {
            assertEquals("panel $step on show", step, (menu.screen as Screen.Ending).step)
            // Four seconds into each panel: past its fade, its tap cue showing.
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            repeat(240) {
                menu.tick()
                renderer.onMenuTick()
                renderer.drawMenu(canvas, menu)
            }
            assertTrue("still on panel $step", (menu.screen as? Screen.Ending)?.step == step)
            renderer.drawMenu(c, menu)
            assertTrue("#189: the tap cue on panel $step", renderer.ending.lastCue)
            // #169: the real sprites, not flat shapes: the King's suit, its gears and the little crow
            // first; then the nine bosses before him waving, and the little crow.
            val drawn = renderer.ending.lastPictures()
            when (step) {
                0 -> assertEquals("panel 0's pictures", setOf(king, EndingPainter.SUIT_PIECE, EndingPainter.LITTLE_CROW), drawn)
                3 -> assertEquals("panel 3's pictures", (0 until 9).toSet() + EndingPainter.LITTLE_CROW, drawn)
            }
            save(bmp, "ending-panel-$step")
            menu.press(Menu.ENDING_NEXT)
        }
        assertTrue("then the credits flight", (menu.screen as? Screen.Playing)?.stageId == Credits.STAGE_ID)
    }
}
