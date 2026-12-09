package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.art.DesertSprites
import com.jaypetez.byrdman.art.TileArt
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Level
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageLook
import com.jaypetez.byrdman.core.TimeOfDay
import com.jaypetez.byrdman.core.Weather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * World 4 drawn for real: the desert theme, quicksand (with the bird sinking in it), cacti,
 * scorpions, tumbleweeds, the vulture and its bones, and the sandstorm and heat haze. Frames are
 * saved as PNGs (app files dir, `frames/desert-*.png`) for a person to look at.
 */
@RunWith(AndroidJUnit4::class)
class DesertRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }
    private val scale = 1080f / (Config.VIEW_ROWS * Config.TILE)

    private fun draw(g: Game): Bitmap {
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, demo = false)
        return bmp
    }

    private fun save(bmp: Bitmap, name: String) =
        File(outDir, "desert-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** Plays [g] with the autopilot until [cond] holds (fails after [limit] ticks). */
    private fun playTo(g: Game, limit: Int = 60 * 120, cond: (Game) -> Boolean) {
        val bot = Autopilot()
        var n = 0
        while (!cond(g)) {
            check(n++ < limit && g.phase != Phase.FINISHED) { "never got there in ${g.stageId} (tick ${g.tick})" }
            g.step(bot.decide(g))
            renderer.onTick(g)
        }
    }

    /** Is [e] in the middle of the view (well inside its edges)? */
    private fun inView(g: Game, x: Float) = x > g.player.x + 40f && x < g.player.x + 300f

    /** How many pixels of [frame] are exactly [color]. */
    private fun count(frame: Bitmap, color: Int): Int {
        var n = 0
        for (y in 0 until frame.height step 2) for (x in 0 until frame.width step 2) if (frame.getPixel(x, y) == color) n++
        return n
    }

    private fun warm(c: Int) = Color.red(c) > Color.blue(c) + 40

    @Test
    fun aDesertStageIsSandAndSkyWithItsCritters() {
        val g = Game.stage("4-1")
        playTo(g) { it.boss == null && it.player.onGround && it.tick > 200 }
        val first = draw(g)
        save(first, "4-1-stage")
        assertEquals(TileArt.DESERT, renderer.theme)
        assertEquals(StageLook(TimeOfDay.NOON, Weather.HAZE), renderer.look)
        // The ground under the bird is warm sand, not grass or snow.
        val groundY = (1080 - (g.player.y - 6f) * scale).toInt()
        val groundX = ((Config.PLAYER_SCREEN_X + 6f) * scale).toInt()
        assertTrue("sand under the bird", warm(first.getPixel(groundX, groundY)))

        // A cactus, a scorpion and a rolling tumbleweed, each on screen in its turn, each drawn from its own art.
        // On screen: the view is about 26 columns wide, the bird 5 in.
        playTo(g) { gg -> (4 until 16).any { c -> gg.tileAt(Level.col(gg.player.x) + c, 2) == com.jaypetez.byrdman.core.Tile.CACTUS } }
        assertTrue("a cactus is drawn: ${renderer.desertDrawn}", "cactusTop" in draw(g).let { renderer.desertDrawn })
        playTo(g) { gg -> gg.level.entities.any { it.kind == EntityKind.SCORPION && !gg.isDefeated(it) && inView(gg, it.x) } }
        val scorpion = draw(g)
        save(scorpion, "4-1-scorpion")
        assertTrue("a scorpion is drawn: ${renderer.desertDrawn}", renderer.desertDrawn.any { it.startsWith("scorpion") })
        // In its own colour, in the darker daytime coat ground critters wear (issue #99): each channel
        // times the coat in force for this band / 255. Issue #206: the coat is as bright as 3:1 off the
        // band allows, so 4-1's sunny sand gets a brighter coat than the old fixed 45.
        val mul = renderer.coatMul
        assertTrue("4-1's coat is brighter than the old 45 (#206): $mul", mul > 45)
        val s = DesertSprites.PALETTE.getValue('S')
        val coat = Color.rgb(Color.red(s) * mul / 255, Color.green(s) * mul / 255, Color.blue(s) * mul / 255)
        var coated = 0
        for (y in 0 until scorpion.height step 2) for (x in 0 until scorpion.width step 2) {
            val p = scorpion.getPixel(x, y)
            if (kotlin.math.abs(Color.red(p) - Color.red(coat)) <= 2 && kotlin.math.abs(Color.green(p) - Color.green(coat)) <= 2 && kotlin.math.abs(Color.blue(p) - Color.blue(coat)) <= 2) coated++
        }
        assertTrue("in its own colour, darkened ($coated px)", coated > 20)
        playTo(g) { gg -> gg.level.entities.any { it.kind == EntityKind.TUMBLEWEED && gg.rollStart(it) != null && !gg.tumbleGone(it) && inView(gg, gg.tumbleBox(it).x) } }
        val tumble = draw(g)
        save(tumble, "4-1-tumbleweed")
        assertTrue("a tumbleweed is drawn: ${renderer.desertDrawn}", "tumbleweed" in renderer.desertDrawn)
    }

    @Test
    fun theBirdSinksIntoQuicksand() {
        // Wading a long bed with no input: the deeper he sinks, the less of him shows above the sand.
        val g = Game.custom(Level.fromRows(".".repeat(200), "####" + "s".repeat(150) + "#".repeat(46), "#".repeat(200)))
        g.step(Input.JUMP)
        g.step(Input.NONE)
        fun birdPixels(): Int {
            val with = draw(g)
            renderer.drawPlayer = false
            val without = draw(g)
            renderer.drawPlayer = true
            var n = 0
            for (y in 0 until 1080 step 2) for (x in 0 until 1920 step 2) if (with.getPixel(x, y) != without.getPixel(x, y)) n++
            return n
        }
        var n = 0
        while (g.player.sink < 5 && n++ < 200) g.step(Input.NONE)
        val shallow = birdPixels()
        while (g.player.sink < Config.QUICKSAND_SINK_TICKS - 5 && n++ < 400) g.step(Input.NONE)
        assertEquals(Phase.RUNNING, g.phase)
        val deep = birdPixels()
        val frame = draw(g)
        save(frame, "quicksand")
        assertTrue("quicksand is drawn: ${renderer.desertDrawn}", "quicksand" in renderer.desertDrawn)
        assertTrue("sunk in: $deep of $shallow pixels show", deep < shallow * 0.8f && deep > shallow * 0.2f)
    }

    /** The bottom row of the bird's own pixels in a frame (comparing with a frame drawn without him), or -1. */
    private fun birdBottom(g: Game): Int {
        val with = draw(g)
        renderer.drawPlayer = false
        val without = draw(g)
        renderer.drawPlayer = true
        var maxY = -1
        for (y in 0 until 1080) for (x in 300 until 480) if (with.getPixel(x, y) != without.getPixel(x, y)) maxY = maxOf(maxY, y)
        return maxY
    }

    @Test
    fun offTheSandHeIsDrawnWhereHeIs_onRockAndInTheAir() {
        // A short bed (crossed with no input, sinking about 60 ticks deep), then rock: he climbs out
        // 3 a tick, so for a while he stands on rock with sink still above 0.
        val g = Game.custom(Level.fromRows(".".repeat(200), "####" + "s".repeat(6) + "#".repeat(190), "#".repeat(200)))
        g.step(Input.JUMP)
        g.step(Input.NONE)
        var n = 0
        while (n++ < 400 && !(g.player.onGround && g.player.sink > 20 && g.tileAt(Level.col(g.player.x + 0.01f), 1) == com.jaypetez.byrdman.core.Tile.SOLID &&
                g.tileAt(Level.col(g.player.x + Config.PLAYER_W - 0.01f), 1) == com.jaypetez.byrdman.core.Tile.SOLID)) g.step(Input.NONE)
        assertTrue("on rock, still sunk ${g.player.sink}", g.player.sink > 20)
        val feet = 1080 - g.player.y * scale
        save(draw(g), "rock-after-sand")
        assertEquals("on rock his feet are on the ground line", feet, birdBottom(g) + 1f, 2f)
        // And in the air just after leaving the sand.
        val h = Game.custom(Level.fromRows(".".repeat(200), "####" + "s".repeat(40) + "#".repeat(156), "#".repeat(200)))
        h.step(Input.JUMP)
        h.step(Input.NONE)
        while (h.player.sink < 40) h.step(Input.NONE)
        h.step(Input.JUMP)
        repeat(6) { h.step(Input.JUMP) }
        assertTrue("in the air, still sunk ${h.player.sink}", !h.player.onGround && h.player.sink > 0)
        assertEquals("in the air he is drawn at his height", 1080 - h.player.y * scale, birdBottom(h) + 1f, 2f)
    }

    @Test
    fun theDesertAllocatesNothingPerFrame() {
        // The same frame with quicksand and cacti, and with plain ground: drawing the desert's
        // pictures must cost no more per frame than drawing plain tiles.
        val sand = Game.custom(Level.fromRows(".".repeat(60), ".......|...|..|.....|" + ".".repeat(39), ".......|..........|.." + ".".repeat(39), "####" + "s".repeat(30) + "#".repeat(26), "#".repeat(60)))
        val plain = Game.custom(Level.fromRows(".".repeat(60), ".".repeat(60), ".".repeat(60), "#".repeat(60), "#".repeat(60)))
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // Counted on this (the drawing) thread only, so other threads can't add to it (issue #65).
        fun perFrame(g: Game): Long = Allocations.perFrame { renderer.draw(canvas, g, demo = false) }
        renderer.draw(canvas, sand, demo = false)
        assertTrue("the desert pictures are drawn: ${renderer.desertDrawn}", renderer.desertDrawn.containsAll(listOf("quicksand", "cactusTop", "cactusTrunk")))
        val a = perFrame(sand)
        val b = perFrame(plain)
        assertTrue("the desert allocates ${a - b} more bytes a frame ($a vs $b)", kotlin.math.abs(a - b) < 16)
    }

    @Test
    fun theVultureAndItsBones() {
        val g = Game.stage("4-5")
        playTo(g, limit = 60 * 200) { it.boss != null && GameEvent.SHOT in it.events && it.enemyShots.any { s -> s.kind == EntityKind.VULTURE && s.vx == 0f && !s.falling && inView(it, s.x) } }
        val frame = draw(g)
        save(frame, "4-5-vulture")
        assertEquals(EntityKind.VULTURE, g.boss!!.kind)
        assertTrue("the vulture is drawn: ${renderer.desertDrawn}", renderer.desertDrawn.any { it.startsWith("vulture") })
        assertTrue("a bone lies on the ground: ${renderer.desertDrawn}", "bone" in renderer.desertDrawn)
        // Its bald pink head and pale ruff show.
        assertTrue("its head", count(frame, DesertSprites.PALETTE.getValue('P')) > 20)
        assertTrue("its ruff", count(frame, DesertSprites.PALETTE.getValue('R')) > 20)
    }

    @Test
    fun aSandstormBlowsOverTheScenery_andHoldsStillWithReducedMotion() {
        val g = Game.stage("4-3")
        playTo(g) { it.tick > 300 }
        renderer.showWeather = false
        val clear = draw(g)
        renderer.showWeather = true
        val storm = draw(g)
        save(storm, "4-3-sandstorm")
        assertEquals(Weather.SANDSTORM, renderer.look.weather)
        // The wash and the dust change the scenery, but the open sky at the very top keeps its colour.
        var changedLow = 0
        var changedTop = 0
        for (x in 0 until 1920 step 8) {
            if (clear.getPixel(x, 2) != storm.getPixel(x, 2)) changedTop++
            if (clear.getPixel(x, 700) != storm.getPixel(x, 700)) changedLow++
        }
        assertTrue("the storm hazes the scenery ($changedLow)", changedLow > 100)
        assertTrue("the sky above stays clear ($changedTop)", changedTop < 40)
        // Reduced motion: the dust stands still from tick to tick.
        renderer.reducedMotion = true
        try {
            val a = draw(g)
            g.step(Input.NONE)
            val b = draw(g)
            var moved = 0
            for (x in 0 until 1920 step 4) if (a.getPixel(x, 120) != b.getPixel(x, 120)) moved++
            assertTrue("the dust holds still ($moved)", moved < 5)
        } finally {
            renderer.reducedMotion = false
        }
    }
}
