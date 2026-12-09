package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.art.TileArt
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Motion
import com.jaypetez.byrdman.core.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * World 9 drawn for real (batch 38): the black sky of space with the Earth in it, the lunar dust
 * and its crystals, fuel cans and the jet burst, meteors with their growing shadows, rovers, and the
 * giant UFO with its tells, its tractor beam, its probes and its ray. Frames are saved as PNGs
 * (app files dir, `frames/moon-*.png`).
 */
@RunWith(AndroidJUnit4::class)
class MoonRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }

    private fun draw(g: Game): Bitmap {
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, demo = false)
        return bmp
    }

    private fun save(bmp: Bitmap, name: String) =
        File(outDir, "moon-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun playTo(g: Game, limit: Int = 60 * 200, cond: (Game) -> Boolean) {
        val bot = Autopilot()
        var n = 0
        while (!cond(g)) {
            check(n++ < limit && g.phase != Phase.FINISHED) { "never got there in ${g.stageId} (tick ${g.tick})" }
            g.step(bot.decide(g))
            renderer.onTick(g)
        }
    }

    @Test
    fun theMoonIsDrawnUnderTheBlackSkyOfSpace() {
        val g = Game.stage("9-1")
        playTo(g) { it.tick > 200 }
        renderer.reset()
        val frame = draw(g)
        save(frame, "9-1-sky")
        assertEquals(TileArt.MOON, renderer.theme)
        assertTrue("space", renderer.spaceDrawn)
        // The top of the sky is near black at dawn, not dawn's pale blue.
        val top = frame.getPixel(200, 20)
        assertTrue("dark sky: ${Integer.toHexString(top)}", Color.red(top) < 60 && Color.green(top) < 60 && Color.blue(top) < 80)
        // An Earth stage keeps its own sky.
        draw(Game.stage("1-1"))
        assertTrue(!renderer.spaceDrawn)
    }

    @Test
    fun meteorsFallWithAGrowingShadowAndRoversDriveOnTheDust() {
        val g = Game.stage("9-1")
        val drawn = HashSet<String>()
        var shadow = false
        var impact = false
        playTo(g) {
            draw(it)
            drawn += renderer.moon.drawn
            shadow = shadow || renderer.moon.shadowDrawn
            impact = impact || renderer.moon.impactDrawn
            shadow && impact && setOf("meteor", "rover1", "fuel", "crystal").all { n -> n in drawn }
        }
        save(draw(g), "9-1-meteor")
    }

    @Test
    fun aFuelCanFiresAJetUnderTheBird() {
        val g = Game.stage("9-1")
        playTo(g) { it.jetTicks > 0 }
        draw(g)
        assertTrue("the jet", renderer.moon.jetDrawn)
        save(draw(g), "9-1-jet")
    }

    @Test
    fun theUfoGlowsBeforeEachAttackAndBeamsItsTractorBeam() {
        val g = Game.stage("9-5")
        playTo(g, limit = 60 * 200) { it.boss != null && it.enemyShots.any { s -> s.beam && Motion.beamPhase(s) == Motion.Beam.TELL } }
        draw(g)
        assertTrue("the beam's ring", renderer.moon.ringDrawn)
        save(draw(g), "9-5-ring")
        playTo(g, limit = 60 * 30) { it.enemyShots.any { s -> s.beam && Motion.beamPhase(s) == Motion.Beam.ON } }
        draw(g)
        assertTrue("the beam", renderer.moon.beamDrawn)
        save(draw(g), "9-5-beam")
        playTo(g, limit = 60 * 30) { it.boss != null && Motion.ufoTell(Motion.UFO, it.tick - it.bossStart, Motion.BossShot.PROBE) }
        draw(g)
        assertTrue("the hatch glows: ${renderer.moon.drawn}", "ufoHatch" in renderer.moon.drawn)
        playTo(g, limit = 60 * 30) { it.boss != null && Motion.ufoTell(Motion.UFO, it.tick - it.bossStart, Motion.BossShot.RAY) }
        draw(g)
        assertTrue("the eye glows: ${renderer.moon.drawn}", "ufoEye" in renderer.moon.drawn)
        save(draw(g), "9-5-eye")
        playTo(g, limit = 60 * 30) { it.enemyShots.any { s -> s.kind == EntityKind.UFO && s.size == Config.RAY_SIZE } && it.enemyShots.any { s -> s.size == Config.PROBE_SIZE && !s.falling } }
        draw(g)
        assertTrue("a probe and a ray: ${renderer.moon.drawn}", "probe" in renderer.moon.drawn && "ray" in renderer.moon.drawn)
        save(draw(g), "9-5-probe-ray")
    }

    @Test
    fun reducedMotionHoldsTheUfoLightsStill() {
        val g = Game.stage("9-5")
        playTo(g, limit = 60 * 200) { it.boss != null }
        renderer.reducedMotion = true
        try {
            val frames = HashSet<String>()
            repeat(60) {
                g.step(Input.NONE)
                draw(g)
                frames += renderer.moon.drawn.filter { it.startsWith("ufo") }
            }
            assertTrue("never the second rest frame: $frames", "ufo2" !in frames)
        } finally {
            renderer.reducedMotion = false
        }
    }
}
