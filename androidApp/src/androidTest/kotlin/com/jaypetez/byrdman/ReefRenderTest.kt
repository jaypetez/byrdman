package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.art.ReefSprites
import com.jaypetez.byrdman.art.TileArt
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Motion
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.TimeOfDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * World 8 drawn for real (batch 37): the water of a swim section with its surface, edges and light
 * rays, the reef's critters, coral and urchins, the giant crab with its claw tell and its shots,
 * and reduced motion holding everything still. Frames are saved as PNGs (app files dir,
 * `frames/reef-*.png`).
 */
@RunWith(AndroidJUnit4::class)
class ReefRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }

    private fun draw(g: Game): Bitmap {
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, demo = false)
        return bmp
    }

    private fun save(bmp: Bitmap, name: String) =
        File(outDir, "reef-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun playTo(g: Game, limit: Int = 60 * 150, cond: (Game) -> Boolean) {
        val bot = Autopilot()
        var n = 0
        while (!cond(g)) {
            check(n++ < limit && g.phase != Phase.FINISHED) { "never got there in ${g.stageId} (tick ${g.tick})" }
            g.step(bot.decide(g))
            renderer.onTick(g)
        }
    }

    @Test
    fun aSwimIsDrawnInBlueWaterWithItsSurfaceEdgesAndLightRays() {
        val g = Game.stage("8-1")
        playTo(g) { it.swimming && it.player.x > it.level.sections.first().from + 6 * Config.TILE }
        renderer.reset()
        val frame = draw(g)
        save(frame, "8-1-swim")
        assertEquals(TileArt.REEF, renderer.theme)
        assertTrue("water", renderer.reef.waterDrawn)
        assertTrue("light rays", renderer.reef.raysDrawn)
        assertEquals(ReefSprites.water(TimeOfDay.DAWN), renderer.reef.waterColor)
        // The water is blue: in the middle of the screen, under the surface, blue beats red.
        val c = frame.getPixel(960, 540)
        assertTrue("blue water at the middle: ${Integer.toHexString(c)}", Color.blue(c) > Color.red(c))
    }

    @Test
    fun theWaterShowsItsEdgeWhereItStarts() {
        val g = Game.stage("8-1")
        playTo(g) { it.player.x > it.level.sections.first().from - 10 * Config.TILE }
        renderer.reset()
        save(draw(g), "8-1-edge")
        assertTrue("the edge cue", renderer.reef.edgeDrawn)
    }

    @Test
    fun theReefCrittersAndCoralAreItsOwnArt() {
        val g = Game.stage("8-1")
        val drawn = HashSet<String>()
        var current = false
        playTo(g) {
            draw(it)
            drawn += renderer.reef.drawn
            current = current || renderer.reef.currentDrawn
            setOf("jelly1", "pufferCalm", "airBubble", "coralHead").all { n -> n in drawn } && current
        }
        save(draw(g), "8-1-critters")
    }

    @Test
    fun theCrabRaisesItsClawBeforeEachSnap() {
        val g = Game.stage("8-5")
        playTo(g, limit = 60 * 200) { it.boss != null && Motion.clawRaised(Motion.CRAB, it.tick - it.bossStart, Motion.BossShot.CLAW_HIGH) }
        draw(g)
        assertTrue("high claw: ${renderer.reef.drawn}", "crabHigh" in renderer.reef.drawn)
        save(draw(g), "8-5-claw-high")
        playTo(g, limit = 60 * 30) { it.boss != null && Motion.clawRaised(Motion.CRAB, it.tick - it.bossStart, Motion.BossShot.CLAW_LOW) && !Motion.clawRaised(Motion.CRAB, it.tick - it.bossStart, Motion.BossShot.CLAW_HIGH) }
        draw(g)
        assertTrue("low claw: ${renderer.reef.drawn}", "crabLow" in renderer.reef.drawn)
        playTo(g, limit = 60 * 30) { it.enemyShots.any { s -> s.kind == EntityKind.CRAB && !s.falling && s.vx == 0f } }
        draw(g)
        assertTrue("coral lying: ${renderer.reef.drawn}", "coralChunk" in renderer.reef.drawn)
        save(draw(g), "8-5-coral")
    }

    @Test
    fun reducedMotionHoldsTheWaterStill() {
        val g = Game.stage("8-1")
        playTo(g) { it.swimming }
        renderer.reducedMotion = true
        try {
            draw(g)
            assertEquals(0f, renderer.reef.surfaceRoll)
            val a = draw(g)
            g.step(com.jaypetez.byrdman.core.Input.NONE)
            draw(g)
            assertEquals(0f, renderer.reef.surfaceRoll)
            assertTrue(a.width > 0)
        } finally {
            renderer.reducedMotion = false
        }
    }
}
