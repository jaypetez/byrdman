package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.art.TileArt
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.ui.HudLayout
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Polish batch P2 (visuals), drawn for real: the HUD's big-coin slots (#96) and the ground
 * critters (#99) against every world's backdrop, and each world map in its own world's look.
 * Frames are saved as PNGs (app files dir, `frames/polish-*.png`).
 */
@RunWith(AndroidJUnit4::class)
class PolishRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }
    private val w = 1920
    private val h = 1080
    private val scale = h / (Config.VIEW_ROWS * Config.TILE)

    private fun draw(g: Game): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, demo = false)
        return bmp
    }

    private fun save(bmp: Bitmap, name: String) =
        File(outDir, "polish-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun channel(v: Int): Double {
        val c = v / 255.0
        return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }

    private fun luminance(c: Int) = 0.2126 * channel(Color.red(c)) + 0.7152 * channel(Color.green(c)) + 0.0722 * channel(Color.blue(c))

    private fun ratio(a: Double, b: Double) = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)

    private fun contrast(a: Int, b: Int) = ratio(luminance(a), luminance(b))

    /** Plays [g] with the autopilot until [cond] holds; false if the stage ends (or [limit] ticks pass) first. */
    private fun playTo(g: Game, limit: Int = 60 * 150, cond: (Game) -> Boolean): Boolean {
        val bot = Autopilot()
        var n = 0
        while (!cond(g)) {
            if (n++ >= limit || g.phase == Phase.FINISHED) return false
            g.step(bot.decide(g))
            renderer.onTick(g)
        }
        return true
    }

    private val worlds = Content.default.stages.map { Progress.worldOf(it.id) }.distinct().sorted()

    /**
     * Issue #96: every uncollected big coin's slot in the HUD reads against the backdrop behind it,
     * on the first stage of every world and on every night and Sky Castle stage: at least a fifth
     * of the slot's pixels have a WCAG contrast of 3:1 or more with the same pixel drawn without
     * the HUD. (A faded copy of the coin, as before, is navy on navy at night and pale on clouds.)
     */
    @Test
    fun bigCoinSlotsReadOnEveryBackdrop() {
        val firsts = worlds.mapNotNull { world -> Content.default.stages.firstOrNull { Progress.worldOf(it.id) == world }?.id }
        val ids = (firsts + listOf("1-5", "5-5", "6-1", "6-2") + (1..5).map { "7-$it" }).distinct()
        val failures = ArrayList<String>()
        var slots = 0
        for (id in ids) {
            val g = Game.stage(id)
            assertTrue("$id: running", playTo(g) { it.phase == Phase.RUNNING && it.tick > 90 })
            if (g.totalBigCoins == 0) continue
            renderer.showHud = true
            val with = draw(g)
            renderer.showHud = false
            val without = draw(g)
            renderer.showHud = true
            save(with, "slots-$id")
            val pad = HudLayout.PAD * scale
            val icon = HudLayout.ICON * scale
            for (i in g.bigCoinsCollected until g.totalBigCoins) {
                val left = (w - pad - (g.totalBigCoins - i) * (icon + 2 * scale)).toInt()
                val top = (pad + HudLayout.SLOTS_TOP * scale).toInt()
                var n = 0
                var readable = 0
                for (y in top + 1 until top + icon.toInt() - 1) for (x in left + 1 until left + icon.toInt() - 1) {
                    n++
                    if (contrast(with.getPixel(x, y), without.getPixel(x, y)) >= 3.0) readable++
                }
                slots++
                val share = readable.toFloat() / n
                if (share < 0.2f) failures += "$id slot $i: ${"%.0f".format(share * 100)}% of its pixels at 3:1"
            }
        }
        assertTrue("slots checked ($slots)", slots >= 10)
        assertTrue("big-coin slots blend into the backdrop: $failures", failures.isEmpty())
    }

    /**
     * Issue #206: on 3-3's sunlit snow (cannon ridge) and 3-2's ice (snowball alley) a dark-coated
     * cannon and squirrel keep their own detail: inside the outline, the pale parts (the barrel, the
     * face, the belly) stand 2:1 or more off the dark ones. The old fixed coat (45) left 1.4:1, a
     * black box. Frames saved as `polish-coat-<stage>.png` (the PR's before and after).
     */
    @Test
    fun darkCoatedCrittersKeepTheirDetailOnSnow() {
        val ground = setOf(EntityKind.SQUIRREL, EntityKind.CANNON)
        val seen = HashSet<String>()
        for (id in listOf("3-3", "3-2", "3-1")) {
            val g = Game.stage(id)
            // A critter well inside the view, in front of the snow.
            fun target(gg: Game) = gg.level.entities.firstOrNull { e ->
                e.kind in ground && !gg.isDefeated(e) && gg.enemyBox(e).let { b -> b.x > gg.player.x + 120f && b.x + b.w < gg.player.x + 260f }
            }
            assertTrue("$id: a critter comes into view", playTo(g) { it.phase == Phase.RUNNING && target(it) != null })
            val e = target(g)!!
            renderer.drawCritters = true
            val with = draw(g)
            renderer.drawCritters = false
            val without = draw(g)
            renderer.drawCritters = true
            save(with, "coat-$id")
            val camX = kotlin.math.floor((g.player.x - Config.PLAYER_SCREEN_X) * scale) / scale
            val b = g.enemyBox(e)
            val x0 = ((b.x - 6f - camX) * scale).toInt().coerceIn(0, w - 1)
            val x1 = ((b.x + b.w + 6f - camX) * scale).toInt().coerceIn(0, w - 1)
            val y0 = (h - (b.y + 22f) * scale).toInt().coerceIn(0, h - 1)
            val y1 = (h - (b.y - 2f) * scale).toInt().coerceIn(0, h - 1)
            // Inside the critter: changed pixels with changed pixels all round, past its rim.
            val r = (scale * 1.5f).toInt()
            val lums = ArrayList<Double>()
            for (y in y0 + r until y1 - r) for (x in x0 + r until x1 - r) {
                if ((-r..r step r).all { dx -> (-r..r step r).all { dy -> with.getPixel(x + dx, y + dy) != without.getPixel(x + dx, y + dy) } }) {
                    lums += luminance(with.getPixel(x, y))
                }
            }
            assertTrue("$id ${e.kind}: inside pixels (${lums.size})", lums.size >= 200)
            lums.sort()
            // The darkest and lightest tenths: the outline and the pale parts.
            val dark = lums[lums.size / 10]
            val light = lums[lums.size * 9 / 10]
            assertTrue("$id ${e.kind} (coat ${renderer.coatMul}): detail ${"%.2f".format(ratio(light, dark))}:1 (dark ${"%.3f".format(dark)}, light ${"%.3f".format(light)})", ratio(light, dark) >= 2.0)
            seen += "$id ${e.kind}"
        }
        assertTrue("cannons and squirrels both checked: $seen", seen.any { "CANNON" in it } && seen.any { "SQUIRREL" in it })
    }

    /**
     * Issue #99: ground critters (scorpions, squirrels, cannons) stand out from what is behind them,
     * at 3:1 or more, either as a whole (the mean WCAG luminance of the pixels a critter changes,
     * against the same pixels drawn without it) or by its outline (its rim: the changed pixels at
     * its sides and top, dark by day on a bright band, pale on a dark one; never its feet, which
     * stand on the ground). On every ground critter in view at the first one of every stage that
     * has one, each in its own look and backdrop, Training (0-3's cavern at sunset) included: 4-3's
     * scorpions, 3-1's and 3-2's squirrels and cannons among them.
     *
     * Issue #206 added the outline: WCAG's non-text contrast (1.4.11) asks it of the boundary that
     * shows the shape, and a cannon that keeps its barrel and face (a coat brighter than near-black)
     * can't keep a 3:1 mean in front of a dark pine. The rim gives it there.
     */
    @Test
    fun groundCrittersStandOutFromTheBackdrop() {
        val ground = setOf(EntityKind.SCORPION, EntityKind.SQUIRREL, EntityKind.CANNON)
        val ids = Content.default.stages.map { it.id }
        val failures = ArrayList<String>()
        val stagesChecked = HashSet<String>()
        var checked = 0
        for (id in ids) {
            val g = Game.stage(id)
            fun inView(gg: Game) = gg.level.entities.filter { it.kind in ground && !gg.isDefeated(it) }.filter { e ->
                val b = gg.enemyBox(e)
                b.x > gg.player.x + 40f && b.x + b.w < gg.player.x + 400f
            }
            if (!playTo(g) { it.phase == Phase.RUNNING && inView(it).isNotEmpty() }) continue
            renderer.drawCritters = true
            val with = draw(g)
            // Issue #206: on snow the dark coat is lifted well clear of the old near-black 45.
            if (id == "3-1" || id == "3-3") assertTrue("$id: coat ${renderer.coatMul}", renderer.coatMul >= 100)
            renderer.drawCritters = false
            val without = draw(g)
            renderer.drawCritters = true
            save(with, "critters-$id")
            val camX = kotlin.math.floor((g.player.x - Config.PLAYER_SCREEN_X) * scale) / scale
            for (e in inView(g)) {
                val b = g.enemyBox(e)
                // The sprite (20 units for a squirrel or a cannon, 16 for a scorpion) round its box, and its rim.
                val x0 = ((b.x - 6f - camX) * scale).toInt().coerceIn(0, w - 1)
                val x1 = ((b.x + b.w + 6f - camX) * scale).toInt().coerceIn(0, w - 1)
                val y0 = (h - (b.y + 22f) * scale).toInt().coerceIn(0, h - 1)
                val y1 = (h - (b.y - 2f) * scale).toInt().coerceIn(0, h - 1)
                var on = 0.0
                var off = 0.0
                var n = 0
                var edgeOn = 0.0
                var edgeOff = 0.0
                var edge = 0
                fun changed(x: Int, y: Int) = x in 0 until w && y in 0 until h && with.getPixel(x, y) != without.getPixel(x, y)
                for (y in y0 until y1) for (x in x0 until x1) {
                    if (!changed(x, y)) continue
                    val a = luminance(with.getPixel(x, y))
                    val o = luminance(without.getPixel(x, y))
                    on += a
                    off += o
                    n++
                    // The outline: a changed pixel with an unchanged one beside it or above it.
                    if (changed(x - 1, y) && changed(x + 1, y) && changed(x, y - 1)) continue
                    edgeOn += a
                    edgeOff += o
                    edge++
                }
                if (n < 50 || edge < 20) continue
                checked++
                stagesChecked += id
                val whole = ratio(on / n, off / n)
                val outline = ratio(edgeOn / edge, edgeOff / edge)
                val r = maxOf(whole, outline)
                if (r < 3.0) failures += "$id ${e.kind} at ${e.x.toInt()}: whole ${"%.2f".format(whole)} (critter ${"%.3f".format(on / n)}, behind ${"%.3f".format(off / n)}), outline ${"%.2f".format(outline)} (${"%.3f".format(edgeOn / edge)} vs ${"%.3f".format(edgeOff / edge)}), coat ${renderer.coatMul}, band ${"%.3f".format(com.jaypetez.byrdman.art.BackdropArt.critterBand(renderer.backdrop, renderer.look.time))})"
            }
        }
        assertTrue("critters checked ($checked)", checked >= 20)
        assertTrue("0-3, 4-3, 3-1 and 3-2 checked: $stagesChecked", stagesChecked.containsAll(listOf("0-3", "4-3", "3-1", "3-2")))
        assertTrue("ground critters blend into the backdrop: $failures", failures.isEmpty())
    }

    /**
     * The world map is drawn in its own world's look (the theme's scenery, and Night City after
     * dark), and its title and "World N" lines keep a dark rim on every one of them.
     */
    @Test
    fun eachWorldMapHasItsOwnBackdrop() {
        val menu = Menu(Content.default, Progress(), Settings(tutorialDone = true))
        menu.press("play")
        while ((menu.screen as Screen.WorldMap).world > worlds.first()) menu.press("prevWorld")
        val u = h / 100f
        for (world in worlds) {
            while ((menu.screen as Screen.WorldMap).world < world) menu.press("nextWorld")
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            renderer.drawMenu(Canvas(bmp), menu)
            save(bmp, "map-$world")
            assertEquals("world $world: its own scenery", TileArt.forWorld(world), renderer.theme)
            assertEquals("world $world: its time of day", com.jaypetez.byrdman.ui.WorldMapLook.time(world), renderer.look.time)
            // The title's white glyphs (9u text on the 22u baseline) each have a dark rim above them.
            var columns = 0
            var rimmed = 0
            val rim = maxOf(2, (9 * u * 0.16f).toInt()) + 1
            for (x in (w / 2 - 30 * u).toInt() until (w / 2 + 30 * u).toInt()) {
                val top = ((22 - 9) * u).toInt().let { t -> (t until (22 * u).toInt()).firstOrNull { y ->
                    val c = bmp.getPixel(x, y)
                    Color.red(c) >= 245 && Color.green(c) >= 245 && Color.blue(c) >= 245
                } } ?: continue
                columns++
                val darkest = (1..rim).map { bmp.getPixel(x, top - it) }.minBy { luminance(it) }
                if (contrast(Color.WHITE, darkest) >= 4.5) rimmed++
            }
            assertTrue("world $world: the title drawn ($columns columns)", columns >= 20)
            assertTrue("world $world: a dark rim over the title ($rimmed of $columns)", rimmed >= columns * 8 / 10)
        }
        assertTrue("Night City's map is after dark", com.jaypetez.byrdman.ui.WorldMapLook.time(7).afterDark)
        // Back on the title: the meadow again, not the last map's scenery.
        menu.back()
        assertEquals(Screen.Title, menu.screen)
        renderer.drawMenu(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)), menu)
        assertEquals("the title is back in the meadow", TileArt.MEADOW, renderer.theme)
    }

    /**
     * A world map sets its theme only when it changes: the Volcano's and Sky Castle's maps (themes
     * with a ground colour matrix) don't rebuild the ground paint, or allocate, every frame.
     */
    @Test
    fun aWorldMapDoesNotRebuildItsSceneryEveryFrame() {
        val canvas = Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888))
        val menu = Menu(Content.default, Progress(), Settings(tutorialDone = true))
        menu.press("play")
        fun open(world: Int) {
            while ((menu.screen as Screen.WorldMap).world > world) menu.press("prevWorld")
            while ((menu.screen as Screen.WorldMap).world < world) menu.press("nextWorld")
        }
        open(1)
        for (world in listOf(5, 6)) {
            open(world)
            renderer.drawMenu(canvas, menu)
            val before = renderer.groundBuilds
            repeat(20) { renderer.drawMenu(canvas, menu) }
            assertEquals("world $world: the ground paint is not rebuilt per frame", before, renderer.groundBuilds)
            // And each rebuild allocates (a ColorMatrix and its filter), so a rebuild a frame was garbage a frame.
            val theme = renderer.theme
            val rebuild = Allocations.onThisThread { renderer.theme = TileArt.MEADOW; renderer.theme = theme }
            assertTrue("a ground rebuild allocates ($rebuild B)", rebuild > 0)
            renderer.drawMenu(canvas, menu)
        }
    }

    /**
     * Issue #95, drawn: paused on a stage with a feather tier (and on an Iron run), no HUD pixel (a
     * pixel that changes when the HUD is drawn) lies within 2u of the pause menu's SETTINGS, and
     * every HUD pixel lies inside [HudLayout]'s columns, so the layout tests check the real HUD.
     */
    @Test
    fun thePauseMenuCoversNoHudPixels() {
        val u = h / 100f
        val menu = Menu(Content.default, Progress(mapOf("0-1" to 1)), Settings(tutorialDone = true))
        menu.press("play")
        menu.press("stage:0-1")
        menu.press("pause")
        assertTrue((menu.screen as Screen.Playing).paused)
        val settings = menu.buttons(w.toFloat(), h.toFloat()).single { it.id == "settings" }
        val columns = listOf(HudLayout.leftColumn(w.toFloat(), h.toFloat()), HudLayout.rightColumn(w.toFloat(), h.toFloat()))
        for ((name, g) in listOf("feathers" to Game.stage("7-3", featherTier = 1), "iron" to Game.stage("7-3", iron = true))) {
            assertTrue(playTo(g) { it.phase == Phase.RUNNING && it.tick > 90 })
            fun frame(hud: Boolean): Bitmap {
                renderer.showHud = hud
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                renderer.draw(c, g, demo = false)
                renderer.drawMenu(c, menu)
                renderer.showHud = true
                return bmp
            }
            val with = frame(true)
            val without = frame(false)
            save(with, "pause-$name")
            var hud = 0
            for (y in 0 until h) for (x in 0 until w) {
                if (with.getPixel(x, y) == without.getPixel(x, y)) continue
                hud++
                val near = x >= settings.left - 2 * u && x <= settings.right + 2 * u && y >= settings.top - 2 * u && y <= settings.bottom + 2 * u
                assertTrue("$name: a HUD pixel at ($x, $y) within 2u of SETTINGS", !near)
                assertTrue("$name: a HUD pixel at ($x, $y) outside HudLayout's columns", columns.any { x >= it.left - 2 && x <= it.right + 2 && y >= it.top - 2 && y <= it.bottom + 2 })
            }
            assertTrue("$name: the HUD drawn ($hud px)", hud > 1000)
        }
    }
}
