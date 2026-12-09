package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Draws real frames into bitmaps and checks they look like a game: sky at the top, ground at
 * the bottom, plenty of colours, Byrdman's yellow near where he stands. Each frame is also saved
 * as a PNG (app files dir, `frames/`) so a person can look: `adb pull` them.
 */
@RunWith(AndroidJUnit4::class)
class RenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }

    private fun frame(g: Game, name: String): Bitmap {
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, demo = false)
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    @Test
    fun ghostIsDrawnSeeThroughAheadOfThePlayer() {
        val g = Game.stage("1-1")
        play(g, 300)
        // The ghost: the same run 24 ticks further on (a little ahead of the player).
        val ghost = g.copy()
        val bot = Autopilot()
        repeat(24) { ghost.step(bot.decide(ghost)) }
        val plain = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(plain), g, demo = false)
        val with = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(with), g, demo = false, ghost = ghost)
        assertTrue(renderer.ghostDrawn)
        File(outDir, "ghost-1-1.png").outputStream().use { with.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // The ghost changes pixels only around its own bird, and makes them paler, never darker.
        val scale = 1080f / (com.jaypetez.byrdman.core.Config.VIEW_ROWS * com.jaypetez.byrdman.core.Config.TILE)
        val gx = ((ghost.player.centerX - g.player.x + com.jaypetez.byrdman.core.Config.PLAYER_SCREEN_X) * scale).toInt()
        var changed = 0
        var paler = 0
        for (y in 0 until 1080 step 2) for (x in 0 until 1920 step 2) {
            val a = plain.getPixel(x, y)
            val b = with.getPixel(x, y)
            if (a == b) continue
            changed++
            assertTrue("ghost pixel at $x,$y is far from the ghost (x≈$gx)", kotlin.math.abs(x - gx) < 20 * scale)
            val lum = { c: Int -> android.graphics.Color.red(c) + android.graphics.Color.green(c) + android.graphics.Color.blue(c) }
            if (lum(b) >= lum(a)) paler++
        }
        assertTrue("the ghost shows ($changed pixels)", changed > 30)
        assertTrue("the ghost is pale ($paler of $changed)", paler >= changed * 9 / 10)
    }

    /** Plays [g] with the autopilot for [ticks], feeding the renderer's effects too. */
    private fun play(g: Game, ticks: Int) {
        val bot = Autopilot()
        repeat(ticks) {
            g.step(bot.decide(g))
            renderer.onTick(g)
        }
    }

    private fun colours(b: Bitmap): Int {
        val seen = HashSet<Int>()
        for (y in 0 until b.height step 6) for (x in 0 until b.width step 6) seen += b.getPixel(x, y)
        return seen.size
    }

    private fun assertLooksLikeAGame(b: Bitmap, g: Game, name: String) {
        assertTrue("$name: many colours (${colours(b)})", colours(b) > 15)
        // Sky at the top: the stage's time of day's own colour across most of the top row (stars,
        // the moon or a raindrop may cover a few samples). In a cave it's the roof, in the time's tint.
        val roof = com.jaypetez.byrdman.art.BackdropArt.of(renderer.backdrop).layers
            .firstOrNull { it.kind == com.jaypetez.byrdman.art.BackdropArt.Kind.CEILING }
        val want = if (roof != null) com.jaypetez.byrdman.art.StageLooks.sky(renderer.look.time).backdrop.apply(roof.color)
        else com.jaypetez.byrdman.art.StageLooks.skyAt(renderer.look.time, 4f / (b.height * 0.3f))
        val near = (0 until 40).count {
            val p = b.getPixel(24 + it * (b.width - 48) / 40, 4)
            kotlin.math.abs(Color.red(p) - Color.red(want)) + kotlin.math.abs(Color.green(p) - Color.green(want)) +
                kotlin.math.abs(Color.blue(p) - Color.blue(want)) < 40
        }
        assertTrue("$name: sky (or cave roof) at the top ($near of 40 near ${Integer.toHexString(want)})", near >= 24)
        if (g.phase == Phase.RUNNING || g.phase == Phase.READY) assertPlayerOnHisBox(g, b, name)
    }

    /**
     * Draws the same state without the player and compares: the pixels that differ are exactly
     * Byrdman. Their box must stand on the player's feet and be centred on his hitbox.
     */
    private fun assertPlayerOnHisBox(g: Game, with: Bitmap, name: String) {
        val without = Bitmap.createBitmap(with.width, with.height, Bitmap.Config.ARGB_8888)
        renderer.drawPlayer = false
        renderer.draw(Canvas(without), g, demo = false)
        renderer.drawPlayer = true
        var minX = Int.MAX_VALUE; var maxX = -1; var maxY = -1
        for (y in 0 until with.height) for (x in 0 until with.width step 1) {
            if (with.getPixel(x, y) != without.getPixel(x, y)) {
                minX = minOf(minX, x); maxX = maxOf(maxX, x); maxY = maxOf(maxY, y)
            }
        }
        assertTrue("$name: the player is drawn", maxY >= 0)
        val scale = with.height / 270f
        val feet = with.height - g.player.y * scale
        assertEquals("$name: feet on the ground line", feet, maxY + 1f, 2f)
        val centre = (minX + maxX + 1) / 2f
        val playerCentre = 90f * scale + com.jaypetez.byrdman.core.Config.PLAYER_W / 2 * scale
        assertEquals("$name: centred on the hitbox", playerCentre, centre, 2 * scale + 1f)
    }

    @Test
    fun framesOfEveryTestStageAndEndless() {
        val shots = listOf(
            "0-1-start" to (Game.stage("0-1") to 0),
            "0-1-running" to (Game.stage("0-1") to 600),
            "0-2-obstacles" to (Game.stage("0-2") to 900),
            "0-3-critters" to (Game.stage("0-3") to 700),
            "endless" to (Game.endless(5) to 1500),
        )
        for ((name, pair) in shots) {
            val (g, ticks) = pair
            if (ticks > 0) play(g, ticks)
            val b = frame(g, name)
            assertLooksLikeAGame(b, g, name)
        }
    }

    /** Plays [g] with the autopilot until [event] happens (or [limit] ticks), then [after] more ticks. */
    private fun playUntil(g: Game, event: com.jaypetez.byrdman.core.GameEvent, after: Int, limit: Int = 60 * 120) {
        val bot = Autopilot()
        var left = -1
        for (i in 0 until limit) {
            g.step(bot.decide(g))
            renderer.onTick(g)
            if (left < 0 && event in g.events) left = after
            if (left == 0) return
            if (left > 0) left--
        }
        throw AssertionError("$event never happened in ${g.stageId}")
    }

    @Test
    fun framesOfTheWorldsAndBosses() {
        try {
            renderer.theme = com.jaypetez.byrdman.art.TileArt.MEADOW
            val meadow = Game.stage("1-2").also { play(it, 900) }
            assertLooksLikeAGame(frame(meadow, "1-2-meadow"), meadow, "1-2-meadow")

            renderer.theme = com.jaypetez.byrdman.art.TileArt.FOREST
            val forest = Game.stage("2-1").also { play(it, 900) }
            assertLooksLikeAGame(frame(forest, "2-1-forest"), forest, "2-1-forest")

            renderer.theme = com.jaypetez.byrdman.art.TileArt.SNOW
            val snow = Game.stage("3-2").also { play(it, 900) }
            assertLooksLikeAGame(frame(snow, "3-2-snow"), snow, "3-2-snow")

            renderer.theme = com.jaypetez.byrdman.art.TileArt.DESERT
            val desert = Game.stage("4-2").also { play(it, 900) }
            assertLooksLikeAGame(frame(desert, "4-2-desert"), desert, "4-2-desert")

            renderer.theme = com.jaypetez.byrdman.art.TileArt.VOLCANO
            val volcano = Game.stage("5-2").also { play(it, 900) }
            assertLooksLikeAGame(frame(volcano, "5-2-volcano"), volcano, "5-2-volcano")

            renderer.theme = com.jaypetez.byrdman.art.TileArt.SKY
            val sky = Game.stage("6-2").also { play(it, 900) }
            assertLooksLikeAGame(frame(sky, "6-2-sky"), sky, "6-2-sky")
            renderer.theme = com.jaypetez.byrdman.art.TileArt.NIGHT
            val night = Game.stage("7-2").also { play(it, 900) }
            assertLooksLikeAGame(frame(night, "7-2-night"), night, "7-2-night")

            for ((id, theme) in listOf(
                "1-5" to com.jaypetez.byrdman.art.TileArt.MEADOW,
                "2-5" to com.jaypetez.byrdman.art.TileArt.FOREST,
                "3-5" to com.jaypetez.byrdman.art.TileArt.SNOW,
                "4-5" to com.jaypetez.byrdman.art.TileArt.DESERT,
                "5-5" to com.jaypetez.byrdman.art.TileArt.VOLCANO,
                "6-5" to com.jaypetez.byrdman.art.TileArt.SKY,
                "7-5" to com.jaypetez.byrdman.art.TileArt.NIGHT,
            )) {
                renderer.theme = theme
                renderer.reset()
                val g = Game.stage(id)
                playUntil(g, com.jaypetez.byrdman.core.GameEvent.BOSS_START, 150)
                assertTrue("$id: the boss is up", g.boss != null && g.bossHp > 0)
                assertLooksLikeAGame(frame(g, "$id-boss"), g, "$id-boss")
                playUntil(g, com.jaypetez.byrdman.core.GameEvent.BOSS_DEFEATED, 40)
                assertLooksLikeAGame(frame(g, "$id-gate-open"), g, "$id-gate-open")
            }
        } finally {
            renderer.theme = com.jaypetez.byrdman.art.TileArt.MEADOW
        }
    }

    @Test
    fun settingsScreenEveryTab() {
        val menu = com.jaypetez.byrdman.ui.Menu(com.jaypetez.byrdman.core.Content.default, com.jaypetez.byrdman.ui.Progress())
        menu.press("settings")
        for (tab in menu.settingTabs) {
            menu.press("tab:$tab")
            val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
            renderer.drawMenu(Canvas(bmp), menu)
            File(outDir, "settings-$tab.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            assertTrue("settings $tab drawn", colours(bmp) > 10)
        }
    }

    @Test
    fun extraHeartsShowInTheHud() {
        fun hud(g: Game): IntArray {
            val bmp = frame(g, "hearts-${g.maxHearts}")
            // The hearts row, top left: everything left of the screen's middle in the top tenth.
            return IntArray(960 * 108).also { bmp.getPixels(it, 0, 960, 0, 0, 960, 108) }
        }
        val three = hud(Game.stage("0-1"))
        val five = hud(Game.stage("0-1", assist = com.jaypetez.byrdman.core.Assist(extraHearts = 2)))
        // Two more hearts: the pixels just right of the third heart change.
        val changed = three.indices.count { three[it] != five[it] }
        assertTrue("hearts 4 and 5 drawn ($changed pixels differ)", changed > 500)
    }

    // Issue #70's tests draw hundreds of frames: three reused bitmaps (hurt, un-hurt, without the sprite).
    private val fadeBmps = Array(3) { Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888) }
    private val fadeCanvases = fadeBmps.map { Canvas(it) }
    private val fadePx = Array(3) { IntArray(960 * 540) }

    /** The summed colour distance between two frames' pixels. */
    private fun distance(a: IntArray, b: IntArray): Long {
        var sum = 0L
        for (i in a.indices) {
            val x = a[i]
            val y = b[i]
            if (x == y) continue
            sum += Math.abs(Color.red(x) - Color.red(y)) + Math.abs(Color.green(x) - Color.green(y)) + Math.abs(Color.blue(x) - Color.blue(y))
        }
        return sum
    }

    /**
     * [g]'s frame drawn three ways: as it is (the sprite hurt), with the hurt look turned off by
     * [hurt] (the very same pose, place and background), and without the sprite ([show]). Returns
     * (drawn, faded), each over how much the un-hurt sprite changes the frame: how much the hurt
     * sprite changes it (0: not drawn at all) and how far it looks from un-hurt (0: no hit cue).
     * Null when the sprite is off screen.
     */
    private fun fade(g: Game, show: (Boolean) -> Unit, hurt: (Boolean) -> Unit): Pair<Float, Float>? {
        for (i in 0 until 3) {
            fadeBmps[i].eraseColor(0)
            if (i == 1) hurt(false)
            if (i == 2) show(false)
            try {
                renderer.draw(fadeCanvases[i], g, demo = false)
            } finally {
                hurt(true)
                show(true)
            }
            fadeBmps[i].getPixels(fadePx[i], 0, 960, 0, 0, 960, 540)
        }
        val plain = distance(fadePx[1], fadePx[2])
        if (plain == 0L) return null
        return distance(fadePx[0], fadePx[2]).toFloat() / plain to distance(fadePx[0], fadePx[1]).toFloat() / plain
    }

    /** The most times [faded] changes in any one second (60 ticks). A flash is two changes: WCAG allows 3 a second, so 6. */
    private fun worstSecond(faded: List<Boolean>): Int {
        val changes = IntArray(faded.size) { if (it > 0 && faded[it] != faded[it - 1]) 1 else 0 }
        if (faded.size <= 60) return changes.sum()
        return (0..faded.size - 60).maxOf { from -> (from until from + 60).sumOf { changes[it] } }
    }

    /**
     * A sprite's [fades] ([fade]) on every frame of a hit: always plainly there and always plainly
     * unlike its un-hurt look (so it never blinks out, and never toggles back), and so never
     * changing state more than 3 times a second.
     */
    private fun assertSteadyFade(what: String, fades: List<Pair<Float, Float>>) {
        for ((i, f) in fades.withIndex()) {
            assertTrue("$what: drawn on frame $i (${"%.2f".format(f.first)} of un-hurt)", f.first > 0.15f)
            assertTrue("$what: visibly hurt on frame $i (${"%.2f".format(f.second)} from un-hurt)", f.second > 0.25f)
        }
        val changes = worstSecond(fades.map { it.second > 0.25f })
        assertTrue("$what: changes $changes times in a second", changes <= 6)
    }

    /** The player's hurt state, set from the test (it can't be set from outside). */
    private val invincibleField = Game::class.java.getDeclaredField("invincibleTicks").apply { isAccessible = true }

    @Test
    fun theInvinciblePlayerNeverBlinks() {
        // Issue #70: spikes right ahead, and the hit makes the player invincible. He is drawn
        // steadily faded on every frame, with or without reduced motion: no blinking.
        for (still in listOf(false, true)) {
            val g = Game.fromRows(".".repeat(200), ".".repeat(12) + "^" + ".".repeat(187), "#".repeat(200), "#".repeat(200))
            g.step(com.jaypetez.byrdman.core.Input.JUMP)
            g.step(com.jaypetez.byrdman.core.Input.NONE)
            while (g.invincibleTicks == 0) g.step(com.jaypetez.byrdman.core.Input.NONE)
            try {
                renderer.reducedMotion = still
                val fades = ArrayList<Pair<Float, Float>>()
                for (i in 0 until 30) {
                    val ticks = g.invincibleTicks
                    val f = fade(g, { renderer.drawPlayer = it }, { invincibleField.setInt(g, if (it) ticks else 0) })
                    assertTrue("player on screen on frame $i", f != null)
                    fades += f!!
                    g.step(com.jaypetez.byrdman.core.Input.NONE)
                }
                assertTrue(g.invincibleTicks > 0)
                assertSteadyFade("the invincible player (reduced motion $still)", fades)
            } finally {
                renderer.reducedMotion = false
            }
        }
    }

    @Test
    fun noBossBlinksWhenHit() {
        // Issue #70 (photosensitivity): every boss, just hit, is drawn steadily faded on every frame
        // of its flash: plainly unlike the same frame un-hit (the hit still reads) but never gone,
        // and never toggling back, so 0 flashes a second, well under WCAG's 3.
        try {
            for ((id, theme) in listOf(
                "1-5" to com.jaypetez.byrdman.art.TileArt.MEADOW,
                "2-5" to com.jaypetez.byrdman.art.TileArt.FOREST,
                "3-5" to com.jaypetez.byrdman.art.TileArt.SNOW,
                "4-5" to com.jaypetez.byrdman.art.TileArt.DESERT,
                "5-5" to com.jaypetez.byrdman.art.TileArt.VOLCANO,
                "6-5" to com.jaypetez.byrdman.art.TileArt.SKY,
                "7-5" to com.jaypetez.byrdman.art.TileArt.NIGHT,
            )) {
                renderer.theme = theme
                renderer.reset()
                val g = Game.stage(id)
                val bot = Autopilot()
                var n = 0
                while (!(g.boss != null && g.bossFlashing) && n++ < 60 * 200) {
                    g.step(bot.decide(g))
                    renderer.onTick(g)
                }
                val boss = g.boss
                assertTrue("$id: the boss was hit", boss != null && g.bossFlashing)
                val fades = ArrayList<Pair<Float, Float>>()
                var frames = 0
                while (g.bossFlashing && !g.isDefeated(boss!!)) {
                    fade(g, { renderer.drawBoss = it }, { renderer.fadeHitBoss = it })?.let { fades += it }
                    frames++
                    g.step(bot.decide(g))
                    renderer.onTick(g)
                }
                assertTrue("$id: watched its flash ($frames frames, ${fades.size} on screen)", frames >= 20 && fades.size >= 10)
                assertSteadyFade("$id (${boss!!.kind})", fades)
            }
        } finally {
            renderer.theme = com.jaypetez.byrdman.art.TileArt.MEADOW
        }
    }

    /**
     * Every tutorial prompt over the held game, as a new player meets them in 0-1: the panel is
     * there with white text on it, and the hand is drawn under it. Also the left-handed throw,
     * reduced motion (a still hand and an arrow), and the map pointing at 0-1.
     */
    @Test
    fun tutorialPrompts() {
        val g = Game.stage(com.jaypetez.byrdman.ui.Tutorial.STAGE)
        val tut = com.jaypetez.byrdman.ui.Tutorial(g.level.chunkStarts)
        val bot = Autopilot()
        g.step(com.jaypetez.byrdman.core.Input.JUMP)
        val skin = Color.rgb(255, 214, 170)
        var shots = 0
        val playing = com.jaypetez.byrdman.ui.Menu(com.jaypetez.byrdman.core.Content.default, com.jaypetez.byrdman.ui.Progress())
            .apply { press("stage:0-1"); tutorialOn = true }
        while (!tut.done && g.phase != Phase.FINISHED) {
            val step = tut.current
            if (step == null) {
                g.step(bot.decide(g))
                renderer.onTick(g)
                tut.check(g)
                continue
            }
            val variants = mutableListOf(Triple("", false, false), Triple("-still", false, true))
            if (step.move == com.jaypetez.byrdman.ui.Move.THROW) variants += Triple("-left", true, false)
            for ((suffix, left, still) in variants) {
                val name = "tutorial-${tut.index}-${step.move.name.lowercase()}$suffix"
                val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
                renderer.reducedMotion = still
                renderer.promptFrame = 22
                try {
                    renderer.draw(Canvas(bmp), g, demo = false)
                    renderer.drawTutorial(Canvas(bmp), step, left)
                    // The first one with the pause and skip buttons on top, as on the phone.
                    if (tut.index == 0 && suffix.isEmpty()) renderer.drawMenu(Canvas(bmp), playing)
                } finally {
                    renderer.reducedMotion = false
                    renderer.promptFrame = null
                }
                File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                // The panel (dark) carries white text across its middle row of the title.
                var white = 0
                var dark = 0
                for (x in 600 until 1320 step 2) {
                    val p = bmp.getPixel(x, (0.26f * 1080).toInt())
                    if (Color.red(p) > 240 && Color.green(p) > 240 && Color.blue(p) > 240) white++
                    if (Color.red(p) < 90 && Color.green(p) < 90 && Color.blue(p) < 90) dark++
                }
                assertTrue("$name: title text ($white white px)", white > 20)
                assertTrue("$name: on a dark panel ($dark dark px)", dark > 40)
                var hand = 0
                for (y in 500 until 1000 step 3) for (x in 700 until 1220 step 3) if (bmp.getPixel(x, y) == skin) hand++
                assertTrue("$name: the hand is drawn ($hand px)", hand > 100)
                shots++
            }
            val right = when (step.move) {
                com.jaypetez.byrdman.ui.Move.SLIDE -> com.jaypetez.byrdman.core.Input.SLIDE
                com.jaypetez.byrdman.ui.Move.THROW -> com.jaypetez.byrdman.core.Input.THROW
                else -> com.jaypetez.byrdman.core.Input.JUMP
            }
            assertTrue(tut.accept(right, holding = true))
            bot.reset()
            g.step(right)
            tut.check(g)
            // A hold counts only once it is kept up (a hop would bring the prompt back).
            if (step.move == com.jaypetez.byrdman.ui.Move.HOLD) {
                repeat(com.jaypetez.byrdman.ui.Tutorial.HOLD_TICKS) {
                    g.step(com.jaypetez.byrdman.core.Input.JUMP)
                    tut.check(g)
                }
            }
        }
        assertEquals("every prompt drawn (and the left-handed throw)", com.jaypetez.byrdman.ui.Tutorial.TRAINING.size * 2 + 1, shots)

        // The map of a new player points at the tutorial stage.
        val menu = com.jaypetez.byrdman.ui.Menu(com.jaypetez.byrdman.core.Content.default, com.jaypetez.byrdman.ui.Progress())
        menu.press("play")
        val map = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.drawMenu(Canvas(map), menu)
        File(outDir, "tutorial-map.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals(com.jaypetez.byrdman.ui.Screen.WorldMap(0), menu.screen)
    }

    @Test
    fun stageClearScreen() {
        val g = Game.stage("0-1")
        play(g, 60 * 60)
        assertTrue(g.phase == Phase.FINISHED)
        val b = frame(g, "0-1-clear")
        assertTrue("clear screen drawn", colours(b) > 10)
    }
}
