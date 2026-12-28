package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.draw.JvmImages
import com.jaypetez.byrdman.draw.gpu.GpuAtlas
import com.jaypetez.byrdman.draw.gpu.GpuBuilder
import com.jaypetez.byrdman.draw.gpu.GpuSoftware
import com.jaypetez.byrdman.audio.SoundMap
import com.jaypetez.byrdman.audio.Track
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import com.jaypetez.byrdman.ui.Viewport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The iOS app's game host (#33) on the JVM: the same calls the Swift shell makes (layout, frame at the
 * display's times, touches in window pixels, lifecycle), from the title to a stage clear, through a
 * resize mid-run, with every frame turned into GPU triangles as the app does.
 */
class GameHostTest {
    private val atlas = GpuAtlas()
    private val builder = GpuBuilder(atlas)

    private fun host(): GameHost = GameHost(JvmImages, Menu(Content.default, Progress(), Settings(tutorialDone = true))).also {
        it.layout(2556, 1179, 3f) // an iPhone 16 Pro in landscape, in pixels
    }

    private var now = 1_000_000_000L

    /** One 60 Hz refresh, built into triangles as the app would. */
    private fun frame(h: GameHost) {
        now += 16_666_667L
        h.frame(now)
        builder.build(h.canvas.list)
        assertEquals(0, builder.skipped)
    }

    /** A tap on button [id] where it is drawn, in window pixels (through the band's offset). */
    private fun tap(h: GameHost, id: String) {
        val b = h.menu.buttons(h.bandWidth, h.bandHeight).firstOrNull { it.id == id }
            ?: error("no $id on ${h.menu.screen}: ${h.menu.buttons(h.bandWidth, h.bandHeight).map { it.id }}")
        val x = (h.bandLeft + (b.left + b.right) / 2) * h.bandScale
        val y = (h.bandTop + (b.top + b.bottom) / 2) * h.bandScale
        h.touchDown(7L, x, y, now / 1_000_000)
        frame(h)
        h.touchUp(7L, x, y)
        frame(h)
    }

    private fun playUntil(h: GameHost, limit: Int, done: () -> Boolean) {
        var n = 0
        while (!done()) {
            check(n++ < limit) { "still on ${h.menu.screen} after $limit frames" }
            frame(h)
        }
    }

    @Test
    fun fromTheTitleToAStageClearByTaps() {
        val h = host()
        h.autopilotEnabled = true
        frame(h)
        assertEquals(Screen.Title, h.menu.screen)
        tap(h, "play")
        assertTrue(h.menu.screen is Screen.WorldMap, "${h.menu.screen}")
        tap(h, "stage:1-1")
        assertEquals("1-1", (h.menu.screen as Screen.Playing).stageId)
        assertEquals(1, h.runsStarted)
        playUntil(h, 60 * 60 * 3) { h.menu.screen is Screen.Results }
        val r = h.menu.screen as Screen.Results
        assertEquals("1-1", r.result.stageId)
        assertTrue(r.result.ticks > 0 && !r.result.practice, "cleared: $r")
    }

    @Test
    fun aResizeMidRunKeepsTheRunAndLaysTheFrameOutAgain() {
        val h = host()
        h.autopilotEnabled = true
        h.pressId("play")
        h.pressId("stage:1-2")
        playUntil(h, 600) { h.ticks > 300 }
        val game = h.game
        val x = game.player.x
        // An iPad window dragged from 4:3 to tall (portrait), then very wide, then back.
        for ((w, ht) in listOf(2048 to 1536, 1536 to 2048, 2800 to 900, 2556 to 1179)) {
            h.layout(w, ht, 2f)
            frame(h)
            assertSame(game, h.game, "the same run after ${w}x$ht")
            assertEquals(1, h.runsStarted)
            assertEquals(w.toFloat(), (h.bandWidth + 2 * h.bandLeft) * h.bandScale, 0.05f)
            assertEquals(ht.toFloat(), (h.bandHeight + 2 * h.bandTop) * h.bandScale, 0.05f)
        }
        assertEquals(1536f * 3 / 4, run { h.layout(1536, 2048, 2f); h.bandHeight })
        playUntil(h, 120) { h.game.player.x > x + 50 }
        assertSame(game, h.game)
    }

    @Test
    fun goingToTheBackgroundPausesTheRunAndItWaitsThere() {
        val h = host()
        h.autopilotEnabled = true
        h.pressId("play")
        h.pressId("stage:1-2")
        playUntil(h, 600) { h.ticks > 120 }
        h.pauseOnFocusLoss()
        assertEquals(true, (h.menu.screen as Screen.Playing).paused)
        val t = h.ticks
        repeat(60) { frame(h) }
        assertEquals(t, h.ticks, "a paused run doesn't move")
        h.pauseIfPlaying()
        tap(h, "resume")
        playUntil(h, 600) { h.ticks > t + 30 }
    }

    @Test
    fun theFrameTimeHookStartsABossFightPastTheLocks() {
        val h = host()
        h.autopilotEnabled = true
        h.startStage("10-5", toBoss = true)
        assertEquals("10-5", (h.menu.screen as Screen.Playing).stageId)
        assertTrue(h.game.boss != null, "the boss is fighting")
        repeat(120) { frame(h) }
        assertEquals(1, h.runsStarted)
    }

    @Test
    fun tallAndVeryWideWindowsDrawTheBandAndItsBarsEdgeToEdge() {
        // The whole window is covered (opaque), the bars differ from the game beside them, and the band is 4:3 or 21:9.
        for ((w, ht) in listOf(600 to 800, 1050 to 300, 800 to 450)) {
            val h = host()
            h.layout(w, ht, 0.5f) // every window above the minimum size: no shrinking
            h.pressId("play")
            h.pressId("stage:1-1")
            repeat(30) { frame(h) }
            val b = GpuBuilder(GpuAtlas())
            b.build(h.canvas.list, h.bandOriginX, h.bandOriginY, w, ht, h.bandScale)
            val img = GpuSoftware(w, ht, b.atlas).apply { run(b.frame) }.image()
            for (y in 0 until ht step 7) for (x in 0 until w step 7) assertEquals(255, img.getRGB(x, y) ushr 24, "${w}x$ht: ($x, $y) uncovered")
            when {
                ht > w * 3 / 4 -> {
                    assertEquals(w * 3f / 4f, h.bandHeight, 0.01f)
                    assertTrue(img.getRGB(w / 2, 5) != img.getRGB(w / 2, ht / 2), "a bar above")
                }
                w > ht * 21 / 9 -> {
                    assertEquals(ht * 21f / 9f, h.bandWidth, 0.01f)
                    assertTrue(img.getRGB(5, ht / 2) != img.getRGB(w / 2, ht / 2), "a bar at the side")
                }
                else -> assertEquals(0f, h.bandLeft + h.bandTop)
            }
        }
    }

    @Test
    fun aWindowNarrowerThanTheMinimumShowsTheWholeLayoutSmaller() {
        // 400 x 700 points at 2x (a Slide Over-sized window, below the 640 x 480 minimum): the band is
        // laid out at the minimum width and drawn shrunk to fit, edge to edge, and taps still land.
        val w = 800
        val ht = 1400
        val h = host()
        h.layout(w, ht, 2f)
        assertEquals(400f / 640f, h.bandScale, 1e-4f)
        assertTrue(h.bandWidth >= Viewport.MIN_WIDTH_PT * 2f - 0.5f, "the band is laid out at least the minimum width: ${h.bandWidth}")
        assertEquals(w.toFloat(), h.bandWidth * h.bandScale, 0.5f)
        frame(h)
        tap(h, "play")
        assertTrue(h.menu.screen is Screen.WorldMap, "a tap on Play through the shrunk band: ${h.menu.screen}")
        tap(h, "stage:1-1")
        assertTrue(h.menu.screen is Screen.Playing, "${h.menu.screen}")
        repeat(30) { frame(h) }
        val b = GpuBuilder(GpuAtlas())
        b.build(h.canvas.list, h.bandOriginX, h.bandOriginY, w, ht, h.bandScale)
        assertEquals(0, b.skipped)
        val img = GpuSoftware(w, ht, b.atlas).apply { run(b.frame) }.image()
        for (y in 0 until ht step 9) for (x in 0 until w step 9) assertEquals(255, img.getRGB(x, y) ushr 24, "($x, $y) uncovered")
        assertTrue(img.getRGB(w / 2, 5) != img.getRGB(w / 2, ht / 2), "a bar above the band")
    }

    @Test
    fun theCanvasReachesTheWindowsLastPixel() {
        // iPhones in landscape (all under the 480 pt minimum height, so shrunk), and an iPad at full size.
        for ((w, ht, scale) in listOf(Triple(2868, 1320, 3f), Triple(2556, 1179, 3f), Triple(2622, 1206, 3f), Triple(2752, 2064, 2f))) {
            val h = host()
            h.layout(w, ht, scale)
            assertEquals(0f to 0f, h.bandLeft to h.bandTop, "${w}x$ht: no bars")
            frame(h)
            for ((window, canvas) in listOf(w to h.canvas.list.width, ht to h.canvas.list.height)) {
                val drawn = canvas * h.bandScale
                assertTrue(drawn > window - 0.05f, "${w}x$ht: the canvas stops at $drawn of $window")
                assertTrue(drawn < window + 1f, "${w}x$ht: the canvas runs on to $drawn of $window")
            }
        }
    }

    // ------------------------------------------------------------------ sound and haptics (#36)

    /** The effects waiting, then cleared, as the app takes them after a frame. */
    private fun takeSounds(h: GameHost): List<String> = (0 until h.cues.soundCount).map { h.cues.sound(it) }.also { h.cues.clear() }

    @Test
    fun aMenuTapClicksAndARunsTicksPlayTheirEffects() {
        val h = host()
        h.autopilotEnabled = true
        frame(h)
        h.cues.clear()
        tap(h, "play")
        assertEquals(listOf(SoundMap.CLICK), takeSounds(h))
        tap(h, "stage:1-1")
        // The tap's click comes first; the run's first tick may already have sounded.
        assertEquals(SoundMap.CLICK, takeSounds(h).first())
        val heard = HashSet<String>()
        playUntil(h, 60 * 60 * 3) {
            heard += takeSounds(h)
            h.menu.screen is Screen.Results
        }
        heard += takeSounds(h)
        // The autopilot jumps and collects coins on its way, and the stage clears.
        assertTrue("jump" in heard && "coin" in heard && SoundMap.STAGE_CLEAR in heard, "$heard")
        assertTrue(heard.all { it in SoundMap.ALL_SFX }, "$heard")
    }

    @Test
    fun theMusicFollowsTheScreenAsOnAndroid() {
        val h = host()
        frame(h)
        assertEquals(Track.TITLE, h.music())
        h.pressId("play")
        assertEquals(Track.TITLE, h.music())
        h.startStage("2-1")
        frame(h)
        assertEquals(Track.FOREST, h.music())
        assertEquals(SoundMap.musicFor(h.menu.screen, h.game), h.music())
        h.startStage("10-5", toBoss = true)
        frame(h)
        assertEquals(Track.BOSS_KING, h.music())
    }

    @Test
    fun theSettingsSilenceEffectsMusicAndHaptics() {
        val h = host()
        assertEquals(Settings().musicVolume / 100f, h.musicVolume, 1e-4f)
        assertTrue(h.sfxVolume > 0f)
        h.autopilotEnabled = true
        h.startStage("1-1")
        var buzzed = false
        playUntil(h, 60 * 60 * 3) {
            buzzed = buzzed || h.cues.buzz != null
            h.menu.screen is Screen.Results
        }
        assertTrue(buzzed || h.cues.buzz != null, "the stage clear buzzes")
        h.applySettings(Settings(tutorialDone = true, music = false, sfx = false, haptics = false))
        assertEquals(0f, h.musicVolume)
        assertEquals(0f, h.sfxVolume)
        assertEquals(null, h.cues.buzz, "turning vibration off drops the buzz waiting")
        h.startStage("1-1")
        playUntil(h, 60 * 60 * 3) {
            assertEquals(null, h.cues.buzz)
            h.menu.screen is Screen.Results
        }
    }
}
