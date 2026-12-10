package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.art.BackdropArt
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Level
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.Tile
import com.jaypetez.byrdman.ui.HudLayout
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Launch batch 16 drawn for real: stars (#202), rocks and icicles (#229), a draining flood (#231),
 * the ground past the finish (#219), 4-3's pits (#221) and the HUD's hearts at tablet heights (#191).
 * Frames are saved as PNGs (app files dir, `frames/world-art-*.png`).
 */
@RunWith(AndroidJUnit4::class)
class WorldArtRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }

    private fun draw(g: Game, name: String, w: Int = 2400, h: Int = 1080): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, demo = false)
        File(outDir, "world-art-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    private fun playTo(g: Game, limit: Int = 60 * 200, cond: (Game) -> Boolean) {
        val bot = Autopilot()
        var n = 0
        while (!cond(g)) {
            check(n++ < limit && g.phase != Phase.FINISHED) { "never got there in ${g.stageId} (tick ${g.tick})" }
            g.step(bot.decide(g))
            renderer.onTick(g)
        }
    }

    private fun lum(c: Int) = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000f

    @Test
    fun theStarsAreGoldStarsNotTheBigCoinGem() {
        val g = Game.stage("1-1")
        playTo(g) { it.phase == Phase.FINISHED }
        val banner = draw(g, "banner")
        assertEquals("three stars on STAGE CLEAR!", 3, renderer.starsCounted)
        val r = g.result!!
        for (i in 0 until 3) {
            val c = banner.getPixel(renderer.starBoxes[3 * i].toInt(), renderer.starBoxes[3 * i + 1].toInt())
            val lit = com.jaypetez.byrdman.art.StarArt.earned(i, r)
            // Lit: gold (the gem was blue); unlit: a dark slot.
            if (lit) assertTrue("star $i gold: ${Integer.toHexString(c)}", Color.red(c) > 200 && Color.green(c) > 140 && Color.blue(c) < 110)
            else assertTrue("star $i an empty slot: ${Integer.toHexString(c)}", lum(c) < 110 && Color.blue(c) < 140)
        }
        // The results: the three stars again, captioned.
        val menu = Menu(Content.default, Progress())
        menu.finished(r)
        val results = Bitmap.createBitmap(2400, 1080, Bitmap.Config.ARGB_8888)
        renderer.fits.clear()
        renderer.recordFits = true
        try {
            renderer.drawMenu(Canvas(results), menu)
        } finally {
            renderer.recordFits = false
        }
        // Each caption is drawn whole at the text floor (#146) or bigger, within its 18 units: on one
        // line, or wrapped onto two ("No hits / or falls"), never cut short.
        val drawn = renderer.fits.toList()
        for (caption in com.jaypetez.byrdman.ui.Words.STAR_CAPTIONS) {
            // The caption itself, or two drawn lines in a row that join back into it (a cut half never does).
            val at = drawn.indices.firstOrNull { i ->
                drawn[i].text == caption || (i + 1 < drawn.size && drawn[i].text + " " + drawn[i + 1].text == caption)
            }
            assertTrue("caption '$caption' drawn whole: ${drawn.map { it.text }}", at != null)
            val lines = if (drawn[at!!].text == caption) listOf(drawn[at]) else listOf(drawn[at], drawn[at + 1])
            for (l in lines) {
                assertTrue("'${l.text}' at ${l.units}u", l.units >= com.jaypetez.byrdman.ui.TextFit.MIN_UNITS - 0.01f)
                assertTrue("'${l.text}' fits: ${l.width} in ${l.room}", l.width <= l.room * 1.005f + 1f)
            }
        }
        File(outDir, "world-art-results.png").outputStream().use { results.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals(3, renderer.starsCounted)
        val first = results.getPixel(renderer.starBoxes[0].toInt(), renderer.starBoxes[1].toInt())
        assertTrue("the first star (finished) is gold: ${Integer.toHexString(first)}", Color.red(first) > 200 && Color.blue(first) < 110)
    }

    @Test
    fun rocksAreBouldersAndIciclesOfTheirOwn() {
        val g = Game.stage("3-2")
        playTo(g) { gg -> gg.level.entities.any { it.kind == EntityKind.ROCK && gg.rock(it)?.landed == true && it.x > gg.player.x - 40f && it.x < gg.player.x + 300f } }
        draw(g, "3-2-icicle-landed")
        assertTrue("an icicle, landed: ${renderer.rocksDrawn}", "icicleLanded" in renderer.rocksDrawn)
        val d = Game.stage("2-4")
        playTo(d) { gg -> gg.level.entities.any { it.kind == EntityKind.ROCK && gg.rock(it)?.let { r -> !r.landed && !r.gone } == true && it.x > gg.player.x && it.x < gg.player.x + 400f } }
        draw(d, "2-4-rock-falling")
        assertTrue("a boulder: ${renderer.rocksDrawn}", "rock" in renderer.rocksDrawn)
    }

    @Test
    fun aFloodDrainsWhenItsSectionEnds() {
        val g = Game.stage("2-3")
        playTo(g, limit = 60 * 300) { it.floodTick >= 0 }
        playTo(g, limit = 60 * 300) { it.floodTick < 0 }
        repeat(4) { g.step(Autopilot().decide(g)); renderer.onTick(g) }
        draw(g, "2-3-flood-draining")
        assertTrue("still draining four ticks on", renderer.gimmicks.drainDrawn)
        repeat(com.jaypetez.byrdman.art.FloodLook.DRAIN_TICKS) { g.step(Autopilot().decide(g)); renderer.onTick(g) }
        draw(g, "2-3-flood-gone")
        assertTrue("gone after the drain", !renderer.gimmicks.floodDrawn)
    }

    @Test
    fun theGroundCarriesOnPastTheFinishDoor() {
        val g = Game.stage("1-5")
        val flag = g.level.entities.filter { it.kind == EntityKind.FINISH }.maxOf { it.x }
        playTo(g) { it.player.x > flag - 6 * Config.TILE }
        val frame = draw(g, "1-5-end")
        // The bottom right corner (past the level's last column on a wide phone) is ground, like the ground under the bird.
        val scale = 1080f / (Config.VIEW_ROWS * Config.TILE)
        val pastEnd = (g.level.widthTiles * Config.TILE - g.player.x + Config.PLAYER_SCREEN_X) * scale
        assertTrue("the level's end is on screen (${pastEnd.toInt()})", pastEnd < 2390f)
        val y = (1080 - Config.TILE * scale).toInt()
        val under = frame.getPixel((Config.PLAYER_SCREEN_X * scale).toInt(), y)
        val corner = frame.getPixel(2395, y)
        val pit = BackdropArt.pit(BackdropArt.of(Content.default.stage("1-5").backdrop), renderer.look.time)
        assertTrue("ground past the end: ${Integer.toHexString(corner)} (pit ${Integer.toHexString(pit)}, ground ${Integer.toHexString(under)})", BackdropArt.contrast(corner, pit) > 1.5f)
    }

    @Test
    fun theSandstormCanyonsPitsReadAsDrops() {
        val g = Game.stage("4-3")
        val scale = 1080f / (Config.VIEW_ROWS * Config.TILE)
        playTo(g) { gg ->
            val col = Level.col(gg.player.x)
            (6 until 20).any { gg.tileAt(col + it, 0) == Tile.EMPTY && gg.tileAt(col + it, 1) == Tile.EMPTY && gg.tileAt(col + it + 1, 0) == Tile.EMPTY } && gg.player.onGround
        }
        renderer.reset()
        val frame = draw(g, "4-3-pit")
        val col = Level.col(g.player.x) + (6 until 20).first { g.tileAt(Level.col(g.player.x) + it, 0) == Tile.EMPTY && g.tileAt(Level.col(g.player.x) + it + 1, 0) == Tile.EMPTY }
        val px = ((col * Config.TILE + Config.TILE - g.player.x + Config.PLAYER_SCREEN_X) * scale).toInt()
        val py = (1080 - Config.TILE * scale).toInt()
        val pit = frame.getPixel(px, py)
        val ground = frame.getPixel((Config.PLAYER_SCREEN_X * scale + 4).toInt(), py)
        val c = BackdropArt.contrast(pit, ground)
        assertTrue("4-3 pit ${Integer.toHexString(pit)} vs ground ${Integer.toHexString(ground)}: $c", c >= 3f)
    }

    /**
     * Issue #258 (a sibling of #191): the menus' far strip, drawn on the GPU at tablet heights as it
     * drifts. Each cell is 48 world units wide at a scale that isn't a whole number, so its edges
     * fall between pixels, and as the strip drifts every sub-pixel offset comes round: drawn from
     * the sheet, an edge column could sample the next cell (in the meadow, cell 11's neighbour is
     * cell 12's orange). The column each side of every cell edge must match its own edge texel, 2-3
     * pixels in (a texel is about 12 pixels wide at 1600 high, 6 at 800).
     *
     * The fix makes the line impossible by construction (each cell is its own bitmap). With the fix
     * reverted, the byrdman_render_tab emulator's GPU didn't show the line in these 24 frames either
     * (checked 2026-12-03, launch batch 19): this guards the GPUs whose sampling does slip, as #191's did.
     * [theMenuStripAndTheSawsDrawFromTheirOwnCells] checks the draw itself, and goes red on any device.
     */
    @Test
    fun noStrayLinesInTheMenuStripAtTabletHeights() {
        DeviceCapabilities.assumeGpuScreenshots()
        for ((w, h) in listOf(2560 to 1600, 1280 to 800)) {
            val r = GameRenderer(context.assets) // its own drift, from 0
            val menu = Menu(Content.default, Progress(), com.jaypetez.byrdman.ui.Settings(tutorialDone = true))
            val scale = h / (Config.VIEW_ROWS * Config.TILE).toFloat()
            val bgPx = 48f * scale
            val top = h * 0.3f
            fun far(a: Int, b: Int) = maxOf(kotlin.math.abs(Color.red(a) - Color.red(b)), kotlin.math.abs(Color.green(a) - Color.green(b)), kotlin.math.abs(Color.blue(a) - Color.blue(b))) > 24
            var scroll = 0f
            var edges = 0
            val bad = ArrayList<String>()
            for (frameNo in 0 until 24) {
                r.onMenuTick()
                scroll += 1.2f
                val picture = android.graphics.Picture()
                r.drawMenu(picture.beginRecording(w, h), menu)
                picture.endRecording()
                val frame = DeviceCapabilities.gpuFrame(picture)!!
                if (frameNo == 0) File(outDir, "world-art-menu-strip-${w}x$h.png").outputStream().use { frame.compress(Bitmap.CompressFormat.PNG, 100, it) }
                // Where the strip's cells start this frame (GameRenderer.drawBackground's arithmetic).
                val parallax = scroll * 0.3f * scale
                var x = -(((parallax % bgPx) + bgPx) % bgPx)
                while (x < w) {
                    val b = Math.round(x)
                    x += bgPx
                    if (b < 4 || b > w - 4) continue
                    // Each side's edge column against the same texel 2-3 pixels in. A stray line runs
                    // down the strip; the menu's cards and text over the strip touch only a few rows,
                    // so a side fails when most of its rows differ.
                    for ((edge, inner, beyond) in listOf(Triple(b - 1, b - 3, b - 4), Triple(b, b + 2, b + 3))) {
                        var rows = 0
                        var differ = 0
                        for (y in (top + bgPx * 0.05f).toInt() until (top + bgPx * 0.95f).toInt() step 3) {
                            val inside = frame.getPixel(inner, y)
                            if (far(inside, frame.getPixel(beyond, y))) continue // something drawn over it here
                            rows++
                            if (far(frame.getPixel(edge, y), inside)) differ++
                        }
                        edges += rows
                        if (rows >= 8 && differ * 2 > rows) bad += "${w}x$h frame $frameNo x $edge: $differ of $rows rows differ from x $inner"
                    }
                }
            }
            assertTrue("${w}x$h: strip edges checked ($edges rows)", edges > 1000)
            assertTrue("${w}x$h: stray lines at the strip's cell edges: ${bad.take(8)} (${bad.size})", bad.isEmpty())
        }
    }

    /**
     * Issue #258, on any device: the GPU test above can't go red where the GPU's sampling doesn't
     * slip, so this checks the draw itself. The menu strip and the turned saws must each draw one
     * cell's own bitmap (no source rect into a shared sheet), the strip on whole pixels. Reverting
     * either to a sheet draw leaves its count at 0.
     */
    @Test
    fun theMenuStripAndTheSawsDrawFromTheirOwnCells() {
        val r = GameRenderer(context.assets)
        val menu = Menu(Content.default, Progress(), com.jaypetez.byrdman.ui.Settings(tutorialDone = true))
        val strip = android.graphics.Picture()
        r.onMenuTick()
        r.drawMenu(strip.beginRecording(1280, 800), menu)
        strip.endRecording()
        assertTrue("menu strip cells drawn from their own bitmaps: ${r.stripCellDraws}", r.stripCellDraws >= 3)
        assertEquals("draws from a shared sheet or off whole pixels", 0, r.sheetCellDraws)

        val saws = setOf(EntityKind.SAW, EntityKind.SAW_MOVING)
        val id = Content.default.stages.map { it.id }.first { s -> Game.stage(s).level.entities.any { it.kind in saws } }
        val g = Game.stage(id)
        val bot = Autopilot()
        var n = 0
        while (r.sawCellDraws == 0 && n < 60 * 200 && g.phase != Phase.FINISHED) {
            g.step(bot.decide(g))
            r.onTick(g)
            if (++n % 15 == 0) {
                val frame = android.graphics.Picture()
                r.draw(frame.beginRecording(2400, 1080), g, demo = false)
                frame.endRecording()
            }
        }
        assertTrue("$id: a saw drawn from its own cell by tick ${g.tick}", r.sawCellDraws > 0)
        assertEquals("$id: draws from a shared sheet or off whole pixels", 0, r.sheetCellDraws)
    }

    /**
     * Issue #272 (a sibling of #191 and #258): a rimmed sprite's rim is its cell drawn a fraction of
     * a pixel off whole pixels, so it must come from the cell's own bitmap, never a source rect into
     * the characters sheet. Frames are drawn on the GPU (a Picture played into a hardware bitmap) at
     * 2560x1600, where the rim's offset isn't whole pixels. Reverting to a sheet draw leaves
     * [GameRenderer.rimCellDraws] at 0 and counts [GameRenderer.rimSheetDraws].
     */
    @Test
    fun rimsDrawFromTheirOwnCellsOnTheGpuAtTabletHeights() {
        DeviceCapabilities.assumeGpuScreenshots()
        val (w, h) = 2560 to 1600
        val scale = h / (Config.VIEW_ROWS * Config.TILE).toFloat()
        assertTrue("the rim offset is off whole pixels here: $scale", scale != Math.round(scale).toFloat())
        val r = GameRenderer(context.assets)
        var drawn = ""
        for (id in Content.default.stages.map { it.id }) {
            val g = Game.stage(id)
            val bot = Autopilot()
            var n = 0
            while (r.rimCellDraws == 0 && n < 60 * 60 && g.phase != Phase.FINISHED) {
                g.step(bot.decide(g))
                r.onTick(g)
                if (++n % 15 == 0) {
                    val picture = android.graphics.Picture()
                    r.draw(picture.beginRecording(w, h), g, demo = false)
                    picture.endRecording()
                    if (r.rimCellDraws > 0) {
                        val frame = DeviceCapabilities.gpuFrame(picture)!!
                        File(outDir, "world-art-rims-${w}x$h.png").outputStream().use { frame.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        drawn = "$id tick ${g.tick}"
                    }
                }
            }
            if (r.rimCellDraws > 0) break
        }
        assertTrue("a rimmed critter drawn from its own cell ($drawn)", r.rimCellDraws > 0)
        assertEquals("rims drawn from a shared sheet ($drawn)", 0, r.rimSheetDraws)
    }

    @Test
    fun noStrayLinesBesideTheHeartsAtTabletHeights() {
        DeviceCapabilities.assumeGpuScreenshots()
        for ((w, h) in listOf(2560 to 1600, 1920 to 1440, 1280 to 800)) {
            val g = Game.stage("1-1")
            renderer.reset()
            playTo(g) { it.tick > 30 }
            // Drawn on the GPU, as the game view is: a picture played into a hardware bitmap. A software
            // canvas never showed the stray column; the GPU's sampling of the sheet did.
            val picture = android.graphics.Picture()
            renderer.draw(picture.beginRecording(w, h), g, demo = false)
            picture.endRecording()
            val frame = DeviceCapabilities.gpuFrame(picture)!!
            File(outDir, "world-art-hearts-${w}x$h.png").outputStream().use { frame.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val hud = HudLayout.unit(h.toFloat())
            val icon = HudLayout.ICON * hud
            val box = FloatArray(4)
            // The edges of every heart's box (and a pixel either side), beside the sky between hearts:
            // the stray line was a full-height dark column at a box's edge.
            for (i in 0 until 3) {
                HudLayout.iconBox(HudLayout.PAD * hud + i * (icon + 2 * hud), HudLayout.PAD * hud, icon, box)
                val skyX = (box[0] - hud).toInt() // in the gap before this heart (or the pad before the first)
                for (x in listOf(box[0].toInt() - 1, box[0].toInt(), box[0].toInt() + 1, box[2].toInt() - 1, box[2].toInt(), box[2].toInt() + 1)) {
                    for (y in (box[1] + icon * 0.15f).toInt() until (box[1] + icon * 0.85f).toInt() step 3) {
                        val edge = frame.getPixel(x, y)
                        val sky = frame.getPixel(skyX, y)
                        assertTrue("${w}x$h heart $i, x $x y $y: no dark line (${Integer.toHexString(edge)} vs sky ${Integer.toHexString(sky)})", lum(edge) > lum(sky) - 40)
                    }
                }
            }
        }
    }
}
